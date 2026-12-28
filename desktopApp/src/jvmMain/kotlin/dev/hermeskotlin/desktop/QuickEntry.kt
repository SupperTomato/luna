package dev.hermeskotlin.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.composeunstyled.Text
import com.composeunstyled.TextInput
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.UnstyledTextField
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentGlow
import dev.hermeskotlin.designsystem.accentHigh
import dev.hermeskotlin.designsystem.accentLow
import dev.hermeskotlin.designsystem.atMost
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.HorizonRise
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.Tooltip
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.glow
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.horizon
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.heading
import dev.hermeskotlin.designsystem.horizonHigh
import dev.hermeskotlin.designsystem.horizonLow
import dev.hermeskotlin.designsystem.horizonMid
import dev.hermeskotlin.designsystem.icons.ArrowUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.limb
import dev.hermeskotlin.designsystem.onAccent
import dev.hermeskotlin.designsystem.prompt
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.strokeStrong
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.desktop.WindowChrome.dragsWindow
import dev.hermeskotlin.desktop.resources.*
import dev.hermeskotlin.ui.KeyCaps
import dev.hermeskotlin.ui.LunaTheme
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.dayHeading
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import java.awt.GraphicsEnvironment
import java.awt.MouseInfo
import java.awt.Rectangle
import kotlin.math.ceil

/** Where a quick entry prompt goes. */
enum class QuickTarget(val label: StringResource) { NewChat(Res.string.quick_entry_new_chat), OpenChat(Res.string.quick_entry_this_chat) }

internal val QUICK_ENTRY_WIDTH = 760.dp
internal val QUICK_ENTRY_MIN_HEIGHT = 140.dp

/**
 * One line over whatever app is in front, summoned by Ctrl+Shift+Space: a low horizon a little above the middle of the
 * screen. Enter sends what is typed to a new chat or the open one and puts it away; the [chats] the words name stand under
 * the line, to open instead ([onOpen]). Escape, or clicking elsewhere, puts it away too.
 */
@Composable
internal fun QuickEntryWindow(
    visible: Boolean,
    onDismiss: () -> Unit,
    onSend: (String, QuickTarget) -> Unit,
    raise: Int = 0,
    /** Read once, as it opens. */
    chats: suspend () -> List<QuickChat> = { emptyList() },
    onOpen: (QuickChat) -> Unit = {},
) {
    if (!visible) return
    // Looked up once, as it opens: it stays on the screen it opened on.
    val place = remember { screenInUse()?.let(::quickEntryPlace) }
    val width = place?.width ?: QUICK_ENTRY_WIDTH
    val state = rememberWindowState(
        size = DpSize(width, QUICK_ENTRY_MIN_HEIGHT),
        position = if (place != null) WindowPosition(place.x, place.y) else WindowPosition(Alignment.Center),
    )
    // Where the system rounds a frameless window, it does, with its shadow and edge; elsewhere the window is
    // see-through and draws its own shape.
    val native = WindowChrome.nativeCorners
    Window(
        onCloseRequest = onDismiss,
        state = state,
        title = stringResource(Res.string.quick_entry_window_title),
        undecorated = true,
        transparent = !native,
        resizable = false,
        alwaysOnTop = true,
        onKeyEvent = { event -> (event.type == KeyEventType.KeyDown && event.key == Key.Escape).also { if (it) onDismiss() } },
    ) {
        // Like a spotlight, it goes once something else is clicked.
        LaunchedEffect(window) {
            window.addWindowFocusListener(object : java.awt.event.WindowFocusListener {
                override fun windowGainedFocus(e: java.awt.event.WindowEvent?) = Unit

                override fun windowLostFocus(e: java.awt.event.WindowEvent?) = onDismiss()
            })
            window.toFront()
        }
        LaunchedEffect(window, raise) {
            if (raise != 0) javax.swing.SwingUtilities.invokeLater { LinuxWindowActivation.request(window) }
        }
        CompositionLocalProvider(desktopScrolling(window), LocalClipboard provides rememberPatientClipboard()) {
            LunaTheme {
                QuickEntry(
                    window = window,
                    framed = !native,
                    chats = chats,
                    rows = place?.rows ?: QUICK_MATCHES,
                    onSend = onSend,
                    onOpen = onOpen,
                    onHeightChange = { height ->
                        if (state.size.height != height) state.size = DpSize(width, height)
                    },
                )
            }
        }
    }
}

