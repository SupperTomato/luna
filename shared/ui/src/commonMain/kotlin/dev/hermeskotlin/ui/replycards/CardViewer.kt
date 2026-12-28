package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.Dialog
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.ui.DialogStatusBarAppearance
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.fullScreenDialogProperties
import kotlin.math.pow

/**
 * What a card holds, by itself over the whole window: a drawing too wide for the chat, a page or a component that runs.
 * Its name stands beside Back, what can be done with it at the line's end, and the rest of the window is its own.
 */
@Composable
internal fun CardViewer(title: String, onClose: () -> Unit, actions: @Composable RowScope.() -> Unit = {}, content: @Composable () -> Unit) {
    val ground = Theme[colors][background]
    Dialog(onDismissRequest = onClose, properties = fullScreenDialogProperties()) {
        DialogStatusBarAppearance(lightBackground = ground.luminance() > 0.5f)
        Column(Modifier.fillMaxSize().background(ground).windowInsetsPadding(WindowInsets.safeDrawing)) {
            LunaPageHead(title, onBack = onClose, large = false, actions = actions)
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { content() }
        }
    }
}

private const val ZOOM_LEAST = 0.5f
private const val ZOOM_MOST = 8f

/** How close a double tap goes, and what one turn of the wheel does. */
private const val ZOOM_TAP = 2.5f
private const val ZOOM_WHEEL = 1.12f

/**
 * A drawing one looks at closely. Two fingers or the wheel zoom around where they are, one finger or the mouse moves it,
 * and a double tap goes close and back to the whole. However far it is moved, some of it stays in sight.
 */
@Composable
internal fun ZoomBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var room by remember { mutableStateOf(IntSize.Zero) }
    var drawn by remember { mutableStateOf(IntSize.Zero) }

    // Keeps the point under [at] where it is while the drawing grows or shrinks, then moves by [pan].
    fun zoom(by: Float, at: Offset, pan: Offset = Offset.Zero) {
        val next = (scale * by).coerceIn(ZOOM_LEAST, ZOOM_MOST)
        val fromMiddle = at - Offset(room.width / 2f, room.height / 2f)
        val moved = fromMiddle - (fromMiddle - offset) * (next / scale) + pan
        val wide = drawn.width * next / 2
        val high = drawn.height * next / 2
        offset = Offset(moved.x.coerceIn(-wide, wide), moved.y.coerceIn(-high, high))
        scale = next
    }

    Box(
        modifier
            .clipToBounds()
            .onSizeChanged { room = it }
            .pointerInput(Unit) { detectTransformGestures { centroid, pan, by, _ -> zoom(by, centroid, pan) } }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { at ->
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            zoom(ZOOM_TAP / scale, at)
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        // A list in the drawing has the wheel first.
                        val turned = event.changes.firstOrNull { !it.isConsumed && it.scrollDelta.y != 0f } ?: continue
                        if (event.type != PointerEventType.Scroll) continue
                        zoom(ZOOM_WHEEL.pow(-turned.scrollDelta.y.coerceIn(-3f, 3f)), turned.position)
                        turned.consume()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .onSizeChanged { drawn = it }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        ) { content() }
    }
}
