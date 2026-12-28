package dev.hermeskotlin.ui.appearance3

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.appearance3.Appearance3Tokens
import dev.hermeskotlin.core.appearance3.appearance3Contrast
import dev.hermeskotlin.core.appearance3.appearance3DesktopThemePalette
import dev.hermeskotlin.core.appearance3.appearance3DesktopThemes
import dev.hermeskotlin.core.appearance3.appearance3Hex
import dev.hermeskotlin.core.appearance3.appearance3ParseHex
import dev.hermeskotlin.core.appearance3.appearance3ParsePalette
import dev.hermeskotlin.core.appearance3.appearance3ThemeLook
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.Appearance3SavedTheme
import dev.hermeskotlin.core.settings.ThemeMode
import dev.hermeskotlin.core.settings.appearance3Snapshot
import dev.hermeskotlin.core.settings.withAppearance3Theme
import dev.hermeskotlin.designsystem.DarkStyle
import dev.hermeskotlin.designsystem.LocalAccentPalette
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.DropdownMenu
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MenuAction
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.SegmentedControl
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.hermesBaseColors
import dev.hermeskotlin.designsystem.icons.Ellipsis
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.designsystem.icons.Store
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.label as labelStyle
import dev.hermeskotlin.designsystem.onAccent
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.strokeStrong
import dev.hermeskotlin.designsystem.surface
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.admin.LunaHermesActions
import dev.hermeskotlin.ui.appAccentPalette
import dev.hermeskotlin.ui.bots.DialogBody
import dev.hermeskotlin.ui.chat.LunaSheetRow
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.home.lunaNight
import dev.hermeskotlin.ui.platformSystemAccent
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.ColourPick
import dev.hermeskotlin.ui.settings.ColourSliders
import dev.hermeskotlin.ui.settings.LunaDangerWords
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.SwitchRow
import dev.hermeskotlin.ui.settings.lunaLightName
import dev.hermeskotlin.ui.settings.lunaRowWords
import dev.hermeskotlin.ui.settings.rememberLunaPress
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.random.Random

/** What each colour one can set is called. */
private val COLOUR_NAMES: Map<String, StringResource> = mapOf(
    Appearance3Tokens.BACKGROUND to Res.string.a3_token_background,
    Appearance3Tokens.SURFACE to Res.string.a3_token_surface,
    Appearance3Tokens.SURFACE_2 to Res.string.a3_token_card,
    Appearance3Tokens.SURFACE_ELEVATED to Res.string.a3_token_raised,
    Appearance3Tokens.USER_BUBBLE to Res.string.a3_token_bubble,
    Appearance3Tokens.ON_USER_BUBBLE to Res.string.a3_token_on_bubble,
    Appearance3Tokens.TEXT to Res.string.a3_token_text,
    Appearance3Tokens.TEXT_SECONDARY to Res.string.a3_token_text_secondary,
    Appearance3Tokens.TEXT_TERTIARY to Res.string.a3_token_muted,
    Appearance3Tokens.ACCENT to Res.string.a3_token_accent,
    Appearance3Tokens.ON_ACCENT to Res.string.a3_token_on_accent,
    Appearance3Tokens.ACCENT_TEXT to Res.string.a3_token_highlight,
    Appearance3Tokens.STROKE to Res.string.a3_token_border,
    Appearance3Tokens.DANGER to Res.string.a3_token_danger,
    Appearance3Tokens.SUCCESS to Res.string.a3_token_success,
    Appearance3Tokens.WARNING to Res.string.a3_token_warning,
)

/**
 * The palette, the light and the dark colours kept apart: a piece of a chat in the ones being set, whole looks saved by
 * name to wear, rename or delete, a Desktop or a VS Code theme to start from, and last each colour by itself. They are
 * worn only while "Use these colours" is on.
 */
