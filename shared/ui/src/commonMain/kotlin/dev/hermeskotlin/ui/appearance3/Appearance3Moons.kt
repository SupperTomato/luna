package dev.hermeskotlin.ui.appearance3

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.ThemeMode
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentGlow
import dev.hermeskotlin.designsystem.accentHex
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MoonPhase
import dev.hermeskotlin.designsystem.components.RealMoon
import dev.hermeskotlin.designsystem.components.Tooltip
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.glow
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.heading as headingType
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.parseAccentHex
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.SYSTEM_ACCENT_SETTING
import dev.hermeskotlin.ui.appAccentPalette
import dev.hermeskotlin.ui.chat.ChatWallpaper
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.platformSystemAccent
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.CustomAccentDialog
import dev.hermeskotlin.ui.settings.LocalLunaSettingsRecorder
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.groupNameStyle
import dev.hermeskotlin.ui.settings.lunaLightName
import dev.hermeskotlin.ui.settings.settingShown
import dev.hermeskotlin.ui.settings.themeModeLabel
import org.jetbrains.compose.resources.stringResource

/*
 * The head of the Appearance page, where a look is picked by eye rather than by name: a piece of a conversation that
 * takes every change at once, the time of day as three moons, and the light as a row of moons in their colours.
 */

/**
 * A prompt and its reply on a pane, set as a chat sets them, so that what is picked under it is seen on words: the time of
 * day, the light on the link, the typeface, the text size and the picture behind a chat ([wallpaper]).
 */
@Composable
internal fun LookSample(settings: AppSettings, wallpaper: ImageBitmap?) {
    // It is no setting: the search has nothing to find in it.
    if (LocalLunaSettingsRecorder.current != null) return
    val link = stringResource(Res.string.moon_settings_sample_link)
    val reply = stringResource(Res.string.moon_settings_sample_reply, link)
    val ink = Theme[colors][accentText]
    val words = remember(reply, link, ink) {
        buildAnnotatedString {
            append(reply)
            val at = reply.indexOf(link)
            if (at >= 0) addStyle(SpanStyle(color = ink, textDecoration = TextDecoration.Underline), at, at + link.length)
        }
    }
    Box(Modifier.fillMaxWidth().glass(RoundedCornerShape(Theme[radii][radiusLarge])).semantics(mergeDescendants = true) {}) {
        // Reading mode shows no picture in a chat, so none here.
        if (wallpaper != null && !settings.readingMode) ChatWallpaper(wallpaper, settings.wallpaperStrength, Modifier.matchParentSize())
        Column(Modifier.padding(horizontal = LunaRowInset, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(Res.string.moon_settings_sample_prompt), style = Theme[typography][headingType], color = Theme[colors][textColor])
            Text(words, style = Theme[typography][body], color = Theme[colors][textColor])
        }
    }
}

/** The three times of day in the order of their light: night, whatever the sun says, and day. */
private val LookTimes = listOf(ThemeMode.Dark, ThemeMode.System, ThemeMode.Light)

/** What a theme mode is called on the Appearance page and where Settings says how it is set. */
@Composable
internal fun lookTimeName(mode: ThemeMode): String = stringResource(
    when (mode) {
        ThemeMode.Dark -> Res.string.moon_settings_night
        ThemeMode.System -> Res.string.moon_settings_with_sun
        ThemeMode.Light -> Res.string.moon_settings_day
    },
)

/** The Moon that stands for a time of day: a thin one at night, a half one with the sun, a full one by day. */
private fun lookTimePhase(mode: ThemeMode): MoonPhase = when (mode) {
    ThemeMode.Dark -> ThinMoon
    ThemeMode.System -> HalfMoon
    ThemeMode.Light -> MoonPhase.Full
}

private val ThinMoon = MoonPhase.ofAge(1.85)
private val HalfMoon = MoonPhase.ofAge(7.38)

