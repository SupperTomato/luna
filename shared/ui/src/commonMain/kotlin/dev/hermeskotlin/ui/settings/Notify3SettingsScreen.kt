package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.notify3.Notify3CuePlayer
import dev.hermeskotlin.core.notify3.Notify3DesktopReplies
import dev.hermeskotlin.core.notify3.Notify3HookEvent
import dev.hermeskotlin.core.notify3.Notify3QuietMode
import dev.hermeskotlin.core.notify3.Notify3Tester
import dev.hermeskotlin.core.notify3.Notify3Tone
import dev.hermeskotlin.core.phone.clockTime
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.pushServerOrDefault
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Bell
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Monitor
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.icons.Send
import dev.hermeskotlin.designsystem.icons.SlidersHorizontal
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** Whether Settings › Notifications › More notification settings is open; the settings page draws it over itself. */
internal object Notify3SettingsNav {
    var open by mutableStateOf(false)
}

/** The row in Settings › Notifications that opens the rest of them ([Notify3SettingsView]). */
@Composable
internal fun Notify3SettingsEntry() {
    Divider()
    NavRow(
        title = stringResource(Res.string.notify3_more_settings),
        detail = stringResource(if (isDesktop) Res.string.notify3_more_settings_detail_desktop else Res.string.notify3_more_settings_detail),
        icon = Glyphs.SlidersHorizontal,
        onClick = { Notify3SettingsNav.open = true },
    )
}

/** The page, over the settings page while [Notify3SettingsNav.open]. */
@Composable
internal fun Notify3SettingsOverlay(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (!Notify3SettingsNav.open) return
    PlatformBackHandler(enabled = true) { Notify3SettingsNav.open = false }
    val tester = remember { koinOrNull<Notify3Tester>() }
    val player = remember { koinOrNull<Notify3CuePlayer>() }
    Notify3SettingsView(settings, onUpdate, onBack = { Notify3SettingsNav.open = false }, tester = tester, player = player)
}

/**
 * Settings › Notifications › More notification settings: what reaches the user, when it keeps quiet, how it sounds and
 * what it shows, each on a pane of its own, then a test that follows all of it, and push through the gateway's shell
 * hooks. Stateless but for its dialogs, so previews can draw it.
 */
@Composable
internal fun Notify3SettingsView(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onBack: () -> Unit,
    desktop: Boolean = isDesktop,
    tester: Notify3Tester? = null,
    player: Notify3CuePlayer? = null,
) {
    var picking by remember { mutableStateOf<Boolean?>(null) }
    var testSent by remember { mutableStateOf<Boolean?>(null) }
    QuietTimeDialog(start = picking, from = settings.quietFrom, until = settings.quietUntil, onDismiss = { picking = null }) { start, minute ->
        onUpdate { if (start) it.copy(quietFrom = minute) else it.copy(quietUntil = minute) }
        picking = null
    }
    DevicePage(stringResource(Res.string.notify3_more_settings), onBack, state = if (desktop) null else quietSentence(settings)) {
        LunaGroup(stringResource(Res.string.notify3_section_about)) { AboutRows(settings, onUpdate, desktop) }
        if (!desktop) LunaGroup(stringResource(Res.string.notify3_section_quiet)) { QuietRows(settings, onUpdate, onPickTime = { picking = it }) }
        LunaGroup(stringResource(if (desktop) Res.string.notify3_tone else Res.string.moon_device_notify_sounds)) { SoundRows(settings, onUpdate, desktop, player) }
        if (!desktop) {
            LunaGroup(stringResource(Res.string.moon_device_notify_shows)) {
                DeviceSwitch(
                    title = stringResource(Res.string.notify3_hide_content),
                    short = stringResource(Res.string.moon_device_notify_hide_short),
                    full = stringResource(Res.string.notify3_hide_content_detail),
                    checked = settings.notifyHideContent,
                    onCheckedChange = { on -> onUpdate { it.copy(notifyHideContent = on) } },
                )
                Divider()
                DeviceSwitch(
                    title = stringResource(Res.string.notify3_bubbles),
                    short = stringResource(Res.string.moon_device_notify_bubbles_short),
                    full = stringResource(Res.string.notify3_bubbles_detail),
                    checked = settings.notifyBubbles,
                    onCheckedChange = { on -> onUpdate { it.copy(notifyBubbles = on) } },
                )
            }
        }
        if (tester != null) {
            LunaGroup(null, flat = true) {
                ActionRow(stringResource(Res.string.notify3_send_test), Glyphs.Send) { testSent = tester.sendTest() }
                when (testSent) {
                    true -> DeviceState(Status.Ok, stringResource(Res.string.notify3_test_sent))
                    false -> DeviceState(Status.Warning, stringResource(Res.string.notify3_test_failed))
                    null -> Unit
                }
            }
        }
        if (!desktop) HookGroup(settings, onUpdate)
    }
}

