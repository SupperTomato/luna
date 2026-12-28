package dev.hermeskotlin.ui.workspace

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.textSecondary

/**
 * What parts two panes, side by side when it's [upright]: a hairline that swells where one takes hold of it, once a
 * pointer is [near] enough to, and while it's [held]. A finger doesn't come near before it touches, so on a touch screen
 * it is always swollen there, only faintly. The caller gives it the strip that can be dragged; the line runs down the
 * middle of it, or [from] its start (its top, lying down) where the strip belongs to one side alone.
 */
@Composable
internal fun PaneLine(upright: Boolean, near: Boolean, held: Boolean, modifier: Modifier = Modifier, from: Dp? = null) {
    val line = Theme[colors][stroke]
    val handle = Theme[colors][textSecondary]
    val touch = !LocalDesktopLayout.current
    val swell = remember { Path() }
    val shown by animateFloatAsState(
        if (held) 1f else if (near) 0.7f else if (touch) 0.35f else 0f,
        if (lunaMotionAllowed()) tween(PANE_LINE_MILLIS) else snap(),
        label = "pane line",
    )
    Spacer(
        modifier
            .then(if (upright) Modifier.fillMaxHeight().width(PANE_LINE_STRIP) else Modifier.fillMaxWidth().height(PANE_LINE_STRIP))
            .drawBehind {
                val hair = 1.dp.toPx()
                val out = SWELL_THICK.toPx() * (0.6f + 0.4f * shown)
                val half = SWELL_LONG.toPx() / 2
                val at = when {
                    from == null -> (if (upright) size.width else size.height) / 2
                    upright && layoutDirection == LayoutDirection.Rtl -> size.width - from.toPx()
                    else -> from.toPx()
                }
                if (upright) drawRect(line, Offset(at - hair / 2, 0f), Size(hair, size.height)) else drawRect(line, Offset(0f, at - hair / 2), Size(size.width, hair))
                if (shown <= 0f) return@drawBehind
                // A sliver of light as on the Moon's edge: brightest and thickest halfway along, and gone into the line at
                // both ends. A curve stands half as far out as its control point.
                val ink = handle.fade(shown)
                val none = ink.copy(alpha = 0f)
                val mid = (if (upright) size.height else size.width) / 2
                swell.reset()
                if (upright) {
                    swell.moveTo(at, mid - half)
                    swell.quadraticTo(at - out, mid, at, mid + half)
                    swell.quadraticTo(at + out, mid, at, mid - half)
                } else {
                    swell.moveTo(mid - half, at)
                    swell.quadraticTo(mid, at - out, mid + half, at)
                    swell.quadraticTo(mid, at + out, mid - half, at)
                }
                swell.close()
                val light = arrayOf(0f to none, 0.5f to ink, 1f to none)
                drawPath(swell, if (upright) Brush.verticalGradient(*light, startY = mid - half, endY = mid + half) else Brush.horizontalGradient(*light, startX = mid - half, endX = mid + half))
            },
    )
}

/** How wide the strip round the line is, where the caller doesn't give it a width of its own. */
internal val PANE_LINE_STRIP = 12.dp
private val SWELL_THICK = 4.dp
private val SWELL_LONG = 120.dp
private const val PANE_LINE_MILLIS = 140
