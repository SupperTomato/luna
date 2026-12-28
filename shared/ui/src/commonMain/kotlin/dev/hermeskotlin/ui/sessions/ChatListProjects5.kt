package dev.hermeskotlin.ui.sessions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import dev.hermeskotlin.core.projects.Project
import dev.hermeskotlin.core.projects.ProjectIndex
import dev.hermeskotlin.core.projects5.ChatList5Prefs
import dev.hermeskotlin.core.projects5.ChatList5PrefsStore
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

internal fun chatList5Store(): ChatList5PrefsStore? =
    runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<ChatList5PrefsStore>() }.getOrNull()

/** The chat list's options from this port, as stored; the defaults where there is no store (previews, tests). */
@Composable
internal fun chatList5Prefs(): ChatList5Prefs {
    val store = remember { chatList5Store() } ?: return ChatList5Prefs()
    LaunchedEffect(store) { store.load() }
    val prefs by store.prefs.collectAsState()
    return prefs
}

/** One group of the list under a project heading: [project] null for the chats in no project. */
internal data class ChatProjectSection5(val project: Project?, val chats: List<SessionSummary>)

/**
 * [chats] (already in the list's order) grouped by the project each is in ([ProjectIndex.projectOf]): the groups in
 * the order their first chat comes, so the busiest project leads, and the chats in no project last. From ares's
 * project-grouped sidebar (MIT).
 */
internal fun chatProjectSections5(chats: List<SessionSummary>, index: ProjectIndex): List<ChatProjectSection5> {
    val groups = linkedMapOf<String?, MutableList<SessionSummary>>()
    val projects = mutableMapOf<String, Project>()
    chats.forEach { chat ->
        val project = index.projectOf(chat)
        project?.let { projects[it.id] = it }
        groups.getOrPut(project?.id) { mutableListOf() } += chat
    }
    val named = groups.filterKeys { it != null }.map { (id, list) -> ChatProjectSection5(projects.getValue(id!!), list) }
    return named + listOfNotNull(groups[null]?.let { ChatProjectSection5(null, it) })
}

/** The switches in the chat list's Filter and sort sheet: group by project, readable titles. */
@Composable
internal fun ChatListProjects5Switches() {
    val store = remember { chatList5Store() } ?: return
    val prefs = chatList5Prefs()
    val scope = rememberCoroutineScope()
    ChatFilterSwitch(stringResource(Res.string.projects5_list_by_project), prefs.byProject) { on ->
        scope.launch { store.update { it.copy(byProject = on) } }
    }
    ChatFilterSwitch(stringResource(Res.string.projects5_list_readable_titles), prefs.readableTitles) { on ->
        scope.launch { store.update { it.copy(readableTitles = on) } }
    }
}
