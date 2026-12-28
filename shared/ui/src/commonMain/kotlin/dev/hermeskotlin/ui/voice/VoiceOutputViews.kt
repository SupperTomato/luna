package dev.hermeskotlin.ui.voice

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.voice.VoiceMood
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Volume1
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The warning that a spoken line started with the volume all but off ([SpokenVolumeWarning]): one line, with Turn up,
 * which raises it, and a close. Over the composer it stands on a pane, so that the chat's words don't show through it; on a
 * voice's own page or ground it is [bare]. Nothing while there's no warning.
 */
@Composable
internal fun SpokenVolumeNotice(modifier: Modifier = Modifier, bare: Boolean = false) {
    val shown by SpokenVolumeWarning.shown.collectAsState()
    if (shown == null) return
    val pane = if (bare) {
        Modifier
    } else {
        Modifier
            .padding(horizontal = PageCardSide, vertical = 4.dp)
            .glass(RoundedCornerShape(Theme[radii][radiusLarge]), Theme[colors][surfaceElevated])
            .padding(start = PageGutter - PageCardSide)
    }
    Row(modifier.fillMaxWidth().then(pane), verticalAlignment = Alignment.CenterVertically) {
        LunaVoiceNotice(
            Glyphs.Volume1,
            stringResource(Res.string.moon_voice_volume_low),
            Modifier.weight(1f).padding(vertical = 8.dp),
            tint = Theme[colors][eclipse],
        )
        Button(
            stringResource(Res.string.port2_vo_low_volume_raise),
            onClick = { SpokenVolumeWarning.raise() },
            modifier = Modifier.lunaThumbHeight(),
            variant = ButtonVariant.Ghost,
            size = ButtonSize.Small,
        )
        IconButton(
            Glyphs.X,
            contentDescription = stringResource(Res.string.app_dismiss),
            onClick = { SpokenVolumeWarning.dismiss() },
            tint = Theme[colors][textTertiary],
            iconSize = 20.dp,
        )
    }
}

/** The colour [mood] lends the voice's light, from the theme's own tints; null for the light as it is. */
@Composable
internal fun moodTint(mood: VoiceMood?): Color? = when (mood) {
    VoiceMood.Happy -> Theme[colors][tintAmber]
    VoiceMood.Sad -> Theme[colors][tintPeriwinkle]
    VoiceMood.Surprised -> Theme[colors][tintLilac]
    VoiceMood.Angry -> Theme[colors][danger]
    VoiceMood.Embarrassed -> Theme[colors][tintRose]
    VoiceMood.Neutral, null -> null
}
