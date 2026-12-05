package com.example.stressguard.data

import android.net.Uri
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
data class ShareInviteRow(
    val id: String,
    val recipient_email: String,
    val relationship: String,
    val invite_expires_at: String,
    val access_duration_days: Int,
    val accepted_at: String? = null,
    val revoked_at: String? = null,
)

@Serializable
data class OwnedShareRow(
    val id: String,
    val viewer_email: String,
    val relationship: String,
    val access_expires_at: String,
    val revoked_at: String? = null,
)

@Serializable
data class ReceivedShareRow(
    val id: String,
    val owner_id: String,
    val owner_label: String,
    val relationship: String,
    val access_expires_at: String,
    val revoked_at: String? = null,
)

@Serializable
data class ShareInvitePreview(
    val owner_label: String,
    val relationship: String,
    val access_duration_days: Int,
)

@Serializable
data class SharedPredictionRow(
    val recorded_at: String,
    val created_at: String,
    val label: String,
    val class_index: Int,
    val heart_rate: Double,
    val daily_steps: Int,
    val sleep_hours: Double,
    val out_of_training_range: Boolean,
)

@Serializable
data class SharedAlertRow(val id: Long, val fired_at: String)

@Serializable
data class SharedWeekRow(val day: String, val reading_count: Long, val stressed_count: Long)

@Serializable
data class SharedVitalRow(
    val recorded_at: String,
    val heart_rate: Double,
    val sleep_hours: Double,
    val activity_level: Double,
)

data class SharedVitalDay(
    val day: String,
    val averageHeartRate: Float,
    val averageSleepHours: Float,
    val averageActivityLevel: Float,
)

/** Aggregates only in memory; another person's raw readings are never stored on this phone. */
class SharedVitalRollup {
    private data class Totals(var count: Int = 0, var heart: Double = 0.0, var sleep: Double = 0.0, var activity: Double = 0.0)
    private val days = mutableMapOf<String, Totals>()

    fun add(row: SharedVitalRow) {
        val day = LocalDate.ofInstant(Instant.parse(row.recorded_at), ZoneOffset.UTC).toString()
        val totals = days.getOrPut(day) { Totals() }
        totals.count++
        totals.heart += row.heart_rate
        totals.sleep += row.sleep_hours
        totals.activity += row.activity_level
    }

    fun days(): List<SharedVitalDay> = days.toSortedMap().map { (day, totals) ->
        SharedVitalDay(
            day,
            (totals.heart / totals.count).toFloat(),
            (totals.sleep / totals.count).toFloat(),
            (totals.activity / totals.count).toFloat(),
        )
    }
}

data class SharingOverview(
    val invites: List<ShareInviteRow>,
    val owned: List<OwnedShareRow>,
    val received: List<ReceivedShareRow>,
)

data class SharedDashboardData(
    val share: ReceivedShareRow,
    val latest: SharedPredictionRow?,
    val alerts: List<SharedAlertRow>,
    val week: List<SharedWeekRow>,
    val vitalDays: List<SharedVitalDay>,
)

@Serializable
private data class NewShareInvite(
    val owner_id: String,
    val recipient_email: String,
    val relationship: String,
    val token_hash: String,
    val invite_expires_at: String,
    val access_duration_days: Int,
)

/** The Android client uses the same tables, functions, and RLS grants as the web sharing page. */
object SharingRepository {
    const val INVITE_HOST = "stressguard-web.vercel.app"
    private val json = Json { ignoreUnknownKeys = true }
    private val random = SecureRandom()
    private fun argument(name: String, value: String): JsonObject = buildJsonObject { put(name, value) }

    fun inviteToken(uri: Uri?): String? {
        if (uri?.scheme != "https" || uri.host != INVITE_HOST) return null
        val segments = uri.pathSegments
        return segments.takeIf { it.size == 2 && it[0] == "invite" }
            ?.get(1)?.takeIf { it.matches(Regex("[0-9a-f]{64}")) }
    }

