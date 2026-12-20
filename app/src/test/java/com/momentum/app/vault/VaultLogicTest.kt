package com.momentum.app.vault

import android.text.InputType
import com.momentum.app.data.vault.PasswordStrength
import com.momentum.app.data.vault.passwordStrength
import com.momentum.app.feature.vault.autofill.FieldInfo
import com.momentum.app.feature.vault.autofill.FieldRole
import com.momentum.app.feature.vault.autofill.LoginFieldClassifier
import org.junit.Assert.assertEquals
import org.junit.Test

class VaultLogicTest {
    @Test
    fun `password strength ratings`() {
        assertEquals(PasswordStrength.WEAK, passwordStrength("abc123"))
        assertEquals(PasswordStrength.WEAK, passwordStrength("password"))
        assertEquals(PasswordStrength.FAIR, passwordStrength("sunshine9"))
        assertEquals(PasswordStrength.STRONG, passwordStrength("Monsoon#Chai_42"))
        assertEquals(PasswordStrength.STRONG, passwordStrength("correcthorsebatterystaple"))
    }

    @Test
    fun `autofill hints decide the role first`() {
        assertEquals(FieldRole.PASSWORD, LoginFieldClassifier.classify(FieldInfo(autofillHints = listOf("password"))))
        assertEquals(FieldRole.USERNAME, LoginFieldClassifier.classify(FieldInfo(autofillHints = listOf("emailAddress"))))
    }

    @Test
    fun `password input types are passwords`() {
        val text = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        val pin = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        assertEquals(FieldRole.PASSWORD, LoginFieldClassifier.classify(FieldInfo(inputType = text)))
        assertEquals(FieldRole.PASSWORD, LoginFieldClassifier.classify(FieldInfo(inputType = pin)))
    }

    @Test
    fun `html and ids are used for web forms`() {
        assertEquals(FieldRole.PASSWORD, LoginFieldClassifier.classify(FieldInfo(htmlType = "password")))
        assertEquals(FieldRole.USERNAME, LoginFieldClassifier.classify(FieldInfo(htmlType = "email")))
        assertEquals(FieldRole.USERNAME, LoginFieldClassifier.classify(FieldInfo(idEntry = "login_username")))
        assertEquals(FieldRole.OTHER, LoginFieldClassifier.classify(FieldInfo(idEntry = "search_box")))
    }

    @Test
    fun `names come from packages and domains`() {
        assertEquals("Instagram", LoginFieldClassifier.nameFromPackage("com.instagram.android"))
        assertEquals("Swiggy", LoginFieldClassifier.nameFromPackage("in.swiggy.android"))
        assertEquals("example.com", LoginFieldClassifier.cleanDomain("WWW.Example.com"))
    }

    @Test
    fun `website logins are matched only inside real browsers`() {
        assertEquals("example.com", LoginFieldClassifier.sourceFor("com.android.chrome", "www.Example.com"))
        // Any other app claiming a web domain (e.g. its own WebView) only gets its own logins.
        assertEquals("com.sketchy.app", LoginFieldClassifier.sourceFor("com.sketchy.app", "bank.com"))
        assertEquals("com.netflix.mediaclient", LoginFieldClassifier.sourceFor("com.netflix.mediaclient", null))
    }
}
