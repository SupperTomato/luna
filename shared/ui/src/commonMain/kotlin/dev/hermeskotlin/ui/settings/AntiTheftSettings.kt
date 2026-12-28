package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.phone.PhoneTool
import dev.hermeskotlin.core.phonetools4.AntiTheftState
import dev.hermeskotlin.core.phonetools4.AntiTheftStore
import dev.hermeskotlin.core.phonetools4.PhoneTools4Settings
import dev.hermeskotlin.core.phonetools4.THEFT_TOOLS
import dev.hermeskotlin.core.phonetools4.TheftEvent
import dev.hermeskotlin.core.settings.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.AudioLines
import dev.hermeskotlin.designsystem.icons.Camera
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Lock
import dev.hermeskotlin.designsystem.icons.MapPin
import dev.hermeskotlin.designsystem.icons.Mic
import dev.hermeskotlin.designsystem.icons.Share2
import dev.hermeskotlin.designsystem.icons.ShieldAlert
import dev.hermeskotlin.designsystem.icons.Siren
import dev.hermeskotlin.designsystem.icons.Smartphone
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Whether Settings › Phone › Anti-theft is open; the settings page draws it over itself. */
internal object AntiTheftNav {
    var open by mutableStateOf(false)

    /** Opened from Phone tools, which stands aside meanwhile: closing this page is the way back there. */
    var fromPhoneTools by mutableStateOf(false)
}

private fun (((AppSettings) -> AppSettings) -> Unit).pt4(change: (PhoneTools4Settings) -> PhoneTools4Settings) =
    this { it.copy(phoneTools4 = change(it.phoneTools4)) }

/** The row in Settings › Phone that opens the page. Phone only. */
@Composable
internal fun AntiTheftSettingsEntry(settings: AppSettings) {
    if (isDesktop) return
    Divider()
    NavRow(
        title = stringResource(Res.string.ptl4_at_title),
        detail = stringResource(if (settings.phoneTools4.theftArmed) Res.string.ptl4_at_entry_armed else Res.string.ptl4_at_entry_detail),
        icon = Glyphs.ShieldAlert,
        onClick = {
            AntiTheftNav.fromPhoneTools = false
            AntiTheftNav.open = true
        },
    )
}

/** The page, over the settings page while [AntiTheftNav.open]. */
@Composable
internal fun AntiTheftSettingsOverlay(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, onOpenPhoneTools: (() -> Unit)? = null) {
    if (!AntiTheftNav.open || isDesktop) return
    PlatformBackHandler(enabled = true) { AntiTheftNav.open = false }
    val store = remember { runCatching { org.koin.mp.KoinPlatform.getKoinOrNull()?.getOrNull<AntiTheftStore>() }.getOrNull() }
    val state by (store?.value ?: remember { MutableStateFlow(AntiTheftState()) }).collectAsState()
    val phone = rememberAntiTheftPhone()
    var kept by remember { mutableStateOf(0) }
    val files by produceState(emptyList<TheftFile>(), phone, kept, state.events.size) { value = phone?.files().orEmpty() }
    AntiTheftSettingsView(
        settings, onUpdate, state, phone, files,
        onSetCode = { code -> store?.setCode(code) == true },
        onClearKept = {
            store?.clearKept()
            phone?.deleteAll()
            kept++
        },
        onBack = { AntiTheftNav.open = false },
        onOpenPhoneTools = onOpenPhoneTools?.let { open -> { if (AntiTheftNav.fromPhoneTools) AntiTheftNav.open = false else open() } },
    )
}

/**
 * Settings › Phone › Anti-theft (round 4, phonetools4 [R4-1-27]): whether it is armed, what it does and how to stop it;
 * the arm switch and the theft code it needs; the tools, each on its own switch; what Android must allow for those that
 * are on; the SIM watch; and what is kept on the phone. Everything starts off. Stateless, so previews and snapshots
 * draw it ([phone] null draws no permission rows).
 */
