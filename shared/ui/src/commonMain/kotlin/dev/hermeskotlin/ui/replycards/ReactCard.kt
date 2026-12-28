package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.replycards.ReactComponents
import dev.hermeskotlin.designsystem.LocalDesignWords
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.ReplyFence
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.icons.Atom
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.ui.chat.WidgetWebView
import dev.hermeskotlin.ui.chat.rememberWidgetTheme
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * A React component from a reply as a card: its name as the title, and Run, which (only then) loads the bundled React
 * and Sucrase, transpiles the component on the device and runs it in the sandboxed widget viewer: no network, files,
 * storage or gateway session. A component that fails shows its error there, with Retry. The code is in the card.
 */
@Composable
internal fun ReactCard(component: ReactComponents.Component, fence: ReplyFence) {
    var running by remember { mutableStateOf(false) }
    FenceCardFrame(component.title, Glyphs.Atom, fence.code, fence.language, fence.style) {
        SandboxOffer(stringResource(Res.string.rcards_react), component.lines, stringResource(Res.string.rcards_react_run)) { running = true }
    }
    if (running) ReactViewer(component, onClose = { running = false })
}

@Composable
private fun ReactViewer(component: ReactComponents.Component, onClose: () -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var problem by remember(attempt) { mutableStateOf<String?>(null) }
    // Read from the app's own resources on the tap, never before.
    val runtime by produceState<String?>(null) {
        value = runCatching { Res.readBytes("files/replycards/react-runtime.js").decodeToString() }.getOrNull() ?: ""
    }
    CardViewer(
        component.title,
        onClose,
        actions = {
            IconButton(Glyphs.RefreshCw, contentDescription = stringResource(Res.string.rcards_react_retry), onClick = { attempt++ }, tint = Theme[colors][textSecondary])
        },
    ) {
        val theme = rememberWidgetTheme()
        when (val js = runtime) {
            null -> {
                val loading = LocalDesignWords.current.loading
                Skeleton(Modifier.semantics { contentDescription = loading }.fillMaxSize().padding(PageCardSide), RoundedCornerShape(Theme[radii][radiusLarge]))
            }
            "" -> ViewerProblem(stringResource(Res.string.rcards_viewer_unavailable))
            else -> {
                val page = remember(component, js) { ReactComponents.page(component, js) }
                key(attempt) {
                    if (problem == null) WidgetWebView(page, theme, component.title, Modifier.fillMaxSize(), onReport = {}, onFailure = { problem = it })
                }
            }
        }
        problem?.let { ViewerProblem(it, onRetry = { attempt++ }) }
    }
}
