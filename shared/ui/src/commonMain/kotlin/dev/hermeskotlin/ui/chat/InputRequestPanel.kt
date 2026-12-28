package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ApprovalChoice
import dev.hermeskotlin.core.chat.ClarifyQuestion
import dev.hermeskotlin.core.chat.ConnectionRequest
import dev.hermeskotlin.core.chat.InputAnswers
import dev.hermeskotlin.core.chat.InputRequest
import dev.hermeskotlin.core.chat.InstallField
import dev.hermeskotlin.core.chat.InstallState
import dev.hermeskotlin.core.chat.McpInstall
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.EclipsedMoon
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.icons.ChevronUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.surfaceElevated
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.LocalFocusHeld
import dev.hermeskotlin.ui.Shortcut
import dev.hermeskotlin.ui.ShortcutHandler
import dev.hermeskotlin.ui.approvals3.Approvals3Countdown
import dev.hermeskotlin.ui.approvals3.Approvals3SlideToApprove
import dev.hermeskotlin.ui.approvals3.AskAnswers
import dev.hermeskotlin.ui.approvals3.AskCommand
import dev.hermeskotlin.ui.approvals3.AskHead
import dev.hermeskotlin.ui.approvals3.AskKey
import dev.hermeskotlin.ui.approvals3.AskOption
import dev.hermeskotlin.ui.approvals3.AskPane
import dev.hermeskotlin.ui.approvals3.AskTitle
import dev.hermeskotlin.ui.approvals3.AskTop
import dev.hermeskotlin.ui.approvals3.AskWord
import dev.hermeskotlin.ui.approvals3.approvals3Place
import dev.hermeskotlin.ui.approvals3.approvals3Reason
import dev.hermeskotlin.ui.approvals3.rememberApprovals3Allow
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.lunaRowWords
import dev.hermeskotlin.ui.settings.rememberLunaPress
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.stringResource

/**
 * Takes the composer's place while the agent waits on a person: the oldest open request first, the
 * rest queued behind it. Answering sends one response; another client answering first makes the
 * gateway withdraw the request, and the panel moves on. [onStop] keeps the task's Stop within reach
 * while the composer is hidden.
 *
 * An approval or a question can be folded to one line, to read the chat behind it; a tap on that brings the
 * pane back with what was picked and typed. A request that wasn't open when it was folded opens the pane again.
 */
@Composable
internal fun InputRequestPanel(
    requests: List<InputRequest>,
    connected: Boolean,
    onAnswer: (InputRequest, JsonObject) -> Unit,
    onStop: (() -> Unit)? = null,
    /** Edit on an approval: denies it and hands the command to the composer (approvals3); null hides it. */
    onEdit: ((String) -> Unit)? = null,
) {
    val request = requests.firstOrNull() ?: return
    // The requests open when the pane was minimized; null while it shows. Saved, so a rotation keeps it folded.
    var minimizedWith by rememberSaveable(stateSaver = MinimizedWithSaver) { mutableStateOf<Set<String>?>(null) }
    // A pane shown again, by a request that came since or by a password or login in front, is shown for good:
    // it doesn't fold back when that one goes.
    if (minimizedWith != null && !isMinimized(minimizedWith, requests)) SideEffect { minimizedWith = null }
    // Out here, so what was started on a question outlives the pane while it's folded.
    val draft = remember(request.id) { (request as? InputRequest.Clarify)?.let { ClarifyDraft(it.questions) } }
    val more = (requests.size - 1).takeIf { it > 0 }?.let { stringResource(Res.string.chat_requests_more, it) }
    if (isMinimized(minimizedWith, requests)) {
        FoldedRequest(request, more, onRestore = { minimizedWith = null })
        return
    }
    val onMinimize = { minimizedWith = requests.mapTo(HashSet()) { it.id } }.takeIf { request.minimizable }
    val stop = onStop.takeIf { connected }
    // Keyed, so nothing carries over to the next request: a password shown with the eye stays hidden.
    key(request.id) {
        when (request) {
            is InputRequest.Approval -> ApprovalContent(request, more, connected, stop, onMinimize, onEdit) { onAnswer(request, it) }
            is InputRequest.Clarify -> if (draft != null) {
                ClarifyContent(request, draft, more, connected, stop, onMinimize) { onAnswer(request, it) }
            }
            is InputRequest.Secret -> SecretContent(request, more, connected, stop) { onAnswer(request, it) }
            is InputRequest.VaultSaveLogin -> SaveLoginContent(request, more, connected, stop) { onAnswer(request, it) }
        }
    }
}

