package dev.hermeskotlin.ui.bots

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error as markError
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.BOT_SWATCHES
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.bots.BotMeta
import dev.hermeskotlin.core.bots.BotShape
import dev.hermeskotlin.core.bots.botLook
import dev.hermeskotlin.core.bots.cssHex
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.atMost
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.Tooltip
import dev.hermeskotlin.designsystem.components.commitComposingOnEnter
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.CircleAlert
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.label as labelStyle
import dev.hermeskotlin.designsystem.pageTitle
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.title as titleStyle
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.clearOfWindowControls
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageBack
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.PageTitle
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.lunaRowWords
import dev.hermeskotlin.ui.shell.roomyWindow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.resources.stringResource

// What a bot's own page is put together from: who it is at its head, and the parts of the form under it.

/** The widest a bot's page is set; on a larger one it stands in the middle. */
internal val BotPageWidth = 640.dp

/**
 * The head of a bot's page. Its world hangs in the page's corner, cut by the side as the Moon is on Home, and under it stand
 * who the bot is, what it is for, what it is at, and Talk as the one lit key ([onTalk]; null where there is no chat to
 * open). A picture or a face with eyes is shown whole. In a low window Back, the name and a small face share a line.
 */
@Composable
internal fun BotHero(
    /** The bot as the roster has it. */
    now: BotNow,
    /** The same bot in the look, and with the [picture] and [name], that the form has for it. */
    worn: Bot,
    picture: ByteArray?,
    name: String,
    pageWidth: Dp,
    onBack: () -> Unit,
    onTalk: (() -> Unit)?,
    talkReady: Boolean,
) {
    val desktop = LocalDesktopLayout.current
    if (!roomyWindow()) {
        Column(Modifier.widthIn(max = BotPageWidth).fillMaxWidth()) {
            LunaPageHead(name, onBack, large = false, actions = { BotFace(worn, picture, 44.dp, Modifier.padding(end = if (desktop) 8.dp else 14.dp)) })
            BotWords(now, onTalk, talkReady)
        }
        return
    }
    val world = wearsWorld(worn, picture)
    // What a wide page has beside the column its words stand in: room for a larger world, clear of them.
    val margin = (pageWidth - BotPageWidth).coerceAtLeast(0.dp) / 2
    val size = when {
        picture != null -> 112.dp
        !world -> 132.dp
        margin >= 200.dp -> 280.dp
        else -> 200.dp
    }
    val top = when {
        !world -> 12.dp + size + 16.dp
        size * (1f - WORLD_CUT) <= margin + PageGutter - 12.dp -> 72.dp
        // Where the lowest of its limb is, which a line's own leading keeps clear of.
        else -> size - 4.dp
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        if (world) Box(Modifier.matchParentSize().wrapContentSize(Alignment.TopEnd, unbounded = true)) {
            BotFace(worn, picture = null, size, Modifier.offset(x = size * WORLD_CUT, y = 4.dp))
        }
        Column(Modifier.widthIn(max = BotPageWidth).fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().heightIn(min = top)) {
                // The arrow's own air inside its target is what the margin leaves out, as in every page's head.
                Box(Modifier.clearOfWindowControls().padding(start = PageGutter - if (desktop) 14.dp else 20.dp, top = 4.dp)) { PageBack(onBack) }
                if (!world) LargeBotFace(worn, picture, size, Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = PageGutter))
            }
            PageTitle(name, Theme[typography][pageTitle], maxLines = 3, Modifier.padding(start = PageGutter, end = PageGutter, bottom = 6.dp))
            BotWords(now, onTalk, talkReady)
        }
    }
}

/** How much of its world the page's side cuts off. */
private const val WORLD_CUT = 0.31f

