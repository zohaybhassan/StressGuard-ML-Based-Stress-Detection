package com.example.stressguard.presentation

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SecureWearRoundTripTest {
    @Test fun commandReceivesFreshPhoneStateThroughTrustedDataLayer() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName.endsWith(".securitytest"))
        val before = WatchStateStore.state(context).value.receivedAtEpochMs
        assertTrue(WatchCommandClient.send(context, WatchProtocol.Command.RequestState))
        withTimeout(15000) {
            while (WatchStateStore.state(context).value.receivedAtEpochMs <= before) delay(100)
        }
        assertEquals("WAITING", WatchStateStore.state(context).value.state.label)
    }
}
