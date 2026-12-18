package com.momentum.app.data.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.momentum.app.domain.repository.BankSmsRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Adds a bank payment as soon as its SMS arrives. Non-bank messages are dropped unread. */
@AndroidEntryPoint
class BankSmsReceiver : BroadcastReceiver() {
    @Inject lateinit var repository: BankSmsRepository

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)?.filterNotNull().orEmpty()
        // A long SMS arrives in parts; join them per sender before parsing.
        val messages = parts
            .groupBy { it.originatingAddress.orEmpty() }
            .filterKeys { BankSenders.match(it) != null }
            .map { (sender, pieces) ->
                Triple(sender, pieces.joinToString("") { it.messageBody.orEmpty() }, pieces.first().timestampMillis)
            }
        if (messages.isEmpty()) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                messages.forEach { (sender, body, timestamp) ->
                    repository.handleIncoming(sender, body, timestamp.takeIf { it > 0 } ?: System.currentTimeMillis())
                }
            } catch (exception: Exception) {
                Log.w("MomentumSms", "Could not read an incoming bank SMS.", exception)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
