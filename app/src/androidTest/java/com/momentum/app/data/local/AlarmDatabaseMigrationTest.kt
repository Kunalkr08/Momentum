package com.momentum.app.data.local

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.momentum.app.domain.model.Alarm
import com.momentum.app.domain.model.AlarmEndRule
import com.momentum.app.domain.model.AlarmRecurrence
import com.momentum.app.domain.model.WeekOrdinal
import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AlarmDatabaseMigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun versionFourMigratesToAlarmsTableWithSnoozeCount() {
        context.deleteDatabase(TEST_DATABASE)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(TEST_DATABASE)
                .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
        try {
            val database = helper.writableDatabase
            MomentumDatabase.MIGRATION_4_5.migrate(database)
            MomentumDatabase.MIGRATION_5_6.migrate(database)
            database.query("SELECT COUNT(*) FROM pragma_table_info('alarms') WHERE name = 'snoozeCount'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
            database.query("SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = 'alarms'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
        } finally {
            helper.close()
            context.deleteDatabase(TEST_DATABASE)
        }
    }

    @Test
    fun alarmsRoundTripThroughRoom() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, MomentumDatabase::class.java).build()
        try {
            val alarm = Alarm(
                id = "rent",
                hour = 9,
                minute = 0,
                label = "Pay rent & bills",
                description = "Pay rent, then the bills.",
                enabled = true,
                recurrence = AlarmRecurrence.Monthly.OnWeekday(WeekOrdinal.LAST, DayOfWeek.FRIDAY),
                endRule = AlarmEndRule.AfterCount(12),
                remindDayBefore = true,
                startDate = LocalDate.of(2026, 12, 14),
            )
            database.alarmDao().upsert(alarm.toEntity())
            assertEquals(alarm, database.alarmDao().getById("rent")?.toDomain())

            database.alarmDao().setSnooze("rent", 123L, 1)
            assertEquals(123L, database.alarmDao().getById("rent")?.snoozedUntilEpochMillis)
            database.alarmDao().setEnabled("rent", false)
            assertEquals(listOf<Any>(), database.alarmDao().getEnabled())
        } finally {
            database.close()
        }
    }

    private companion object {
        const val TEST_DATABASE = "momentum_alarm_migration"
    }
}
