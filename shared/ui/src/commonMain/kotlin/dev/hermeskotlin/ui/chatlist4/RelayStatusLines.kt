package dev.hermeskotlin.ui.chatlist4

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chatlist4.RelaySupport
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Status
import dev.hermeskotlin.designsystem.components.StatusDot
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Under the relay's switch: whether it runs, and each signed-in gateway's answer to the relay's calls. */
@Composable
internal fun RelayStatusLines() {
    val relay = remember { botRelayOrNull() } ?: return
    val status by relay.status.collectAsState()
    Column(Modifier.fillMaxWidth().padding(start = LunaRowInset, end = LunaRowInset, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            if (status.running) pluralStringResource(Res.plurals.moon_lists_relay_running, status.delivered, status.delivered)
            else stringResource(Res.string.port4_chatlist4_relay_waiting, status.delivered),
            style = Theme[typography][bodySmall],
            color = Theme[colors][textSecondary],
        )
        for (gateway in status.gateways.values.sortedBy { it.label.lowercase() }) {
            val (word, tone) = when (gateway.support) {
                RelaySupport.Supported -> Res.string.port4_chatlist4_relay_gw_ok to Status.Ok
                RelaySupport.Unsupported -> Res.string.port4_chatlist4_relay_gw_missing to Status.Warning
                RelaySupport.Unknown -> Res.string.port4_chatlist4_relay_gw_checking to Status.Working
            }
            StatusDot(tone, "${gateway.label}, ${stringResource(word)}")
        }
    }
}
