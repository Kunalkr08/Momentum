package com.momentum.app.data.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

data class InboxSms(
    val sender: String,
    val body: String,
    val receivedAtEpochMillis: Long,
)

/** Reads received SMS. Behind an interface so the import logic can be tested without a phone. */
interface SmsInboxSource {
    fun hasPermission(): Boolean
    fun readSince(sinceEpochMillis: Long): List<InboxSms>
}

class AndroidSmsInboxSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : SmsInboxSource {
    override fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    override fun readSince(sinceEpochMillis: Long): List<InboxSms> {
        if (!hasPermission()) return emptyList()
        val messages = mutableListOf<InboxSms>()
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
            "${Telephony.Sms.DATE} >= ?",
            arrayOf(sinceEpochMillis.toString()),
            "${Telephony.Sms.DATE} ASC",
        )?.use { cursor ->
            val address = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val body = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val date = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
            while (cursor.moveToNext()) {
                val sender = cursor.getString(address) ?: continue
                // Skip everything that is not a bank before even reading the text further.
                if (BankSenders.match(sender) == null) continue
                messages += InboxSms(sender, cursor.getString(body).orEmpty(), cursor.getLong(date))
            }
        }
        return messages
    }
}