/** Under a bot's name: its handle, what it is for, what it is at, and the way into its chat. */
@Composable
private fun BotWords(now: BotNow, onTalk: (() -> Unit)?, talkReady: Boolean) {
    val bot = now.bot
    Column(Modifier.fillMaxWidth().padding(horizontal = PageGutter)) {
        Text("@${bot.name}", style = Theme[typography][code], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
        bot.description?.trim()?.takeIf { it.isNotEmpty() }?.let {
            // The whole of it is in the form.
            Text(it, style = Theme[typography][body], color = Theme[colors][textSecondary], maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
        }
        BotStateLine(now, botState(now) ?: stringResource(Res.string.moon_people_resting_section), Modifier.padding(top = 12.dp))
        if (onTalk != null) Button(
            stringResource(Res.string.moon_people_talk, bot.label),
            onClick = onTalk,
            modifier = Modifier.padding(top = 20.dp).then(if (LocalDesktopLayout.current) Modifier else Modifier.fillMaxWidth()),
            size = ButtonSize.Large,
            enabled = talkReady,
        )
    }
}

/** A name typed in the page's serif with the face of whom it names at the line's end; a tap on that is [onFace], said as [faceLabel]. */
@Composable
internal fun NameRow(
    state: TextFieldState,
    label: String,
    placeholder: String,
    worn: Bot,
    picture: ByteArray?,
    faceLabel: String,
    onFace: () -> Unit,
    note: String? = null,
    error: String? = null,
    autofocus: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = LunaRowInset, end = LunaRowInset - (FACE_KEY - NAMED_FACE) / 2, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlainField(state, label, Modifier.weight(1f), placeholder, note, error, serif = true, singleLine = true, autofocus = autofocus)
        FaceKey(worn, picture, faceLabel, onFace)
    }
}

/** A bot's face as a key, which gives it the next look it can have. */
@Composable
private fun FaceKey(worn: Bot, picture: ByteArray?, label: String, onClick: () -> Unit) {
    val motion = lunaMotionAllowed()
    Tooltip(label) {
        Box(
            Modifier
                .size(FACE_KEY)
                .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                .handCursor()
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Crossfade(worn to picture, animationSpec = if (motion) tween(TURN_MILLIS) else snap(), label = "look") { (bot, shown) ->
                BotFace(bot, shown, NAMED_FACE)
            }
        }
    }
}

private val FACE_KEY = 64.dp
private val NAMED_FACE = 56.dp
private const val TURN_MILLIS = 260

/**
 * A field with nothing round it, for a pane whose hairlines already part one thing from the next: its [label] small over
 * the words themselves, which stand on the pane's margin as every other line does. The label is also what a screen reader
 * calls it, and touching it is touching the field.
 */
@Composable
internal fun PlainField(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    note: String? = null,
    error: String? = null,
    serif: Boolean = false,
    singleLine: Boolean = false,
    /** Grows up to this many lines when not [singleLine], then scrolls. */
    maxLines: Int = Int.MAX_VALUE,
    enabled: Boolean = true,
    /** What it holds is still on its way. */
    reading: Boolean = false,
    autofocus: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val focus = remember { FocusRequester() }
    if (autofocus) LaunchedEffect(Unit) { focus.requestFocus() }
    val style = if (serif) Theme[typography][titleStyle].atMost(38.dp) else Theme[typography][body]
    Column(modifier.fillMaxWidth()) {
        BasicTextField(
            state = state,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .then(if (singleLine) Modifier else Modifier.commitComposingOnEnter(state))
                .semantics {
                    contentDescription = label
                    if (error != null) markError(error)
                },
            enabled = enabled,
            textStyle = style.copy(color = Theme[colors][if (enabled) text else textTertiary]),
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            interactionSource = interactions,
            cursorBrush = SolidColor(Theme[colors][accent]),
            lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(maxHeightInLines = maxLines),
            decorator = { field ->
                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FieldName(label, lit = focused, Modifier.clearAndSetSemantics {})
                    Box {
                        if (reading) {
                            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Skeleton(Modifier.fillMaxWidth(0.88f).height(12.dp), CircleShape)
                                Skeleton(Modifier.fillMaxWidth(0.52f).height(12.dp), CircleShape)
                            }
                        } else if (placeholder != null && state.text.isEmpty()) {
                            Text(placeholder, style = style, color = Theme[colors][textTertiary], maxLines = if (singleLine) 1 else 3, overflow = TextOverflow.Ellipsis)
                        }
                        field()
                    }
                }
            },
        )
        if (error != null) FieldNote(error, wrong = true) else if (note != null) FieldNote(note, wrong = false)
    }
}

