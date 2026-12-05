package com.example.stressguard

import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.stressguard.data.AuthRepository
import com.example.stressguard.data.LocalUserData
import com.example.stressguard.data.SharingOverview
import com.example.stressguard.data.SharingRepository
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

/** Native sharing management for owners and a watch-free home for invited viewers. */
class SharingActivity : AppCompatActivity() {
    private lateinit var content: LinearLayout
    private val hasTrackingProfile get() = SessionManager.isProfileComplete(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        content = SharingViews.screen(this, if (hasTrackingProfile) "Sharing" else "Shared with me", hasTrackingProfile)
    }

    override fun onResume() {
        super.onResume()
        if (AuthRepository.currentUser == null) {
            startActivity(Intent(this, LoginActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            finish()
            return
        }
        load()
    }

    private fun load() {
        SharingViews.clear(content)
        SharingViews.paragraph(content, "Loading sharing…")
        lifecycleScope.launch {
            val result = runCatching { SharingRepository.overview() }
            if (isFinishing || isDestroyed) return@launch
            SharingViews.clear(content)
            result.onSuccess(::render).onFailure {
                SharingViews.heading(content, "Sharing is unavailable")
                SharingViews.paragraph(content, "Check your connection and try again. Your access has not changed.")
                SharingViews.button(content, "Retry", ::load)
            }
        }
    }

    private fun render(data: SharingOverview) {
        val now = Instant.now()
        val received = data.received.filter { it.revoked_at == null && later(it.access_expires_at, now) }
        val owned = data.owned.filter { it.revoked_at == null && later(it.access_expires_at, now) }
        val pending = data.invites.filter { it.accepted_at == null && it.revoked_at == null && later(it.invite_expires_at, now) }

        if (hasTrackingProfile) {
            SharingViews.paragraph(content, "Choose who can view your synced stress and wellness readings. You can stop access at any time.")
            SharingViews.button(content, "Invite someone", {
                startActivity(Intent(this, CreateShareInviteActivity::class.java))
            })
        } else {
            SharingViews.paragraph(content, "Read-only views of dashboards shared with you. A smartwatch is not needed.")
        }

        SharingViews.heading(content, "Shared with me")
        if (received.isEmpty()) SharingViews.paragraph(content, "No active shared dashboards yet. Open an invitation link sent to your email to get started.")
        received.forEach { share ->
            val card = SharingViews.card(content, share.owner_label, "Read-only access until ${date(share.access_expires_at)}")
            SharingViews.button(card, "Open dashboard") {
                startActivity(Intent(this, SharedDashboardActivity::class.java).putExtra(SharedDashboardActivity.EXTRA_SHARE_ID, share.id))
            }
            SharingViews.button(card, "Leave this share") {
                confirm("Leave this dashboard?", "You will need a new invitation to see it again.") {
                    change { SharingRepository.leaveShare(share.id) }
                }
            }
        }

        if (hasTrackingProfile) {
            SharingViews.heading(content, "People with access")
            if (owned.isEmpty()) SharingViews.paragraph(content, "Nobody currently has access to your dashboard.")
            owned.forEach { share ->
                val card = SharingViews.card(content, share.viewer_email, "${relationship(share.relationship)} · Until ${date(share.access_expires_at)}")
                SharingViews.button(card, "Revoke access") {
                    confirm("Revoke access?", "${share.viewer_email} will no longer be able to open your readings.") {
                        change { SharingRepository.revokeShare(share.id) }
                    }
                }
            }

            SharingViews.heading(content, "Pending invitations")
            if (pending.isEmpty()) SharingViews.paragraph(content, "No invitations are waiting for acceptance.")
            pending.forEach { invite ->
                val card = SharingViews.card(content, invite.recipient_email, "Link expires ${date(invite.invite_expires_at)}. A lost link cannot be shown again.")
                SharingViews.button(card, "Cancel invitation") {
                    confirm("Cancel this invitation?", "The link will stop working.") {
                        change { SharingRepository.cancelInvite(invite.id) }
                    }
                }
            }
        } else {
            SharingViews.heading(content, "Your account")
            SharingViews.button(content, "Set up my own tracking") {
                SessionManager.setViewerHome(this, false)
                startActivity(Intent(this, ProfileSetupActivity::class.java))
            }
            SharingViews.button(content, "Sign out") { signOut() }
        }
    }

    private fun confirm(title: String, message: String, onConfirm: () -> Unit) {
        MaterialAlertDialogBuilder(this).setTitle(title).setMessage(message)
            .setNegativeButton("Cancel", null).setPositiveButton("Continue") { _, _ -> onConfirm() }.show()
    }

    private fun change(action: suspend () -> Boolean) {
        lifecycleScope.launch {
            val changed = runCatching { action() }.getOrDefault(false)
            if (changed) load() else MaterialAlertDialogBuilder(this@SharingActivity)
                .setMessage("That change could not be completed. Try again.").setPositiveButton("OK", null).show()
        }
    }

    private fun signOut() {
        confirm("Sign out?", "You can sign in again with the same account to see your shared dashboards.") {
            lifecycleScope.launch {
                if (!LocalUserData.clear(this@SharingActivity)) {
                    MaterialAlertDialogBuilder(this@SharingActivity)
                        .setMessage("Could not clear local data. You are still signed in. Please try again.")
                        .setPositiveButton("OK", null).show()
                    return@launch
                }
                AuthRepository.signOut()
                startActivity(Intent(this@SharingActivity, LoginActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                finish()
            }
        }
    }

    private fun relationship(value: String) = if (value == "clinician") "Clinician" else "Family or caregiver"

    private fun later(value: String, now: Instant): Boolean = runCatching { Instant.parse(value).isAfter(now) }.getOrDefault(false)

    private fun date(value: String): String = runCatching {
        DateTimeFormatter.ofPattern("MMM d, yyyy, h:mm a").withZone(ZoneId.systemDefault()).format(Instant.parse(value))
    }.getOrDefault("unknown")
}