/** The MCP servers a chat wants installed on the gateway, each allowed or left out by itself. */
@Composable
internal fun ConnectionPanel(
    request: ConnectionRequest,
    connected: Boolean,
    answer: (ConnectionRequest, String?, Boolean, Map<String, String>) -> Unit,
) {
    key(request.id) {
        var armed by remember(request.seq) { mutableStateOf(false) }
        LaunchedEffect(request.seq) {
            delay(APPROVAL_ARM_DELAY_MS)
            armed = true
        }
        val ready = connected && armed && request.sending == null
        // A lone server is answered at the pane's foot, always in view; of several, each has its answers under it.
        val alone = request.installs.singleOrNull()
        val aloneDraft = alone?.let { rememberInstallDraft(it) }
        val first = request.installs.firstOrNull { it.answerable }
        val foot: (@Composable ColumnScope.() -> Unit)? = if (alone?.answerable == true || request.canContinue) {
            {
                if (alone != null && aloneDraft != null && alone.answerable) {
                    InstallAnswers(alone, aloneDraft, ready, lead = true) { allow, values -> answer(request, alone.name, allow, values) }
                }
                if (request.canContinue) {
                    Text(
                        stringResource(Res.string.chat_mcp_continue_hint),
                        style = Theme[typography][bodySmall],
                        color = Theme[colors][textTertiary],
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    AskWord(stringResource(Res.string.chat_mcp_continue), onClick = { answer(request, null, false, emptyMap()) }, modifier = Modifier.fillMaxWidth(), enabled = ready)
                }
            }
        } else null
        RequestPane(top = { AskTop() }, foot = foot) {
            AskHead(
                stringResource(Res.string.chat_mcp_install),
                said = if (request.sending != null && !request.rejected && !request.unconfirmed) stringResource(Res.string.chat_mcp_waiting) else null,
                risk = when {
                    request.rejected -> stringResource(Res.string.chat_mcp_rejected)
                    request.unconfirmed -> stringResource(Res.string.chat_mcp_unconfirmed)
                    else -> null
                },
            )
            for (server in request.installs) {
                key(server.name, server.launch, server.fields, server.directory, server.environment, server.remote) {
                    if (alone != null && aloneDraft != null) {
                        InstallPart(server, aloneDraft, ready)
                    } else {
                        val draft = rememberInstallDraft(server)
                        InstallPart(server, draft, ready)
                        if (server.answerable) {
                            InstallAnswers(server, draft, ready, lead = server === first) { allow, values -> answer(request, server.name, allow, values) }
                        }
                    }
                }
            }
        }
    }
}

/** Whether something can be done about this server here, rather than in Hermes Desktop or not any more. */
private val McpInstall.answerable: Boolean get() = browser != null || actionable

/**
 * One server's setup under way: what is typed in its fields, or null while they aren't open. It outlives an attempt for the
 * same setup, never the pane, and is never in saved UI or chat state.
 */
private class InstallDraft(private val fields: List<InstallField>) {
    var typed by mutableStateOf<Map<String, TextFieldState>?>(null)
        private set

    fun open() {
        typed = fields.associate { it.name to TextFieldState(it.initial) }
    }

    fun close() {
        typed?.values?.forEach { it.clearText() }
        typed = null
    }
}

@Composable
private fun rememberInstallDraft(server: McpInstall): InstallDraft {
    val draft = remember(server.name, server.launch, server.fields, server.directory, server.environment, server.remote) { InstallDraft(server.fields) }
    DisposableEffect(draft) { onDispose { draft.close() } }
    return draft
}

/** A server to install: who it is and how it stands, what installing does, exactly what runs or is contacted, and its fields. */
@Composable
private fun InstallPart(server: McpInstall, draft: InstallDraft, ready: Boolean) {
    val status = when (server.state) {
        InstallState.Installing -> Res.string.chat_mcp_installing
        InstallState.Connected -> Res.string.chat_mcp_connected
        InstallState.Unavailable -> Res.string.chat_mcp_unavailable
        InstallState.Skipped -> Res.string.chat_mcp_skipped
        InstallState.Failed -> Res.string.chat_mcp_failed
        InstallState.Expired -> Res.string.chat_mcp_expired
        InstallState.Pending -> null
    }
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        World(
            server.name,
            size = 40.dp,
            mark = when {
                server.state == InstallState.Installing -> WorldMark(0.5f, PhaseTone.Working)
                server.answerable -> WorldMark(1f, PhaseTone.NeedsYou)
                else -> null
            },
        )
        Column(Modifier.weight(1f)) {
            Text(server.name, style = lunaRowWords, color = Theme[colors][textColor])
            if (status != null) {
                Text(
                    stringResource(status),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][if (server.state == InstallState.Failed) danger else textSecondary],
                )
            }
        }
    }
    if (server.browser != null) return
    if (!server.actionable) {
        if (server.state == InstallState.Pending || server.state == InstallState.Failed) QuietLine(stringResource(Res.string.chat_mcp_desktop))
        return
    }
    QuietLine(stringResource(if (server.remote) Res.string.chat_mcp_contact else Res.string.chat_mcp_run))
    AskCommand(requireNotNull(server.launch))
    if (server.directory != null || server.environment.isNotEmpty()) {
        SelectionContainer {
            Column {
                server.directory?.let { QuietLine(stringResource(Res.string.chat_mcp_directory, it)) }
                if (server.environment.isNotEmpty()) QuietLine(stringResource(Res.string.chat_mcp_env, server.environment.joinToString()))
            }
        }
    }
    val typed = draft.typed
    if (typed != null || server.fields.isEmpty()) server.instructions?.let { QuietLine(it) }
    if (typed != null) {
        for (field in server.fields) {
            TextField(
                state = typed.getValue(field.name),
                label = field.label,
                enabled = ready,
                password = field.secret,
                supportingText = if (field.required) stringResource(Res.string.chat_mcp_required) else null,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
            )
        }
    }
}