/** Night, with the sun or day, as three moons side by side. With the sun, a line says whose day and night it follows. */
@Composable
internal fun LookTimeOfDay(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val names = LookTimes.map { lookTimeName(it) }
    val follows = stringResource(if (isDesktop) Res.string.moon_settings_with_sun_computer else Res.string.moon_settings_with_sun_phone)
    // Found by the plain words too: who wants the dark theme types "dark".
    val plain = LookTimes.map { themeModeLabel(it) }.joinToString()
    if (!settingShown(stringResource(Res.string.settings_theme), names.joinToString(), plain, follows)) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            LookTimes.forEachIndexed { i, mode ->
                val picked = mode == selected
                val presses = remember { MutableInteractionSource() }
                Column(
                    Modifier
                        .weight(1f)
                        .handCursor()
                        .selectable(selected = picked, interactionSource = presses, indication = null, role = Role.RadioButton, onClick = { onSelect(mode) })
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LitMoon(picked, TIME_MOON, presses, halo = 30.dp) { RealMoon(TIME_MOON, phase = lookTimePhase(mode)) }
                    Text(
                        names[i],
                        style = Theme[typography][bodySmall].copy(fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Medium),
                        color = Theme[colors][if (picked) textColor else textSecondary],
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        if (selected == ThemeMode.System) {
            Text(
                follows,
                style = Theme[typography][bodySmall],
                color = Theme[colors][textTertiary],
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = LunaRowInset),
            )
        }
    }
}

/** One light to pick: its [name], its colour on the Moon (none yet for a colour of one's own), and what picking it does. */
private class Light(val name: String, val tint: Color?, val picked: Boolean, val onPick: () -> Unit)

/**
 * The light Luna is drawn in, each a full moon in its colour: Luna's own first, then the plain ones, the system's where it
 * gives one, and the user's own last, which opens the picker. The one in use is named over them, in the place of a part's name.
 */
@Composable
internal fun LookLights(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val stored = settings.accent
    val system = platformSystemAccent()
    val own = remember(stored) { parseAccentHex(stored) }
    val follows = stored == SYSTEM_ACCENT_SETTING
    val preset = if (own != null || follows) null else AccentPalette.named(stored)
    var picking by remember { mutableStateOf(false) }
    // Olympus is an older gold that reads as the harvest moon listed twice: it's shown only to who has it picked.
    val presets = AccentPalette.all.filter { it != AccentPalette.Olympus || it == preset }
    val names = presets.map { lunaLightName(it) }
    val title = stringResource(Res.string.settings_accent)
    val systemName = stringResource(Res.string.moon_settings_light_system)
    val ownName = stringResource(Res.string.port_accent_custom)
    val shown = settingShown(title, stringResource(Res.string.settings_accent_detail), names.joinToString())
    // A system that has no colour to give offers none, unless it was picked where there was one.
    val offered = system != null || follows
    if (offered) settingShown(stringResource(Res.string.port_accent_system), stringResource(Res.string.port_accent_system_detail))
    settingShown(ownName, stringResource(Res.string.port_accent_custom_detail))
    if (!shown) return

    val systemTint = remember(system) { appAccentPalette(SYSTEM_ACCENT_SETTING, system).dark.accent }
    val lights = buildList {
        presets.forEachIndexed { i, palette ->
            add(Light(names[i], palette.dark.accent, palette == preset) { onUpdate { it.copy(accent = palette.name) } })
        }
        if (offered) add(Light(systemName, systemTint, follows) { onUpdate { it.copy(accent = SYSTEM_ACCENT_SETTING) } })
        add(Light(ownName, own, own != null) { picking = true })
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val name = lunaLightName(stored)
        val spoken = stringResource(Res.string.moon_settings_look, title, name)
        Text(
            name,
            style = groupNameStyle,
            color = Theme[colors][textSecondary],
            modifier = Modifier.padding(horizontal = LunaRowInset).semantics {
                heading()
                contentDescription = spoken
            },
        )
        // A moon is a little smaller than its target: the first and the last stand on the page's margins all the same.
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = LunaRowInset - (LIGHT_TARGET - LIGHT_MOON) / 2)) {
            val across = lightsAcross(maxWidth)
            Column(Modifier.widthIn(max = LIGHT_TARGET * MOST_ACROSS * 1.2f).selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (row in lights.chunked(across)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        for (light in row) LightChoice(light)
                        // The last row keeps to the columns of the ones above it.
                        repeat(across - row.size) { Spacer(Modifier.size(LIGHT_TARGET)) }
                    }
                }
            }
        }
    }
    CustomAccentDialog(
        visible = picking,
        initial = own ?: system ?: AccentPalette.named(stored).light.accent,
        onDismiss = { picking = false },
        onPick = { color ->
            picking = false
            onUpdate { it.copy(accent = accentHex(color)) }
        },
    )
}

