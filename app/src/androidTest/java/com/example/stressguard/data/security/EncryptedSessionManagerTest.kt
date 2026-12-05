package com.example.stressguard.data.security

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.jan.supabase.auth.SettingsSessionManager
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.user.UserSession
import com.russhwolf.settings.SharedPreferencesSettings
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore

@RunWith(AndroidJUnit4::class)
class EncryptedSessionManagerTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val storageName = "security-test-auth"
    private val alias = "StressGuard.Test.Auth"
    private val url = "https://security-test.supabase.co/"
    private val legacy by lazy { context.getSharedPreferences("${context.packageName}_preferences", Context.MODE_PRIVATE) }
    private val encrypted by lazy { context.getSharedPreferences(storageName, Context.MODE_PRIVATE) }
    private fun manager() = EncryptedSessionManager(context, url, storageName, alias)
    private fun session(token: String = "dummy-access-token") = Json.decodeFromString(
        UserSession.serializer(),
        """{"access_token":"$token","refresh_token":"dummy-refresh-token","expires_in":3600,"token_type":"bearer"}"""
    )

    @Before fun prepare() {
        SecurityTestSupport.startForeground()
        // Refuse to execute a test that could erase real app data.
        check(context.packageName.endsWith(".securitytest")) { "Use -PsecurityTestBuild=true" }
        clean()
    }

    @After fun clean() {
        if (!context.packageName.endsWith(".securitytest")) return
        legacy.edit().clear().commit()
        encrypted.edit().clear().commit()
        KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
    }

    @Test fun newInstallHasNoSession() = runBlocking { assertNull(manager().loadSession()) }

    @Test fun saveReloadRefreshAndDeleteKeepTokensEncrypted() = runBlocking {
        val manager = manager()
        manager.saveSession(session())
        val first = encrypted.getString(manager.sessionKey, null)!!
        assertTrue(first.startsWith("v1:"))
        assertFalse(first.contains("dummy-access-token"))
        assertFalse(first.contains("dummy-refresh-token"))
        assertEquals("dummy-access-token", manager().loadSession()!!.accessToken)
        manager.saveSession(session("refreshed-access-token"))
        assertNotEquals(first, encrypted.getString(manager.sessionKey, null))
        assertEquals("refreshed-access-token", manager().loadSession()!!.accessToken)
        manager.deleteSession()
        assertNull(manager().loadSession())
        assertFalse(encrypted.contains(manager.sessionKey))
    }

    @Test fun migratesRealSdkSerializedSessionAndPreservesOtherPreferences() = runBlocking {
        val manager = manager()
        val sdk = SettingsSessionManager(SharedPreferencesSettings(legacy), manager.sessionKey)
        sdk.saveSession(session())
        legacy.edit().putString("unrelated", "keep-me").commit()
        assertTrue(legacy.contains(manager.sessionKey))
        assertEquals("dummy-access-token", manager.loadSession()!!.accessToken)
        assertFalse(legacy.contains(manager.sessionKey))
        assertEquals("keep-me", legacy.getString("unrelated", null))
        assertEquals("dummy-refresh-token", manager().loadSession()!!.refreshToken)
    }

    @Test fun migrationKeyMatchesTheActualSdkClientDefault() = runBlocking {
        val client = createSupabaseClient(url, "dummy-publishable-key") {
            install(Auth) {
                autoLoadFromStorage = false
                autoSaveToStorage = false
                alwaysAutoRefresh = false
            }
        }
        try {
            client.auth.sessionManager.saveSession(session())
            assertTrue(legacy.contains(manager().sessionKey))
            assertEquals("dummy-access-token", manager().loadSession()!!.accessToken)
            assertFalse(legacy.contains(manager().sessionKey))
        } finally { client.close() }
    }

    @Test fun migratesOlderDefaultSdkKey() = runBlocking {
        SettingsSessionManager(SharedPreferencesSettings(legacy)).saveSession(session())
        assertEquals("dummy-access-token", manager().loadSession()!!.accessToken)
        assertFalse(legacy.contains("session"))
    }

    @Test fun encryptedSessionWinsAfterInterruptedLegacyCleanup() = runBlocking {
        val manager = manager()
        manager.saveSession(session("new-token"))
        SettingsSessionManager(SharedPreferencesSettings(legacy), manager.sessionKey).saveSession(session("stale-token"))
        assertEquals("new-token", manager().loadSession()!!.accessToken)
        assertFalse(legacy.contains(manager.sessionKey))
    }

    @Test fun deletingAnUnmigratedSessionDoesNotResurrectIt() = runBlocking {
        val manager = manager()
        SettingsSessionManager(SharedPreferencesSettings(legacy), manager.sessionKey).saveSession(session())
        manager.deleteSession()
        assertNull(manager().loadSession())
        assertFalse(legacy.contains(manager.sessionKey))
    }

    @Test fun tamperedCiphertextCannotFallBackToStalePlaintext() = runBlocking {
        val manager = manager()
        manager.saveSession(session())
        SettingsSessionManager(SharedPreferencesSettings(legacy), manager.sessionKey).saveSession(session("stale-token"))
        val stored = encrypted.getString(manager.sessionKey, null)!!
        val changed = stored.substring(0, 20) + (if (stored[20] == 'A') "B" else "A") + stored.substring(21)
        encrypted.edit().putString(manager.sessionKey, changed).commit()
        assertNull(manager().loadSession())
    }

    @Test fun missingKeystoreKeyFailsClosedAndFreshSignInCanRecover() = runBlocking {
        val manager = manager()
        manager.saveSession(session())
        KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
        assertNull(manager().loadSession())
        manager.saveSession(session("new-sign-in"))
        assertEquals("new-sign-in", manager().loadSession()!!.accessToken)
    }

    @Test fun repeatedEncryptionUsesFreshIvAndBindsTheStorageKey() {
        val cipher = KeystoreStringCipher(alias)
        val first = cipher.encrypt("dummy", "first-purpose")
        assertNotEquals(first, cipher.encrypt("dummy", "first-purpose"))
        assertEquals("dummy", cipher.decrypt(first, "first-purpose"))
        try {
            cipher.decrypt(first, "different-purpose")
            fail("Wrong authenticated context must be rejected")
        } catch (_: java.security.GeneralSecurityException) { }
    }
}
