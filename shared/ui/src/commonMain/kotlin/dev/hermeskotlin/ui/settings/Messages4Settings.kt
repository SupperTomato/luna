package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import dev.hermeskotlin.core.messages4.ForwardMode
import dev.hermeskotlin.core.messages4.ForwardStats
import dev.hermeskotlin.core.messages4.Messages4Numbers
import dev.hermeskotlin.core.messages4.Messages4Settings
import dev.hermeskotlin.core.messages4.NoticeForwarder
import dev.hermeskotlin.core.messages4.WatchRule
import dev.hermeskotlin.core.messages4.WatchRules
import dev.hermeskotlin.core.phone.PhoneTool
import dev.hermeskotlin.core.settings.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.BatteryWarning
import dev.hermeskotlin.designsystem.icons.Bell
import dev.hermeskotlin.designsystem.icons.BellRing
import dev.hermeskotlin.designsystem.icons.CalendarDays
import dev.hermeskotlin.designsystem.icons.Forward
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Hourglass
import dev.hermeskotlin.designsystem.icons.KeyRound
import dev.hermeskotlin.designsystem.icons.MessageSquareText
import dev.hermeskotlin.designsystem.icons.MessagesSquare
import dev.hermeskotlin.designsystem.icons.Radar
import dev.hermeskotlin.designsystem.icons.SlidersHorizontal
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Whether Settings › Phone › Messages and notifications is open; the settings page draws it over itself. */
internal object Messages4Nav {
    var open by mutableStateOf(false)
}

private fun (((AppSettings) -> AppSettings) -> Unit).m4(change: (Messages4Settings) -> Messages4Settings) =
    this { it.copy(messages4 = change(it.messages4)) }

/** How many of the page's features are on, for its row's line. */
internal fun messages4OnCount(own: Messages4Settings): Int =
    listOf(own.replies, own.forward, own.relay, own.readApps.isNotEmpty(), own.otpReveal, own.textPrivate, own.smsKeepDays > 0).count { it }

/** The row in Settings › Phone that opens [Messages4SettingsView]. Phone only. */
@Composable
internal fun Messages4SettingsEntry(settings: AppSettings) {
    if (isDesktop) return
    val on = messages4OnCount(settings.messages4)
    Divider()
    NavRow(
        title = stringResource(Res.string.m4ui_title),
        detail = if (on == 0) stringResource(Res.string.m4ui_entry_detail) else stringResource(Res.string.m4ui_entry_detail_on, on),
        icon = Glyphs.MessagesSquare,
        onClick = { Messages4Nav.open = true },
    )
}

/** The page, over the settings page while [Messages4Nav.open]. */
@Composable
internal fun Messages4SettingsOverlay(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (!Messages4Nav.open || isDesktop) return
    PlatformBackHandler(enabled = true) { Messages4Nav.open = false }
    val koin = org.koin.mp.KoinPlatform.getKoinOrNull()
    val rules = koin?.getOrNull<WatchRules>()
    val forwarder = koin?.getOrNull<NoticeForwarder>()
    val scope = rememberCoroutineScope()
    LaunchedEffect(rules, forwarder) {
        runCatching { rules?.load() }
        runCatching { forwarder?.load() }
    }
    val shownRules by (rules?.rules ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList<WatchRule>()) }).collectAsState()
    val stats by (forwarder?.stats ?: remember { kotlinx.coroutines.flow.MutableStateFlow(ForwardStats()) }).collectAsState()
    Messages4SettingsView(
        settings, onUpdate, phone = rememberMessages4Phone(), rules = shownRules, stats = stats,
        onRemoveRule = { id -> scope.launch { runCatching { rules?.remove(id) } } },
        onBack = { Messages4Nav.open = false },
    )
}

/** The parts that read other apps' notifications, for which Android has one access of its own. */
private enum class Listening { Read, Replies, Forward, Watch }

/**
 * Settings › Phone › Messages and notifications: what Hermes may read of the phone's texts and other apps'
 * notifications, what is kept from it, and what it does with the rest. Every part is off until turned on, says what it
 * shares and with whom, and asks Android for its permission only then. Stateless, so previews can draw it ([phone] null
 * draws no permission rows).
 */
