package dev.hermeskotlin.ui.admin

import dev.hermeskotlin.core.admin.AdminActionStart
import dev.hermeskotlin.core.admin.GatewayRestartWait5
import dev.hermeskotlin.core.admin.MaintenanceApi
import dev.hermeskotlin.core.admin.RestartWait5State
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.rw5_cancelled
import dev.hermeskotlin.ui.resources.rw5_gave_up
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Maintenance's Restart through the restart that waits for live chats, against fakes. */
@OptIn(ExperimentalCoroutinesApi::class)
class MaintenanceRestartWait5Test {

    private val url = GatewayUrl.parse("https://hermes.fixture.example")
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    /** A gateway that answers health and, for a restart, a started action; [posts] counts the restarts it saw. */
    private fun api(posts: MutableList<String>) = MaintenanceApi(createHttpClient(MockEngine { request ->
        val path = request.url.encodedPath
        if (request.method == HttpMethod.Post) posts += path
        when {
            path.endsWith("api/health") -> respond("""{"ok":true,"version":"0.1"}""", HttpStatusCode.OK, json)
            path.endsWith("api/gateway/restart") -> respond("""{"ok":true,"name":"gateway-restart"}""", HttpStatusCode.OK, json)
            path.contains("api/actions/") -> respond("""{"name":"gateway-restart","running":false,"exit_code":0,"lines":["done"]}""", HttpStatusCode.OK, json)
            else -> respond("""{}""", HttpStatusCode.OK, json)
        }
    }))

    @Test
    fun restartWaitsAndTheStartedRestartIsFollowed() = runTest {
        val posts = mutableListOf<String>()
        val counts = ArrayDeque(listOf(1, 0))
        val wait = GatewayRestartWait5(
            liveCount = { _, _ -> ApiResult.Success(counts.removeFirstOrNull() ?: 0) },
            restart = { _, _ -> ApiResult.Success(AdminActionStart(name = MaintenanceApi.ACTION_RESTART)) },
            scope = backgroundScope,
            clock = { testScheduler.currentTime },
        )
        val model = MaintenanceViewModel(api(posts), null, null, wait)
        model.bind(url, null)

        model.restartWhenIdle()
        runCurrent()
        assertIs<RestartWait5State.Waiting>(wait.state.value)
        testScheduler.advanceTimeBy(GatewayRestartWait5.POLL_MS + 1)
        val started = assertIs<RestartWait5State.Started>(wait.state.value)

        model.takeRestartWaitOutcome(started)

        assertEquals(MaintenanceApi.ACTION_RESTART, model.state.value.action?.name)
        assertEquals(RestartWait5State.Idle, wait.state.value)
    }

    @Test
    fun givingUpIsSaidAndCancelSaysNothingWasSent() = runTest {
        val wait = GatewayRestartWait5(
            liveCount = { _, _ -> ApiResult.Success(2) },
            restart = { _, _ -> error("must not restart") },
            scope = backgroundScope,
            clock = { testScheduler.currentTime },
        )
        val model = MaintenanceViewModel(api(mutableListOf()), null, null, wait)
        model.bind(url, null)

        model.takeRestartWaitOutcome(RestartWait5State.GaveUp(url, null, 2))
        assertEquals(Res.string.rw5_gave_up, model.notice.value?.res)
        assertTrue(model.notice.value?.error == true)

        model.restartWhenIdle()
        runCurrent()
        model.cancelRestartWait()
        assertEquals(RestartWait5State.Idle, wait.state.value)
        assertEquals(Res.string.rw5_cancelled, model.notice.value?.res)
    }

    @Test
    fun anotherGatewaysOutcomeIsLeftAlone() = runTest {
        val model = MaintenanceViewModel(api(mutableListOf()), null, null, null)
        model.bind(url, null)

        model.takeRestartWaitOutcome(RestartWait5State.GaveUp(GatewayUrl.parse("https://other.fixture.example"), null, 1))

        assertEquals(null, model.notice.value?.res)
    }

    @Test
    fun withoutTheWaiterRestartGoesAtOnce() = runTest {
        val posts = mutableListOf<String>()
        val model = MaintenanceViewModel(api(posts), null, null, null)
        model.bind(url, null)

        model.restartWhenIdle()
        kotlinx.coroutines.withContext(Dispatchers.Default) {
            kotlinx.coroutines.withTimeout(10_000) { while (posts.isEmpty()) kotlinx.coroutines.delay(10) }
        }

        assertEquals(listOf("/api/gateway/restart"), posts.toList())
    }

    @Test
    fun minutesLeftRoundUp() {
        assertEquals(30, restartWait5MinutesLeft(30 * 60_000L, 0))
        assertEquals(1, restartWait5MinutesLeft(1, 0))
        assertEquals(0, restartWait5MinutesLeft(5, 10))
    }
}
