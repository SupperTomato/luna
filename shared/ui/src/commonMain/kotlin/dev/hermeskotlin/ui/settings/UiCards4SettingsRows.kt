package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.hermeskotlin.designsystem.icons.Download
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Power
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.profiles.ProfileStore
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.uicards4.UiCardsSkillApi
import dev.hermeskotlin.core.uicards4.UiCardsSkillState
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** Whether the cards Hermes writes into a reply are drawn. The row starts with its divider. */
@Composable
internal fun UiCards4SettingsRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    Divider()
    SwitchRow(
        title = stringResource(Res.string.uicards4_title),
        detail = stringResource(Res.string.uicards4_detail),
        checked = settings.uiCards4.uiFences,
        onCheckedChange = { on -> onUpdate { it.copy(uiCards4 = it.uiCards4.copy(uiFences = on)) } },
    )
}

/** The skill Hermes needs to write those cards, on [gateway]: installed, updated, turned on or off with a tap. Nothing without the cards. */
@Composable
internal fun UiCards4SkillRow(settings: AppSettings, gateway: SavedGateway?) {
    if (gateway != null && settings.uiCards4.uiFences) key(gateway.url) { SkillRow(gateway) }
}

@Composable
private fun SkillRow(gateway: SavedGateway) {
    val api = remember { KoinPlatform.getKoinOrNull()?.getOrNull<UiCardsSkillApi>() } ?: return
    val profiles = remember { KoinPlatform.getKoinOrNull()?.getOrNull<ProfileStore>() }
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<UiCardsSkillState?>(null) }
    var busy by remember { mutableStateOf(false) }
    val (action, icon) = when (status) {
        UiCardsSkillState.Installed -> Res.string.uicards4_skill_disable to Glyphs.Power
        UiCardsSkillState.Disabled -> Res.string.uicards4_skill_enable to Glyphs.Power
        UiCardsSkillState.Outdated -> Res.string.chat5_skill_update to Glyphs.RefreshCw
        else -> Res.string.uicards4_skill_install to Glyphs.Download
    }
    ActionRow(stringResource(action), icon) {
        if (!busy) {
            busy = true
            scope.launch {
                try {
                    val profile = profiles?.get(gateway.gatewayUrl)
                    status = when (val current = api.state(gateway.gatewayUrl, profile)) {
                        UiCardsSkillState.Installed -> if (status == current) api.setEnabled(gateway.gatewayUrl, profile, false) else current
                        UiCardsSkillState.Disabled -> if (status == current) api.setEnabled(gateway.gatewayUrl, profile, true) else current
                        UiCardsSkillState.Missing -> api.install(gateway.gatewayUrl, profile)
                        UiCardsSkillState.Outdated -> api.update(gateway.gatewayUrl, profile)
                        is UiCardsSkillState.Failed -> current
                    }
                } finally {
                    busy = false
                }
            }
        }
    }
    if (busy) {
        LunaRowOutcome(stringResource(Res.string.uicards4_skill_working))
    } else if (status is UiCardsSkillState.Failed) {
        LunaRowOutcome(stringResource(Res.string.uicards4_skill_failed), failed = true)
    }
}
