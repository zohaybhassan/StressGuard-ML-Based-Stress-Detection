package com.example.stressguard.data.security

import android.content.Context
import org.json.JSONObject

/** Migrates identifying profile fields together; non-sensitive UI preferences keep their format. */
internal class EncryptedProfileStore(
    context: Context,
    legacyName: String = "StressGuardSession",
    storageName: String = "StressGuardEncryptedProfile",
    keyAlias: String = "StressGuard.Profile.v1",
) {
    private val legacy = context.getSharedPreferences(legacyName, Context.MODE_PRIVATE)
    private val encrypted = context.getSharedPreferences(storageName, Context.MODE_PRIVATE)
    private val cipher = KeystoreStringCipher(keyAlias)
    private var cached: JSONObject? = null

    @Synchronized fun string(key: String): String? = read().let {
        if (it.has(key)) it.getString(key) else null
    }

    @Synchronized fun int(key: String): Int? = read().let {
        if (it.has(key)) it.getInt(key) else null
    }

    @Synchronized fun update(values: Map<String, Any>) {
        val next = JSONObject(read().toString())
        values.forEach { (key, value) ->
            require(key in FIELDS)
            next.put(key, value)
        }
        persist(next)
    }

    @Synchronized fun clear() {
        // Keep an authenticated empty record, so interrupted legacy cleanup cannot restore PII.
        persist(JSONObject())
    }

    private fun read(): JSONObject {
        cached?.let { return it }
        val stored = encrypted.getString(RECORD, null)
        if (stored != null) {
            // Never fall back to old profile fields if encrypted data is unreadable.
            val restored = JSONObject(cipher.decrypt(stored, RECORD))
            removeLegacy()
            cached = restored
            return restored
        }
        val migrated = JSONObject()
        val previous = legacy.all
        FIELDS.forEach { key -> previous[key]?.let { migrated.put(key, it) } }
        persist(migrated)
        return migrated
    }

    private fun persist(value: JSONObject) {
        val plaintext = value.toString()
        val ciphertext = cipher.encrypt(plaintext, RECORD)
        check(encrypted.edit().putString(RECORD, ciphertext).commit()) { "Could not store encrypted profile" }
        check(cipher.decrypt(requireNotNull(encrypted.getString(RECORD, null)), RECORD) == plaintext) {
            "Encrypted profile verification failed"
        }
        removeLegacy()
        cached = value
    }

    private fun removeLegacy() {
        if (FIELDS.any { legacy.contains(it) }) {
            val edit = legacy.edit()
            FIELDS.forEach { edit.remove(it) }
            check(edit.commit()) { "Could not remove legacy profile" }
        }
    }

    companion object {
        private const val RECORD = "profile-v1"
        internal val FIELDS = setOf("user_name", "user_age", "user_gender", "user_occupation", "user_bmi", "last_user_id")
    }
}
