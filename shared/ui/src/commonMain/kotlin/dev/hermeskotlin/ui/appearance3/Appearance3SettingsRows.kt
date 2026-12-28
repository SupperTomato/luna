package dev.hermeskotlin.ui.appearance3

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.hermeskotlin.core.appearance3.Appearance3HighContrast
import dev.hermeskotlin.core.appearance3.Appearance3SkinMode
import dev.hermeskotlin.core.appearance3.Appearance3SkinStore
import dev.hermeskotlin.core.appearance3.appearance3FontFamily
import dev.hermeskotlin.core.settings.APPEARANCE3_SYSTEM_FONT
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.DarkStyle
import dev.hermeskotlin.designsystem.components.SegmentedControl
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Type
import dev.hermeskotlin.ui.appAccentPalette
import dev.hermeskotlin.ui.platformSystemAccent
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.Field
import dev.hermeskotlin.ui.settings.LunaValueRow
import dev.hermeskotlin.ui.settings.NavRow
import dev.hermeskotlin.ui.settings.SwitchRow
import dev.hermeskotlin.ui.settings.lunaSettingTarget
import dev.hermeskotlin.ui.settings.settingRowShown
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** The typeface the whole app is set in, which opens the sheet of typefaces. A row on the Appearance page itself. */
@Composable
internal fun Appearance3TypefaceRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    var open by remember { mutableStateOf(false) }
    NavRow(
        title = stringResource(Res.string.a3_typeface),
        detail = appearance3TypefaceLabel(settings),
        icon = Glyphs.Type,
        onClick = { open = true },
    )
    Appearance3FontSheet(visible = open, settings = settings, onUpdate = onUpdate, onDismiss = { open = false })
}

/** Where the colours come from when they aren't Luna's own: the user's palette and saved themes, the gateway's skin, or a look for high contrast. */
@Composable
internal fun Appearance3ThemeRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val a3 = settings.appearance3
    var palette by remember { mutableStateOf(false) }
    val title = stringResource(Res.string.a3_palette)
    val detail = stringResource(Res.string.a3_palette_detail)
    if (settingRowShown(title, detail)) {
        val value = appearance3PaletteLabel(settings) ?: stringResource(Res.string.a3_skin_off)
        LunaValueRow(title, detail, value, onClick = { palette = true }, Modifier.lunaSettingTarget(title))
    }
    Divider()
    val skinLabels = mapOf(
        Appearance3SkinMode.Off to stringResource(Res.string.a3_skin_off),
        Appearance3SkinMode.Accent to stringResource(Res.string.a3_skin_accent),
        Appearance3SkinMode.Full to stringResource(Res.string.a3_skin_full),
    )
    Field(stringResource(Res.string.a3_skin), detail = appearance3SkinDetail(a3.gatewaySkin)) {
        SegmentedControl(
            options = Appearance3SkinMode.entries,
            selected = a3.gatewaySkin,
            onSelect = { mode -> onUpdate { it.copy(appearance3 = it.appearance3.copy(gatewaySkin = mode)) } },
            optionLabel = { skinLabels.getValue(it) },
        )
    }
    Divider()
    Field(stringResource(Res.string.a3_hc), detail = stringResource(Res.string.a3_hc_detail)) {
        Appearance3HighContrastPicker(settings) { picked ->
            onUpdate { it.copy(appearance3 = it.appearance3.copy(highContrast = picked?.key.orEmpty())) }
        }
    }
    Appearance3PaletteSheet(visible = palette, settings = settings, onUpdate = onUpdate, onDismiss = { palette = false })
}

/** Whether bots without a picture wear a face made from their name. */
@Composable
internal fun Appearance3BlobFacesRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    SwitchRow(
        title = stringResource(Res.string.a3_blob_faces),
        detail = stringResource(Res.string.a3_blob_faces_detail),
        checked = settings.appearance3.blobFaces,
        onCheckedChange = { on -> onUpdate { it.copy(appearance3 = it.appearance3.copy(blobFaces = on)) } },
    )
}

