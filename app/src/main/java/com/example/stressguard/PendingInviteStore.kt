package com.example.stressguard

import android.content.Context
import android.net.Uri
import com.example.stressguard.data.SharingRepository

/** Keeps a tapped invitation through sign-in and email confirmation. */
object PendingInviteStore {
    private const val PREFS = "pending_dashboard_invite"
    private const val TOKEN = "token"

    fun capture(context: Context, uri: Uri?): Boolean {
        val token = SharingRepository.inviteToken(uri) ?: return false
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(TOKEN, token).apply()
        return true
    }

    fun get(context: Context): String? = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getString(TOKEN, null)?.takeIf { it.matches(Regex("[0-9a-f]{64}")) }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(TOKEN).apply()
    }
}
