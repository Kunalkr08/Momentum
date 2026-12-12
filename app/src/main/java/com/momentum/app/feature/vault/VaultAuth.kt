package com.momentum.app.feature.vault

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.WindowManager
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import javax.crypto.Cipher

internal fun Context.findFragmentActivity(): FragmentActivity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is FragmentActivity) return current
        current = current.baseContext
    }
    return null
}

/** Face, fingerprint or screen lock: whatever the phone offers, to open the list. */
private const val UNLOCK_AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

/** Showing a password needs a secure check that can unlock the key. */
private val REVEAL_AUTHENTICATORS =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) BIOMETRIC_STRONG or DEVICE_CREDENTIAL else BIOMETRIC_STRONG

enum class VaultAvailability { READY, NO_SCREEN_LOCK }

internal fun vaultAvailability(context: Context): VaultAvailability =
    if (BiometricManager.from(context).canAuthenticate(UNLOCK_AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS) {
        VaultAvailability.READY
    } else {
        VaultAvailability.NO_SCREEN_LOCK
    }

private fun prompt(
    activity: FragmentActivity,
    onSuccess: (BiometricPrompt.AuthenticationResult) -> Unit,
    onError: (String?) -> Unit,
) = BiometricPrompt(
    activity,
    ContextCompat.getMainExecutor(activity),
    object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess(result)

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            val cancelled = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                errorCode == BiometricPrompt.ERROR_CANCELED
            onError(if (cancelled) null else errString.toString())
        }
    },
)

internal fun showUnlockPrompt(activity: FragmentActivity, onSuccess: () -> Unit, onError: (String?) -> Unit) {
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Unlock Passwords")
        .setSubtitle("Look at your phone, or use your fingerprint or PIN")
        .setAllowedAuthenticators(UNLOCK_AUTHENTICATORS)
        .build()
    prompt(activity, { onSuccess() }, onError).authenticate(info)
}

internal fun showRevealPrompt(
    activity: FragmentActivity,
    cipher: Cipher,
    onSuccess: (Cipher) -> Unit,
    onError: (String?) -> Unit,
    title: String = "Show password",
) {
    val builder = BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setSubtitle("Verify it's you")
        .setAllowedAuthenticators(REVEAL_AUTHENTICATORS)
    if (REVEAL_AUTHENTICATORS and DEVICE_CREDENTIAL == 0) builder.setNegativeButtonText("Cancel")
    prompt(
        activity,
        { result ->
            val unlocked = result.cryptoObject?.cipher
            if (unlocked != null) onSuccess(unlocked) else onError("Could not verify. Try again.")
        },
        onError,
    ).authenticate(builder.build(), BiometricPrompt.CryptoObject(cipher))
}

private var secureScreens = 0

/** Blocks screenshots and the recent-apps preview while a password screen is visible. */
@Composable
internal fun SecureScreen() {
    val activity = LocalContext.current.findFragmentActivity()
    DisposableEffect(activity) {
        secureScreens++
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            secureScreens--
            if (secureScreens <= 0) {
                secureScreens = 0
                activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }
}
