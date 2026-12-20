package com.momentum.app.vault

import com.momentum.app.data.vault.VaultCipher
import com.momentum.app.data.vault.VaultEntryPayload
import com.momentum.app.data.vault.WrongVaultPasswordException
import java.util.Base64
import javax.crypto.AEADBadTagException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test

class VaultCipherTest {
    private val payload = VaultEntryPayload(
        label = "Instagram", source = "com.instagram.android", kind = "APP", username = "kunal",
        password = "Monsoon#Chai_42", strength = "STRONG", savedAutomatically = true, createdAt = 1_700_000_000_000,
    )

    @Test
    fun `sealed entries open with the same key and id`() {
        val key = VaultCipher.newVaultKey()
        val blob = VaultCipher.sealEntry(key, "entry-1", payload)
        assertEquals(payload, VaultCipher.openEntry(key, "entry-1", blob))
    }

    @Test
    fun `ciphertext never contains the password or username`() {
        val blob = VaultCipher.sealEntry(VaultCipher.newVaultKey(), "entry-1", payload)
        val raw = String(Base64.getDecoder().decode(blob.ciphertext), Charsets.ISO_8859_1)
        assertFalse(raw.contains("Monsoon"))
        assertFalse(raw.contains("kunal"))
        assertFalse(blob.ciphertext.contains("Monsoon"))
    }

    @Test
    fun `each seal uses a fresh nonce`() {
        val key = VaultCipher.newVaultKey()
        assertNotEquals(VaultCipher.sealEntry(key, "a", payload).nonce, VaultCipher.sealEntry(key, "a", payload).nonce)
    }

    @Test(expected = AEADBadTagException::class)
    fun `a blob moved onto another entry does not open`() {
        val key = VaultCipher.newVaultKey()
        VaultCipher.openEntry(key, "entry-2", VaultCipher.sealEntry(key, "entry-1", payload))
    }

    @Test(expected = AEADBadTagException::class)
    fun `a tampered blob does not open`() {
        val key = VaultCipher.newVaultKey()
        val blob = VaultCipher.sealEntry(key, "entry-1", payload)
        val bytes = Base64.getDecoder().decode(blob.ciphertext).also { it[3] = (it[3].toInt() xor 1).toByte() }
        VaultCipher.openEntry(key, "entry-1", blob.copy(ciphertext = Base64.getEncoder().encodeToString(bytes)))
    }

    @Test(expected = AEADBadTagException::class)
    fun `another key cannot open an entry`() {
        val blob = VaultCipher.sealEntry(VaultCipher.newVaultKey(), "entry-1", payload)
        VaultCipher.openEntry(VaultCipher.newVaultKey(), "entry-1", blob)
    }

    @Test
    fun `vault key unwraps with the right password`() {
        val key = VaultCipher.newVaultKey()
        val wrapped = VaultCipher.wrapVaultKey(key, "correct horse battery".toCharArray(), iterations = 1_000)
        assertEquals("PBKDF2-HMAC-SHA256", wrapped.kdf)
        assertArrayEquals(key.encoded, VaultCipher.unwrapVaultKey(wrapped, "correct horse battery".toCharArray()).encoded)
    }

    @Test(expected = WrongVaultPasswordException::class)
    fun `vault key does not unwrap with a wrong password`() {
        val wrapped = VaultCipher.wrapVaultKey(VaultCipher.newVaultKey(), "correct horse battery".toCharArray(), iterations = 1_000)
        VaultCipher.unwrapVaultKey(wrapped, "wrong password!!".toCharArray())
    }

    @Test
    fun `default wrapping uses 600k iterations`() {
        assertEquals(600_000, VaultCipher.ITERATIONS)
    }
}
