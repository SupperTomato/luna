package dev.hermeskotlin.ui.appearance3

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.appearance3.appearance3Derive
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.HermesLook
import dev.hermeskotlin.designsystem.LocalAccentPalette
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.hermesTheme
import dev.hermeskotlin.designsystem.onUserBubble
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.userBubble
import dev.hermeskotlin.ui.darkStyleScheme
import dev.hermeskotlin.ui.lunaLightScheme
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/*
 * Colours seen before they're worn: a palette laid over the app's theme for one piece of a page alone, and the few words
 * that show what it does to a chat.
 */

/**
 * [content] as the app would look with [palette] on (a token's name → its colour): over the [dark] or the light side of the
 * theme in [settings], in the same typeface, whatever the app itself wears round it.
 */
@Composable
internal fun InPalette(palette: Map<String, Int>, dark: Boolean, settings: AppSettings, content: @Composable () -> Unit) {
    val accent = LocalAccentPalette.current
    val font = rememberAppearance3Font(settings.appearance3.typeface, settings.appearance3Device.galaxyFont)
    val look = remember(palette, dark, font) {
        val colours = appearance3Derive(palette, dark).mapValues { Color(it.value) }
        if (colours.isEmpty() && font == null) {
            HermesLook.Default
        } else {
            // One theme is kept per key, and the same colours by day aren't those at night.
            HermesLook(
                key = (if (dark) "night:" else "day:") + colours.hashCode().toUInt().toString(36) + "|" + font?.key.orEmpty(),
                font = font?.family,
                light = if (dark) emptyMap() else colours,
                dark = if (dark) colours else emptyMap(),
            )
        }
    }
    hermesTheme(accent, look)(if (dark) darkStyleScheme(settings) else lunaLightScheme(settings)) { content() }
}

/** What a palette does to a chat: a reply with a quieter line, a link and its time, then the answer to it in a bubble. */
@Composable
internal fun PaletteWords(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(Res.string.a3_preview_reply), style = Theme[typography][body], color = Theme[colors][textColor])
            Text(stringResource(Res.string.a3_preview_muted), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(Res.string.a3_preview_link),
                    style = Theme[typography][bodySmall].copy(textDecoration = TextDecoration.Underline),
                    color = Theme[colors][accentText],
                    modifier = Modifier.weight(1f).alignByBaseline(),
                )
                Text(SAMPLE_TIME, style = Theme[typography][caption], color = Theme[colors][textTertiary], modifier = Modifier.alignByBaseline())
            }
        }
        Text(
            stringResource(Res.string.a3_preview_bubble),
            style = Theme[typography][body],
            color = Theme[colors][onUserBubble],
            modifier = Modifier
                .align(Alignment.End)
                .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                .background(Theme[colors][userBubble])
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

/** When the sample's reply came: figures alone, the same in every language. */
private const val SAMPLE_TIME = "9:41"
