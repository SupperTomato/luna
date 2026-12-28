package dev.hermeskotlin.ui.admin

import dev.hermeskotlin.core.admin.AdminJson
import dev.hermeskotlin.core.admin.KanbanFleetApi
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.kanban4.Kanban4Api
import dev.hermeskotlin.core.kanban4.Kanban4TaskDetail
import dev.hermeskotlin.core.kanban4.KanbanRecovery
import dev.hermeskotlin.core.kanban4.recovery
import dev.hermeskotlin.core.network.createHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class KanbanTasks85Test {
    private val url = GatewayUrl.parse("https://fixture.example")
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private class Plugin {
        var status = "blocked"
        var body = "Draft one"
        var run = 8
        var wrongId = false
        var conflict = false
        var badAck = false
        var unavailable = false
        var waitRead: CompletableDeferred<Unit>? = null
        val reading = CompletableDeferred<Unit>()
        var waitBoards: CompletableDeferred<Unit>? = null
        var holdWrite: CompletableDeferred<Unit>? = null
        val reads = mutableListOf<String?>()
        val writes = mutableListOf<String>()
        val detailReads = mutableListOf<String?>()
        fun card(id: String = "t_1") = """{"id":"$id","title":"Report","body":"$body","status":"$status","assignee":"alpha"}"""
        fun detail(): String {
            val id = if (wrongId) "t_other" else "t_1"
            if (status != "running") return """{"task":${card(id)},"events":[{"id":4,"kind":"blocked","payload":{"reason":"Need input"}}]}"""
            return """{"task":{"id":"$id","status":"running","assignee":"alpha","current_run_id":$run,
                "diagnostics":[{"kind":"stale_running","actions":[{"kind":"reclaim","suggested":true,"payload":{"command":"ignore"}}]}]},
                "runs":[{"id":$run,"task_id":"t_1","status":"running","started_at":120,"ended_at":null}]}"""
        }
    }

    private fun client(g: Plugin) = createHttpClient(MockEngine { req ->
        val path = req.url.encodedPath.substringAfter("/api/plugins/kanban/")
        val board = req.url.parameters["board"]
        if (req.method != HttpMethod.Get) {
            g.writes += "${req.method.value} $path $board ${req.url.parameters["profile"]} ${req.body.toByteArray().decodeToString()}"
            g.holdWrite?.await()
            when {
                g.conflict -> respond("""{"detail":"Claim ended"}""", HttpStatusCode.Conflict, json)
                g.badAck -> respond("""{"ok":true,"task_id":"t_other","run_id":8}""", HttpStatusCode.OK, json)
                else -> {
                    g.status = "review" // Not every unblock lands in Ready.
                    respond(if (path == "tasks/t_1") """{"task":${g.card()}}""" else """{"ok":true,"task_id":"t_1","run_id":8}""", HttpStatusCode.OK, json)
                }
            }
        } else if (path == "boards") {
            g.waitBoards?.await()
            respond("""{"boards":[{"slug":"ops"},{"slug":"lab"}],"current":"ops"}""", HttpStatusCode.OK, json)
        } else {
            if (path != "orchestration") g.reads += board
            when (path) {
                "board" -> respond("""{"columns":[{"name":"${g.status}","tasks":[${g.card()}]}]}""", HttpStatusCode.OK, json)
                "tasks/t_1" -> {
                    g.detailReads += board
                    g.waitRead?.let { g.reading.complete(Unit); it.await() }
                    if (g.unavailable) respond("""{"detail":"Task gone"}""", HttpStatusCode.NotFound, json)
                    else respond(g.detail(), HttpStatusCode.OK, json)
                }
                "diagnostics" -> respond("""{"detail":"No access"}""", HttpStatusCode.Forbidden, json)
                else -> respond("{}", HttpStatusCode.OK, json)
            }
        }
    })

    private fun model(g: Plugin) = Kanban4BoardViewModel(Kanban4Api(client(g)), null, null).also { it.bind(url, "dev") }

    private suspend fun Kanban4BoardViewModel.open(): Kanban4TaskDetail {
        state.first { it.view != null }
        openTask("t_1")
        return assertNotNull(state.first { it.detail != null }.detail)
    }

    @Test
    fun fleetPinsCurrentBoardForEveryReadAndReportsMissingDiagnostics() = runTest {
        val g = Plugin()
        val fleet = KanbanFleetViewModel(KanbanFleetApi(client(g)), null)
        fleet.bind(url, "dev")
        fleet.state.first { it.orchestration != null }
        assertEquals(listOf<String?>("ops", "ops", "ops", "ops"), g.reads)
        assertEquals("No access", fleet.state.value.loadError?.raw)
        assertNull(fleet.state.value.diagnostics)
    }

    @Test
    fun missingBoardCannotOpenSameTaskOnTheDefaultBoard() = runTest {
        val g = Plugin().apply { waitBoards = CompletableDeferred() }
        val vm = model(g)
        vm.focusTask("old", "t_1")
        g.waitBoards!!.complete(Unit)
        vm.state.first { it.view != null || it.loadError != null }
        assertTrue(vm.notice.value?.error == true || vm.state.value.loadError != null)
        assertNull(vm.state.value.open)
        assertTrue(g.detailReads.isEmpty())
    }

    @Test
    fun wrongOrMissingDetailEndsLoadingWithoutTakingAnotherTasksActions() = runTest {
        for (wrong in listOf(false, true)) {
            val vm = model(Plugin().apply { wrongId = wrong; unavailable = !wrong })
            vm.state.first { it.view != null }
            vm.openTask("t_1")
            kotlinx.coroutines.flow.combine(vm.state, vm.notice) { state, notice -> state.detail != null || state.detailError != null || notice != null }.first { it }
            assertNull(vm.state.value.detail)
            assertTrue(vm.state.value.detailError?.error == true)
        }
    }

    @Test
    fun moveMenuCannotBypassUnblockReview() = runTest {
        val g = Plugin()
        val vm = model(g)
        vm.open()
        vm.move("t_1", "ready")
        vm.busy.first { it == null }
        assertTrue(g.writes.isEmpty())
        assertEquals("blocked", vm.state.value.detail?.task?.status)
        assertTrue(vm.notice.value?.error == true)
    }

    @Test
    fun changingTheWorkAfterReviewDoesNotUnblockTheNewInstructions() = runTest {
        val g = Plugin()
        val vm = model(g)
        val reviewed = vm.open()
        g.body = "Draft two"
        vm.recover(reviewed)
        vm.notice.first { it != null }
        assertTrue(g.writes.isEmpty())
        assertTrue(vm.notice.value?.error == true)
    }

    @Test
    fun explicitUnblockSendsOneScopedPatchAndShowsActualLandingLane() = runTest {
        val g = Plugin().apply { holdWrite = CompletableDeferred() }
        val vm = model(g)
        val reviewed = vm.open()
        assertTrue(g.writes.isEmpty())
        vm.recover(reviewed)
        vm.recover(reviewed)
        assertNotNull(vm.busy.value)
        g.holdWrite!!.complete(Unit)
        vm.state.first { it.detail?.task?.status == "review" && it.view?.task("t_1")?.status == "review" }
        assertEquals(listOf("""PATCH tasks/t_1 ops dev {"status":"ready"}"""), g.writes)
        assertTrue(vm.notice.value?.error == false)
    }

    @Test
    fun reclaimNamesOnlyTheReviewedRunAndNeverFallsBackOrDispatches() = runTest {
        val g = Plugin().apply { status = "running"; conflict = true }
        val vm = model(g)
        val reviewed = vm.open()
        assertTrue(g.writes.isEmpty())
        vm.recover(reviewed)
        assertTrue(vm.busy.value != null || vm.notice.value != null)
        assertEquals("Claim ended", vm.notice.first { it != null }?.raw)
        assertEquals(listOf("POST runs/8/terminate ops dev {}"), g.writes)
        assertEquals("running", vm.state.value.view?.task("t_1")?.status)
    }

    @Test
    fun changedStatusDuringReviewOrClosedSheetNeverSendsThePatch() = runTest {
        val g = Plugin()
        val vm = model(g)
        val reviewed = vm.open()
        g.status = "running"
        vm.recover(reviewed)
        assertTrue(vm.busy.value != null || vm.notice.value != null)
        assertTrue(vm.notice.first { it != null }!!.error)
        assertTrue(g.writes.isEmpty())
        g.status = "blocked"
        val again = vm.open()
        g.waitRead = CompletableDeferred()
        vm.recover(again)
        assertNotNull(vm.busy.value)
        g.reading.await()
        vm.closeTask()
        g.waitRead!!.complete(Unit)
        vm.busy.first { it == null }
        assertTrue(g.writes.isEmpty())
    }

    @Test
    fun onlyAnAdvertisedReclaimForTheSameCurrentOpenRunIsOffered() {
        val raw = Plugin().apply { status = "running" }.detail()
        val detail = AdminJson.decodeFromString(Kanban4TaskDetail.serializer(), raw)
        val run = detail.runs.single()
        assertEquals(KanbanRecovery.Reclaim(8), detail.recovery())
        assertNull(detail.copy(runs = listOf(run.copy(endedAt = 1000))).recovery())
        assertNull(detail.copy(runs = listOf(run.copy(taskId = "t_other"))).recovery())
        assertNull(detail.copy(runs = listOf(run.copy(id = 9))).recovery())
        assertNull(detail.copy(task = detail.task.copy(currentRunId = null)).recovery())
        assertNull(detail.copy(task = detail.task.copy(status = "blocked")).recovery())
        for (hint in listOf("cli_hint", "reassign", "unsupported")) {
            assertNull(AdminJson.decodeFromString(Kanban4TaskDetail.serializer(), raw.replace("reclaim", hint)).recovery())
        }
    }

    @Test
    fun aMismatchedReceiptIsNotSuccess() = runTest {
        val g = Plugin().apply { status = "running"; badAck = true }
        val vm = model(g)
        vm.recover(vm.open())
        assertTrue(vm.busy.value != null || vm.notice.value != null)
        assertTrue(vm.notice.first { it != null }!!.error)
        assertEquals(1, g.writes.size)
    }

    @Test
    fun changedRunBetweenReviewAndConfirmationDoesNotGetReclaimed() = runTest {
        val g = Plugin().apply { status = "running" }
        val vm = model(g)
        val reviewed = vm.open()
        g.run++
        vm.recover(reviewed)
        assertTrue(vm.busy.value != null || vm.notice.value != null)
        assertTrue(vm.notice.first { it != null }!!.error)
        assertTrue(g.writes.isEmpty())
    }

    @Test
    fun reclaimReadsBackAndNeverCallsTaskWideReclaimOrDispatch() = runTest {
        val g = Plugin().apply { status = "running" }
        val vm = model(g)
        vm.state.first { it.view != null }
        vm.focusTask("lab", "t_1")
        val detail = assertNotNull(vm.state.first { it.detail != null }.detail)
        assertTrue(g.writes.isEmpty())
        vm.recover(detail)
        assertTrue(vm.busy.value != null || vm.notice.value != null)
        vm.state.first { it.detail?.task?.status == "review" && it.view?.task("t_1")?.status == "review" }
        assertEquals(listOf("POST runs/8/terminate lab dev {}"), g.writes)
        assertEquals(listOf<String?>("lab", "lab", "lab"), g.detailReads)
    }

    @Test
    fun assignmentCannotOverlapRecoveryOrReplaceTheWrongBoardOnFailure() = runTest {
        val g = Plugin().apply { holdWrite = CompletableDeferred(); conflict = true }
        val vm = model(g)
        val detail = vm.open()
        vm.assign("t_1", "beta")
        vm.assign("t_1", "gamma")
        vm.recover(detail)
        assertNotNull(vm.busy.value)
        assertEquals("beta", vm.state.value.detail?.task?.assignee)
        g.holdWrite!!.complete(Unit)
        vm.notice.first { it != null }
        assertEquals("alpha", vm.state.value.detail?.task?.assignee)
        assertEquals(1, g.writes.size)
    }

    @Test
    fun staleConfirmationDoesNotApplyToIdenticalTaskOnAnotherBoardOrProfile() = runTest {
        val g = Plugin()
        val vm = model(g)
        val reviewed = vm.open()
        vm.pickBoard("lab")
        vm.open()
        vm.recover(reviewed)
        assertNull(vm.busy.value)
        vm.bind(url, "other")
        vm.open()
        vm.recover(reviewed)
        assertNull(vm.busy.value)
        assertTrue(g.writes.isEmpty())
    }
}