@Composable
internal fun Messages4SettingsView(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    phone: Messages4Phone?,
    rules: List<WatchRule>,
    stats: ForwardStats?,
    onRemoveRule: (String) -> Unit,
    onBack: () -> Unit,
) {
    val own = settings.messages4
    val tools = settings.phoneToolsOn.toSet()
    val on = messages4OnCount(own)
    // Notification access is one thing for all of them: said once, with the first part on the page that needs it.
    val waiting = when {
        phone == null || phone.listenerOn -> null
        own.readApps.isNotEmpty() -> Listening.Read
        own.replies -> Listening.Replies
        own.forward -> Listening.Forward
        PhoneTool.Watch.id in tools -> Listening.Watch
        else -> null
    }
    val apps: (suspend () -> List<Pair<String, String>>)? = if (phone == null) null else phone::apps
    val none = stringResource(Res.string.p6_pc4_apps_none)
    DevicePage(
        stringResource(Res.string.m4ui_title),
        onBack,
        state = if (on == 0) stringResource(Res.string.moon_device_messages_off) else pluralStringResource(Res.plurals.moon_device_messages_on, on, on),
    ) {
        DeviceTwoSides(stringResource(Res.string.moon_device_messages_does), stringResource(Res.string.moon_device_messages_stops))

        // [R3-18-6] Notifications Hermes may read
        LunaGroup(stringResource(Res.string.m4ui_section_read)) {
            DeviceApps(stringResource(Res.string.m4ui_read_apps), none, own.readApps, apps, onPick = { app, pick ->
                onUpdate.m4 { it.copy(readApps = if (pick) (it.readApps + app).distinct() else it.readApps - app) }
            })
            if (own.readApps.isNotEmpty()) ToolOff(PhoneTool.Notifications, tools, Res.string.m4ui_tool_notices)
            if (waiting == Listening.Read) ListenerNeed(phone)
            DeviceNote(stringResource(Res.string.moon_device_read_short), stringResource(Res.string.m4ui_read_note))
        }

        // [161] Texts
        LunaGroup(stringResource(Res.string.m4ui_section_texts)) {
            val off = stringResource(Res.string.m4ui_off)
            val days = (Messages4Settings.SMS_DAY_CHOICES + own.smsDays).associateWith { stringResource(Res.string.m4ui_days, it) }
            DeviceChoice(
                title = stringResource(Res.string.m4ui_sms_days),
                detail = stringResource(Res.string.m4ui_sms_days_detail),
                full = stringResource(Res.string.m4ui_sms_days_detail) + " " + stringResource(Res.string.m4ui_texts_note),
                options = Messages4Settings.SMS_DAY_CHOICES,
                picked = own.smsDays,
                name = { days.getValue(it) },
                icon = Glyphs.CalendarDays,
                onPick = { d -> onUpdate.m4 { it.copy(smsDays = d) } },
            )
            Divider()
            val keep = (Messages4Settings.SMS_KEEP_CHOICES + own.smsKeepDays).associateWith { if (it == 0) off else stringResource(Res.string.m4ui_days, it) }
            DeviceChoice(
                title = stringResource(Res.string.m4ui_sms_keep),
                detail = stringResource(Res.string.moon_device_sms_keep_short),
                full = stringResource(Res.string.m4ui_sms_keep_detail),
                options = Messages4Settings.SMS_KEEP_CHOICES,
                picked = own.smsKeepDays,
                name = { keep.getValue(it) },
                icon = Glyphs.Hourglass,
                onPick = { d -> onUpdate.m4 { it.copy(smsKeepDays = d) } },
            )
            Divider()
            DeviceChoice(
                title = stringResource(Res.string.m4ui_sms_limit),
                detail = stringResource(Res.string.m4ui_sms_limit_detail),
                options = Messages4Settings.SMS_LIMIT_CHOICES,
                picked = own.smsDailyLimit,
                name = { it.toString() },
                icon = Glyphs.MessageSquareText,
                onPick = { n -> onUpdate.m4 { it.copy(smsDailyLimit = n) } },
            )
            Divider()
            DeviceNote(stringResource(Res.string.moon_device_texts_android), stringResource(Res.string.m4ui_android_note))
        }

        LunaGroup(stringResource(Res.string.m4ui_section_privacy)) {
            DeviceSwitch(
                title = stringResource(Res.string.m4ui_private),
                short = stringResource(Res.string.moon_device_private_short),
                full = stringResource(Res.string.m4ui_private_detail),
                checked = own.textPrivate,
                onCheckedChange = { private -> onUpdate.m4 { it.copy(textPrivate = private) } },
            )
            Divider()
            DeviceSwitch(
                title = stringResource(Res.string.m4ui_reveal),
                short = stringResource(Res.string.moon_device_reveal_short),
                full = stringResource(Res.string.m4ui_codes_note) + " " + stringResource(Res.string.m4ui_reveal_detail),
                checked = own.otpReveal,
                onCheckedChange = { reveal -> onUpdate.m4 { it.copy(otpReveal = reveal) } },
            )
            if (own.otpReveal) ToolOff(PhoneTool.OtpReveal, tools, Res.string.m4ui_tool_reveal)
            Divider()
            WordsField(own.blockWords) { words -> onUpdate.m4 { it.copy(blockWords = words) } }
        }

        // [B5] Suggested replies
        LunaGroup(stringResource(Res.string.m4ui_section_replies)) {
            DeviceSwitch(
                title = stringResource(Res.string.m4ui_replies),
                short = stringResource(Res.string.moon_device_replies_short),
                full = stringResource(Res.string.m4ui_replies_detail),
                checked = own.replies,
                onCheckedChange = { draft -> onUpdate.m4 { it.copy(replies = draft) } },
                cost = stringResource(Res.string.moon_device_replies_cost),
            )
            if (own.replies) {
                if (waiting == Listening.Replies) ListenerNeed(phone)
                if (own.textPrivate) DeviceState(Status.Neutral, stringResource(Res.string.m4ui_replies_private))
                Divider()
                DeviceApps(stringResource(Res.string.m4ui_replies_apps), none, own.replyApps, apps, onPick = { app, pick ->
                    onUpdate.m4 { it.copy(replyApps = if (pick) (it.replyApps + app).distinct() else it.replyApps - app) }
                })
            }
        }

        // [C10] Forward to Hermes
        LunaGroup(stringResource(Res.string.m4ui_section_forward)) {
            DeviceSwitch(
                title = stringResource(Res.string.m4ui_forward),
                short = stringResource(Res.string.moon_device_forward_short),
                full = stringResource(Res.string.m4ui_forward_detail),
                checked = own.forward,
                onCheckedChange = { forward -> onUpdate.m4 { it.copy(forward = forward) } },
            )
            if (own.forward) {
                if (waiting == Listening.Forward) ListenerNeed(phone)
                ForwardRows(own, onUpdate, phone, apps, none, stats)
            }
        }

        // [R3-32-4] Watch rules
        LunaGroup(stringResource(Res.string.m4ui_section_watch)) {
            DeviceNote(stringResource(Res.string.moon_device_watch_short), stringResource(Res.string.m4ui_watch_note))
            for (rule in rules) RuleRow(rule, onRemove = { onRemoveRule(rule.id) })
            ToolOff(PhoneTool.Watch, tools, Res.string.m4ui_tool_watch)
            if (waiting == Listening.Watch) ListenerNeed(phone)
            if (PhoneTool.Watch.id in tools && phone != null && phone.missing(Messages4Need.ReceiveSms)) {
                DeviceNeed(stringResource(Res.string.moon_device_needs_android), stringResource(Res.string.m4ui_watch_allow_sms), onClick = { phone.request(Messages4Need.ReceiveSms) })
            }
            Divider()
            DeviceSwitch(
                title = stringResource(Res.string.m4ui_watch_tell),
                short = stringResource(Res.string.moon_device_watch_tell_short),
                full = stringResource(Res.string.m4ui_watch_tell_detail),
                checked = own.watchTellAgent,
                onCheckedChange = { tell -> onUpdate.m4 { it.copy(watchTellAgent = tell) } },
            )
        }

        // [R3-33-7] Text Hermes from your number
        LunaGroup(stringResource(Res.string.m4ui_section_relay)) {
            DeviceSwitch(
                title = stringResource(Res.string.m4ui_relay),
                short = stringResource(Res.string.moon_device_relay_short),
                full = stringResource(Res.string.m4ui_relay_detail) + " " + stringResource(Res.string.m4ui_relay_spoof),
                checked = own.relay,
                onCheckedChange = { relay ->
                    onUpdate.m4 { it.copy(relay = relay) }
                    // Asked for only now, when the user chose it.
                    if (relay && phone != null) {
                        if (phone.missing(Messages4Need.ReceiveSms)) phone.request(Messages4Need.ReceiveSms)
                        else if (phone.missing(Messages4Need.SendSms)) phone.request(Messages4Need.SendSms)
                    }
                },
                // Said before it's on, and never folded away.
                cost = stringResource(Res.string.moon_device_relay_risk),
            )
            if (own.relay) RelayRows(own, onUpdate, phone)
        }
    }
}

