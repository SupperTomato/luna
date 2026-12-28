package dev.hermeskotlin.ui.browser4

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.halo
import dev.hermeskotlin.designsystem.skyGlow
import dev.hermeskotlin.designsystem.skyTop
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.ui.workspace.PANE_LINE_STRIP
import dev.hermeskotlin.ui.workspace.PaneLine

/**
 * The docked pane beside the chat, parted from it by a hairline. Over its start edge lies the strip that drags it ([edge]):
 * the line swells as a pointer nears it. [resizable] false (a book fold keeps the pane to its page) leaves the
 * line alone. The strip is as wide as the pane keeps its picture in from its sides, so on a desktop, where the browser takes
 * every pointer over it, there is always room to take hold.
 */
@Composable
internal fun Browser4SideFrame(
    modifier: Modifier = Modifier,
    resizable: Boolean = true,
    edge: @Composable BoxScope.(Modifier) -> Unit = {},
    pane: @Composable BoxScope.() -> Unit,
) {
    val hover = remember { MutableInteractionSource() }
    val near by hover.collectIsHoveredAsState()
    Box(modifier) {
        Box(Modifier.fillMaxSize(), content = pane)
        Box(Modifier.align(Alignment.CenterStart).width(PANE_LINE_STRIP).fillMaxHeight().hoverable(hover, enabled = resizable)) {
            if (resizable) PaneLine(upright = true, near = near, held = false, from = 0.dp)
            else Box(Modifier.align(Alignment.CenterStart).width(1.dp).fillMaxHeight().background(Theme[colors][stroke]))
            edge(Modifier.fillMaxSize())
        }
    }
}

/** The foot of the pane over the top of a chat: the hairline that ends it, which swells where one folds it away by. */
@Composable
internal fun Browser4SheetHandle(modifier: Modifier = Modifier) = PaneLine(upright = false, near = true, held = false, modifier = modifier.fillMaxWidth().height(HANDLE_HEIGHT), from = HANDLE_HEIGHT - 4.dp)

private val HANDLE_HEIGHT = 22.dp

/**
 * Behind a pane over the top of the chat (the phone's sheet and bar, table-top's upright half): the sky carried on up
 * from the chat's. The ground is the sky's top colour, and the chat's own ground ([chatHeight] tall, as the chat screen
 * paints it) is laid just below, out of sight, so only its glows reach up into the pane, as they would if the sky went
 * on. Both sides of the join are then the same colour, with no step.
 */
@Composable
internal fun Browser4SheetBackdrop(chatHeight: Dp, modifier: Modifier = Modifier) {
    val sky = Theme[colors][skyGlow].alpha > 0f
    Box(modifier.clipToBounds().background(Theme[colors][if (sky) skyTop else background])) {
        Box(
            Modifier.fillMaxWidth()
                .layout { measurable, constraints ->
                    val tall = chatHeight.roundToPx().coerceAtLeast(1)
                    val placeable = measurable.measure(constraints.copy(minHeight = tall, maxHeight = tall))
                    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, constraints.maxHeight) }
                }
                .background(Theme[colors][background])
                .halo(),
        )
    }
}
