package dev.hermeskotlin.ui.memorybots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.components.PageBack
import dev.hermeskotlin.ui.isDesktop

// What the sheets of a bot's memory and persona have in common, over the parts every sheet has (chat/LunaSheetParts.kt).

/** The title of the one thing a sheet shows in its list's place, after the way back to that list. */
@Composable
internal fun SheetItemTitle(title: String, subtitle: String?, onBack: () -> Unit) {
    val back = remember { FocusRequester() }
    // The row that opened it is gone: on a desktop Back takes the focus, so that Escape still reaches the sheet.
    LaunchedEffect(Unit) { if (isDesktop) runCatching { back.requestFocus() } }
    LunaSheetTitle(
        title,
        subtitle,
        // The arrow stands well inside its own target: this much further out it is on the sheet's margin, as on a page.
        Modifier.offset(x = if (LocalDesktopLayout.current) (-14).dp else (-20).dp),
        leading = { Box(Modifier.focusRequester(back)) { PageBack(onBack) } },
    )
}

/** What a sheet has to be read of one thing, scrolling in the room its title and its key leave it. */
@Composable
internal fun ColumnScope.SheetReading(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 420.dp).verticalScrollWithBar().padding(horizontal = LunaSheetEdge)) { content() }
}

/** The one key a sheet ends with, over its whole width: lit, or in the danger's colour where it erases something ([danger]). */
@Composable
internal fun SheetKey(words: String, onClick: () -> Unit, enabled: Boolean = true, loading: Boolean = false, danger: Boolean = false) {
    Button(
        words,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 16.dp),
        variant = if (danger) ButtonVariant.Danger else ButtonVariant.Primary,
        size = ButtonSize.Large,
        enabled = enabled,
        loading = loading,
    )
}
