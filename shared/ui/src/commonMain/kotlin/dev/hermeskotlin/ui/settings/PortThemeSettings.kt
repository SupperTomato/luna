package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.settings.AppMarkStore
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.DarkStyle
import dev.hermeskotlin.designsystem.accentHex
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Image
import dev.hermeskotlin.designsystem.label as labelType
import dev.hermeskotlin.designsystem.parseAccentHex
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppMarkPicture
import dev.hermeskotlin.ui.LocalAppMarkStore
import dev.hermeskotlin.ui.admin.LunaHermesActions
import dev.hermeskotlin.ui.appAccentPalette
import dev.hermeskotlin.ui.appearance3.Sky
import dev.hermeskotlin.ui.appearance3.SkyChoices
import dev.hermeskotlin.ui.appearance3.TintedMoon
import dev.hermeskotlin.ui.bots.DialogBody
import dev.hermeskotlin.ui.bots.rememberBotPhotoPicker
import dev.hermeskotlin.ui.chat.AppMark
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.platformSystemAccent
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.common_cancel
import dev.hermeskotlin.ui.resources.common_change
import dev.hermeskotlin.ui.resources.common_choose_photo
import dev.hermeskotlin.ui.resources.common_remove
import dev.hermeskotlin.ui.resources.luna_style_moonlight
import dev.hermeskotlin.ui.resources.moon_settings_mark_detail
import dev.hermeskotlin.ui.resources.port_accent_brightness
import dev.hermeskotlin.ui.resources.port_accent_custom_apply
import dev.hermeskotlin.ui.resources.port_accent_custom_title
import dev.hermeskotlin.ui.resources.port_accent_hex
import dev.hermeskotlin.ui.resources.port_accent_hue
import dev.hermeskotlin.ui.resources.port_accent_saturation
import dev.hermeskotlin.ui.resources.port_app_mark
import dev.hermeskotlin.ui.resources.port_cover_compact
import dev.hermeskotlin.ui.resources.port_cover_compact_detail
import dev.hermeskotlin.ui.resources.port_dark_style
import dev.hermeskotlin.ui.resources.port_dark_style_detail
import dev.hermeskotlin.ui.resources.port_dark_style_graphite
import dev.hermeskotlin.ui.resources.port_reading_mode
import dev.hermeskotlin.ui.resources.port_reading_mode_detail
import kotlin.math.abs
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/** The style of the dark: every finish as a piece of its own sky, in the light it has there. */
@Composable
internal fun PortDarkStyleRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val system = platformSystemAccent()
    val light = remember(settings.accent, system) { appAccentPalette(settings.accent, system) }
    val selected = DarkStyle.of(settings.darkStyle)
    val names = DarkStyle.entries.map { darkStyleName(it) }
    Field(stringResource(Res.string.port_dark_style), detail = stringResource(Res.string.port_dark_style_detail)) {
        SkyChoices(
            DarkStyle.entries.mapIndexed { i, style ->
                Sky(names[i], style.ground, style.accentFor(light), style == selected) { onUpdate { it.copy(darkStyle = style.key) } }
            },
        )
    }
}

/** What a dark style is called: the two that are plain words in the app's language, the others by names of their own. */
@Composable
internal fun darkStyleName(style: DarkStyle): String = when (style) {
    DarkStyle.Moonlight -> stringResource(Res.string.luna_style_moonlight)
    DarkStyle.Graphite -> stringResource(Res.string.port_dark_style_graphite)
    else -> style.name
}

/** Whether a flip phone's outer screen draws everything a little smaller; nothing on the desktop. */
@Composable
internal fun PortCoverScreenRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (isDesktop) return
    SwitchRow(
        title = stringResource(Res.string.port_cover_compact),
        detail = stringResource(Res.string.port_cover_compact_detail),
        checked = settings.compactCoverScreen,
        onCheckedChange = { on -> onUpdate { it.copy(compactCoverScreen = on) } },
    )
}

/** Picks any light by hue, saturation and brightness, or by its `#RRGGBB`, with the Moon standing in it all the while. */
@Composable
internal fun CustomAccentDialog(visible: Boolean, initial: Color, onDismiss: () -> Unit, onPick: (Color) -> Unit) {
    val pick = remember(visible, initial) { ColourPick(initial) }
    Dialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.port_accent_custom_title),
        actions = {
            LunaHermesActions(alignment = Alignment.End) {
                Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.port_accent_custom_apply), onClick = { onPick(pick.colour) })
            }
        },
    ) {
        DialogBody(spacing = 10.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                TintedMoon(72.dp, pick.colour)
                TextField(state = pick.hex, modifier = Modifier.weight(1f), label = stringResource(Res.string.port_accent_hex))
            }
            ColourSliders(pick)
        }
    }
}

/** A colour on its way to being picked, by [ColourSliders] or by the `#RRGGBB` typed into [hex]. */
internal class ColourPick(initial: Color) {
    private val start = colorToHsv(initial)
    var hue by mutableFloatStateOf(start[0])
    var saturation by mutableFloatStateOf(start[1])
    var brightness by mutableFloatStateOf(start[2])
    val hex = TextFieldState(accentHex(initial))

    val colour: Color get() = Color.hsv(hue, saturation, brightness)

    fun moveTo(to: Color) {
        val hsv = colorToHsv(to)
        hue = hsv[0]
        saturation = hsv[1]
        brightness = hsv[2]
    }
}

