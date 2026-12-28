package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.ASSISTANT_OPTIONAL_TOOLSET
import dev.hermeskotlin.core.bots.ASSISTANT_PROFILE
import dev.hermeskotlin.core.bots.ASSISTANT_TITLE
import dev.hermeskotlin.core.bots.ASSISTANT_TOOLSETS
import dev.hermeskotlin.core.bots.BotDraft
import dev.hermeskotlin.core.bots.BotsApi
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.profiles.ProfilesApi
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.AssistantLaunch
import dev.hermeskotlin.core.settings.CallTarget
import dev.hermeskotlin.core.settings.WAKE_PHRASES_DEFAULT
import dev.hermeskotlin.core.settings.wakePhraseShown
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.SheetSection
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.bots.BotFaces
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * The rows for the phone's assistant (phone only): what its gesture opens, and [chat], the chat it answers in
 * ([AssistantEntryChatSetting], drawn by the screen that has the gateway). Each row ends with its own divider, so what
 * follows them in the group stands apart.
 */
@Composable
internal fun AssistantEntrySettingsRows(
    settings: AppSettings,
    gatewayUrl: String,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    chat: @Composable () -> Unit = {},
    /** False where the wake phrase has a page of its own (Settings › Voice › Wake phrase draws [WakePhraseRows]). */
    wakeRows: Boolean = true,
) {
    if (isDesktop) return
    val panel = stringResource(Res.string.settings_assistant_mode_panel)
    val voice = stringResource(Res.string.settings_assistant_mode_voice)
    val panelDoes = stringResource(Res.string.settings_assistant_launch_panel)
    val voiceDoes = stringResource(Res.string.settings_assistant_launch_voice)
    DevicePicks(
        title = stringResource(Res.string.settings_assistant_launch),
        options = AssistantLaunch.entries,
        picked = settings.assistantLaunch,
        name = {
            when (it) {
                AssistantLaunch.Panel -> panel
                AssistantLaunch.VoiceChat -> voice
            }
        },
        about = {
            when (it) {
                AssistantLaunch.Panel -> panelDoes
                AssistantLaunch.VoiceChat -> voiceDoes
            }
        },
        onPick = { mode -> onUpdate { it.copy(assistantLaunch = mode) } },
    )
    Divider()
    chat()
    if (wakeRows) {
        WakePhraseRows(settings, onUpdate)
        Divider()
    }
    DeviceSwitch(
        title = stringResource(Res.string.port_ae_later_replies),
        short = stringResource(Res.string.moon_device_later_short),
        full = stringResource(Res.string.port_ae_later_replies_detail),
        checked = settings.readLaterRepliesAloud,
        onCheckedChange = { on -> onUpdate { it.copy(readLaterRepliesAloud = on) } },
    )
    Divider()
}

/**
 * The wake phrase: on or off, and once it's on what to say, how the phone learned to hear it, and when it listens. On, its
 * line says the phrase itself.
 */
@Composable
internal fun WakePhraseRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (isDesktop) return
    val phrase = settings.wakePhraseShown()
    DeviceSwitch(
        title = stringResource(Res.string.port_ae_wake),
        short = if (settings.wakePhrase && phrase.isNotEmpty()) stringResource(Res.string.moon_device_wake_on, phrase) else stringResource(Res.string.moon_device_wake_short),
        full = stringResource(Res.string.port_ae_wake_detail),
        checked = settings.wakePhrase,
        onCheckedChange = { on -> onUpdate { it.copy(wakePhrase = on) } },
        cost = stringResource(Res.string.moon_device_wake_cost),
    )
    if (!settings.wakePhrase) return
    Divider()
    WakePhrasesField(
        name = stringResource(Res.string.port_ae_wake_phrases),
        detail = stringResource(Res.string.port_ae_wake_phrases_detail),
        saved = settings.wakePhrases,
        placeholder = WAKE_PHRASES_DEFAULT,
        onSave = { typed -> onUpdate { it.copy(wakePhrases = typed) } },
    )
    Divider()
    WakeListening3TeachRow(settings, onUpdate)
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.port_ae_wake_standby),
        short = stringResource(Res.string.moon_device_wake_standby_short),
        full = stringResource(Res.string.port_ae_wake_standby_detail),
        checked = settings.wakeStandby,
        onCheckedChange = { on -> onUpdate { it.copy(wakeStandby = on) } },
        cost = stringResource(Res.string.moon_device_wake_standby_cost),
    )
    Divider()
    WakeListening3ChargingRow(settings, onUpdate)
    Divider()
    WakeListening3ResumeRows(settings, onUpdate)
}

/**
 * The Digital assistant chat row and its picker: a new chat each time (as the profile Luna is on), a chat that
 * opens every time (found by its title or words in it), a bot, or a voice assistant bot set up here. Kept per gateway
 * ([AppSettings.assistantTargets]).
 */