/** What can be answered about [server]; lit for the one the pane [lead]s with, as only one key on it is. */
@Composable
private fun InstallAnswers(server: McpInstall, draft: InstallDraft, ready: Boolean, lead: Boolean, answer: (Boolean, Map<String, String>) -> Unit) {
    val variant = if (lead) ButtonVariant.Primary else ButtonVariant.Secondary
    val link = server.browser
    if (link != null) {
        val handler = LocalUriHandler.current
        var failed by remember(link.url) { mutableStateOf(false) }
        if (failed) QuietLine(stringResource(Res.string.chat_mcp_desktop))
        else AskAnswers {
            AskKey(
                stringResource(Res.string.ops4_mcp_browser, link.host),
                onClick = { failed = runCatching { handler.openUri(link.url) }.isFailure },
                variant = variant,
                enabled = ready,
            )
        }
        return
    }
    val typed = draft.typed
    AskAnswers(
        words = {
            if (typed != null) AskWord(stringResource(Res.string.common_back), onClick = draft::close, enabled = ready)
            AskWord(stringResource(Res.string.chat_skip), onClick = { answer(false, emptyMap()) }, enabled = ready)
        },
    ) {
        if (typed == null && server.fields.isNotEmpty()) {
            AskKey(stringResource(Res.string.chat_mcp_setup), onClick = draft::open, variant = variant, enabled = ready)
        } else {
            val valid = server.fields.all { !it.required || typed?.get(it.name)?.text?.isNotBlank() == true }
            AskKey(
                stringResource(if (server.state == InstallState.Failed) Res.string.chat_retry else Res.string.chat_mcp_allow),
                onClick = { answer(true, typed.orEmpty().mapValues { it.value.text.toString() }) },
                variant = variant,
                enabled = ready && valid,
            )
        }
    }
}

/** A plain sentence on the pane, under the question. */
@Composable
private fun QuietLine(words: String) {
    Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
}

/** The pane at the foot of the chat, which knows whether the focus is in it ([LocalFocusInPanel]). */
@Composable
private fun RequestPane(
    top: @Composable () -> Unit,
    foot: (@Composable ColumnScope.() -> Unit)?,
    scroll: ScrollState = rememberScrollState(),
    body: @Composable ColumnScope.() -> Unit,
) {
    val focusInside = remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalFocusInPanel provides focusInside) {
        AskPane(
            Modifier
                .onFocusChanged { focusInside.value = it.hasFocus }
                .navigationBarsPadding()
                .padding(start = PageCardSide, end = PageCardSide, top = 8.dp, bottom = 12.dp),
            scroll = scroll,
            top = top,
            foot = foot,
            body = body,
        )
    }
}

