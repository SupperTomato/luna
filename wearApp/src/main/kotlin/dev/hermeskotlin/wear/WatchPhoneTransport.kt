package dev.hermeskotlin.wear

import android.content.Context
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.Wearable
import dev.hermeskotlin.wearlink.WearCapabilities
import kotlinx.coroutines.tasks.await

/** Play Services boundary for phone discovery and messages. The watch link owns selection and request matching. */
internal interface WatchPhoneTransport {
    suspend fun reachablePhones(): Set<Node>
    suspend fun connectedNodes(): List<Node>
    suspend fun send(node: String, path: String, data: ByteArray)
    fun bind(node: String)
}

internal class WearPhoneTransport(private val context: Context) : WatchPhoneTransport {
    private val capabilities = Wearable.getCapabilityClient(context)
    private val nodes = Wearable.getNodeClient(context)
    private val messages = Wearable.getMessageClient(context)

    override suspend fun reachablePhones(): Set<Node> =
        capabilities.getCapability(WearCapabilities.PHONE, CapabilityClient.FILTER_REACHABLE).await().nodes

    override suspend fun connectedNodes(): List<Node> = nodes.connectedNodes.await()

    override suspend fun send(node: String, path: String, data: ByteArray) {
        messages.sendMessage(node, path, data).await()
    }

    override fun bind(node: String) = LunaWatch.of(context).callDisplay.bindPhone(node)
}
