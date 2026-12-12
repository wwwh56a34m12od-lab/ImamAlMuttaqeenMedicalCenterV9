package com.imam.muttaqeen.v9.core.security

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * PBKDF2-HMAC-SHA256 password hashing with a unique random salt per password.
 * Stored format: pbkdf2$iterations$base64(salt)$base64(hash)
 */
object PasswordHasher {
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_LENGTH_BYTES = 16
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private val random = SecureRandom()

    fun hash(password: String): String {
        val salt = ByteArray(SALT_LENGTH_BYTES).also(random::nextBytes)
        val derived = derive(password, salt, ITERATIONS, KEY_LENGTH_BITS)
        return listOf(
            "pbkdf2",
            ITERATIONS.toString(),
            Base64.encodeToString(salt, Base64.NO_WRAP),
            Base64.encodeToString(derived, Base64.NO_WRAP),
        ).joinToString(separator = "\$")
    }

    fun verify(password: String, stored: String): Boolean {
        return try {
            val parts = stored.split('$')
            if (parts.size != 4 || parts[0] != "pbkdf2") return false
            val iterations = parts[1].toInt()
            if (iterations !in 10_000..2_000_000) return false
            val salt = Base64.decode(parts[2], Base64.NO_WRAP)
            val expected = Base64.decode(parts[3], Base64.NO_WRAP)
            if (salt.size !in 8..64 || expected.size != KEY_LENGTH_BITS / 8) return false
            val actual = derive(password, salt, iterations, expected.size * 8)
            MessageDigest.isEqual(expected, actual)
        } catch (_: Exception) {
            false
        }
    }

    private fun derive(password: String, salt: ByteArray, iterations: Int, keyLengthBits: Int): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, keyLengthBits)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}