package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.GATEWAY_EVENTS_STALL_CHOICES
import dev.hermeskotlin.core.settings.GATEWAY_EVENTS_STALL_DEFAULT
import dev.hermeskotlin.core.settings.GatewayEventsSettings
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * What a chat says of the gateway and the turn under way: when a reply may be stuck, whether it is asked again after a
 * usage limit (off: it's a paid turn nobody sent), a computer running low, and what background processes print.
 */
@Composable
internal fun GatewayEventsSettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val s = settings.gatewayEvents
    fun set(change: (GatewayEventsSettings) -> GatewayEventsSettings) = onUpdate { it.copy(gatewayEvents = change(it.gatewayEvents)) }
    Field(stringResource(Res.string.gev_settings_stall), stringResource(Res.string.gev_settings_stall_detail)) {
        LunaChoices(
            GATEWAY_EVENTS_STALL_CHOICES,
            s.stallSeconds.takeIf { it in GATEWAY_EVENTS_STALL_CHOICES } ?: GATEWAY_EVENTS_STALL_DEFAULT,
            onSelect = { seconds -> set { it.copy(stallSeconds = seconds) } },
        ) { seconds ->
            when {
                seconds == 0 -> stringResource(Res.string.gev_settings_off)
                seconds % 60 == 0 && seconds >= 120 -> stringResource(Res.string.gev_settings_minutes, seconds / 60)
                else -> stringResource(Res.string.gev_settings_seconds, seconds)
            }
        }
    }
    Divider()
    SwitchRow(
        title = stringResource(Res.string.gev_settings_ask_again),
        detail = stringResource(Res.string.gev_settings_ask_again_detail),
        checked = s.askAgainOnLimit,
        onCheckedChange = { on -> set { it.copy(askAgainOnLimit = on) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.gev_settings_pressure),
        detail = stringResource(Res.string.gev_settings_pressure_detail),
        checked = s.hostPressureBanner,
        onCheckedChange = { on -> set { it.copy(hostPressureBanner = on) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.gev_settings_processes),
        detail = stringResource(Res.string.gev_settings_processes_detail),
        checked = s.processOutputCards,
        onCheckedChange = { on -> set { it.copy(processOutputCards = on) } },
    )
}
