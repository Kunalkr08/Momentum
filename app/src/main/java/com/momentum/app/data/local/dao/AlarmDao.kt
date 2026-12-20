package com.momentum.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.momentum.app.data.local.entity.AlarmEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmDao {
    @Query("SELECT * FROM alarms ORDER BY hour, minute, createdAtEpochMillis")
    fun observeAll(): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarms WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<AlarmEntity?>

    @Query("SELECT * FROM alarms WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AlarmEntity?

    @Query("SELECT * FROM alarms WHERE enabled = 1")
    suspend fun getEnabled(): List<AlarmEntity>

    @Upsert
    suspend fun upsert(alarm: AlarmEntity)

    @Query("UPDATE alarms SET enabled = :enabled, snoozedUntilEpochMillis = NULL, snoozeCount = 0 WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("UPDATE alarms SET snoozedUntilEpochMillis = :snoozedUntil, snoozeCount = :snoozeCount WHERE id = :id")
    suspend fun setSnooze(id: String, snoozedUntil: Long?, snoozeCount: Int)

    @Query("DELETE FROM alarms WHERE id = :id")
    suspend fun delete(id: String)
}
