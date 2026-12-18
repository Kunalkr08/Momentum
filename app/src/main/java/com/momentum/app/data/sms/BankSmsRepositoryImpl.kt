package com.momentum.app.data.sms

import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.momentum.app.domain.repository.BankSmsRepository
import com.momentum.app.domain.repository.BankSmsSettings
import com.momentum.app.domain.repository.DetectedBank
import com.momentum.app.domain.repository.FinanceRepository
import java.time.Clock
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@Singleton
class BankSmsRepositoryImpl @Inject constructor(
    private val inbox: SmsInboxSource,
    private val finance: FinanceRepository,
    private val dataStore: DataStore<Preferences>,
    private val clock: Clock,
) : BankSmsRepository {
    override fun observeSettings(): Flow<BankSmsSettings> = dataStore.data.map { preferences ->
        BankSmsSettings(
            trackingEnabled = preferences[TrackingEnabled] ?: false,
            setupSeen = preferences[SetupSeen] ?: false,
            disabledBankCodes = preferences[DisabledCodes].orEmpty(),
            lastImportEpochMillis = preferences[LastImport],
        )
    }

    override fun hasSmsPermission(): Boolean = inbox.hasPermission()

    override suspend fun detectBanks(days: Int): List<DetectedBank> = withContext(Dispatchers.IO) {
        inbox.readSince(since(days))
            .mapNotNull { sms -> BankSenders.match(sms.sender)?.let { bank -> bank to sms } }
            .groupBy({ it.first }, { it.second })
            .map { (bank, messages) ->
                val newestFirst = messages.sortedByDescending { it.receivedAtEpochMillis }
                DetectedBank(
                    code = bank.code,
                    bankName = bank.bankName,
                    sampleSender = newestFirst.first().sender,
                    messageCount = messages.size,
                    accountLast4 = newestFirst.firstNotNullOfOrNull { sms ->
                        BankSmsParser.parse(sms.sender, sms.body, sms.receivedAtEpochMillis)?.accountLast4
                    },
                )
            }
            .sortedByDescending { it.messageCount }
    }

    override suspend fun setBankEnabled(code: String, enabled: Boolean) {
        dataStore.edit { preferences ->
            val disabled = preferences[DisabledCodes].orEmpty()
            preferences[DisabledCodes] = if (enabled) disabled - code else disabled + code
        }
    }

    override suspend fun setTrackingEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[TrackingEnabled] = enabled
            preferences[SetupSeen] = true
        }
    }

    override suspend fun markSetupSeen() {
        dataStore.edit { preferences -> preferences[SetupSeen] = true }
    }

    override suspend fun importInbox(days: Int): Int = withContext(Dispatchers.IO) {
        val settings = observeSettings().first()
        if (!settings.trackingEnabled || !inbox.hasPermission()) return@withContext 0
        var added = 0
        // After the first import read only what arrived since the last one (with a little overlap),
        // so a payment the user deleted is not brought back from an old message.
        val from = settings.lastImportEpochMillis
            ?.let { maxOf(since(days), it - IMPORT_OVERLAP_MILLIS) }
            ?: since(days)
        inbox.readSince(from).forEach { sms ->
            if (store(sms.sender, sms.body, sms.receivedAtEpochMillis, settings.disabledBankCodes)) added++
        }
        dataStore.edit { preferences -> preferences[LastImport] = clock.millis() }
        added
    }

    override suspend fun handleIncoming(sender: String, body: String, receivedAtEpochMillis: Long): Boolean =
        withContext(Dispatchers.IO) {
            val settings = observeSettings().first()
            settings.trackingEnabled && store(sender, body, receivedAtEpochMillis, settings.disabledBankCodes)
        }

    private suspend fun store(sender: String, body: String, receivedAt: Long, disabledCodes: Set<String>): Boolean {
        val parsed = BankSmsParser.parse(sender, body, receivedAt) ?: return false
        if (parsed.bank.code in disabledCodes) return false
        return try {
            finance.addSmsTransaction(parsed.toTransaction())
        } catch (exception: SQLiteException) {
            Log.w(TAG, "Could not store a bank SMS payment.", exception)
            false
        }
    }

    private fun since(days: Int): Long = clock.millis() - Duration.ofDays(days.toLong()).toMillis()

    private companion object {
        const val TAG = "MomentumSms"
        const val IMPORT_OVERLAP_MILLIS = 10 * 60 * 1000L
        val TrackingEnabled = booleanPreferencesKey("bank_sms_tracking_enabled")
        val SetupSeen = booleanPreferencesKey("bank_sms_setup_seen")
        val DisabledCodes = stringSetPreferencesKey("bank_sms_disabled_codes")
        val LastImport = longPreferencesKey("bank_sms_last_import")
    }
}
