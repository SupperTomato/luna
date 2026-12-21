package dev.hermeskotlin.ui.projects5

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Users
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.profiles.Profile
import dev.hermeskotlin.core.profiles.ProfilesApi
import dev.hermeskotlin.core.projects.Project
import dev.hermeskotlin.core.projects5.ProjectAgents5
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.resources.*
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
    // Hidden once the gateway is known to be too old; the dialog says why when it finds out there.
    if (state.supported == false) return
    val shared = state.byProject[project.id].orEmpty()
    val label = if (shared.size > 1) {
        pluralStringResource(Res.plurals.projects5_share_menu_count, shared.size, shared.size)
    } else {
        stringResource(Res.string.projects5_share_menu)
    }
    SheetAction(label, Lucide.Users, {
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
    val request = asked ?: return
    val agents = remember { projects5Agents() } ?: return
    ProjectShareDialog(request, agents, profilesOf = { url -> (projects5Profiles()?.roster(url) as? ApiResult.Success)?.value }, onDismiss = { Projects5ShareRequests.open.value = null })
}

/**
 * The gateway's profiles as chips; the project is shared with exactly the chosen ones, never none. On a gateway older
 * than Hermes 1.0.8 the chips are left out and the dialog says what's missing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProjectShareDialog(
    request: Projects5ShareRequest,
    agents: ProjectAgents5,
    /** The gateway's profiles; null when they couldn't be read. */
    profilesOf: suspend (GatewayUrl) -> dev.hermeskotlin.core.profiles.ProfileRoster?,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var profiles by remember(request) { mutableStateOf<List<Profile>?>(null) }
    var chosen by remember(request) { mutableStateOf<Set<String>?>(null) }
    var problem by remember(request) { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val state by agents.state.collectAsState()
    LaunchedEffect(request) {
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
    Dialog(
        visible = true,
        onDismissRequest = { if (!saving) onDismiss() },
        title = stringResource(Res.string.projects5_share_title, request.project.label),
        message = if (state.supported == false) null else stringResource(Res.string.projects5_share_detail),
        actions = {
            if (state.supported == false) {
                Button(stringResource(Res.string.projects5_ok), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            } else {
                Button(stringResource(Res.string.projects5_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small, enabled = !saving)
                Button(stringResource(Res.string.projects5_save), onClick = {
                    saving = true
                    problem = null
                    scope.launch {
                        val failed = agents.set(request.profile, request.project.id, picked.toList())
                        saving = false
                        if (failed == null) onDismiss() else problem = failed
                    }
                }, size = ButtonSize.Small, enabled = picked.isNotEmpty() && profiles != null, loading = saving)
            }
        },
    ) {
        val list = profiles
        when {
            state.supported == false -> Text(stringResource(Res.string.projects5_share_unsupported), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            list == null -> Spinner(Modifier.padding(12.dp).size(20.dp))
            list.isEmpty() -> Text(stringResource(Res.string.projects5_share_no_profiles), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            else -> {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    list.forEach { profile ->
                        val on = profile.name in picked
                        Chip(profile.label, selected = on, onClick = {
                            chosen = if (on) picked - profile.name else picked + profile.name
                        })
                    }
                }
                if (picked.isEmpty()) {
                    Text(stringResource(Res.string.projects5_share_none), style = Theme[typography][bodySmall], color = Theme[colors][danger])
                }
            }
        }
        problem?.takeIf { state.supported != false }?.let { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][danger]) }
    }
}
