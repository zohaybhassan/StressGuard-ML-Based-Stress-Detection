package com.example.stressguard

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.stressguard.data.AuthRepository
import com.example.stressguard.data.SupabaseConfig
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Splash router.
 *
 * Waits for the Supabase client to finish restoring a stored session before deciding where to
 * go. Reading the session synchronously here would send a signed-in user to the login screen,
 * because restoring from storage (and refreshing an expired token) has not finished yet.
 */
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        if (BuildConfig.DEBUG) {
            TimeThemeManager.setDebugPreview(intent.getStringExtra(EXTRA_THEME_PREVIEW))
            TimeThemeManager.applyCurrentTheme()
        }
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        PendingInviteStore.capture(this, intent?.data)

        // Without configuration there is no session to wait for; let LoginActivity explain.
        if (!SupabaseConfig.isBackendConfigured) {
            route(LoginActivity::class.java)
            return
        }

        lifecycleScope.launch {
            val signedIn = AuthRepository.sessionStatus
                .first { it !is SessionStatus.Initializing } is SessionStatus.Authenticated

            if (!signedIn) {
                route(LoginActivity::class.java)
                return@launch
            }

            // Shared with LoginActivity and SetPasswordActivity, so the same user cannot get a
            // different destination depending on which door they came through.
            route(PostAuthRouter.nextScreen(this@MainActivity))
        }
    }

    private fun route(destination: Class<*>) {
        startActivity(Intent(this, destination))
        finish()
    }

    companion object {
        const val EXTRA_THEME_PREVIEW = "stressguard_theme_preview"
    }
}
