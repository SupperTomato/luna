package dev.hermeskotlin.ui.livenotes

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog as WindowDialog
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatLinks
import dev.hermeskotlin.core.chat.ComposeDraft
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.livenotes.LIVE_NOTES_CARD_CHOICES
import dev.hermeskotlin.core.livenotes.LIVE_NOTES_CARD_SECONDS
import dev.hermeskotlin.core.livenotes.LiveNotes
import dev.hermeskotlin.core.livenotes.LiveNotesBackend
import dev.hermeskotlin.core.livenotes.LiveNotesCard
import dev.hermeskotlin.core.livenotes.LiveNotesState
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.SectionLabel
import dev.hermeskotlin.designsystem.components.SegmentedControl
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.SkyBackground
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.ledgerTimeWidth
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.Download
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Mic
import dev.hermeskotlin.designsystem.icons.Share2
import dev.hermeskotlin.designsystem.icons.Square
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.automation.HorizonFoot
import dev.hermeskotlin.ui.chat.rememberMediaActions
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.fullScreenDialogProperties
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.voice.VoiceSign
import dev.hermeskotlin.ui.voice.lunaVoiceLevel
import dev.hermeskotlin.ui.voice.rememberMicrophonePermission
import kotlin.time.Clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** How much of the notes is open: the notes with the transcript folded away under them, or the transcript too. */
internal enum class LiveNotesTab { Insights, Transcript }

/**
 * Live notes: a lecture or meeting listener. Start listens (nothing goes to the gateway before), with what the session is
 * about as context; the transcript, the insights and the running outline grow as it goes, also with the page closed
 * (the phone's notification says it's listening). The notes export as Markdown, or open in a new chat's composer.
 */
@Composable
internal fun LiveNotesPage(
    notes: LiveNotes,
    /** The gateway and profile the notes are taken with, made when Start is pressed. */
    backend: () -> LiveNotesBackend?,
    settings: SettingsStore?,
    links: ChatLinks?,
    onDismiss: () -> Unit,
) {
    val state by notes.state.collectAsState()
    var tab by rememberSaveable { mutableStateOf(LiveNotesTab.Insights) }
    var confirmClear by remember { mutableStateOf(false) }
    var noGateway by remember { mutableStateOf(false) }
    var micDenied by remember { mutableStateOf(false) }
    val microphone = rememberMicrophonePermission()
    val saved = settings?.settings?.value
    val context = rememberTextFieldState(state.doc.context.ifBlank { saved?.liveNotesContext.orEmpty() })
    val cardSeconds = saved?.liveNotesCardSeconds ?: state.cardSeconds
    // What's typed is the context from now on, and kept for the next session.
    LaunchedEffect(context) {
        snapshotFlow { context.text.toString() }.drop(1).collectLatest { typed ->
            delay(500)
            notes.setContext(typed)
            settings?.update { it.copy(liveNotesContext = typed.trim()) }
        }
    }
    val now by produceNow(state.since != null)
    val texts = liveNotesTexts()
    val media = rememberMediaActions()
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    fun start() {
        val made = backend()
        if (made == null) {
            noGateway = true
            return
        }
        noGateway = false
        microphone.withMicrophone(onDenied = { micDenied = true }) {
            micDenied = false
            notes.setContext(context.text.toString())
            notes.start(made, cardSeconds)
        }
    }

    WindowDialog(onDismissRequest = onDismiss, properties = fullScreenDialogProperties()) {
        PlatformBackHandler(enabled = !confirmClear, onBack = onDismiss)
        SkyBackground(Modifier.fillMaxSize()) {
            // The sides and the foot are the page's own: its horizon goes to the edges of the screen.
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))) {
                LiveNotesView(
                    state = state,
                    now = now,
                    context = context,
                    cardSeconds = cardSeconds,
                    problem = when {
                        noGateway -> stringResource(Res.string.port2_live_notes_no_gateway)
                        micDenied -> stringResource(Res.string.port2_live_notes_problem_microphone)
                        // A voice chat has the microphone: Live notes carries on after it (FU-1).
                        state.pausedForCall -> stringResource(Res.string.lc3_notes_paused)
                        else -> state.problem?.let { liveNotesProblemText(it) }
                    },
                    tab = tab,
                    onTab = { tab = it },
                    onBack = onDismiss,
                    onStart = { start() },
                    onStop = notes::stop,
                    onCardSeconds = { seconds -> settings?.update { it.copy(liveNotesCardSeconds = seconds) } },
                    onExport = {
                        val (name, bytes) = liveNotesFile(state, texts)
                        if (isDesktop) scope.launch { media.saveOutcome(bytes, name) } else media.share(bytes, name)
                    },
                    onCopy = { clipboard.setText(AnnotatedString(liveNotesFile(state, texts).second.decodeToString())) },
                    onNewChat = links?.let { chats ->
                        {
                            val (name, bytes) = liveNotesFile(state, texts)
                            chats.newChat(ComposeDraft(attachments = listOf(OutgoingAttachment("live-notes-${state.begunAt ?: 0}", name, "text/markdown", bytes))))
                            onDismiss()
                        }
                    },
                    onClear = { confirmClear = true },
                )
            }
        }
        Dialog(
            visible = confirmClear,
            onDismissRequest = { confirmClear = false },
            title = stringResource(Res.string.port2_live_notes_clear_title),
            message = stringResource(Res.string.port2_live_notes_clear_text),
            actions = {
                Button(stringResource(Res.string.port2_live_notes_cancel), onClick = { confirmClear = false }, variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.port2_live_notes_clear_confirm), onClick = {
                    confirmClear = false
                    notes.clear()
                }, variant = ButtonVariant.Danger)
            },
        )
    }
}

