package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.rpc.FakeGateway
import dev.hermeskotlin.core.rpc.event
import dev.hermeskotlin.core.rpc.json
import dev.hermeskotlin.core.rpc.param
import dev.hermeskotlin.core.sessions.ActiveSessions
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.core.sessions.SessionsApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class BackgroundRoster85Test {
    private val url = FakeGateway.URL
    private val enabled = MutableStateFlow(true)
    private val busy = """{"sessions":[
        {"session_id":"stored","subagents":2,"background":1,"tasks":[
            {"subagent_id":"s1","goal":"Read fixtures","status":"running","started_at":100},
            {"subagent_id":"s2","goal":"Check links","status":"queued","started_at":null}]},
        {"session_id":"older","background":2}, {"session_id":"other","subagents":3}]}"""
    private val empty = """{"sessions":[]}"""
    private var answer: String? = busy
    private lateinit var gateway: FakeGateway
    private lateinit var host: ChatHost
    private lateinit var tracker: BackgroundWorkTracker
    private val reads get() = gateway.sent("subagent.roster")

    private suspend fun TestScope.setup(authority: Boolean = false) {
        gateway = FakeGateway(backgroundScope).apply {
            ready = { if (authority) event("gateway.ready", payload = """{"session_authority":true}""") else FakeGateway.QUIET_READY }
            http = { json("""{"messages":[]}""") }
            this.answer = { call ->
                when (call.method) {
                    "subagent.roster" -> this@BackgroundRoster85Test.answer
                    "session.resume" -> """{"session_id":"runtime","running":false}"""
                    "subagent.list" -> """{"subagents":[{"subagent_id":"s1","status":"running","goal":"Read fixtures"},
                        {"subagent_id":"nested","parent_id":"s1","goal":"Check headings","status":"queued"}]}"""
                    "process.list" -> """{"processes":[{"session_id":"p","status":"running"},{"session_id":"q","status":"exited"}]}"""
                    else -> "{}"
                }
            }
        }
        val connection = gateway.start()
        host = ChatHost(connection, SessionsApi(gateway.client), backgroundScope)
        tracker = AttentionTracker(connection, host, ActiveSessions(connection, backgroundScope), backgroundScope,
            backgroundEnabled = enabled).background
    }

    private fun TestScope.observe(profile: String? = null, gateway: GatewayUrl = url) = MutableStateFlow(BackgroundRoster()).also { shown ->
        backgroundScope.launch { tracker.observe(gateway, profile).collect { shown.value = it } }
        runCurrent()
    }

    @Test
    fun oneProfileReadCoversUnopenedChatsAndFoldsOnlyCompressionAliases() = runTest {
        setup()
        val shown = observe("work")
        val same = observe("work")
        assertEquals(BackgroundPhase.Ready, shown.value.phase)
        assertEquals(shown.value, same.value)
        assertEquals("work", reads.single().param("profile"))
        assertEquals(null, reads.single().param("session_id"))
        assertTrue(gateway.sent("session.resume").isEmpty())
        assertTrue(gateway.sent("process.list").isEmpty())
        val row = SessionSummary("stored", lineageIds = listOf("stored", "older"), lineageRootId = "older", parentSessionId = "other")
        val work = shown.value.forSession(row)
        assertEquals(BackgroundWork(3, 2), work.work)
        assertEquals(listOf("Read fixtures", "Check links"), work.tasks.map { it.goal })
        assertEquals(listOf(SubagentStatus.Running, SubagentStatus.Queued), work.tasks.map { it.status })
        assertFalse(shown.value.forSession(SessionSummary("idle", isActive = true)).work.any)
        assertEquals(BackgroundWork(0, 3), shown.value.sessions.getValue("other").work)
    }

    @Test
    fun disabledIdleAndUnobservedDoNotReadAndSnapshotsExpireWithoutPolling() = runTest {
        setup()
        runCurrent()
        assertTrue(reads.isEmpty())
        enabled.value = false
        val shown = observe()
        assertTrue(reads.isEmpty())
        assertEquals(BackgroundPhase.Disabled, shown.value.phase)
        enabled.value = true
        runCurrent()
        assertEquals(null, reads.single().param("profile"))
        advanceTimeBy(BACKGROUND_MAX_AGE_MS + 1)
        runCurrent()
        assertEquals(1, reads.size)
        assertEquals(BackgroundPhase.Stale, shown.value.phase)
        assertTrue(shown.value.sessions.isEmpty())
        tracker.refresh(url, null)
        runCurrent()
        assertEquals(BackgroundPhase.Ready, shown.value.phase)
        gateway.connection.setIdle(true)
        runCurrent()
        gateway.socket.push(event("sessions.changed"))
        advanceTimeBy(2_000)
        assertTrue(shown.value.sessions.isEmpty())
        assertEquals(2, reads.size)
        gateway.connection.setIdle(false)
        runCurrent()
        assertEquals(3, reads.size)
        enabled.value = false
        runCurrent()
        assertTrue(shown.value.sessions.isEmpty())
    }

    @Test
    fun badOrFailedReadIsNotAnEmptySuccessAndRefreshRecovers() = runTest {
        setup()
        val shown = observe()
        for (result in listOf("error:5000", "{}", """{"sessions":null}""", """{"sessions":[{"session_id":false}]}""")) {
            answer = result
            tracker.refresh(url, null)
            runCurrent()
            assertEquals(BackgroundPhase.Failed, shown.value.phase)
            assertTrue(shown.value.sessions.isEmpty())
        }
        answer = empty
        tracker.refresh(url, null)
        runCurrent()
        assertEquals(BackgroundPhase.Ready, shown.value.phase)
        assertTrue(shown.value.sessions.isEmpty())
    }

    @Test
    fun aChangeDuringAReadDiscardsTheOlderReplyAndCoalescesTheBurst() = runTest {
        setup()
        answer = null
        val shown = observe("work")
        val id = reads.single()["id"]
        tracker.refresh(url, "work")
        tracker.refresh(url, "work")
        runCurrent()
        assertEquals(1, reads.size)
        gateway.socket.push(event("sessions.changed", payload = """{"profiles":["work"]}"""))
        gateway.socket.push(event("subagent.complete", "runtime", """{"subagent_id":"s1","status":"completed"}"""))
        runCurrent()
        answer = empty
        gateway.socket.push("""{"jsonrpc":"2.0","id":$id,"result":${busy.replace("\n", " ")}}""")
        runCurrent()
        assertTrue(shown.value.sessions.isEmpty())
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(2, reads.size)
        assertEquals(BackgroundPhase.Ready, shown.value.phase)
        assertTrue(shown.value.sessions.isEmpty())
    }

    @Test
    fun noBorrowedRowsAcrossProfilesGatewaysAndSockets() = runTest {
        setup()
        val work = observe("work")
        answer = empty
        val other = observe("other")
        val away = observe("work", GatewayUrl.parse("https://elsewhere.example"))
        assertTrue(work.value.sessions.isNotEmpty())
        assertTrue(other.value.sessions.isEmpty())
        assertTrue(away.value.sessions.isEmpty())
        assertEquals(listOf("work", "other"), reads.map { it.param("profile") })
        gateway.socket.serverClose(1006, "gone")
        runCurrent()
        assertTrue(work.value.sessions.isEmpty())
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(BackgroundPhase.Ready, work.value.phase)
        assertTrue(work.value.sessions.isEmpty())
        assertEquals(4, reads.size)
    }

    @Test
    fun oldGatewayUsesAttachedChatOnlyAndLearnsRosterOnReconnect() = runTest {
        setup()
        answer = "error:-32601"
        host.open(url, "stored", null, profile = "work")
        runCurrent()
        val work = observe("work")
        val other = observe("other")
        assertEquals(BackgroundPhase.Unsupported, work.value.phase)
        assertTrue(other.value.sessions.isEmpty())
        val row = work.value.sessions.getValue("stored")
        assertEquals(BackgroundWork(1, 2), row.work)
        assertEquals("Check headings", row.tasks.single().children.single().goal)
        assertEquals("runtime", gateway.sent("process.list").single().param("session_id"))
        val before = reads.size
        gateway.socket.push(event("sessions.changed"))
        advanceTimeBy(60_000)
        assertEquals(before, reads.size)
        assertTrue(gateway.sent("process.list").size <= 2)
        answer = busy
        gateway.socket.serverClose(1006, "gone")
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(BackgroundPhase.Ready, work.value.phase)
        assertTrue("other" in work.value.sessions)
    }

    @Test
    fun stopsOnLastObserverAndDoesNotReplayAfterAProfileSwitch() = runTest {
        setup()
        val shown = MutableStateFlow(BackgroundRoster())
        val first = backgroundScope.launch { tracker.observe(url, "work").collect { shown.value = it } }
        runCurrent()
        assertTrue(shown.value.sessions.isNotEmpty())
        first.cancel()
        runCurrent()
        answer = null
        gateway.socket.push(event("sessions.changed"))
        advanceTimeBy(2_000)
        assertEquals(1, reads.size)
        val again = observe("work")
        assertTrue(again.value.sessions.isEmpty())
        advanceTimeBy(12_000)
        runCurrent()
        assertEquals(BackgroundPhase.Failed, again.value.phase)
        assertEquals(2, reads.size)
    }

    @Test
    fun finishedTasksAreNotClaimedLiveAndBadIdentifiersCannotCreateConversations() = runTest {
        setup()
        answer = """{"sessions":[{"session_id":"old","subagents":1,"tasks":[
            {"subagent_id":"ended","goal":"Already over","status":"completed","started_at":null}]},
            {"session_id":"good","subagents":1,"background":0,"tasks":[
            {"subagent_id":"s","goal":"Real work","status":"running","started_at":null}]},
            {"session_id":" ","subagents":9},{"session_id":3,"background":2},{"session_id":"bad","subagents":-1}]}"""
        val shown = observe()
        assertEquals(setOf("good"), shown.value.sessions.keys)
        assertEquals("Real work", shown.value.sessions.getValue("good").tasks.single().goal)
    }

    @Test
    fun lifecycleEventsReplaceTheWholeSnapshotWithoutTokenOrToolPolling() = runTest {
        setup()
        val shown = observe("work")
        gateway.socket.push(event("sessions.changed", payload = """{"profiles":["other"]}"""))
        repeat(15) { gateway.socket.push(event("subagent.tool", "rt")) }
        gateway.socket.push(event("tool.complete", "rt", """{"tool_id":"t","name":"terminal","result":{"exit_code":0}}"""))
        gateway.socket.push(event("agent.terminal.output", "rt", """{"process_id":"p","chunk":"hello"}"""))
        advanceTimeBy(2_000)
        assertEquals(1, reads.size)
        answer = empty
        gateway.socket.push(event("terminal.close", "rt", """{"process_id":"p"}"""))
        gateway.socket.push(event("message.complete", "rt"))
        advanceTimeBy(2_000)
        assertEquals(2, reads.size)
        assertTrue(shown.value.sessions.isEmpty())
        answer = busy
        gateway.socket.push(event("subagent.start", "rt", """{"subagent_id":"s1"}"""))
        advanceTimeBy(2_000)
        assertEquals(3, reads.size)
        assertTrue(shown.value.sessions.isNotEmpty())
        answer = """{"sessions":[{"session_id":"stored","background":2}]}"""
        gateway.socket.push(event("tool.complete", "rt", """{"tool_id":"t2","name":"terminal","args":{"background":true},"result":{"session_id":"proc"}}"""))
        advanceTimeBy(2_000)
        assertEquals(4, reads.size)
        assertEquals(BackgroundWork(processes = 2), shown.value.sessions.getValue("stored").work)
    }

    @Test
    fun authorityDenialNeverDropsTheProfileOrFallsBackToARuntimeRead() = runTest {
        setup(authority = true)
        answer = "error:4001:permission_denied"
        val work = observe("work")
        assertEquals(BackgroundPhase.Failed, work.value.phase)
        assertEquals("work", reads.single().param("profile"))
        assertTrue(gateway.sent("process.list").isEmpty())
        assertTrue(gateway.sent("subagent.list").isEmpty())
        answer = busy
        tracker.refresh(url, "work")
        runCurrent()
        assertEquals(BackgroundPhase.Ready, work.value.phase)
        assertEquals(listOf("work", "work"), reads.map { it.param("profile") })
    }

    @Test
    fun onlyEnrichesMatchingRootsFromTheSameAttachedProfileAndDoesNotCountThemTwice() = runTest {
        setup()
        host.open(url, "stored", null, profile = "work")
        runCurrent()
        val work = observe("work").value.sessions.getValue("stored")
        assertEquals(BackgroundWork(1, 2), work.work)
        assertEquals("Check headings", work.tasks.first().children.single().goal)
        assertEquals(SubagentStatus.Queued, work.tasks[1].status)
        val listReads = gateway.sent("subagent.list").size
        val other = observe("other").value.sessions.getValue("stored")
        assertTrue(other.tasks.all { it.children.isEmpty() })
        assertEquals(listReads, gateway.sent("subagent.list").size)
        assertTrue(gateway.sent("delegation.status").isEmpty())
    }

    @Test
    fun pendingReadCannotExtendTheLastSuccessfulSnapshotIndefinitely() = runTest {
        setup()
        val shown = observe()
        advanceTimeBy(BACKGROUND_MAX_AGE_MS - 1_000)
        answer = null
        gateway.socket.push(event("sessions.changed"))
        advanceTimeBy(1_100)
        runCurrent()
        assertEquals(BackgroundPhase.Stale, shown.value.phase)
        assertTrue(shown.value.sessions.isEmpty())
        assertEquals(2, reads.size)
    }

    @Test
    fun unavailableLegacyListCannotReanimateCachedChildrenAfterReconnect() = runTest {
        setup()
        answer = "error:-32601"
        host.open(url, "stored", null, profile = "work")
        runCurrent()
        val shown = observe("work")
        assertEquals(2, shown.value.sessions.getValue("stored").work.subagents)
        val previous = gateway.answer
        gateway.answer = { call -> if (call.method == "subagent.list") "error:-32601" else previous(call) }
        gateway.socket.serverClose(1006, "gone")
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(BackgroundPhase.Unsupported, shown.value.phase)
        assertEquals(BackgroundWork(processes = 1), shown.value.sessions.getValue("stored").work)
    }
}