@Composable
internal fun AntiTheftSettingsView(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    state: AntiTheftState,
    phone: AntiTheftPhone?,
    files: List<TheftFile>,
    onSetCode: (String) -> Boolean,
    onClearKept: () -> Unit,
    onBack: () -> Unit,
    /** Opens Settings › Phone tools, where each tool's Ask first is; null draws no link. */
    onOpenPhoneTools: (() -> Unit)? = null,
) {
    val own = settings.phoneTools4
    val on = settings.phoneToolsOn.toSet()
    val armed = own.theftArmed && state.hasCode
    var deleting by remember { mutableStateOf(false) }
    // Deleting can't be undone: asked once more, with the destructive button.
    Dialog(
        visible = deleting,
        onDismissRequest = { deleting = false },
        title = stringResource(Res.string.ptl4_at_delete_title),
        message = stringResource(Res.string.ptl4_at_delete_message),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = { deleting = false }, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.ptl4_at_delete_confirm), onClick = {
                deleting = false
                onClearKept()
            }, variant = ButtonVariant.Danger, size = ButtonSize.Small)
        },
    )
    DevicePage(
        stringResource(Res.string.ptl4_at_title),
        onBack,
        state = if (armed) {
            stringResource(Res.string.moon_device_theft_armed, THEFT_TOOLS.count { it.id in on }, THEFT_TOOLS.size)
        } else {
            stringResource(Res.string.moon_device_theft_not_armed)
        },
    ) {
        DeviceTwoSides(stringResource(Res.string.moon_device_theft_does), stringResource(Res.string.moon_device_theft_stops))

        LunaGroup(null) {
            DeviceSwitch(
                title = stringResource(Res.string.ptl4_at_arm),
                short = stringResource(
                    when {
                        !state.hasCode -> Res.string.ptl4_at_arm_needs_code
                        armed -> Res.string.moon_device_theft_disarm_short
                        else -> Res.string.moon_device_theft_arm_short
                    },
                ),
                full = if (state.hasCode) stringResource(Res.string.ptl4_at_arm_detail) + " " + stringResource(Res.string.p6_at_disarm) else null,
                checked = armed,
                onCheckedChange = { arm -> onUpdate.pt4 { it.copy(theftArmed = arm) } },
                enabled = state.hasCode || own.theftArmed,
            )
            Divider()
            CodeField(state.hasCode, onSetCode)
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LunaGroup(stringResource(Res.string.ptl4_at_section_tools)) {
                if (!settings.phoneTools) {
                    val off = stringResource(Res.string.ptl4_at_tools_master_off)
                    if (onOpenPhoneTools != null) {
                        DeviceNeed(off, stringResource(Res.string.p6_at_ask_open), onOpenPhoneTools)
                    } else {
                        LunaCaption(off, modifier = Modifier.padding(horizontal = LunaRowInset, vertical = 12.dp))
                    }
                }
                for (tool in THEFT_TOOLS) {
                    Divider()
                    DeviceSwitch(
                        title = stringResource(theftTitle(tool)),
                        short = stringResource(theftShort(tool)),
                        full = stringResource(theftDetail(tool)),
                        checked = tool.id in on,
                        onCheckedChange = { turnOn ->
                            onUpdate { s -> s.copy(phoneToolsOn = if (turnOn) (s.phoneToolsOn + tool.id).distinct() else s.phoneToolsOn - tool.id) }
                            if (turnOn && phone != null) theftNeeds(tool).firstOrNull(phone::missing)?.let(phone::request)
                        },
                        cost = theftRisk(tool)?.let { stringResource(it) },
                    )
                }
            }
            LunaCaption(stringResource(Res.string.ptl4_at_note), modifier = Modifier.padding(horizontal = LunaRowInset))
        }

        // For the tools that are on, and the SIM watch.
        val needs = THEFT_TOOLS.filter { it.id in on }.flatMap(::theftNeeds) + if (own.theftSimWatch) listOf(AntiTheftNeed.PhoneState) else emptyList()
        LunaGroup(stringResource(Res.string.ptl4_at_section_allow)) {
            if (phone != null) {
                for (need in needs.distinct().filter(phone::missing)) {
                    Divider()
                    DeviceNeed(stringResource(needLabel(need)), stringResource(Res.string.common_allow), onClick = { phone.request(need) })
                }
            }
        }

        LunaGroup(stringResource(Res.string.p6_at_ask_title), flat = true) {
            DeviceIntro(stringResource(Res.string.moon_device_theft_ask_short), stringResource(Res.string.ptl4_at_ask_note))
            // With phone tools off the way there stands over the tools already.
            if (onOpenPhoneTools != null && settings.phoneTools) ActionRow(stringResource(Res.string.p6_at_ask_open), Glyphs.Smartphone, onOpenPhoneTools)
        }

        LunaGroup(stringResource(Res.string.ptl4_at_section_more)) {
            DeviceSwitch(
                title = stringResource(Res.string.ptl4_at_sim),
                short = stringResource(Res.string.moon_device_theft_sim_short),
                full = stringResource(Res.string.ptl4_at_sim_detail),
                checked = own.theftSimWatch,
                onCheckedChange = { watch ->
                    onUpdate.pt4 { it.copy(theftSimWatch = watch) }
                    if (watch && phone?.missing(AntiTheftNeed.PhoneState) == true) phone.request(AntiTheftNeed.PhoneState)
                },
            )
            Divider()
            val seconds = (PhoneTools4Settings.AUDIO_CHOICES + own.theftAudioSeconds).associateWith { stringResource(Res.string.ptl4_at_seconds, it) }
            DeviceChoice(
                title = stringResource(Res.string.ptl4_at_audio_len),
                detail = stringResource(Res.string.ptl4_at_audio_len_detail),
                options = PhoneTools4Settings.AUDIO_CHOICES,
                picked = own.theftAudioSeconds,
                name = { seconds.getValue(it) },
                icon = Glyphs.AudioLines,
                onPick = { n -> onUpdate.pt4 { it.copy(theftAudioSeconds = n) } },
            )
            Divider()
            val minutes = (PhoneTools4Settings.TRAIL_CHOICES + own.theftTrailMinutes).associateWith { stringResource(Res.string.ptl4_at_minutes, it) }
            DeviceChoice(
                title = stringResource(Res.string.ptl4_at_trail_every),
                detail = stringResource(Res.string.moon_device_theft_trail_short),
                options = PhoneTools4Settings.TRAIL_CHOICES,
                picked = own.theftTrailMinutes,
                name = { minutes.getValue(it) },
                icon = Glyphs.MapPin,
                onPick = { n -> onUpdate.pt4 { it.copy(theftTrailMinutes = n) } },
            )
        }

        LunaGroup(stringResource(Res.string.ptl4_at_section_kept), flat = true) {
            val photos = files.count { it.photo }
            val sims = state.events.count { it.kind == TheftEvent.Kind.SimChanged }
            val any = files.isNotEmpty() || state.trail.isNotEmpty() || state.events.isNotEmpty()
            DeviceIntro(
                if (any) {
                    stringResource(Res.string.moon_device_theft_kept, photos, files.size - photos, state.trail.size, sims)
                } else {
                    stringResource(Res.string.moon_device_theft_kept_none)
                },
            )
            for (file in files.take(MAX_FILES_SHOWN)) FileRow(file, onShare = phone?.let { p -> { p.share(file.name) } })
            if (any) DeviceDanger(stringResource(Res.string.ptl4_at_delete_kept)) { deleting = true }
        }

        DeviceIntro(stringResource(Res.string.moon_device_theft_log))
    }
}