/** The hue, the saturation and the brightness of [pick], a track each. Its hex follows them, and a whole hex typed in moves them. */
@Composable
internal fun ColourSliders(pick: ColourPick) {
    val color = pick.colour
    LaunchedEffect(pick, color) {
        val typed = parseAccentHex(pick.hex.text.toString())
        if (typed == null || !sameAccentColor(typed, color)) pick.hex.setTextAndPlaceCursorAtEnd(accentHex(color))
    }
    LaunchedEffect(pick) {
        snapshotFlow { pick.hex.text.toString() }.collect { typed ->
            val parsed = parseAccentHex(typed) ?: return@collect
            if (!sameAccentColor(parsed, pick.colour)) pick.moveTo(parsed)
        }
    }
    val hues = remember { List(7) { Color.hsv(it * 60f % 360f, 1f, 1f) } }
    ColourSlider(stringResource(Res.string.port_accent_hue), pick.hue / 360f, hues, Color.hsv(pick.hue, 1f, 1f)) {
        pick.hue = (it * 360f).coerceIn(0f, 359.9f)
    }
    ColourSlider(
        stringResource(Res.string.port_accent_saturation), pick.saturation,
        listOf(Color.hsv(pick.hue, 0f, pick.brightness), Color.hsv(pick.hue, 1f, pick.brightness)), color,
    ) { pick.saturation = it }
    ColourSlider(
        stringResource(Res.string.port_accent_brightness), pick.brightness,
        listOf(Color.Black, Color.hsv(pick.hue, pick.saturation, 1f)), color,
    ) { pick.brightness = it }
}

/**
 * A labelled track that runs through [tints], with a knob at [value] (0..1) in the colour it stands for ([tint]); tap or
 * drag to move it; screen readers adjust it.
 */
@Composable
private fun ColourSlider(label: String, value: Float, tints: List<Color>, tint: Color, onChange: (Float) -> Unit) {
    val ring = Theme[colors][textColor]
    val change by rememberUpdatedState(onChange)
    Column {
        // The track says the label too: heard once is enough.
        Text(label, style = Theme[typography][labelType], color = Theme[colors][textSecondary], modifier = Modifier.clearAndSetSemantics { })
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(MinTouchTarget)
                .semantics {
                    contentDescription = label
                    progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f, steps = 99)
                    setProgress { target -> change(target.coerceIn(0f, 1f)); true }
                }
                .pointerInput(Unit) { detectTapGestures { change(shareAt(it.x, size.width.toFloat(), KNOB.toPx() / 2)) } }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { moved, _ -> change(shareAt(moved.position.x, size.width.toFloat(), KNOB.toPx() / 2)) }
                },
        ) {
            val inset = KNOB.toPx() / 2
            val track = 10.dp.toPx()
            drawRoundRect(
                Brush.horizontalGradient(tints, startX = inset, endX = size.width - inset),
                topLeft = Offset(0f, (size.height - track) / 2),
                size = Size(size.width, track),
                cornerRadius = CornerRadius(track / 2),
            )
            val at = Offset(inset + value.coerceIn(0f, 1f) * (size.width - inset * 2), size.height / 2)
            drawCircle(ring, radius = inset, center = at)
            drawCircle(tint, radius = inset - 2.5.dp.toPx(), center = at)
        }
    }
}

/** Across a [ColourSlider]'s knob. */
private val KNOB = 26.dp

/** How far along a track of this [width] a finger at [x] is, 0 to 1; the knob's centre stays [inset] in from either end. */
private fun shareAt(x: Float, width: Float, inset: Float): Float = ((x - inset) / (width - inset * 2).coerceAtLeast(1f)).coerceIn(0f, 1f)

/** `[hue 0..360, saturation 0..1, value 0..1]` of [color]. */
internal fun colorToHsv(color: Color): FloatArray {
    val r = color.red
    val g = color.green
    val b = color.blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val hue = when {
        delta == 0f -> 0f
        max == r -> 60f * (((g - b) / delta) % 6f)
        max == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }
    val saturation = if (max == 0f) 0f else delta / max
    return floatArrayOf(hue, saturation, max)
}

/** Whether two colours are the same to the eight bits a hex keeps. */
internal fun sameAccentColor(a: Color, b: Color): Boolean =
    listOf(a.red - b.red, a.green - b.green, a.blue - b.blue).all { abs(it * 255).roundToInt() == 0 }

/** The mark on an empty chat: Luna's own, or a square picture of the user's, kept on this device. Nothing where it can't be kept. */
@Composable
internal fun PortAppMarkRow() {
    val store: AppMarkStore = LocalAppMarkStore.current ?: return
    val picture = store.picture.collectAsStateWithLifecycle().value?.image
    var error by remember { mutableStateOf<String?>(null) }
    val pick = rememberBotPhotoPicker(onPicked = { error = null; store.set(it) }, onError = { error = it })
    Field(stringResource(Res.string.port_app_mark), detail = stringResource(Res.string.moon_settings_mark_detail)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(LocalAppMarkPicture provides picture) { AppMark(46.dp, glow = false) }
            Button(
                stringResource(if (picture != null) Res.string.common_change else Res.string.common_choose_photo),
                onClick = pick,
                variant = ButtonVariant.Secondary,
                leadingIcon = Glyphs.Image,
            )
            if (picture != null) Button(stringResource(Res.string.common_remove), onClick = store::clear, variant = ButtonVariant.Ghost)
        }
        error?.let { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][danger]) }
    }
}

/** Whether chats are set plainly, to be read: the first row of its pane, with the rule under it. */
@Composable
internal fun PortReadingModeRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    SwitchRow(
        title = stringResource(Res.string.port_reading_mode),
        detail = stringResource(Res.string.port_reading_mode_detail),
        checked = settings.readingMode,
        onCheckedChange = { on -> onUpdate { it.copy(readingMode = on) } },
    )
    Divider()
}
