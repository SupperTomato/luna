package dev.hermeskotlin.ui.skilltools

import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.skilltools.CuratorApi
import dev.hermeskotlin.ui.resources.*
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.statement.HttpResponsePipeline
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Run now follows the curator pass to its end. */
@OptIn(ExperimentalCoroutinesApi::class)
class CuratorViewModelTest {
    private val url = GatewayUrl.parse("https://hermes.example.ts.net")
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    @Test
    fun runNowFollowsThePassToItsEnd() = runTest {
        var started = false
        val api = CuratorApi(createHttpClient(MockEngine { req ->
            when (req.url.encodedPath) {
                "/api/curator" -> respond("""{"enabled":true,"paused":false,"interval_hours":168}""", HttpStatusCode.OK, json)
                "/api/config" -> respond("""{"curator":{"consolidate":false}}""", HttpStatusCode.OK, json)
                "/api/curator/run" -> { started = true; respond("""{"ok":true,"name":"curator-run"}""", HttpStatusCode.OK, json) }
                "/api/actions/curator-run/status" ->
                    if (!started) respond("""{"detail":"Not Found"}""", HttpStatusCode.NotFound, json)
                    else respond("""{"running":false,"exit_code":0,"lines":["Archived 2 skills"]}""", HttpStatusCode.OK, json)
                else -> respond("{}", HttpStatusCode.OK, json)
            }
        }))
        var ended = 0
        val model = CuratorViewModel(api, DiagnosticsLog())
        model.onRunEnded = { ended++ }
        model.bind(url, "work")
        model.state.first { it.status != null && it.consolidate == false }
        assertNull(model.state.value.run)
        model.runNow()
        val done = model.state.first { it.run?.running == false }
        assertEquals(listOf("Archived 2 skills"), done.run!!.lines)
        assertEquals(Res.string.st3_curator_run_done, model.notice.value?.res)
        assertEquals(1, ended)
    }

    /**
     * The quiet follower from the bind has read how the last pass ended, and Run now cancels it before it acts on that.
     * NonCancellable stands for a follower already past its read on another thread, where a cancel comes too late (the
     * overlap CuratorViewModel allows for): the old answer must neither end the pass just started nor tell of it.
     */
    @Test
    fun aLateAnswerAboutTheLastPassDoesntEndTheOneRunNowStarted() = runTest {
        // The model and the gateway both on the test's clock, so each step has finished when the test looks.
        val scheduled = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(scheduled)
        val statusPath = "/api/actions/curator-run/status"
        var reads = 0
        val client = createHttpClient(MockEngine(MockEngineConfig().apply {
            dispatcher = scheduled
            addHandler { req ->
                val body = when (req.url.encodedPath) {
                    "/api/curator" -> """{"enabled":true,"paused":false,"interval_hours":168}"""
                    "/api/config" -> """{"curator":{"consolidate":false}}"""
                    "/api/curator/run" -> """{"ok":true,"name":"curator-run"}"""
                    statusPath -> when (++reads) {
                        1 -> """{"running":false,"exit_code":0,"lines":["Earlier pass"]}"""
                        2 -> """{"running":true,"lines":["Reviewing skills"]}"""
                        else -> """{"running":false,"exit_code":0,"lines":["Archived 2 skills"]}"""
                    }
                    else -> "{}"
                }
                respond(body, HttpStatusCode.OK, json)
            }
        }))
        // Holds the first status answer in the follower's own coroutine, once it's read and before the model sees it.
        val answered = CompletableDeferred<Unit>()
        val letGo = CompletableDeferred<Unit>()
        client.responsePipeline.intercept(HttpResponsePipeline.After) {
            if (context.request.url.encodedPath == statusPath && answered.complete(Unit)) {
                withContext(NonCancellable) { letGo.await() }
            }
        }
        var ended = 0
        val model = CuratorViewModel(CuratorApi(client), DiagnosticsLog())
        model.onRunEnded = { ended++ }

        model.bind(url, "work")
        runCurrent()
        assertTrue(answered.isCompleted, "setup: the quiet follower never got the last pass's answer")
        model.runNow()
        runCurrent()
        val going = CuratorRun(running = true, lines = listOf("Reviewing skills"))
        assertEquals(going, model.state.value.run, "setup: the new pass isn't being followed")

        letGo.complete(Unit)
        runCurrent()
        assertEquals(going, model.state.value.run, "the last pass's answer ended the one Run now started")
        assertNull(model.notice.value)
        assertEquals(0, ended)

        // The new pass's own end is still told, once.
        advanceUntilIdle()
        assertEquals(CuratorRun(running = false, lines = listOf("Archived 2 skills")), model.state.value.run)
        assertEquals(Res.string.st3_curator_run_done, model.notice.value?.res)
        assertEquals(1, ended)
    }
}
