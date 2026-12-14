package com.momentum.app.data.repository

import com.momentum.app.data.local.dao.AlarmDao
import com.momentum.app.data.local.entity.AlarmEntity
import com.momentum.app.data.local.toEntity
import com.momentum.app.domain.model.Alarm
import com.momentum.app.domain.model.AlarmRecurrence
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlarmRepositoryImplTest {
    private val dao = FakeAlarmDao()
    private val repository = AlarmRepositoryImpl(dao)
    private val alarm = Alarm(
        id = "rent",
        hour = 9,
        minute = 0,
        label = "Pay rent",
        description = "",
        enabled = true,
        recurrence = AlarmRecurrence.Monthly.OnDay(1),
        startDate = LocalDate.of(2026, 12, 14),
    )

    @Test
    fun `editing a snoozed alarm clears its snooze`() = runBlocking {
        dao.upsert(alarm.copy(snoozedUntilEpochMillis = 1_000L, snoozeCount = 2).toEntity())

        repository.saveAlarm(alarm.copy(hour = 10, snoozedUntilEpochMillis = 1_000L, snoozeCount = 2))

        val saved = repository.getAlarm("rent")!!
        assertEquals(10, saved.hour)
        assertNull(saved.snoozedUntilEpochMillis)
        assertEquals(0, saved.snoozeCount)
    }
}

private class FakeAlarmDao : AlarmDao {
    private val rows = MutableStateFlow<Map<String, AlarmEntity>>(emptyMap())

    override fun observeAll(): Flow<List<AlarmEntity>> = rows.map { it.values.toList() }

    override fun observeById(id: String): Flow<AlarmEntity?> = rows.map { it[id] }

    override suspend fun getById(id: String): AlarmEntity? = rows.value[id]

    override suspend fun getEnabled(): List<AlarmEntity> = rows.value.values.filter { it.enabled }

    override suspend fun upsert(alarm: AlarmEntity) {
        rows.value = rows.value + (alarm.id to alarm)
    }

    override suspend fun setEnabled(id: String, enabled: Boolean) {
        rows.value[id]?.let { upsert(it.copy(enabled = enabled, snoozedUntilEpochMillis = null, snoozeCount = 0)) }
    }

    override suspend fun setSnooze(id: String, snoozedUntil: Long?, snoozeCount: Int) {
        rows.value[id]?.let { upsert(it.copy(snoozedUntilEpochMillis = snoozedUntil, snoozeCount = snoozeCount)) }
    }

    override suspend fun delete(id: String) {
        rows.value = rows.value - id
    }
}