@Composable
internal fun Appearance3PaletteSheet(
    visible: Boolean,
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    val a3 = settings.appearance3
    // It opens on the colours one is looking at.
    val night = lunaNight()
    var dark by remember(visible) { mutableStateOf(night) }
    var editing by remember { mutableStateOf<ColourEdit?>(null) }
    var naming by remember { mutableStateOf<Naming?>(null) }
    var deleting by remember { mutableStateOf<Appearance3SavedTheme?>(null) }
    var vscode by remember { mutableStateOf(false) }
    val light = LocalAccentPalette.current
    val stored = if (dark) a3.paletteDark else a3.paletteLight
    val side = remember(stored) { appearance3ParsePalette(stored) }
    val colours = remember(side, light, dark, settings.darkStyle, settings.pureBlack) {
        paletteColours(side, hermesBaseColors(light, dark, DarkStyle.of(settings.darkStyle), settings.pureBlack))
    }
    fun setSide(change: (Map<String, String>) -> Map<String, String>) = onUpdate {
        val now = it.appearance3
        it.copy(
            appearance3 = if (dark) now.copy(paletteDark = change(now.paletteDark), customPalette = true)
            else now.copy(paletteLight = change(now.paletteLight), customPalette = true),
        )
    }
    BottomSheet(visible = visible, onDismiss = onDismiss) {
        SheetHeader(stringResource(Res.string.a3_palette), stringResource(Res.string.a3_palette_sheet_detail))
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar()) {
            // In the colours being set, whether or not they're worn yet.
            InPalette(side, dark, settings) { PaletteSample() }
            val sides = mapOf(false to stringResource(Res.string.a3_palette_light), true to stringResource(Res.string.a3_palette_dark))
            Box(Modifier.padding(start = SheetGutter, end = SheetGutter, top = 14.dp, bottom = 4.dp)) {
                SegmentedControl(options = listOf(false, true), selected = dark, onSelect = { dark = it }, optionLabel = { sides.getValue(it) })
            }
            Column(Modifier.padding(horizontal = PageCardSide)) {
                SwitchRow(
                    title = stringResource(Res.string.a3_palette_use),
                    detail = if (a3.paletteSource.isNotBlank()) stringResource(Res.string.a3_palette_from, paletteSourceWords(a3.paletteSource)) else null,
                    checked = a3.customPalette,
                    onCheckedChange = { on -> onUpdate { it.copy(appearance3 = it.appearance3.copy(customPalette = on)) } },
                )
            }
            SavedThemes(
                settings,
                onWear = { saved -> onUpdate { it.withAppearance3Theme(saved) } },
                onRename = { naming = Naming(it) },
                onDelete = { deleting = it },
                onSave = { naming = Naming(null) },
            )
            StartingThemes(a3.paletteSource, dark, onUpdate, onVsCode = { vscode = true })
            EachColour(colours, side.keys, onEdit = { token -> editing = ColourEdit(token, token in side, colours.getValue(token)) })
            if (a3.paletteLight.isNotEmpty() || a3.paletteDark.isNotEmpty()) {
                LunaDangerWords(
                    stringResource(Res.string.a3_palette_reset),
                    onClick = { onUpdate { it.copy(appearance3 = it.appearance3.copy(paletteLight = emptyMap(), paletteDark = emptyMap(), paletteSource = "")) } },
                    modifier = Modifier.padding(start = PageCardSide, top = 6.dp),
                )
            }
        }
    }
    ColourDialog(
        editing,
        colours,
        onDismiss = { editing = null },
        onPick = { token, hex -> editing = null; setSide { it + (token to hex) } },
        onReset = { token -> editing = null; setSide { it - token } },
    )
    NameDialog(
        naming,
        onDismiss = { naming = null },
        onName = { renamed, name ->
            naming = null
            onUpdate { now ->
                val list = now.appearance3.savedThemes
                val next = if (renamed != null) list.map { if (it.id == renamed.id) it.copy(name = name) else it }
                else listOf(now.appearance3Snapshot("t" + Random.nextLong().toULong().toString(36), name)) + list
                now.copy(appearance3 = now.appearance3.copy(savedThemes = next))
            }
        },
    )
    DeleteThemeDialog(
        deleting,
        onDismiss = { deleting = null },
        onDelete = { saved ->
            deleting = null
            onUpdate { now -> now.copy(appearance3 = now.appearance3.copy(savedThemes = now.appearance3.savedThemes.filterNot { it.id == saved.id })) }
        },
    )
    Appearance3VsCodeSheet(visible = vscode, settings = settings, onUpdate = onUpdate, onDismiss = { vscode = false })
}

/**
 * Every colour one can set as it is seen: the user's own from [side], else the theme's from [base], which is laid on the
 * ground where it lets the ground through.
 */
private fun paletteColours(side: Map<String, Int>, base: Map<String, Color>): Map<String, Color> {
    val ground = side[Appearance3Tokens.BACKGROUND]?.let { Color(it) } ?: base.getValue(Appearance3Tokens.BACKGROUND)
    return Appearance3Tokens.editable.associateWith { token ->
        side[token]?.let { Color(it) } ?: (base[token] ?: Color.Transparent).compositeOver(ground)
    }
}

private fun Color.toRgb(): Int = (((red * 255 + 0.5f).toInt() shl 16) or ((green * 255 + 0.5f).toInt() shl 8) or (blue * 255 + 0.5f).toInt())

