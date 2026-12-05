package com.example.stressguard

import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.stressguard.data.AuthRepository
import com.example.stressguard.data.LocalUserData
import com.example.stressguard.data.ShareInvitePreview
import com.example.stressguard.data.SharingRepository
import kotlinx.coroutines.launch

/** Reviews a tapped invitation after authentication, without exposing data to the wrong account. */
class ShareInviteActivity : AppCompatActivity() {
    private lateinit var content: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        content = SharingViews.screen(this, "Dashboard invitation", back = false)
        load()
    }

    private fun load() {
        SharingViews.clear(content)
        val token = PendingInviteStore.get(this)
        if (token == null) {
            unavailable()
            return
        }
        if (AuthRepository.currentUser == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }
        SharingViews.paragraph(content, "Checking your invitation…")
        lifecycleScope.launch {
            val result = runCatching { SharingRepository.preview(token) }
            if (isFinishing || isDestroyed) return@launch
            SharingViews.clear(content)
            result.onSuccess { preview ->
                if (preview == null) unavailable() else showPreview(token, preview)
            }.onFailure {
                SharingViews.heading(content, "Could not load the invitation")
                SharingViews.paragraph(content, "Check your connection and try again.")
                SharingViews.button(content, "Retry", ::load)
                SharingViews.button(content, "Go to my dashboards", ::dismiss)
            }
        }
    }

    private fun showPreview(token: String, preview: ShareInvitePreview) {
        SharingViews.heading(content, "${preview.owner_label} invited you")
        SharingViews.paragraph(content, "You can view their synced stress estimates, heart rate, steps, sleep, seven-day trend, and recorded alerts for ${preview.access_duration_days} days after acceptance.")
        SharingViews.card(content, "Read-only access", "You cannot change their readings. This is not live monitoring. The owner can revoke access at any time, and you can leave.")
        SharingViews.button(content, "Accept invitation") {
            SharingViews.clear(content)
            SharingViews.paragraph(content, "Accepting invitation…")
            lifecycleScope.launch {
                val result = runCatching { SharingRepository.accept(token) }
                result.onSuccess { shareId ->
                    if (shareId == null) unavailable() else {
                        PendingInviteStore.clear(this@ShareInviteActivity)
                        if (!SessionManager.isProfileComplete(this@ShareInviteActivity)) {
                            SessionManager.setViewerHome(this@ShareInviteActivity, true)
                        }
                        startActivity(Intent(this@ShareInviteActivity, SharingActivity::class.java))
                        startActivity(Intent(this@ShareInviteActivity, SharedDashboardActivity::class.java)
                            .putExtra(SharedDashboardActivity.EXTRA_SHARE_ID, shareId))
                        finish()
                    }
                }.onFailure {
                    SharingViews.clear(content)
                    SharingViews.heading(content, "Could not accept")
                    SharingViews.paragraph(content, "Your access has not changed. Try again.")
                    SharingViews.button(content, "Retry", ::load)
                }
            }
        }
        SharingViews.button(content, "Not now", ::dismiss)
    }

    private fun unavailable() {
        SharingViews.clear(content)
        SharingViews.heading(content, "Invitation unavailable")
        SharingViews.paragraph(content, "This link may have expired, been used or cancelled, or it may belong to another email. Sign in with the exact invited email or ask for a new link.")
        SharingViews.button(content, "Sign in with another account", ::switchAccount)
        SharingViews.button(content, "Go to my dashboards", ::dismiss)
    }

    private fun switchAccount() {
        lifecycleScope.launch {
            if (!LocalUserData.clear(this@ShareInviteActivity)) {
                android.widget.Toast.makeText(this@ShareInviteActivity,
                    "Could not clear local data. Please try again.", android.widget.Toast.LENGTH_LONG).show()
                return@launch
            }
            AuthRepository.signOut()
            startActivity(Intent(this@ShareInviteActivity, LoginActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        }
    }

    private fun dismiss() {
        PendingInviteStore.clear(this)
        lifecycleScope.launch {
            startActivity(Intent(this@ShareInviteActivity, PostAuthRouter.nextScreen(this@ShareInviteActivity))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        }
    }
}