/** Saves [InputRequestPanel]'s minimized requests as a list of ids, which a saved state can hold. */
private val MinimizedWithSaver = Saver<Set<String>?, ArrayList<String>>(
    save = { with -> with?.let(::ArrayList) },
    restore = { it.toSet() },
)

/** Whether this request can be folded away: an approval or a question, not a password or a login to save. */
internal val InputRequest.minimizable: Boolean
    get() = this is InputRequest.Approval || this is InputRequest.Clarify

/**
 * Whether the panel shows folded: it was minimized with [minimizedWith] open, no request has come since, and
 * the one in front can be minimized. One answered elsewhere meanwhile leaves it folded.
 */
internal fun isMinimized(minimizedWith: Set<String>?, requests: List<InputRequest>): Boolean =
    minimizedWith != null && requests.firstOrNull()?.minimizable == true && requests.all { it.id in minimizedWith }

/**
 * The open request, folded to one line where the pane stood: the Moon in its shadow, what waits, how many more. A tap
 * anywhere on it brings the pane back, where it's answered.
 */
@Composable
private fun FoldedRequest(request: InputRequest, more: String?, onRestore: () -> Unit) {
    val question = request is InputRequest.Clarify
    val wash = Theme[colors][eclipse].fade(0.09f)
    Row(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = PageCardSide, end = PageCardSide, top = 8.dp, bottom = 12.dp)
            .heightIn(min = 56.dp)
            .glass(RoundedCornerShape(Theme[radii][radiusMedium]), Theme[colors][surfaceElevated])
            .drawBehind { drawRect(wash) }
            .handCursor()
            .clickable(
                interactionSource = null,
                indication = rememberLunaPress(),
                onClickLabel = stringResource(Res.string.chat_request_restore),
                role = Role.Button,
                onClick = onRestore,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EclipsedMoon(26.dp)
        Text(
            stringResource(if (question) Res.string.chat_request_pill_question else Res.string.chat_request_pill_approval),
            style = lunaRowWords,
            color = Theme[colors][textColor],
            modifier = Modifier.weight(1f),
        )
        if (more != null) Text(more, style = Theme[typography][caption], color = Theme[colors][textTertiary])
        // The row says what a tap does; the arrow only shows it.
        UnstyledIcon(Glyphs.ChevronUp, contentDescription = null, tint = Theme[colors][textSecondary], modifier = Modifier.size(18.dp))
    }
}

/** Whether the focus is in the panel, so a question can move it on to its next field. */
private val LocalFocusInPanel = staticCompositionLocalOf<State<Boolean>> { mutableStateOf(false) }

/** Whether the panel may take the keys: nothing outside it has the focus, as a search or a dialog's field would. */
@Composable
private fun keysFree(): () -> Boolean {
    val held = LocalFocusHeld.current
    val inside = LocalFocusInPanel.current
    return { !held.value || inside.value }
}

/**
 * On the desktop, focuses [requester] as the panel shows and again as [key] changes, unless the user is typing
 * somewhere else; a frame or two first, for the composer it took the place of to let the focus go.
 */
@Composable
private fun FocusWhenFree(requester: FocusRequester, key: Any? = Unit) {
    if (!isDesktop) return
    val free = keysFree()
    LaunchedEffect(key) {
        withFrameNanos {}
        withFrameNanos {}
        if (free()) runCatching { requester.requestFocus() }
    }
}

/** The task's own Stop, while the composer that has it is hidden: on a line of its own, as it answers nothing. */
@Composable
private fun StopTask(onStop: (() -> Unit)?) {
    if (onStop != null) AskWord(stringResource(Res.string.chat_stop_task_button), onClick = onStop, modifier = Modifier.fillMaxWidth())
}

/** A plain Enter (or the keypad's), with no modifier held: Shift+Enter is left to the field for a new line. */
private fun KeyEvent.isPlainEnter(): Boolean =
    type == KeyEventType.KeyDown && (key == Key.Enter || key == Key.NumPadEnter) &&
        !isShiftPressed && !isCtrlPressed && !isAltPressed && !isMetaPressed