/** Whether [token] is for words that can't well be read on the background in these [colours]. */
private fun hardToRead(token: String, colours: Map<String, Color>): Boolean = token in Appearance3Tokens.foregrounds &&
    appearance3Contrast(colours.getValue(token).toRgb(), colours.getValue(Appearance3Tokens.BACKGROUND).toRgb()) < 4.5

/** A page in the palette round it: a piece of a chat, and a card with an error and the lit key on it. */
@Composable
private fun PaletteSample() {
    val card = RoundedCornerShape(Theme[radii][radiusMedium])
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PageCardSide)
            .glass(RoundedCornerShape(Theme[radii][radiusLarge]), Theme[colors][background])
            .padding(horizontal = LunaRowInset, vertical = 16.dp)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PaletteWords()
        Row(
            Modifier
                .fillMaxWidth()
                .clip(card)
                .background(Theme[colors][surface])
                .border(1.dp, Theme[colors][stroke], card)
                .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(Res.string.a3_preview_error), style = Theme[typography][bodySmall], color = Theme[colors][danger], modifier = Modifier.weight(1f))
            Text(
                stringResource(Res.string.a3_preview_button),
                style = Theme[typography][labelStyle].copy(fontWeight = FontWeight.SemiBold),
                color = Theme[colors][onAccent],
                modifier = Modifier
                    .clip(RoundedCornerShape(Theme[radii][radiusSmall]))
                    .background(Theme[colors][accent])
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            )
        }
    }
}

/** Whole looks kept by name. A tap puts one on; its menu renames it or takes it away. */
@Composable
private fun SavedThemes(
    settings: AppSettings,
    onWear: (Appearance3SavedTheme) -> Unit,
    onRename: (Appearance3SavedTheme) -> Unit,
    onDelete: (Appearance3SavedTheme) -> Unit,
    onSave: () -> Unit,
) {
    SheetPart(stringResource(Res.string.a3_saved), stringResource(Res.string.a3_saved_detail))
    Column(Modifier.fillMaxWidth().padding(horizontal = PageCardSide).selectableGroup()) {
        for (saved in settings.appearance3.savedThemes) {
            key(saved.id) {
                // The look as it stands, put together under this theme's name, is this theme for as long as nothing is changed.
                val worn = remember(settings, saved) { settings.appearance3Snapshot(saved.id, saved.name) == saved }
                SavedThemeRow(saved, worn, onWear = { onWear(saved) }, onRename = { onRename(saved) }, onDelete = { onDelete(saved) })
            }
        }
    }
    Box(Modifier.padding(horizontal = SheetGutter, vertical = 6.dp)) {
        Button(stringResource(Res.string.a3_saved_save), onClick = onSave, variant = ButtonVariant.Secondary, modifier = Modifier.heightIn(min = 48.dp))
    }
}

@Composable
private fun SavedThemeRow(saved: Appearance3SavedTheme, worn: Boolean, onWear: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    val system = platformSystemAccent()
    val night = lunaNight()
    val (ground, light) = remember(saved, system, night) { savedSky(saved, system, night) }
    val colours = if (saved.customPalette && saved.paletteSource.isNotBlank()) paletteSourceWords(saved.paletteSource) else lunaLightName(saved.accent)
    var menuOpen by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                .handCursor()
                .selectable(selected = worn, interactionSource = null, indication = rememberLunaPress(), role = Role.RadioButton, onClick = onWear)
                .padding(start = LunaRowInset, end = 8.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val sky = RoundedCornerShape(Theme[radii][radiusSmall])
            Box(Modifier.size(44.dp).clip(sky).background(ground).border(1.dp, Theme[colors][stroke], sky), contentAlignment = Alignment.Center) {
                TintedMoon(18.dp, light)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        saved.name,
                        style = lunaRowWords.copy(fontWeight = if (worn) FontWeight.SemiBold else FontWeight.Medium),
                        color = Theme[colors][textColor],
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (worn) PhaseMark(1f, size = 10.dp)
                }
                Text(
                    stringResource(Res.string.moon_settings_look, lookTimeName(saved.theme), colours),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textSecondary],
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        DropdownMenu(
            expanded = menuOpen,
            onExpandedChange = { menuOpen = it },
            items = {
                MenuAction(stringResource(Res.string.a3_saved_rename), Glyphs.Pencil, onClick = { menuOpen = false; onRename() })
                MenuAction(stringResource(Res.string.a3_saved_delete), Glyphs.Trash2, destructive = true, onClick = { menuOpen = false; onDelete() })
            },
        ) {
            IconButton(Glyphs.Ellipsis, stringResource(Res.string.gateways_more_for, saved.name), onClick = { menuOpen = true })
        }
    }
}

