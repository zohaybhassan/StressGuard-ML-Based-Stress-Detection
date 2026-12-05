package com.example.stressguard

import android.content.Context
import com.example.stressguard.data.security.EncryptedProfileStore

object SessionManager {
    private const val PREF_NAME = "StressGuardSession"
    private const val KEY_IS_PROFILE_COMPLETE = "is_profile_complete"
    private const val KEY_USER_NAME = "user_name"
    private const val KEY_USER_AGE = "user_age"
    private const val KEY_USER_GENDER = "user_gender"
    private const val KEY_USER_OCCUPATION = "user_occupation"
    private const val KEY_USER_BMI = "user_bmi"
    private const val KEY_PASSWORD_SET = "password_set"
    private const val KEY_LAST_USER_ID = "last_user_id"
    private const val KEY_SLEEP_TARGET_MINUTES = "sleep_target_minutes"
    private const val KEY_STEP_TARGET = "step_target"
    private const val KEY_ALERTS_MUTED_UNTIL = "alerts_muted_until"
    private const val KEY_WORKOUT_MODE_UNTIL = "workout_mode_until"
    private const val KEY_HISTORY_RESTORED_AT = "history_restored_at"
    private const val KEY_VIEWER_HOME = "viewer_home"

    private fun prefs(context: Context) = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    @Volatile private var encryptedProfile: EncryptedProfileStore? = null
    private fun profile(context: Context): EncryptedProfileStore = encryptedProfile ?: synchronized(this) {
        encryptedProfile ?: EncryptedProfileStore(context.applicationContext).also { encryptedProfile = it }
    }

    fun setProfileComplete(context: Context, complete: Boolean) {
        prefs(context).edit().putBoolean(KEY_IS_PROFILE_COMPLETE, complete).apply()
    }

    fun isProfileComplete(context: Context): Boolean =
        prefs(context).getBoolean(KEY_IS_PROFILE_COMPLETE, false)