/** What a field or a folded part is, over what it holds. */
@Composable
internal fun FieldName(words: String, lit: Boolean, modifier: Modifier = Modifier) {
    Text(words, style = Theme[typography][labelStyle], color = Theme[colors][if (lit) text else textSecondary], modifier = modifier)
}

/** Under a field: what to know about it, or what is [wrong] with it, which an alert says as well as the colour. */
@Composable
internal fun FieldNote(words: String, wrong: Boolean, modifier: Modifier = Modifier) {
    val ink = Theme[colors][if (wrong) danger else textTertiary]
    Row(modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (wrong) UnstyledIcon(Glyphs.CircleAlert, contentDescription = null, tint = ink, modifier = Modifier.padding(top = 3.dp).size(14.dp))
        Text(words, style = Theme[typography][bodySmall], color = ink, modifier = Modifier.weight(1f))
    }
}

/** A part of the form that is folded away: its name, and in [words] what it is set to. A tap puts its field in its place. */
@Composable
internal fun FoldedRow(name: String, words: String, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .handCursor()
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = LunaRowInset, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FieldName(name, lit = false)
            Text(words, style = Theme[typography][body], color = Theme[colors][textSecondary], maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        UnstyledIcon(Glyphs.ChevronDown, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(13.dp))
    }
}

/**
 * What a bot can wear, side by side: the world its name gives it, as long as it has one to go back to ([hasWorld]), and the
 * faces with eyes in their shapes; under them the colours. A picture covers them all ([covered]): then none is picked.
 */
@Composable
internal fun LookPicker(worn: Bot, shape: BotShape?, color: Int?, hasWorld: Boolean, covered: Boolean, onShape: (BotShape?) -> Unit, onColor: (Int) -> Unit) {
    val desktop = LocalDesktopLayout.current
    val gap = if (desktop) 6.dp else 4.dp
    val target = MinTouchTarget
    val picked = if (worn.meta.custom) shape ?: remember(worn) { botLook(worn).shape } else null
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = maxWidth
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TileRows(listOfNotNull<Look>(Look.World.takeIf { hasWorld }) + BotShape.entries.map { Look.Face(it) }, columnsIn(width, target, gap, 8, 4), gap, if (desktop) 48.dp else 60.dp) { look, tile ->
                when (look) {
                    Look.World -> LookTile(
                        selected = !covered && picked == null,
                        label = stringResource(if (worn.isHermes) Res.string.moon_people_look_moon else Res.string.moon_people_look_world),
                        onClick = { onShape(null) },
                        modifier = tile,
                    ) { BotFace(remember(worn.name) { botWearing(worn, null, null) }, picture = null, if (desktop) 28.dp else 34.dp) }
                    is Look.Face -> LookTile(selected = !covered && picked == look.shape, label = shapeName(look.shape), onClick = { onShape(look.shape) }, modifier = tile) {
                        BotAvatar(remember(worn.name, look, color) { botWearing(worn, look.shape, color) }, picture = null, size = if (desktop) 26.dp else 30.dp)
                    }
                }
            }
            TileRows(BOT_SWATCHES, columnsIn(width, target, gap, 12, 6, 4), gap, target) { swatch, tile ->
                LookTile(selected = !covered && color == swatch, label = cssHex(swatch), onClick = { onColor(swatch) }, modifier = tile) {
                    Box(Modifier.size(22.dp).background(Color(0xFF000000 or swatch.toLong()), CircleShape))
                }
            }
        }
    }
}