/** The ground and the light of a [saved] theme by night or by day, whichever it keeps to; one that follows the sun as it looks here ([night]). */
private fun savedSky(saved: Appearance3SavedTheme, system: Color?, night: Boolean): Pair<Color, Color> {
    val dark = when (saved.theme) {
        ThemeMode.Dark -> true
        ThemeMode.Light -> false
        ThemeMode.System -> night
    }
    val look = appearance3ThemeLook(AppSettings().withAppearance3Theme(saved).appearance3, skin = null)
    val own = if (dark) look.dark else look.light
    val base = hermesBaseColors(appAccentPalette(saved.accent, system), dark, DarkStyle.of(saved.darkStyle), saved.pureBlack)
    fun of(token: String): Color = own[token]?.let { Color(it) } ?: base.getValue(token)
    return of(Appearance3Tokens.BACKGROUND) to of(Appearance3Tokens.ACCENT)
}

/** Themes to begin with, each of which sets both sides at once: Hermes Desktop's by what they look like, and VS Code's a search away. */
@Composable
private fun StartingThemes(source: String, dark: Boolean, onUpdate: ((AppSettings) -> AppSettings) -> Unit, onVsCode: () -> Unit) {
    SheetPart(stringResource(Res.string.a3_palette_desktop), stringResource(Res.string.a3_palette_desktop_detail))
    val looks = remember(dark) { appearance3DesktopThemes.map { it to appearance3ParsePalette(appearance3DesktopThemePalette(it, dark)) } }
    Box(Modifier.padding(horizontal = SheetGutter, vertical = 4.dp)) {
        SkyChoices(
            looks.map { (theme, look) ->
                val named = "Hermes Desktop · ${theme.label}"
                Sky(theme.label, Color(look.getValue(Appearance3Tokens.BACKGROUND)), Color(look.getValue(Appearance3Tokens.ACCENT)), source == named) {
                    onUpdate {
                        it.copy(
                            appearance3 = it.appearance3.copy(
                                customPalette = true,
                                paletteLight = appearance3DesktopThemePalette(theme, dark = false),
                                paletteDark = appearance3DesktopThemePalette(theme, dark = true),
                                paletteSource = named,
                            ),
                        )
                    }
                }
            },
        )
    }
    Box(Modifier.padding(start = PageCardSide, end = PageCardSide, top = 8.dp)) {
        LunaSheetRow(
            stringResource(Res.string.a3_vscode_open),
            subtitle = stringResource(Res.string.a3_vscode_detail),
            icon = Glyphs.Store,
            onClick = onVsCode,
            titleMaxLines = 2,
            subtitleMaxLines = 4,
        )
    }
}

/** The [colours] by name, each with its hex when it's one of the user's [own]; the others say that they follow the theme. */
@Composable
private fun EachColour(colours: Map<String, Color>, own: Set<String>, onEdit: (String) -> Unit) {
    SheetPart(stringResource(Res.string.moon_settings_palette_each), stringResource(Res.string.a3_palette_tap))
    Column(Modifier.padding(horizontal = PageCardSide)) {
        for (token in Appearance3Tokens.editable) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                    .handCursor()
                    .clickable(interactionSource = null, indication = rememberLunaPress(), role = Role.Button, onClick = { onEdit(token) })
                    .padding(horizontal = LunaRowInset, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(LunaMarkColumn).clip(CircleShape).background(colours.getValue(token)).border(1.dp, Theme[colors][strokeStrong], CircleShape))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(COLOUR_NAMES.getValue(token)), style = lunaRowWords, color = Theme[colors][textColor])
                    if (hardToRead(token, colours)) {
                        Text(stringResource(Res.string.a3_palette_low_contrast), style = Theme[typography][bodySmall], color = Theme[colors][danger])
                    }
                }
                if (token in own) {
                    Text(appearance3Hex(colours.getValue(token).toRgb()), style = Theme[typography][code], color = Theme[colors][textSecondary])
                } else {
                    Text(stringResource(Res.string.a3_palette_theme_value), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                }
            }
        }
    }
}

/** A colour being set: which one, whether it's the user's own already, and where the picking stands. */
private class ColourEdit(val token: String, val own: Boolean, start: Color) {
    val pick = ColourPick(start)
}

