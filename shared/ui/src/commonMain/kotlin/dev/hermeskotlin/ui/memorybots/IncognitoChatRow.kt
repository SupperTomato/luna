package dev.hermeskotlin.ui.memorybots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.memorybots.IncognitoChats
import dev.hermeskotlin.core.memorybots.IncognitoMarkResult
import dev.hermeskotlin.core.memorybots.MemoryGuardApi
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.Switch
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.TintedIconSize
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.EyeOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.TriangleAlert
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaIconTile
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * Incognito chats, built on chats3's temporary chats (deleted from the gateway and this device once left): on a new
 * chat marked temporary, a second switch also keeps the agent's memory out of it, through the memory guard plugin's
 * mark on the chat. Without the plugin the switch is off and says what's missing. The open chat's mark shows as a note,
 * and a marked chat that's left has its mark taken off.
 */
@Composable
fun IncognitoChatRow(
    gateway: GatewayUrl,
    profile: String?,
    nonce: Long,
    /** The chat is new, empty and not a bot's: it may still be marked. */
    newChat: Boolean,
    /** chats3's temporary switch is on for this new chat. */
    temporaryArmed: Boolean,
    openSessionId: String?,
) {
    val chats = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<IncognitoChats>() }.getOrNull() } ?: return
    val guard = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<MemoryGuardApi>() }.getOrNull() } ?: return
    val armed by chats.armed.collectAsState()
    val marked by chats.marked.collectAsState()
    // Whether the gateway has the plugin, asked once a temporary chat is being started.
    var pluginThere by remember(gateway, profile) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(gateway, profile, temporaryArmed) {
        if (temporaryArmed && newChat && pluginThere == null) {
            val r = guard.status(gateway, profile)
            pluginThere = r is ApiResult.Success || !MemoryGuardApi.missing(r)
        }
    }
    // Turning temporary off turns incognito off with it.
    LaunchedEffect(temporaryArmed) { if (!temporaryArmed && openSessionId == null && armed == nonce) chats.arm(nonce, false) }
    // The armed chat got its stored session: mark it on the gateway.
    LaunchedEffect(openSessionId, armed) {
        val id = openSessionId ?: return@LaunchedEffect
        if (armed == nonce) chats.adopt(nonce, gateway, profile, id)
    }
    // Leaving a marked chat takes its mark off.
    var lastOpen by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(openSessionId) {
        val before = lastOpen
        lastOpen = openSessionId
        if (before != null && before != openSessionId) chats.leave(gateway, profile, before)
    }
    val result = openSessionId?.let { marked[gateway.value + "\u0001" + it] }
    when {
        newChat && temporaryArmed && openSessionId == null -> {
            val available = pluginThere != false
            val on = available && armed == nonce
            Row(
                Modifier
                    .fillMaxWidth()
                    .handCursor(available)
                    .toggleable(value = on, enabled = available, role = Role.Switch) { chats.arm(nonce, it) }
                    .heightIn(min = MinTouchTarget)
                    .padding(horizontal = PageGutter, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LunaIconTile(Glyphs.EyeOff, lead = on)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(stringResource(Res.string.mbots_incognito_toggle), style = lunaRowWords, color = Theme[colors][if (available) text else textTertiary])
                    // What is missing is there to be read: only what can't be used is faint.
                    Text(
                        if (available) stringResource(Res.string.mbots_incognito_explained) else stringResource(Res.string.mbots_incognito_no_plugin, MemoryGuardApi.PLUGIN),
                        style = Theme[typography][bodySmall],
                        color = Theme[colors][if (available) textTertiary else textSecondary],
                    )
                }
                Switch(on, if (available) Modifier else Modifier.alpha(0.5f))
            }
        }
        result == IncognitoMarkResult.Marked -> Note(stringResource(Res.string.mbots_incognito_banner))
        result == IncognitoMarkResult.NoPlugin -> Note(stringResource(Res.string.mbots_incognito_no_plugin, MemoryGuardApi.PLUGIN), trouble = true)
        result == IncognitoMarkResult.Failed -> Note(stringResource(Res.string.mbots_incognito_failed), trouble = true)
    }
}

/** What became of the open chat's mark: that memory is kept out of it or, in the colour of [trouble], why it isn't. */
@Composable
private fun Note(words: String, trouble: Boolean = false) {
    val ink = Theme[colors][if (trouble) danger else textSecondary]
    Row(
        Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // In the column the switches over it have their marks in.
        TintedIcon(if (trouble) Glyphs.TriangleAlert else Glyphs.EyeOff, ink, size = TintedIconSize.Medium)
        Text(words, style = Theme[typography][bodySmall], color = ink, modifier = Modifier.weight(1f))
    }
}