private const val MAX_FILES_SHOWN = 10

/** Set or change the theft code: typed hidden, saved with Save, never shown again. The page's one lit key until there is one. */
@Composable
private fun CodeField(hasCode: Boolean, onSetCode: (String) -> Boolean) {
    val field = rememberTextFieldState()
    var tooShort by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    LaunchedEffect(field.text) { if (field.text.isNotEmpty()) saved = false }
    DeviceField(
        title = stringResource(Res.string.ptl4_at_code),
        short = stringResource(if (hasCode) Res.string.ptl4_at_code_set else Res.string.moon_device_theft_code_short),
        full = stringResource(Res.string.ptl4_at_code_detail, AntiTheftStore.MIN_CODE),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TextField(
                field, Modifier.fillMaxWidth(), password = true,
                placeholder = stringResource(if (hasCode) Res.string.ptl4_at_code_change else Res.string.ptl4_at_code_hint),
                error = if (tooShort) stringResource(Res.string.ptl4_at_code_short, AntiTheftStore.MIN_CODE) else null,
                supportingText = if (saved) stringResource(Res.string.ptl4_at_code_saved) else null,
            )
            Button(
                stringResource(Res.string.ptl4_at_code_save),
                onClick = {
                    val ok = onSetCode(field.text.toString())
                    tooShort = !ok
                    if (ok) {
                        field.clearText()
                        saved = true
                    }
                },
                variant = if (hasCode) ButtonVariant.Secondary else ButtonVariant.Primary,
                size = ButtonSize.Small,
                enabled = field.text.isNotEmpty(),
            )
        }
    }
}

/** A photo or a recording kept here: which camera, when and how large, with the key that shares it. */
@Composable
private fun FileRow(file: TheftFile, onShare: (() -> Unit)?) {
    val kind = when {
        !file.photo -> Res.string.ptl4_at_file_audio
        file.name.endsWith("-front.jpg") -> Res.string.ptl4_at_file_front
        else -> Res.string.ptl4_at_file_back
    }
    DeviceThing(
        if (file.photo) Glyphs.Camera else Glyphs.AudioLines,
        stringResource(kind),
        stringResource(Res.string.moon_device_theft_file, file.label, ((file.sizeBytes + 1023) / 1024).toInt()),
    ) {
        if (onShare != null) IconButton(Glyphs.Share2, stringResource(Res.string.ptl4_at_share), onClick = onShare)
    }
}

