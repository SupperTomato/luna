package dev.hermeskotlin.ui.assistant

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.components.HorizonRise
import dev.hermeskotlin.designsystem.components.HorizonShape
import dev.hermeskotlin.designsystem.components.horizon

/**
 * What Luna lays over another app, the assistant or the question about a selection: the Moon's horizon from side to side
 * at the foot of the screen, down under the system's bar, and as low as what stands on it. [content] is given the height
 * the bar and the keyboard leave of the screen, and stands over both.
 */
@Composable
internal fun OverAppPanel(content: @Composable BoxScope.(window: Dp) -> Unit) {
    val under = WindowInsets.navigationBars.union(WindowInsets.ime).asPaddingValues().calculateBottomPadding()
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        val window = (maxHeight - under).coerceAtLeast(0.dp)
        Box(
            Modifier
                .fillMaxWidth()
                .horizon()
                .clip(HorizonShape())
                // Taps on the panel stay on it. It's no button either, so a screen reader reads each reply on its own.
                .pointerInput(Unit) { detectTapGestures {} }
                .padding(bottom = under)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            contentAlignment = Alignment.TopCenter,
        ) { content(window) }
    }
}

/** How the content of an [OverAppPanel] stands on it: [most] tall, no wider than a line reads well, and clear of the curve. */
internal fun Modifier.overAppColumn(most: Dp): Modifier =
    widthIn(max = PanelMost).fillMaxWidth().heightIn(max = most).padding(top = HorizonRise + 12.dp)

/** On a tablet the ground still goes from side to side, and its content keeps to this. */
private val PanelMost = 640.dp

private val ScrollFade = 28.dp