/** That [tool], named [name], is still off under Phone tools, where that keeps the row over it from working. */
@Composable
private fun ToolOff(tool: PhoneTool, tools: Set<String>, name: StringResource) {
    if (tool.id !in tools) DeviceNeed(stringResource(Res.string.m4ui_tool_off, stringResource(name)))
}

@Composable
private fun ListenerNeed(phone: Messages4Phone?) {
    if (phone != null) DeviceNeed(stringResource(Res.string.m4ui_listener_note), stringResource(Res.string.m4ui_listener_open), phone::openListenerSettings)
}

/** Which apps' notifications go to Hermes, how much of each, how long they wait for the gateway, and what came of it. */
@Composable
private fun ForwardRows(
    own: Messages4Settings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    phone: Messages4Phone?,
    apps: (suspend () -> List<Pair<String, String>>)?,
    none: String,
    stats: ForwardStats?,
) {
    Divider()
    DeviceApps(stringResource(Res.string.m4ui_forward_apps), none, own.forwardApps.keys, apps, onPick = { app, pick ->
        onUpdate.m4 { it.copy(forwardApps = if (pick) it.forwardApps + (app to (it.forwardApps[app] ?: ForwardMode.Metadata.wire)) else it.forwardApps - app) }
    })
    val modes = mapOf(
        ForwardMode.Metadata to stringResource(Res.string.m4ui_mode_meta),
        ForwardMode.Title to stringResource(Res.string.m4ui_mode_title),
        ForwardMode.Full to stringResource(Res.string.m4ui_mode_full),
    )
    for (app in own.forwardApps.keys.sortedBy { phone?.label(it)?.lowercase() ?: it }) {
        Divider()
        DeviceChoice(
            title = phone?.label(app) ?: app,
            detail = stringResource(Res.string.m4ui_forward_mode),
            options = ForwardMode.entries,
            picked = own.forwardMode(app) ?: ForwardMode.Metadata,
            name = { modes.getValue(it) },
            icon = Glyphs.Forward,
            onPick = { mode -> onUpdate.m4 { it.copy(forwardApps = it.forwardApps + (app to mode.wire)) } },
        )
    }
    Divider()
    val minutes = (Messages4Settings.FORWARD_KEEP_CHOICES + own.forwardKeepMinutes).associateWith { stringResource(Res.string.m4ui_minutes, it) }
    DeviceChoice(
        title = stringResource(Res.string.m4ui_forward_keep),
        detail = stringResource(Res.string.m4ui_forward_keep_detail),
        options = Messages4Settings.FORWARD_KEEP_CHOICES,
        picked = own.forwardKeepMinutes,
        name = { minutes.getValue(it) },
        icon = Glyphs.Hourglass,
        onPick = { m -> onUpdate.m4 { it.copy(forwardKeepMinutes = m) } },
    )
    if (stats != null && (stats.sent + stats.expired + stats.overflowed + stats.waiting) > 0) {
        Divider()
        DeviceNote(stringResource(Res.string.moon_device_forward_stats, stats.sent, stats.waiting, stats.expired, stats.overflowed))
    }
}