/** What a riskier tool says besides what it does: it records, follows, or does several things at once. */
private fun theftRisk(tool: PhoneTool): StringResource? = when (tool) {
    PhoneTool.TheftAudio -> Res.string.p6_at_risk_audio
    PhoneTool.TheftLocation -> Res.string.p6_at_risk_trail
    PhoneTool.TheftResponse -> Res.string.p6_at_risk_response
    else -> null
}

/** What Android must allow for [tool]. */
internal fun theftNeeds(tool: PhoneTool): List<AntiTheftNeed> = when (tool) {
    PhoneTool.TheftPhotos -> listOf(AntiTheftNeed.Camera, AntiTheftNeed.Overlay)
    PhoneTool.TheftAudio -> listOf(AntiTheftNeed.Microphone, AntiTheftNeed.Overlay)
    PhoneTool.TheftLocation -> listOf(AntiTheftNeed.Location, AntiTheftNeed.BackgroundLocation)
    PhoneTool.TheftLock -> listOf(AntiTheftNeed.DeviceAdmin)
    PhoneTool.TheftResponse -> emptyList()
    else -> emptyList()
}

private fun needLabel(need: AntiTheftNeed): StringResource = when (need) {
    AntiTheftNeed.Camera -> Res.string.ptl4_at_allow_camera
    AntiTheftNeed.Microphone -> Res.string.ptl4_at_allow_mic
    AntiTheftNeed.Location -> Res.string.ptl4_at_allow_location
    AntiTheftNeed.BackgroundLocation -> Res.string.ptl4_at_allow_location_always
    AntiTheftNeed.Overlay -> Res.string.ptl4_at_allow_overlay
    AntiTheftNeed.DeviceAdmin -> Res.string.ptl4_at_allow_admin
    AntiTheftNeed.PhoneState -> Res.string.ptl4_at_allow_phone_state
}

internal fun theftTitle(tool: PhoneTool): StringResource = when (tool) {
    PhoneTool.TheftPhotos -> Res.string.ptl4_tool_theft_photos
    PhoneTool.TheftLocation -> Res.string.ptl4_tool_theft_location
    PhoneTool.TheftAudio -> Res.string.ptl4_tool_theft_audio
    PhoneTool.TheftLock -> Res.string.ptl4_tool_theft_lock
    else -> Res.string.ptl4_tool_theft_response
}

/** What only [tool] does; that all of them need arming and the code, and show a notification, is in [theftDetail]. */
private fun theftShort(tool: PhoneTool): StringResource = when (tool) {
    PhoneTool.TheftPhotos -> Res.string.moon_device_theft_photos_short
    PhoneTool.TheftLocation -> Res.string.moon_device_theft_location_short
    PhoneTool.TheftAudio -> Res.string.moon_device_theft_audio_short
    PhoneTool.TheftLock -> Res.string.moon_device_theft_lock_short
    else -> Res.string.moon_device_theft_response_short
}

internal fun theftDetail(tool: PhoneTool): StringResource = when (tool) {
    PhoneTool.TheftPhotos -> Res.string.ptl4_tool_theft_photos_detail
    PhoneTool.TheftLocation -> Res.string.ptl4_tool_theft_location_detail
    PhoneTool.TheftAudio -> Res.string.ptl4_tool_theft_audio_detail
    PhoneTool.TheftLock -> Res.string.ptl4_tool_theft_lock_detail
    else -> Res.string.ptl4_tool_theft_response_detail
}

internal fun theftIcon(tool: PhoneTool): ImageVector = when (tool) {
    PhoneTool.TheftPhotos -> Glyphs.Camera
    PhoneTool.TheftLocation -> Glyphs.MapPin
    PhoneTool.TheftAudio -> Glyphs.Mic
    PhoneTool.TheftLock -> Glyphs.Lock
    else -> Glyphs.Siren
}

/** On an anti-theft tool's own page under Phone tools: the way to this page. */
@Composable
internal fun AntiTheftToolRows(tool: PhoneTool) {
    if (tool !in THEFT_TOOLS) return
    Divider()
    ActionRow(stringResource(Res.string.ptl4_at_open), Glyphs.ShieldAlert) {
        AntiTheftNav.fromPhoneTools = true
        AntiTheftNav.open = true
    }
}
