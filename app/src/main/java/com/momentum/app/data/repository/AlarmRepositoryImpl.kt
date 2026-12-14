package com.momentum.app.data.repository

import com.momentum.app.data.local.dao.AlarmDao
import com.momentum.app.data.local.toDomain
import com.momentum.app.data.local.toEntity
import com.momentum.app.domain.model.Alarm
import com.momentum.app.domain.repository.AlarmRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class AlarmRepositoryImpl @Inject constructor(
    private val dao: AlarmDao,
) : AlarmRepository {
    override fun observeAlarms(): Flow<List<Alarm>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeAlarm(id: String): Flow<Alarm?> = dao.observeById(id).map { it?.toDomain() }

    override suspend fun getAlarm(id: String): Alarm? = dao.getById(id)?.toDomain()

    override suspend fun getEnabledAlarms(): List<Alarm> = dao.getEnabled().map { it.toDomain() }

    override suspend fun saveAlarm(alarm: Alarm) {
        require(alarm.hour in 0..23 && alarm.minute in 0..59) { "Alarm time must be a valid time of day." }
        require(alarm.description.length <= Alarm.MAX_DESCRIPTION_LENGTH) {
            "Alarm description must be at most ${Alarm.MAX_DESCRIPTION_LENGTH} characters."
        }
        require(alarm.snoozeMinutes in 1..60) { "Snooze must be between 1 and 60 minutes." }
        dao.upsert(alarm.copy(snoozedUntilEpochMillis = null, snoozeCount = 0).toEntity())
    }

    override suspend fun setEnabled(id: String, enabled: Boolean) = dao.setEnabled(id, enabled)

    override suspend fun setSnooze(id: String, epochMillis: Long?, snoozeCount: Int) =
        dao.setSnooze(id, epochMillis, snoozeCount)

    override suspend fun deleteAlarm(id: String) = dao.delete(id)
}