/** One face to pick: the world of the bot's name, or one with eyes in a shape. */
private sealed interface Look {
    data object World : Look

    data class Face(val shape: BotShape) : Look
}

/** The most of [counts], largest first, that fit side by side in [width] with each at least [least] wide. */
private fun columnsIn(width: Dp, least: Dp, gap: Dp, vararg counts: Int): Int =
    counts.firstOrNull { width >= least * it + gap * (it - 1) } ?: counts.last()

/** [items] as tiles of one size in rows of [columns]: one is picked out of all of them. */
@Composable
private fun <T> TileRows(items: List<T>, columns: Int, gap: Dp, height: Dp, tile: @Composable (item: T, modifier: Modifier) -> Unit) {
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(gap)) {
        items.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { tile(it, Modifier.weight(1f).height(height)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** A face or a colour to pick, with nothing behind it until it is the one. */
@Composable
private fun LookTile(selected: Boolean, label: String, onClick: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    // Its name, for a pointer that rests on it.
    Tooltip(label, modifier) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(shape)
                .background(if (selected) Theme[colors][surface3] else Color.Transparent, shape)
                .handCursor()
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}

/** A face's shape, as its tooltip names it. */
@Composable
private fun shapeName(shape: BotShape): String = stringResource(
    when (shape) {
        BotShape.Circle -> Res.string.bots_shape_circle
        BotShape.Squircle -> Res.string.bots_shape_squircle
        BotShape.Pill -> Res.string.bots_shape_pill
        BotShape.Triangle -> Res.string.bots_shape_triangle
        BotShape.Hexagon -> Res.string.bots_shape_hexagon
        BotShape.Cloud -> Res.string.bots_shape_cloud
        BotShape.Drop -> Res.string.bots_shape_drop
    },
)

/** What ends a bot's page: deleting it, in the danger's colour and where every other row that opens something stands. */
@Composable
internal fun DeleteRow(words: String, onClick: () -> Unit) {
    val ink = Theme[colors][danger]
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (LocalDesktopLayout.current) 52.dp else 62.dp)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = LunaRowInset, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(LunaMarkColumn), contentAlignment = Alignment.Center) { UnstyledIcon(Glyphs.Trash2, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp)) }
        Text(words, style = lunaRowWords, color = ink)
    }
}

/** [bot] in this [shape] and [color]; with neither, and nothing else that makes its look its [own], the world its name gives it. */
internal fun botWearing(bot: Bot, shape: BotShape?, color: Int?, own: Boolean = shape != null || color != null): Bot = Bot(
    name = bot.name,
    isDefault = bot.isDefault,
    uiMeta = JsonObject(
        mapOf(
            BotMeta.KEY to JsonObject(
                buildMap {
                    shape?.let { put("shape", JsonPrimitive(it.name.lowercase())) }
                    color?.let { put("color", JsonPrimitive(cssHex(it))) }
                    put("custom", JsonPrimitive(own))
                },
            ),
        ),
    ),
)

/**
 * The look after this one, as a tap on a bot's face turns through them: from the world its name gives it through the shapes
 * and round to that world again, or to the first shape for a bot that has none to go back to.
 */
internal fun nextShape(shape: BotShape?, hasWorld: Boolean): BotShape? {
    val next = if (shape == null) BotShape.entries.first() else BotShape.entries.getOrNull(shape.ordinal + 1)
    return next ?: if (hasWorld) null else BotShape.entries.first()
}

/** What a persona says first, on a line or two: without its headings, and without Markdown's marks. */
internal fun personaGist(soul: String): String {
    val lines = soul.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
    return lines.filterNot { it.startsWith("#") }.ifEmpty { lines }
        .joinToString(" ") { line -> line.trimStart('#', '>', '-', '*', ' ').replace("**", "").replace("`", "") }
        .take(GIST_LENGTH)
}

/** More than two lines of a wide page hold. */
private const val GIST_LENGTH = 240
