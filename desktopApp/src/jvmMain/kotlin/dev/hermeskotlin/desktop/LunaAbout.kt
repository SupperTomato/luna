package dev.hermeskotlin.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LunaMark
import dev.hermeskotlin.designsystem.atMost
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.RealMoon
import dev.hermeskotlin.designsystem.components.skyBackground
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.display
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.desktop.resources.*
import dev.hermeskotlin.ui.KeyCaps
import dev.hermeskotlin.ui.LunaTheme
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.lunaCredit
import org.jetbrains.compose.resources.stringResource

internal val LUNA_ABOUT_SIZE = DpSize(640.dp, 400.dp)

/** How wide the words' side is. The rest of the window is the Moon's, which starts clear of the window's own buttons. */
private val WORDS_SIDE = 368.dp
private val ABOUT_MOON = 380.dp

/** Luna's About window, from the tray or macOS's app menu: one size, in the middle of the screen, closed with Esc or Close. */
@Composable
fun LunaAboutWindow(visible: Boolean, version: String?, onClose: () -> Unit) {
    if (!visible) return
    val state = rememberWindowState(size = LUNA_ABOUT_SIZE, position = WindowPosition(Alignment.Center))
    Window(
        onCloseRequest = onClose,
        state = state,
        title = stringResource(Res.string.tray_about),
        undecorated = WindowChrome.ownFrame,
        resizable = false,
        icon = rememberVectorPainter(LunaMark),
        onKeyEvent = { event -> (event.type == KeyEventType.KeyDown && event.key == Key.Escape).also { if (it) onClose() } },
    ) {
        val titleBar = DesktopTitleBar.rememberFor(window, state, onClose, fixed = true)
        LunaTheme {
            KeepWindowGround(window, Theme[colors][background])
            Box(Modifier.fillMaxSize().then(titleBar?.forScreens()?.frame ?: Modifier)) {
                LunaAboutContent(version, onClose)
                titleBar?.Buttons()
            }
        }
    }
}

/**
 * What the About window shows, set as a book's title page: the name in the large serif, the version under it, what Luna is
 * and who made it; beside them the Moon in tonight's phase, coming up out of the window's corner. Close stands at the foot
 * with the key that does the same. The window has one size, so what large text leaves no room for scrolls above Close.
 */
@Composable
internal fun LunaAboutContent(version: String?, onClose: () -> Unit) {
    // Esc is the last of the quick entry's keys, and closes this window too.
    val keys = stringResource(Res.string.quick_entry_keys)
    val esc = remember(keys) { parseShortcutHints(keys).lastOrNull()?.key }
    // The ground first: a scheme without a sky paints none of its own.
    Row(Modifier.fillMaxSize().background(Theme[colors][background]).skyBackground(stars = true)) {
        Column(Modifier.width(WORDS_SIDE).fillMaxHeight()) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScrollWithBar().padding(start = PageGutter, end = PageGutter, top = 44.dp, bottom = 8.dp)) {
                Text(
                    "Luna",
                    style = Theme[typography][display].copy(fontSize = 72.sp, lineHeight = 76.sp).atMost(72.dp),
                    color = Theme[colors][text],
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    version?.let { stringResource(Res.string.luna_about_version, it) } ?: stringResource(Res.string.luna_about_dev_build),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textSecondary],
                )
                Spacer(Modifier.height(20.dp))
                Text(stringResource(Res.string.luna_about_line), style = Theme[typography][body], color = Theme[colors][text])
                Spacer(Modifier.height(12.dp))
                Text(lunaCredit(), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                Text(stringResource(Res.string.moon_desktop_about_free), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            }
            Row(
                Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter, top = 12.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(stringResource(Res.string.luna_about_close), onClick = onClose, variant = ButtonVariant.Secondary)
                if (esc != null) KeyCaps(esc)
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight()) {
            RealMoon(ABOUT_MOON, Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).offset(x = 28.dp, y = 64.dp))
        }
    }
}