    fun setViewerHome(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_VIEWER_HOME, enabled).apply()
    }

    fun isViewerHome(context: Context): Boolean = prefs(context).getBoolean(KEY_VIEWER_HOME, false)

    fun saveProfile(
        context: Context,
        name: String,
        age: Int,
        gender: String,
        occupation: String,
        bmi: String,
    ) {
        profile(context).update(mapOf(KEY_USER_NAME to name, KEY_USER_AGE to age,
            KEY_USER_GENDER to gender, KEY_USER_OCCUPATION to occupation, KEY_USER_BMI to bmi))
        prefs(context).edit().putBoolean(KEY_IS_PROFILE_COMPLETE, true).apply()
    }

    /** The saved profile, or null when any field the model needs is missing. */
    fun readProfile(context: Context): StressProfile? {
        val age = getUserAge(context) ?: return null
        val gender = getUserGender(context) ?: return null
        val occupation = getUserOccupation(context) ?: return null
        val bmi = getUserBmi(context) ?: return null
        return StressProfile(age = age, gender = gender, occupation = occupation, bmi = bmi)
    }

    fun getUserName(context: Context): String? = profile(context).string(KEY_USER_NAME)

    fun getUserAge(context: Context): Int? {
        val value = profile(context).int(KEY_USER_AGE) ?: -1
        return value.takeIf { it >= 0 }
    }

    fun getUserGender(context: Context): String? =
        profile(context).string(KEY_USER_GENDER)?.takeIf { it.isNotBlank() }

    fun getUserOccupation(context: Context): String? =
        profile(context).string(KEY_USER_OCCUPATION)?.takeIf { it.isNotBlank() }

    fun getUserBmi(context: Context): String? =
        profile(context).string(KEY_USER_BMI)?.takeIf { it.isNotBlank() }

    fun getSleepTargetMinutes(context: Context): Int =
        prefs(context).getInt(KEY_SLEEP_TARGET_MINUTES, DEFAULT_SLEEP_TARGET_MINUTES)

    fun setSleepTargetMinutes(context: Context, minutes: Int) {
        prefs(context).edit()
            .putInt(KEY_SLEEP_TARGET_MINUTES, minutes.coerceIn(MIN_SLEEP_TARGET_MINUTES, MAX_SLEEP_TARGET_MINUTES))
            .apply()
    }

    fun getStepTarget(context: Context): Int =
        prefs(context).getInt(KEY_STEP_TARGET, DEFAULT_STEP_TARGET)

    fun setStepTarget(context: Context, steps: Int) {
        prefs(context).edit()
            .putInt(KEY_STEP_TARGET, steps.coerceIn(MIN_STEP_TARGET, MAX_STEP_TARGET))
            .apply()
    }

    fun getAlertsMutedUntil(context: Context): Long =
        prefs(context).getLong(KEY_ALERTS_MUTED_UNTIL, 0L)

    fun muteAlertsUntil(context: Context, epochMs: Long) {
        prefs(context).edit().putLong(KEY_ALERTS_MUTED_UNTIL, epochMs.coerceAtLeast(0L)).apply()
    }

    fun clearAlertMute(context: Context) {
        prefs(context).edit().remove(KEY_ALERTS_MUTED_UNTIL).apply()
    }

    fun getWorkoutModeUntil(context: Context): Long =
        prefs(context).getLong(KEY_WORKOUT_MODE_UNTIL, 0L)

    fun startWorkoutModeUntil(context: Context, epochMs: Long) {
        prefs(context).edit().putLong(KEY_WORKOUT_MODE_UNTIL, epochMs.coerceAtLeast(0L)).apply()
    }

    fun clearWorkoutMode(context: Context) {
        prefs(context).edit().remove(KEY_WORKOUT_MODE_UNTIL).apply()
    }

    fun isWorkoutModeActive(untilEpochMs: Long, nowEpochMs: Long): Boolean =
        untilEpochMs > nowEpochMs

    fun getHistoryRestoredAt(context: Context): Long =
        prefs(context).getLong(KEY_HISTORY_RESTORED_AT, 0L)

    fun markHistoryRestored(context: Context, epochMs: Long) {
        prefs(context).edit().putLong(KEY_HISTORY_RESTORED_AT, epochMs).apply()
    }

    /**
     * Which account this device's local data belongs to.
     *
     * Read on every sign-in to catch a change of user. Sign-out clears local data, but a session can
     * also end *without* that path running — a revoked or already-used refresh token makes the
     * Supabase client drop the session on its own, which has been observed in this app's logs. The
     * next person to sign in would then inherit the previous user's history, so the identity is
     * checked rather than assumed.
     */
    fun getLastUserId(context: Context): String? =
        profile(context).string(KEY_LAST_USER_ID)?.takeIf { it.isNotBlank() }

    fun setLastUserId(context: Context, userId: String) {
        profile(context).update(mapOf(KEY_LAST_USER_ID to userId))
    }

    /**
     * Remembers that this account has a password, so the router does not ask the server again.
     *
     * Cache-once rather than cache-with-expiry, because the fact only ever moves in one direction:
     * an account that has a password cannot stop having one. Only ever written as true — a false
     * answer is not cached, so an account still waiting to set one is re-checked on each launch and
     * cannot be let through by a stale local flag. Cleared on sign-out with everything else.
     */
    fun markPasswordSet(context: Context) {
        prefs(context).edit().putBoolean(KEY_PASSWORD_SET, true).apply()
    }

    fun isPasswordKnownSet(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PASSWORD_SET, false)

    /**
     * Forgets the stored profile, on sign-out.
     *
     * Nothing here is keyed by user, so a profile left behind becomes the next signed-in user's:
     * their predictions would be built from the previous person's age, gender, occupation and BMI,
     * and occupation alone moves the model's output more than the live vitals do.
     */
    fun clear(context: Context) {
        profile(context).clear()
        prefs(context).edit().clear().apply()
    }

    const val DEFAULT_SLEEP_TARGET_MINUTES = 8 * 60
    const val MIN_SLEEP_TARGET_MINUTES = 4 * 60
    const val MAX_SLEEP_TARGET_MINUTES = 12 * 60
    const val DEFAULT_STEP_TARGET = 8_000
    const val MIN_STEP_TARGET = 2_000
    const val MAX_STEP_TARGET = 20_000
}
