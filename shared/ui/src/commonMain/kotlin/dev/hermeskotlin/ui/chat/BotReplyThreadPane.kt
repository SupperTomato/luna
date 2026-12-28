package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.MESSAGE_AGENT_TOOL
import dev.hermeskotlin.core.chat.SendOutcome
import dev.hermeskotlin.core.chat.SubagentTranscriptRead
import dev.hermeskotlin.core.chat.replyThreadMessages
import dev.hermeskotlin.core.chat.runningReplyThread
import dev.hermeskotlin.core.media.GatewayFile
import dev.hermeskotlin.core.media.GatewayFileKind
import dev.hermeskotlin.core.settings.RunningSend
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.HorizonRise
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.LocalFileLinks
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.horizon
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Square
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.enterSends
import dev.hermeskotlin.ui.home.reach
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.spendMessage
import dev.hermeskotlin.ui.voice.ReadAloudState
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal val LocalOpenThreadReasoning = staticCompositionLocalOf<((String) -> Unit)?> { null }

private sealed interface ThreadDetail {
    data class Tools(val reply: String, val tool: String) : ThreadDetail
    data class Subagent(val reply: String, val selected: String) : ThreadDetail
    data class Reasoning(val reply: String) : ThreadDetail
    data class File(val file: GatewayFile) : ThreadDetail
}

/**
 * One reply thread: the message it hangs from and everything said under it, set as the chat itself is, with a composer of
 * its own at the foot. What a reply offers to look at (a tool, a subagent, its reasoning, a file) takes the page's place and
 * gives it back.
 */
