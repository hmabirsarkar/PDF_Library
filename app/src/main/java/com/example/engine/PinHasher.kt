package com.example.engine

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Salted PBKDF2-HMAC-SHA256 PIN hasher with constant-time verification.
 * Never stores or compares PINs in plain text.
 */
@Singleton
class PinHasher @Inject constructor() {

    fun generateSalt(bytes: Int = 16): String {
        val raw = ByteArray(bytes)
        SecureRandom().nextBytes(raw)
        return Base64.getEncoder().encodeToString(raw)
    }

    fun hashPin(pin: String, saltBase64: String, iterations: Int = DEFAULT_ITERATIONS): String {
        val salt = Base64.getDecoder().decode(saltBase64)
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance(ALGORITHM)
        val derived = factory.generateSecret(spec).encoded
        spec.clearPassword()
        val digestBase64 = Base64.getEncoder().encodeToString(derived)
        return "$PREFIX$iterations:$digestBase64"
    }

    fun verifyPin(pin: String, saltBase64: String, expectedStoredHash: String): Boolean {
        val parts = expectedStoredHash.split(':')
        val actual = if (parts.size == 3 && parts[0] == "pbkdf2") {
            val iterations = parts[1].toIntOrNull() ?: DEFAULT_ITERATIONS
            hashPin(pin, saltBase64, iterations)
        } else {
            // Backward compatibility with legacy unprefixed 100k-iteration hashes
            val salt = Base64.getDecoder().decode(saltBase64)
            val spec = PBEKeySpec(pin.toCharArray(), salt, LEGACY_ITERATIONS, KEY_LENGTH_BITS)
            val factory = SecretKeyFactory.getInstance(ALGORITHM)
            val derived = factory.generateSecret(spec).encoded
            spec.clearPassword()
            Base64.getEncoder().encodeToString(derived)
        }
        return MessageDigest.isEqual(
            actual.toByteArray(Charsets.UTF_8),
            expectedStoredHash.toByteArray(Charsets.UTF_8)
        )
    }

    companion object {
        private const val ALGORITHM = "PBKDF2WithHmacSHA256"
        private const val DEFAULT_ITERATIONS = 120_000
        private const val LEGACY_ITERATIONS = 100_000
        private const val KEY_LENGTH_BITS = 256
        private const val PREFIX = "pbkdf2:"
    }
}
