package dev.hermeskotlin.wear

import android.app.Application
import com.google.android.gms.wearable.Node
import dev.hermeskotlin.wearlink.ChatList
import dev.hermeskotlin.wearlink.ChatListRequest
import dev.hermeskotlin.wearlink.GatewaySwitch
import dev.hermeskotlin.wearlink.PhoneStatus
import dev.hermeskotlin.wearlink.PhoneStatusRequest
import dev.hermeskotlin.wearlink.WatchChat
import dev.hermeskotlin.wearlink.WatchGateway
import dev.hermeskotlin.wearlink.WatchScope
import dev.hermeskotlin.wearlink.WearJson
import dev.hermeskotlin.wearlink.WearPaths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Only the Play Services data layer is offline: drive the real link, packet codec and watch preferences. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class WatchPairing86Test {
    private val context = RuntimeEnvironment.getApplication()
    private val store = WatchStore(context)
    private val owner = WatchScope("https://one.example", "work")
    private val alternative = WatchGateway("https://other.example", "Other")
    private val layer = Layer()
    private lateinit var link: WatchLink

    private class Phone(private val key: String, private val near: Boolean = true) : Node {
        override fun getId() = key
        override fun getDisplayName() = key
        override fun isNearby() = near
    }

    private class Layer : WatchPhoneTransport {
        var capable = setOf<Node>(Phone("a"))
        var connected = emptyList<Node>()
        var stalled = false
        var failed = false
        val probes = mutableListOf<Pair<String, PhoneStatusRequest>>()
        val lists = mutableListOf<Pair<String, ChatListRequest>>()
        val switches = mutableListOf<Pair<String, GatewaySwitch>>()
        val bound = mutableListOf<String>()
        override suspend fun reachablePhones(): Set<Node> {
            if (stalled) awaitCancellation()
            return capable
        }
        override suspend fun connectedNodes() = connected
        override fun bind(node: String) { bound += node }
        override suspend fun send(node: String, path: String, data: ByteArray) {
            if (failed) error("Data Layer disconnected")
            when (path) {
                WearPaths.GATEWAY -> switches += node to assertNotNull(WearJson.decode<GatewaySwitch>(data))
                WearPaths.STATUS -> probes += node to assertNotNull(WearJson.decode<PhoneStatusRequest>(data))
                WearPaths.CHATS -> lists += node to assertNotNull(WearJson.decode<ChatListRequest>(data))
            }
        }
    }

    private fun checkLink(test: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            link = WatchLink(context, store, SpeechOut(context), backgroundScope, WatchRings(context), layer)
            runCurrent()
            test()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun TestScope.probe(): PhoneStatusRequest {
        val count = layer.probes.size
        link.refreshPhone()
        runCurrent()
        assertEquals(count + 1, layer.probes.size)
        return layer.probes.last().second
    }

    private fun TestScope.answer(request: PhoneStatusRequest, node: String = "a", active: WatchScope = owner) {
        val reply = PhoneStatus(
            true, true, requestId = request.requestId, profileSync = true, scope = active, activeScope = active,
            gateways = listOfNotNull(WatchGateway(active.gateway, "Home", inUse = true), alternative.takeIf { node == "a" }),
        )
        link.onMessage(WearPaths.STATUS, WearJson.encode(reply), node)
        runCurrent()
    }

    @Test fun discoveryPrefersNearbyLunaThenRecoversViaConnectedNodesAfterTransportFailure() = checkLink {
        layer.capable = setOf(Phone("remote", false), Phone("a"))
        val first = probe()
        assertEquals("a", layer.probes.single().first)
        answer(first)
        assertEquals(PhoneState.Ready, link.phone.value)
        assertEquals("a", store.phoneNode)
        store.setChat("kept", "Chat", scope = owner)
        val list = ChatList(listOf(WatchChat("kept", "Chat")), requestId = layer.lists.single().second.requestId, scope = owner)
        link.onMessage(WearPaths.CHATS, WearJson.encode(list), "a")
        runCurrent()
        assertEquals(list, link.chats.value)

        layer.failed = true
        link.refreshPhone()
        runCurrent()
        assertEquals(PhoneState.NotConnected, link.phone.value)
        assertNull(link.chats.value)
        assertEquals("kept", store.chat.value.id)
        layer.failed = false
        layer.capable = emptySet()
        layer.connected = listOf(Phone("a"))
        val retry = probe()
        answer(first)
        assertEquals(PhoneState.NotConnected, link.phone.value)
        answer(retry)
        assertEquals(PhoneState.Ready, link.phone.value)
        assertEquals("kept", store.chat.value.id)
        assertEquals(2, layer.lists.size)
        link.onMessage(WearPaths.CHATS, WearJson.encode(list), "a")
        runCurrent()
        assertNull(link.chats.value)
    }

    @Test fun aPairedWatchDoesNotSwitchToSampleDataDuringADrop() {
        store.phoneNode = "a"
        store.phoneScope = owner
        store.setChat("kept", "Chat", scope = owner)
        layer.capable = emptySet()
        checkLink {
            val result = async { link.synchronizeProfile() }
            runCurrent()
            assertFalse(result.await())
            assertEquals(PhoneState.NotConnected, link.phone.value)
            assertEquals("a", store.phoneNode)
            assertEquals("kept", store.chat.value.id)
            layer.capable = setOf(Phone("a"))
            answer(probe())
            assertEquals(PhoneState.Ready, link.phone.value)
            assertEquals("kept", store.chat.value.id)
        }
    }

    @Test fun aReplacementPhoneGetsNoPreviousGatewayOrBotAndOnlyItsAnswerCanResetTheChat() = checkLink {
        val first = probe()
        answer(first)
        store.setChat(null, "Bot", "bot", owner.copy(profile = "bot"))
        assertEquals(owner.gateway, link.gateways.value.single { it.inUse }.url)
        layer.capable = setOf(Phone("b"))
        val next = probe()
        assertEquals("b", layer.probes.last().first)
        assertNull(next.scope)
        assertNull(next.botProfile)
        assertEquals("bot", store.chat.value.botProfile)
        assertTrue(link.gateways.value.isEmpty())
        answer(first)
        assertEquals("a", store.phoneNode)
        answer(next, node = "b", active = WatchScope("https://two.example"))
        assertEquals("b", store.phoneNode)
        assertNull(store.chat.value.botProfile)
        assertEquals("https://two.example", store.chat.value.scope?.gateway)
        assertEquals(PhoneState.Ready, link.phone.value)
    }

    @Test fun aLateStatusCannotRebindThePreviousNodeAndItsGlanceIsClearedOnlyOnConfirmedReplacement() = checkLink {
        val first = probe()
        answer(first)
        store.lastReply = "Previous watch reply"
        layer.capable = setOf(Phone("b"))
        val second = probe()
        layer.capable = setOf(Phone("a"))
        answer(first)
        assertEquals("b", layer.bound.last())
        assertEquals("Previous watch reply", store.lastReply)
        layer.capable = setOf(Phone("b"))
        answer(second, node = "b")
        assertEquals("b", store.phoneNode)
        assertNull(store.lastReply)
    }

    @Test fun aChatListThatFailedInTransitIsReloadedOnRecoveryInsteadOfKeepingTheError() = checkLink {
        answer(probe())
        assertEquals(1, layer.lists.size)
        layer.failed = true
        link.refreshChats()
        runCurrent()
        assertNotNull(link.chats.value?.error)
        assertEquals(PhoneState.NotConnected, link.phone.value)
        layer.failed = false
        answer(probe())
        assertEquals(2, layer.lists.size)
        val recovered = ChatList(requestId = layer.lists.last().second.requestId, scope = owner)
        link.onMessage(WearPaths.CHATS, WearJson.encode(recovered), "a")
        runCurrent()
        assertEquals(recovered, link.chats.value)
    }

    @Test fun anOldChatListDoesNotStealTheNewPhonesPendingCheck() = checkLink {
        answer(probe())
        val old = ChatList(requestId = layer.lists.single().second.requestId, scope = owner)
        layer.capable = setOf(Phone("b"))
        val next = probe()
        layer.capable = setOf(Phone("a"))
        link.onMessage(WearPaths.CHATS, WearJson.encode(old), "a")
        runCurrent()
        assertEquals("b", layer.bound.last())
        assertNull(link.chats.value)
        layer.capable = setOf(Phone("b"))
        answer(next, node = "b")
        assertEquals("b", store.phoneNode)
    }

    @Test fun aTapFromThePreviousPhonesGatewayListCannotSendItsAddressToTheReplacement() = checkLink {
        answer(probe())
        layer.capable = setOf(Phone("b"))
        val next = probe()
        link.switchGateway(alternative.url)
        runCurrent()
        answer(next, node = "b")
        assertTrue(layer.switches.isEmpty())
        layer.capable = setOf(Phone("a"))
        answer(probe())
        link.switchGateway(alternative.url)
        runCurrent()
        assertEquals("a", layer.switches.single().first)
        val switch = layer.switches.single().second
        assertEquals(alternative.url, switch.url)
        answer(PhoneStatusRequest(requestId = switch.requestId), active = WatchScope(alternative.url))
        assertEquals(alternative.url, store.phoneScope?.gateway)
    }

    @Test fun aMalformedScopedStatusDoesNotClaimReadinessOrEraseTheSelection() = checkLink {
        answer(probe())
        store.setChat("kept", "Chat", scope = owner)
        val pending = probe()
        val incomplete = PhoneStatus(true, true, profileSync = true, requestId = pending.requestId)
        link.onMessage(WearPaths.STATUS, WearJson.encode(incomplete), "a")
        runCurrent()
        assertEquals(PhoneState.NoLuna, link.phone.value)
        assertEquals("kept", store.chat.value.id)
        assertEquals(owner, store.phoneScope)
        answer(probe())
        assertEquals(PhoneState.Ready, link.phone.value)
    }

    @Test fun aLegacyAnswerWithoutAnIdStillCompletesItsOwnProbe() = checkLink {
        val result = async { link.synchronizeProfile() }
        runCurrent()
        assertEquals("a", layer.probes.single().first)
        link.onMessage(WearPaths.STATUS, WearJson.encode(PhoneStatus(true, true)), "a")
        runCurrent()
        assertTrue(result.await())
        assertEquals("a", store.phoneNode)
        assertEquals(PhoneState.Ready, link.phone.value)
    }

    @Test fun aStuckNodeLookupIsBoundedForAllWaitersAndTheNextCheckCanRecover() = checkLink {
        layer.stalled = true
        val first = backgroundScope.async { link.synchronizeProfile() }
        val joined = backgroundScope.async { link.synchronizeProfile() }
        runCurrent()
        advanceTimeBy(20_001)
        runCurrent()
        assertTrue(first.isCompleted && joined.isCompleted)
        assertFalse(first.await())
        assertFalse(joined.await())
        assertEquals(PhoneState.NotConnected, link.phone.value)
        layer.stalled = false
        answer(probe())
        assertEquals(PhoneState.Ready, link.phone.value)
    }

    @Test fun aConnectedPhoneThatNeverAnswersTimesOutAndALateReplyCannotReviveIt() = checkLink {
        val first = probe()
        advanceTimeBy(20_001)
        runCurrent()
        assertEquals(PhoneState.NoLuna, link.phone.value)
        answer(first)
        assertEquals(PhoneState.NoLuna, link.phone.value)
        assertNull(store.phoneNode)
        answer(probe())
        assertEquals(PhoneState.Ready, link.phone.value)
    }
}