@Composable
internal fun BotReplyThreadPane(
    state: ChatState,
    root: Long,
    draft: TextFieldState,
    connected: Boolean,
    actions: ChatActions,
    onClose: () -> Unit,
    onSend: (text: String, steerKey: String?, result: (SendOutcome) -> Unit) -> Unit,
    onRetrySync: suspend () -> Unit,
    docked: Boolean = isDesktop,
    onBack: (() -> Unit)? = null,
    editing: String? = null,
    readAloud: ReadAloudState = ReadAloudState(),
    canReadAloud: Boolean = false,
    onReadLatest: (() -> Unit)? = null,
    loadSubagentTranscript: suspend (String, String?) -> SubagentTranscriptRead? = { _, _ -> null },
    openFile: (GatewayFile) -> Unit = {},
    fileDetail: (@Composable (GatewayFile, () -> Unit) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val focus = remember(root) { FocusRequester() }
    val settings = LocalAppSettings.current
    val messages = remember(state.messages, state.replyThreads, root, docked, settings.showReasoning) {
        state.replyThreadMessages(root)
            .filterNot { docked && it is ChatMessage.User && it.queued }
            .withoutBlankReplies(settings.showReasoning)
    }
    val subagents = rememberSubagentToolOwners(state)
    var viewport by remember(root) { mutableStateOf<TranscriptViewport?>(null) }
    var detail by remember(root) { mutableStateOf<ThreadDetail?>(null) }
    val closeDetail = { detail = null }
    // Edits and rewinds use the same composer and transcript as inline chat.
    LaunchedEffect(editing, root) {
        if (editing != null && messages.any { it.key == editing }) onClose()
    }
    val leaveThread by rememberUpdatedState(onClose)
    val threadActions = remember(actions) {
        object : ChatActions by actions {
            override fun regenerate(key: String) {
                actions.regenerate(key)
                leaveThread()
            }

            override fun editLastPrompt(key: String) {
                actions.editLastPrompt(key)
                leaveThread()
            }

            override fun editMessage(key: String) {
                actions.editMessage(key)
                leaveThread()
            }
        }
    }
    val canSend = connected && draft.text.isNotBlank() && messages.isNotEmpty() && state.inputRequests.isEmpty()
    val live = state.runningReplyThread()?.takeIf { it.second == root }
    val preference by actions.runningSend.collectAsStateWithLifecycle()
    val mode = if (live != null && preference == RunningSend.Steer) RunningSend.Steer else RunningSend.Queue
    fun send(way: RunningSend = mode) {
        val value = draft.text.toString()
        if (canSend && value.isNotBlank()) {
            draft.edit { replace(0, length, "") }
            onSend(value, live?.first?.takeIf { way == RunningSend.Steer }) { outcome ->
                if (outcome == SendOutcome.NotSent) {
                    draft.edit {
                        val suffix = if (length > 0) "\n\n" else ""
                        replace(0, 0, value + suffix)
                    }
                }
            }
        }
    }

    val page = @Composable {
        LaunchedEffect(root) { focus.requestFocus() }
        val density = LocalDensity.current
        var headHeight by remember { mutableIntStateOf(0) }
        var dockHeight by remember { mutableIntStateOf(0) }
        // As in the chat: the conversation runs the page's whole height, and its head and composer stand over the two ends.
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            CompositionLocalProvider(
                LocalOpenToolDetails provides { reply, tool -> detail = ThreadDetail.Tools(reply, tool) },
                LocalOpenThreadReasoning provides { reply -> detail = ThreadDetail.Reasoning(reply) },
                LocalSubagents provides SubagentContext(
                    subagents,
                    onStop = (actions::stopSubagent).takeIf { connected && state.runtimeSessionId != null },
                ) { reply, selected -> detail = ThreadDetail.Subagent(reply, selected) },
            ) {
                key(root) {
                    Messages(
                        messages, transcript = state.messages, conversationKey = root,
                        savedViewport = { viewport }, onSaveViewport = { viewport = it },
                        olderMessages = false, loadingOlder = false,
                        savedCopy = state.savedCopyAt != null,
                        bottomInset = with(density) { dockHeight.toDp() }, topInset = with(density) { headHeight.toDp() },
                        controlsInsetPx = remember { { dockHeight } }, controlHaze = null,
                        fold = remember { ComposerFold() }, actions = threadActions, connected = connected,
                        canChange = state.canChangeChat(connected && state.savedCopyAt == null), editing = editing,
                        replaceable = state.replaceableAdmissions - state.replacingAdmissions,
                        unreadAnswer = state.replyThreads?.unreadAnswer(root),
                        onReadLatest = if (LocalWindowInfo.current.isWindowFocused) onReadLatest else null,
                        reading = readAloud.key, readingPaused = readAloud.paused, canReadAloud = canReadAloud,
                        showLiveTools = !docked, canReact = connected && state.replyReactionsSupported,
                        // Clips play inline here as in the chat; quoting a reply goes to the chat's own composer.
                        clipRows = remember { ClipRows() }, canReply = false,
                    )
                }
            }
            ThreadHeader(
                stringResource(Res.string.chat_reply_thread), docked, onClose, onBack,
                modifier = Modifier.onSizeChanged { headHeight = it.height },
            )
            Column(
                Modifier.align(Alignment.BottomCenter).widthIn(max = DOCK_WIDTH).fillMaxWidth()
                    .onSizeChanged { dockHeight = it.height }
                    .lunaDockGround(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.widthIn(max = READING_WIDTH)) {
                    // Beside the chat on a desktop, the chat shows it.
                    if (!docked) RunningTaskCard(state, connected, actions)
                    ThreadLines(state, onChat = onClose, onDismiss = actions::dismissError, onRetrySync = { scope.launch { onRetrySync() } })
                }
                ThreadComposer(
                    draft, focus, docked = docked, live = live != null, waits = state.running && live == null, mode = mode,
                    canSend = canSend, connected = connected,
                    // Not `::send`: two references to it are equal whatever they hold, so the first, from an empty field, would stay.
                    onSend = { way -> send(way) }, onStop = actions::interrupt,
                )
            }
        }
    }
    val content: @Composable () -> Unit = {
        val selected = detail
        val reply = when (selected) {
            is ThreadDetail.Tools -> selected.reply
            is ThreadDetail.Reasoning -> selected.reply
            else -> null
        }?.let { key -> messages.firstOrNull { it.key == key } as? ChatMessage.Assistant }
        val toolList = reply?.tools?.filter { it.name != MESSAGE_AGENT_TOOL }.orEmpty()
        val subagent = (selected as? ThreadDetail.Subagent)?.let {
            selectedDelegationRow(messages, subagents, it.reply, it.selected)
        }
        val visible = when (selected) {
            is ThreadDetail.Tools -> settings.showToolActivity && toolList.any { it.id == selected.tool }
            is ThreadDetail.Reasoning -> settings.showReasoning && !reply?.reasoning.isNullOrBlank()
            is ThreadDetail.Subagent -> subagent != null
            is ThreadDetail.File -> fileDetail != null
            null -> false
        }
        LaunchedEffect(selected, visible) { if (selected != null && !visible) closeDetail() }
        PlatformBackHandler(enabled = visible && (selected is ThreadDetail.Reasoning || selected is ThreadDetail.Subagent), onBack = closeDetail)
        // The page's composer stands on the system's bar by itself; what takes the page's place keeps clear of it here.
        if (!visible) page() else Box(Modifier.fillMaxSize().navigationBarsPadding()) {
            when (selected) {
                is ThreadDetail.Tools -> key(selected.reply) {
                    ToolDetailsViewer(
                        toolList, selected.reply, selected.tool, docked = true, showBack = !docked, onDismiss = closeDetail,
                    )
                }
                is ThreadDetail.Subagent -> key(selected) {
                    SubagentInspector(
                        selected = requireNotNull(subagent), runtimeId = state.runtimeSessionId.takeIf { connected },
                        load = loadSubagentTranscript, onStop = actions::stopSubagent, onDismiss = closeDetail,
                        desktop = docked, modifier = Modifier.fillMaxSize(),
                    )
                }
                is ThreadDetail.Reasoning -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    ThreadHeader(stringResource(Res.string.chat_usage_reasoning), docked, closeDetail, modifier = Modifier)
                    Box(Modifier.weight(1f).fillMaxWidth().verticalScrollWithBar(), contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.widthIn(max = READING_WIDTH).fillMaxWidth().padding(start = PageGutter, end = PageGutter, bottom = 24.dp)) {
                            ReasoningBody(requireNotNull(reply).reasoning, reply.streaming)
                        }
                    }
                }
                is ThreadDetail.File -> fileDetail?.invoke(selected.file, closeDetail)
                null -> Unit
            }
        }
    }
    CompositionLocalProvider(
        LocalFileLinks provides { link ->
            GatewayFile.fromLink(link)?.let { file ->
                if (file.kind == GatewayFileKind.Image || fileDetail == null) openFile(file)
                else detail = ThreadDetail.File(file)
            }
        },
    ) {
        ThreadSurface(docked, { if (detail != null) closeDetail() else (onBack ?: onClose)() }, ownFoot = true, content = content)
    }
}

