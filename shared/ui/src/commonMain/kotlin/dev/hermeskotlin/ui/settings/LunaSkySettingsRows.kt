package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.components.MoonPhase
import dev.hermeskotlin.designsystem.components.MoonPhaseName
import dev.hermeskotlin.designsystem.components.lunaNowMillis
import dev.hermeskotlin.designsystem.parseAccentHex
import dev.hermeskotlin.ui.SYSTEM_ACCENT_SETTING
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.accent_blue
import dev.hermeskotlin.ui.resources.accent_green
import dev.hermeskotlin.ui.resources.accent_orange
import dev.hermeskotlin.ui.resources.accent_pink
import dev.hermeskotlin.ui.resources.accent_teal
import dev.hermeskotlin.ui.resources.accent_violet
import dev.hermeskotlin.ui.resources.luna_accent_aurora
import dev.hermeskotlin.ui.resources.luna_accent_periwinkle
import dev.hermeskotlin.ui.resources.luna_accent_rose
import dev.hermeskotlin.ui.resources.luna_accent_silver
import dev.hermeskotlin.ui.resources.luna_moon_first_quarter
import dev.hermeskotlin.ui.resources.luna_moon_full
import dev.hermeskotlin.ui.resources.luna_moon_last_quarter
import dev.hermeskotlin.ui.resources.luna_moon_new
import dev.hermeskotlin.ui.resources.luna_moon_waning_crescent
import dev.hermeskotlin.ui.resources.luna_moon_waning_gibbous
import dev.hermeskotlin.ui.resources.luna_moon_waxing_crescent
import dev.hermeskotlin.ui.resources.luna_moon_waxing_gibbous
import dev.hermeskotlin.ui.resources.luna_real_moon
import dev.hermeskotlin.ui.resources.luna_real_moon_detail
import dev.hermeskotlin.ui.resources.luna_sky_glow
import dev.hermeskotlin.ui.resources.luna_sky_glow_detail
import dev.hermeskotlin.ui.resources.luna_sky_stars
import dev.hermeskotlin.ui.resources.luna_sky_stars_detail
import dev.hermeskotlin.ui.resources.moon_accent_harvest
import dev.hermeskotlin.ui.resources.moon_accent_moonlight
import dev.hermeskotlin.ui.resources.moon_settings_light_own
import dev.hermeskotlin.ui.resources.moon_settings_light_system
import dev.hermeskotlin.ui.resources.settings_glow
import dev.hermeskotlin.ui.resources.settings_glow_detail
import org.jetbrains.compose.resources.stringResource

/**
 * The sky on the Appearance page: whether Luna's Moon follows tonight's real phase, which its row names, and the stars
 * behind the home screen.
 */
@Composable
internal fun LunaSkySettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    // Tonight's real phase, named, whatever the switch says: it tells what turning it on shows.
    val tonight = remember { MoonPhase.at(lunaNowMillis()) }
    SwitchRow(
        title = stringResource(Res.string.luna_real_moon),
        detail = stringResource(Res.string.luna_real_moon_detail, lunaMoonPhaseName(tonight.name)),
        checked = settings.lunaRealMoon,
        onCheckedChange = { on -> onUpdate { it.copy(lunaRealMoon = on) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.luna_sky_stars),
        detail = stringResource(Res.string.luna_sky_stars_detail),
        checked = settings.lunaSkyStars,
        onCheckedChange = { on -> onUpdate { it.copy(lunaSkyStars = on) } },
    )
}

/** How much Luna's light spills over: the glow of buttons, messages and the Moon, and the moonlight behind the top of a screen. */
@Composable
internal fun LunaGlowSettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    SwitchRow(
        title = stringResource(Res.string.settings_glow),
        detail = stringResource(Res.string.settings_glow_detail),
        checked = settings.glow,
        onCheckedChange = { on -> onUpdate { it.copy(glow = on) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.luna_sky_glow),
        detail = stringResource(Res.string.luna_sky_glow_detail),
        checked = settings.lunaSkyGlow,
        onCheckedChange = { on -> onUpdate { it.copy(lunaSkyGlow = on) } },
    )
}

/** A moon phase's name in the app's language ("Waxing crescent"), for the Today card and the voice screen. */
@Composable
fun lunaMoonPhaseName(name: MoonPhaseName): String = stringResource(
    when (name) {
        MoonPhaseName.New -> Res.string.luna_moon_new
        MoonPhaseName.WaxingCrescent -> Res.string.luna_moon_waxing_crescent
        MoonPhaseName.FirstQuarter -> Res.string.luna_moon_first_quarter
        MoonPhaseName.WaxingGibbous -> Res.string.luna_moon_waxing_gibbous
        MoonPhaseName.Full -> Res.string.luna_moon_full
        MoonPhaseName.WaningGibbous -> Res.string.luna_moon_waning_gibbous
        MoonPhaseName.LastQuarter -> Res.string.luna_moon_last_quarter
        MoonPhaseName.WaningCrescent -> Res.string.luna_moon_waning_crescent
    },
)

/** The name of one of Luna's lights in the app's language (Moonlight, Harvest moon, Silver…); null for the plain colours, which [lunaLightName] names. */
@Composable
fun lunaAccentName(palette: AccentPalette): String? = when (palette) {
    AccentPalette.Moonlight -> stringResource(Res.string.moon_accent_moonlight)
    AccentPalette.Harvest -> stringResource(Res.string.moon_accent_harvest)
    AccentPalette.Silver -> stringResource(Res.string.luna_accent_silver)
    AccentPalette.Rose -> stringResource(Res.string.luna_accent_rose)
    AccentPalette.Aurora -> stringResource(Res.string.luna_accent_aurora)
    AccentPalette.Periwinkle -> stringResource(Res.string.luna_accent_periwinkle)
    else -> null
}

/** Any light's name in the app's language, a plain colour's too; one the catalogue doesn't know keeps the name it's stored under. */
@Composable
internal fun lunaLightName(palette: AccentPalette): String = lunaAccentName(palette) ?: when (palette) {
    AccentPalette.Blue -> stringResource(Res.string.accent_blue)
    AccentPalette.Violet -> stringResource(Res.string.accent_violet)
    AccentPalette.Green -> stringResource(Res.string.accent_green)
    AccentPalette.Orange -> stringResource(Res.string.accent_orange)
    AccentPalette.Pink -> stringResource(Res.string.accent_pink)
    AccentPalette.Teal -> stringResource(Res.string.accent_teal)
    else -> palette.name
}

/** What the light in use is called, from the stored [accent]: a preset's name, the system's colour or the user's own. */
@Composable
internal fun lunaLightName(accent: String): String = when {
    accent == SYSTEM_ACCENT_SETTING -> stringResource(Res.string.moon_settings_light_system)
    parseAccentHex(accent) != null -> stringResource(Res.string.moon_settings_light_own)
    else -> lunaLightName(AccentPalette.named(accent))
}
