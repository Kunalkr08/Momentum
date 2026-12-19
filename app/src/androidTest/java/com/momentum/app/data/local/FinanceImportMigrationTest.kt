package com.momentum.app.data.local

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinanceImportMigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun versionSixToEightKeepsPaymentsAndMovesToStatementColumns() {
        context.deleteDatabase(TEST_DATABASE)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(TEST_DATABASE)
                .callback(object : SupportSQLiteOpenHelper.Callback(6) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE finance_transactions (
                                id TEXT NOT NULL PRIMARY KEY, amountMinor INTEGER NOT NULL, type TEXT NOT NULL,
                                categoryId TEXT, merchant TEXT NOT NULL, dateTimeEpochMillis INTEGER NOT NULL,
                                paymentMethod TEXT NOT NULL, isRecurring INTEGER NOT NULL, note TEXT NOT NULL
                            )
                            """.trimIndent(),
                        )
                        db.execSQL(
                            "INSERT INTO finance_transactions VALUES ('coffee', 42000, 'EXPENSE', NULL, 'Coffee', 1, 'UPI', 0, 'Breakfast')",
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
        try {
            val database = helper.writableDatabase
            MomentumDatabase.MIGRATION_6_7.migrate(database)
            database.query("SELECT merchant, note, source, hiddenFromTotals, customTitle FROM finance_transactions").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Coffee", cursor.getString(0))
                assertEquals("Breakfast", cursor.getString(1))
                assertEquals("MANUAL", cursor.getString(2))
                assertEquals(0, cursor.getInt(3))
                assertTrue(cursor.isNull(4))
            }
            // The dedupe index takes many hand-entered rows (NULL keys) but only one copy of an SMS.
            database.execSQL(
                "INSERT INTO finance_transactions (id, amountMinor, type, merchant, dateTimeEpochMillis, paymentMethod, isRecurring, note) " +
                    "VALUES ('tea', 2000, 'EXPENSE', 'Tea', 2, 'Cash', 0, '')",
            )
            database.execSQL(
                "INSERT INTO finance_transactions (id, amountMinor, type, merchant, dateTimeEpochMillis, paymentMethod, isRecurring, note, source, dedupeKey) " +
                    "VALUES ('sms-1', 86000, 'EXPENSE', 'BIGBOWLCAFE', 3, 'UPI', 0, '', 'SMS', 'ref:EXPENSE:1')",
            )
            database.execSQL(
                "INSERT OR IGNORE INTO finance_transactions (id, amountMinor, type, merchant, dateTimeEpochMillis, paymentMethod, isRecurring, note, source, dedupeKey) " +
                    "VALUES ('sms-2', 86000, 'EXPENSE', 'BIGBOWLCAFE', 3, 'UPI', 0, '', 'SMS', 'ref:EXPENSE:1')",
            )
            database.query("SELECT COUNT(*) FROM finance_transactions").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(3, cursor.getInt(0))
            }
            database.execSQL("UPDATE finance_transactions SET counterparty = 'bigbowlcafe@okaxis', rawSms = 'Rs 860 debited' WHERE id = 'sms-1'")

            MomentumDatabase.MIGRATION_7_8.migrate(database)
            database.query("SELECT id, merchant, note, source, dedupeKey, vpa, narration, statementLine FROM finance_transactions ORDER BY id").use { cursor ->
                assertEquals(3, cursor.count)
                assertTrue(cursor.moveToFirst())
                assertEquals("coffee", cursor.getString(0))
                assertEquals("Breakfast", cursor.getString(2))
                assertTrue(cursor.moveToNext())
                assertEquals("sms-1", cursor.getString(0))
                assertEquals("SMS", cursor.getString(3))
                assertEquals("ref:EXPENSE:1", cursor.getString(4))
                assertEquals("bigbowlcafe@okaxis", cursor.getString(5))
                assertTrue(cursor.isNull(6))
                assertTrue(cursor.isNull(7))
            }
            database.query("PRAGMA table_info(finance_transactions)").use { cursor ->
                val columns = buildList { while (cursor.moveToNext()) add(cursor.getString(1)) }
                assertTrue("rawSms" !in columns && "smsSender" !in columns && "counterparty" !in columns)
                assertTrue("balanceAfterMinor" in columns && "statementFile" in columns && "statementRowNumber" in columns)
            }
            // The unique dedupe index survives the rebuild.
            database.execSQL(
                "INSERT OR IGNORE INTO finance_transactions (id, amountMinor, type, merchant, dateTimeEpochMillis, paymentMethod, isRecurring, note, source, dedupeKey) " +
                    "VALUES ('csv-1', 86000, 'EXPENSE', 'Bigbowlcafe', 3, 'UPI', 0, '', 'CSV_IMPORT', 'ref:EXPENSE:1')",
            )
            database.query("SELECT COUNT(*) FROM finance_transactions").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(3, cursor.getInt(0))
            }
        } finally {
            helper.close()
            context.deleteDatabase(TEST_DATABASE)
        }
    }

    private companion object {
        const val TEST_DATABASE = "momentum_finance_import_migration"
    }
}
