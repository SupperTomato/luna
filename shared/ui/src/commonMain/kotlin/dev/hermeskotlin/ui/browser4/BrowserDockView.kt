package dev.hermeskotlin.ui.browser4

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.botscreen.BOT_SCREEN_CTRL_ALT_DEL
import dev.hermeskotlin.core.botscreen.BotScreenKeyEvent
import dev.hermeskotlin.core.botscreen.BotScreenModifier
import dev.hermeskotlin.core.botscreen.botScreenChord
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.icons.ChevronUp
import dev.hermeskotlin.designsystem.icons.Eye
import dev.hermeskotlin.designsystem.icons.Globe
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Maximize2
import dev.hermeskotlin.designsystem.icons.MonitorOff
import dev.hermeskotlin.designsystem.icons.MonitorPlay
import dev.hermeskotlin.designsystem.icons.MonitorX
import dev.hermeskotlin.designsystem.icons.PanelRight
import dev.hermeskotlin.designsystem.icons.PictureInPicture2
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.onAccent
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.botscreen.BotScreenKeyBar
import dev.hermeskotlin.ui.botscreen.BotScreenPaneStage
import dev.hermeskotlin.ui.botscreen.BotScreenUiState
import dev.hermeskotlin.ui.botscreen.BotScreenViewer
import dev.hermeskotlin.ui.botscreen.BotScreenViewerEvent
import dev.hermeskotlin.ui.botscreen.BotScreenViewerHandle
import dev.hermeskotlin.ui.botscreen.botScreenAspect
import dev.hermeskotlin.ui.botscreen.botScreenPaneStage
import dev.hermeskotlin.ui.botscreen.botScreenProblemText
import dev.hermeskotlin.ui.clearOfWindowControls
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.stringResource

/** What the pane's buttons do; a null one isn't offered here. */
internal class Browser4Actions(
    val onClose: () -> Unit = {},
    /** The sheet's fold: the bar alone, or the picture too (a phone's sheet only). */
    val onToggleFold: (() -> Unit)? = null,
    /** Into its own window (a desktop only), or back beside the chat. */
    val onPopOut: (() -> Unit)? = null,
    val onDock: (() -> Unit)? = null,
    val onWatch: () -> Unit = {},
    val onStart: () -> Unit = {},
    val onTakeOver: () -> Unit = {},
    val onHandBack: () -> Unit = {},
    /** The cover screen's bar: the bot's screen over the app, where there's room for it. */
    val onOpenFull: (() -> Unit)? = null,
    val onViewerEvent: (BotScreenViewerEvent) -> Unit = {},
)

/**
 * The agent's browser in a pane: whose it is and what it's doing on one quiet line, then the live picture of the bot's
 * screen where the browser runs (screen4's viewer) from side to side in its own shape, and under it what your taps do and
 * the one lit key, Take over or Hand back. In your hands the picture has a lit edge. Nothing is drawn over it: on a desktop
 * the browser that shows it lies on top of everything. [inset] keeps the picture in from the pane's sides, where the pane
 * has an edge to drag. [expanded] false draws the bar alone (a phone's folded sheet, the cover screen). [screen] draws the
 * picture: the app's viewer, or a made-up page in the snapshots.
 */
@Composable
internal fun Browser4PaneView(
    state: BotScreenUiState,
    botName: String,
    browsing: Boolean,
    expanded: Boolean,
    actions: Browser4Actions,
    modifier: Modifier = Modifier,
    inset: Dp = 0.dp,
    screen: @Composable (onHandle: (BotScreenViewerHandle) -> Unit, area: Modifier) -> Unit = { onHandle, area ->
        BotScreenViewer(state.streamUrl.orEmpty(), viewOnly = !state.holding, onHandle = onHandle, onEvent = actions.onViewerEvent, modifier = area)
    },
) {
    val stage = botScreenPaneStage(state)
    var handle by remember { mutableStateOf<BotScreenViewerHandle?>(null) }
    LaunchedEffect(handle, state.holding, state.stage) { handle?.viewOnly(!state.holding) }
    LaunchedEffect(handle, state.zoom) { handle?.setZoom(state.zoom) }
    val held = remember { mutableStateListOf<BotScreenModifier>() }
    LaunchedEffect(state.holding) { if (!state.holding) held.clear() }
    fun send(events: List<BotScreenKeyEvent>) {
        val h = handle ?: return
        if (!state.holding) return
        events.forEach { h.key(it.keysym, it.down) }
    }
    if (!expanded) return Browser4Folded(state, stage, botName, browsing, actions, modifier)
    val aspect = state.status?.geometry?.let(::botScreenAspect)?.takeIf { state.streamUrl != null }
    Column(modifier.fillMaxSize()) {
        Browser4Head(state, stage, botName, browsing, actions)
        if (state.streamUrl == null) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) { Browser4StageContent(stage, state, botName, actions) }
            return@Column
        }
        // As large as the pane lets it be in its own shape, and what goes with it right under it.
        Box(Modifier.weight(1f, fill = aspect == null).fillMaxWidth().padding(horizontal = inset), contentAlignment = Alignment.TopCenter) {
            Box(
                (if (aspect != null) Modifier.aspectRatio(aspect) else Modifier.fillMaxSize())
                    .background(if (state.holding) Theme[colors][accent] else Color.Transparent)
                    .padding(PICTURE_EDGE)
                    .background(Theme[colors][well]),
            ) {
                screen({ handle = it }, Modifier.fillMaxSize())
                when (stage) {
                    BotScreenPaneStage.Watching -> Unit
                    BotScreenPaneStage.Looking, BotScreenPaneStage.Opening -> Skeleton(Modifier.matchParentSize(), RectangleShape)
                    else -> Box(Modifier.matchParentSize().background(Theme[colors][background])) { Browser4StageContent(stage, state, botName, actions) }
                }
            }
        }
        if (stage != BotScreenPaneStage.Watching) return@Column
        Browser4Control(state, actions)
        // A phone has no keys for Esc, Tab or the arrows; a desktop's keyboard reaches the picture itself.
        if (state.holding && !isDesktop) {
            BotScreenKeyBar(
                held = held,
                compact = true,
                onKey = { keysym -> send(botScreenChord(keysym, held.toList())); held.clear() },
                onToggle = { mod -> if (mod in held) held.remove(mod) else held.add(mod) },
                onCtrlAltDel = { send(BOT_SCREEN_CTRL_ALT_DEL); held.clear() },
            )
        }
    }
}

