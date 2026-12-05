package com.example.stressguard

import android.app.Activity
import android.os.Bundle
import android.view.WindowManager
import android.widget.TextView

/** Only compiled with -PsecurityTestBuild=true, never into the installed user's app. */
class SecurityTestActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= 27) {
            // Only a blank dummy-data test screen; the underlying device remains locked.
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(TextView(this).apply {
            text = "StressGuard security tests\n\nUsing a separate app with dummy data."
            textSize = 22f
            setPadding(32, 100, 32, 32)
        })
    }
}