/**
 * The page itself, drawn from [state], to be read in a meeting: named after what the session is about, the notes one under
 * the other in plain text ([liveNotesLines]), and at its foot what is being heard, with the one thing to do next. Before a
 * session it holds what there is to set up. On a phone on its side the foot stands beside the notes instead.
 */
@Composable
internal fun ColumnScope.LiveNotesView(
    state: LiveNotesState,
    now: Long,
    context: TextFieldState,
    cardSeconds: Int,
    problem: String?,
    tab: LiveNotesTab,
    onTab: (LiveNotesTab) -> Unit,
    onBack: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onCardSeconds: (Int) -> Unit,
    onExport: () -> Unit,
    onCopy: () -> Unit,
    onNewChat: (() -> Unit)?,
    onClear: () -> Unit,
) {
    val fresh = state.doc.empty && !state.busy
    var setupOpen by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()
    val lines = remember(state.doc, state.busy, tab) { liveNotesLines(state.doc, state.busy, transcriptOpen = tab == LiveNotesTab.Transcript) }
    FollowTheTranscript(list, lines)
    val name = stringResource(Res.string.port2_live_notes_title)
    val about = liveNotesTitle(context.text.toString()).takeIf { !fresh }

    val page: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = PAGE_MOST).fillMaxWidth()) {
                LunaPageHead(
                    about ?: name,
                    onBack = onBack,
                    subtitle = liveNotesStatus(state, now),
                    over = name.takeIf { about != null },
                    actions = {
                        // At rest without a chat to open them in, copying is what the foot is for.
                        if (!state.doc.empty && (state.busy || onNewChat != null)) {
                            IconButton(Glyphs.Copy, stringResource(Res.string.port2_live_notes_copy), onClick = onCopy)
                        }
                        IconButton(
                            if (isDesktop) Glyphs.Download else Glyphs.Share2,
                            stringResource(if (isDesktop) Res.string.port2_live_notes_save else Res.string.port2_live_notes_share),
                            onClick = onExport,
                            enabled = !state.doc.empty,
                        )
                    },
                )
                FadingColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(bottom = 36.dp)) {
                    if (fresh) {
                        item(key = "setup") { SetupForm(context, cardSeconds, onCardSeconds, enabled = true) }
                        item(key = "privacy") {
                            Text(
                                stringResource(Res.string.port2_live_notes_privacy),
                                style = Theme[typography][bodySmall],
                                color = Theme[colors][textTertiary],
                                modifier = Modifier.padding(start = PageGutter, end = PageGutter, top = 24.dp),
                            )
                        }
                    } else {
                        items(lines, key = { it.key }) { line ->
                            Line(line, now, first = line === lines.first()) { open -> onTab(if (open) LiveNotesTab.Transcript else LiveNotesTab.Insights) }
                        }
                        item(key = "setup") {
                            Fold(
                                stringResource(Res.string.obsidian_voice_notes_setup), setupOpen, onToggle = { setupOpen = !setupOpen },
                                quiet = liveNotesSetupLine(context.text.toString(), cardsEvery(cardSeconds)).takeIf { !setupOpen },
                            )
                            if (setupOpen) SetupForm(context, cardSeconds, onCardSeconds, enabled = !state.busy)
                        }
                        if (!state.busy) {
                            item(key = "clear") {
                                Box(Modifier.padding(top = 16.dp)) {
                                    SheetAction(stringResource(Res.string.port2_live_notes_clear), Glyphs.Trash2, onClick = onClear, destructive = true)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        if (!fresh && maxWidth >= 640.dp && maxHeight < 480.dp) {
            Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))) {
                page(Modifier.weight(1f).fillMaxHeight())
                Column(
                    Modifier.width(BESIDE).fillMaxHeight().padding(end = PageGutter, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.Bottom),
                ) { Recorder(state, problem, stacked = true, onStart, onStop, onCopy, onNewChat) }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                page(Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)))
                HorizonFoot { Recorder(state, problem, stacked = false, onStart, onStop, onCopy, onNewChat) }
            }
        }
    }
}