@Composable
private fun QuickEntry(
    window: java.awt.Window,
    framed: Boolean,
    chats: suspend () -> List<QuickChat>,
    rows: Int,
    onSend: (String, QuickTarget) -> Unit,
    onOpen: (QuickChat) -> Unit,
    onHeightChange: (Dp) -> Unit,
) {
    val text = remember { TextFieldState() }
    val focus = remember { FocusRequester() }
    var target by remember { mutableStateOf(QuickTarget.NewChat) }
    var saved by remember { mutableStateOf(emptyList<QuickChat>()) }
    LaunchedEffect(Unit) {
        text.clearText()
        focus.requestFocus()
        saved = chats()
    }
    // Where macOS rounds the window it's by Luna's card radius; Windows 11 has its own size.
    val corner = Theme[radii][radiusLarge]
    LaunchedEffect(window, corner) { WindowChrome.roundCorners(window, corner) }
    // Where the system rounds the window it isn't see-through, and shows its own background until the picture is in.
    if (!framed) KeepWindowGround(window, Theme[colors][background])
    val density = LocalDensity.current
    // Measured at unbounded height, so a prompt of three lines, a larger font or the chats it finds grow the window. It
    // grows downward only: the line being typed in never moves.
    Box(
        Modifier
            .fillMaxSize()
            .wrapContentHeight(align = Alignment.Top, unbounded = true)
            .onSizeChanged { measured ->
                onHeightChange(ceil(measured.height / density.density).toInt().dp.coerceAtLeast(QUICK_ENTRY_MIN_HEIGHT))
            },
    ) {
        QuickEntryContent(
            text = text,
            target = target,
            onTargetChange = { target = it },
            onSend = onSend,
            framed = framed,
            focusRequester = focus,
            modifier = Modifier.dragsWindow(window),
            chats = saved,
            rows = rows,
            onOpen = onOpen,
        )
    }
}

/**
 * What the quick entry shows. The line is in the page's serif, with the one lit key at its end; under it, quietly, where
 * the words will go and the keys that send, switch and close; and under that at most [rows] of the [chats] whose titles
 * hold them. The arrow keys go down to those and back; typing on returns to the line, so Enter never opens a chat by
 * surprise.
 */
