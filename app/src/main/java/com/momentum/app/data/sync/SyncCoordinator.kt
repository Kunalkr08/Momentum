package com.momentum.app.data.sync

import androidx.room.withTransaction
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonElement
import com.momentum.app.data.local.MomentumDatabase
import com.momentum.app.data.local.dao.ActivityDao
import com.momentum.app.data.local.dao.CategoryDao
import com.momentum.app.data.local.dao.DailyJournalDao
import com.momentum.app.data.local.dao.FinanceDao
import com.momentum.app.data.local.dao.GoalDao
import com.momentum.app.data.local.dao.HabitDao
import com.momentum.app.data.local.dao.HabitLogDao
import com.momentum.app.data.local.dao.ReminderDao
import com.momentum.app.data.local.dao.SyncIdentityDao
import com.momentum.app.data.local.dao.SyncMetadataDao
import com.momentum.app.data.local.dao.SyncOutboxDao
import com.momentum.app.data.local.entity.ActivitySettingsEntity
import com.momentum.app.data.local.entity.CategoryEntity
import com.momentum.app.data.local.entity.DailyActivityEntity
import com.momentum.app.data.local.entity.DailyJournalEntity
import com.momentum.app.data.local.entity.FinanceBudgetEntity
import com.momentum.app.data.local.entity.FinanceCategoryEntity
import com.momentum.app.data.local.entity.FinanceTransactionEntity
import com.momentum.app.data.local.entity.GoalEntity
import com.momentum.app.data.local.entity.GoalHabitCrossRef
import com.momentum.app.data.local.entity.GoalMilestoneEntity
import com.momentum.app.data.local.entity.HabitEntity
import com.momentum.app.data.local.entity.HabitLogEntity
import com.momentum.app.data.local.entity.HourlyActivityEntity
import com.momentum.app.data.local.entity.ReminderEntity
import com.momentum.app.data.local.entity.SyncIdentityEntity
import com.momentum.app.data.local.entity.SyncMetadataEntity
import com.momentum.app.data.local.entity.SyncOutboxEntity
import com.momentum.app.data.remote.SyncApi
import com.momentum.app.data.remote.SyncMutationRequest
import com.momentum.app.data.remote.SyncRemoteChange
import com.momentum.app.data.remote.SyncRequest
import com.momentum.app.data.remote.SyncResponse
import com.momentum.app.data.remote.SyncUploadResult
import com.momentum.app.domain.model.FinanceTransactionSource
import com.momentum.app.domain.model.FinanceTransactionType
import com.momentum.app.domain.model.GoalStatus
import com.momentum.app.domain.model.HabitFrequency
import com.momentum.app.domain.model.HabitLogStatus
import com.momentum.app.domain.model.HabitStatus
import com.momentum.app.domain.model.HabitTrackingType
import com.momentum.app.domain.model.ActivityDataSource
import com.momentum.app.domain.model.PreferredActivitySource
import com.momentum.app.domain.repository.AccountRepository
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class SyncOutcome(
    val synchronized: Boolean,
    val uploaded: Int = 0,
    val downloaded: Int = 0,
    val conflicts: Int = 0,
    val message: String? = null,
)

