package dev.hermeskotlin.ui.automation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.SkyBackground
import dev.hermeskotlin.designsystem.components.scrollbar
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageBack
import dev.hermeskotlin.ui.components.PageGutter

/**
 * A page another app opens to set up what Luna does for it, such as Tasker's: its [title] and, under it, what it is about
 * ([subtitle]), then the form, with the one lit key ([save]) at the foot. Back leaves it as it was.
 */
@Composable
internal fun EntryPage(
    title: String,
    subtitle: String,
    save: String,
    onSave: () -> Unit,
    onBack: () -> Unit,
    canSave: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    SkyBackground(Modifier.fillMaxSize()) {
        // The sides and the foot are the page's own: its horizon goes to the edges of the screen.
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)), horizontalAlignment = Alignment.CenterHorizontally) {
            val scroll = rememberScrollState()
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .scrollbar(scroll)
                    .verticalScroll(scroll)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.widthIn(max = FormMost).fillMaxWidth().padding(bottom = 36.dp)) {
                    LunaPageHead(title, onBack = onBack, subtitle = subtitle)
                    content()
                }
            }
            HorizonFoot { Button(save, onClick = onSave, modifier = Modifier.fillMaxWidth(), size = ButtonSize.Large, enabled = canSave) }
        }
    }
}

/** What stands in place of an [EntryPage] that can't be used yet: its [title], and in [why] what to do about it. */
@Composable
internal fun EntryNotice(title: String, why: String, icon: ImageVector, onBack: () -> Unit) {
    SkyBackground(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Column(Modifier.padding(start = 4.dp, top = 4.dp)) { PageBack(onBack) }
            EmptyState(icon, title, why)
        }
    }
}

/** A quiet word about the form, at its end. */
@Composable
internal fun EntryNote(words: String) =
    Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.padding(start = PageGutter, end = PageGutter, top = 24.dp))

/** A field's side on an [EntryPage]: the page's margin, as its words have. */
internal val EntryFieldSide = PageGutter

private val FormMost = 640.dp
