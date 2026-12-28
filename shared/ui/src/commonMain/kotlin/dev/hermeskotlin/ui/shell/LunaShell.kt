package dev.hermeskotlin.ui.shell

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.FoldsItsHead
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.designsystem.components.SidebarLayout
import dev.hermeskotlin.designsystem.components.SidebarState
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.components.rememberHeadFold
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.PlatformBackSwipe
import dev.hermeskotlin.ui.coverPointer
import dev.hermeskotlin.ui.isDesktop

/**
 * How the chat list draws itself, as the shell around it asks: [Classic] is the old sidebar (previews and tests that
 * draw it alone), [Home] a phone's home screen (the greeting, the filters, the list's cards and the floating dock),
 * [Nav] the wide screens' docked sidebar (the menu's pages as rows, then the chats).
 */
enum class LunaListMode { Classic, Home, Nav }

/** The [LunaListMode] the chat list is drawn in here. */
val LocalLunaListMode = compositionLocalOf { LunaListMode.Classic }

/**
 * The app's frame around the chats. A phone ([docked] false) shows one screen at a time: Home ([homeShown]: the chat
 * list and its pages, with the floating dock), or the chat. A wide window docks the list beside the chat in
 * [sidebar], as before. [docked] is set by [LunaShellLayout] from the window's size.
 */
@Stable
class LunaShellState internal constructor(val sidebar: SidebarState, homeShown: Boolean) {
    /** The list is docked beside the content (a tablet, an unfolded foldable, a desktop window). */
    var docked by mutableStateOf(false)
        internal set

    /** On a phone, Home rather than the chat. Phones open on Home. */
    var homeShown by mutableStateOf(homeShown)
        private set

    /** How far a back swipe over the chat has come, 0 to 1, while the finger can still think better of it. */
    var backSwipe by mutableFloatStateOf(0f)
        internal set

    /** The chat list is in view: Home on a phone, the docked sidebar left open on a wide screen. */
    val listShown: Boolean get() = if (docked) sidebar.isOpen else homeShown

    /** Home covers the chat (a phone's): what the chat would show over it (a banner, a toast) waits. */
    val listOver: Boolean get() = !docked && homeShown

    /** Home, on a phone; a wide screen's docked list opens. */
    suspend fun showList() {
        if (docked) sidebar.open() else homeShown = true
    }

    /** The chat (or what's open in its place), on a phone; a wide screen's list stays as it is. */
    fun showContent() {
        if (!docked) homeShown = false
    }

    /** The chat's list button: Home and back on a phone, the docked list folded or opened on a wide screen. */
    suspend fun toggleList() {
        if (docked) sidebar.toggle() else homeShown = !homeShown
    }

    /** Home, at once (the phone's Back from the chat). */
    fun showHome() {
        homeShown = true
        backSwipe = 0f
    }
}

/**
 * A [LunaShellState] over [sidebar] that keeps whether Home shows through a rotation or a process restart. Phones open
 * on Home; a desktop window too narrow to dock the list opens on the chat, as its drawer started closed.
 */
@Composable
fun rememberLunaShellState(sidebar: SidebarState, desktop: Boolean = isDesktop): LunaShellState =
    rememberSaveable(sidebar, saver = Saver(save = { it.homeShown }, restore = { LunaShellState(sidebar, it) })) {
        LunaShellState(sidebar, homeShown = !desktop)
    }

/**
 * Lays out [list] and [content] as [shell] says: docked side by side ([SidebarLayout], resizable as before) where the
 * window has room, else one at a time, the chat coming forward out of Home. Both keep everything they remember across the
 * switch (an unfolded phone, a resized window): they move, rather than being drawn again.
 */
@Composable
fun LunaShellLayout(
    shell: LunaShellState,
    dockedBreakpoint: Dp?,
    dockedWidth: Dp,
    onDockedWidthChange: ((Dp) -> Unit)?,
    /** On the whole shell; [Unreachable] while a page drawn over all of it is open. */
    modifier: Modifier = Modifier,
    list: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val latestList by rememberUpdatedState(list)
    val latestContent by rememberUpdatedState(content)
    val movableList = remember { movableContentOf { latestList() } }
    val movableContent = remember { movableContentOf { latestContent() } }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val direction = LocalLayoutDirection.current
        val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
        val sides = with(density) { (insets.getLeft(this, direction) + insets.getRight(this, direction)).toDp() }
        val docked = dockedBreakpoint?.let { maxWidth >= it } ?: lunaListDocks(maxWidth, maxHeight, sides, dockedWidth)
        // Set while composing, so this frame's readers (Back, the dock) already see it.
        if (shell.docked != docked) shell.docked = docked
        if (docked) {
            SidebarLayout(
                state = shell.sidebar,
                sidebar = { movableList() },
                // Docked: decided here, so the layout never disagrees.
                dockedBreakpoint = 0.dp,
                dockedWidth = dockedWidth,
                onDockedWidthChange = onDockedWidthChange,
            ) { movableContent() }
        } else {
            LunaPhoneFrame(shell.homeShown, shell.backSwipe, home = movableList, chat = movableContent)
        }
    }
}

/**
 * Whether the list docks beside the chat in a window [width] by [height] (the design system's rule for its sidebar):
 * from 840dp wide always; narrower, when the chat beside a [listWidth] list still gets a phone's 360dp and the
 * window is a screen's height, not a phone's on its side. [sideInsets] come off the width.
 */