/** What keeps a reply here from going, or what became of one: each a line over the composer, with the one thing to do about it. */
@Composable
private fun ThreadLines(state: ChatState, onChat: () -> Unit, onDismiss: () -> Unit, onRetrySync: () -> Unit) {
    val words = Theme[typography][bodySmall]
    if (state.inputRequests.isNotEmpty()) {
        BannerLine(act = stringResource(Res.string.moon_chat_answer_in_chat), onAct = onChat) {
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                PhaseMark(1f, tone = PhaseTone.NeedsYou)
                Text(stringResource(Res.string.chat_status_needs_answer), style = words, color = Theme[colors][eclipse])
            }
        }
    }
    val error = state.error
    val problem = if (error != null) spendMessage(error) else state.refused?.detail
    if (problem != null) {
        BannerLine(onAct = onDismiss) {
            // Turned away is not failed: the words are back in the field, ready to go again.
            CopyableOnDesktop { Text(problem, style = words, color = Theme[colors][if (error != null) danger else textColor]) }
        }
    }
    if (state.unconfirmedThreadNoticeKey != null) {
        BannerLine { Text(stringResource(Res.string.chat_reply_thread_link_unconfirmed), style = words, color = Theme[colors][textSecondary]) }
    }
    if (state.replyThreadSyncNeeded) {
        BannerLine(act = stringResource(Res.string.chat_try_again), onAct = onRetrySync) {
            Text(stringResource(Res.string.chat_reply_thread_sync_failed), style = words, color = Theme[colors][textColor])
        }
    }
}

/**
 * A thread's composer: the chat's horizon, and on it one line, the field and the lit key beside it. The key sends, and stops
 * the turn under way in this thread ([live]) while nothing is written. With something written the line under the field says
 * what becomes of it: it joins that turn the way of [mode], with the other way a tap from there, or it [waits] for a turn
 * running elsewhere in the chat.
 */
