package com.momentum.app.data.local

/**
 * Removes, once and on this phone only, the data earlier test builds left behind:
 * - the sample payments, budgets and habits debug builds used to add (found by their seed ids;
 *   a seeded budget only if its limit is still the seeded one, so a budget the user changed stays),
 * - payments read from bank SMS by the SMS test build (source = 'SMS').
 *
 * Payments typed in by hand, CSV imports and everything else the user made are kept.
 *
 * The server keeps its copies: nothing is queued for upload, and each removed row's sync identity
 * is marked as a tombstone, so the next sync neither sends a delete for it nor (unless the server
 * copy changes later) downloads it again.
 */
object LegacyDataCleanup {
    /** Just enough of SQLite to run the cleanup on Room's database or, in tests, on JDBC. */
    interface Sql {
        fun exec(sql: String, args: List<Any?> = emptyList())
        fun strings(sql: String, args: List<Any?> = emptyList()): List<String>
    }

    data class Removed(
        val samplePayments: Int,
        val smsPayments: Int,
        val budgets: Int,
        val habits: Int,
        val habitLogs: Int,
        val reminders: Int,
    )

    val SAMPLE_PAYMENT_IDS = listOf(
        "sample-coffee", "sample-metro", "sample-groceries", "sample-internet", "sample-salary",
        "sample-canteen", "sample-rent", "sample-other", "sample-previous-month",
    )

    /** Seeded budget id → its seeded limit in paise (all were seeded with an 80% warning). */
    val SAMPLE_BUDGETS = mapOf(
        "budget-food" to 500_000L,
        "budget-groceries" to 400_000L,
        "budget-rent" to 1_500_000L,
        "budget-transport" to 300_000L,
        "budget-shopping" to 500_000L,
        "budget-other" to 600_000L,
    )

    val SAMPLE_HABIT_IDS = listOf("sample-code", "sample-workout", "sample-protein", "sample-reading")

    // Sync entity types, as SyncCoordinator names them.
    private const val TYPE_TRANSACTION = "TRANSACTION"
    private const val TYPE_BUDGET = "BUDGET"
    private const val TYPE_HABIT = "HABIT"
    private const val TYPE_HABIT_LOG = "HABIT_LOG"
    private const val TYPE_HABIT_REMINDER = "HABIT_REMINDER"

    fun run(sql: Sql): Removed {
        val samplePayments = sql.strings(
            "SELECT id FROM finance_transactions WHERE id IN (${marks(SAMPLE_PAYMENT_IDS)})",
            SAMPLE_PAYMENT_IDS,
        )
        val smsPayments = sql.strings("SELECT id FROM finance_transactions WHERE source = 'SMS'")
        val budgets = SAMPLE_BUDGETS.flatMap { (id, limit) ->
            sql.strings(
                "SELECT id FROM finance_budgets WHERE id = ? AND limitMinor = ? AND warningPercent = 80",
                listOf(id, limit),
            )
        }
        val habits = sql.strings("SELECT id FROM habits WHERE id IN (${marks(SAMPLE_HABIT_IDS)})", SAMPLE_HABIT_IDS)
        val habitLogs = if (habits.isEmpty()) emptyList() else sql.strings(
            "SELECT habitId || '|' || dateKey FROM habit_logs WHERE habitId IN (${marks(habits)})",
            habits,
        )
        val reminders = if (habits.isEmpty()) emptyList() else sql.strings(
            "SELECT id FROM reminders WHERE habitId IN (${marks(habits)})",
            habits,
        )

        val payments = samplePayments + smsPayments
        deleteRows("finance_transactions", "id", payments, sql)
        deleteRows("finance_budgets", "id", budgets, sql)
        deleteRows("habit_logs", "habitId", habits, sql)
        deleteRows("reminders", "habitId", habits, sql)
        deleteRows("goal_habit_cross_ref", "habitId", habits, sql)
        deleteRows("habits", "id", habits, sql)

        forgetLocally(TYPE_TRANSACTION, payments, sql)
        forgetLocally(TYPE_BUDGET, budgets, sql)
        forgetLocally(TYPE_HABIT, habits, sql)
        forgetLocally(TYPE_HABIT_LOG, habitLogs, sql)
        forgetLocally(TYPE_HABIT_REMINDER, reminders, sql)

        return Removed(
            samplePayments = samplePayments.size,
            smsPayments = smsPayments.size,
            budgets = budgets.size,
            habits = habits.size,
            habitLogs = habitLogs.size,
            reminders = reminders.size,
        )
    }

    /** Drops any not-yet-sent change for the row and marks it gone here, without telling the server. */
    private fun forgetLocally(type: String, keys: List<String>, sql: Sql) {
        keys.forEach { key ->
            sql.exec("DELETE FROM sync_outbox WHERE entityType = ? AND localKey = ?", listOf(type, key))
            sql.exec("UPDATE sync_identities SET tombstone = 1 WHERE entityType = ? AND localKey = ?", listOf(type, key))
        }
    }

    private fun deleteRows(table: String, column: String, keys: List<String>, sql: Sql) {
        keys.chunked(500).forEach { chunk ->
            sql.exec("DELETE FROM $table WHERE $column IN (${marks(chunk)})", chunk)
        }
    }

    private fun marks(values: List<*>) = values.joinToString(",") { "?" }
}
