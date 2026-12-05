package com.example.stressguard.transport

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.stressguard.WatchProtocol
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Wearable
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/** Run only after installing the matching isolated Wear app on the paired watch. */
@RunWith(AndroidJUnit4::class)
class WearTransportProbeTest {
    @Test fun sendsDummyStateToVerifiedPairedWatch() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName.endsWith(".securitytest"))
        val nodes = Tasks.await(Wearable.getNodeClient(context).connectedNodes, 10, TimeUnit.SECONDS)
        assertTrue("Paired watch must be connected", nodes.isNotEmpty())
        assertFalse(WearPeerVerifier.isTrusted(context, "attacker-node"))
        val message = WearMessageCodec.encode(WatchProtocol.State(status = WatchProtocol.Status.WAITING,
            label = "SECURITY_TRANSPORT_TEST", measuredAtEpochMs = 123456789L).encode())
        nodes.forEach {
            assertTrue(WearPeerVerifier.isTrusted(context, it.id))
            Tasks.await(Wearable.getMessageClient(context).sendMessage(it.id, WatchProtocol.STATE_PATH, message),
                10, TimeUnit.SECONDS)
        }
    }
}
