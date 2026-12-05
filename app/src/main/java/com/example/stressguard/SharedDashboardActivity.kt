package com.example.stressguard

import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.stressguard.data.SharedDashboardData
import com.example.stressguard.data.SharingRepository
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

/** Read-only remote view. No owner's data is kept in the phone's local history database. */
class SharedDashboardActivity : AppCompatActivity() {
    private lateinit var content: LinearLayout
    private lateinit var shareId: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shareId = intent.getStringExtra(EXTRA_SHARE_ID).orEmpty()
        content = SharingViews.screen(this, "Shared dashboard")
        if (shareId.isBlank()) unavailable()
    }

    override fun onResume() {
        super.onResume()
        if (::content.isInitialized && ::shareId.isInitialized && shareId.isNotBlank()) load()
    }

    private fun load() {
        SharingViews.clear(content)
        SharingViews.paragraph(content, "Loading shared readings…")
        lifecycleScope.launch {
            val result = runCatching { SharingRepository.dashboard(shareId) }
            if (isFinishing || isDestroyed) return@launch
            SharingViews.clear(content)
            result.onSuccess { data -> if (data == null) unavailable() else render(data) }
                .onFailure {
                    SharingViews.heading(content, "Could not load readings")
                    SharingViews.paragraph(content, "Check your connection. No old readings are shown while access cannot be verified.")
                    SharingViews.button(content, "Retry", ::load)
                }
        }
    }

    private fun render(data: SharedDashboardData) {
        SharedDashboardVisuals(this, content).apply {
            overview(data.share, data.latest, ::load)
            stressChart(data.week)
            latestVitals(data.latest)
            vitalCharts(data.vitalDays)
            alerts(data.alerts)
        }
        SharingViews.paragraph(content, "Synced wellness estimates are not live monitoring or a medical diagnosis. Discuss concerning symptoms with a qualified professional.")
        SharingViews.button(content, "Leave this share") {
            MaterialAlertDialogBuilder(this).setTitle("Leave this dashboard?")
                .setMessage("You will need a new invitation to see it again.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Leave") { _, _ ->
                    lifecycleScope.launch {
                        val left = runCatching { SharingRepository.leaveShare(shareId) }.getOrDefault(false)
                        if (left) finish() else load()
                    }
                }.show()
        }
    }

    private fun unavailable() {
        SharingViews.clear(content)
        SharingViews.heading(content, "Shared view unavailable")
        SharingViews.paragraph(content, "The owner may have revoked access, or the access period has ended.")
        SharingViews.button(content, "Back to sharing", ::finish)
    }

    companion object { const val EXTRA_SHARE_ID = "share_id" }
}
