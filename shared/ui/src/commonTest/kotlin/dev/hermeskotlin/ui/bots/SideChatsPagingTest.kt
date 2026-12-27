package dev.hermeskotlin.ui.bots

import dev.hermeskotlin.core.bots.BotSession
import dev.hermeskotlin.core.chat.LastChatStore
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SideChatsPagingTest {
    @Test
    fun historyUsesOriginalSourceAndOmitsAllIdentitiesOfThePermanentChat() {
        val permanent = BotSession(id = "old", resolvedId = "new")
        val rows = listOf(
            SessionSummary("old"), SessionSummary("new"),
            SessionSummary("latest", lineageIds = listOf("new")), SessionSummary("root", lineageRootId = "old"),
            SessionSummary("cron", source = "desktop", createdSource = " CRON ", archived = true),
            SessionSummary("child", source = "subagent", createdSource = " "),
            SessionSummary("chat", title = "Bot Chat", source = "desktop"),
            SessionSummary("bridge", source = "telegram"),
        )
        assertEquals(listOf("cron", "child"), rows.botHistoryRows(permanent, runsOnly = true).map { it.id })
        assertEquals(listOf("cron", "child", "chat", "bridge"), rows.botHistoryRows(permanent, runsOnly = false).map { it.id })
    }


    @Test
    fun hiddenRowsAndExtraPinsDoNotMoveThePageBoundary() = runTest {
        val main = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(main)
        val offsets = mutableListOf<String>()
        val config = MockEngineConfig()
        config.dispatcher = main
        config.addHandler { request ->
            offsets += requireNotNull(request.url.parameters["offset"])
            val rows = when (offsets.size) {
                1 -> """[{"id":"root","title":"Bot Chat"},{"id":"room","source":"bot_room"},{"id":"pin","pinned":true}]"""
                else -> """[{"id":"real","title":"Our trip"},{"id":"pin","pinned":true}]"""
            }
            respond("""{"sessions":$rows,"total":4,"limit":2}""", headers = headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val client = createHttpClient(MockEngine(config))
        try {
            val model = SideChatsViewModel(SessionsApi(client), LastChatStore(InMemoryKeyValueStore()))
            model.bind(GatewayUrl.parse("https://gateway.test"))
            model.show("writer")
            advanceUntilIdle()
            assertTrue(model.state.value.canLoadMore)
            model.loadMore()
            advanceUntilIdle()
            assertEquals(listOf("0", "2"), offsets)
            assertEquals(listOf("pin", "real"), model.state.value.sessions.map { it.id })
            assertFalse(model.state.value.canLoadMore)
        } finally {
            client.close()
            Dispatchers.resetMain()
        }
    }
}