/** Sets one colour by its hex or on the sliders, with words and their ground in it all the while. */
@Composable
private fun ColourDialog(edit: ColourEdit?, colours: Map<String, Color>, onDismiss: () -> Unit, onPick: (String, String) -> Unit, onReset: (String) -> Unit) {
    // It keeps what it says while it fades out.
    var shown by remember { mutableStateOf(edit) }
    if (edit != null) shown = edit
    val asked = shown ?: return
    val typed = asked.pick.hex.text.toString().trim()
    // Six digits only: the short forms would be taken while the rest is still being typed.
    val rgb = if (typed.removePrefix("#").length == 6) appearance3ParseHex(typed) else null
    Dialog(
        visible = edit != null,
        onDismissRequest = onDismiss,
        title = stringResource(COLOUR_NAMES.getValue(asked.token)),
        actions = {
            LunaHermesActions(alignment = Alignment.End) {
                if (asked.own) Button(stringResource(Res.string.a3_palette_reset_one), onClick = { onReset(asked.token) }, variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.a3_palette_apply), onClick = { if (rgb != null) onPick(asked.token, appearance3Hex(rgb)) }, enabled = rgb != null)
            }
        },
    ) {
        DialogBody {
            ColourSample(asked.token, colours + (asked.token to asked.pick.colour))
            TextField(
                state = asked.pick.hex,
                label = stringResource(Res.string.a3_palette_hex),
                error = if (rgb == null && typed.isNotEmpty()) stringResource(Res.string.a3_palette_hex_invalid) else null,
            )
            ColourSliders(asked.pick)
        }
    }
}

/** Words on their ground in a line of the palette's, where one of the three is the colour being set, and whether they can be read. */
@Composable
private fun ColourSample(token: String, colours: Map<String, Color>) {
    val (ink, ground) = paletteInkAndGround(token)
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Text(
        stringResource(Res.string.a3_preview_reply),
        style = Theme[typography][body],
        color = colours.getValue(ink),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colours.getValue(ground))
            .border(1.dp, colours.getValue(Appearance3Tokens.STROKE), shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    )
    if (hardToRead(token, colours)) {
        Text(stringResource(Res.string.a3_palette_low_contrast), style = Theme[typography][bodySmall], color = Theme[colors][danger])
    }
}

/** What a palette's colour is seen with: the words' token and the token of the ground they stand on. */
internal fun paletteInkAndGround(token: String): Pair<String, String> = when (token) {
    Appearance3Tokens.BACKGROUND, Appearance3Tokens.SURFACE, Appearance3Tokens.SURFACE_2, Appearance3Tokens.SURFACE_ELEVATED -> Appearance3Tokens.TEXT to token
    Appearance3Tokens.USER_BUBBLE, Appearance3Tokens.ON_USER_BUBBLE -> Appearance3Tokens.ON_USER_BUBBLE to Appearance3Tokens.USER_BUBBLE
    Appearance3Tokens.ACCENT, Appearance3Tokens.ON_ACCENT -> Appearance3Tokens.ON_ACCENT to Appearance3Tokens.ACCENT
    Appearance3Tokens.STROKE -> Appearance3Tokens.TEXT to Appearance3Tokens.BACKGROUND
    else -> token to Appearance3Tokens.BACKGROUND
}

/** A name being given: to the look as it stands, or once more to a saved theme ([of]). */
private class Naming(val of: Appearance3SavedTheme?) {
    val name = TextFieldState(of?.name.orEmpty())
}

@Composable
private fun NameDialog(naming: Naming?, onDismiss: () -> Unit, onName: (Appearance3SavedTheme?, String) -> Unit) {
    var shown by remember { mutableStateOf(naming) }
    if (naming != null) shown = naming
    val asked = shown ?: return
    val name = asked.name.text.toString().trim()
    Dialog(
        visible = naming != null,
        onDismissRequest = onDismiss,
        title = stringResource(if (asked.of != null) Res.string.a3_saved_rename else Res.string.a3_saved_save),
        actions = {
            LunaHermesActions(alignment = Alignment.End) {
                Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.a3_saved_name_ok), onClick = { onName(asked.of, name.take(60)) }, enabled = name.isNotEmpty())
            }
        },
    ) {
        DialogBody { TextField(state = asked.name, label = stringResource(Res.string.a3_saved_name), autofocus = true) }
    }
}

@Composable
private fun DeleteThemeDialog(saved: Appearance3SavedTheme?, onDismiss: () -> Unit, onDelete: (Appearance3SavedTheme) -> Unit) {
    var shown by remember { mutableStateOf(saved) }
    if (saved != null) shown = saved
    val asked = shown ?: return
    Dialog(
        visible = saved != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.a3_saved_delete_title, asked.name),
        message = stringResource(Res.string.a3_saved_delete_detail),
        actions = {
            LunaHermesActions(alignment = Alignment.End) {
                Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.a3_saved_delete), onClick = { onDelete(asked) }, variant = ButtonVariant.Danger)
            }
        },
    )
}