@Composable
private fun ThreadComposer(
    draft: TextFieldState,
    focus: FocusRequester,
    docked: Boolean,
    live: Boolean,
    waits: Boolean,
    mode: RunningSend,
    canSend: Boolean,
    connected: Boolean,
    onSend: (RunningSend) -> Unit,
    onStop: () -> Unit,
) {
    val written = draft.text.isNotBlank()
    val joins = live && written
    val queues = waits && written
    var waysOpen by remember(joins) { mutableStateOf(false) }
    val room = composerRoom()
    val style = fieldStyle()
    // A single line stands level with the lit key, and so does the last of several.
    val level = ((LitKeySize - style.lineHeightDp()) / 2).coerceAtLeast(0.dp)
    // What the row of keys leaves free at its start is less than the page's margin.
    val margin = if (LocalDesktopLayout.current) 8.dp else 14.dp
    Box(
        Modifier
            .fillMaxWidth()
            .horizon()
            // A tap beside the field stays here, rather than opening what scrolls behind it.
            .pointerInput(Unit) { }
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(Modifier.widthIn(max = READING_WIDTH)) {
            ComposerRow(top = HorizonRise + room.line, foot = room.foot) {
                Column(Modifier.weight(1f)) {
                    ComposerTextInput(
                        draft,
                        // In the height the line under it leaves: a long draft scrolls in less, over a keyboard.
                        Modifier.weight(1f, fill = false).fillMaxWidth()
                            .padding(start = margin, top = level, bottom = if (joins || queues) 0.dp else level)
                            .focusRequester(focus)
                            .onPreviewKeyEvent { event ->
                                if (!enterSends) return@onPreviewKeyEvent false
                                when (composerKey(event)) {
                                    ComposerKey.Send -> onSend(mode)
                                    ComposerKey.Queue -> onSend(RunningSend.Queue)
                                    else -> return@onPreviewKeyEvent false
                                }
                                true
                            },
                        onSend = { onSend(mode) },
                        textStyle = style,
                    ) {
                        Text(stringResource(Res.string.chat_reply_in_thread), style = style, color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (joins) {
                        Box(Modifier.padding(start = margin - ROW_WORDS_AIR)) { RunningSendWords(mode, onClick = { waysOpen = true }, enabled = canSend) }
                    } else if (queues) {
                        Box(Modifier.heightIn(min = MinTouchTarget).padding(start = margin), contentAlignment = Alignment.CenterStart) {
                            // The key beside it is spoken by the same words.
                            Text(
                                stringResource(RunningSend.Queue.summary), Modifier.clearAndSetSemantics {},
                                style = Theme[typography][bodySmall], color = Theme[colors][textSecondary],
                            )
                        }
                    }
                }
                Row(Modifier.align(Alignment.Bottom), verticalAlignment = Alignment.CenterVertically) {
                    // On a phone the task's own card is over the composer, with its Stop.
                    if (docked && joins) ComposerButton(Glyphs.Square, stringResource(Res.string.chat_stop_task), onStop, connected)
                    LitPlace {
                        when {
                            joins -> RunningSendKey(
                                mode,
                                others = otherSends(mode, attachments = false, inThread = true),
                                enabled = canSend,
                                open = waysOpen,
                                onOpenChange = { waysOpen = it },
                                onSend = onSend,
                            )
                            live -> if (docked) SendButton(SendIcon.Stop, onStop, connected) else StopHermesKey(onStop, connected)
                            queues -> LitKey(RunningSend.Queue.icon, stringResource(RunningSend.Queue.summary), onClick = { onSend(RunningSend.Queue) }, enabled = canSend)
                            else -> SendButton(SendIcon.Send, onClick = { onSend(mode) }, enabled = canSend)
                        }
                    }
                }
            }
        }
    }
}

/**
 * The head of a thread's page, and of what opens from one: Back on a phone, a cross in a desktop's pane, and Back there too
 * where the page came from another ([onBack]). The page's margin is part of it. In a page that keeps a margin round all it
 * holds, which is what [modifier] takes for granted, it reaches over that, so that the title stands on the page's own.
 */
@Composable
internal fun ThreadHeader(
    title: String,
    docked: Boolean,
    onClose: () -> Unit,
    onBack: (() -> Unit)? = null,
    large: Boolean = false,
    modifier: Modifier = Modifier.reach(PageGutter, PageGutter),
) = LunaPageHead(title, onBack = if (docked) onBack else onBack ?: onClose, modifier = modifier, large = large) {
    if (docked) IconButton(Glyphs.X, stringResource(Res.string.chat_close), onClose)
}
