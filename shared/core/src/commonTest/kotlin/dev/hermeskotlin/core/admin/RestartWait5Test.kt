package dev.hermeskotlin.core.admin

import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.createHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The restart that waits for live chats, against fake counts: it waits, restarts once idle, gives up, cancels. */
@OptIn(ExperimentalCoroutinesApi::class)
class RestartWait5Test {

    private val url = GatewayUrl.parse("https://hermes.fixture.example")
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    /** A waiter whose live counts come from [counts] in turn (the last one repeats), with its restarts counted. */
    private class Rig(scope: TestScope, counts: List<ApiResult<Int>>, maxMisses: Int = 3) {
        val restarts = mutableListOf<String?>()
        var reads = 0
        val wait = GatewayRestartWait5(
            liveCount = { _, _ -> counts[minOf(reads++, counts.lastIndex)] },
            restart = { _, profile ->
                restarts += profile
                ApiResult.Success(AdminActionStart(name = MaintenanceApi.ACTION_RESTART))
            },
            scope = scope.backgroundScope,
            clock = { scope.testScheduler.currentTime },
            pollMs = 5_000,
            maxWaitMs = 30 * 60_000L,
            maxMisses = maxMisses,
        )
    }

    @Test
    fun waitsWhileChatsAreLiveAndRestartsOnceTheyFinish() = runTest {
        val rig = Rig(this, listOf(ApiResult.Success(2), ApiResult.Success(1), ApiResult.Success(0)))

        rig.wait.restartWhenIdle(url, "work")
        runCurrent()
        val waiting = assertIs<RestartWait5State.Waiting>(rig.wait.state.value)
        assertEquals(2, waiting.live)
        assertEquals(30 * 60_000L, waiting.deadlineAt - waiting.startedAt)
        assertTrue(rig.restarts.isEmpty())

        advanceTimeBy(5_001)
        assertEquals(1, assertIs<RestartWait5State.Waiting>(rig.wait.state.value).live)
        assertTrue(rig.restarts.isEmpty())

        advanceTimeBy(5_001)
        val started = assertIs<RestartWait5State.Started>(rig.wait.state.value)
        assertEquals(false, started.interrupting)
        assertEquals(listOf<String?>("work"), rig.restarts)
    }

    @Test
    fun anIdleGatewayRestartsAtOnce() = runTest {
        val rig = Rig(this, listOf(ApiResult.Success(0)))

        rig.wait.restartWhenIdle(url, null)
        runCurrent()

        assertIs<RestartWait5State.Started>(rig.wait.state.value)
        assertEquals(1, rig.restarts.size)
    }

    @Test
    fun givesUpAfterThirtyMinutesWithoutRestarting() = runTest {
        val rig = Rig(this, listOf(ApiResult.Success(3)))

        rig.wait.restartWhenIdle(url, null)
        runCurrent()
        advanceTimeBy(29 * 60_000L)
        assertIs<RestartWait5State.Waiting>(rig.wait.state.value)
        advanceTimeBy(2 * 60_000L)

        assertEquals(3, assertIs<RestartWait5State.GaveUp>(rig.wait.state.value).live)
        assertTrue(rig.restarts.isEmpty())
        // About one read every five seconds, not a busy loop.
        assertTrue(rig.reads in 360..375, "reads ${rig.reads}")
    }

    @Test
    fun cancelStopsTheWaitAndSendsNothing() = runTest {
        val rig = Rig(this, listOf(ApiResult.Success(1), ApiResult.Success(0)))

        rig.wait.restartWhenIdle(url, null)
        runCurrent()
        rig.wait.cancel(url)
        advanceTimeBy(60_000)

        assertEquals(RestartWait5State.Idle, rig.wait.state.value)
        assertTrue(rig.restarts.isEmpty())
    }

    @Test
    fun cancelForAnotherGatewayLeavesTheWait() = runTest {
        val rig = Rig(this, listOf(ApiResult.Success(1)))

        rig.wait.restartWhenIdle(url, null)
        runCurrent()
        rig.wait.cancel(GatewayUrl.parse("https://other.fixture.example"))

        assertIs<RestartWait5State.Waiting>(rig.wait.state.value)
    }