/** The latest words of an open transcript stay in view as they come, unless the reader scrolled up from them. */
@Composable
private fun FollowTheTranscript(list: LazyListState, lines: List<LiveNotesLine>) {
    val last = lines.lastIndex.takeIf { lines.lastOrNull() is LiveNotesLine.Sentence } ?: return
    LaunchedEffect(last) {
        val seen = list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        if (seen >= last - 2) list.animateScrollToItem(last)
    }
}

/** One thing on the page; [first] of them stands right under the page's head. [onTranscript] opens or folds the transcript. */
@Composable
private fun Line(line: LiveNotesLine, now: Long, first: Boolean, onTranscript: (Boolean) -> Unit) {
    val side = Modifier.fillMaxWidth().padding(horizontal = PageGutter)
    when (line) {
        is LiveNotesLine.Name -> Row(side.padding(top = if (first) 10.dp else 28.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel(liveNotesPartName(line.part), Modifier.weight(1f, fill = false).alignByBaseline())
            if (line.count != null) {
                Text(line.count.toString(), style = Theme[typography][caption], color = Theme[colors][textMuted], modifier = Modifier.alignByBaseline())
            }
        }
        is LiveNotesLine.Outline -> if (line.text.isNotBlank()) {
            MarkdownText(line.text, side)
        } else {
            Text(stringResource(Res.string.port2_live_notes_outline_empty), style = Theme[typography][body], color = Theme[colors][textTertiary], modifier = side)
        }
        is LiveNotesLine.Insight -> Insight(line.card, now)
        is LiveNotesLine.Point -> Text(line.text, style = Theme[typography][body], color = Theme[colors][textColor], modifier = side.padding(vertical = 6.dp))
        is LiveNotesLine.Transcript -> {
            val words = stringResource(Res.string.port2_live_notes_tab_transcript)
            if (line.folds) {
                Fold(words, line.open, onToggle = { onTranscript(!line.open) }, Modifier.padding(top = 18.dp))
            } else {
                SectionLabel(words, side.padding(top = if (first) 10.dp else 28.dp, bottom = 6.dp))
            }
        }
        is LiveNotesLine.Sentence -> Text(line.text, style = Theme[typography][body], color = Theme[colors][textSecondary], modifier = side.padding(vertical = 5.dp))
        is LiveNotesLine.Gap -> Text(
            stringResource(Res.string.moon_assist_notes_gap, line.length),
            style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = side.padding(vertical = 5.dp),
        )
    }
}

/** What was just worth noting: when, in the page's column of times, then what, with its kind quiet under it. */
@Composable
private fun Insight(card: LiveNotesCard, now: Long) {
    Row(Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 8.dp)) {
        Text(
            ledgerTime(card.atMs / 1000.0, now),
            style = Theme[typography][caption].copy(lineHeight = 24.sp),
            color = Theme[colors][textMuted],
            maxLines = 1,
            modifier = Modifier.width(ledgerTimeWidth()),
        )
        Column(Modifier.weight(1f)) {
            Text(card.text, style = Theme[typography][body], color = Theme[colors][textColor])
            Text(liveNotesTypeLabel(card.type), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
    }
}

/** The name of a part that folds away, and under it, while it is folded, what is in it ([quiet]). */
@Composable
private fun Fold(words: String, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, quiet: String? = null) {
    val folded = stringResource(if (open) Res.string.sessions_expanded else Res.string.sessions_collapsed)
    // Folded, the arrow points the way the page reads.
    val aside = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 90f else -90f
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = PageCardSide)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .clickable(onClickLabel = stringResource(if (open) Res.string.chat_collapse else Res.string.chat_expand), role = Role.Button, onClick = onToggle)
            .semantics {
                heading()
                stateDescription = folded
            }
            .heightIn(min = 52.dp)
            .padding(horizontal = PageGutter - PageCardSide, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(words, style = Theme[typography][section], color = Theme[colors][textSecondary], modifier = Modifier.weight(1f, fill = false))
            UnstyledIcon(Glyphs.ChevronDown, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(14.dp).rotate(if (open) 0f else aside))
        }
        if (quiet != null) Text(quiet, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** What the session is about and how often cards come. The interval waits while it listens ([enabled]); the context can still be put right. */
@Composable
private fun SetupForm(context: TextFieldState, cardSeconds: Int, onCardSeconds: (Int) -> Unit, enabled: Boolean) {
    val intervals = LIVE_NOTES_CARD_CHOICES.associateWith { cardsEvery(it) }
    Column(Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter, top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextField(
            context,
            label = stringResource(Res.string.port2_live_notes_context_label),
            placeholder = stringResource(Res.string.port2_live_notes_context_placeholder),
            modifier = Modifier.fillMaxWidth(),
        )
        // Over its choices rather than beside them: the words are long in some languages, and four choices need the width.
        Text(
            stringResource(Res.string.port2_live_notes_cards_every),
            style = Theme[typography][label],
            color = Theme[colors][textSecondary],
            modifier = Modifier.padding(top = 12.dp),
        )
        SegmentedControl(
            options = LIVE_NOTES_CARD_CHOICES,
            selected = cardSeconds.takeIf { it in LIVE_NOTES_CARD_CHOICES } ?: LIVE_NOTES_CARD_SECONDS,
            onSelect = onCardSeconds,
            optionLabel = { intervals.getValue(it) },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
        )
    }
}

/** An interval between cards in words; one that isn't offered (any more) counts as the usual one. */
@Composable
private fun cardsEvery(seconds: Int): String =
    stringResource(Res.string.port2_live_notes_seconds, seconds.takeIf { it in LIVE_NOTES_CARD_CHOICES } ?: LIVE_NOTES_CARD_SECONDS)

/** What Live notes is doing, for its foot: listening, held by a voice chat, or writing down the last words; null at rest. */
internal fun liveNotesSign(state: LiveNotesState): VoiceSign? = when {
    state.finishing -> VoiceSign.Working
    !state.listening -> null
    state.pausedForCall -> VoiceSign.Paused
    else -> VoiceSign.Listening
}

/**
 * What the page is at, and the one thing to do next: Start before a session; while it listens what is being heard, and
 * Stop; at rest what the notes are for, with Resume beside it. [stacked] puts one under the other, for a narrow column.
 */
@Composable
private fun Recorder(
    state: LiveNotesState,
    problem: String?,
    stacked: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onCopy: () -> Unit,
    onNewChat: (() -> Unit)?,
) {
    if (problem != null) {
        // Held while a voice chat has the microphone is no fault: it carries on by itself.
        Text(problem, style = Theme[typography][bodySmall], color = Theme[colors][if (state.pausedForCall) textSecondary else danger])
    }
    val sign = liveNotesSign(state)
    when {
        sign != null -> InLine(stacked) { share ->
            Heard(
                liveNotesHeard(state.doc) ?: stringResource(if (state.pending > 0) Res.string.port2_live_notes_pending else Res.string.luna_voice_assistant_listening),
                level = if (sign.live) lunaVoiceLevel(state.level) else null,
                lines = if (stacked) 4 else 1,
                modifier = share,
            )
            Button(
                stringResource(Res.string.port2_live_notes_stop),
                onClick = onStop,
                modifier = if (stacked) Modifier.fillMaxWidth() else Modifier,
                variant = if (state.finishing) ButtonVariant.Secondary else ButtonVariant.Primary,
                loading = state.finishing,
                leadingIcon = Glyphs.Square,
            )
        }
        state.doc.empty -> Button(
            stringResource(Res.string.port2_live_notes_start), onClick = onStart, modifier = Modifier.fillMaxWidth(), size = ButtonSize.Large, leadingIcon = Glyphs.Mic,
        )
        else -> InLine(stacked) { share ->
            Button(
                stringResource(Res.string.chat_resume), onClick = onStart, modifier = if (stacked) Modifier.fillMaxWidth() else Modifier,
                variant = ButtonVariant.Secondary, accessibleLabel = stringResource(Res.string.port2_live_notes_resume),
            )
            Button(
                stringResource(if (onNewChat != null) Res.string.port2_live_notes_new_chat else Res.string.port2_live_notes_copy),
                onClick = onNewChat ?: onCopy,
                modifier = share,
            )
        }
    }
}

/** Two things on one line, or one under the other when [stacked]; the modifier given to [content] is for the one that takes the room. */
@Composable
private fun InLine(stacked: Boolean, content: @Composable (share: Modifier) -> Unit) {
    if (stacked) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) { content(Modifier.fillMaxWidth()) }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) { content(Modifier.weight(1f)) }
    }
}

