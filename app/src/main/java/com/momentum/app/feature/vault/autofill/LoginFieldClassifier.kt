package com.momentum.app.feature.vault.autofill

import android.text.InputType

enum class FieldRole { PASSWORD, USERNAME, OTHER }

/** What we know about one input field, independent of the Android framework classes. */
data class FieldInfo(
    val autofillHints: List<String> = emptyList(),
    val inputType: Int = 0,
    val idEntry: String? = null,
    val hint: String? = null,
    val htmlType: String? = null,
    val htmlName: String? = null,
)

/** Decides whether a field holds a password, a username or something else. */
object LoginFieldClassifier {
    private val passwordHints = setOf("password", "current-password", "new-password", "newpassword")
    private val usernameHints = setOf("username", "emailaddress", "email", "phone", "phonenumber", "tel")
    private val usernameWords = listOf("user", "email", "e-mail", "login", "phone", "mobile", "account")
    private val passwordWords = listOf("password", "passwd", "pwd", "pass")

    fun classify(field: FieldInfo): FieldRole {
        val hints = field.autofillHints.map { it.lowercase().replace("_", "") }
        if (hints.any { it in passwordHints }) return FieldRole.PASSWORD
        if (hints.any { it in usernameHints }) return FieldRole.USERNAME
        if (field.htmlType.equals("password", ignoreCase = true)) return FieldRole.PASSWORD
        if (isPasswordInputType(field.inputType)) return FieldRole.PASSWORD
        if (field.htmlType.equals("email", ignoreCase = true) || field.htmlType.equals("tel", ignoreCase = true)) {
            return FieldRole.USERNAME
        }
        if (isEmailInputType(field.inputType)) return FieldRole.USERNAME
        val words = listOfNotNull(field.idEntry, field.hint, field.htmlName).joinToString(" ").lowercase()
        if (passwordWords.any { it in words }) return FieldRole.PASSWORD
        if (usernameWords.any { it in words }) return FieldRole.USERNAME
        return FieldRole.OTHER
    }

    fun isPasswordInputType(inputType: Int): Boolean {
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return when (inputClass) {
            InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }

    private fun isEmailInputType(inputType: Int): Boolean {
        if (inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
    }

    /** "com.instagram.android" becomes "Instagram" when the real app name is not available. */
    fun nameFromPackage(packageName: String): String {
        val skip = setOf("com", "org", "net", "in", "co", "io", "app", "android", "mobile", "apps", "www", "main")
        val part = packageName.split('.').firstOrNull { it.lowercase() !in skip && it.length > 1 } ?: packageName
        return part.replaceFirstChar { it.uppercase() }
    }

    /**
     * Browsers whose reported web domain we trust. Any other app could put a WebView on screen
     * and claim to be "bank.com", so for those we match only by the app's own package name.
     */
    val trustedBrowsers = setOf(
        "com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.google.android.apps.chrome",
        "org.mozilla.firefox", "org.mozilla.firefox_beta", "org.mozilla.focus",
        "com.brave.browser", "com.microsoft.emmx", "com.sec.android.app.sbrowser",
        "com.opera.browser", "com.duckduckgo.mobile.android", "com.vivaldi.browser",
    )

    /** Which saved logins belong to this screen: a website's domain in a browser, otherwise the app itself. */
    fun sourceFor(packageName: String, webDomain: String?): String =
        if (webDomain != null && packageName in trustedBrowsers) cleanDomain(webDomain) else packageName

    /** "www.example.com" becomes "example.com". */
    fun cleanDomain(domain: String): String = domain.trim().lowercase().removePrefix("www.").removePrefix("m.")
}
