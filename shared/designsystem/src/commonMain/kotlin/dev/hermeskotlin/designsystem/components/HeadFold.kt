package dev.hermeskotlin.designsystem.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** The fold of the page drawn here; null where its head stays as it is. */
val LocalHeadFold = staticCompositionLocalOf<HeadFold?> { null }

/**
 * How far a page's head is folded into its bar. Scrolling down takes the large title away first and then moves the page;
 * scrolling up brings it back once the page is at its top. Let go in between, it goes on to the nearer end, at once where
 * nothing [moves]. A page that fits its window keeps its head.
 *
 * It goes round the page as its nested scroll, and the head reads it from [LocalHeadFold]: see [FoldsItsHead].
 */
@Stable
class HeadFold(private val moves: Boolean = true) : NestedScrollConnection {
    /** By how much the head is shorter now, in pixels. */
    var gone by mutableFloatStateOf(0f)
        private set

    /** How much shorter it can get: the head says so once it has been measured. */
    var most = 0f

    /** [gone] of [most], 0 to 1. */
    val part: Float get() = if (most > 0f) (gone / most).coerceIn(0f, 1f) else 0f

    /** What scrolls under the head. */
    private val under = mutableListOf<ScrollableState>()
    private var settling: Job? = null

    internal fun add(state: ScrollableState) {
        under += state
    }

    internal fun remove(state: ScrollableState) {
        under -= state
    }

    /** The head has left; the next one comes unfolded. */
    fun forget() {
        settling?.cancel()
        gone = 0f
        most = 0f
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (most <= 0f || available.y == 0f) return Offset.Zero
        settling?.cancel()
        val down = available.y < 0f
        val scrolls = under.isEmpty() || under.any { it.canScrollForward || it.canScrollBackward }
        val atTop = under.isNotEmpty() && under.none { it.canScrollBackward }
        return if (if (down) scrolls else atTop) take(available.y) else Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (available.y > 0f && most > 0f) take(available.y) else Offset.Zero

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        val end = if (gone < most / 2) 0f else most
        when {
            gone == end -> Unit
            !moves -> gone = end
            else -> coroutineScope {
                settling = launch { animate(gone, end, animationSpec = tween(SETTLES, easing = FastOutSlowInEasing)) { value, _ -> gone = value } }
            }
        }
        return Velocity.Zero
    }

    /** Folds or unfolds by [y], a finger's own direction, and says how much of it that took. */
    private fun take(y: Float): Offset {
        val before = gone
        gone = (before - y).coerceIn(0f, most)
        return Offset(0f, before - gone)
    }

    private companion object {
        const val SETTLES = 220
    }
}

/** The fold for the page that is [what], new for another one; where [moves] is false it doesn't glide. */
@Composable
fun rememberHeadFold(what: Any?, moves: Boolean = true): HeadFold = remember(what, moves) { HeadFold(moves) }

/** [page] with its head folding on [fold], which has to be the nested scroll of what holds it. */
@Composable
fun FoldsItsHead(fold: HeadFold, page: @Composable () -> Unit) = CompositionLocalProvider(LocalHeadFold provides fold, content = page)

/** Lets the page's head know what scrolls under it, so that it folds only where there is more to see. */
@Composable
fun TellsTheHead(state: ScrollableState) {
    val fold = LocalHeadFold.current ?: return
    DisposableEffect(fold, state) {
        fold.add(state)
        onDispose { fold.remove(state) }
    }
}