/**
 * What was last written down, quiet, over a thin line that is lit as far as the room is loud ([level]; null while the
 * microphone is shut). On one line its end shows, which is what was just said.
 */
@Composable
private fun Heard(words: String, level: Float?, lines: Int, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        val style = Theme[typography][bodySmall]
        val color = Theme[colors][textSecondary]
        if (lines > 1) {
            Text(words, style = style, color = color, maxLines = lines, overflow = TextOverflow.Ellipsis)
        } else {
            val scroll = rememberScrollState()
            Box(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        if (scroll.maxValue == 0) return@drawWithContent
                        // Where it was cut the line comes out of the dark, at the end one starts to read from.
                        val fade = minOf(32.dp.toPx(), size.width / 3)
                        val rtl = layoutDirection == LayoutDirection.Rtl
                        val from = if (rtl) size.width else 0f
                        drawRect(
                            Brush.horizontalGradient(0f to Color.Transparent, 1f to Color.Black, startX = from, endX = if (rtl) from - fade else fade),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                    .horizontalScroll(scroll, enabled = false, reverseScrolling = true),
            ) { Text(words, style = style, color = color, maxLines = 1) }
        }
        LevelLine(level)
    }
}

/** The line of level: a hairline, lit from where one starts to read as far as [level] goes, and dark for none. */
@Composable
private fun LevelLine(level: Float?) {
    val lit = Theme[colors][accent]
    val dark = Theme[colors][stroke]
    // Where motion is off it says that the microphone is open, and no more.
    val target = if (level == null) 0f else if (lunaMotionAllowed()) level else STILL_LEVEL
    val shown = animateFloatAsState(target, spring(stiffness = Spring.StiffnessMediumLow), label = "level")
    Canvas(Modifier.fillMaxWidth().height(2.dp).clearAndSetSemantics { }) {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(dark, cornerRadius = round)
        val long = size.width * shown.value.coerceIn(0f, 1f)
        if (long > 0f) {
            drawRoundRect(lit, topLeft = Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - long else 0f, 0f), size = Size(long, size.height), cornerRadius = round)
        }
    }
}

/** The clock, ticking each second while [running]. */
@Composable
private fun produceNow(running: Boolean) = androidx.compose.runtime.produceState(Clock.System.now().toEpochMilliseconds(), running) {
    value = Clock.System.now().toEpochMilliseconds()
    while (running) {
        delay(1_000)
        value = Clock.System.now().toEpochMilliseconds()
    }
}

/** As wide as a page of text reads well, and the recorder beside it on a phone on its side. */
private val PAGE_MOST = 760.dp
private val BESIDE = 280.dp

private const val STILL_LEVEL = 0.4f
