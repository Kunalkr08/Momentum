package com.momentum.app.domain.repository

import kotlinx.coroutines.flow.Flow

/** A bank whose messages were found in the SMS inbox. */
data class DetectedBank(
    val code: String,
    val bankName: String,
    /** A full sender header as it appears on the phone, e.g. VM-HDFCBK. */
    val sampleSender: String,
    val messageCount: Int,
    val accountLast4: String?,
)

data class BankSmsSettings(
    /** True once the user allowed SMS access and has not turned tracking off. */
    val trackingEnabled: Boolean = false,
    /** True once the user has seen the setup screen, whatever they chose. */
    val setupSeen: Boolean = false,
    /** Sender codes the user unticked; every other known bank is read. */
    val disabledBankCodes: Set<String> = emptySet(),
    val lastImportEpochMillis: Long? = null,
)

/** Turns bank SMS into transactions. Messages never leave the phone. */
interface BankSmsRepository {
    fun observeSettings(): Flow<BankSmsSettings>
    fun hasSmsPermission(): Boolean
    suspend fun detectBanks(days: Int = IMPORT_DAYS): List<DetectedBank>
    suspend fun setBankEnabled(code: String, enabled: Boolean)
    suspend fun setTrackingEnabled(enabled: Boolean)
    suspend fun markSetupSeen()

    /** Reads the last [days] of the inbox and stores new bank payments. Returns how many were added. */
    suspend fun importInbox(days: Int = IMPORT_DAYS): Int

    /** Stores a bank SMS that just arrived. Returns true when it became a new payment. */
    suspend fun handleIncoming(sender: String, body: String, receivedAtEpochMillis: Long): Boolean

    companion object {
        const val IMPORT_DAYS = 90
    }
}