/**
 * The desktop's keys for an approval: an Enter or Esc nothing focused took is [onEnter] or [onEscape], so
 * typing in a search or a dialog never answers it. Both are kept while it isn't [ready] yet, so an Enter meant
 * for the composer it replaced answers nothing and an Esc doesn't stop the task.
 */
@Composable
private fun AnswerKeys(ready: Boolean, onEnter: () -> Unit, onEscape: () -> Unit) {
    if (!isDesktop) return
    val free = keysFree()
    ShortcutHandler { shortcut ->
        when (shortcut) {
            Shortcut.Enter -> free().also { if (it && ready) onEnter() }
            Shortcut.Escape -> free().also { if (it && ready) onEscape() }
            else -> false
        }
    }
}

/** How long a new approval or question ignores taps, so one aimed at the composer or line it replaced doesn't answer it. */
private const val APPROVAL_ARM_DELAY_MS = 700L

/** The tool and purpose ahead of the command, each only when the gateway named it. */
internal data class ApprovalIntro(val tool: String?, val purpose: String?)

/** [ApprovalIntro] for [request]; null when the gateway named neither. */
internal fun approvalIntro(request: InputRequest.Approval): ApprovalIntro? {
    val tool = request.toolName?.takeIf { it.isNotBlank() }
    val purpose = request.description.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() }
    return if (tool == null && purpose == null) null else ApprovalIntro(tool, purpose)
}

/** Who wants to run the command, on which machine and with what, as far as each is known. */
@Composable
private fun approvalSaid(tool: String?): String {
    val place = approvals3Place()
    return when {
        place != null && tool != null -> stringResource(Res.string.moon_asks_run_with_on, place, tool)
        place != null -> stringResource(Res.string.moon_asks_run_on, place)
        tool != null -> stringResource(Res.string.chat_approval_tool, tool)
        else -> stringResource(Res.string.moon_asks_run)
    }
}

@Composable
private fun ApprovalContent(
    request: InputRequest.Approval,
    more: String?,
    connected: Boolean,
    onStop: (() -> Unit)?,
    onMinimize: (() -> Unit)?,
    onEdit: ((String) -> Unit)?,
    answer: (JsonObject) -> Unit,
) {
    var confirmAlways by remember(request.id) { mutableStateOf(false) }
    // An Allow asks for the fingerprint first when Settings › Approvals and calls says so; Deny never does.
    val allow = rememberApprovals3Allow()
    val choose = { choice: ApprovalChoice -> allow(choice) { answer(InputAnswers.approval(choice)) } }
    val slide = LocalAppSettings.current.approvals3.slideToApprove
    // The panel lands where the composer or the folded line was; a tap meant for either mustn't answer it.
    var armed by remember(request.id) { mutableStateOf(false) }
    LaunchedEffect(request.id) {
        delay(APPROVAL_ARM_DELAY_MS)
        armed = true
    }
    val ready = connected && armed
    val wider = request.choices.filter { it == ApprovalChoice.Session || it == ApprovalChoice.Always }.distinct()
    val intro = approvalIntro(request)

    RequestPane(
        top = { AskTop(more, onMinimize) },
        foot = {
            AskAnswers(
                words = {
                    for (choice in wider) {
                        val session = choice == ApprovalChoice.Session
                        AskWord(
                            widerWords(choice),
                            onClick = { if (session) choose(choice) else confirmAlways = true },
                            enabled = ready,
                            // The two words under the key say how far; a screen reader hears the whole of what they allow.
                            spoken = stringResource(
                                Res.string.chat_approval_choice_spoken,
                                stringResource(if (session) Res.string.chat_approval_session else Res.string.chat_approval_always),
                                stringResource(if (session) Res.string.chat_approval_session_detail else Res.string.chat_approval_always_detail),
                            ),
                        )
                    }
                    AskWord(
                        stringResource(Res.string.common_deny),
                        onClick = { choose(ApprovalChoice.Deny) },
                        enabled = ready,
                        color = Theme[colors][danger],
                        hint = "Esc".takeIf { isDesktop },
                    )
                },
            ) {
                if (slide) Approvals3SlideToApprove(enabled = ready, onApprove = { choose(ApprovalChoice.Once) })
                else AskKey(stringResource(Res.string.chat_approval_once), onClick = { choose(ApprovalChoice.Once) }, enabled = ready, hint = "Enter".takeIf { isDesktop })
            }
            StopTask(onStop)
        },
    ) {
        // With slide to approve, Enter doesn't allow.
        AnswerKeys(ready && !confirmAlways, onEnter = { if (!slide) choose(ApprovalChoice.Once) }, onEscape = { choose(ApprovalChoice.Deny) })
        AskHead(stringResource(Res.string.chat_approval_title), approvalSaid(intro?.tool), risk = intro?.purpose?.let { approvals3Reason(it) }) {
            Approvals3Countdown(request)
        }
        if (request.command.isNotBlank()) {
            AskCommand(
                request.command,
                onEdit = onEdit?.let { edit ->
                    {
                        choose(ApprovalChoice.Deny)
                        edit(request.command)
                    }
                },
                editEnabled = ready,
            )
        }
        // Said where it shows: the broader choices cover a kind of command, not just this one.
        if (wider.isNotEmpty()) {
            val named = wider.map { widerWords(it) }
            Text(
                if (named.size > 1) stringResource(Res.string.moon_asks_wider_two, named[0], named[1]) else stringResource(Res.string.moon_asks_wider_one, named[0]),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textTertiary],
            )
        }
    }

    Dialog(
        visible = confirmAlways,
        onDismissRequest = { confirmAlways = false },
        title = stringResource(Res.string.chat_approval_always_title),
        message = stringResource(Res.string.chat_approval_always_message),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = { confirmAlways = false }, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.chat_approval_always), onClick = { confirmAlways = false; choose(ApprovalChoice.Always) })
        },
    )
}

