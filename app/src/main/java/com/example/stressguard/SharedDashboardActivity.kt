package com.example.stressguard

import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.stressguard.data.SharedDashboardData
import com.example.stressguard.data.SharingRepository
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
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
        SharingViews.heading(content, "${data.share.owner_label}'s wellness view")
        SharingViews.paragraph(content, "Read-only access until ${date(data.share.access_expires_at)}. This view displays synced history, not live monitoring.")
        SharingViews.button(content, "Refresh readings", ::load)

        SharingViews.heading(content, "Latest synced reading")
        val latest = data.latest
        if (latest == null) {
            SharingViews.paragraph(content, "No readings have synced yet. The owner may be offline or may not have collected data.")
        } else {
            val elevated = latest.label.trim().lowercase().replace('-', '_').replace(' ', '_') in setOf("stressed", "high_stress")
            val label = if (elevated) "Elevated stress estimate" else "No elevated stress detected"
            val detail = "Measured ${date(latest.recorded_at)}\nUploaded ${date(latest.created_at)}"
            val card = SharingViews.card(content, label, detail)
            SharingViews.paragraph(card, "Heart rate: ${latest.heart_rate.toInt()} bpm")
            SharingViews.paragraph(card, "Daily steps: ${latest.daily_steps}")
            SharingViews.paragraph(card, "Sleep used: ${String.format(Locale.getDefault(), "%.1f", latest.sleep_hours)} hours")
            SharingViews.paragraph(content, "Sleep hours may be an assumed value when the owner's phone has no recent sleep record.")
            if (latest.out_of_training_range) SharingViews.paragraph(content, "One or more inputs were outside the model's training range. Interpret this estimate cautiously.")
        }

        SharingViews.heading(content, "Past seven days")
        SharingViews.paragraph(content, "Share of readings marked elevated. A missing day means no synced readings.")
        val byDay = data.week.associateBy { it.day }
        val today = LocalDate.now(ZoneId.of("UTC"))
        for (offset in 6 downTo 0) {
            val day = today.minusDays(offset.toLong())
            val row = byDay[day.toString()]
            val detail = if (row == null || row.reading_count == 0L) "No data" else
                "${row.stressed_count * 100 / row.reading_count}% elevated · ${row.reading_count} readings"
            SharingViews.card(content, day.format(DateTimeFormatter.ofPattern("MMM d")), detail)
        }

        SharingViews.heading(content, "Recorded high-stress alerts")
        if (data.alerts.isEmpty()) SharingViews.paragraph(content, "No high-stress alerts have synced.")
        data.alerts.forEach { SharingViews.card(content, "Alert recorded", date(it.fired_at)) }
        SharingViews.paragraph(content, "StressGuard provides wellness estimates, not a medical diagnosis. Discuss concerning symptoms with a qualified professional.")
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

    private fun date(value: String): String = runCatching {
        DateTimeFormatter.ofPattern("MMM d, yyyy, h:mm a").withZone(ZoneId.systemDefault()).format(Instant.parse(value))
    }.getOrDefault("unknown time")

    companion object { const val EXTRA_SHARE_ID = "share_id" }
}
