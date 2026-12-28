package dev.hermeskotlin.ui.voice

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Sparkles
import dev.hermeskotlin.designsystem.icons.Undo2
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** Tidy up, or Undo tidy, as a line over the composer's field after a dictation ([DictationTidy]). */
@Composable
internal fun TidyChip(tidy: DictationTidy?, composer: TextFieldState, onTidy: () -> Unit) {
    tidy ?: return
    val state = tidy.state.collectAsState().value
    if (!state.shown) return
    // Typing over the dictated draft withdraws the offer.
    LaunchedEffect(tidy, composer) { snapshotFlow { composer.text.toString() }.collect(tidy::composerChanged) }
    val tidied = state.before != null
    LunaComposerLine(
        Modifier
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor(!state.working)
            .clickable(enabled = !state.working, role = Role.Button) { if (tidied) tidy.undo() else onTidy() },
        mark = {
            if (state.working) {
                Spinner(Modifier.size(18.dp))
            } else {
                UnstyledIcon(if (tidied) Glyphs.Undo2 else Glyphs.Sparkles, contentDescription = null, tint = Theme[colors][accentText], modifier = Modifier.size(20.dp))
            }
        },
    ) {
        Text(
            stringResource(if (tidied) Res.string.listen_tidy_undo else if (state.working) Res.string.listen_tidy_working else Res.string.listen_tidy),
            style = lunaComposerWords,
            color = Theme[colors][accentText],
        )
        if (state.failed) Text(stringResource(Res.string.listen_tidy_failed), style = Theme[typography][bodySmall], color = Theme[colors][danger])
    }
}
