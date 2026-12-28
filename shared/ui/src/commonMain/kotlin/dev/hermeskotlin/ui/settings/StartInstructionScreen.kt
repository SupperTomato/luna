package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.PenLine
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.components.ScreenScaffold
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.flow.drop
import org.jetbrains.compose.resources.stringResource

/** Settings › Starting instruction: what every new chat tells the agent first. Saved as it's typed. */
@Composable
fun StartInstructionScreen(text: String, onChange: (String) -> Unit, onBack: () -> Unit) {
    PlatformBackHandler(enabled = true, onBack = onBack)
    StartInstructionView(text, onChange, onBack)
}

/** The page itself, stateless but for the field so previews can draw it. */
@Composable
internal fun StartInstructionView(text: String, onChange: (String) -> Unit, onBack: () -> Unit) {
    val field = remember { TextFieldState(text) }
    LaunchedEffect(field) {
        // The first value is the one the page opened with; every edit after it is saved, back to that one too.
        snapshotFlow { field.text.toString() }.drop(1).collect { onChange(it) }
    }
    ScreenScaffold(stringResource(Res.string.settings_start_instruction), onBack = onBack) {
        LunaStack(spacing = 18.dp) {
            LunaPageNote(stringResource(Res.string.moon_settings_start_what))
            TextField(
                field,
                modifier = Modifier.fillMaxWidth(),
                placeholder = stringResource(Res.string.start_instruction_placeholder),
                singleLine = false,
                maxLines = 12,
                clearable = true,
                autofocus = true,
            )
            // In the app's language, and written into the field as they are shown.
            LunaGroup(null, flat = true) {
                if (isDesktop) {
                    SuggestedInstruction(stringResource(Res.string.start_instruction_suggestion_computer), field)
                    SuggestedInstruction(stringResource(Res.string.start_instruction_suggestion_direct), field)
                } else {
                    SuggestedInstruction(stringResource(Res.string.start_instruction_suggestion_phone), field)
                    SuggestedInstruction(stringResource(Res.string.start_instruction_suggestion_short), field)
                }
            }
            LunaPageNote(stringResource(Res.string.moon_settings_start_note))
        }
    }
}

/** An instruction one could give, in the serif of what a person says. A tap writes it into [field] in place of what's there. */
@Composable
private fun SuggestedInstruction(words: String, field: TextFieldState) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .clickable(role = Role.Button) { field.setTextAndPlaceCursorAtEnd(words) }
            .padding(horizontal = LunaRowInset, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.Top,
    ) {
        LunaIconTile(Glyphs.PenLine)
        Text(words, style = Theme[typography][section], color = Theme[colors][textColor], modifier = Modifier.weight(1f))
    }
}