    @Test
    fun restartNowInterruptsWhileWaiting() = runTest {
        val rig = Rig(this, listOf(ApiResult.Success(4)))

        rig.wait.restartWhenIdle(url, null)
        runCurrent()
        rig.wait.restartNow(url, null)
        runCurrent()
        advanceTimeBy(60_000)

        assertEquals(true, assertIs<RestartWait5State.Started>(rig.wait.state.value).interrupting)
        assertEquals(1, rig.restarts.size)
    }

    @Test
    fun aSecondRestartWhileWaitingIsIgnored() = runTest {
        val rig = Rig(this, listOf(ApiResult.Success(1)))

        rig.wait.restartWhenIdle(url, null)
        runCurrent()
        rig.wait.restartWhenIdle(GatewayUrl.parse("https://other.fixture.example"), null)
        runCurrent()

        assertEquals(url, assertIs<RestartWait5State.Waiting>(rig.wait.state.value).gateway)
    }

    @Test
    fun aGatewayAwayTooLongStopsTheWait() = runTest {
        val rig = Rig(this, listOf(ApiResult.Unavailable("down")), maxMisses = 3)

        rig.wait.restartWhenIdle(url, null)
        runCurrent()
        advanceTimeBy(60_000)

        assertEquals("down", assertIs<RestartWait5State.Failed>(rig.wait.state.value).message)
        assertTrue(rig.restarts.isEmpty())
    }

    @Test
    fun anExpiredSignInIsSaidAsSuch() = runTest {
        val rig = Rig(this, listOf(ApiResult.SessionExpired))

        rig.wait.restartWhenIdle(url, null)
        runCurrent()

        assertTrue(assertIs<RestartWait5State.Failed>(rig.wait.state.value).sessionExpired)
    }

    @Test
    fun clearOutcomeForgetsOnlyAFinishedWait() = runTest {
        val rig = Rig(this, listOf(ApiResult.Success(1)))
        rig.wait.restartWhenIdle(url, null)
        runCurrent()

        rig.wait.clearOutcome()
        assertIs<RestartWait5State.Waiting>(rig.wait.state.value)

        rig.wait.restartNow(url, null)
        runCurrent()
        rig.wait.clearOutcome()
        assertEquals(RestartWait5State.Idle, rig.wait.state.value)
    }

    @Test
    fun theLiveCountComesFromActiveWork() = runTest {
        val paths = mutableListOf<String>()
        val api = RestartWait5Api(createHttpClient(MockEngine { request ->
            paths += request.url.encodedPath
            respond("""{"active_work":[{"kind":"chat","title":"T"},{"kind":"cron"}],"count":2}""", HttpStatusCode.OK, json)
        }))

        assertEquals(ApiResult.Success(2), api.liveCount(url, "work"))
        assertEquals(listOf("/api/hermes/update/active-work"), paths)
    }

    @Test
    fun anOlderGatewayFallsBackToTheStatusTurnCount() = runTest {
        val paths = mutableListOf<String>()
        val api = RestartWait5Api(createHttpClient(MockEngine { request ->
            paths += request.url.encodedPath
            if (request.url.encodedPath.endsWith("active-work")) respond("""{"detail":"Not Found"}""", HttpStatusCode.NotFound, json)
            else respond("""{"version":"0.1","active_agents":3,"gateway_running":true}""", HttpStatusCode.OK, json)
        }))

        assertEquals(ApiResult.Success(3), api.liveCount(url, null))
        assertEquals(listOf("/api/hermes/update/active-work", "/api/status"), paths)
    }

    @Test
    fun theWaitReadsEveryFiveSecondsForThirtyMinutes() {
        assertEquals(30 * 60_000L, GatewayRestartWait5.MAX_WAIT_MS)
        assertEquals(5_000L, GatewayRestartWait5.POLL_MS)
    }
}
