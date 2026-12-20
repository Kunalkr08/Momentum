package com.momentum.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.momentum.app.data.local.dao.CategoryDao
import com.momentum.app.data.local.dao.DailyJournalDao
import com.momentum.app.data.local.dao.GoalDao
import com.momentum.app.data.local.dao.HabitDao
import com.momentum.app.data.local.dao.HabitLogDao
import com.momentum.app.data.local.dao.ReminderDao
import com.momentum.app.data.local.dao.FinanceDao
import com.momentum.app.data.local.dao.ActivityDao
import com.momentum.app.data.local.dao.AlarmDao
import com.momentum.app.data.local.dao.SyncIdentityDao
import com.momentum.app.data.local.dao.SyncMetadataDao
import com.momentum.app.data.local.dao.SyncOutboxDao
import com.momentum.app.data.local.entity.CategoryEntity
import com.momentum.app.data.local.entity.DailyJournalEntity
import com.momentum.app.data.local.entity.GoalEntity
import com.momentum.app.data.local.entity.GoalHabitCrossRef
import com.momentum.app.data.local.entity.GoalMilestoneEntity
import com.momentum.app.data.local.entity.HabitEntity
import com.momentum.app.data.local.entity.HabitLogEntity
import com.momentum.app.data.local.entity.ReminderEntity
import com.momentum.app.data.local.entity.FinanceBudgetEntity
import com.momentum.app.data.local.entity.FinanceCategoryEntity
import com.momentum.app.data.local.entity.FinanceTransactionEntity
import com.momentum.app.data.local.entity.DailyActivityEntity
import com.momentum.app.data.local.entity.ActivitySettingsEntity
import com.momentum.app.data.local.entity.AlarmEntity
import com.momentum.app.data.local.entity.HourlyActivityEntity
import com.momentum.app.data.local.entity.SyncIdentityEntity
import com.momentum.app.data.local.entity.SyncMetadataEntity
import com.momentum.app.data.local.entity.SyncOutboxEntity

