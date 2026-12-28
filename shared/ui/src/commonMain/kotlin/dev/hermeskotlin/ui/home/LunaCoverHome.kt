package dev.hermeskotlin.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.MoonPhase
import dev.hermeskotlin.designsystem.components.RealMoon
import dev.hermeskotlin.designsystem.icons.AudioLines
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.wordmark
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.sessions.RowStatus
import org.jetbrains.compose.resources.stringResource

/**
 * Home on a flip phone's cover screen (about 340×350dp): tonight's Moon ([moon]) half out of its corner beside the app's
 * name, the last one or two [chats] as lines of the ledger, and at the foot Talk, the screen's one lit key, with the way
 * to the full Home beside it. Every part keeps a thumb's 48dp, and the whole scrolls when large text needs more room.
 */
@Composable
fun LunaCoverHome(
    chats: List<SessionSummary>,
    statuses: Map<String, RowStatus>,
    onOpen: (SessionSummary) -> Unit,
    onTalk: () -> Unit,
    onAll: () -> Unit,
    modifier: Modifier = Modifier,
    moon: MoonPhase? = null,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        RealMoon(COVER_MOON, Modifier.align(Alignment.TopEnd).offset(x = 48.dp, y = (-44).dp), phase = moon ?: MoonPhase.CalmCrescent)
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = LunaListSide, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // The Moon stands beside it: the name's line is as tall as what shows of it.
            Box(Modifier.heightIn(min = COVER_MOON - 72.dp), contentAlignment = Alignment.TopStart) {
                Text(stringResource(Res.string.luna_shell_wordmark), style = Theme[typography][wordmark], color = Theme[colors][text], singleLine = true, modifier = Modifier.padding(horizontal = LunaGutter))
            }
            if (chats.isEmpty()) {
                Text(
                    stringResource(Res.string.luna_shell_cover_none), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary],
                    modifier = Modifier.padding(horizontal = LunaGutter, vertical = 12.dp),
                )
            } else {
                Column(Modifier.fillMaxWidth()) {
                    chats.take(2).forEach { chat ->
                        LunaChatRow(chat, statuses[chat.id], draft = false, selected = false, onClick = { onOpen(chat) }, onActions = { onOpen(chat) }, compact = true)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = LunaGutter).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    stringResource(Res.string.luna_shell_cover_talk), onClick = onTalk, leadingIcon = Glyphs.AudioLines,
                    modifier = Modifier.heightIn(min = 48.dp),
                    accessibleLabel = stringResource(Res.string.luna_shell_dock_talk),
                )
                Button(
                    stringResource(Res.string.luna_shell_cover_all), onClick = onAll,
                    // The longer words of the two, in some languages by far: it gets what Talk leaves.
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    variant = ButtonVariant.Secondary,
                )
            }
        }
    }
}

private val COVER_MOON = 176.dp
