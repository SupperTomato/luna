package dev.hermeskotlin.ui.sessions

import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.rpc.JsonRpcClient
import dev.hermeskotlin.core.rpc.RpcException
import dev.hermeskotlin.core.rpc.RpcTimeoutException
import dev.hermeskotlin.core.rpc.RpcTransport
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.core.sessions.StoredBranchAttempt
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DuplicateChat85Test {
    private val list = ListBinding(SavedGateway("https://chat.example.org"), "work")
    private val parent = SessionSummary("stored", archived = true, isActive = true)
    private val child = SessionSummary("copy", title = "Notes #2")
    private val binding = MutableStateFlow<ListBinding?>(list)
    private val socket = ConnectionState.Connected(
        JsonRpcClient(object : RpcTransport {
            override val incoming = emptyFlow<String>()
            override suspend fun send(text: String) = error("Unexpected call")
            override suspend fun close(code: Short, reason: String) = Unit
        }),
        JsonObject(emptyMap()), list.gateway.gatewayUrl, reachedAt = GatewayUrl.parse("https://lan.example.org"),
    )
    private val connection = MutableStateFlow<ConnectionState>(socket)

    @Test
    fun oneTapMakesOneCopyOnTheListedGatewayEvenOnItsAlternateAddressAndOnlyOpenNavigates() = runTest {
        val response = CompletableDeferred<SessionSummary>()
        var calls = 0
        var refreshes = 0
        val action = DuplicateChatController(backgroundScope, binding, connection, { connected, profile, source, _ ->
            calls++
            assertSame(socket, connected)
            assertEquals("work", profile)
            assertEquals(parent, source)
            response.await()
        }, { refreshes++ })
        runCurrent()
        assertEquals(0, calls)
        action.duplicate(list, parent)
        action.duplicate(list, parent)
        runCurrent()
        assertEquals(1, calls)
        assertTrue(assertNotNull(action.state.value).busy)
        assertNull(action.open(list))
        response.complete(child)
        runCurrent()
        assertEquals(1, refreshes)
        assertEquals(child, action.state.value?.child)
        assertEquals(child, action.open(list))
        assertNull(action.open(list))
        assertNull(action.state.value)
    }

    @Test
    fun onlyTheSameListedTipReusesAnUnconfirmedAttemptAcrossDismissAndReconnect() = runTest {
        val attempts = mutableListOf<StoredBranchAttempt>()
        val action = DuplicateChatController(backgroundScope, binding, connection, { _, _, _, attempt ->
            attempts += attempt
            when (attempts.size) {
                1 -> throw RpcTimeoutException("session.branch_stored")
                2, 3 -> null
                else -> child
            }
        }, {})
        fun tap(row: SessionSummary) {
            action.duplicate(list, row)
            runCurrent()
            action.dismiss()
            runCurrent()
        }
        tap(parent)
        connection.value = socket.copy(reachedAt = socket.gateway)
        runCurrent()
        assertEquals(1, attempts.size)
        tap(parent.copy(id = "another"))
        tap(parent.copy(title = "Renamed"))
        tap(parent)
        tap(parent)
        assertEquals(5, attempts.size)
        assertNotSame(attempts[0], attempts[1])
        assertSame(attempts[0], attempts[2])
        assertSame(attempts[0], attempts[3])
        assertNotSame(attempts[3], attempts[4])
    }

    @Test
    fun aRefusalOrRebindingRetiresTheAttemptEvenForTheSameStoredId() = runTest {
        val attempts = mutableListOf<StoredBranchAttempt>()
        val action = DuplicateChatController(backgroundScope, binding, connection, { _, _, _, attempt ->
            attempts += attempt
            if (attempts.size == 1) throw RpcException(4001, "busy", "session_busy")
            null
        }, {})
        val other = ListBinding(SavedGateway("https://elsewhere.example.org"), null)
        for (target in listOf(list, list, list.copy(profile = null), other, list)) {
            if (binding.value != target) {
                action.reset()
                binding.value = target
                connection.value = socket.copy(gateway = target.gateway.gatewayUrl)
            }
            action.duplicate(target, parent)
            runCurrent()
            action.dismiss()
        }
        assertEquals(5, attempts.toSet().size)
    }

    @Test
    fun refusesForeignRowKeysWrongSocketsAndStaleMenusEvenForIdenticalStoredIds() = runTest {
        val action = DuplicateChatController(backgroundScope, binding, connection, { _, _, _, _ -> error("Wrong route") }, {})
        action.duplicate(list, parent.copy(id = foreignKey("https://elsewhere.example.org", parent.id)))
        action.duplicate(list, parent.copy(id = " "))
        action.duplicate(list.copy(profile = "other"), parent)
        assertNull(action.state.value)
        connection.value = socket.copy(gateway = GatewayUrl.parse("https://elsewhere.example.org"))
        action.duplicate(list, parent)
        runCurrent()
        assertEquals(said(Res.string.sessions_not_connected), action.state.value?.failure)
        action.dismiss()
        connection.value = ConnectionState.Idle
        action.duplicate(list, parent)
        runCurrent()
        assertEquals(said(Res.string.sessions_not_connected), action.state.value?.failure)
    }

    @Test
    fun changingTheListDiscardsALateCopyAndAllowsTheSameIdOnTheNewProfile() = runTest {
        val response = CompletableDeferred<SessionSummary>()
        val action = DuplicateChatController(backgroundScope, binding, connection, { _, profile, _, _ ->
            if (profile == "work") response.await() else child
        }, {})
        action.duplicate(list, parent)
        runCurrent()
        val next = list.copy(profile = null)
        action.reset()
        binding.value = next
        action.duplicate(next, parent)
        response.complete(SessionSummary("old-copy"))
        runCurrent()
        assertNull(action.open(list))
        assertEquals(child, action.open(next))
    }

    @Test
    fun losingTheSocketOrStoppingTheWaitIsNotAConfirmedFailureOrAPromptToRetry() = runTest {
        val response = CompletableDeferred<SessionSummary>()
        val attempts = mutableListOf<StoredBranchAttempt>()
        val action = DuplicateChatController(backgroundScope, binding, connection, { _, _, _, attempt ->
            attempts += attempt
            response.await()
        }, { error("Must not refresh another list") })
        action.duplicate(list, parent)
        runCurrent()
        action.dismiss()
        assertEquals(said(Res.string.branch85_uncertain), action.state.value?.failure)
        action.duplicate(list, parent)
        runCurrent()
        assertEquals(1, attempts.size)
        action.dismiss()
        action.duplicate(list, parent)
        runCurrent()
        connection.value = ConnectionState.Idle
        response.complete(child)
        runCurrent()
        assertEquals(said(Res.string.branch85_uncertain), action.state.value?.failure)
        assertNull(action.open(list))
        assertEquals(2, attempts.size)
        assertSame(attempts.first(), attempts.last())
    }

    @Test
    fun unsupportedAndUncertainOutcomesAreVisibleButNeverOpenOrRepeat() = runTest {
        var calls = 0
        val action = DuplicateChatController(backgroundScope, binding, connection, { _, _, _, _ ->
            when (++calls) {
                1 -> throw RpcException(-32601, "unknown method")
                2 -> throw RpcTimeoutException("session.branch_stored")
                3 -> null
                else -> throw RpcException(4008, "send a message first")
            }
        }, {})
        val expected = listOf(
            said(Res.string.branch85_unsupported), said(Res.string.branch85_uncertain),
            said(Res.string.branch85_uncertain), said(Res.string.branch85_failed, detail = "send a message first"),
        )
        for (message in expected) {
            action.duplicate(list, parent)
            runCurrent()
            assertEquals(message, action.state.value?.failure)
            assertNull(action.open(list))
            action.dismiss()
        }
        assertEquals(expected.size, calls)
    }
}
