package com.neosparkx.socialblock.blocker

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import com.neosparkx.socialblock.MainActivity

/**
 * Separate-process (:restart) helper that cleanly restarts MainActivity after privacy/account-slot resets.
 */
class PrivacyRestartActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mainPid = intent.getIntExtra(EXTRA_MAIN_PID, -1)
        if (mainPid > 0) {
            runCatching { Process.killProcess(mainPid) }
        }
        Handler(Looper.getMainLooper()).postDelayed({
            val relaunch = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            startActivity(relaunch)
            finish()
            Process.killProcess(Process.myPid())
        }, 250L)
    }

    companion object {
        const val EXTRA_MAIN_PID = "extra_main_pid"
    }
}
