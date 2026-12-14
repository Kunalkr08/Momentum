package com.momentum.app.data.local

import com.momentum.app.data.local.entity.AlarmEntity
import com.momentum.app.domain.model.Alarm
import java.time.LocalDate

fun AlarmEntity.toDomain() = Alarm(
    id = id,
    hour = hour,
    minute = minute,
    label = label,
    description = description,
    enabled = enabled,
    recurrence = AlarmRuleCodec.decodeRecurrence(recurrence),
    endRule = AlarmRuleCodec.decodeEndRule(endRule),
    sound = sound,
    snoozeMinutes = snoozeMinutes,
    remindDayBefore = remindDayBefore,
    startDate = LocalDate.parse(startDateKey),
    createdAtEpochMillis = createdAtEpochMillis,
    snoozedUntilEpochMillis = snoozedUntilEpochMillis,
    snoozeCount = snoozeCount,
)

fun Alarm.toEntity() = AlarmEntity(
    id = id,
    hour = hour,
    minute = minute,
    label = label,
    description = description,
    enabled = enabled,
    recurrence = AlarmRuleCodec.encode(recurrence),
    endRule = AlarmRuleCodec.encode(endRule),
    sound = sound,
    snoozeMinutes = snoozeMinutes,
    remindDayBefore = remindDayBefore,
    startDateKey = startDate.toString(),
    createdAtEpochMillis = createdAtEpochMillis,
    snoozedUntilEpochMillis = snoozedUntilEpochMillis,
    snoozeCount = snoozeCount,
)