@Composable
private fun LightChoice(light: Light) {
    val presses = remember { MutableInteractionSource() }
    // The colour's name, for a pointer that rests on it as for a screen reader.
    Tooltip(light.name) {
        Box(
            Modifier
                .size(LIGHT_TARGET)
                .handCursor()
                .selectable(selected = light.picked, interactionSource = presses, indication = null, role = Role.RadioButton, onClick = light.onPick)
                .semantics { contentDescription = light.name },
            contentAlignment = Alignment.Center,
        ) {
            LitMoon(light.picked, LIGHT_MOON, presses, halo = 14.dp) {
                if (light.tint != null) {
                    TintedMoon(LIGHT_MOON, light.tint)
                } else {
                    RealMoon(LIGHT_MOON, phase = ThinMoon)
                    UnstyledIcon(Glyphs.Plus, contentDescription = null, tint = Theme[colors][textColor], modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/** How many moons go side by side in [room], up to the seven a phone has room for. */
internal fun lightsAcross(room: Dp): Int = (room / LIGHT_TARGET).toInt().coerceIn(1, MOST_ACROSS)

/** A look to pick by eye: its [name], the [ground] it's drawn on and the [light] on that. */
internal class Sky(val name: String, val ground: Color, val light: Color, val picked: Boolean, val onPick: () -> Unit)

/**
 * Looks side by side, each a piece of its own sky with the Moon in its light, so that one is picked by what it looks like.
 * Their names stand whole under them: as many go in a row as leave each its room.
 */
@Composable
internal fun SkyChoices(skies: List<Sky>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val across = skiesAcross(maxWidth, LocalDensity.current.fontScale)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            for (row in skies.chunked(across)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SKY_GAP)) {
                    for (sky in row) SkyChoice(sky, Modifier.weight(1f))
                    repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** How many [SkyChoices] go side by side in [room] with their names at [fontScale]: four at most, two at least. */
internal fun skiesAcross(room: Dp, fontScale: Float): Int =
    ((room + SKY_GAP) / (SKY_NAME * fontScale.coerceAtLeast(1f) + SKY_GAP)).toInt().coerceIn(2, 4)

@Composable
private fun SkyChoice(sky: Sky, modifier: Modifier) {
    val presses = remember { MutableInteractionSource() }
    val corner = Theme[radii][radiusMedium]
    Column(
        modifier
            .handCursor()
            .selectable(selected = sky.picked, interactionSource = presses, indication = null, role = Role.RadioButton, onClick = sky.onPick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(68.dp)
                .pickedRing(sky.picked, corner)
                .clip(RoundedCornerShape(corner))
                .background(sky.ground)
                .indication(presses, LocalIndication.current),
            contentAlignment = Alignment.Center,
        ) { TintedMoon(26.dp, sky.light) }
        Text(
            sky.name,
            style = Theme[typography][bodySmall].copy(fontWeight = if (sky.picked) FontWeight.SemiBold else FontWeight.Medium),
            color = Theme[colors][if (sky.picked) textColor else textSecondary],
            textAlign = TextAlign.Center,
        )
    }
}

/** The page's light round the [picked] one of several: a ring parallel to its own [corner]s, with a little of the page between them. */
@Composable
internal fun Modifier.pickedRing(picked: Boolean, corner: Dp): Modifier {
    if (!picked) return this
    val light = Theme[colors][accent]
    return drawBehind {
        val out = (RING_GAP + RING / 2).toPx()
        drawRoundRect(
            light,
            topLeft = Offset(-out, -out),
            size = Size(size.width + out * 2, size.height + out * 2),
            cornerRadius = CornerRadius(corner.toPx() + out),
            style = Stroke(RING.toPx()),
        )
    }
}

/** [moon], [size] across, with a ring of the page's light round it while it's the [picked] one. A press shows on its face alone. */
@Composable
private fun LitMoon(picked: Boolean, size: Dp, presses: InteractionSource, halo: Dp, moon: @Composable () -> Unit) {
    val light = Theme[colors][accent]
    val around = if (picked) Modifier.glow(CircleShape, Shadow(radius = halo, color = Theme[colors][accentGlow])) else Modifier
    Box(
        Modifier.size(size).then(around).drawBehind {
            if (picked) drawCircle(light, radius = this.size.minDimension / 2 + (RING_GAP + RING / 2).toPx(), style = Stroke(RING.toPx()))
        },
        contentAlignment = Alignment.Center,
    ) {
        moon()
        Box(Modifier.matchParentSize().clip(CircleShape).indication(presses, LocalIndication.current))
    }
}

/** The Moon in [tint]'s light: its picture multiplied by the colour, so that its seas and craters stay what they are. */
@Composable
internal fun TintedMoon(size: Dp, tint: Color, modifier: Modifier = Modifier, phase: MoonPhase = MoonPhase.Full) {
    // By day the Moon has a soft shadow a little past its edge: the layer the colour is laid on has room for it.
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .requiredSize(size * 1.34f)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(tint, blendMode = BlendMode.Modulate)
                },
            contentAlignment = Alignment.Center,
        ) { RealMoon(size, phase = phase) }
    }
}

private val TIME_MOON = 84.dp
private val LIGHT_MOON = 44.dp

/** What a finger or a pointer hits of a light. */
private val LIGHT_TARGET = 48.dp

/** The air between two skies, and what the longest of their names needs. */
private val SKY_GAP = 10.dp
private val SKY_NAME = 94.dp

/** The ring round the picked moon, and the dark between the two. */
private val RING = 1.5.dp
private val RING_GAP = 2.dp

private const val MOST_ACROSS = 7