@Database(
    entities = [
        CategoryEntity::class,
        HabitEntity::class,
        HabitLogEntity::class,
        GoalEntity::class,
        GoalMilestoneEntity::class,
        GoalHabitCrossRef::class,
        ReminderEntity::class,
        DailyJournalEntity::class,
        FinanceCategoryEntity::class,
        FinanceTransactionEntity::class,
        FinanceBudgetEntity::class,
        DailyActivityEntity::class,
        ActivitySettingsEntity::class,
        HourlyActivityEntity::class,
        SyncIdentityEntity::class,
        SyncOutboxEntity::class,
        SyncMetadataEntity::class,
        AlarmEntity::class,
    ],
    version = 9,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class MomentumDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun habitDao(): HabitDao
    abstract fun habitLogDao(): HabitLogDao
    abstract fun goalDao(): GoalDao
    abstract fun reminderDao(): ReminderDao
    abstract fun dailyJournalDao(): DailyJournalDao
    abstract fun financeDao(): FinanceDao
    abstract fun activityDao(): ActivityDao
    abstract fun syncIdentityDao(): SyncIdentityDao
    abstract fun syncOutboxDao(): SyncOutboxDao
    abstract fun syncMetadataDao(): SyncMetadataDao
    abstract fun alarmDao(): AlarmDao

    companion object {
        fun create(context: Context): MomentumDatabase =
            Room.databaseBuilder(context, MomentumDatabase::class.java, "momentum.db")
                .addMigrations(MIGRATION_1_2)
                .addMigrations(MIGRATION_2_3)
                .addMigrations(MIGRATION_3_4)
                .addMigrations(MIGRATION_4_5)
                .addMigrations(MIGRATION_5_6)
                .addMigrations(MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                .addCallback(DevelopmentSeedCallback())
                .build()

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS finance_categories (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        iconName TEXT NOT NULL,
                        colorHex TEXT NOT NULL,
                        sortOrder INTEGER NOT NULL,
                        transactionType TEXT NOT NULL,
                        isCustom INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS finance_transactions (
                        id TEXT NOT NULL PRIMARY KEY,
                        amountMinor INTEGER NOT NULL,
                        type TEXT NOT NULL,
                        categoryId TEXT,
                        merchant TEXT NOT NULL,
                        dateTimeEpochMillis INTEGER NOT NULL,
                        paymentMethod TEXT NOT NULL,
                        isRecurring INTEGER NOT NULL,
                        note TEXT NOT NULL,
                        FOREIGN KEY(categoryId) REFERENCES finance_categories(id) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS finance_budgets (
                        id TEXT NOT NULL PRIMARY KEY,
                        categoryId TEXT NOT NULL,
                        monthKey TEXT NOT NULL,
                        limitMinor INTEGER NOT NULL,
                        warningPercent INTEGER NOT NULL,
                        FOREIGN KEY(categoryId) REFERENCES finance_categories(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_finance_categories_name_transactionType " +
                        "ON finance_categories(name, transactionType)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_finance_categories_transactionType_sortOrder " +
                        "ON finance_categories(transactionType, sortOrder)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_finance_transactions_dateTimeEpochMillis ON finance_transactions(dateTimeEpochMillis)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_finance_transactions_categoryId ON finance_transactions(categoryId)")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_finance_transactions_type_dateTimeEpochMillis " +
                        "ON finance_transactions(type, dateTimeEpochMillis)",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_finance_budgets_categoryId_monthKey " +
                        "ON finance_budgets(categoryId, monthKey)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_finance_budgets_monthKey ON finance_budgets(monthKey)")
            }
        }

        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                        CREATE TABLE IF NOT EXISTS daily_activity (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            dateKey TEXT NOT NULL,
                            totalSteps INTEGER NOT NULL,
                            distanceMeters REAL NOT NULL,
                            estimatedCalories REAL NOT NULL,
                            activeMinutes INTEGER NOT NULL,
                            stepGoal INTEGER NOT NULL,
                            dataSource TEXT NOT NULL,
                            lastSyncedAtEpochMillis INTEGER NOT NULL
                        )
                        """.trimIndent(),
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_daily_activity_dateKey " +
                        "ON daily_activity(dateKey)",
                )
                db.execSQL(
                    """
                        CREATE TABLE IF NOT EXISTS activity_settings (
                            id INTEGER NOT NULL PRIMARY KEY,
                            dailyStepGoal INTEGER NOT NULL,
                            preferredDataSource TEXT NOT NULL,
                            automaticSyncEnabled INTEGER NOT NULL,
                            sensorLastCumulativeSteps INTEGER,
                            sensorLastDateKey TEXT,
                            sensorBootCount INTEGER
                        )
                        """.trimIndent(),
                )
                db.execSQL(
                    """
                        INSERT OR IGNORE INTO activity_settings (
                            id, dailyStepGoal, preferredDataSource, automaticSyncEnabled
                        ) VALUES (1, 8000, 'AUTOMATIC', 0)
                        """.trimIndent(),
                )
                db.execSQL(
                    """
                        CREATE TABLE IF NOT EXISTS activity_hourly (
                            dateKey TEXT NOT NULL,
                            hourStartEpochMillis INTEGER NOT NULL,
                            steps INTEGER NOT NULL,
                            PRIMARY KEY(dateKey, hourStartEpochMillis),
                            FOREIGN KEY(dateKey) REFERENCES daily_activity(dateKey)
                                ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_activity_hourly_dateKey " +
                        "ON activity_hourly(dateKey)",
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sync_identities (
                        entityType TEXT NOT NULL,
                        localKey TEXT NOT NULL,
                        remoteId TEXT NOT NULL,
                        serverVersion INTEGER,
                        lastSyncedPayloadJson TEXT,
                        tombstone INTEGER NOT NULL,
                        PRIMARY KEY(entityType, localKey)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_sync_identities_entityType_remoteId " +
                        "ON sync_identities(entityType, remoteId)",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sync_outbox (
                        mutationId TEXT NOT NULL PRIMARY KEY,
                        entityType TEXT NOT NULL,
                        localKey TEXT NOT NULL,
                        remoteId TEXT NOT NULL,
                        operation TEXT NOT NULL,
                        baseVersion INTEGER,
                        payloadJson TEXT NOT NULL,
                        state TEXT NOT NULL,
                        errorCode TEXT,
                        errorMessage TEXT,
                        createdAtEpochMillis INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_sync_outbox_state_createdAtEpochMillis " +
                        "ON sync_outbox(state, createdAtEpochMillis)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_sync_outbox_entityType_localKey " +
                        "ON sync_outbox(entityType, localKey)",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sync_metadata (
                        id INTEGER NOT NULL PRIMARY KEY,
                        cursor INTEGER NOT NULL,
                        lastSynchronizedAtEpochMillis INTEGER
                    )
                    """.trimIndent(),
                )
                db.execSQL("INSERT OR IGNORE INTO sync_metadata(id, cursor) VALUES (1, 0)")
            }
        }
        internal val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS alarms (
                        id TEXT NOT NULL PRIMARY KEY,
                        hour INTEGER NOT NULL,
                        minute INTEGER NOT NULL,
                        label TEXT NOT NULL,
                        description TEXT NOT NULL,
                        enabled INTEGER NOT NULL,
                        recurrence TEXT NOT NULL,
                        endRule TEXT NOT NULL,
                        sound TEXT NOT NULL,
                        snoozeMinutes INTEGER NOT NULL,
                        remindDayBefore INTEGER NOT NULL,
                        startDateKey TEXT NOT NULL,
                        createdAtEpochMillis INTEGER NOT NULL,
                        snoozedUntilEpochMillis INTEGER
                    )
                    """.trimIndent(),
                )
            }
        }
        internal val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN snoozeCount INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * Bank SMS tracking: adds the SMS and user-edit columns to finance_transactions.
         * Every existing row is kept and marked MANUAL; nothing is dropped.
         */
        internal val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE finance_transactions ADD COLUMN source TEXT NOT NULL DEFAULT 'MANUAL'")
                db.execSQL("ALTER TABLE finance_transactions ADD COLUMN dedupeKey TEXT")
                db.execSQL("ALTER TABLE finance_transactions ADD COLUMN customTitle TEXT")
                db.execSQL("ALTER TABLE finance_transactions ADD COLUMN hiddenFromTotals INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE finance_transactions ADD COLUMN bankName TEXT")
                db.execSQL("ALTER TABLE finance_transactions ADD COLUMN accountLast4 TEXT")
                db.execSQL("ALTER TABLE finance_transactions ADD COLUMN counterparty TEXT")
                db.execSQL("ALTER TABLE finance_transactions ADD COLUMN referenceNumber TEXT")
                db.execSQL("ALTER TABLE finance_transactions ADD COLUMN rawSms TEXT")
                db.execSQL("ALTER TABLE finance_transactions ADD COLUMN smsSender TEXT")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_finance_transactions_dedupeKey " +
                        "ON finance_transactions(dedupeKey)",
                )
            }
        }

        /**
         * Bank payments now come from statement CSVs instead of SMS. The SMS text and sender are
         * dropped, the UPI ID column is renamed to vpa and the statement fields are added. SQLite
         * before Android 11 cannot rename or drop columns, so the table is rebuilt.
         */
        internal val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `finance_transactions_new` (`id` TEXT NOT NULL, " +
                        "`amountMinor` INTEGER NOT NULL, `type` TEXT NOT NULL, `categoryId` TEXT, " +
                        "`merchant` TEXT NOT NULL, `dateTimeEpochMillis` INTEGER NOT NULL, " +
                        "`paymentMethod` TEXT NOT NULL, `isRecurring` INTEGER NOT NULL, `note` TEXT NOT NULL, " +
                        "`source` TEXT NOT NULL DEFAULT 'MANUAL', `dedupeKey` TEXT, `customTitle` TEXT, " +
                        "`hiddenFromTotals` INTEGER NOT NULL DEFAULT 0, `bankName` TEXT, `accountLast4` TEXT, " +
                        "`vpa` TEXT, `referenceNumber` TEXT, `narration` TEXT, `balanceAfterMinor` INTEGER, " +
                        "`statementFile` TEXT, `statementRowNumber` INTEGER, `statementLine` TEXT, " +
                        "PRIMARY KEY(`id`), FOREIGN KEY(`categoryId`) REFERENCES `finance_categories`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE SET NULL )",
                )
                db.execSQL(
                    "INSERT INTO finance_transactions_new (id, amountMinor, type, categoryId, merchant, " +
                        "dateTimeEpochMillis, paymentMethod, isRecurring, note, source, dedupeKey, customTitle, " +
                        "hiddenFromTotals, bankName, accountLast4, vpa, referenceNumber) " +
                        "SELECT id, amountMinor, type, categoryId, merchant, dateTimeEpochMillis, paymentMethod, " +
                        "isRecurring, note, source, dedupeKey, customTitle, hiddenFromTotals, bankName, " +
                        "accountLast4, counterparty, referenceNumber FROM finance_transactions",
                )
                db.execSQL("DROP TABLE finance_transactions")
                db.execSQL("ALTER TABLE finance_transactions_new RENAME TO finance_transactions")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_finance_transactions_dateTimeEpochMillis` " +
                        "ON `finance_transactions` (`dateTimeEpochMillis`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_finance_transactions_categoryId` ON `finance_transactions` (`categoryId`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_finance_transactions_type_dateTimeEpochMillis` " +
                        "ON `finance_transactions` (`type`, `dateTimeEpochMillis`)",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_finance_transactions_dedupeKey` " +
                        "ON `finance_transactions` (`dedupeKey`)",
                )
            }
        }

        /**
         * Data only: removes the old debug sample data and SMS payments from this phone, keeping
         * the server's copies (see [LegacyDataCleanup]). Runs before anything else opens the
         * database, so no sync can see the rows half removed.
         */
        internal val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                LegacyDataCleanup.run(db.asCleanupSql())
            }
        }

        internal fun SupportSQLiteDatabase.asCleanupSql() = object : LegacyDataCleanup.Sql {
            override fun exec(sql: String, args: List<Any?>) = execSQL(sql, args.toTypedArray())

            override fun strings(sql: String, args: List<Any?>): List<String> =
                query(sql, args.toTypedArray()).use { cursor ->
                    buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
                }
        }
    }

    /** Adds the default finance categories. Sample habits and payments are no longer added. */
    private class DevelopmentSeedCallback : Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) {
            super.onOpen(db)
            seedFinanceCategories(db)
        }

        private fun seedFinanceCategories(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                INSERT OR IGNORE INTO finance_categories
                    (id, name, iconName, colorHex, sortOrder, transactionType, isCustom) VALUES
                    ('finance-food', 'Food & Dining', 'restaurant', '#9FE1B1', 0, 'EXPENSE', 0),
                    ('finance-groceries', 'Groceries', 'groceries', '#A9C7FF', 1, 'EXPENSE', 0),
                    ('finance-rent', 'Rent / PG', 'home', '#A8F0BC', 2, 'EXPENSE', 0),
                    ('finance-transport', 'Transportation', 'directions_car', '#FFD28A', 3, 'EXPENSE', 0),
                    ('finance-shopping', 'Shopping', 'shopping_bag', '#D6B8FF', 4, 'EXPENSE', 0),
                    ('finance-health', 'Healthcare', 'health', '#F3A8A8', 5, 'EXPENSE', 0),
                    ('finance-entertainment', 'Entertainment', 'movie', '#C7B4F5', 6, 'EXPENSE', 0),
                    ('finance-bills', 'Bills & Utilities', 'receipt', '#A9D6DB', 7, 'EXPENSE', 0),
                    ('finance-education', 'Education', 'school', '#F0D18A', 8, 'EXPENSE', 0),
                    ('finance-travel', 'Travel', 'flight', '#90CEC1', 9, 'EXPENSE', 0),
                    ('finance-other', 'Other', 'category', '#A8B4BA', 10, 'EXPENSE', 0),
                    ('finance-salary', 'Salary', 'payments', '#92D6A5', 0, 'INCOME', 0)
                """.trimIndent(),
            )
        }
    }
}