/** What the typeface row says it is. */
@Composable
internal fun appearance3TypefaceLabel(settings: AppSettings): String {
    val galaxy = settings.appearance3Device.galaxyFont
    val typeface = settings.appearance3.typeface
    return when {
        galaxy.isNotBlank() -> stringResource(Res.string.a3_font_galaxy_named, appearance3GalaxyLabel(galaxy))
        typeface.isBlank() -> stringResource(Res.string.moon_settings_typeface_own)
        typeface == APPEARANCE3_SYSTEM_FONT -> stringResource(Res.string.a3_font_system)
        else -> appearance3FontFamily(typeface)?.name ?: stringResource(Res.string.moon_settings_typeface_own)
    }
}

/** A palette's stored source ("Hermes Desktop · Midnight") as it is said: its two halves with a comma between them. */
internal fun paletteSourceWords(source: String): String = source.replace(" · ", ", ")

/** How the palette stands: the user's own colours and where they began, or how many themes are saved; null with neither. */
@Composable
internal fun appearance3PaletteLabel(settings: AppSettings): String? {
    val a3 = settings.appearance3
    return when {
        a3.customPalette && a3.paletteSource.isNotBlank() -> stringResource(Res.string.a3_palette_on_from, paletteSourceWords(a3.paletteSource))
        a3.customPalette -> stringResource(Res.string.a3_palette_on)
        a3.savedThemes.isNotEmpty() -> stringResource(Res.string.a3_palette_saved_count, a3.savedThemes.size)
        else -> null
    }
}

/** A Galaxy font package's name as people know it (`com.monotype.android.font.samsungone` → Samsungone). */
internal fun appearance3GalaxyLabel(pkg: String): String =
    pkg.removePrefix(APPEARANCE3_GALAXY_PREFIX).replace('_', ' ').replaceFirstChar { it.uppercase() }

/** Galaxy fonts (Settings › Font style) are installed as packages under this name. */
internal const val APPEARANCE3_GALAXY_PREFIX = "com.monotype.android.font."

@Composable
private fun appearance3SkinDetail(mode: Appearance3SkinMode): String {
    if (mode == Appearance3SkinMode.Off) return stringResource(Res.string.a3_skin_detail)
    val store = remember { KoinPlatform.getKoinOrNull()?.getOrNull<Appearance3SkinStore>() }
    val skin = store?.skin?.collectAsState()?.value
    return if (skin != null) stringResource(Res.string.a3_skin_following, skin.name) else stringResource(Res.string.a3_skin_waiting)
}

/** What a high contrast look is called. */
@Composable
internal fun appearance3HighContrastName(look: Appearance3HighContrast): String = stringResource(
    when (look) {
        Appearance3HighContrast.Obsidian -> Res.string.a3_hc_obsidian
        Appearance3HighContrast.Cobalt -> Res.string.a3_hc_cobalt
        Appearance3HighContrast.Amber -> Res.string.a3_hc_amber
        Appearance3HighContrast.Emerald -> Res.string.a3_hc_emerald
    },
)

/** The high contrast looks as skies: off first, the look the app has without one, then each on its dark ground in its light. */
@Composable
private fun Appearance3HighContrastPicker(settings: AppSettings, onSelect: (Appearance3HighContrast?) -> Unit) {
    val selected = Appearance3HighContrast.of(settings.appearance3.highContrast)
    val system = platformSystemAccent()
    val style = DarkStyle.of(settings.darkStyle)
    val light = remember(settings.accent, system) { appAccentPalette(settings.accent, system) }
    val names = Appearance3HighContrast.entries.map { appearance3HighContrastName(it) }
    val off = stringResource(Res.string.a3_hc_none)
    SkyChoices(
        listOf(Sky(off, style.ground, style.accentFor(light), selected == null) { onSelect(null) }) +
            Appearance3HighContrast.entries.mapIndexed { i, look ->
                val (ground, ink) = look.swatch(dark = true)
                Sky(names[i], Color(0xFF000000 or ground.toLong()), Color(0xFF000000 or ink.toLong()), selected == look) { onSelect(look) }
            },
    )
}

/** Android's own groups: the pet over other apps on a pane, and the way to the live wallpaper under it; nothing on the desktop. */
@Composable
internal expect fun Appearance3PhoneRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit)