@Composable
internal fun AssistantEntryChatSetting(
    gateway: SavedGateway,
    settings: AppSettings,
    viewModel: SettingsViewModel,
    faces: BotFaces,
) {
    if (isDesktop) return
    var open by remember { mutableStateOf(false) }
    var setup by remember { mutableStateOf(false) }
    val target = settings.assistantTargets[gateway.url]?.takeIf { it.valid }
    val name = stringResource(Res.string.port_ae_assistant_chat)
    val fresh = stringResource(Res.string.port_ae_assistant_chat_new)
    val chosen = when {
        target?.profile != null -> faces.bots.firstOrNull { it.name == target.profile }?.label ?: target.label
        target?.sessionId != null -> target.label
        else -> fresh
    }
    val detail = stringResource(Res.string.port_ae_assistant_chat_detail)
    if (settingRowShown(name, chosen, detail)) {
        LunaValueRow(name, detail, chosen, onClick = { open = true }, modifier = Modifier.lunaSettingTarget(name))
        Divider()
    }
    val choose: (CallTarget) -> Unit = { picked -> viewModel.update { it.copy(assistantTargets = it.assistantTargets + (gateway.url to picked)) } }
    if (open) ChatPicker(
        words = ChatPickerWords(
            title = name,
            fresh = fresh,
            freshDetail = stringResource(Res.string.port_ae_assistant_chat_new_detail),
            chatDetail = stringResource(Res.string.port_ae_assistant_chat_existing_detail),
            botDetail = stringResource(Res.string.port_ae_assistant_chat_bot_detail),
        ),
        gateway = gateway,
        viewModel = viewModel,
        faces = faces,
        picked = target ?: CallTarget(),
        onDismiss = { open = false },
        onSetUp = {
            open = false
            setup = true
        },
        onSelect = {
            choose(it)
            open = false
        },
    )
    if (setup) AssistantSetupSheet(gateway, onDismiss = { setup = false }) { profile ->
        choose(CallTarget(profile = profile, label = ASSISTANT_TITLE))
        setup = false
    }
}

/**
 * Makes a voice assistant bot on the gateway: a short spoken-prose SOUL, only the toolsets switched on (pinned, so a
 * lock-screen question can't reach the terminal or files), the default's model. [onMade] gets its profile name, which
 * the caller makes the assistant's. A bot left half made (its tools not saved) is deleted again.
 */
@Composable
private fun AssistantSetupSheet(gateway: SavedGateway, onDismiss: () -> Unit, onMade: (String) -> Unit) {
    val bots = koinInject<BotsApi>()
    val profilesApi = koinInject<ProfilesApi>()
    val scope = rememberCoroutineScope()
    val name = rememberTextFieldState(ASSISTANT_PROFILE)
    var toolsets by remember { mutableStateOf(ASSISTANT_TOOLSETS.toSet()) }
    var taken by remember { mutableStateOf(emptySet<String>()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        taken = runCatching { bots.roster().bots.map { it.name }.toSet() }.getOrDefault(emptySet())
    }
    val problem = BotDraft(profile = name.text.toString().trim()).problem(taken)
    val labels = assistantToolsetLabels()
    BottomSheet(visible = true, onDismiss = { if (!busy) onDismiss() }) {
        SheetHeader(stringResource(Res.string.port_ae_setup_title))
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = SheetGutter)) {
                DeviceWords(stringResource(Res.string.port_ae_setup_card_detail), stringResource(Res.string.port_ae_setup_detail))
                TextField(
                    state = name,
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                    label = stringResource(Res.string.port_ae_setup_name),
                    error = problem?.takeIf { name.text.isNotEmpty() },
                    enabled = !busy,
                )
            }
            SheetSection(stringResource(Res.string.port_ae_setup_tools)) {
                for (id in ASSISTANT_TOOLSETS + ASSISTANT_OPTIONAL_TOOLSET) {
                    DeviceCheck(labels[id] ?: id, null, id in toolsets, enabled = !busy) { on -> toolsets = if (on) toolsets + id else toolsets - id }
                }
            }
        }
        // An empty pin would give the bot every tool, so no tools isn't offered.
        val wrong = error ?: if (toolsets.isEmpty()) stringResource(Res.string.port_ae_setup_tools_required) else null
        if (wrong != null) {
            Text(wrong, style = Theme[typography][bodySmall], color = Theme[colors][danger], modifier = Modifier.padding(start = SheetGutter, end = SheetGutter, top = 12.dp))
        }
        Box(Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 18.dp)) {
            Button(
                text = stringResource(Res.string.port_ae_setup_make),
                onClick = {
                    val profile = name.text.toString().trim()
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            bots.createAssistant(profile, toolsets) { profilesApi.delete(gateway.gatewayUrl, it) }
                            onMade(profile)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = e.message ?: e::class.simpleName
                        } finally {
                            busy = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = problem == null && !busy && toolsets.isNotEmpty(),
                loading = busy,
            )
        }
    }
}

/** What each toolset is called in setup. */
@Composable
private fun assistantToolsetLabels(): Map<String, String> = mapOf(
    "web" to stringResource(Res.string.port_ae_tool_web),
    "memory" to stringResource(Res.string.port_ae_tool_memory),
    "session_search" to stringResource(Res.string.port_ae_tool_session_search),
    "todo" to stringResource(Res.string.port_ae_tool_todo),
    "clarify" to stringResource(Res.string.port_ae_tool_clarify),
    "skills" to stringResource(Res.string.port_ae_tool_skills),
    "vision" to stringResource(Res.string.port_ae_tool_vision),
    ASSISTANT_OPTIONAL_TOOLSET to stringResource(Res.string.port_ae_tool_cronjob),
)
