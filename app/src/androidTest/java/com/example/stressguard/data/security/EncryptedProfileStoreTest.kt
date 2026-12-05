package com.example.stressguard.data.security

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.stressguard.SessionManager
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore

@RunWith(AndroidJUnit4::class)
class EncryptedProfileStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val legacyName = "security-test-profile-old"
    private val secureName = "security-test-profile-new"
    private val alias = "StressGuard.Test.Profile"
    private val legacy by lazy { context.getSharedPreferences(legacyName, Context.MODE_PRIVATE) }
    private val encrypted by lazy { context.getSharedPreferences(secureName, Context.MODE_PRIVATE) }
    private fun store() = EncryptedProfileStore(context, legacyName, secureName, alias)

    @Before fun prepare() {
        SecurityTestSupport.startForeground()
        check(context.packageName.endsWith(".securitytest")) { "Use -PsecurityTestBuild=true" }
        clean()
    }

    @After fun clean() {
        if (!context.packageName.endsWith(".securitytest")) return
        legacy.edit().clear().commit()
        encrypted.edit().clear().commit()
        KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
        SessionManager.clear(context)
    }

    @Test fun migratesEveryProfileFieldAndPreservesUnrelatedSettings() {
        legacy.edit().putString("user_name", "Dummy Person").putInt("user_age", 31)
            .putString("user_gender", "male").putString("user_occupation", "office")
            .putString("user_bmi", "22.0").putString("last_user_id", "dummy-user")
            .putInt("step_target", 9000).putBoolean("is_profile_complete", true).commit()
        val store = store()
        assertEquals("Dummy Person", store.string("user_name"))
        assertEquals(31, store.int("user_age"))
        assertEquals("male", store.string("user_gender"))
        assertEquals("office", store.string("user_occupation"))
        assertEquals("22.0", store.string("user_bmi"))
        assertEquals("dummy-user", store.string("last_user_id"))
        assertFalse(EncryptedProfileStore.FIELDS.any { legacy.contains(it) })
        assertEquals(9000, legacy.getInt("step_target", 0))
        assertTrue(legacy.getBoolean("is_profile_complete", false))
        assertFalse(encrypted.all.toString().contains("Dummy Person"))
        assertFalse(encrypted.all.toString().contains("dummy-user"))
        assertEquals("Dummy Person", store().string("user_name"))
    }

    @Test fun updatesRetainOtherFieldsAndClearCannotResurrectTheLegacyProfile() {
        val store = store()
        store.update(mapOf("user_name" to "Original", "user_age" to 31))
        store.update(mapOf("last_user_id" to "owner"))
        assertEquals("Original", store().string("user_name"))
        assertEquals("owner", store().string("last_user_id"))
        legacy.edit().putString("user_name", "stale profile").commit()
        store.clear()
        assertNull(store().string("user_name"))
        assertNull(store().string("last_user_id"))
        assertFalse(legacy.contains("user_name"))
    }

    @Test fun corruptedEncryptedProfileDoesNotFallBackToLegacyFields() {
        store().update(mapOf("user_name" to "Current"))
        encrypted.edit().putString("profile-v1", "v1:broken").commit()
        legacy.edit().putString("user_name", "stale profile").commit()
        try {
            store().string("user_name")
            fail("Corrupted profile must not restore stale plaintext")
        } catch (_: IllegalArgumentException) { }
        assertEquals("v1:broken", encrypted.getString("profile-v1", null))
    }

    @Test fun publicSessionApiPreservesProfileSettingsAndSignOutBehavior() {
        SessionManager.saveProfile(context, "Dummy User", 35, "female", "office", "21.5")
        SessionManager.setLastUserId(context, "dummy-owner")
        SessionManager.setStepTarget(context, 12000)
        SessionManager.markPasswordSet(context)
        assertEquals("Dummy User", SessionManager.getUserName(context))
        assertEquals(35, SessionManager.readProfile(context)!!.age)
        assertEquals("dummy-owner", SessionManager.getLastUserId(context))
        assertTrue(SessionManager.isProfileComplete(context))
        assertTrue(SessionManager.isPasswordKnownSet(context))
        assertEquals(12000, SessionManager.getStepTarget(context))
        SessionManager.clear(context)
        assertNull(SessionManager.readProfile(context))
        assertNull(SessionManager.getLastUserId(context))
        assertFalse(SessionManager.isProfileComplete(context))
        assertFalse(SessionManager.isPasswordKnownSet(context))
        assertEquals(SessionManager.DEFAULT_STEP_TARGET, SessionManager.getStepTarget(context))
    }
}
