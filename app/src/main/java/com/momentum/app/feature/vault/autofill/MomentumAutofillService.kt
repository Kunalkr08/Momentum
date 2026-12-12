package com.momentum.app.feature.vault.autofill

import android.app.assist.AssistStructure
import android.content.pm.PackageManager
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.widget.RemoteViews
import com.momentum.app.R
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveInfo
import android.service.autofill.SaveRequest
import android.view.autofill.AutofillId
import com.momentum.app.data.vault.VaultCrypto
import com.momentum.app.data.vault.VaultKind
import com.momentum.app.data.vault.VaultRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * When the user is on a login screen in another app or website, Android asks this service
 * about it. We offer the logins saved for that exact app or site (filled only after a face,
 * fingerprint or PIN check), and ask Android to offer "Save to Momentum?" after sign-in.
 */
@AndroidEntryPoint
class MomentumAutofillService : AutofillService() {
    @Inject lateinit var repository: VaultRepository
    @Inject lateinit var crypto: VaultCrypto

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onFillRequest(request: FillRequest, cancellationSignal: CancellationSignal, callback: FillCallback) {
        val structure = request.fillContexts.lastOrNull()?.structure
        if (structure == null || structure.activityComponent.packageName == packageName || !crypto.isDeviceSecure()) {
            callback.onSuccess(null)
            return
        }
        val form = parse(structure)
        val passwordId = form.passwordId
        if (passwordId == null) {
            callback.onSuccess(null)
            return
        }
        val source = LoginFieldClassifier.sourceFor(structure.activityComponent.packageName, form.webDomain)
        val job = scope.launch {
            // Offer saved logins for this exact app or website. Each suggestion is locked:
            // tapping it asks for face, fingerprint or PIN before anything is pasted.
            val logins = runCatching { repository.loginsFor(source) }.getOrDefault(emptyList())
            val response = FillResponse.Builder()
            logins.forEachIndexed { index, login ->
                val presentation = RemoteViews(packageName, R.layout.autofill_suggestion).apply {
                    setTextViewText(R.id.autofill_title, login.label)
                    setTextViewText(R.id.autofill_subtitle, login.username.ifBlank { "Saved password" })
                }
                @Suppress("DEPRECATION")
                val dataset = Dataset.Builder(presentation).apply {
                    setValue(passwordId, null)
                    form.usernameId?.let { setValue(it, null) }
                    setAuthentication(
                        AutofillUnlockActivity.intentSender(
                            this@MomentumAutofillService, login.id, form.usernameId, passwordId,
                            requestCode = (login.id.hashCode() * 31) + index,
                        ),
                    )
                }.build()
                response.addDataset(dataset)
            }
            var type = SaveInfo.SAVE_DATA_TYPE_PASSWORD
            if (form.usernameId != null) type = type or SaveInfo.SAVE_DATA_TYPE_USERNAME
            val saveInfo = SaveInfo.Builder(type, arrayOf(passwordId))
                .apply { form.usernameId?.let { setOptionalIds(arrayOf(it)) } }
                .setFlags(SaveInfo.FLAG_SAVE_ON_ALL_VIEWS_INVISIBLE)
                .build()
            if (!cancellationSignal.isCanceled) callback.onSuccess(response.setSaveInfo(saveInfo).build())
        }
        cancellationSignal.setOnCancelListener { job.cancel() }
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        val structure = request.fillContexts.lastOrNull()?.structure
        val form = structure?.let(::parse)
        val password = form?.password
        if (structure == null || password.isNullOrEmpty()) {
            callback.onFailure("Momentum couldn't find a password to save.")
            return
        }
        val appPackage = structure.activityComponent.packageName
        val source = LoginFieldClassifier.sourceFor(appPackage, form.webDomain)
        val domain = source.takeIf { it != appPackage }
        val label = domain ?: appLabel(appPackage)
        val kind = if (domain != null) VaultKind.WEBSITE else VaultKind.APP
        scope.launch {
            runCatching {
                repository.save(
                    label = label,
                    source = source,
                    kind = kind,
                    username = form.username.orEmpty(),
                    password = password,
                    savedAutomatically = true,
                )
            }.onSuccess { callback.onSuccess() }
                .onFailure { callback.onFailure(it.message ?: "Momentum couldn't save this password.") }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun appLabel(appPackage: String): String = try {
        val info = packageManager.getApplicationInfo(appPackage, 0)
        packageManager.getApplicationLabel(info).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        LoginFieldClassifier.nameFromPackage(appPackage)
    }

    private class LoginForm {
        var passwordId: AutofillId? = null
        var password: String? = null
        var usernameId: AutofillId? = null
        var username: String? = null
        var lastTextId: AutofillId? = null
        var lastText: String? = null
        var webDomain: String? = null
    }

    private fun parse(structure: AssistStructure): LoginForm {
        val form = LoginForm()
        for (index in 0 until structure.windowNodeCount) {
            visit(structure.getWindowNodeAt(index).rootViewNode, form)
        }
        if (form.usernameId == null && form.passwordId != null) {
            form.usernameId = form.lastTextId
            form.username = form.lastText
        }
        return form
    }

    private fun visit(node: AssistStructure.ViewNode, form: LoginForm) {
        node.webDomain?.takeIf { it.isNotBlank() }?.let { form.webDomain = it }
        val id = node.autofillId
        if (id != null && node.autofillType == android.view.View.AUTOFILL_TYPE_TEXT) {
            val info = FieldInfo(
                autofillHints = node.autofillHints?.toList().orEmpty(),
                inputType = node.inputType,
                idEntry = node.idEntry,
                hint = node.hint,
                htmlType = node.htmlInfo?.attributes?.firstOrNull { it.first == "type" }?.second,
                htmlName = node.htmlInfo?.attributes?.firstOrNull { it.first == "name" }?.second,
            )
            val value = node.autofillValue?.takeIf { it.isText }?.textValue?.toString() ?: node.text?.toString()
            when (LoginFieldClassifier.classify(info)) {
                FieldRole.PASSWORD -> if (form.passwordId == null) {
                    form.passwordId = id
                    form.password = value
                }
                FieldRole.USERNAME -> if (form.usernameId == null) {
                    form.usernameId = id
                    form.username = value
                }
                FieldRole.OTHER -> if (form.passwordId == null) {
                    form.lastTextId = id
                    form.lastText = value
                }
            }
        }
        for (child in 0 until node.childCount) visit(node.getChildAt(child), form)
    }
}
