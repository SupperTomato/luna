package dev.hermeskotlin.ui.admin

import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.kanban4.Kanban4Api
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.ui.chatfinish5.ChatFinish5JobFocus
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A receipt card's task opened on the board (chatfinish5): its board, its lane, its sheet; a gone task in words. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatFinish5KanbanFocusTest {
    private val gw = GatewayUrl.parse("https://fixture.example")
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
        ChatFinish5JobFocus.clear()
    }

    /** Two boards: the current one holds t_1 in Todo, "ops" holds t_9 in Review. The boards each read are kept. */
    private class Fake {
        val boardReads = mutableListOf<String?>()
        val taskReads = mutableListOf<String>()
    }

    private fun api(f: Fake) = Kanban4Api(createHttpClient(MockEngine { req ->
        val path = req.url.encodedPath.substringAfter("/api/plugins/kanban/")
        val board = req.url.parameters["board"]
        when {
            path == "boards" -> respond(
                """{"boards":[{"slug":"default","name":"Default","is_current":true,"total":1},{"slug":"ops","name":"Ops","total":1}],"current":"default"}""",
                HttpStatusCode.OK, json,
            )
            path == "board" -> {
                f.boardReads += board
                val (id, status) = if (board == "ops") "t_9" to "review" else "t_1" to "todo"
                respond(
                    """{"columns":[{"name":"$status","tasks":[{"id":"$id","title":"Call the plumber","status":"$status"}]}],"assignees":[],"latest_event_id":${f.boardReads.size},"now":100}""",
                    HttpStatusCode.OK, json,
                )
            }
            path.startsWith("tasks/") -> {
                val id = path.substringAfter("tasks/")
                f.taskReads += id
                respond("""{"task":{"id":"$id","title":"Call the plumber","status":"review"}}""", HttpStatusCode.OK, json)
            }
            else -> respond("""{"ok":true}""", HttpStatusCode.OK, json)
        }
    }))

    @Test
    fun aTaskOnAnotherBoardOpensThereWithItsLaneAndSheet() = runTest {
        val f = Fake()
        val model = Kanban4BoardViewModel(api(f), null, null)
        // As the page does: bind first, then the card's task.
        model.bind(gw, null)
        model.focusTask("ops", "t_9")
        val state = model.state.first { it.detail != null }
        assertEquals("ops", state.shownBoard)
        assertEquals("review", state.lane)
        assertEquals("t_9", state.open)
        assertEquals(listOf("t_9"), f.taskReads)
        assertNull(model.notice.value)
    }

    @Test
    fun aTaskOnTheBoardAlreadyShownIsReadAgainAndOpened() = runTest {
        val f = Fake()
        val model = Kanban4BoardViewModel(api(f), null, null)
        model.bind(gw, null)
        model.state.first { it.view != null }
        val readsBefore = f.boardReads.size
        model.focusTask(null, "t_1")
        val state = model.state.first { it.detail != null }
        // The board was read again: the task may have been made after the last read.
        assertTrue(f.boardReads.size > readsBefore)
        assertEquals("todo", state.lane)
        assertEquals("t_1", state.open)
    }

    @Test
    fun aTaskTheBoardNoLongerHoldsIsSaidInWords() = runTest {
        val f = Fake()
        val model = Kanban4BoardViewModel(api(f), null, null)
        model.bind(gw, null)
        model.focusTask(null, "t_404")
        val notice = model.notice.first { it != null }!!
        assertTrue(notice.error)
        assertEquals(listOf<Any>("t_404"), notice.args)
        assertNull(model.state.value.open)
        assertTrue(f.taskReads.isEmpty())
    }

    @Test
    fun aJobIsTakenOnceWhenItsGatewayListsIt() {
        ChatFinish5JobFocus.request("https://fixture.example", "job1")
        // Another gateway's page, or a list still loading without it, leaves the ask waiting.
        assertNull(ChatFinish5JobFocus.take("https://other.example", listOf("job1"), loading = false))
        assertNull(ChatFinish5JobFocus.take("https://fixture.example", emptyList(), loading = true))
        assertEquals("job1", ChatFinish5JobFocus.take("https://fixture.example", listOf("job0", "job1"), loading = false))
        assertNull(ChatFinish5JobFocus.take("https://fixture.example", listOf("job1"), loading = false))
    }

    @Test
    fun aJobThatIsGoneDropsTheAsk() {
        ChatFinish5JobFocus.request("https://fixture.example", "gone")
        assertNull(ChatFinish5JobFocus.take("https://fixture.example", listOf("job0"), loading = false))
        // Dropped: a later list that happens to hold the id doesn't jump to it.
        assertNull(ChatFinish5JobFocus.take("https://fixture.example", listOf("gone"), loading = false))
    }
}
