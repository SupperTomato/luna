package dev.hermeskotlin.ui.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.scrollbar
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.CircleAlert
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.admin.LunaHermesNotice
import dev.hermeskotlin.ui.admin.LunaHermesTone
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.settings.LunaStack

/**
 * The room under a small page's head: the [content], which scrolls and stands as far in as a settings page's rows do, and
 * in view under it the [keys] with the [problem] their last try ran into. In a window too short for both (a cover screen, a
 * phone on its side with the keyboard up) the keys come last in the scroll instead, so they never cover the field being
 * typed in.
 */
@Composable
internal fun FootedPage(problem: String?, keys: (@Composable ColumnScope.() -> Unit)?, content: @Composable () -> Unit) {
    val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pinned = maxHeight >= FOOT_ROOM
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxWidth().scrollbar(scroll).verticalScroll(scroll)) {
                LunaStack(
                    Modifier.fillMaxWidth().padding(start = PageCardSide, end = PageCardSide, top = 4.dp, bottom = 20.dp),
                    spacing = 18.dp,
                    content = content,
                )
                if (!pinned) PageFoot(problem, keys)
            }
            if (pinned) {
                val edge = Theme[colors][stroke]
                PageFoot(
                    problem,
                    keys,
                    // A hairline while more of the page lies under the keys, and none once it's all been seen.
                    Modifier.drawBehind {
                        val line = 1.dp.toPx()
                        if (scroll.canScrollForward) drawLine(edge, Offset(0f, line / 2), Offset(size.width, line / 2), line)
                    },
                )
            }
        }
    }
}

/** What stands at a page's foot: the [problem] in a pane's place, then the [keys] on the margin of the page's words. */
@Composable
private fun PageFoot(problem: String?, keys: (@Composable ColumnScope.() -> Unit)?, modifier: Modifier = Modifier) {
    if (problem == null && keys == null) return
    Column(modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (problem != null) PageProblem(problem, Modifier.padding(horizontal = PageCardSide))
        if (keys != null) Column(Modifier.fillMaxWidth().padding(horizontal = PageGutter), verticalArrangement = Arrangement.spacedBy(6.dp), content = keys)
    }
}

/** A key at a page's foot, as wide as the page's words. The first is what the page is for; any other is quieter and stands under it. */
@Composable
internal fun FootKey(
    text: String,
    onClick: () -> Unit,
    variant: ButtonVariant = ButtonVariant.Primary,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
) {
    Button(text, onClick = onClick, modifier = Modifier.fillMaxWidth(), variant = variant, size = ButtonSize.Large, enabled = enabled, loading = loading, leadingIcon = icon)
}

/**
 * Why the last try failed, said by a screen reader as it appears and copyable on the desktop. A gateway's endless
 * reason scrolls in its own place rather than push the keys under it off the page.
 */
@Composable
internal fun PageProblem(message: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().heightIn(max = PROBLEM_MAX).verticalScrollWithBar()) {
        CopyableOnDesktop {
            LunaHermesNotice(Glyphs.CircleAlert, message, LunaHermesTone.Bad, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}

/** The least height that still shows a field, with its label and note, over the keys in view. */
private val FOOT_ROOM = 280.dp

/** How tall a [PageProblem] grows before it scrolls. */
private val PROBLEM_MAX = 140.dp
