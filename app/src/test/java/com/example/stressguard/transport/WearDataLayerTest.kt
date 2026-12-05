package com.example.stressguard.transport

import org.junit.Assert.*
import org.junit.Test

class WearDataLayerTest {
    @Test fun preservesVitalsCommandsAndUnicodeState() {
        listOf("90|4000|500", "request_state", "{\"label\":\"a calm day ☀\"}").forEach {
            assertEquals(it, WearMessageCodec.decode(WearMessageCodec.encode(it)))
        }
    }

    @Test fun rejectsLegacyUnknownTruncatedAndOversizedPackets() {
        listOf(byteArrayOf(), "90|4000|500".toByteArray(), "SGDL/0\nx".toByteArray(),
            "SGDL/1\n".toByteArray(), ByteArray(16385)).forEach {
            try { WearMessageCodec.decode(it); fail("Invalid frame accepted") }
            catch (_: IllegalArgumentException) { }
        }
    }

    @Test fun rejectsMalformedUtf8InsteadOfReplacingIt() {
        try {
            WearMessageCodec.decode("SGDL/1\n".toByteArray() + byteArrayOf(0xC3.toByte(), 0x28))
            fail("Malformed encoding accepted")
        } catch (_: java.nio.charset.CharacterCodingException) { }
    }

    @Test fun acceptsOnlyRecognizedNonemptyNodeIds() {
        assertTrue(WearPeerVerifier.isKnownSource("paired-watch", setOf("paired-watch")))
        assertFalse(WearPeerVerifier.isKnownSource("attacker-node", setOf("paired-watch")))
        assertFalse(WearPeerVerifier.isKnownSource("", setOf("")))
        assertFalse(WearPeerVerifier.isKnownSource("paired-watch", emptySet()))
    }
}
