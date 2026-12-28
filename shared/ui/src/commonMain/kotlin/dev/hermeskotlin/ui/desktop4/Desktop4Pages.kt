package dev.hermeskotlin.ui.desktop4

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.VerticalScrollbar
import dev.hermeskotlin.designsystem.components.skyBackground
import dev.hermeskotlin.designsystem.icons.ClipboardPaste
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Waypoints
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.NavRow
import dev.hermeskotlin.ui.windowControlsHeight
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jetbrains.compose.resources.stringResource

/** A page of desktop4's, for one gateway (its saved address). */
sealed interface Desktop4Page {
    val gateway: String

    data class Clipboard(override val gateway: String) : Desktop4Page
    data class Vault(override val gateway: String, val profile: String? = null) : Desktop4Page
}

/** Which of desktop4's pages is open over the app. */
object Desktop4Pages {
    private val _open = MutableStateFlow<Desktop4Page?>(null)
    val open: StateFlow<Desktop4Page?> = _open.asStateFlow()

    fun show(page: Desktop4Page) {
        _open.value = page
    }

    fun close() {
        _open.value = null
    }
}

/** Drawn once over the app (App.kt): whichever of desktop4's pages is open. */
@Composable
fun Desktop4Overlay() {
    val page by Desktop4Pages.open.collectAsState()
    AnimatedVisibility(page != null, enter = fadeIn(), exit = fadeOut()) {
        val shown = page ?: return@AnimatedVisibility
        PlatformBackHandler(enabled = true) { Desktop4Pages.close() }
        when (shown) {
            is Desktop4Page.Clipboard -> HostClipboardPage(shown.gateway)
            is Desktop4Page.Vault -> Vault4Page(shown.gateway, shown.profile)
        }
    }
}

/** Settings › Account: the ways to the gateway PC's clipboard and to the notes vault on it. */
@Composable
fun Desktop4GatewaySection(gateway: SavedGateway?) {
    gateway ?: return
    LunaGroup(stringResource(Res.string.d4_section), flat = true) {
        NavRow(
            stringResource(Res.string.d4_clip_title),
            stringResource(Res.string.d4_clip_row_detail),
            Glyphs.ClipboardPaste,
            onClick = { Desktop4Pages.show(Desktop4Page.Clipboard(gateway.url)) },
        )
        NavRow(
            stringResource(Res.string.d4_vault_title),
            stringResource(Res.string.d4_vault_row_detail),
            Glyphs.Waypoints,
            onClick = { Desktop4Pages.show(Desktop4Page.Vault(gateway.url)) },
        )
    }
}

/**
 * A page of this area: its title, Back (which closes the page unless [onBack] says otherwise), and its content, scrolling
 * unless [scroll] is off. A short window (the cover screen) leaves out the [subtitle], for the page's own rows to have the
 * room. It is drawn over the app, which neither shows through it nor takes its clicks.
 */
@Composable
internal fun Desktop4Scaffold(
    title: String,
    subtitle: String? = null,
    maxWidth: Dp = 640.dp,
    scroll: Boolean = true,
    onBack: () -> Unit = Desktop4Pages::close,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val short = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < 480.dp
    val state = rememberScrollState()
    Box(
        Modifier.fillMaxSize()
            // The ground first: a scheme without a sky (pure black, graphite) paints none of its own.
            .background(Theme[colors][background])
            .skyBackground()
            // Stops presses beside the column from reaching the app under it. They aren't consumed, as the desktop's
            // window is still dragged by the ones along its top.
            .pointerInput(Unit) {}
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = maxWidth).fillMaxSize()) {
            LunaPageHead(title, onBack, subtitle = subtitle.takeUnless { short }, maxLines = 3, actions = actions)
            Column(
                Modifier.fillMaxWidth().weight(1f)
                    .then(if (scroll) Modifier.verticalScroll(state) else Modifier)
                    .padding(start = PageCardSide, end = PageCardSide, bottom = if (scroll && !short) 32.dp else if (short) 8.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (short) 8.dp else 16.dp),
                content = content,
            )
        }
        // The desktop's scrollbar at the window's edge, below its buttons; a phone's thin thumb while it scrolls.
        if (scroll) {
            VerticalScrollbar(
                state,
                Modifier.align(Alignment.TopEnd).fillMaxHeight().padding(top = windowControlsHeight() + 4.dp, bottom = 4.dp, end = 2.dp),
            )
        }
    }
}
