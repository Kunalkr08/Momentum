package com.momentum.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.momentum.app.data.local.MomentumDatabase
import com.momentum.app.data.sync.SyncScheduler
import com.momentum.app.domain.model.Category
import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.model.HabitTrackingType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HabitRepositoryInstrumentedTest {
    private lateinit var database: MomentumDatabase
    private lateinit var habitRepository: HabitRepositoryImpl
    private lateinit var logRepository: HabitLogRepositoryImpl

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MomentumDatabase::class.java).build()
        habitRepository = HabitRepositoryImpl(database.habitDao(), SyncScheduler(context))
        logRepository = HabitLogRepositoryImpl(database, database.habitDao(), database.habitLogDao(), SyncScheduler(context))
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun savingHabitAndRecordingProgressKeepsTheOriginalTargetSnapshot() = runBlocking {
        val now = System.currentTimeMillis()
        val category = Category("career", "Career", "code", "#A8F0BC")
        database.categoryDao().upsert(
            com.momentum.app.data.local.entity.CategoryEntity(
                category.id,
                category.name,
                category.iconName,
                category.colorHex,
                category.sortOrder,
            ),
        )
        val habit = Habit(
            id = "coding",
            name = "Coding",
            categoryId = category.id,
            trackingType = HabitTrackingType.DURATION,
            targetValue = 60.0,
            targetUnit = "min",
            timeZoneId = "UTC",
            createdAtEpochMillis = now,
            updatedAtEpochMillis = now,
        )
        habitRepository.saveHabit(habit)

        val firstProgress = logRepository.recordProgress("coding", "2026-12-04", 20.0)
        habitRepository.saveHabit(habit.copy(targetValue = 90.0, updatedAtEpochMillis = now + 1))
        val secondProgress = logRepository.recordProgress("coding", "2026-12-04", 70.0)
        val storedHabits = habitRepository.observeHabits().first()

        assertEquals(60.0, firstProgress.targetValueSnapshot, 0.0)
        assertEquals(60.0, secondProgress.targetValueSnapshot, 0.0)
        assertEquals(90.0, storedHabits.single().targetValue, 0.0)
        assertNotNull(logRepository.getLog("coding", "2026-12-04"))
    }

    @Test
    fun deletingDailyLogResetsBooleanHabitCompletion() = runBlocking {
        val now = System.currentTimeMillis()
        habitRepository.saveHabit(
            Habit(
                id = "meditate",
                name = "Meditate",
                trackingType = HabitTrackingType.BOOLEAN,
                timeZoneId = "UTC",
                createdAtEpochMillis = now,
                updatedAtEpochMillis = now,
            ),
        )
        logRepository.recordProgress("meditate", "2026-12-04", 1.0)

        logRepository.deleteLog("meditate", "2026-12-04")

        assertNull(logRepository.getLog("meditate", "2026-12-04"))
    }
}
