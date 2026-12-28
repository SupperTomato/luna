package dev.hermeskotlin.ui.projects5

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.profiles.Profile
import dev.hermeskotlin.core.profiles.ProfileRoster
import dev.hermeskotlin.core.profiles.ProfilesApi
import dev.hermeskotlin.core.projects.Project
import dev.hermeskotlin.core.projects5.ProjectAgents5
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Users
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.sessions.PlaceRow
import dev.hermeskotlin.ui.sessions.SheetKeys
import dev.hermeskotlin.ui.sessions.SheetNote
import dev.hermeskotlin.ui.sessions.WorldHead
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

internal fun projects5Agents(): ProjectAgents5? =
    runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<ProjectAgents5>() }.getOrNull()

private fun projects5Profiles(): ProfilesApi? =
    runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<ProfilesApi>() }.getOrNull()

/** Which profiles share the projects, read again after the sidebar's projects load (SessionsViewModel). */
fun projects5RefreshAgents(profile: String?) {
    projects5Agents()?.refreshLater(profile)
}

/** A project's sharing asked to be edited; shown by [Projects5PinsHost]'s neighbour [Projects5ShareHost]. */
data class Projects5ShareRequest(val gateway: GatewayUrl, val profile: String?, val project: Project)

object Projects5ShareRequests {
    val open = MutableStateFlow<Projects5ShareRequest?>(null)
}

/** "Share with profiles" in a project's options: only for a project the user made, on a gateway that can share. */
@Composable
internal fun Projects5ShareAction(gateway: GatewayUrl, profile: String?, project: Project, dismiss: () -> Unit) {
    if (!project.isUserMade) return
    val agents = remember { projects5Agents() } ?: return
    val state by agents.state.collectAsState()
    // Hidden once the gateway is known to be too old; the sheet says why when it finds out there.
    if (state.supported == false) return
    val shared = state.byProject[project.id].orEmpty()
    val label = if (shared.size > 1) {
        pluralStringResource(Res.plurals.projects5_share_menu_count, shared.size, shared.size)
    } else {
        stringResource(Res.string.projects5_share_menu)
    }
    SheetAction(label, Glyphs.Users, {
        dismiss()
        Projects5ShareRequests.open.value = Projects5ShareRequest(gateway, profile, project)
    })
}

/** How many profiles share [project], for its row in the projects menu: " · 3 profiles" past one, else nothing. */
@Composable
fun projects5ShareSuffix(project: Project): String {
    val agents = remember { projects5Agents() } ?: return ""
    val state by agents.state.collectAsState()
    val count = state.byProject[project.id]?.size ?: 0
    return if (count > 1) " · " + pluralStringResource(Res.plurals.projects5_share_count, count, count) else ""
}

/** Shows the sharing editor when one is asked for; drawn once, by the chat's frame. */
@Composable
fun Projects5ShareHost() {
    val asked by Projects5ShareRequests.open.collectAsState()
    // The project last asked for stays on the sheet while it slides out.
    var last by remember { mutableStateOf(asked) }
    if (asked != null) last = asked
    val request = last ?: return
    val agents = remember { projects5Agents() } ?: return
    ProjectShareSheet(
        request, agents,
        profilesOf = { url -> (projects5Profiles()?.roster(url) as? ApiResult.Success)?.value },
        onDismiss = { Projects5ShareRequests.open.value = null },
        visible = asked != null,
    )
}

/**
 * The gateway's profiles to pick from; the project is shared with exactly the picked ones, never none. On a gateway older
 * than Hermes 1.0.8 there are none to pick and the sheet says what's missing.
 */
@Composable
internal fun ProjectShareSheet(
    request: Projects5ShareRequest,
    agents: ProjectAgents5,
    /** The gateway's profiles; null when they couldn't be read. */
    profilesOf: suspend (GatewayUrl) -> ProfileRoster?,
    onDismiss: () -> Unit,
    visible: Boolean = true,
) {
    val scope = rememberCoroutineScope()
    var profiles by remember(request) { mutableStateOf<List<Profile>?>(null) }
    var chosen by remember(request) { mutableStateOf<Set<String>?>(null) }
    var problem by remember(request) { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val state by agents.state.collectAsState()
    // Put away while the gateway is asked: it comes up again only if there is something to put right.
    var away by remember(request) { mutableStateOf(false) }
    LaunchedEffect(request, visible) {
        if (!visible) {
            away = false
            return@LaunchedEffect
        }
        problem = null
        try {
            agents.refresh(request.profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            problem = e.message
        }
        val listed = profilesOf(request.gateway)
        profiles = listed?.profiles.orEmpty()
        val current = agents.state.value.byProject[request.project.id].orEmpty()
        // A project nobody shared yet is its own profile's.
        chosen = current.toSet().ifEmpty { setOfNotNull(request.profile ?: listed?.launch) }
    }
    val picked = chosen.orEmpty()
    val old = state.supported == false
    BottomSheet(visible = visible && !away, onDismiss = { if (saving) away = true else onDismiss() }) {
        val list = profiles
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar()) {
            WorldHead(stringResource(Res.string.projects5_share_title, request.project.label), request.project.path, seed = request.project.label)
            SheetNote(stringResource(if (old) Res.string.projects5_share_unsupported else Res.string.projects5_share_detail))
            when {
                old -> Unit
                list == null -> LunaSheetSkeleton(rows = 3)
                list.isEmpty() -> SheetNote(stringResource(Res.string.projects5_share_no_profiles))
                else -> list.forEach { profile ->
                    val on = profile.name in picked
                    PlaceRow(
                        name = profile.label,
                        path = null,
                        onClick = { if (!saving) chosen = if (on) picked - profile.name else picked + profile.name },
                        picked = on,
                    ) { World(profile.name, size = 28.dp) }
                }
            }
            if (!old && !list.isNullOrEmpty() && picked.isEmpty()) SheetNote(stringResource(Res.string.projects5_share_none), wrong = true)
            problem?.takeIf { !old }?.let { SheetNote(it, wrong = true) }
        }
        if (!old) {
            SheetKeys {
                Button(
                    stringResource(Res.string.projects5_save),
                    onClick = {
                        saving = true
                        problem = null
                        scope.launch {
                            val failed = agents.set(request.profile, request.project.id, picked.toList())
                            saving = false
                            if (failed == null) {
                                onDismiss()
                            } else {
                                problem = failed
                                away = false
                            }
                        }
                    },
                    size = ButtonSize.Large,
                    enabled = picked.isNotEmpty() && list != null,
                    loading = saving,
                )
            }
        }
    }
}
