package dev.hermeskotlin.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.atMost
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.title
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** What Home's list has nothing of. */
enum class LunaHomeEmptyKind { FirstRun, NoUnread, NoPinned, NoneRunning, NoneWaiting, NoMatch, Offline }

/**
 * Home's empty list, set in the list's place and on its margin, as the page's own words: a first run, under the Moon and
 * the greeting; nothing under the filter picked; or a gateway Luna can't reach ([detail] says why) with nothing saved.
 * [onAction] is the one way on: start a chat, show every chat again, or try again.
 */
@Composable
fun LunaHomeEmpty(kind: LunaHomeEmptyKind, modifier: Modifier = Modifier, detail: String? = null, onAction: (() -> Unit)? = null) {
    val (head, body) = when (kind) {
        LunaHomeEmptyKind.FirstRun -> Res.string.luna_shell_first_title to Res.string.luna_shell_first_body
        LunaHomeEmptyKind.NoUnread -> Res.string.luna_shell_none_unread_title to Res.string.luna_shell_none_unread_body
        LunaHomeEmptyKind.NoPinned -> Res.string.luna_shell_none_pinned_title to Res.string.luna_shell_none_pinned_body
        LunaHomeEmptyKind.NoneRunning -> Res.string.sessions_none_running to null
        LunaHomeEmptyKind.NoneWaiting -> Res.string.sessions_none_waiting to null
        LunaHomeEmptyKind.NoMatch -> Res.string.port4_chatlist4_none_match to null
        LunaHomeEmptyKind.Offline -> Res.string.luna_shell_offline_title to Res.string.luna_shell_offline_body
    }
    val more = listOfNotNull(body?.let { stringResource(it) }, detail?.takeIf { it.isNotBlank() }).joinToString("\n")
    Column(modifier.fillMaxWidth().widthIn(max = 460.dp).padding(horizontal = LunaGutter, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(head), style = Theme[typography][title].atMost(40.dp), color = Theme[colors][text], modifier = Modifier.semantics { heading() })
        if (more.isNotEmpty()) Text(more, style = Theme[typography][dev.hermeskotlin.designsystem.body], color = Theme[colors][textSecondary])
        if (onAction != null) {
            val below = Modifier.padding(top = 12.dp)
            when (kind) {
                LunaHomeEmptyKind.FirstRun -> Button(stringResource(Res.string.luna_shell_first_action), onClick = onAction, modifier = below)
                LunaHomeEmptyKind.Offline -> Button(
                    stringResource(Res.string.luna_shell_try_again), onClick = onAction, modifier = below,
                    variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw,
                )
                else -> Button(stringResource(Res.string.obsidian_home_show_all), onClick = onAction, modifier = below, variant = ButtonVariant.Secondary)
            }
        }
    }
}
