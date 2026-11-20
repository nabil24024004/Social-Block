package com.neosparkx.socialblock.blocker

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.neosparkx.socialblock.MainActivity

/**
 * Handles android.intent.action.APPLICATION_PREFERENCES (app hibernation / permission review entry point).
 */
class UnusedAppSettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra("open_tab", "profile")
            }
        )
        finish()
    }
}
