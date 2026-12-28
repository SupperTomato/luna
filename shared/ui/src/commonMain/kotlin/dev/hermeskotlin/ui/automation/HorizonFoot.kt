package dev.hermeskotlin.ui.automation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.components.HorizonRise
import dev.hermeskotlin.designsystem.components.horizon
import dev.hermeskotlin.ui.components.PageGutter

/**
 * The foot of a page that ends in something to do: the Moon's horizon from side to side, down under the system's bar and up
 * over the keyboard, with [content] on the page's margin. What scrolls above it goes dark before it reaches the curve.
 */
@Composable
internal fun HorizonFoot(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .horizon(veil = FootVeil)
            // A tap beside a key stays on the foot.
            .pointerInput(Unit) { }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = FootMost).fillMaxWidth().padding(start = PageGutter, end = PageGutter, top = HorizonRise + 12.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

private val FootVeil = 28.dp

/** On a wide window the foot's keys stay within reach of each other. */
private val FootMost = 640.dp