@Composable
internal fun QuickEntryContent(
    text: TextFieldState,
    target: QuickTarget,
    onTargetChange: (QuickTarget) -> Unit,
    onSend: (String, QuickTarget) -> Unit,
    framed: Boolean = true,
    focusRequester: FocusRequester = remember { FocusRequester() },
    modifier: Modifier = Modifier,
    chats: List<QuickChat> = emptyList(),
    rows: Int = QUICK_MATCHES,
    onOpen: (QuickChat) -> Unit = {},
) {
    val fieldName = stringResource(Res.string.quick_entry_field)
    val typed = text.text.toString()
    val matches = remember(typed, chats, rows) { quickMatches(typed, chats, rows) }
    // The chat the arrow keys are on, by its place among the matches; none (-1) while Enter sends what is typed.
    var at by remember(typed) { mutableIntStateOf(-1) }
    val picked = matches.getOrNull(at)
    fun submit() {
        val asked = text.text.toString().trim()
        if (asked.isEmpty()) return
        // Clear synchronously so rapid double-clicks or repeated Enter keys cannot submit twice before teardown.
        text.clearText()
        onSend(asked, target)
    }
    BoxWithConstraints(
        Modifier.fillMaxWidth()
            .heightIn(min = QUICK_ENTRY_MIN_HEIGHT)
            .quickGround(framed)
            // Its free space moves it, as a title bar would.
            .then(modifier),
    ) {
        val roomy = maxWidth >= 600.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val lineStyle = Theme[typography][if (roomy) prompt else heading].atMost(42.dp)
        Column(Modifier.fillMaxWidth().padding(top = HorizonRise + 8.dp, bottom = 12.dp)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(start = PageGutter, end = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                UnstyledTextField(
                    state = text,
                    textStyle = lineStyle,
                    textColor = Theme[colors][textColor],
                    cursorBrush = SolidColor(Theme[colors][accent]),
                    selectionColors = LocalTextSelectionColors.current,
                    lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = 3),
                    // A screen reader names the field, as it doesn't read a placeholder as one.
                    modifier = Modifier.weight(1f).focusRequester(focusRequester).semantics { contentDescription = fieldName }.onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when {
                            (event.key == Key.Enter || event.key == Key.NumPadEnter) && !event.isShiftPressed -> {
                                if (picked != null) onOpen(picked) else submit()
                                true
                            }
                            // Tab switches where it goes, as a click on the words below does.
                            event.key == Key.Tab && !event.isCtrlPressed -> {
                                at = -1
                                onTargetChange(if (target == QuickTarget.NewChat) QuickTarget.OpenChat else QuickTarget.NewChat)
                                true
                            }
                            // Down through the chats and round to the line again; the field keeps the keys while there are none.
                            event.key == Key.DirectionDown && matches.isNotEmpty() -> {
                                at = if (at == matches.lastIndex) -1 else at + 1
                                true
                            }
                            event.key == Key.DirectionUp && matches.isNotEmpty() -> {
                                at = if (at < 0) matches.lastIndex else at - 1
                                true
                            }
                            else -> false
                        }
                    },
                ) {
                    TextInput(placeholder = {
                        Text(
                            stringResource(Res.string.quick_entry_placeholder), style = lineStyle, color = Theme[colors][textMuted],
                            singleLine = true, overflow = TextOverflow.Ellipsis,
                        )
                    })
                }
                QuickKey(enabled = typed.isNotBlank(), name = stringResource(Res.string.quick_entry_send), onClick = { submit() })
            }
            QuickAim(
                target.takeIf { picked == null },
                onTargetChange = {
                    at = -1
                    onTargetChange(it)
                    // The click took the keyboard with it; what is typed next belongs to the line.
                    focusRequester.requestFocus()
                },
                opens = picked != null,
                roomy = roomy,
            )
            if (matches.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().padding(start = PageCardSide, end = PageCardSide, top = 6.dp)) {
                    matches.forEach { chat -> QuickMatch(chat, picked = chat == picked, onClick = { onOpen(chat) }) }
                }
            }
        }
    }
}

/**
 * The quick entry's ground: the horizon that Luna's bar and sheets come up with. On a see-through window ([framed]) it is
 * a thing by itself ([QuickHorizon]), in a rim, as anything can lie behind it, and with no shadow, which the window's edge
 * would cut off. On a window the system rounds, it stands in the sky.
 */
@Composable
private fun Modifier.quickGround(framed: Boolean): Modifier {
    val sky = Theme[colors][background]
    if (!framed) return this.background(sky).horizon()
    val corner = Theme[radii][radiusLarge]
    val shape = remember(corner) { QuickHorizon(corner) }
    val light = Theme[colors][limb]
    val night = sky.luminance() < 0.5f
    // At night a little of the light on the edge falls on the ground just under it.
    val high = Theme[colors][horizonHigh].let { if (night) light.fade(0.06f).compositeOver(it) else it }
    return this
        .background(Brush.verticalGradient(0f to high, 0.55f to Theme[colors][horizonMid], 1f to Theme[colors][horizonLow]), shape)
        .drawWithCache {
            val edge = Path().apply { horizonFrom(size.width, HorizonRise.toPx(), corner.toPx()) }
            val glint = Brush.horizontalGradient(0f to light.copy(alpha = 0f), 0.30f to light.fade(0.95f), 0.62f to light.fade(0.45f), 1f to light.copy(alpha = 0f))
            val line = Stroke(1.4.dp.toPx())
            onDrawBehind { if (night) drawPath(edge, glint, style = line) }
        }
        .border(1.dp, Theme[colors][strokeStrong], shape)
}

/** A horizon that stands alone: its top the Moon's curve, its four corners rounded by [corner]. */
@Immutable
internal data class QuickHorizon(val corner: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val round = corner.toPx()
        val path = Path().apply {
            horizonFrom(size.width, HorizonRise.toPx(), round)
            lineTo(size.width, size.height - round)
            arcTo(Rect(size.width - round * 2, size.height - round * 2, size.width, size.height), 0f, 90f, false)
            lineTo(round, size.height)
            arcTo(Rect(0f, size.height - round * 2, round * 2, size.height), 90f, 90f, false)
            close()
        }
        Outline.Generic(path)
    }
}