/** The room round the picture its edge lights up in while you hold it: always kept, so taking over doesn't move the page. */
private val PICTURE_EDGE = 2.dp

/** The pane's head: the bot's world, whose browser it is over one line of how it stands, and the pane's own keys. */
@Composable
private fun Browser4Head(state: BotScreenUiState, stage: BotScreenPaneStage, botName: String, browsing: Boolean, actions: Browser4Actions) {
    Row(
        Modifier
            .fillMaxWidth()
            // Clear of a desktop window's own buttons, which sit over its top right corner.
            .clearOfWindowControls()
            .padding(start = PageGutter, end = if (LocalDesktopLayout.current) PageCardSide else 8.dp, top = 6.dp, bottom = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // On a stopped, failed or missing browser the page under it says so once.
        Browser4Who(state, stage, botName, browsing, said = stage != BotScreenPaneStage.Stopped && stage != BotScreenPaneStage.Failed && stage !in Browser4Unavailable, Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            actions.onToggleFold?.let { IconButton(Glyphs.ChevronUp, stringResource(Res.string.browser4_fold), onClick = it) }
            actions.onPopOut?.let { IconButton(Glyphs.PictureInPicture2, stringResource(Res.string.browser4_pop_out), onClick = it) }
            actions.onDock?.let { IconButton(Glyphs.PanelRight, stringResource(Res.string.browser4_dock), onClick = it) }
            // It hides the pane for this turn; Hermes goes on browsing.
            IconButton(Glyphs.X, stringResource(Res.string.browser4_hide, botName), onClick = actions.onClose)
        }
    }
}

/** The pane folded to a bar over the chat: one soft pane with the same line in it, and Watch, its lit key. */
@Composable
private fun Browser4Folded(state: BotScreenUiState, stage: BotScreenPaneStage, botName: String, browsing: Boolean, actions: Browser4Actions, modifier: Modifier) {
    Row(
        modifier
            .fillMaxSize()
            .padding(horizontal = PageCardSide, vertical = 4.dp)
            .glass(RoundedCornerShape(Theme[radii][radiusLarge]))
            .padding(start = PageGutter - PageCardSide, end = 4.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Browser4Who(state, stage, botName, browsing, said = true, Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            // The cover screen: the key is an icon, so the line about what Hermes does keeps its room.
            actions.onOpenFull?.let {
                IconButton(Glyphs.Maximize2, stringResource(Res.string.browser4_watch), onClick = it, tint = Theme[colors][onAccent], containerColor = Theme[colors][accent])
            }
            actions.onToggleFold?.let { Button(stringResource(Res.string.browser4_watch), onClick = it, size = ButtonSize.Small, leadingIcon = Glyphs.Eye) }
            IconButton(Glyphs.X, stringResource(Res.string.browser4_hide, botName), onClick = actions.onClose)
        }
    }
}

/** Whose browser it is, with its state as a small moon on the bot's world, and in words under the name where it's [said]. */
@Composable
private fun Browser4Who(state: BotScreenUiState, stage: BotScreenPaneStage, botName: String, browsing: Boolean, said: Boolean, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        World(state.target?.profile ?: botName, size = 32.dp, mark = browser4Mark(state, stage, browsing))
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.browser4_title, botName), style = lunaRowWords, color = Theme[colors][text], maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (said) {
                Text(
                    browser4Status(state, stage, botName, browsing), style = Theme[typography][bodySmall],
                    color = Theme[colors][if (state.holding) textSecondary else textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** How the browser stands, as its moon: lit in your hands, half while Hermes works in it, copper when it failed, dark when nothing runs. */
private fun browser4Mark(state: BotScreenUiState, stage: BotScreenPaneStage, browsing: Boolean): WorldMark? = when {
    state.holding -> WorldMark(1f, PhaseTone.Lit)
    stage == BotScreenPaneStage.Failed -> WorldMark(1f, PhaseTone.NeedsYou)
    stage == BotScreenPaneStage.Stopped || stage in Browser4Unavailable -> WorldMark(0f, PhaseTone.Quiet)
    browsing -> WorldMark(0.5f, PhaseTone.Working)
    else -> null
}

/** Who holds the browser, or why there's no picture. */
@Composable
private fun browser4Status(state: BotScreenUiState, stage: BotScreenPaneStage, botName: String, browsing: Boolean): String = when {
    state.holding -> stringResource(Res.string.browser4_you_in_control)
    state.lease?.heldByHuman == true -> stringResource(Res.string.browser4_someone_in_control)
    stage == BotScreenPaneStage.Watching -> stringResource(if (browsing) Res.string.browser4_status_browsing else Res.string.botscreen_bot_in_control, botName)
    stage == BotScreenPaneStage.Opening || stage == BotScreenPaneStage.Looking -> stringResource(Res.string.browser4_status_opening)
    stage == BotScreenPaneStage.Stopped -> stringResource(Res.string.browser4_status_stopped)
    stage == BotScreenPaneStage.Failed -> stringResource(Res.string.browser4_failed_title)
    stage in Browser4Unavailable -> stringResource(Res.string.browser4_unavailable_title)
    browsing -> stringResource(Res.string.browser4_status_browsing, botName)
    else -> stringResource(Res.string.browser4_status_ready)
}

private val Browser4Unavailable = setOf(BotScreenPaneStage.Unsupported, BotScreenPaneStage.HostUnsupported, BotScreenPaneStage.NotInstalled, BotScreenPaneStage.Blocked)

/** What your taps do to the page over it, and the key that changes that. */
@Composable
private fun Browser4Control(state: BotScreenUiState, actions: Browser4Actions) {
    Row(
        Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            stringResource(if (state.holding) Res.string.browser4_in_control_detail else Res.string.browser4_watching_detail),
            style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Button(
            stringResource(if (state.holding) Res.string.browser4_hand_back else Res.string.browser4_take_over),
            onClick = if (state.holding) actions.onHandBack else actions.onTakeOver,
            size = ButtonSize.Small, loading = state.busy,
        )
    }
}

/** The picture's place when there's no picture: its shape on the way, or why not and the one thing to do. */
@Composable
private fun Browser4StageContent(stage: BotScreenPaneStage, state: BotScreenUiState, botName: String, actions: Browser4Actions) {
    when (stage) {
        BotScreenPaneStage.Watching -> Unit
        BotScreenPaneStage.Looking, BotScreenPaneStage.Opening -> Skeleton(Modifier.aspectRatio(USUAL_SHAPE), RectangleShape)
        BotScreenPaneStage.Unsupported, BotScreenPaneStage.HostUnsupported, BotScreenPaneStage.NotInstalled, BotScreenPaneStage.Blocked ->
            EmptyState(Glyphs.MonitorX, stringResource(Res.string.browser4_unavailable_title), stringResource(Res.string.browser4_unavailable_body))
        BotScreenPaneStage.Stopped -> EmptyState(
            Glyphs.MonitorOff,
            stringResource(Res.string.browser4_status_stopped),
            stringResource(Res.string.browser4_stopped_body, botName),
        ) { Button(stringResource(Res.string.browser4_start), onClick = actions.onStart, leadingIcon = Glyphs.MonitorPlay) }
        BotScreenPaneStage.Ready -> EmptyState(
            Glyphs.Globe,
            stringResource(Res.string.browser4_status_ready),
            stringResource(Res.string.browser4_ready_body),
        ) { Button(stringResource(Res.string.browser4_watch), onClick = actions.onWatch, leadingIcon = Glyphs.Eye) }
        BotScreenPaneStage.Failed -> EmptyState(
            Glyphs.MonitorOff,
            stringResource(Res.string.browser4_failed_title),
            state.problem?.let { botScreenProblemText(it) }.orEmpty(),
            error = true,
        ) { Button(stringResource(Res.string.browser4_open_again), onClick = actions.onWatch, leadingIcon = Glyphs.MonitorPlay) }
    }
}

/** The shape a bot's screen has unless the gateway says otherwise. */
private const val USUAL_SHAPE = 1.6f