/** When notifications keep quiet, and how many of a day may ring, in a sentence each. */
@Composable
private fun quietSentence(settings: AppSettings): String {
    val from = clockTime(settings.quietFrom)
    val until = clockTime(settings.quietUntil)
    val hours = when {
        // Hours that end where they start keep nothing quiet.
        settings.notifyQuietMode == Notify3QuietMode.Off || settings.quietFrom == settings.quietUntil -> stringResource(Res.string.moon_device_notify_usual)
        settings.notifyQuietMode == Notify3QuietMode.Silent -> stringResource(Res.string.moon_device_notify_silent, from, until)
        else -> stringResource(Res.string.moon_device_notify_digest, from, until)
    }
    val cap = settings.notifyDailyCap
    return if (cap > 0) hours + " " + stringResource(Res.string.moon_device_notify_capped, cap) else hours
}

/** What to be told of. A computer has only the scheduled jobs here: what runs on the gateway reaches it on its own pages. */
@Composable
private fun AboutRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, desktop: Boolean) {
    SwitchRow(
        title = stringResource(Res.string.notify3_automations),
        detail = stringResource(Res.string.notify3_automations_detail),
        checked = settings.notifyAutomations,
        onCheckedChange = { on -> onUpdate { it.copy(notifyAutomations = on) } },
    )
    if (desktop) return
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.notify3_gateway_status),
        short = stringResource(Res.string.moon_device_notify_gateway_short),
        full = stringResource(Res.string.notify3_gateway_status_detail),
        checked = settings.notifyGatewayStatus,
        onCheckedChange = { on -> onUpdate { it.copy(notifyGatewayStatus = on) } },
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.notify3_subagents),
        short = stringResource(Res.string.moon_device_notify_subagents_short),
        full = stringResource(Res.string.notify3_subagents_detail),
        checked = settings.notifySubagents,
        onCheckedChange = { on -> onUpdate { it.copy(notifySubagents = on) } },
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.notify3_kanban),
        short = stringResource(Res.string.moon_device_notify_kanban_short),
        full = stringResource(Res.string.notify3_kanban_detail),
        checked = settings.notifyKanban,
        onCheckedChange = { on -> onUpdate { it.copy(notifyKanban = on) } },
        cost = stringResource(Res.string.moon_device_notify_kanban_checks),
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.notify3_queued),
        short = stringResource(Res.string.moon_device_notify_queued_short),
        full = stringResource(Res.string.notify3_queued_detail),
        checked = settings.notifyQueuedPrompts,
        onCheckedChange = { on -> onUpdate { it.copy(notifyQueuedPrompts = on) } },
    )
    Divider()
    val whens = Notify3DesktopReplies.entries.associateWith { stringResource(it.nameRes) }
    DeviceChoice(
        title = stringResource(Res.string.notify3_desktop_replies),
        detail = stringResource(Res.string.moon_device_notify_elsewhere_short),
        full = stringResource(Res.string.notify3_desktop_replies_detail),
        options = Notify3DesktopReplies.entries,
        picked = settings.notifyDesktopReplies,
        name = { whens.getValue(it) },
        icon = Glyphs.Monitor,
        onPick = { pick -> onUpdate { it.copy(notifyDesktopReplies = pick) } },
    )
}

/** What the quiet hours do, the hours themselves once they do something, and how many of a day may ring. */
@Composable
private fun QuietRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, onPickTime: (Boolean) -> Unit) {
    val names = Notify3QuietMode.entries.associateWith { stringResource(it.nameRes) }
    val about = mapOf(
        Notify3QuietMode.Off to stringResource(Res.string.moon_device_notify_off_about),
        Notify3QuietMode.Silent to stringResource(Res.string.notify3_quiet_silent_detail),
        Notify3QuietMode.Digest to stringResource(Res.string.moon_device_notify_digest_about),
    )
    DevicePicks(
        title = stringResource(Res.string.notify3_quiet),
        options = Notify3QuietMode.entries,
        picked = settings.notifyQuietMode,
        name = { names.getValue(it) },
        about = { about.getValue(it) },
        named = false,
    ) { pick -> onUpdate { it.copy(notifyQuietMode = pick) } }
    if (settings.notifyQuietMode != Notify3QuietMode.Off) {
        Divider()
        TimeRow(stringResource(Res.string.phone_quiet_starts), settings.quietFrom) { onPickTime(true) }
        Divider()
        TimeRow(stringResource(Res.string.phone_quiet_ends), settings.quietUntil) { onPickTime(false) }
        if (settings.quietFrom == settings.quietUntil) {
            DeviceState(Status.Warning, stringResource(Res.string.phone_quiet_empty, clockTime(settings.quietFrom)))
        } else {
            DeviceNote(stringResource(Res.string.moon_device_notify_hours_shared))
        }
    }
    Divider()
    val caps = CAPS.associateWith { if (it == 0) stringResource(Res.string.notify3_cap_none) else it.toString() }
    DeviceChoice(
        title = stringResource(Res.string.notify3_cap),
        detail = stringResource(Res.string.moon_device_notify_cap_short),
        full = stringResource(Res.string.notify3_cap_detail),
        options = CAPS,
        picked = CAPS.lastOrNull { it <= settings.notifyDailyCap } ?: 0,
        name = { caps.getValue(it) },
        icon = Glyphs.Bell,
        onPick = { cap -> onUpdate { it.copy(notifyDailyCap = cap) } },
    )
}

