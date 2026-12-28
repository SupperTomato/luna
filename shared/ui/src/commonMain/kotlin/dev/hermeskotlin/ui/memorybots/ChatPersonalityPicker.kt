package dev.hermeskotlin.ui.memorybots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.config.ConfigApi
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.memorybots.ChatPersonalities
import dev.hermeskotlin.core.memorybots.ChatPersonality
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.errorMessage
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.SheetSection
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Sparkles
import dev.hermeskotlin.ui.bots.DialogBody
import dev.hermeskotlin.ui.chat.LunaChatSheet
import dev.hermeskotlin.ui.chat.LunaSheetEmpty
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.rooms.ChoiceRow
import dev.hermeskotlin.ui.rooms.SheetWords
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** Whether the chat menu's personality sheet is open, and what was put on this chat from it. */
class ChatPersonalityPanel {
    var open by mutableStateOf(false)
    var applied by mutableStateOf<String?>(null)
}

@Composable
fun rememberChatPersonalityPanel(): ChatPersonalityPanel = remember { ChatPersonalityPanel() }

private fun configApi(): ConfigApi? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<ConfigApi>() }.getOrNull()

/** The chat menu's row: Personality for this chat. Not to be mixed up with display overrides, which are this app's. */
@Composable
fun ChatPersonalityMenuAction(panel: ChatPersonalityPanel, dismiss: () -> Unit) {
    if (remember { configApi() } == null) return
    SheetAction(stringResource(Res.string.mbots_personality_menu), Glyphs.Sparkles, {
        dismiss()
        panel.open = true
    })
}

/**
 * The chat's personality sheet: none at all, Hermes's own, and under them those of the profile's config, each with what it
 * is like. Picking one runs `/personality <name>` in this chat ([run] takes the command's name and argument); Hermes
 * applies it to the chat at once and keeps it as the profile's default for new chats, which the sheet says.
 */
@Composable
fun ChatPersonalityOverlay(panel: ChatPersonalityPanel, gateway: GatewayUrl, profile: String?, run: (String, String) -> Unit) {
    val api = remember { configApi() } ?: return
    var config by remember { mutableStateOf<ApiResult<JsonObject>?>(null) }
    var tries by remember { mutableIntStateOf(0) }
    LaunchedEffect(panel.open, gateway, profile, tries) {
        if (panel.open) {
            config = null
            config = api.values(gateway, profile)
        }
    }
    LunaChatSheet(visible = panel.open, onDismiss = { panel.open = false }) {
        LunaSheetTitle(stringResource(Res.string.mbots_personality_title))
        DialogBody {
            SheetWords(stringResource(Res.string.mbots_personality_detail))
            when (val read = config) {
                null -> LunaSheetSkeleton()
                is ApiResult.Success -> Personalities(
                    remember(read) { ChatPersonalities.of(read.value) },
                    current = panel.applied ?: ChatPersonalities.current(read.value),
                    onPick = { name ->
                        val (command, arg) = ChatPersonalities.command(name)
                        run(command, arg)
                        panel.applied = name
                        panel.open = false
                    },
                )
                else -> LunaSheetEmpty(Glyphs.Sparkles, stringResource(Res.string.sessions_couldnt_load), read.errorMessage, error = true) {
                    Button(stringResource(Res.string.app_try_again), onClick = { tries++ }, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
                }
            }
        }
    }
}

/** What there is to choose from, the [current] one picked out; an empty name is none. */
@Composable
private fun Personalities(all: List<ChatPersonality>, current: String, onPick: (String) -> Unit) {
    val (own, given) = remember(all) { all.partition { it.custom } }
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ChoiceRow(stringResource(Res.string.mbots_personality_none), stringResource(Res.string.mbots_personality_none_detail), selected = current.isEmpty()) { onPick("") }
        given.forEach { PersonalityRow(it, current, onPick) }
        SheetSection(stringResource(Res.string.moon_people_personality_config)) {
            own.forEach { PersonalityRow(it, current, onPick) }
        }
    }
}

@Composable
private fun PersonalityRow(personality: ChatPersonality, current: String, onPick: (String) -> Unit) = ChoiceRow(
    personality.name.replaceFirstChar { it.uppercase() },
    personality.description.ifBlank { null },
    selected = personality.name == current,
) { onPick(personality.name) }