/** A wider permission as the row under the lit key names it: how far it goes, and nothing else. */
@Composable
private fun widerWords(choice: ApprovalChoice): String =
    stringResource(if (choice == ApprovalChoice.Session) Res.string.moon_asks_this_chat else Res.string.moon_asks_always)

/** What the user has started on a question: the one in view, the choices picked and the text typed. */
internal class ClarifyDraft(questions: List<ClarifyQuestion>) {
    var index by mutableStateOf(0)
    val picked = questions.map { mutableStateListOf<String>() }
    val typed = questions.map { TextFieldState() }
}

@Composable
private fun ClarifyContent(
    request: InputRequest.Clarify,
    draft: ClarifyDraft,
    more: String?,
    connected: Boolean,
    onStop: (() -> Unit)?,
    onMinimize: (() -> Unit)?,
    answer: (JsonObject) -> Unit,
) {
    val questions = request.questions
    // The pane lands where the composer or the folded line was; a tap meant for either mustn't skip or send it.
    var armed by remember(request.id) { mutableStateOf(false) }
    LaunchedEffect(request.id) {
        delay(APPROVAL_ARM_DELAY_MS)
        armed = true
    }
    var index by draft::index
    val picked = draft.picked
    val drafts = draft.typed
    val question = questions[index]
    val last = index == questions.lastIndex
    // A lone question with one answer to give: an option is that answer, so a tap on it sends it.
    val direct = questions.size == 1 && question.choices.isNotEmpty() && !question.multiSelect

    fun answerOf(i: Int): List<String> {
        val typed = drafts[i].text.toString().trim()
        return if (questions[i].multiSelect) picked[i] + listOfNotNull(typed.takeIf { it.isNotEmpty() }) else {
            listOfNotNull(typed.takeIf { it.isNotEmpty() } ?: picked[i].firstOrNull())
        }
    }

    val canGoOn = (connected || !last) && answerOf(index).isNotEmpty()
    val goOn: () -> Unit = { if (last) answer(InputAnswers.clarify(request, questions.indices.map(::answerOf))) else index++ }
    val counter = if (questions.size > 1) stringResource(Res.string.chat_find_position, index + 1, questions.size) else more
    // Each question is read from its top.
    val scroll = remember(index) { ScrollState(0) }

    RequestPane(
        top = { AskTop(counter, onMinimize) },
        foot = {
            val leave: @Composable (Modifier) -> Unit = { modifier ->
                AskWord(
                    stringResource(if (index > 0) Res.string.common_back else Res.string.chat_skip),
                    onClick = { if (index > 0) index-- else answer(InputAnswers.clarifyCancel.takeIf { request.batch } ?: InputAnswers.clarify(request, listOf(emptyList()))) },
                    modifier = modifier,
                    enabled = armed && (connected || index > 0),
                )
            }
            // With the options sending themselves, the lit key is only for an answer of one's own.
            if (direct && answerOf(index).isEmpty()) {
                leave(Modifier.fillMaxWidth())
            } else {
                AskAnswers(words = { leave(Modifier) }) {
                    AskKey(stringResource(if (last) Res.string.chat_send else Res.string.chat_next), onClick = goOn, enabled = armed && canGoOn)
                }
            }
            StopTask(onStop)
        },
        scroll = scroll,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CopyableOnDesktop { AskTitle(question.question) }
            if (question.choices.isNotEmpty()) {
                QuietLine(
                    stringResource(
                        when {
                            question.multiSelect -> Res.string.moon_asks_pick_some
                            direct -> Res.string.moon_asks_pick_sends
                            else -> Res.string.moon_asks_pick_one
                        },
                    ),
                )
            }
            Approvals3Countdown(request)
        }
        if (question.choices.isNotEmpty()) {
            // "Option 2" is how an answer by voice names one of them.
            val numbered = LocalAppSettings.current.approvals3.voiceTriage && questions.size == 1 && !question.multiSelect
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                question.choices.forEachIndexed { i, choice ->
                    val number = if (numbered) i + 1 else null
                    if (direct) {
                        AskOption(
                            choice,
                            act = Modifier.clickable(enabled = armed && connected, role = Role.Button) { answer(InputAnswers.clarify(request, listOf(listOf(choice)))) },
                            number = number,
                            enabled = connected,
                        )
                    } else {
                        val selection = picked[index]
                        val selected = choice in selection
                        val pick = {
                            when {
                                question.multiSelect && choice in selection -> selection.remove(choice)
                                question.multiSelect -> selection.add(choice)
                                else -> {
                                    selection.clear()
                                    selection.add(choice)
                                    drafts[index].clearText()
                                }
                            }
                            Unit
                        }
                        AskOption(
                            choice,
                            act = if (question.multiSelect) Modifier.toggleable(selected, role = Role.Checkbox) { pick() }
                            else Modifier.selectable(selected, role = Role.RadioButton, onClick = pick),
                            picked = selected,
                            number = number,
                        )
                    }
                }
            }
        }
        // On the desktop the answer is typed straight away, each question in turn; Enter goes on as Send or
        // Next does, Shift+Enter starts a new line.
        val field = remember(request.id) { FocusRequester() }
        FocusWhenFree(field, index)
        TextField(
            state = drafts[index],
            modifier = if (isDesktop) Modifier.onPreviewKeyEvent { it.isPlainEnter().also { enter -> if (enter && canGoOn) goOn() } } else Modifier,
            placeholder = stringResource(if (question.choices.isEmpty()) Res.string.chat_clarify_answer else Res.string.chat_clarify_other),
            singleLine = false,
            maxLines = 4,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
            focusRequester = field,
        )
    }
}