/** The tone at a reply's end, each one there to be heard, and on a phone the buzzes as a turn goes. */
@Composable
private fun SoundRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, desktop: Boolean, player: Notify3CuePlayer?) {
    DeviceSwitch(
        title = stringResource(Res.string.notify3_reply_sound),
        short = stringResource(Res.string.moon_device_notify_sound_short),
        full = stringResource(Res.string.notify3_reply_sound_detail),
        checked = settings.replyFinishedSound,
        onCheckedChange = { on -> onUpdate { it.copy(replyFinishedSound = on) } },
    )
    if (settings.replyFinishedSound) {
        Divider()
        val names = Notify3Tone.entries.associateWith { stringResource(it.nameRes) }
        val hear: @Composable (Notify3Tone) -> Unit = { tone ->
            IconButton(Glyphs.Play, stringResource(Res.string.moon_device_hear, names.getValue(tone)), onClick = { player?.tone(tone) })
        }
        DevicePicks(
            title = stringResource(Res.string.notify3_tone),
            options = Notify3Tone.entries,
            picked = settings.replyFinishedTone,
            name = { names.getValue(it) },
            about = { null },
            beside = if (player == null) null else hear,
        ) { tone ->
            onUpdate { it.copy(replyFinishedTone = tone) }
            player?.tone(tone)
        }
    }
    if (desktop) return
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.notify3_haptics),
        short = stringResource(Res.string.moon_device_notify_haptics_short),
        full = stringResource(Res.string.notify3_haptics_detail),
        checked = settings.turnHaptics,
        onCheckedChange = { on -> onUpdate { it.copy(turnHaptics = on) } },
    )
}

/** Push through shell hooks: on, it makes this phone's topic and shows what goes into the gateway's config. */
@Composable
private fun HookGroup(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    val on = settings.hookPushTopic.isNotBlank()
    LunaGroup(stringResource(Res.string.notify3_section_hooks)) {
        DeviceSwitch(
            title = stringResource(Res.string.notify3_hooks),
            short = stringResource(Res.string.moon_device_notify_hooks_short),
            full = stringResource(Res.string.notify3_hooks_detail),
            checked = on,
            onCheckedChange = { want ->
                copied = false
                onUpdate { it.copy(hookPushTopic = if (want) Notify3HookEvent.newTopic() else "") }
            },
            cost = stringResource(Res.string.moon_device_notify_hooks_sends),
        )
        if (on) {
            Divider()
            val snippet = notify3HookSnippet(settings.pushServerOrDefault().trimEnd('/') + "/" + settings.hookPushTopic)
            Column(Modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.notify3_hooks_setup), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                DeviceCode(snippet)
            }
            DeviceKeys {
                Button(
                    stringResource(if (copied) Res.string.notify3_hooks_copied else Res.string.notify3_hooks_copy),
                    onClick = {
                        scope.launch {
                            clipboard.setClipEntry(plainTextClipEntry(snippet))
                            copied = true
                        }
                    },
                    variant = ButtonVariant.Secondary,
                    size = ButtonSize.Small,
                    leadingIcon = Glyphs.Copy,
                )
            }
        }
    }
}

/**
 * The `hooks:` block for the gateway's `config.yaml`: the four events, each running the script from
 * `docs/notifications3-gateway.md` with this phone's topic URL. The hooks send only ids, never text.
 */
internal fun notify3HookSnippet(topicUrl: String): String {
    val command = "python3 ~/.hermes/hooks/luna-hook-push.py $topicUrl"
    return listOf("on_session_end", "on_human_input_request", "kanban_task_completed", "kanban_task_blocked")
        .joinToString("\n", prefix = "hooks:\n") { event -> "  $event:\n    - command: \"$command\"\n      timeout: 10" }
}

private val Notify3DesktopReplies.nameRes: StringResource
    get() = when (this) {
        Notify3DesktopReplies.Always -> Res.string.notify3_desktop_always
        Notify3DesktopReplies.WhenAway -> Res.string.notify3_desktop_away
        Notify3DesktopReplies.Never -> Res.string.notify3_desktop_never
    }

private val Notify3QuietMode.nameRes: StringResource
    get() = when (this) {
        Notify3QuietMode.Off -> Res.string.notify3_quiet_off
        Notify3QuietMode.Silent -> Res.string.notify3_quiet_silent
        Notify3QuietMode.Digest -> Res.string.notify3_quiet_digest
    }

private val Notify3Tone.nameRes: StringResource
    get() = when (this) {
        Notify3Tone.Chime -> Res.string.notify3_tone_chime
        Notify3Tone.Ding -> Res.string.notify3_tone_ding
        Notify3Tone.Pop -> Res.string.notify3_tone_pop
    }

/** The daily caps offered: none, or after this many notifications a day the rest arrive silently. */
private val CAPS = listOf(0, 10, 25, 50)

/** [T] from the app's Koin graph; null where there's none (a preview, a test without Koin). */
private inline fun <reified T : Any> koinOrNull(): T? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<T>() }.getOrNull()
