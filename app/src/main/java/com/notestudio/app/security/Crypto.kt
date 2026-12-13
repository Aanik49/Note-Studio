package com.notestudio.app.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

private const val TRANSFORM = "AES/GCM/NoPadding"
private const val IV_BYTES = 12
private const val TAG_BITS = 128
const val KDF_ITERATIONS = 210_000

/** AES-256-GCM. Output is the IV followed by the sealed bytes; tampering makes [decrypt] throw. */
class Crypto(private val key: () -> SecretKey) {
    fun encrypt(plain: ByteArray, context: String = ""): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORM)
        // The cipher picks the IV: the Android Keystore insists on that.
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(context.toByteArray())
        return cipher.iv + cipher.doFinal(plain)
    }

    fun decrypt(sealed: ByteArray, context: String = ""): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES))
        cipher.updateAAD(context.toByteArray())
        return cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES)
    }

    fun seal(text: String): String = Base64.getEncoder().encodeToString(encrypt(text.toByteArray()))

    fun open(sealed: String): String = String(decrypt(Base64.getDecoder().decode(sealed)))
}

/** The key that protects private notes on this phone. It never leaves the Android Keystore. */
fun deviceKey(alias: String = "private-notes"): SecretKey {
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (store.getKey(alias, null) as SecretKey?)?.let { return it }
    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
    generator.init(
        KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build(),
    )
    return generator.generateKey()
}

fun randomBytes(count: Int) = ByteArray(count).also { SecureRandom().nextBytes(it) }

/** PBKDF2, for the PIN hash and the backup password. */
fun derive(secret: String, salt: ByteArray, iterations: Int = KDF_ITERATIONS): ByteArray =
    SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        .generateSecret(PBEKeySpec(secret.toCharArray(), salt, iterations, 256))
        .encoded

fun passwordKey(password: String, salt: ByteArray, iterations: Int): SecretKey =
    SecretKeySpec(derive(password, salt, iterations), "AES")

fun sha256(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
