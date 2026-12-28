package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Lock
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * A held recording's slides, measured from where the finger landed: back past [cancelPx] (left, or right in a
 * right-to-left layout) throws it away, up past [lockPx] locks it so the finger can let go while it goes on. Whichever
 * way the finger went further decides, so a diagonal drag doesn't do both; once one has, the rest of the drag does
 * nothing. Doomie's thresholds: 92 dp back, 58 dp up.
 */
internal class Dictation3Slide(private val cancelPx: Float, private val lockPx: Float, private val rtl: Boolean = false) {
    enum class Outcome { None, Cancel, Lock }

    /** How far towards the cancel line (0..1) and the lock (0..1) the finger is now. */
    var cancelProgress = 0f
        private set
    var lockProgress = 0f
        private set

    /** The slide decided already: Cancel or Lock, until [reset]. */
    var outcome = Outcome.None
        private set

    fun reset() {
        cancelProgress = 0f
        lockProgress = 0f
        outcome = Outcome.None
    }

    /** The finger is [dx], [dy] away from where it landed (y grows down). */
    fun move(dx: Float, dy: Float): Outcome {
        if (outcome != Outcome.None) return Outcome.None
        val back = if (rtl) dx else -dx
        val up = -dy
        cancelProgress = (back / cancelPx).coerceIn(0f, 1f)
        lockProgress = (up / lockPx).coerceIn(0f, 1f)
        outcome = when {
            back >= cancelPx && back >= up -> Outcome.Cancel
            up >= lockPx && up > back -> Outcome.Lock
            else -> Outcome.None
        }
        return outcome
    }
}

/**
 * Where the ✕ a held recording can be dropped on sits, in the mic's own coordinates: [DICT3_DROP_DX] before the mic's
 * centre, as wide as [DICT3_DROP_SIZE]. Let go inside it grown by [slopPx] on each side (a dragging finger is less
 * precise than a tap: Orca's 12 px) throws the recording away.
 */
internal fun dictation3DropTarget(micSize: Float, density: Float, rtl: Boolean): Rect {
    val centre = micSize / 2f
    val dx = DICT3_DROP_DX.value * density
    val half = DICT3_DROP_SIZE.value * density / 2f
    val x = if (rtl) centre + dx else centre - dx
    return Rect(x - half, centre - half, x + half, centre + half)
}

/** Whether [at] (the mic's coordinates) is on [target] grown by [slopPx]. */
internal fun dictation3DroppedOn(at: Offset, target: Rect, slopPx: Float): Boolean =
    at.x >= target.left - slopPx && at.x <= target.right + slopPx && at.y >= target.top - slopPx && at.y <= target.bottom + slopPx

/** The drop zone reaches this far past the ✕ (Orca's DROP_SLOP), in pixels. */
internal const val DICT3_DROP_SLOP_PX = 12f
internal val DICT3_CANCEL_DISTANCE: Dp = 92.dp
internal val DICT3_LOCK_DISTANCE: Dp = 58.dp
internal val DICT3_DROP_DX: Dp = 72.dp
internal val DICT3_DROP_SIZE: Dp = 40.dp

/**
 * What a held recording shows around the mic it's held on ([micSize] square): beside it the ✕ to slide back to and let go
 * on, over it the lock to slide up to, each with its words before it. As the finger nears the one, the other goes. Drawn in
 * a popup over the composer so nothing clips it; the touches stay with the mic.
 */
@Composable
internal fun Dictation3SlideHints(micSize: Dp, cancelProgress: Float, lockProgress: Float) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val rim = with(LocalDensity.current) { HINTS_RIM.roundToPx() }
    val position = remember(rtl, rim) { Dictation3HintsPosition(rtl, rim) }
    val rest = Theme[colors][textSecondary]
    Popup(popupPositionProvider = position, properties = PopupProperties(focusable = false)) {
        Box(
            Modifier.padding(HINTS_RIM).size(HINTS_WIDTH, micSize + DICT3_LOCK_DISTANCE + DICT3_DROP_SIZE),
            contentAlignment = Alignment.BottomEnd,
        ) {
            // The ✕ stands where the drop target is (dictation3DropTarget), its middle level with the mic's.
            val past = micSize / 2 + DICT3_DROP_DX - DICT3_DROP_SIZE / 2
            SlideHint(
                words = stringResource(Res.string.dict3_slide_cancel),
                icon = Glyphs.X,
                tint = lerp(rest, Theme[colors][danger], cancelProgress),
                said = 1f - cancelProgress,
                modifier = Modifier
                    .offset(x = -past)
                    .faded(1f - lockProgress)
                    .widthIn(max = HINTS_WIDTH - past)
                    .height(micSize)
                    .wrapContentHeight(unbounded = true),
                grown = 1f + 0.15f * cancelProgress,
            )
            // It rises before the finger, which would cover it.
            SlideHint(
                words = stringResource(Res.string.dict3_slide_lock),
                icon = Glyphs.Lock,
                tint = lerp(rest, Theme[colors][accentText], lockProgress),
                said = 1f,
                modifier = Modifier
                    .offset(x = (DICT3_DROP_SIZE - micSize) / 2, y = -(micSize + (DICT3_LOCK_DISTANCE - 16.dp) * lockProgress))
                    .faded(1f - cancelProgress),
            )
        }
    }
}

/** One way a held finger can slide: what it does in [words], fainter the less they are [said], then the [icon] it slides to. */
@Composable
private fun SlideHint(words: String, icon: ImageVector, tint: Color, said: Float, modifier: Modifier = Modifier, grown: Float = 1f) {
    Row(modifier.softGround().padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            words,
            style = Theme[typography][bodySmall],
            color = Theme[colors][textColor].fade(said),
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Box(Modifier.size(DICT3_DROP_SIZE).scale(grown), contentAlignment = Alignment.Center) {
            UnstyledIcon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
    }
}

/** Fades without a layer of its own size, which would cut off the soft ground around what is faded. */
private fun Modifier.faded(by: Float): Modifier = graphicsLayer {
    alpha = by
    compositingStrategy = CompositingStrategy.ModulateAlpha
}

/** The hints' popup: its bottom corner [rim] past the mic's own (bottom right, or bottom left right to left). */
private class Dictation3HintsPosition(private val rtl: Boolean, private val rim: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = if (rtl) anchorBounds.left - rim else anchorBounds.right + rim - popupContentSize.width
        return IntOffset(x, anchorBounds.bottom + rim - popupContentSize.height)
    }
}

/** From the mic's end back to where the words may start. With the rim it fits beside the mic on the narrowest phone. */
private val HINTS_WIDTH = 240.dp

/** Room in the popup's window for the soft ground round the hints. */
private val HINTS_RIM = 10.dp

/** A small lock on the mic while a held recording is locked: it goes on hands-free, a tap finishes it. */
@Composable
internal fun Dictation3LockedBadge(modifier: Modifier = Modifier) {
    UnstyledIcon(Glyphs.Lock, contentDescription = stringResource(Res.string.dict3_slide_locked), tint = Theme[colors][accentText], modifier = modifier.size(12.dp))
}