@Composable
private fun SecretContent(request: InputRequest.Secret, more: String?, connected: Boolean, onStop: (() -> Unit)?, answer: (JsonObject) -> Unit) {
    val value = remember(request.id) { TextFieldState() }
    val kind = request.kind
    // Cleared when the request goes (answered, withdrawn or timed out), not on send: a send that fails
    // leaves the request open, and the value must still be there to try again.
    DisposableEffect(request.id) { onDispose { value.clearText() } }
    // A code is sent trimmed; one that is only blanks would decline the prompt.
    val typed = value.text.toString().let { if (kind == InputRequest.Secret.Kind.VaultCode) it.trim() else it }
    val submit = { if (connected && typed.isNotEmpty()) answer(InputAnswers.value(typed)) }
    val title = stringResource(
        when (kind) {
            InputRequest.Secret.Kind.Sudo -> Res.string.chat_secret_sudo_title
            InputRequest.Secret.Kind.Secret -> Res.string.chat_secret_title
            InputRequest.Secret.Kind.VaultUnlock -> Res.string.chat_secret_vault_title
            InputRequest.Secret.Kind.VaultCode -> Res.string.chat_secret_code_title
        },
    )
    val vault = kind == InputRequest.Secret.Kind.VaultUnlock || kind == InputRequest.Secret.Kind.VaultCode

    RequestPane(
        top = { AskTop(more) },
        foot = {
            AskAnswers(
                words = {
                    AskWord(stringResource(if (vault) Res.string.chat_skip else Res.string.chat_decline), onClick = { answer(InputAnswers.value("")) }, enabled = connected)
                },
            ) {
                AskKey(
                    stringResource(
                        when (kind) {
                            InputRequest.Secret.Kind.VaultUnlock -> Res.string.common_unlock
                            InputRequest.Secret.Kind.VaultCode -> Res.string.chat_send
                            else -> Res.string.chat_submit
                        },
                    ),
                    onClick = submit,
                    enabled = connected && typed.isNotEmpty(),
                )
            }
            StopTask(onStop)
        },
    ) {
        if (kind == InputRequest.Secret.Kind.Sudo) {
            AskHead(title, stringResource(Res.string.chat_secret_sudo_detail))
            request.command?.takeIf { it.isNotBlank() }?.let { AskCommand(it) }
        } else {
            AskHead(title, request.prompt)
        }
        // Typed straight away on the desktop, and sent with Enter.
        val field = remember(request.id) { FocusRequester() }
        FocusWhenFree(field)
        TextField(
            state = value,
            focusRequester = field,
            label = when (kind) {
                InputRequest.Secret.Kind.Sudo -> stringResource(Res.string.chat_secret_password)
                InputRequest.Secret.Kind.Secret -> request.envVar
                InputRequest.Secret.Kind.VaultUnlock -> stringResource(Res.string.chat_secret_master_password)
                InputRequest.Secret.Kind.VaultCode -> stringResource(Res.string.chat_secret_code)
            },
            // A one-time code is read off another screen, so it shows as typed.
            password = kind != InputRequest.Secret.Kind.VaultCode,
            keyboardOptions = if (kind == InputRequest.Secret.Kind.VaultCode) {
                KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done)
            } else {
                KeyboardOptions(imeAction = ImeAction.Done)
            },
            onKeyboardAction = { submit() },
            supportingText = stringResource(Res.string.chat_secret_gateway_only),
            contentType = ContentType.SmsOtpCode.takeIf { kind == InputRequest.Secret.Kind.VaultCode },
        )
    }
}

