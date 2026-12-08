package com.sortr.desktop.data

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class VaultCryptoException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * The PC vault's encryption, the same building blocks as the phone's: AES-256-GCM, a random key
 * for every photo, and PBKDF2-HMAC-SHA256 to turn the password into a key.
 *
 * - **Key file** (`key.bin`): `SORTRVK1` | iterations i32 | salt (16) | IV (12) | the 32-byte
 *   vault key encrypted with the password key. The header is authenticated with it, so a wrong
 *   password, or any change to the file, fails to open it. The password itself is never stored.
 * - **Photo files** (`.svf`, thumbnails `.svt`): the phone's layout, `SVF1` | IV (12) |
 *   ciphertext with its tag, with `SVF1` authenticated.
 * - **Photo keys**: each photo's key is kept in the database encrypted with the vault key, so
 *   deleting a photo's row leaves any leftover file unreadable.
 *
 * Plaintext is only ever in memory, and is only handed over once its tag has been checked.
 */
object VaultCrypto {
    const val KEY_BYTES = 32
    const val ITERATIONS = 600_000
    private const val IV_BYTES = 12
    private const val SALT_BYTES = 16
    private const val TAG_BITS = 128
    private val FILE_MAGIC = "SVF1".toByteArray(Charsets.US_ASCII)
    private val KEY_MAGIC = "SORTRVK1".toByteArray(Charsets.US_ASCII)
    private val random = SecureRandom()

    fun newKey(): ByteArray = ByteArray(KEY_BYTES).also(random::nextBytes)

    /** [plain] encrypted with [key] in the phone's vault-file layout. */
    fun encrypt(plain: ByteArray, key: ByteArray): ByteArray {
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val sealed = cipher(Cipher.ENCRYPT_MODE, key, iv, FILE_MAGIC).doFinal(plain)
        return FILE_MAGIC + iv + sealed
    }

    /** Opens what [encrypt] made. Throws [VaultCryptoException] for a wrong key or a changed file. */
    fun decrypt(data: ByteArray, key: ByteArray): ByteArray {
        if (data.size < FILE_MAGIC.size + IV_BYTES + TAG_BITS / 8 || !data.copyOfRange(0, FILE_MAGIC.size).contentEquals(FILE_MAGIC)) {
            throw VaultCryptoException("Not a vault file")
        }
        val iv = data.copyOfRange(FILE_MAGIC.size, FILE_MAGIC.size + IV_BYTES)
        return try {
            cipher(Cipher.DECRYPT_MODE, key, iv, FILE_MAGIC).doFinal(data, FILE_MAGIC.size + IV_BYTES, data.size - FILE_MAGIC.size - IV_BYTES)
        } catch (e: GeneralSecurityException) {
            throw VaultCryptoException("Vault file failed authentication", e)
        }
    }

    /** Writes [vaultKey] locked with [password], replacing the file in one step. */
    fun writeKeyFile(file: File, vaultKey: ByteArray, password: CharArray, iterations: Int = ITERATIONS) {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val header = ByteArrayOutputStream().apply {
            DataOutputStream(this).run {
                write(KEY_MAGIC)
                writeInt(iterations)
                write(salt)
            }
        }.toByteArray()
        val passwordKey = passwordKey(password, salt, iterations)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val sealed = Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.ENCRYPT_MODE, passwordKey, GCMParameterSpec(TAG_BITS, iv))
            updateAAD(header)
            doFinal(vaultKey)
        }
        file.parentFile?.mkdirs()
        val part = File(file.parentFile, "${file.name}.part")
        part.writeBytes(header + iv + sealed)
        Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    /** The vault key, or null if [password] is wrong. Throws [VaultCryptoException] if the file isn't a key file. */
    fun readKeyFile(file: File, password: CharArray): ByteArray? {
        val bytes = file.readBytes()
        val headerSize = KEY_MAGIC.size + 4 + SALT_BYTES
        if (bytes.size != headerSize + IV_BYTES + KEY_BYTES + TAG_BITS / 8 || !bytes.copyOfRange(0, KEY_MAGIC.size).contentEquals(KEY_MAGIC)) {
            throw VaultCryptoException("Not a vault key file")
        }
        val header = bytes.copyOfRange(0, headerSize)
        val iterations = ByteBuffer.wrap(bytes, KEY_MAGIC.size, 4).int
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) throw VaultCryptoException("Not a vault key file")
        val salt = bytes.copyOfRange(KEY_MAGIC.size + 4, headerSize)
        val iv = bytes.copyOfRange(headerSize, headerSize + IV_BYTES)
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").run {
                init(Cipher.DECRYPT_MODE, passwordKey(password, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
                updateAAD(header)
                doFinal(bytes, headerSize + IV_BYTES, bytes.size - headerSize - IV_BYTES)
            }
        } catch (e: GeneralSecurityException) {
            null
        }
    }

    fun passwordKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKey {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BYTES * 8)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    private fun cipher(mode: Int, key: ByteArray, iv: ByteArray, aad: ByteArray): Cipher {
        require(key.size == KEY_BYTES) { "Vault keys are $KEY_BYTES bytes" }
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
            updateAAD(aad)
        }
    }

    const val MIN_ITERATIONS = 1_000
    const val MAX_ITERATIONS = 10_000_000
}