@Singleton
class SyncCoordinator @Inject constructor(
    private val database: MomentumDatabase,
    private val api: SyncApi,
    private val accountRepository: AccountRepository,
    private val gson: Gson,
    private val categoryDao: CategoryDao,
    private val habitDao: HabitDao,
    private val habitLogDao: HabitLogDao,
    private val goalDao: GoalDao,
    private val reminderDao: ReminderDao,
    private val journalDao: DailyJournalDao,
    private val financeDao: FinanceDao,
    private val activityDao: ActivityDao,
    private val identityDao: SyncIdentityDao,
    private val outboxDao: SyncOutboxDao,
    private val metadataDao: SyncMetadataDao,
) {
    private val mutex = Mutex()

    suspend fun synchronize(): SyncOutcome = mutex.withLock {
        if (accountRepository.currentAccount.value == null) {
            return@withLock SyncOutcome(synchronized = false, message = "Sign in to sync Momentum.")
        }

        var downloaded = 0
        var uploaded = 0
        var conflicts = 0

        val initial = pullPages()
        downloaded += initial.downloaded
        reconcileLocalState()

        while (true) {
            val pending = database.withTransaction { outboxDao.getPending(BATCH_SIZE) }
            if (pending.isEmpty()) break

            val cursor = database.withTransaction { metadataDao.get()?.cursor ?: 0L }
            val response = api.synchronize(
                SyncRequest(
                    cursor = cursor,
                    changes = pending.map { mutation ->
                        SyncMutationRequest(
                            mutationId = mutation.mutationId,
                            entityType = mutation.entityType,
                            entityId = mutation.remoteId,
                            operation = mutation.operation,
                            baseVersion = mutation.baseVersion,
                            payload = gson.fromJson(mutation.payloadJson, JsonObject::class.java),
                        )
                    },
                ),
            )

            val result = database.withTransaction {
                val counts = applySyncResponse(response)
                counts
            }
            uploaded += result.uploaded
            downloaded += result.downloaded
            conflicts += result.conflicts

            if (pending.size < BATCH_SIZE && !response.hasMore) break
        }

        // The upload response may contain only the first page of the server
        // change feed. Drain the rest before declaring the account synchronized.
        val tail = pullPages()
        downloaded += tail.downloaded

        // A local edit can be discovered while applying a remote page. One short
        // reconciliation pass makes the next foreground/worker run unnecessary.
        reconcileLocalState()
        SyncOutcome(
            synchronized = true,
            uploaded = uploaded,
            downloaded = downloaded,
            conflicts = conflicts,
        )
    }

    private suspend fun pullPages(): PageCounts {
        var downloaded = 0
        while (true) {
            val cursor = database.withTransaction { metadataDao.get()?.cursor ?: 0L }
            val response = api.synchronize(SyncRequest(cursor = cursor, changes = emptyList()))
            val applied = database.withTransaction { applySyncResponse(response) }
            downloaded += applied.downloaded
            if (!response.hasMore) return PageCounts(downloaded)
        }
    }

    private suspend fun applySyncResponse(response: SyncResponse): ResponseCounts {
        var uploaded = 0
        var conflicts = 0
        response.uploads.forEach { upload ->
            val mutation = outboxDao.getById(upload.mutationId)
            when (upload.status) {
                STATUS_ACCEPTED -> {
                    uploaded++
                    if (mutation != null) {
                        val identity = identityDao.get(mutation.entityType, mutation.localKey)
                        if (identity != null) {
                            identityDao.upsert(
                                identity.copy(
                                    serverVersion = upload.serverVersion ?: identity.serverVersion ?: 0L,
                                    lastSyncedPayloadJson = mutation.payloadJson,
                                    tombstone = mutation.operation == OP_DELETE,
                                ),
                            )
                        }
                        outboxDao.deleteById(mutation.mutationId)
                    }
                }
                STATUS_CONFLICT, STATUS_REJECTED -> {
                    conflicts++
                    if (mutation != null) {
                        outboxDao.markResult(
                            mutation.mutationId,
                            if (upload.status == STATUS_CONFLICT) {
                                SyncOutboxEntity.STATE_CONFLICT
                            } else {
                                SyncOutboxEntity.STATE_REJECTED
                            },
                            upload.code,
                            upload.message,
                        )
                        val identity = identityDao.get(mutation.entityType, mutation.localKey)
                        if (identity != null && upload.serverVersion != null) {
                            identityDao.upsert(identity.copy(serverVersion = upload.serverVersion))
                        }
                    }
                }
            }
        }

        var downloaded = 0
        val orderedChanges = response.changes.sortedBy { priority(it.entityType) }
        orderedChanges.forEach { change ->
            if (applyRemoteChange(change)) downloaded++
        }

        if (response.changes.isNotEmpty() || response.nextCursor != currentCursor()) {
            metadataDao.upsert(
                SyncMetadataEntity(
                    cursor = response.nextCursor,
                    lastSynchronizedAtEpochMillis = System.currentTimeMillis(),
                ),
            )
        }
        return ResponseCounts(uploaded, downloaded, conflicts)
    }

    private suspend fun currentCursor(): Long = metadataDao.get()?.cursor ?: 0L

    private suspend fun reconcileLocalState() = database.withTransaction {
        val present = mutableMapOf<String, MutableSet<String>>()
        fun mark(type: String, key: String) {
            present.getOrPut(type) { mutableSetOf() }.add(key)
        }

        categoryDao.getAll().forEach { row ->
            val key = row.id
            mark(TYPE_HABIT_CATEGORY, key)
            queueIfChanged(TYPE_HABIT_CATEGORY, key, categoryPayload(row))
        }
        habitDao.getAll().forEach { row ->
            mark(TYPE_HABIT, row.id)
            queueIfChanged(TYPE_HABIT, row.id, habitPayload(row))
        }
        habitLogDao.getAll().forEach { row ->
            val key = habitLogKey(row.habitId, row.dateKey)
            mark(TYPE_HABIT_LOG, key)
            queueIfChanged(TYPE_HABIT_LOG, key, habitLogPayload(row))
        }
        reminderDao.getAll().forEach { row ->
            mark(TYPE_HABIT_REMINDER, row.id)
            queueIfChanged(TYPE_HABIT_REMINDER, row.id, reminderPayload(row))
        }
        financeDao.getAllCategories().forEach { row ->
            mark(TYPE_FINANCE_CATEGORY, row.id)
            queueIfChanged(TYPE_FINANCE_CATEGORY, row.id, financeCategoryPayload(row))
        }
        financeDao.getAllTransactions().forEach { row ->
            mark(TYPE_TRANSACTION, row.id)
            queueIfChanged(TYPE_TRANSACTION, row.id, transactionPayload(row))
        }
        financeDao.getAllBudgets().forEach { row ->
            mark(TYPE_BUDGET, row.id)
            queueIfChanged(TYPE_BUDGET, row.id, budgetPayload(row))
        }
        goalDao.getAll().forEach { row ->
            mark(TYPE_GOAL, row.goal.id)
            queueIfChanged(TYPE_GOAL, row.goal.id, goalPayload(row.goal, row.milestones, row.habits.map { it.id }.toSet()))
        }
        journalDao.getAll().forEach { row ->
            mark(TYPE_JOURNAL, row.dateKey)
            queueIfChanged(TYPE_JOURNAL, row.dateKey, journalPayload(row))
        }
        activityDao.getAllActivity().forEach { row ->
            mark(TYPE_ACTIVITY_SUMMARY, row.dateKey)
            queueIfChanged(TYPE_ACTIVITY_SUMMARY, row.dateKey, activityPayload(row, activityDao.getAllHourly()))
        }
        activityDao.getSettings()?.let { row ->
            mark(TYPE_ACTIVITY_SETTINGS, SETTINGS_LOCAL_KEY)
            queueIfChanged(TYPE_ACTIVITY_SETTINGS, SETTINGS_LOCAL_KEY, activitySettingsPayload(row))
        }

        identityDao.getAll()
            .filter { identity ->
                !identity.tombstone &&
                    identity.entityType != TYPE_ACTIVITY_SETTINGS &&
                    present[identity.entityType]?.contains(identity.localKey) != true
            }
            .forEach { identity -> queueDeleteIfNeeded(identity) }
    }

    private suspend fun queueIfChanged(type: String, localKey: String, payload: JsonObject) {
        var identity = identityDao.get(type, localKey) ?: createIdentity(type, localKey)
        if (identity.tombstone) {
            identity = identity.copy(tombstone = false, serverVersion = null, lastSyncedPayloadJson = null)
            identityDao.upsert(identity)
        }
        val payloadJson = gson.toJson(payload)
        val existing = outboxDao.getForEntity(type, localKey)
        val sameMutation = existing.any { it.payloadJson == payloadJson }
        if (sameMutation || (identity.serverVersion != null && identity.lastSyncedPayloadJson == payloadJson)) return

        outboxDao.deleteForEntity(type, localKey)
        outboxDao.insert(
            SyncOutboxEntity(
                mutationId = UUID.randomUUID().toString(),
                entityType = type,
                localKey = localKey,
                remoteId = identity.remoteId,
                operation = OP_UPSERT,
                baseVersion = identity.serverVersion,
                payloadJson = payloadJson,
                createdAtEpochMillis = System.currentTimeMillis(),
            ),
        )
    }

    private suspend fun queueDeleteIfNeeded(identity: SyncIdentityEntity) {
        val existing = outboxDao.getForEntity(identity.entityType, identity.localKey)
        if (existing.any { it.operation == OP_DELETE }) return
        outboxDao.deleteForEntity(identity.entityType, identity.localKey)
        outboxDao.insert(
            SyncOutboxEntity(
                mutationId = UUID.randomUUID().toString(),
                entityType = identity.entityType,
                localKey = identity.localKey,
                remoteId = identity.remoteId,
                operation = OP_DELETE,
                baseVersion = identity.serverVersion,
                payloadJson = gson.toJson(deletePayload(identity.entityType, identity.localKey)),
                createdAtEpochMillis = System.currentTimeMillis(),
            ),
        )
    }

    private suspend fun applyRemoteChange(change: SyncRemoteChange): Boolean {
        val type = change.entityType
        val identity = identityDao.getByRemoteId(type, change.entityId)
            ?: identityForRemote(type, change)
        var pending = outboxDao.getForEntity(type, identity.localKey).isNotEmpty()
        if (pending && type == TYPE_TRANSACTION && identity.serverVersion == null &&
            financeDao.getTransaction(identity.localKey)?.let { it.source != FinanceTransactionSource.MANUAL } == true
        ) {
            // Another phone imported (or deleted) the same statement line first. Its id is ours too
            // (both come from the dedupe key), so drop our never-sent create and take the server's record.
            outboxDao.deleteForEntity(type, identity.localKey)
            pending = false
        }
        if (pending) {
            identityDao.upsert(identity.copy(serverVersion = change.version))
            return false
        }

        if (change.operation == OP_DELETE) {
            deleteLocal(type, identity.localKey)
            identityDao.upsert(
                identity.copy(
                    serverVersion = change.version,
                    lastSyncedPayloadJson = null,
                    tombstone = true,
                ),
            )
            return true
        }

        applyUpsert(type, identity.localKey, change.payload)
        val normalized = payloadFor(type, identity.localKey)
        identityDao.upsert(
            identity.copy(
                serverVersion = change.version,
                lastSyncedPayloadJson = normalized?.let(gson::toJson),
                tombstone = false,
            ),
        )
        return true
    }

    private suspend fun identityForRemote(type: String, change: SyncRemoteChange): SyncIdentityEntity {
        val localKey = when (type) {
            TYPE_HABIT_LOG -> habitLogKey(
                change.payload.string("habitId")?.let { localKeyForRemote(TYPE_HABIT, it) } ?: change.entityId,
                change.payload.string("dateKey") ?: change.entityId,
            )
            TYPE_ACTIVITY_SUMMARY, TYPE_JOURNAL -> change.payload.string("dateKey") ?: change.entityId
            TYPE_ACTIVITY_SETTINGS -> SETTINGS_LOCAL_KEY
            else -> change.entityId
        }
        val existingLocal = identityDao.get(type, localKey)
        if (existingLocal != null) {
            if (type == TYPE_ACTIVITY_SETTINGS && existingLocal.remoteId != change.entityId) {
                return existingLocal.copy(remoteId = change.entityId).also { identityDao.upsert(it) }
            }
            return existingLocal
        }
        val identity = SyncIdentityEntity(type, localKey, change.entityId)
        identityDao.upsert(identity)
        return identity
    }

    private suspend fun localKeyForRemote(type: String, remoteId: String): String {
        val existing = identityDao.getByRemoteId(type, remoteId)
        if (existing != null) return existing.localKey
        val identity = SyncIdentityEntity(type, remoteId, remoteId)
        identityDao.upsert(identity)
        return remoteId
    }

    private suspend fun createIdentity(type: String, localKey: String): SyncIdentityEntity {
        val existing = identityDao.get(type, localKey)
        if (existing != null) return existing
        val candidate = runCatching { UUID.fromString(localKey).toString() }.getOrElse {
            UUID.nameUUIDFromBytes("momentum:$type:$localKey".toByteArray(StandardCharsets.UTF_8)).toString()
        }
        val remoteId = identityDao.getByRemoteId(type, candidate)?.let {
            UUID.randomUUID().toString()
        } ?: candidate
        return SyncIdentityEntity(type, localKey, remoteId).also { identityDao.upsert(it) }
    }

    private suspend fun remoteIdFor(type: String, localKey: String): String =
        createIdentity(type, localKey).remoteId

    private suspend fun applyUpsert(type: String, localKey: String, payload: JsonObject) {
        when (type) {
            TYPE_HABIT_CATEGORY -> categoryDao.upsert(
                CategoryEntity(
                    id = localKey,
                    name = payload.requiredString("name"),
                    iconName = payload.requiredString("iconName"),
                    colorHex = payload.requiredString("colorHex"),
                    sortOrder = payload.int("sortOrder"),
                ),
            )
            TYPE_HABIT -> {
                val categoryId = payload.string("categoryId")?.let { localKeyForRemote(TYPE_HABIT_CATEGORY, it) }
                    ?.takeIf { categoryDao.getAll().any { category -> category.id == it } }
                habitDao.upsert(
                    HabitEntity(
                        id = localKey,
                        name = payload.requiredString("name"),
                        description = payload.string("description").orEmpty(),
                        categoryId = categoryId,
                        iconName = payload.requiredString("iconName"),
                        colorHex = payload.requiredString("colorHex"),
                        trackingType = enumValue(payload.requiredString("trackingType"), HabitTrackingType.BOOLEAN),
                        targetValue = payload.double("targetValue"),
                        targetUnit = payload.string("targetUnit").orEmpty(),
                        frequency = enumValue(payload.requiredString("frequency"), HabitFrequency.DAILY),
                        scheduleDaysMask = payload.int("scheduleDaysMask"),
                        targetCountPerWeek = payload.int("targetCountPerWeek", 1),
                        restDaysMask = payload.int("restDaysMask"),
                        status = enumValue(payload.requiredString("status"), HabitStatus.ACTIVE),
                        timeZoneId = payload.requiredString("timeZoneId"),
                        createdAtEpochMillis = payload.instantMillis("createdAt"),
                        updatedAtEpochMillis = payload.instantMillis("updatedAt"),
                    ),
                )
            }
            TYPE_HABIT_LOG -> {
                val habitId = localKeyForRemote(TYPE_HABIT, payload.requiredString("habitId"))
                if (habitDao.getById(habitId) == null) return
                habitLogDao.upsert(
                    HabitLogEntity(
                        habitId = habitId,
                        dateKey = payload.requiredString("dateKey"),
                        value = payload.double("value"),
                        targetValueSnapshot = payload.double("targetValueSnapshot"),
                        unitSnapshot = payload.string("unitSnapshot").orEmpty(),
                        status = enumValue(payload.requiredString("status"), HabitLogStatus.IN_PROGRESS),
                        startTimeMinutes = payload.intOrNull("startTimeMinutes"),
                        endTimeMinutes = payload.intOrNull("endTimeMinutes"),
                        note = payload.string("note"),
                        recordedAtEpochMillis = payload.long("recordedAtEpochMillis"),
                    ),
                )
            }
            TYPE_HABIT_REMINDER -> {
                val habitId = payload.string("habitId")?.let { localKeyForRemote(TYPE_HABIT, it) } ?: return
                if (habitDao.getById(habitId) == null) return
                reminderDao.upsert(
                    ReminderEntity(
                        id = localKey,
                        habitId = habitId,
                        timeMinutes = payload.int("timeMinutes"),
                        daysOfWeekMask = payload.int("daysOfWeekMask"),
                        enabled = payload.bool("enabled"),
                    ),
                )
            }
            TYPE_FINANCE_CATEGORY -> financeDao.upsertCategory(
                FinanceCategoryEntity(
                    id = localKey,
                    name = payload.requiredString("name"),
                    iconName = payload.requiredString("iconName"),
                    colorHex = payload.requiredString("colorHex"),
                    sortOrder = payload.int("sortOrder"),
                    transactionType = enumValue(payload.requiredString("transactionType"), FinanceTransactionType.EXPENSE),
                    isCustom = payload.bool("isCustom"),
                ),
            )
            TYPE_TRANSACTION -> {
                val categoryId = payload.string("categoryId")?.let { localKeyForRemote(TYPE_FINANCE_CATEGORY, it) }
                    ?.takeIf { financeDao.getAllCategories().any { category -> category.id == it } }
                val existing = financeDao.getTransaction(localKey)
                val source = enumValue(payload.string("source") ?: "MANUAL", FinanceTransactionSource.MANUAL)
                val dedupeKey = (payload.string("importKey") ?: payload.string("smsDedupeKey"))
                    ?.takeIf { source != FinanceTransactionSource.MANUAL }
                // Statement-file details stay on the phone that read the file; keep them if this phone has them.
                val sameLine = existing?.takeIf { it.dedupeKey != null && it.dedupeKey == dedupeKey }
                if (dedupeKey != null) {
                    // This phone has the same statement line under another id: the server's copy wins.
                    financeDao.getTransactionByDedupeKey(dedupeKey)
                        ?.takeIf { it.id != localKey }
                        ?.let { financeDao.deleteTransaction(it.id) }
                }
                financeDao.upsertTransaction(
                    FinanceTransactionEntity(
                        hiddenFromTotals = payload.bool("hiddenFromTotals"),
                        source = source,
                        dedupeKey = dedupeKey,
                        customTitle = payload.string("customTitle"),
                        bankName = payload.string("bankName"),
                        accountLast4 = payload.string("accountLast4"),
                        vpa = payload.string("vpa") ?: payload.string("counterparty"),
                        referenceNumber = payload.string("referenceNumber"),
                        narration = payload.string("narration"),
                        balanceAfterMinor = sameLine?.balanceAfterMinor,
                        statementFile = sameLine?.statementFile,
                        statementRowNumber = sameLine?.statementRowNumber,
                        statementLine = sameLine?.statementLine,
                        id = localKey,
                        amountMinor = payload.long("amountMinor"),
                        type = enumValue(payload.requiredString("type"), FinanceTransactionType.EXPENSE),
                        categoryId = categoryId,
                        merchant = payload.requiredString("merchant"),
                        dateTimeEpochMillis = payload.long("dateTimeEpochMillis"),
                        paymentMethod = payload.requiredString("paymentMethod"),
                        isRecurring = payload.bool("isRecurring"),
                        note = payload.string("note").orEmpty(),
                    ),
                )
            }
            TYPE_BUDGET -> {
                val categoryId = localKeyForRemote(TYPE_FINANCE_CATEGORY, payload.requiredString("categoryId"))
                if (financeDao.getAllCategories().none { it.id == categoryId }) return
                financeDao.upsertBudget(
                    FinanceBudgetEntity(
                        id = localKey,
                        categoryId = categoryId,
                        monthKey = payload.requiredString("monthKey"),
                        limitMinor = payload.long("limitMinor"),
                        warningPercent = payload.int("warningPercent"),
                    ),
                )
            }
            TYPE_GOAL -> {
                val linkedHabits = payload.array("linkedHabitIds")
                    ?.mapNotNull { value -> value.asString?.let { localKeyForRemote(TYPE_HABIT, it) } }
                    ?.filter { habitId -> habitDao.getById(habitId) != null }
                    .orEmpty()
                val milestones = payload.array("milestones").items().map { value ->
                    val item = value.asJsonObject
                    GoalMilestoneEntity(
                        id = item.requiredString("id"),
                        goalId = localKey,
                        title = item.requiredString("title"),
                        targetValue = item.doubleOrNull("targetValue"),
                        completedAtEpochMillis = item.longOrNull("completedAtEpochMillis"),
                    )
                }
                goalDao.upsert(
                    GoalEntity(
                        id = localKey,
                        title = payload.requiredString("title"),
                        description = payload.string("description").orEmpty(),
                        startDateKey = payload.requiredString("startDateKey"),
                        targetDateKey = payload.string("targetDateKey"),
                        status = enumValue(payload.requiredString("status"), GoalStatus.ACTIVE),
                    ),
                )
                goalDao.deleteMilestones(localKey)
                if (milestones.isNotEmpty()) goalDao.upsertMilestones(milestones)
                goalDao.deleteHabitLinks(localKey)
                if (linkedHabits.isNotEmpty()) {
                    goalDao.insertHabitLinks(linkedHabits.map { GoalHabitCrossRef(localKey, it) })
                }
            }
            TYPE_JOURNAL -> journalDao.upsert(
                DailyJournalEntity(
                    dateKey = localKey,
                    mood = payload.intOrNull("mood"),
                    body = payload.string("body").orEmpty(),
                    createdAtEpochMillis = payload.instantMillis("createdAt"),
                    updatedAtEpochMillis = payload.instantMillis("updatedAt"),
                ),
            )
            TYPE_ACTIVITY_SUMMARY -> {
                val existing = activityDao.getActivity(localKey)
                activityDao.upsertActivity(
                    DailyActivityEntity(
                        id = existing?.id ?: 0L,
                        dateKey = localKey,
                        totalSteps = payload.long("totalSteps"),
                        distanceMeters = payload.double("distanceMeters"),
                        estimatedCalories = payload.double("estimatedCalories"),
                        activeMinutes = payload.int("activeMinutes"),
                        stepGoal = payload.int("stepGoal"),
                        dataSource = enumValue(payload.requiredString("dataSource"), ActivityDataSource.PHONE_SENSOR),
                        lastSyncedAtEpochMillis = payload.instantMillis("lastSyncedAt"),
                    ),
                )
                activityDao.deleteHourly(localKey)
                val hourly = payload.array("hourlySteps").items().map { value ->
                    val item = value.asJsonObject
                    HourlyActivityEntity(localKey, item.long("hourStartEpochMillis"), item.long("steps"))
                }
                if (hourly.isNotEmpty()) activityDao.upsertHourly(hourly)
            }
            TYPE_ACTIVITY_SETTINGS -> {
                val existing = activityDao.getSettings()
                activityDao.upsertSettings(
                    ActivitySettingsEntity(
                        id = 1,
                        dailyStepGoal = payload.int("dailyStepGoal"),
                        preferredDataSource = enumValue(
                            payload.requiredString("preferredDataSource"),
                            PreferredActivitySource.AUTOMATIC,
                        ),
                        automaticSyncEnabled = payload.bool("automaticSyncEnabled"),
                        sensorLastCumulativeSteps = existing?.sensorLastCumulativeSteps,
                        sensorLastDateKey = existing?.sensorLastDateKey,
                        sensorBootCount = existing?.sensorBootCount,
                    ),
                )
            }
        }
    }

    private suspend fun deleteLocal(type: String, localKey: String) {
        when (type) {
            TYPE_HABIT_CATEGORY -> categoryDao.delete(localKey)
            TYPE_HABIT -> habitDao.delete(localKey)
            TYPE_HABIT_LOG -> {
                val parts = splitHabitLogKey(localKey)
                habitLogDao.delete(parts.first, parts.second)
            }
            TYPE_HABIT_REMINDER -> reminderDao.delete(localKey)
            TYPE_FINANCE_CATEGORY -> financeDao.deleteCategory(localKey)
            TYPE_TRANSACTION -> financeDao.deleteTransaction(localKey)
            TYPE_BUDGET -> financeDao.deleteBudget(localKey)
            TYPE_GOAL -> goalDao.delete(localKey)
            TYPE_JOURNAL -> journalDao.delete(localKey)
            TYPE_ACTIVITY_SUMMARY -> activityDao.deleteActivity(localKey)
            TYPE_ACTIVITY_SETTINGS -> Unit
        }
    }

    private suspend fun payloadFor(type: String, localKey: String): JsonObject? = when (type) {
        TYPE_HABIT_CATEGORY -> categoryDao.getAll().firstOrNull { it.id == localKey }?.let { categoryPayload(it) }
        TYPE_HABIT -> habitDao.getById(localKey)?.let { habitPayload(it) }
        TYPE_HABIT_LOG -> {
            val parts = splitHabitLogKey(localKey)
            habitLogDao.get(parts.first, parts.second)?.let { habitLogPayload(it) }
        }
        TYPE_HABIT_REMINDER -> reminderDao.getById(localKey)?.let { reminderPayload(it) }
        TYPE_FINANCE_CATEGORY -> financeDao.getAllCategories().firstOrNull { it.id == localKey }?.let { financeCategoryPayload(it) }
        TYPE_TRANSACTION -> financeDao.getTransaction(localKey)?.let { transactionPayload(it) }
        TYPE_BUDGET -> financeDao.getAllBudgets().firstOrNull { it.id == localKey }?.let { budgetPayload(it) }
        TYPE_GOAL -> goalDao.getAll().firstOrNull { it.goal.id == localKey }?.let {
            goalPayload(it.goal, it.milestones, it.habits.map { habit -> habit.id }.toSet())
        }
        TYPE_JOURNAL -> journalDao.getAll().firstOrNull { it.dateKey == localKey }?.let { journalPayload(it) }
        TYPE_ACTIVITY_SUMMARY -> activityDao.getActivity(localKey)?.let {
            activityPayload(it, activityDao.getHourly(localKey))
        }
        TYPE_ACTIVITY_SETTINGS -> activityDao.getSettings()?.let { activitySettingsPayload(it) }
        else -> null
    }

    private suspend fun categoryPayload(row: CategoryEntity) = jsonObject {
        addProperty("name", row.name)
        addProperty("iconName", row.iconName)
        addProperty("colorHex", row.colorHex)
        addProperty("sortOrder", row.sortOrder)
    }

    private suspend fun habitPayload(row: HabitEntity) = jsonObject {
        addProperty("name", row.name)
        addProperty("description", row.description)
        addNullableRemote("categoryId", row.categoryId, TYPE_HABIT_CATEGORY)
        addProperty("iconName", row.iconName)
        addProperty("colorHex", row.colorHex)
        addProperty("trackingType", row.trackingType.name)
        addProperty("targetValue", row.targetValue)
        addProperty("targetUnit", row.targetUnit)
        addProperty("frequency", row.frequency.name)
        addProperty("scheduleDaysMask", row.scheduleDaysMask)
        addProperty("targetCountPerWeek", row.targetCountPerWeek)
        addProperty("restDaysMask", row.restDaysMask)
        addProperty("status", row.status.name)
        addProperty("timeZoneId", row.timeZoneId)
    }

    private suspend fun habitLogPayload(row: HabitLogEntity) = jsonObject {
        addProperty("habitId", remoteIdFor(TYPE_HABIT, row.habitId))
        addProperty("dateKey", row.dateKey)
        addProperty("value", row.value)
        addProperty("targetValueSnapshot", row.targetValueSnapshot)
        addProperty("unitSnapshot", row.unitSnapshot)
        addProperty("status", row.status.name)
        addNullable("startTimeMinutes", row.startTimeMinutes)
        addNullable("endTimeMinutes", row.endTimeMinutes)
        addNullable("note", row.note)
        addProperty("recordedAtEpochMillis", row.recordedAtEpochMillis)
    }

    private suspend fun reminderPayload(row: ReminderEntity) = jsonObject {
        addProperty("habitId", remoteIdFor(TYPE_HABIT, row.habitId))
        addProperty("timeMinutes", row.timeMinutes)
        addProperty("daysOfWeekMask", row.daysOfWeekMask)
        addProperty("enabled", row.enabled)
    }

    private suspend fun financeCategoryPayload(row: FinanceCategoryEntity) = jsonObject {
        addProperty("name", row.name)
        addProperty("iconName", row.iconName)
        addProperty("colorHex", row.colorHex)
        addProperty("sortOrder", row.sortOrder)
        addProperty("transactionType", row.transactionType.name)
        addProperty("isCustom", row.isCustom)
    }

    private suspend fun transactionPayload(row: FinanceTransactionEntity) = jsonObject {
        addProperty("amountMinor", row.amountMinor)
        addProperty("type", row.type.name)
        addNullableRemote("categoryId", row.categoryId, TYPE_FINANCE_CATEGORY)
        addProperty("merchant", row.merchant)
        addProperty("dateTimeEpochMillis", row.dateTimeEpochMillis)
        addProperty("paymentMethod", row.paymentMethod)
        addProperty("isRecurring", row.isRecurring)
        addProperty("note", row.note)
        // Imported payments carry the statement's details and the user's edits. The statement
        // file, its raw line and the balance stay on the phone.
        addProperty("source", row.source.name)
        addProperty("hiddenFromTotals", row.hiddenFromTotals)
        row.customTitle?.let { addProperty("customTitle", it.take(160)) }
        if (row.source != FinanceTransactionSource.MANUAL) {
            row.dedupeKey?.let { addProperty("importKey", it) }
            row.bankName?.let { addProperty("bankName", it.take(80)) }
            row.accountLast4?.let { addProperty("accountLast4", it) }
            addProperty("payee", row.merchant.take(160))
            row.vpa?.let { addProperty("vpa", it.take(128)) }
            row.referenceNumber?.let { addProperty("referenceNumber", it.take(64)) }
            row.narration?.let { addProperty("narration", it.take(512)) }
        }
    }

    private suspend fun budgetPayload(row: FinanceBudgetEntity) = jsonObject {
        addProperty("categoryId", remoteIdFor(TYPE_FINANCE_CATEGORY, row.categoryId))
        addProperty("monthKey", row.monthKey)
        addProperty("limitMinor", row.limitMinor)
        addProperty("warningPercent", row.warningPercent)
    }

    private suspend fun goalPayload(
        goal: GoalEntity,
        milestones: List<GoalMilestoneEntity>,
        habitIds: Set<String>,
    ) = jsonObject {
        addProperty("title", goal.title)
        addProperty("description", goal.description)
        addProperty("startDateKey", goal.startDateKey)
        addNullable("targetDateKey", goal.targetDateKey)
        addProperty("status", goal.status.name)
        val links = JsonArray()
        habitIds.forEach { links.add(remoteIdFor(TYPE_HABIT, it)) }
        add("linkedHabitIds", links)
        val milestoneArray = JsonArray()
        milestones.forEach { milestone ->
            milestoneArray.add(jsonObject {
                // The backend creates a new milestone when id is null. A local
                // draft milestone ID is not a server revision identity.
                add("id", JsonNull.INSTANCE)
                addProperty("title", milestone.title)
                addNullable("targetValue", milestone.targetValue)
                addNullable("completedAtEpochMillis", milestone.completedAtEpochMillis)
            })
        }
        add("milestones", milestoneArray)
    }

    private suspend fun journalPayload(row: DailyJournalEntity) = jsonObject {
        addProperty("dateKey", row.dateKey)
        addNullable("mood", row.mood)
        addProperty("body", row.body)
    }

    private suspend fun activityPayload(row: DailyActivityEntity, hourly: List<HourlyActivityEntity>) = jsonObject {
        addProperty("dateKey", row.dateKey)
        addProperty("totalSteps", row.totalSteps)
        addProperty("distanceMeters", row.distanceMeters)
        addProperty("estimatedCalories", row.estimatedCalories)
        addProperty("activeMinutes", row.activeMinutes)
        addProperty("stepGoal", row.stepGoal)
        addProperty("dataSource", row.dataSource.name)
        addProperty("lastSyncedAt", Instant.ofEpochMilli(row.lastSyncedAtEpochMillis).toString())
        val buckets = JsonArray()
        hourly.filter { it.dateKey == row.dateKey }.forEach { item ->
            buckets.add(jsonObject {
                addProperty("hourStartEpochMillis", item.hourStartEpochMillis)
                addProperty("steps", item.steps)
            })
        }
        add("hourlySteps", buckets)
    }

    private suspend fun activitySettingsPayload(row: ActivitySettingsEntity) = jsonObject {
        addProperty("dailyStepGoal", row.dailyStepGoal)
        addProperty("preferredDataSource", row.preferredDataSource.name)
        addProperty("automaticSyncEnabled", row.automaticSyncEnabled)
    }

    private suspend fun deletePayload(type: String, localKey: String): JsonObject = jsonObject {
        when (type) {
            TYPE_HABIT_LOG -> {
                val parts = splitHabitLogKey(localKey)
                addProperty("habitId", remoteIdFor(TYPE_HABIT, parts.first))
                addProperty("dateKey", parts.second)
            }
            TYPE_HABIT_REMINDER -> {
                reminderDao.getById(localKey)?.let { addProperty("habitId", remoteIdFor(TYPE_HABIT, it.habitId)) }
            }
            TYPE_ACTIVITY_SUMMARY, TYPE_JOURNAL -> addProperty("dateKey", localKey)
        }
    }

    private suspend fun jsonObject(block: suspend JsonObject.() -> Unit): JsonObject {
        val result = JsonObject()
        result.block()
        return result
    }

    private fun JsonObject.addNullable(name: String, value: Any?) {
        when (value) {
            null -> add(name, JsonNull.INSTANCE)
            is Int -> addProperty(name, value)
            is Long -> addProperty(name, value)
            is Double -> addProperty(name, value)
            is Boolean -> addProperty(name, value)
            is String -> addProperty(name, value)
            else -> addProperty(name, value.toString())
        }
    }

    private suspend fun JsonObject.addNullableRemote(name: String, localKey: String?, type: String) {
        if (localKey == null) add(name, JsonNull.INSTANCE) else addProperty(name, remoteIdFor(type, localKey))
    }

    private fun JsonObject.string(name: String): String? = get(name)?.takeUnless { it.isJsonNull }?.asString
    private fun JsonObject.requiredString(name: String): String = string(name) ?: error("Missing $name")
    private fun JsonObject.int(name: String, default: Int = 0): Int = string(name)?.toIntOrNull() ?: get(name)?.asInt ?: default
    private fun JsonObject.intOrNull(name: String): Int? = get(name)?.takeUnless { it.isJsonNull }?.asInt
    private fun JsonObject.long(name: String, default: Long = 0L): Long = string(name)?.toLongOrNull() ?: get(name)?.asLong ?: default
    private fun JsonObject.longOrNull(name: String): Long? = get(name)?.takeUnless { it.isJsonNull }?.asLong
    private fun JsonObject.double(name: String, default: Double = 0.0): Double = string(name)?.toDoubleOrNull() ?: get(name)?.asDouble ?: default
    private fun JsonObject.doubleOrNull(name: String): Double? = get(name)?.takeUnless { it.isJsonNull }?.asDouble
    private fun JsonObject.bool(name: String, default: Boolean = false): Boolean = string(name)?.toBooleanStrictOrNull() ?: get(name)?.asBoolean ?: default
    private fun JsonObject.array(name: String): JsonArray? = get(name)?.takeUnless { it.isJsonNull }?.asJsonArray
    private fun JsonArray?.items(): List<JsonElement> = this?.let { array ->
        buildList { array.forEach(::add) }
    } ?: emptyList()
    private fun JsonObject.instantMillis(name: String): Long =
        string(name)?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: System.currentTimeMillis()

    private inline fun <reified T : Enum<T>> enumValue(value: String, fallback: T): T =
        runCatching { enumValueOf<T>(value) }.getOrDefault(fallback)

    private fun splitHabitLogKey(key: String): Pair<String, String> =
        key.substringBeforeLast('|') to key.substringAfterLast('|')

    private fun habitLogKey(habitId: String, dateKey: String): String = "$habitId|$dateKey"

    private fun priority(type: String): Int = when (type) {
        TYPE_HABIT_CATEGORY, TYPE_FINANCE_CATEGORY -> 0
        TYPE_HABIT, TYPE_TRANSACTION, TYPE_BUDGET -> 1
        TYPE_GOAL -> 2
        TYPE_HABIT_REMINDER, TYPE_HABIT_LOG -> 3
        else -> 4
    }

    private data class PageCounts(val downloaded: Int)
    private data class ResponseCounts(val uploaded: Int, val downloaded: Int, val conflicts: Int)

    private companion object {
        const val BATCH_SIZE = 100
        const val OP_UPSERT = "UPSERT"
        const val OP_DELETE = "DELETE"
        const val STATUS_ACCEPTED = "ACCEPTED"
        const val STATUS_CONFLICT = "CONFLICT"
        const val STATUS_REJECTED = "REJECTED"
        const val TYPE_HABIT_CATEGORY = "HABIT_CATEGORY"
        const val TYPE_HABIT = "HABIT"
        const val TYPE_HABIT_LOG = "HABIT_LOG"
        const val TYPE_HABIT_REMINDER = "HABIT_REMINDER"
        const val TYPE_ACTIVITY_SUMMARY = "ACTIVITY_SUMMARY"
        const val TYPE_ACTIVITY_SETTINGS = "ACTIVITY_SETTINGS"
        const val TYPE_FINANCE_CATEGORY = "FINANCE_CATEGORY"
        const val TYPE_TRANSACTION = "TRANSACTION"
        const val TYPE_BUDGET = "BUDGET"
        const val TYPE_GOAL = "GOAL"
        const val TYPE_JOURNAL = "JOURNAL"
        const val SETTINGS_LOCAL_KEY = "singleton"
    }
}
