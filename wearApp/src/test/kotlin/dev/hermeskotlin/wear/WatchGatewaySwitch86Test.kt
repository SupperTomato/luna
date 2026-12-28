package dev.hermeskotlin.wear

import android.app.Application
import com.google.android.gms.wearable.Node
import dev.hermeskotlin.wearlink.GatewaySwitch
import dev.hermeskotlin.wearlink.PhoneStatus
import dev.hermeskotlin.wearlink.PhoneStatusRequest
import dev.hermeskotlin.wearlink.WatchGateway
import dev.hermeskotlin.wearlink.WatchScope
import dev.hermeskotlin.wearlink.WearJson
import dev.hermeskotlin.wearlink.WearPaths
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class WatchGatewaySwitch86Test {
    private val context = RuntimeEnvironment.getApplication()
    private val store = WatchStore(context)
    private val target = WatchGateway("https://other.example", "Other")
    private lateinit var link: WatchLink

    private class Phone(private val key: String) : Node {
        override fun getId() = key
        override fun getDisplayName() = key
        override fun isNearby() = true
    }

    private val layer = object : WatchPhoneTransport {
        var phone = Phone("first")
        var onNextBind: (() -> Unit)? = null
        lateinit var probe: PhoneStatusRequest
        val switches = mutableListOf<Pair<String, GatewaySwitch>>()
        override suspend fun reachablePhones() = setOf<Node>(phone)
        override suspend fun connectedNodes() = emptyList<Node>()
        override fun bind(node: String) {
            val action = onNextBind
            onNextBind = null
            action?.invoke()
        }
        override suspend fun send(node: String, path: String, data: ByteArray) {
            when (path) {
                WearPaths.STATUS -> probe = assertNotNull(WearJson.decode<PhoneStatusRequest>(data))
                WearPaths.GATEWAY -> switches += node to assertNotNull(WearJson.decode<GatewaySwitch>(data))
            }
        }
    }

    private fun TestScope.verifyPhone() {
        link.refreshPhone()
        runCurrent()
        val owner = WatchScope("https://home.example")
        val status = PhoneStatus(
            true, true, profileSync = true, activeScope = owner, scope = owner, requestId = layer.probe.requestId,
            gateways = listOf(WatchGateway(owner.gateway, "Home", inUse = true), target),
        )
        link.onMessage(WearPaths.STATUS, WearJson.encode(status), layer.phone.id)
        runCurrent()
        assertEquals(layer.phone.id, store.phoneNode)
    }

    private fun paired(test: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            link = WatchLink(context, store, SpeechOut(context), backgroundScope, WatchRings(context), layer)
            verifyPhone()
            test()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun aTapDuringReplacementDiscoveryCannotFollowTheSameOfferToAnotherPhone() = paired {
        layer.phone = Phone("replacement")
        lateinit var tap: Deferred<Boolean>
        layer.onNextBind = {
            // Enter on Main during discovery, before the replacement has answered its probe.
            tap = backgroundScope.async(Dispatchers.Main.immediate, start = CoroutineStart.UNDISPATCHED) {
                link.synchronizeProfile(switchTo = target.url)
            }
        }
        verifyPhone()
        assertTrue(layer.switches.isEmpty(), "The old tap must not switch the replacement")
        assertTrue(tap.isCompleted)
        assertFalse(tap.await())

        link.switchGateway(target.url)
        runCurrent()
        assertEquals("replacement", layer.switches.single().first)
        assertEquals(target.url, layer.switches.single().second.url)
    }

    @Test fun aSwitchRechecksTheStoredPhoneBeforeSending() = paired {
        layer.onNextBind = { store.phoneNode = "replacement" }
        val tap = backgroundScope.async { link.synchronizeProfile(switchTo = target.url) }
        runCurrent()
        assertTrue(layer.switches.isEmpty(), "The node lost verification while binding")
        assertTrue(tap.isCompleted)
        assertFalse(tap.await())
    }
}
