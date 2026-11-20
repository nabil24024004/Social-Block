package com.neosparkx.socialblock.data

import android.content.Context
import android.content.SharedPreferences
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Pure on-device Parental PIN / Passphrase manager using salted SHA-256 + brute-force lockout cooldown.
 * Zero remote/cloud auth dependency.
 */
class ParentalPinManager(
    private val prefs: SharedPreferences,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    data class VerifyResult(
        val success: Boolean,
        val remainingLockoutSeconds: Long = 0L,
        val failedAttempts: Int = 0
    )

    fun isPinConfigured(): Boolean =
        !prefs.getString(KEY_HASH, null).isNullOrEmpty() &&
            !prefs.getString(KEY_SALT, null).isNullOrEmpty()

    fun setPin(pin: String): Boolean {
        val clean = pin.trim()
        if (clean.length < MIN_PIN_LENGTH) return false
        val salt = generateSaltHex()
        val hash = hashPin(clean, salt)
        prefs.edit()
            .putString(KEY_SALT, salt)
            .putString(KEY_HASH, hash)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .apply()
        return true
    }

    fun clearPin(currentPin: String): Boolean {
        val res = verifyPin(currentPin)
        if (!res.success) return false
        prefs.edit()
            .remove(KEY_SALT)
            .remove(KEY_HASH)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .apply()
        return true
    }

    fun getRemainingLockoutSeconds(): Long {
        val until = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
        val now = clock()
        return if (until > now) ((until - now) + 999L) / 1000L else 0L
    }

    fun verifyPin(candidate: String): VerifyResult {
        val remaining = getRemainingLockoutSeconds()
        if (remaining > 0L) {
            return VerifyResult(
                success = false,
                remainingLockoutSeconds = remaining,
                failedAttempts = prefs.getInt(KEY_FAILED_ATTEMPTS, 0)
            )
        }
        val salt = prefs.getString(KEY_SALT, null)
        val storedHash = prefs.getString(KEY_HASH, null)
        if (salt.isNullOrEmpty() || storedHash.isNullOrEmpty()) {
            return VerifyResult(success = true)
        }

        val candidateHash = hashPin(candidate.trim(), salt)
        return if (constantTimeEquals(candidateHash, storedHash)) {
            prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, 0)
                .putLong(KEY_LOCKOUT_UNTIL, 0L)
                .apply()
            VerifyResult(success = true, remainingLockoutSeconds = 0L, failedAttempts = 0)
        } else {
            val attempts = prefs.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
            var lockSec = 0L
            val editor = prefs.edit().putInt(KEY_FAILED_ATTEMPTS, attempts)
            if (attempts >= MAX_ATTEMPTS_BEFORE_LOCKOUT) {
                val multiplier = (attempts - MAX_ATTEMPTS_BEFORE_LOCKOUT + 1).coerceAtMost(5)
                lockSec = BASE_LOCKOUT_SECONDS * multiplier
                editor.putLong(KEY_LOCKOUT_UNTIL, clock() + lockSec * 1000L)
            }
            editor.apply()
            VerifyResult(
                success = false,
                remainingLockoutSeconds = lockSec,
                failedAttempts = attempts
            )
        }
    }

    companion object {
        private const val PREFS_NAME = "socialblock_parental_pin"
        private const val KEY_SALT = "pin_salt"
        private const val KEY_HASH = "pin_hash"
        private const val KEY_FAILED_ATTEMPTS = "pin_failed_attempts"
        private const val KEY_LOCKOUT_UNTIL = "pin_lockout_until_ms"
        const val MIN_PIN_LENGTH = 4
        const val MAX_ATTEMPTS_BEFORE_LOCKOUT = 5
        const val BASE_LOCKOUT_SECONDS = 30L

        private val secureRandom = SecureRandom()

        fun generateSaltHex(): String {
            val bytes = ByteArray(16)
            secureRandom.nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }
        }

        fun hashPin(pin: String, saltHex: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
            // 1000 rounds of salted SHA-256 stretching (fast on mobile, resists offline guessing)
            var current = "$saltHex:$pin:socialblock_v1".toByteArray(Charsets.UTF_8)
            repeat(1000) {
                digest.reset()
                current = digest.digest(current)
            }
            return current.joinToString("") { "%02x".format(it) }
        }

        fun constantTimeEquals(a: String, b: String): Boolean {
            if (a.length != b.length) return false
            var diff = 0
            for (i in a.indices) {
                diff = diff or (a[i].code xor b[i].code)
            }
            return diff == 0
        }
    }
}