/**
 * The curve of Luna's horizons over [width], [rise] higher in its middle than at its ends, begun from the left side:
 * where it would meet the sides in two points, it turns into them over [corner] instead.
 */
private fun Path.horizonFrom(width: Float, rise: Float, corner: Float) {
    val part = 1f - 2f * corner / width
    // How far down the curve is, and how steeply it falls, one corner in from its end.
    val down = rise * part * part
    val fall = 4f * rise * part / width
    moveTo(0f, rise + corner)
    quadraticTo(0f, down + fall * corner, corner, down)
    quadraticTo(width / 2f, -down, width - corner, down)
    quadraticTo(width, down + fall * corner, width, rise + corner)
}

/**
 * Under the line: where what is typed goes, the one picked lit ([target]; none while Enter [opens] a chat instead), and
 * the keys. Side by side where it's [roomy], or one above the other on a narrow screen or in large text, so neither is
 * squeezed.
 */
@Composable
private fun QuickAim(target: QuickTarget?, onTargetChange: (QuickTarget) -> Unit, opens: Boolean, roomy: Boolean) {
    val words = stringResource(Res.string.quick_entry_keys)
    val sending = remember(words) { parseShortcutHints(words) }
    val toOpen = stringResource(Res.string.moon_desktop_quick_open)
    val hints = if (opens) listOfNotNull(sending.firstOrNull()?.copy(label = toOpen), sending.lastOrNull()) else sending
    val places = @Composable {
        // The words' own padding, which their hover shows, lets the moons stand on the line's margin.
        Row(Modifier.selectableGroup()) {
            QuickTarget.entries.forEach { place -> QuickPlace(stringResource(place.label), selected = place == target) { onTargetChange(place) } }
        }
    }
    val start = PageGutter - PLACE_PADDING
    if (roomy) {
        Row(
            Modifier.fillMaxWidth().padding(start = start, end = PageGutter),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            places()
            ShortcutHints(hints, Alignment.End, Modifier.weight(1f))
        }
    } else {
        Column(Modifier.fillMaxWidth().padding(start = start, end = PageGutter), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            places()
            ShortcutHints(hints, Alignment.Start, Modifier.fillMaxWidth().padding(start = PLACE_PADDING, bottom = 4.dp))
        }
    }
}

/** One of the two places a prompt can go, in words, with a moon before it that is full for the one picked. */
@Composable
private fun QuickPlace(words: String, selected: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    Row(
        Modifier
            .heightIn(min = MinTouchTarget)
            .clip(shape)
            .handCursor()
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = rememberHoverIndication(Theme[colors][textColor], shape),
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = PLACE_PADDING),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PhaseMark(if (selected) 1f else 0f, size = 9.dp, tone = if (selected) PhaseTone.Lit else PhaseTone.Quiet)
        Text(
            words,
            style = Theme[typography][label].copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = Theme[colors][if (selected) textColor else textTertiary],
        )
    }
}

/**
 * A chat the words name: its world, its title, and the day it was last active. The one the arrow keys are on ([picked])
 * stands on a soft pane.
 */
@Composable
private fun QuickMatch(chat: QuickChat, picked: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = QUICK_ROW)
            .background(if (picked) Theme[colors][surface2] else Color.Transparent, shape)
            .clip(shape)
            .handCursor()
            .clickable(interaction, rememberHoverIndication(Theme[colors][textColor], shape), role = Role.Button, onClick = onClick)
            .semantics { selected = picked }
            .padding(horizontal = PageGutter - PageCardSide, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        World(chat.seed, size = 26.dp)
        Text(
            chat.title, style = Theme[typography][body].copy(fontWeight = FontWeight.Medium), color = Theme[colors][textColor],
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        if (chat.at != null) Text(dayHeading(chat.at.toLong()), style = Theme[typography][caption], color = Theme[colors][textMuted], singleLine = true)
    }
}

