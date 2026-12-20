package com.momentum.app.data.vault

import com.google.gson.Gson
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** An AES-GCM result, base64 encoded, as stored locally and on the server. */
data class SealedBlob(val ciphertext: String, val nonce: String, val keyVersion: Int)

/** The vault key wrapped with a key derived from the user's vault password. Safe to upload. */
data class WrappedVaultKey(
    val wrappedKey: String,
    val nonce: String,
    val salt: String,
    val kdf: String,
    val iterations: Int,
    val keyVersion: Int,
)

/** Everything about a login that syncs. It only ever leaves the phone sealed with the vault key. */
data class VaultEntryPayload(
    val label: String,
    val source: String,
    val kind: String,
    val username: String,
    val password: String,
    val strength: String,
    val savedAutomatically: Boolean,
    val createdAt: Long,
)

class WrongVaultPasswordException : Exception("That vault password isn't right.")

/**
 * End-to-end encryption for synced passwords, using only standard Java crypto so it can be
 * unit tested on the JVM.
 *
 * - Each entry is sealed with AES-256-GCM under a random vault key. The entry id is bound in
 *   as associated data, so a blob can't be swapped onto another entry.
 * - The vault key is wrapped with PBKDF2-HMAC-SHA256 (600,000 iterations) of the vault
 *   password, so the server only ever holds data it cannot decrypt.
 */
object VaultCipher {
    const val KDF = "PBKDF2-HMAC-SHA256"
    const val ITERATIONS = 600_000
    const val KEY_VERSION = 1
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val NONCE_BYTES = 12
    private const val TAG_BITS = 128
    private val random = SecureRandom()
    private val gson = Gson()
    private val encoder = Base64.getEncoder()
    private val decoder = Base64.getDecoder()

    fun newVaultKey(): SecretKey = SecretKeySpec(randomBytes(32), "AES")

    fun keyFromBytes(bytes: ByteArray): SecretKey = SecretKeySpec(bytes, "AES")

    fun sealEntry(key: SecretKey, entryId: String, payload: VaultEntryPayload): SealedBlob =
        seal(key, gson.toJson(payload).toByteArray(StandardCharsets.UTF_8), entryId)

    fun openEntry(key: SecretKey, entryId: String, blob: SealedBlob): VaultEntryPayload =
        gson.fromJson(String(open(key, blob, entryId), StandardCharsets.UTF_8), VaultEntryPayload::class.java)

    fun wrapVaultKey(vaultKey: SecretKey, password: CharArray, iterations: Int = ITERATIONS): WrappedVaultKey {
        val salt = randomBytes(16)
        val sealed = seal(deriveKey(password, salt, iterations), vaultKey.encoded, KDF)
        return WrappedVaultKey(sealed.ciphertext, sealed.nonce, encoder.encodeToString(salt), KDF, iterations, KEY_VERSION)
    }

    fun unwrapVaultKey(wrapped: WrappedVaultKey, password: CharArray): SecretKey {
        require(wrapped.kdf == KDF) { "Unsupported key format." }
        val kek = deriveKey(password, decoder.decode(wrapped.salt), wrapped.iterations)
        return try {
            keyFromBytes(open(kek, SealedBlob(wrapped.wrappedKey, wrapped.nonce, wrapped.keyVersion), KDF))
        } catch (exception: AEADBadTagException) {
            throw WrongVaultPasswordException()
        }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKey {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    private fun seal(key: SecretKey, plaintext: ByteArray, associatedData: String): SealedBlob {
        val nonce = randomBytes(NONCE_BYTES)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(associatedData.toByteArray(StandardCharsets.UTF_8))
        return SealedBlob(encoder.encodeToString(cipher.doFinal(plaintext)), encoder.encodeToString(nonce), KEY_VERSION)
    }

    private fun open(key: SecretKey, blob: SealedBlob, associatedData: String): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, decoder.decode(blob.nonce)))
        cipher.updateAAD(associatedData.toByteArray(StandardCharsets.UTF_8))
        return cipher.doFinal(decoder.decode(blob.ciphertext))
    }

    private fun randomBytes(size: Int) = ByteArray(size).also(random::nextBytes)
}