    private fun hash(token: String): String = MessageDigest.getInstance("SHA-256")
        .digest(token.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    suspend fun overview(): SharingOverview {
        val userId = requireNotNull(AuthRepository.currentUser?.id) { "Sign in to use sharing." }
        val client = SupabaseProvider.client
        val invites = client.from("dashboard_share_invites").select(
            Columns.list("id", "recipient_email", "relationship", "invite_expires_at", "access_duration_days", "accepted_at", "revoked_at")
        ) {
            filter { eq("owner_id", userId) }
            order("created_at", Order.DESCENDING)
            limit(30)
        }.decodeList<ShareInviteRow>()
        val owned = client.from("dashboard_shares").select(
            Columns.list("id", "viewer_email", "relationship", "access_expires_at", "revoked_at")
        ) {
            filter { eq("owner_id", userId) }
            order("accepted_at", Order.DESCENDING)
            limit(30)
        }.decodeList<OwnedShareRow>()
        val received = client.from("dashboard_shares").select(
            Columns.list("id", "owner_id", "owner_label", "relationship", "access_expires_at", "revoked_at")
        ) {
            filter { eq("viewer_id", userId) }
            order("accepted_at", Order.DESCENDING)
            limit(30)
        }.decodeList<ReceivedShareRow>()
        return SharingOverview(invites, owned, received)
    }

    suspend fun hasActiveReceivedShare(): Boolean {
        val userId = AuthRepository.currentUser?.id ?: return false
        return SupabaseProvider.client.from("dashboard_shares").select(
            Columns.list("id", "owner_id", "owner_label", "relationship", "access_expires_at", "revoked_at")
        ) {
            filter {
                eq("viewer_id", userId)
                filter("revoked_at", FilterOperator.IS, "null")
                gt("access_expires_at", Instant.now().toString())
            }
            limit(1)
        }.decodeList<ReceivedShareRow>().isNotEmpty()
    }

    suspend fun createInvite(email: String, relationship: String, days: Int): String {
        val userId = requireNotNull(AuthRepository.currentUser?.id) { "Sign in to invite someone." }
        val normalizedEmail = email.trim().lowercase()
        require(CredentialRules.emailProblem(normalizedEmail) == null) { "Enter a valid email address." }
        require(normalizedEmail != AuthRepository.currentUser?.email?.lowercase()) { "You already own your dashboard." }
        require(relationship == "family" || relationship == "clinician")
        require(days == 7 || days == 30)
        val bytes = ByteArray(32).also(random::nextBytes)
        val token = bytes.joinToString("") { "%02x".format(it.toInt() and 0xff) }
        SupabaseProvider.client.from("dashboard_share_invites").insert(
            NewShareInvite(
                owner_id = userId,
                recipient_email = normalizedEmail,
                relationship = relationship,
                token_hash = hash(token),
                invite_expires_at = Instant.now().plusSeconds(48 * 60 * 60).toString(),
                access_duration_days = days,
            )
        )
        return "https://$INVITE_HOST/invite/$token"
    }

    suspend fun preview(token: String): ShareInvitePreview? = json.decodeFromString(
        SupabaseProvider.client.postgrest.rpc("preview_dashboard_share", argument("p_token_hash", hash(token))).data
    )

    suspend fun accept(token: String): String? = json.decodeFromString(
        SupabaseProvider.client.postgrest.rpc("accept_dashboard_share", argument("p_token_hash", hash(token))).data
    )

    suspend fun cancelInvite(id: String): Boolean = json.decodeFromString(
        SupabaseProvider.client.postgrest.rpc("revoke_dashboard_invite", argument("p_invite_id", id)).data
    )

    suspend fun revokeShare(id: String): Boolean = json.decodeFromString(
        SupabaseProvider.client.postgrest.rpc("revoke_dashboard_share", argument("p_share_id", id)).data
    )

    suspend fun leaveShare(id: String): Boolean = json.decodeFromString(
        SupabaseProvider.client.postgrest.rpc("leave_dashboard_share", argument("p_share_id", id)).data
    )

    suspend fun dashboard(id: String): SharedDashboardData? {
        val userId = requireNotNull(AuthRepository.currentUser?.id) { "Sign in to view sharing." }
        val share = SupabaseProvider.client.from("dashboard_shares").select(
            Columns.list("id", "owner_id", "owner_label", "relationship", "access_expires_at", "revoked_at")
        ) {
            filter {
                eq("id", id)
                eq("viewer_id", userId)
                filter("revoked_at", FilterOperator.IS, "null")
                gt("access_expires_at", Instant.now().toString())
            }
        }.decodeSingleOrNull<ReceivedShareRow>() ?: return null
        val latest = SupabaseProvider.client.from("stress_predictions").select(
            Columns.list("recorded_at", "created_at", "label", "class_index", "heart_rate", "daily_steps", "sleep_hours", "out_of_training_range")
        ) {
            filter { eq("user_id", share.owner_id) }
            order("recorded_at", Order.DESCENDING)
            limit(1)
        }.decodeList<SharedPredictionRow>().firstOrNull()
        val alerts = SupabaseProvider.client.from("alert_events").select(Columns.list("id", "fired_at")) {
            filter { eq("user_id", share.owner_id) }
            order("fired_at", Order.DESCENDING)
            limit(5)
        }.decodeList<SharedAlertRow>()
        val week = SupabaseProvider.client.postgrest
            .rpc("shared_weekly_stress", argument("p_share_id", id)).decodeList<SharedWeekRow>()
        return SharedDashboardData(share, latest, alerts, week, vitalTrend(share.owner_id))
    }

    private suspend fun vitalTrend(ownerId: String): List<SharedVitalDay> {
        val cutoff = LocalDate.now(ZoneOffset.UTC).minusDays(6)
            .atStartOfDay().toInstant(ZoneOffset.UTC).toString()
        val rollup = SharedVitalRollup()
        var before: String? = null
        while (true) {
            // A page stays below Supabase's default 1,000-row response cap. The unique
            // (user_id, recorded_at) key makes the timestamp cursor safe across pages.
            val page = SupabaseProvider.client.from("stress_predictions").select(
                Columns.list("recorded_at", "heart_rate", "sleep_hours", "activity_level")
            ) {
                filter {
                    eq("user_id", ownerId)
                    gte("recorded_at", cutoff)
                    before?.let { lt("recorded_at", it) }
                }
                order("recorded_at", Order.DESCENDING)
                limit(500)
            }.decodeList<SharedVitalRow>()
            page.forEach(rollup::add)
            if (page.size < 500) break
            before = page.last().recorded_at
        }
        return rollup.days()
    }
}
