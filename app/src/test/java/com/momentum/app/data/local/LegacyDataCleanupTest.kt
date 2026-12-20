package com.momentum.app.data.local

import java.sql.Connection
import java.sql.DriverManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** Runs the cleanup's SQL on a real (in-memory) SQLite with the columns it touches. */
class LegacyDataCleanupTest {
    private lateinit var db: Connection

    private val sql = object : LegacyDataCleanup.Sql {
        override fun exec(sql: String, args: List<Any?>) {
            db.prepareStatement(sql).use { statement ->
                args.forEachIndexed { i, arg -> statement.setObject(i + 1, arg) }
                statement.executeUpdate()
            }
        }

        override fun strings(sql: String, args: List<Any?>): List<String> =
            db.prepareStatement(sql).use { statement ->
                args.forEachIndexed { i, arg -> statement.setObject(i + 1, arg) }
                statement.executeQuery().use { rows -> buildList { while (rows.next()) add(rows.getString(1)) } }
            }
    }

    @Before
    fun createTables() {
        db = DriverManager.getConnection("jdbc:sqlite::memory:")
        listOf(
            "CREATE TABLE finance_transactions (id TEXT PRIMARY KEY, merchant TEXT, source TEXT NOT NULL DEFAULT 'MANUAL')",
            "CREATE TABLE finance_budgets (id TEXT PRIMARY KEY, limitMinor INTEGER, warningPercent INTEGER)",
            "CREATE TABLE habits (id TEXT PRIMARY KEY, name TEXT)",
            "CREATE TABLE habit_logs (habitId TEXT, dateKey TEXT, PRIMARY KEY(habitId, dateKey))",
            "CREATE TABLE reminders (id TEXT PRIMARY KEY, habitId TEXT)",
            "CREATE TABLE goal_habit_cross_ref (goalId TEXT, habitId TEXT)",
            "CREATE TABLE sync_identities (entityType TEXT, localKey TEXT, remoteId TEXT, tombstone INTEGER NOT NULL DEFAULT 0, " +
                "PRIMARY KEY(entityType, localKey))",
            "CREATE TABLE sync_outbox (mutationId TEXT PRIMARY KEY, entityType TEXT, localKey TEXT, operation TEXT)",
        ).forEach { db.createStatement().use { statement -> statement.execute(it) } }
    }

    @After
    fun close() = db.close()

    private fun run(statement: String) = db.createStatement().use { it.execute(statement) }

    private fun ids(table: String, column: String = "id"): List<String> =
        sql.strings("SELECT $column FROM $table ORDER BY $column")

    @Test
    fun removesSampleAndSmsPaymentsButKeepsTheUsersOwn() {
        run(
            "INSERT INTO finance_transactions (id, merchant, source) VALUES " +
                "('sample-coffee', 'Third Wave Coffee', 'MANUAL'), ('sample-previous-month', 'Previous month spending', 'MANUAL'), " +
                "('sms-1', 'BIGBOWLCAFE', 'SMS'), ('sms-2', 'ZOMATO', 'SMS'), " +
                "('typed-1', 'Chai', 'MANUAL'), ('csv-1', 'Bigbowlcafe', 'CSV_IMPORT'), ('sample-coffee-mine', 'Coffee', 'MANUAL')",
        )
        val removed = LegacyDataCleanup.run(sql)
        assertEquals(2, removed.samplePayments)
        assertEquals(2, removed.smsPayments)
        assertEquals(listOf("csv-1", "sample-coffee-mine", "typed-1"), ids("finance_transactions"))
    }

    @Test
    fun removesSeededBudgetsOnlyWhileTheyStillHaveTheSeededLimit() {
        run(
            "INSERT INTO finance_budgets VALUES ('budget-food', 500000, 80), ('budget-rent', 1800000, 80), " +
                "('budget-other', 600000, 90), ('budget-finance-food-2026-12', 500000, 80)",
        )
        assertEquals(1, LegacyDataCleanup.run(sql).budgets)
        assertEquals(listOf("budget-finance-food-2026-12", "budget-other", "budget-rent"), ids("finance_budgets"))
    }

    @Test
    fun removesSampleHabitsWithTheirLogsRemindersAndGoalLinks() {
        run("INSERT INTO habits VALUES ('sample-code', 'Focused coding'), ('sample-reading', 'Read every day'), ('gym', 'Gym')")
        run("INSERT INTO habit_logs VALUES ('sample-code', '2026-12-01'), ('sample-code', '2026-12-02'), ('gym', '2026-12-01')")
        run("INSERT INTO reminders VALUES ('r1', 'sample-reading'), ('r2', 'gym')")
        run("INSERT INTO goal_habit_cross_ref VALUES ('g1', 'sample-code'), ('g1', 'gym')")
        val removed = LegacyDataCleanup.run(sql)
        assertEquals(2, removed.habits)
        assertEquals(2, removed.habitLogs)
        assertEquals(1, removed.reminders)
        assertEquals(listOf("gym"), ids("habits"))
        assertEquals(listOf("gym"), ids("habit_logs", "habitId"))
        assertEquals(listOf("r2"), ids("reminders"))
        assertEquals(listOf("gym"), ids("goal_habit_cross_ref", "habitId"))
    }

    @Test
    fun removedRowsAreForgottenLocallyWithoutQueueingServerDeletes() {
        run("INSERT INTO finance_transactions (id, merchant, source) VALUES ('sample-rent', 'Monthly rent', 'MANUAL'), ('sms-1', 'X', 'SMS'), ('typed-1', 'Chai', 'MANUAL')")
        run("INSERT INTO habits VALUES ('sample-code', 'Focused coding')")
        run("INSERT INTO habit_logs VALUES ('sample-code', '2026-12-01')")
        run(
            "INSERT INTO sync_identities (entityType, localKey, remoteId) VALUES " +
                "('TRANSACTION', 'sample-rent', 'a'), ('TRANSACTION', 'sms-1', 'b'), ('TRANSACTION', 'typed-1', 'c'), " +
                "('HABIT', 'sample-code', 'd'), ('HABIT_LOG', 'sample-code|2026-12-01', 'e')",
        )
        // A change to the SMS payment was waiting to be uploaded; a change to the user's own payment too.
        run("INSERT INTO sync_outbox VALUES ('m1', 'TRANSACTION', 'sms-1', 'UPSERT'), ('m2', 'TRANSACTION', 'typed-1', 'UPSERT')")

        LegacyDataCleanup.run(sql)

        assertEquals(listOf("m2"), ids("sync_outbox", "mutationId"))
        assertEquals(
            listOf("HABIT:sample-code", "HABIT_LOG:sample-code|2026-12-01", "TRANSACTION:sample-rent", "TRANSACTION:sms-1"),
            sql.strings("SELECT entityType || ':' || localKey FROM sync_identities WHERE tombstone = 1 ORDER BY 1"),
        )
        assertEquals(listOf("typed-1"), sql.strings("SELECT localKey FROM sync_identities WHERE tombstone = 0"))
        // Nothing asks the server to delete anything.
        assertEquals(emptyList<String>(), sql.strings("SELECT mutationId FROM sync_outbox WHERE operation = 'DELETE'"))
    }

    @Test
    fun runningOnAPhoneWithNoOldDataChangesNothing() {
        run("INSERT INTO finance_transactions (id, merchant, source) VALUES ('typed-1', 'Chai', 'MANUAL')")
        assertEquals(LegacyDataCleanup.Removed(0, 0, 0, 0, 0, 0), LegacyDataCleanup.run(sql))
        assertEquals(listOf("typed-1"), ids("finance_transactions"))
    }
}