/** The one number that may text Hermes, whether each answer asks, and what Android still keeps from it. */
@Composable
private fun RelayRows(own: Messages4Settings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, phone: Messages4Phone?) {
    if (phone != null) {
        for (need in listOf(Messages4Need.ReceiveSms, Messages4Need.SendSms)) {
            if (!phone.missing(need)) continue
            DeviceNeed(
                stringResource(Res.string.moon_device_needs_android),
                stringResource(if (need == Messages4Need.ReceiveSms) Res.string.m4ui_allow_receive else Res.string.m4ui_allow_send),
                onClick = { phone.request(need) },
            )
        }
    }
    Divider()
    NumberField(own.relayNumber) { number -> onUpdate.m4 { it.copy(relayNumber = number) } }
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.m4ui_relay_ask),
        short = stringResource(Res.string.moon_device_relay_ask_short),
        full = stringResource(Res.string.m4ui_relay_ask_detail),
        checked = own.relayAskFirst,
        onCheckedChange = { ask -> onUpdate.m4 { it.copy(relayAskFirst = ask) } },
    )
}

/** One watch rule: what it looks for, whom it tells and how often it did, with Remove. */
@Composable
private fun RuleRow(rule: WatchRule, onRemove: () -> Unit) {
    val icon = when (rule.kind) {
        WatchRule.Kind.BatteryBelow -> Glyphs.BatteryWarning
        WatchRule.Kind.Notification -> Glyphs.BellRing
        WatchRule.Kind.Sms -> Glyphs.MessageSquareText
    }
    val detail = listOfNotNull(
        rule.chatTitle?.takeIf { rule.tellAgent }?.let { stringResource(Res.string.m4ui_rule_tells, it) },
        rule.fireCount.takeIf { it > 0 }?.let { stringResource(Res.string.m4ui_rule_fired, it) },
    ).joinToString(", ")
    DeviceThing(icon, rule.describe(), detail.ifEmpty { null }) {
        Button(stringResource(Res.string.m4ui_rule_remove), onClick = onRemove, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
    }
}

/** The user's own words that keep a notification from Hermes, comma-separated, saved a moment after typing stops. */
@OptIn(FlowPreview::class)
@Composable
private fun WordsField(saved: List<String>, onSave: (List<String>) -> Unit) {
    val state = rememberTextFieldState(saved.joinToString(", "))
    val current by rememberUpdatedState(saved)
    val save by rememberUpdatedState(onSave)
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.distinctUntilChanged().debounce(600).collect { typed ->
            val words = typed.split(',', '\n', '，').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            if (words != current) save(words)
        }
    }
    DeviceField(stringResource(Res.string.m4ui_block_words), stringResource(Res.string.m4ui_block_words_detail)) {
        TextField(state, Modifier.fillMaxWidth(), placeholder = stringResource(Res.string.m4ui_block_words_hint))
    }
}

