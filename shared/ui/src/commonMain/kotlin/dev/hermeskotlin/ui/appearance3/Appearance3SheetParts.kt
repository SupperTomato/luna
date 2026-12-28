package dev.hermeskotlin.ui.appearance3

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.SectionLabel
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography

/*
 * What the sheets behind the Appearance page are set from: a part's name with what it is for, a quiet line on the sheet's
 * margin, and what went wrong.
 */

/** Where a part of a sheet starts: its [name] in the serif, over two lines where it needs them, and what the part is for. */
@Composable
internal fun SheetPart(name: String, note: String? = null) {
    Column(
        Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 22.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        SectionLabel(name)
        if (note != null) Text(note, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
    }
}

/** A quiet line of a sheet, on the margin of its title. */
@Composable
internal fun SheetNote(words: String, modifier: Modifier = Modifier, color: Color = Theme[colors][textSecondary]) {
    Text(words, style = Theme[typography][bodySmall], color = color, modifier = modifier.fillMaxWidth().padding(horizontal = SheetGutter))
}

/** Why the last thing tried didn't work, said by a screen reader as it appears. */
@Composable
internal fun SheetProblem(words: String, modifier: Modifier = Modifier) {
    SheetNote(words, modifier.semantics { liveRegion = LiveRegionMode.Polite }, Theme[colors][danger])
}