/** A login for the page the agent is on, saved to the gateway's vault so the agent can sign in with it. */
@Composable
private fun SaveLoginContent(request: InputRequest.VaultSaveLogin, more: String?, connected: Boolean, onStop: (() -> Unit)?, answer: (JsonObject) -> Unit) {
    val identifier = remember(request.id) { TextFieldState() }
    val password = remember(request.id) { TextFieldState() }
    // Cleared when the request goes, not on send: see SecretContent.
    DisposableEffect(request.id) {
        onDispose {
            identifier.clearText()
            password.clearText()
        }
    }
    val save = {
        if (connected && password.text.isNotEmpty()) {
            answer(InputAnswers.saveLogin(identifier.text.toString().trim(), password.text.toString()))
        }
    }
    val page = request.origin.ifBlank { request.site }

    RequestPane(
        top = { AskTop(more) },
        foot = {
            AskAnswers(
                words = { AskWord(stringResource(Res.string.chat_login_dont_save), onClick = { answer(InputAnswers.value("")) }, enabled = connected) },
            ) {
                AskKey(stringResource(Res.string.chat_save), onClick = save, enabled = connected && password.text.isNotEmpty())
            }
            StopTask(onStop)
        },
    ) {
        AskHead(request.title, if (page.isBlank()) stringResource(Res.string.chat_login_detail) else stringResource(Res.string.chat_login_detail_page, page))
        val first = remember(request.id) { FocusRequester() }
        FocusWhenFree(first)
        TextField(
            state = identifier,
            focusRequester = first,
            label = stringResource(Res.string.chat_login_identifier),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrectEnabled = false, imeAction = ImeAction.Next),
            contentType = ContentType.Username,
        )
        TextField(
            state = password,
            label = stringResource(Res.string.chat_secret_password),
            password = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = { save() },
            supportingText = stringResource(Res.string.chat_secret_gateway_only),
            contentType = ContentType.Password,
        )
    }
}
