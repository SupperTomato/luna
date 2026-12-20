package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.admin.KanbanBoard
import dev.hermeskotlin.core.admin.KanbanBoards
import dev.hermeskotlin.core.chat.ToolReceipt
import dev.hermeskotlin.core.kanban4.*
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.DialogCard
import dev.hermeskotlin.ui.chatextras4.ChatExtras4Chat
import dev.hermeskotlin.ui.chatextras4.LocalChatExtras4Chat
import dev.hermeskotlin.ui.chatextras4.ReceiptCard
import dev.hermeskotlin.ui.magpie.magpieLunaSnapshot
import kotlin.test.Test
import kotlin.test.assertTrue

/** chatfinish5's receipt cards that open (with their chevron), the board's gone-task line and the problem dialog. */
class ChatFinish5ReceiptSnapshotsTest {
    private val board = Kanban4BoardView(
        columns = listOf(Kanban4Column("review", listOf(Kanban4Task("t_9", "Book the fixture venue", status = "review", assignee = "ops")))),
        assignees = listOf("ops"),
        latestEventId = 3,
        now = 8_000,
    )

    private val state = Kanban4UiState(
        boards = KanbanBoards(listOf(KanbanBoard("default", "Default", current = true, total = 1), KanbanBoard("ops", "Ops", total = 1)), current = "default"),
        board = "ops",
        view = board,
        lane = "review",
    )

    private fun both(name: String, widthDp: Int, heightDp: Int, content: @Composable () -> Unit) {
        for ((mode, dark) in listOf("night" to true, "dawn" to false)) {
            val file = magpieLunaSnapshot("chatfinish5-$name-$mode", widthDp = widthDp, heightDp = heightDp, dark = dark, content = content)
            assertTrue(file.length() > 1000, "nothing drawn to $file")
        }
    }

    @Composable
    private fun Cards() {
        val scope = rememberCoroutineScope()
        val chat = remember { ChatExtras4Chat("https://fixture.example", null, "s1", null, scope, null) }
        CompositionLocalProvider(LocalChatExtras4Chat provides chat) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ReceiptCard(ToolReceipt.Job("create", "j1", "Morning brief", "0 7 * * *", "2026-12-19T07:00:00+00:00", listOf("origin"), paused = false, offline = false))
                ReceiptCard(ToolReceipt.Task("t_9", "ops", "Book the fixture venue", "ops", "todo", null))
            }
        }
    }

    @Test
    fun cardsThatOpen() {
        both("receipt-cards", 360, 260) { Cards() }
        both("receipt-cards-cover", 340, 350) { Cards() }
    }

    @Test
    fun aGoneTaskOnTheBoard() {
        val page: @Composable () -> Unit = {
            AdminScaffold("Board", onBack = {}, onRefresh = {}) {
                AdminNoticeLine(chatFinish5TaskGone("t_404"))
                Kanban4BoardView(state, busy = false, onPickBoard = {}, onPickLane = {}, onOpen = {}, onNewTask = {}, onNewBoard = {}, onRename = { _, _ -> }, onArchive = { _, _ -> })
            }
        }
        both("kanban-gone", 360, 800, page)
        both("kanban-gone-cover", 340, 350, page)
    }

    @Test
    fun theProblemDialog() {
        val card: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                DialogCard(
                    "Couldn’t open the task",
                    "Your sign-in to the gateway ran out, so the board closed. Sign in again, then tap the card once more.",
                    actions = { Button("OK", onClick = {}, size = ButtonSize.Small) },
                )
            }
        }
        both("kanban-problem", 360, 300, card)
        both("kanban-problem-cover", 340, 350, card)
    }
}
