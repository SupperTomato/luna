package dev.hermeskotlin.ui.apiserver

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.apiserver.ApiServerChatState
import dev.hermeskotlin.core.apiserver.ApiServerEntry
import dev.hermeskotlin.core.apiserver.ApiServerJob
import dev.hermeskotlin.core.apiserver.ApiServerJobAction
import dev.hermeskotlin.core.apiserver.ApiServerProbe
import dev.hermeskotlin.core.apiserver.ApiServerSession
import dev.hermeskotlin.core.apiserver.ApiServerTransport
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.Server
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.connect.LunaOnbTint
import dev.hermeskotlin.ui.connect.LunaOnboardingDivider
import dev.hermeskotlin.ui.connect.LunaOnboardingGroup
import dev.hermeskotlin.ui.connect.LunaOnboardingOpened
import dev.hermeskotlin.ui.connect.LunaOnboardingRow
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/*
 * endpoints4: the API server's views, drawn from plain state so previews and snapshots need no server: the section
 * on the connect page, and the server's own pages. The chat (ApiServerLooks.kt) is the first of them; what the server has
 * kept of others is a page over it (ApiServerRowLooks.kt), and its jobs (ApiServerJobLooks.kt) and what it is are over
 * that one.
 */

/** The "Hermes API server" card on the connect page: the servers added, then the form to add one. */
@Composable
internal fun ApiServerConnectView(
    entries: List<ApiServerEntry>,
    address: TextFieldState,
    key: TextFieldState,
    name: TextFieldState,
    checking: Boolean,
    problem: ApiServerFormProblem?,
    onAdd: () -> Unit,
    onOpen: (ApiServerEntry) -> Unit,
    formOpenAtFirst: Boolean = false,
) {
    LunaOnboardingGroup(stringResource(Res.string.port4_endpoints4_api_group)) {
        for (entry in entries) {
            LunaOnboardingRow(
                Glyphs.Server, LunaOnbTint.connect, entry.label,
                detail = entry.url.substringAfter("://").takeIf { entry.name != null },
                detailMono = true,
                onClick = { onOpen(entry) },
            )
            LunaOnboardingDivider()
        }
        var open by rememberSaveable { mutableStateOf(formOpenAtFirst) }
        LaunchedEffect(problem) { if (problem != null) open = true }
        LunaOnboardingRow(
            if (entries.isEmpty()) Glyphs.Server else Glyphs.Plus, LunaOnbTint.connect,
            stringResource(Res.string.port4_endpoints4_api_add),
            onClick = { open = !open }, expanded = open,
        )
        if (open) LunaOnboardingOpened { ApiServerForm(address, key, name, checking, problem, onAdd) }
    }
}

@Composable
private fun ApiServerForm(
    address: TextFieldState,
    key: TextFieldState,
    name: TextFieldState,
    checking: Boolean,
    problem: ApiServerFormProblem?,
    onAdd: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(Res.string.port4_endpoints4_api_add_hint), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        TextField(
            state = address,
            label = stringResource(Res.string.port4_endpoints4_api_address),
            placeholder = "100.64.0.1:8642",
            error = (problem as? ApiServerFormProblem.BadAddress)?.let { stringResource(Res.string.port4_endpoints4_api_bad_address) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
        )
        TextField(
            state = key,
            label = stringResource(Res.string.port4_endpoints4_api_key),
            password = true,
            // A key the server turned down is said on the key's own field, not under the form.
            error = (problem as? ApiServerFormProblem.NoKey)?.let { stringResource(Res.string.port4_endpoints4_api_need_key) }
                ?: (problem as? ApiServerFormProblem.Probe)?.takeIf { it.result == ApiServerProbe.BadKey }?.let { probeProblemText(it.result) },
            supportingText = stringResource(if (isDesktop) Res.string.connect_client_secret_detail_desktop else Res.string.connect_client_secret_detail),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
        )
        TextField(
            state = name,
            label = stringResource(Res.string.port4_endpoints4_api_name),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            onKeyboardAction = { onAdd() },
        )
        (problem as? ApiServerFormProblem.Probe)?.takeIf { it.result != ApiServerProbe.BadKey }?.let {
            Text(probeProblemText(it.result), style = Theme[typography][bodySmall], color = Theme[colors][danger])
        }
        Button(
            text = stringResource(if (checking) Res.string.port4_endpoints4_api_checking else Res.string.port4_endpoints4_api_check_add),
            onClick = onAdd,
            modifier = Modifier.fillMaxWidth(),
            // The one lit key is the connect page's own.
            variant = ButtonVariant.Secondary,
            loading = checking,
            enabled = !checking,
        )
    }
}

