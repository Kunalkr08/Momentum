package com.momentum.app.feature.vault.autofill

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.os.Bundle
import android.service.autofill.Dataset
import android.view.WindowManager
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.momentum.app.data.vault.VaultRepository
import com.momentum.app.feature.vault.showRevealPrompt
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

/**
 * Shown (invisibly) when the user taps a Momentum suggestion in another app's login form.
 * It asks for face, fingerprint or PIN, decrypts the password, and hands the username and
 * password back to Android to paste into the form. Nothing is filled if the check fails.
 */
@AndroidEntryPoint
class AutofillUnlockActivity : FragmentActivity() {
    @Inject lateinit var repository: VaultRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (savedInstanceState != null) return
        val entryId = intent.getStringExtra(EXTRA_ENTRY_ID)
        val usernameId = intent.autofillId(EXTRA_USERNAME_ID)
        val passwordId = intent.autofillId(EXTRA_PASSWORD_ID)
        if (entryId == null || passwordId == null) return cancel()

        lifecycleScope.launch {
            val entry = repository.entry(entryId) ?: return@launch cancel()
            val cipher = runCatching { repository.decryptCipher() }.getOrElse { return@launch cancel(it.message) }
            showRevealPrompt(
                activity = this@AutofillUnlockActivity,
                cipher = cipher,
                title = "Fill password for ${entry.label}",
                onSuccess = { unlocked ->
                    val password = runCatching { repository.reveal(entry, unlocked) }.getOrNull()
                        ?: return@showRevealPrompt cancel("Couldn't read this password.")
                    val presentation = RemoteViews(packageName, android.R.layout.simple_list_item_1)
                    @Suppress("DEPRECATION")
                    val dataset = Dataset.Builder(presentation).apply {
                        setValue(passwordId, AutofillValue.forText(password))
                        if (usernameId != null && entry.username.isNotBlank()) {
                            setValue(usernameId, AutofillValue.forText(entry.username))
                        }
                    }.build()
                    setResult(RESULT_OK, Intent().putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, dataset))
                    finish()
                },
                onError = { message -> cancel(message) },
            )
        }
    }

    private fun cancel(message: String? = null) {
        message?.let { Toast.makeText(this, it, Toast.LENGTH_SHORT).show() }
        setResult(RESULT_CANCELED)
        finish()
    }

    @Suppress("DEPRECATION")
    private fun Intent.autofillId(key: String): AutofillId? = getParcelableExtra(key)

    companion object {
        private const val EXTRA_ENTRY_ID = "entryId"
        private const val EXTRA_USERNAME_ID = "usernameId"
        private const val EXTRA_PASSWORD_ID = "passwordId"

        /** The IntentSender Android starts when the user picks this saved login. */
        fun intentSender(
            context: Context,
            entryId: String,
            usernameId: AutofillId?,
            passwordId: AutofillId,
            requestCode: Int,
        ): IntentSender {
            val intent = Intent(context, AutofillUnlockActivity::class.java)
                .putExtra(EXTRA_ENTRY_ID, entryId)
                .putExtra(EXTRA_USERNAME_ID, usernameId)
                .putExtra(EXTRA_PASSWORD_ID, passwordId)
            // Mutable so Android can attach the form's structure; the intent is explicit, so only we receive it.
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_CANCEL_CURRENT,
            ).intentSender
        }
    }
}
