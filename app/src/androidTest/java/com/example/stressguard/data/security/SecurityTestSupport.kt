package com.example.stressguard.data.security

import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry

/** Prevent accidental user-data tests and OEM background suspension of long native migrations. */
internal object SecurityTestSupport {
    private var foregroundStarted = false
    @Synchronized fun startForeground() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        check(context.packageName.endsWith(".securitytest")) { "Use -PsecurityTestBuild=true" }
        if (!foregroundStarted) {
            instrumentation.startActivitySync(Intent().setClassName(context,
                "com.example.stressguard.SecurityTestActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            foregroundStarted = true
        }
    }
}