/** Why a server can't be used, in the user's terms. */
@Composable
internal fun probeProblemText(result: ApiServerProbe): String = when (result) {
    ApiServerProbe.BadKey -> stringResource(Res.string.port4_endpoints4_api_bad_key)
    is ApiServerProbe.NotApiServer -> result.status?.let { stringResource(Res.string.port4_endpoints4_api_not_api, it.toString()) }
        ?: stringResource(Res.string.port4_endpoints4_api_not_api_plain)
    is ApiServerProbe.Unreachable -> stringResource(Res.string.port4_endpoints4_api_unreachable, result.reason)
    is ApiServerProbe.Ok -> ""
}

/** What the page shows, read from its model or made up for a snapshot. */
internal class ApiServerPageUi(
    val title: String,
    val address: String,
    val probe: ApiServerLoad<ApiServerProbe>,
    val transport: ApiServerTransport?,
    val chat: ApiServerChatState,
    val composer: TextFieldState,
    val sessions: ApiServerLoad<List<ApiServerSession>>,
    val jobs: ApiServerLoad<List<ApiServerJob>>,
    val busyJob: String? = null,
)

/** What the page's controls do. */
internal interface ApiServerPageActions {
    fun back()
    fun retry()
    fun remove()
    fun send()
    fun stop()
    fun answer(choice: String)
    fun newChat()
    fun dismissError()
    fun loadSessions()
    fun openSession(session: ApiServerSession)
    fun loadJobs()
    fun jobAction(job: ApiServerJob, action: ApiServerJobAction)
}

/** The page this one stands over, which Back goes to; the chat is the last of them. */
private val ApiServerTab.under: ApiServerTab get() = if (this == ApiServerTab.Chats) ApiServerTab.Chat else ApiServerTab.Chats

/**
 * One API server's pages: its chat, and over it what else it has, each with a head of its own. Until the server answers
 * with its key taken there is only what's wrong and Try again. [voice]: gateway voice's controls (ApiServerVoiceUi.kt),
 * or none.
 */
@Composable
internal fun ApiServerPageView(
    ui: ApiServerPageUi,
    actions: ApiServerPageActions,
    tab: ApiServerTab,
    onTab: (ApiServerTab) -> Unit,
    voice: ApiServerVoiceSlots = ApiServerVoiceSlots.None,
) {
    val ok = (ui.probe as? ApiServerLoad.Ready)?.value as? ApiServerProbe.Ok ?: return ApiServerClosedPage(ui, actions)
    val up = { onTab(tab.under) }
    PlatformBackHandler(enabled = tab != ApiServerTab.Chat, onBack = up)
    when (tab) {
        ApiServerTab.Chat -> ApiServerChatPage(ui, actions, voice, onHistory = { onTab(ApiServerTab.Chats) })
        ApiServerTab.Chats -> ApiServerHistoryPage(ui, ok, actions, onBack = up, onOpen = onTab)
        ApiServerTab.Jobs -> ApiServerJobsPage(ui, actions, onBack = up)
        ApiServerTab.About -> ApiServerAboutPage(ui, ok, actions, voice, onBack = up)
    }
}

/** `2026-12-18T09:30:00+00:00` as `2026-12-18 09:30`; anything else as it came. */
internal fun apiServerTime(iso: String): String =
    if (iso.length >= 16 && iso[10] == 'T') iso.substring(0, 10) + " " + iso.substring(11, 16) else iso

/** Where gateway voice (ApiServerVoiceUi.kt) puts its controls on the page; [None] for no voice. */
internal interface ApiServerVoiceSlots {
    /** Under a finished reply: Read aloud. */
    @Composable fun replyActions(reply: String) {}

    /** Beside the message field: speak a message. */
    @Composable fun composerAction() {}

    /** On About: whether the server has Hermes's voices. */
    @Composable fun about() {}

    object None : ApiServerVoiceSlots
}
