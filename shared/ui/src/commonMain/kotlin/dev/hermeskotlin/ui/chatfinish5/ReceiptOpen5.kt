package dev.hermeskotlin.ui.chatfinish5

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.ui.admin.Kanban4BoardPage
import dev.hermeskotlin.ui.chatextras4.ChatExtras4Chat
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.compose.resources.stringResource

/**
 * A new board task's receipt card, tapped: the task on Luna's own Kanban board (admin/Kanban4BoardPage.kt) of the
 * chat's gateway and profile, on the board the task was made on, its lane picked and its sheet open. After Talaria's
 * transcript destinations (0t2/hermes-talaria-android ui/navigation/TranscriptDestination.kt; MIT).
 */
data class ChatFinish5KanbanFocus(val gateway: String, val profile: String?, val board: String?, val taskId: String)

/** The board a tapped task card asked for, over the chat, while [ChatExtras4Chat.kanbanFocus] holds one. */
@Composable
fun ChatFinish5KanbanHost(chat: ChatExtras4Chat) {
    val focus = chat.kanbanFocus
    var problem by remember { mutableStateOf<String?>(null) }
    if (focus != null) {
        val url = remember(focus.gateway) { GatewayUrl.parseOrNull(focus.gateway) }
        if (url == null) {
            val words = stringResource(Res.string.cf5_kanban_no_gateway)
            LaunchedEffect(focus) {
                chat.kanbanFocus = null
                problem = words
            }
        } else {
            val signIn = stringResource(Res.string.cf5_kanban_sign_in)
            Kanban4BoardPage(
                url, focus.profile,
                onBack = { chat.kanbanFocus = null },
                // The chat's own sign-in flow takes over at its next call; here the board closes and says why.
                onSessionExpired = {
                    chat.kanbanFocus = null
                    problem = signIn
                },
                focusTask = focus.taskId,
                focusBoard = focus.board,
            )
        }
    }
    // Composed only while it has something to say: an idle dialog still counts as a modal.
    if (problem != null) Dialog(
        visible = true,
        onDismissRequest = { problem = null },
        title = stringResource(Res.string.cf5_kanban_title),
        message = problem.orEmpty(),
        actions = { Button(stringResource(Res.string.cf5_ok), onClick = { problem = null }, size = ButtonSize.Small) },
    )
}

/**
 * A job's receipt card, tapped: the Scheduled page opens with that job's page open. The card asks here, and the
 * Scheduled page takes the job once it has read the jobs of the same gateway ([take]).
 */
object ChatFinish5JobFocus {
    private val pending = MutableStateFlow<Pair<String, String>?>(null)

    /** Asks for job [jobId] on [gateway] (its address). */
    fun request(gateway: String, jobId: String) {
        pending.value = gateway to jobId
    }

    /**
     * The job to open on the Scheduled page of [gateway], now listing [jobs]: once, when it's listed. A finished read
     * ([loading] false) that doesn't list it drops the ask, leaving the page as it is.
     */
    fun take(gateway: String, jobs: List<String>, loading: Boolean): String? {
        val (on, id) = pending.value ?: return null
        if (on != gateway) return null
        if (id in jobs) {
            pending.value = null
            return id
        }
        if (!loading && jobs.isNotEmpty()) pending.value = null
        return null
    }

    /** Forgets an ask (tests). */
    internal fun clear() {
        pending.value = null
    }
}
