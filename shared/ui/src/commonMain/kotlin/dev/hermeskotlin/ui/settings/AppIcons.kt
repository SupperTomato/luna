package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.StringResource

/** The parts of the app icon page. */
enum class AppIconGroup(val titleRes: StringResource) {
    Colors(Res.string.app_icon_group_colors),
    Patterns(Res.string.app_icon_group_patterns),
}

/**
 * The launcher icons Luna comes with, every one the Moon as it can be seen. [Blue] is the brand icon every install starts
 * with. The names are older than the pictures and stay: the stored choice and the launcher's aliases are called by them.
 */
enum class AppIcon(val labelRes: StringResource, val group: AppIconGroup) {
    Blue(Res.string.moon_shell_icon_moonlight, AppIconGroup.Colors),
    Violet(Res.string.moon_shell_icon_blue, AppIconGroup.Colors),
    Green(Res.string.moon_shell_icon_ink, AppIconGroup.Colors),
    Orange(Res.string.moon_shell_icon_harvest, AppIconGroup.Colors),
    Pink(Res.string.moon_shell_icon_strawberry, AppIconGroup.Colors),
    Teal(Res.string.moon_shell_icon_earthshine, AppIconGroup.Colors),
    Hearts(Res.string.moon_shell_icon_eclipse, AppIconGroup.Patterns),
    Marks(Res.string.moon_shell_icon_crescent, AppIconGroup.Patterns),
    Bubbles(Res.string.moon_shell_icon_horizon, AppIconGroup.Patterns),
}

/** Which launcher icon Luna shows, and switching it. */
interface AppIcons {
    val current: AppIcon

    /** [icon] as the launcher draws it, [sizePx] square, in the phone's own icon shape; null if it can't be drawn. */
    suspend fun picture(icon: AppIcon, sizePx: Int): ImageBitmap?

    /** Shows [icon] in the launcher instead of [current], and opens Luna again from it. */
    fun apply(icon: AppIcon)
}

/** Reads the icon again after [AppIcons.apply], so [AppIcons.current] follows. */
@Composable
expect fun rememberAppIcons(): AppIcons
