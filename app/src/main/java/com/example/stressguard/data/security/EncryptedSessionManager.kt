package com.example.stressguard.data.security

import android.content.Context
import android.util.Log
import io.github.jan.supabase.auth.SessionManager
import io.github.jan.supabase.auth.user.UserSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** Supabase 3.1.4-compatible persistence, including a verified migration of its old store. */
internal class EncryptedSessionManager(
    context: Context,
    supabaseUrl: String,
    storageName: String = "StressGuardEncryptedAuth",
    keyAlias: String = "StressGuard.Auth.v1",
) : SessionManager {
    private val encrypted = context.getSharedPreferences(storageName, Context.MODE_PRIVATE)
    private val legacy = context.getSharedPreferences("${context.packageName}_preferences", Context.MODE_PRIVATE)
    // The pinned SDK strips the scheme before applying createDefaultSettingsKey.
    internal val sessionKey = "sb-${supabaseUrl.substringAfter("://").removeSuffix("/").replace('/', '-').replace('.', '-')}-session"
    private val cipher = KeystoreStringCipher(keyAlias)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    override suspend fun saveSession(session: UserSession) = withContext(Dispatchers.IO) {
        synchronized(storageLock) {
            writeVerified(json.encodeToString(UserSession.serializer(), session))
            removeLegacy()
        }
    }

    override suspend fun loadSession(): UserSession? = withContext(Dispatchers.IO) {
        synchronized(storageLock) {
            try {
                val stored = encrypted.getString(sessionKey, null)
                val plaintext = if (stored != null) {
                    // A broken encrypted record must never fall back to a stale plaintext token.
                    cipher.decrypt(stored, sessionKey).also { removeLegacy() }
                } else {
                    val old = legacy.getString(sessionKey, null) ?: legacy.getString("session", null)
                        ?: return@synchronized null
                    writeVerified(old)
                    removeLegacy()
                    old
                }
                json.decodeFromString(UserSession.serializer(), plaintext)
            } catch (_: Exception) {
                // Neither tokens, serialized JSON nor parser exceptions belong in Logcat.
                Log.w("AUTH_STORAGE", "Stored session could not be restored")
                null
            }
        }
    }

    override suspend fun deleteSession() = withContext(Dispatchers.IO) {
        synchronized(storageLock) {
            // Remove the old store first: interruption cannot resurrect it after encrypted deletion.
            removeLegacy()
            check(encrypted.edit().remove(sessionKey).commit()) { "Could not remove stored session" }
        }
    }

    private fun writeVerified(plaintext: String) {
        val ciphertext = cipher.encrypt(plaintext, sessionKey)
        check(encrypted.edit().putString(sessionKey, ciphertext).commit()) { "Could not save encrypted session" }
        check(cipher.decrypt(requireNotNull(encrypted.getString(sessionKey, null)), sessionKey) == plaintext) {
            "Encrypted session verification failed"
        }
    }

    private fun removeLegacy() {
        if (legacy.contains(sessionKey) || legacy.contains("session")) {
            check(legacy.edit().remove(sessionKey).remove("session").commit()) { "Could not remove legacy session" }
        }
    }

    companion object { private val storageLock = Any() }
}
