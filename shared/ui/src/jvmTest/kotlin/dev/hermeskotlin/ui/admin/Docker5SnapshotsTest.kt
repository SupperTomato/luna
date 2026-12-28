package dev.hermeskotlin.ui.admin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import dev.hermeskotlin.core.admin.Docker5Action
import dev.hermeskotlin.core.admin.Docker5Commands
import dev.hermeskotlin.core.admin.Docker5Failure
import dev.hermeskotlin.core.admin.docker5ParseList
import dev.hermeskotlin.ui.chat.LocalLunaSheetInline
import dev.hermeskotlin.ui.resources.*
import kotlin.test.Test

/** The Docker panel, phone and cover screen, Night and Dawn: the list, a log, a confirmation and a failure. */
class Docker5SnapshotsTest {

    private val containers = docker5ParseList(
        """
        {"ID":"a1b2c3d4e5f6","Image":"ghcr.io/example/web:1","Names":"web","Ports":"0.0.0.0:8080->80/tcp","State":"running","Status":"Up 3 hours"}
        {"ID":"0f0f0f0f0f0f","Image":"postgres:16","Names":"db","Ports":"5432/tcp","State":"running","Status":"Up 2 days"}
        {"ID":"123456789abc","Image":"redis:7","Names":"cache","Ports":"","State":"exited","Status":"Exited (0) 2 days ago"}
        """.trimIndent(),
    )

    private val list = Docker5UiState(sshLabel = "demo@pc.fixture.example", containers = containers)

    @Composable
    private fun Panel(state: Docker5UiState, ask: Docker5Action? = null) {
        val confirm = rememberAdminConfirm()
        Docker5View(
            state, onBack = {}, onRefresh = {}, onLogs = {}, onRefreshLogs = {}, onCloseLogs = {},
            commandFor = { a, n -> Docker5Commands.action(a, n) }, confirm = confirm, onAct = { _, _ -> },
        )
        if (ask != null) {
            val verb = docker5Verb(ask)
            val message = org.jetbrains.compose.resources.stringResource(Res.string.dk5_ask_message, Docker5Commands.action(ask, "web"))
            val title = org.jetbrains.compose.resources.stringResource(Res.string.dk5_ask_title, verb, "web")
            androidx.compose.runtime.LaunchedEffect(Unit) { confirm.ask(AdminAsk(title, message, verb, destructive = true) {}) }
            CompositionLocalProvider(LocalLunaSheetInline provides true) { AdminConfirmSheet(confirm, commandLast = true) }
        }
    }

    @Test
    fun thePanel() {
        admin5Shoot("docker", heightDp = 760) { Panel(list) }
        admin5Shoot("docker-cover", widthDp = 340, heightDp = 350) { Panel(list) }
        val logs = list.copy(logsFor = "web", logs = (1..14).map { "2026-12-20T10:${10 + it}:00Z GET /health 200 ${it}ms" })
        admin5Shoot("docker-logs", heightDp = 900) { Panel(logs) }
        admin5Shoot("docker-ask", heightDp = 640) { Panel(list, ask = Docker5Action.Restart) }
        admin5Shoot("docker-ask-cover", widthDp = 340, heightDp = 350) { Panel(list, ask = Docker5Action.Restart) }
        admin5Shoot("docker-denied", heightDp = 420) { Panel(Docker5UiState(sshLabel = "demo@pc.fixture.example", problem = Docker5Problem(Docker5Failure.Denied))) }
    }
}