/** The key at the line's end that sends it: a full moon once there is something to send, a dark one before that. */
@Composable
private fun QuickKey(enabled: Boolean, name: String, onClick: () -> Unit) {
    val ink = Theme[colors][if (enabled) onAccent else textTertiary]
    val high = Theme[colors][accentHigh]
    val mid = Theme[colors][accent]
    val low = Theme[colors][accentLow]
    val dark = Theme[colors][surface3]
    val interaction = remember { MutableInteractionSource() }
    Tooltip(name) {
        Box(
            Modifier
                .size(46.dp)
                .then(if (enabled) Modifier.glow(CircleShape, Shadow(radius = 22.dp, color = Theme[colors][accentGlow])) else Modifier)
                .drawWithCache {
                    val across = size.minDimension
                    val face = Brush.radialGradient(0f to high, 0.55f to mid, 1f to low, center = Offset(across * 0.34f, across * 0.28f), radius = across * 0.86f)
                    onDrawBehind { if (enabled) drawCircle(face) else drawCircle(dark) }
                }
                .clip(CircleShape)
                .handCursor(enabled)
                .clickable(
                    interactionSource = interaction,
                    indication = rememberHoverIndication(ink, ring = if (enabled) ink else mid, shape = CircleShape),
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                .semantics { contentDescription = name },
            contentAlignment = Alignment.Center,
        ) {
            UnstyledIcon(Glyphs.ArrowUp, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
        }
    }
}

internal data class ShortcutHint(val key: String, val label: String)

/** Splits a localized `"Enter to send · Tab to switch · Esc to close"` string into keycap/label pairs. */
internal fun parseShortcutHints(raw: String): List<ShortcutHint> = raw
    .split('·')
    .mapNotNull { part ->
        val trimmed = part.trim()
        if (trimmed.isEmpty()) return@mapNotNull null
        val space = trimmed.indexOf(' ')
        if (space <= 0) {
            ShortcutHint(key = trimmed, label = "")
        } else {
            ShortcutHint(
                key = trimmed.substring(0, space).trimEnd(':'),
                label = trimmed.substring(space + 1).trim(),
            )
        }
    }

/** Each of [hints], a key and what it does, lined up at [align]'s side; a key and its words wrap together. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShortcutHints(hints: List<ShortcutHint>, align: Alignment.Horizontal, modifier: Modifier = Modifier) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp, align),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        hints.forEach { ShortcutKey(it) }
    }
}

/** A key on its cap ([KeyCaps]), and what it does here, quieter beside it. */
@Composable
private fun ShortcutKey(hint: ShortcutHint) {
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        KeyCaps(hint.key)
        if (hint.label.isNotEmpty()) {
            Text(hint.label, style = Theme[typography][caption], color = Theme[colors][textTertiary], singleLine = true)
        }
    }
}

/** Where the quick entry opens on the user's desktop, how wide it is there, and how many chats fit under its line. */
internal data class QuickEntryPlace(val x: Dp, val y: Dp, val width: Dp, val rows: Int)

/**
 * The quick entry's place on [screen], in the screen's own scaled units, which is what dp are on the desktop: across the
 * middle, its line a little above it, where the eye rests. A screen too narrow for its whole width (a small laptop at
 * 200 %) gets a narrower one with a margin at both sides, rather than one with its ends off the screen; a low one gets as
 * many chats under the line as it has the room for.
 */
internal fun quickEntryPlace(screen: Rectangle): QuickEntryPlace {
    val width = minOf(QUICK_ENTRY_WIDTH.value, screen.width - 2 * SCREEN_MARGIN.value)
    val down = screen.height * SCREEN_DOWN
    val under = screen.height - down - QUICK_ENTRY_MIN_HEIGHT.value - SCREEN_MARGIN.value
    return QuickEntryPlace(
        x = (screen.x + (screen.width - width) / 2).dp,
        y = (screen.y + down).dp,
        width = width.dp,
        rows = (under / QUICK_ROW.value).toInt().coerceIn(0, QUICK_MATCHES),
    )
}

private val SCREEN_MARGIN = 16.dp

/** How far down the screen the quick entry's top is: its line is then just above the middle. */
private const val SCREEN_DOWN = 0.375f

/** How tall a chat's row is under the line. */
private val QUICK_ROW = 44.dp

/** What a place's words keep free at both ends, for the mouse's light. */
private val PLACE_PADDING = 8.dp

/** The bounds of the screen the mouse is on, or of the first; null when the system names none. */
private fun screenInUse(): Rectangle? {
    val screens = runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds } }.getOrDefault(emptyList())
    val pointer = runCatching { MouseInfo.getPointerInfo().location }.getOrNull()
    return screens.firstOrNull { pointer != null && it.contains(pointer) } ?: screens.firstOrNull()
}