fun lunaListDocks(width: Dp, height: Dp, sideInsets: Dp, listWidth: Dp): Boolean =
    width >= 840.dp || height >= 480.dp && width - sideInsets - listWidth - 1.dp >= 360.dp

/**
 * A phone's two screens, one at a time. Home is the ground everything starts from, and a chat comes forward out of it:
 * Home passes by and is gone before the chat is there, so their words never cross, and Back takes the same way home. The
 * one out of sight is out of reach too: no screen reader, no keyboard focus, no touch. Under a back swipe ([swipe]) the chat
 * draws away with the finger, and settles again when it lets go.
 */
@Composable
private fun LunaPhoneFrame(homeShown: Boolean, swipe: Float, home: @Composable () -> Unit, chat: @Composable () -> Unit) {
    val still = LocalLunaMotion.current == false
    val forward by animateFloatAsState(if (homeShown) 0f else 1f, if (still) snap() else tween(FORWARD_MILLIS, easing = FORWARD), label = "chat forward")
    val drawn by animateFloatAsState(if (still) 0f else swipe, if (still || swipe > 0f) snap() else tween(FORWARD_MILLIS, easing = FORWARD), label = "back swipe")
    Box(Modifier.fillMaxSize().background(Theme[colors][background])) {
        Box(
            Modifier
                .fillMaxSize()
                .zIndex(if (homeShown) 1f else 0f)
                .graphicsLayer {
                    alpha = (1f - forward / PASSED).coerceIn(0f, 1f)
                    val near = 1f + PASSING * forward
                    scaleX = near
                    scaleY = near
                }
                .then(if (homeShown) Modifier else Unreachable)
                .coverPointer(),
        ) { home() }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = ((forward - PASSED) / (1f - PASSED)).coerceIn(0f, 1f) * (1f - SWIPE_DIMS * drawn)
                    val near = 1f - PASSING * (1f - forward) - SWIPE_DRAWS * drawn
                    scaleX = near
                    scaleY = near
                }
                .then(if (homeShown) Unreachable else Modifier)
                .coverPointer(),
        ) { chat() }
    }
}

/**
 * A page that takes another's place comes forward as a chat does out of Home: each time [what] changes, what is drawn
 * here grows the last bit to its size out of the ground it stands on, in sight from its first frame ([shownFrom]). The first one is simply there, unless it is itself
 * what was opened ([opened]). Give it to what stands on a ground of its own, so that two pages' words never cross.
 */
@Composable
internal fun Modifier.comesForward(what: Any?, opened: Boolean = false): Modifier {
    val moves = lunaMotionAllowed()
    val seen = remember { SeenPage() }
    val along = remember(what) {
        Animatable(if (moves && (opened || seen.any)) 0f else 1f).also { seen.any = true }
    }
    LaunchedEffect(along) { along.animateTo(1f, tween(PAGE_MILLIS, easing = FORWARD)) }
    return graphicsLayer {
        alpha = shownFrom(along.value)
        val near = 1f - PAGE_PASSING * (1f - along.value)
        scaleX = near
        scaleY = near
    }
}

/**
 * A page over the whole app (Settings, a bot's editor): the ground is there at once, so nothing under it shows through,
 * and the page comes forward on it.
 */
@Composable
internal fun LunaPageOver(page: @Composable () -> Unit) {
    val fold = rememberHeadFold(Unit, lunaMotionAllowed())
    Box(Modifier.fillMaxSize().background(Theme[colors][background]).coverPointer()) {
        Box(Modifier.fillMaxSize().comesForward(Unit, opened = true).nestedScroll(fold)) { FoldsItsHead(fold, page) }
    }
}

/** Whether a page has been shown here before the one that is. */
private class SeenPage {
    var any = false
}

/** A page's own way forward: shorter and slighter than a chat's, as pages are turned more often. */
internal const val PAGE_MILLIS = 240
internal const val PAGE_PASSING = 0.02f

/** How long a chat takes to come forward, most of the way at once and settling after. */
private const val FORWARD_MILLIS = 360
internal val FORWARD = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** How much larger Home gets as it passes, and how much smaller the chat starts. */
private const val PASSING = 0.05f

/** How much smaller and dimmer the chat is at the end of a back swipe. */
private const val SWIPE_DRAWS = 0.14f
private const val SWIPE_DIMS = 0.45f

/** How far along Home has passed out of sight and the chat begins to show. */
private const val PASSED = 0.3f

/** Out of sight: nothing for a screen reader, and Tab doesn't go in. */
internal val Unreachable: Modifier = Modifier
    .clearAndSetSemantics { }
    .focusProperties { onEnter = { cancelFocusChange() } }
    .focusGroup()

/**
 * Back on a phone ([shell] not docked): in the chat ([chatShown]: nothing over it), Back goes to Home; on Home nothing
 * here takes it, so the system leaves the app. A desktop window too narrow to dock the list (only at a large zoom)
 * goes back from Home to the chat instead, as its drawer did; a desktop's Back is Escape.
 */
@Composable
fun LunaHomeBackHandler(shell: LunaShellState, chatShown: Boolean, onShowContent: () -> Unit, desktop: Boolean = isDesktop) {
    PlatformBackSwipe(enabled = !desktop && !shell.docked && !shell.homeShown && chatShown, onProgress = { shell.backSwipe = it }) { shell.showHome() }
    PlatformBackHandler(enabled = desktop && shell.listOver) { onShowContent() }
}
