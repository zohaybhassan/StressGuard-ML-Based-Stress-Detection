package com.example.stressguard.transport

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Wearable
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.concurrent.TimeUnit

/**
 * Transport envelope, not an encryption primitive. Play Services authenticates matching package
 * names/signatures and encrypts Data Layer traffic. Never use this codec over an arbitrary socket.
 * https://developer.android.com/training/wearables/data/overview#security
 */
object WearMessageCodec {
    private val header = "SGDL/1\n".toByteArray(Charsets.US_ASCII)
    private const val MAX_BYTES = 16 * 1024

    fun encode(text: String): ByteArray {
        val bytes = text.toByteArray(Charsets.UTF_8)
        require(bytes.isNotEmpty() && bytes.size + header.size <= MAX_BYTES) { "Invalid Wear message size" }
        return header + bytes
    }

    fun decode(bytes: ByteArray): String {
        require(bytes.size > header.size && bytes.size <= MAX_BYTES) { "Invalid Wear message size" }
        require(bytes.copyOfRange(0, header.size).contentEquals(header)) { "Unsupported Wear message version" }
        return Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes, header.size, bytes.size - header.size)).toString()
    }
}

/** Additional source check after Play Services' package/signature and binder authentication. */
object WearPeerVerifier {
    // Called only from WearableListenerService's background callback, never the UI thread.
    fun isTrusted(context: Context, sourceNodeId: String): Boolean {
        if (sourceNodeId.isBlank()) return false
        return try {
            val nodes = Tasks.await(Wearable.getNodeClient(context).connectedNodes, 5, TimeUnit.SECONDS)
            isKnownSource(sourceNodeId, nodes.map { it.id }.toSet())
        } catch (_: Exception) { false }
    }

    internal fun isKnownSource(source: String, connected: Set<String>): Boolean =
        source.isNotBlank() && source in connected
}
