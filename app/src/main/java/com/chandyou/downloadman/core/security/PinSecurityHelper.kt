package com.chandyou.downloadman.core.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Salted PBKDF2 hashing, lockout timing, and relock helpers for the optional App PIN lock.
 */
object PinSecurityHelper {
    private const val LEGACY_PBKDF2_ITERATIONS = 12_000
    const val PBKDF2_ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    const val MAX_FAILED_ATTEMPTS = 5
    const val BASE_LOCKOUT_MS = 30_000L
    const val MAX_LOCKOUT_MS = 300_000L
    private val secureRandom = SecureRandom()

    fun isValidPinFormat(pin: String, requiredLength: Int): Boolean {
        val targetLen = if (requiredLength == 6) 6 else 4
        return pin.length == targetLen && pin.all { it in '0'..'9' }
    }

    fun hashPin(pin: String): String {
        val salt = ByteArray(SALT_BYTES).also(secureRandom::nextBytes)
        val derived = deriveKey(pin, salt, PBKDF2_ITERATIONS)
        return "v2$$PBKDF2_ITERATIONS$${salt.toHex()}:${derived.toHex()}"
    }

    fun verifyPin(pin: String, storedHash: String): Boolean {
        if (pin.isBlank() || storedHash.isBlank()) return false
        val iterations: Int
        val payload: String
        if (storedHash.startsWith("v2$")) {
            val segments = storedHash.split('$', limit = 3)
            if (segments.size != 3) return false
            iterations = segments[1].toIntOrNull()?.takeIf { it in 10_000..1_000_000 } ?: return false
            payload = segments[2]
        } else {
            iterations = LEGACY_PBKDF2_ITERATIONS
            payload = storedHash
        }
        val parts = payload.split(':')
        if (parts.size != 2) return false
        val salt = parts[0].fromHexOrNull() ?: return false
        val expected = parts[1].fromHexOrNull() ?: return false
        if (salt.size != SALT_BYTES || expected.isEmpty()) return false
        val actual = deriveKey(pin, salt, iterations)
        return MessageDigest.isEqual(actual, expected)
    }

    fun isLockedOut(lockedUntilMs: Long, nowMs: Long): Boolean = lockedUntilMs > nowMs

    fun computeLockoutUntilMs(failedAttempts: Int, nowMs: Long): Long {
        if (failedAttempts < MAX_FAILED_ATTEMPTS) return 0L
        val over = (failedAttempts - MAX_FAILED_ATTEMPTS).coerceIn(0, 4)
        val multiplier = 1L shl over
        val duration = (BASE_LOCKOUT_MS * multiplier).coerceAtMost(MAX_LOCKOUT_MS)
        return nowMs + duration
    }

    fun shouldRelockAfterStop(
        lockEnabled: Boolean,
        lastStoppedAtMs: Long,
        nowMs: Long,
        timeoutMs: Long,
        isInPipMode: Boolean
    ): Boolean {
        if (!lockEnabled || isInPipMode || lastStoppedAtMs <= 0L) return false
        if (timeoutMs <= 0L) return true
        return (nowMs - lastStoppedAtMs) >= timeoutMs
    }

    private fun deriveKey(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.fromHexOrNull(): ByteArray? {
        if (length % 2 != 0 || isEmpty()) return null
        return ByteArray(length / 2).also { out ->
            for (i in out.indices) {
                val hi = this[i * 2].digitToIntOrNull(16) ?: return null
                val lo = this[i * 2 + 1].digitToIntOrNull(16) ?: return null
                out[i] = ((hi shl 4) or lo).toByte()
            }
        }
    }
}