/** The trusted number, saved a moment after typing stops. */
@OptIn(FlowPreview::class)
@Composable
private fun NumberField(saved: String, onSave: (String) -> Unit) {
    val state = rememberTextFieldState(saved)
    val current by rememberUpdatedState(saved)
    val save by rememberUpdatedState(onSave)
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString().trim() }.distinctUntilChanged().debounce(600).collect { typed -> if (typed != current) save(typed) }
    }
    DeviceField(stringResource(Res.string.m4ui_relay_number), stringResource(Res.string.m4ui_relay_number_detail)) {
        TextField(
            state, Modifier.fillMaxWidth(), placeholder = "+44 7700 900000",
            error = if (saved.isNotBlank() && !Messages4Numbers.valid(saved)) stringResource(Res.string.m4ui_relay_number_bad) else null,
        )
    }
}

// ---- The round-4 tools on the Phone tools page (PhoneTools3Settings.kt calls these with one line each) ----

internal fun messages4TitleRes(tool: PhoneTool): StringResource? = when (tool) {
    PhoneTool.Messages -> Res.string.m4ui_tool_messages
    PhoneTool.Notifications -> Res.string.m4ui_tool_notices
    PhoneTool.Watch -> Res.string.m4ui_tool_watch
    PhoneTool.OtpReveal -> Res.string.m4ui_tool_reveal
    else -> null
}

internal fun messages4DetailRes(tool: PhoneTool): StringResource? = when (tool) {
    PhoneTool.Messages -> Res.string.m4ui_tool_messages_detail
    PhoneTool.Notifications -> Res.string.m4ui_tool_notices_detail
    PhoneTool.Watch -> Res.string.m4ui_tool_watch_detail
    PhoneTool.OtpReveal -> Res.string.m4ui_tool_reveal_detail
    else -> null
}

internal fun messages4Icon(tool: PhoneTool): ImageVector? = when (tool) {
    PhoneTool.Messages -> Glyphs.MessageSquareText
    PhoneTool.Notifications -> Glyphs.Bell
    PhoneTool.Watch -> Glyphs.Radar
    PhoneTool.OtpReveal -> Glyphs.KeyRound
    else -> null
}

/** The approval switch's words for the round-4 tools that read something and ask first. */
internal fun messages4ApprovalTitle(tool: PhoneTool): StringResource? = when (tool) {
    PhoneTool.Messages -> Res.string.m4ui_approval_messages
    PhoneTool.Notifications -> Res.string.m4ui_approval_notices
    PhoneTool.Watch -> Res.string.m4ui_approval_watch
    else -> null
}

/** On a round-4 tool's own page, once it's on: the way to the page where its reach is chosen. */
@Composable
internal fun Messages4ToolRows(tool: PhoneTool) {
    if (messages4TitleRes(tool) == null) return
    Divider()
    ActionRow(stringResource(Res.string.m4ui_tool_choose), Glyphs.SlidersHorizontal) { Messages4Nav.open = true }
}
