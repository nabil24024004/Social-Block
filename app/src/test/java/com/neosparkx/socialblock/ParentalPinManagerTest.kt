package com.neosparkx.socialblock

import android.content.SharedPreferences
import com.neosparkx.socialblock.data.ParentalPinManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentalPinManagerTest {

    private class InMemoryPrefs : SharedPreferences {
        val map = LinkedHashMap<String, Any?>()
        override fun getAll(): MutableMap<String, *> = map
        override fun getString(key: String?, defValue: String?): String? = map[key] as? String ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
        override fun getInt(key: String?, defValue: Int): Int = map[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = map[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = map[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = map.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            override fun putString(k: String?, v: String?) = apply { if (k != null) map[k] = v }
            override fun putStringSet(k: String?, v: MutableSet<String>?) = this
            override fun putInt(k: String?, v: Int) = apply { if (k != null) map[k] = v }
            override fun putLong(k: String?, v: Long) = apply { if (k != null) map[k] = v }
            override fun putFloat(k: String?, v: Float) = apply { if (k != null) map[k] = v }
            override fun putBoolean(k: String?, v: Boolean) = apply { if (k != null) map[k] = v }
            override fun remove(k: String?) = apply { map.remove(k) }
            override fun clear() = apply { map.clear() }
            override fun commit(): Boolean = true
            override fun apply() = Unit
        }
    }

    @Test
    fun pinSetupVerificationAndLockoutCooldown() {
        var nowMs = 1_000_000L
        val mgr = ParentalPinManager(InMemoryPrefs()) { nowMs }

        assertFalse(mgr.isPinConfigured())
        assertFalse(mgr.setPin("12")) // too short
        assertTrue(mgr.setPin("4829"))
        assertTrue(mgr.isPinConfigured())

        // Correct PIN passes
        assertTrue(mgr.verifyPin("4829").success)

        // 5 wrong attempts trigger 30s lockout
        repeat(4) { idx ->
            val r = mgr.verifyPin("0000")
            assertFalse(r.success)
            assertEquals(0L, r.remainingLockoutSeconds)
            assertEquals(idx + 1, r.failedAttempts)
        }
        val locked = mgr.verifyPin("0000")
        assertFalse(locked.success)
        assertEquals(30L, locked.remainingLockoutSeconds)

        // Even correct PIN is blocked during cooldown
        val blockedEvenCorrect = mgr.verifyPin("4829")
        assertFalse(blockedEvenCorrect.success)
        assertTrue(blockedEvenCorrect.remainingLockoutSeconds > 0L)

        // Advance clock past 30s lockout -> correct PIN succeeds again
        nowMs += 31_000L
        assertTrue(mgr.verifyPin("4829").success)

        // Clear PIN requires valid PIN
        assertFalse(mgr.clearPin("9999"))
        assertTrue(mgr.clearPin("4829"))
        assertFalse(mgr.isPinConfigured())
    }
}
