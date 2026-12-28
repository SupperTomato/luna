package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.HANDSFREE4_ASIDE_QUIET_CHOICES
import dev.hermeskotlin.core.settings.Handsfree4Settings
import dev.hermeskotlin.core.voice.Handsfree4Platform
import dev.hermeskotlin.core.voice.handsfree.VoiceMatcher
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Hourglass
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/*
 * Settings › Voice › Voice chat › Hands-free calls (handsfree4): the own-voice gate, room asides and their quick check,
 * quiet notifications during a call, the "mm-hm", and the memory review after a call. Called with one line from
 * LunaSettingsPages.kt. Every switch starts off and says what it does and what it sends.
 */

private fun AppSettings.withHandsfree4(change: Handsfree4Settings.() -> Handsfree4Settings): AppSettings = copy(handsfree4 = handsfree4.change())

/** The group, with what this device has: Voice Match's print and Do Not Disturb access (phone only). */
@Composable
internal fun Handsfree4SettingsGroup(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val matcher = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<VoiceMatcher>() }.getOrNull() }
    val enrolled = matcher?.enrolled?.collectAsState()?.value
    val access = Handsfree4Platform.dndAccess
    var granted by remember { mutableStateOf(runCatching { access?.granted() }.getOrNull()) }
    // Access is given in Android's own settings: looked at again while the switch waits on it.
    if (access != null && settings.handsfree4.quietNotificationsInCall && granted != true) {
        LaunchedEffect(access) {
            while (true) {
                granted = runCatching { access.granted() }.getOrNull()
                if (granted == true) break
                delay(1_500)
            }
        }
    }
    LunaGroup(stringResource(Res.string.port4_handsfree4_group)) {
        Handsfree4SettingsBody(
            settings = settings,
            onUpdate = onUpdate,
            voicePrint = enrolled,
            dndGranted = if (access == null) null else granted == true,
            onAskDnd = { runCatching { access?.ask() } },
        )
    }
}

/**
 * The rows, drawn from what's given: [voicePrint] null where this build has no Voice Match (the row is hidden),
 * [dndGranted] null where Do Not Disturb can't be set (desktop: the row is hidden). In the order they act: who gets heard,
 * during the call, after it. What a row costs is always in sight, and what it still needs stands right under its switch.
 */
@Composable
internal fun Handsfree4SettingsBody(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    voicePrint: Boolean?,
    dndGranted: Boolean?,
    onAskDnd: () -> Unit,
) {
    val h = settings.handsfree4
    fun set(change: Handsfree4Settings.() -> Handsfree4Settings) = onUpdate { it.withHandsfree4(change) }

    DevicePart(stringResource(Res.string.p6_hf4_who))
    if (voicePrint != null) {
        DeviceSwitch(
            title = stringResource(Res.string.port4_handsfree4_own_voice),
            short = stringResource(Res.string.p6_hf4_own_voice_short),
            full = stringResource(Res.string.port4_handsfree4_own_voice_detail),
            checked = h.ownVoiceGate,
            onCheckedChange = { on -> set { copy(ownVoiceGate = on) } },
        )
        if (h.ownVoiceGate && !voicePrint) DeviceNeed(stringResource(Res.string.port4_handsfree4_own_voice_needs_print))
        Divider()
    }
    DeviceSwitch(
        title = stringResource(Res.string.port4_handsfree4_asides),
        short = stringResource(Res.string.p6_hf4_asides_short),
        full = stringResource(Res.string.port4_handsfree4_asides_detail),
        checked = h.roomAsides,
        onCheckedChange = { on -> set { copy(roomAsides = on) } },
    )
    if (h.roomAsides) {
        val names = HANDSFREE4_ASIDE_QUIET_CHOICES.associateWith { quietLabel(it) }
        Divider()
        DeviceChoice(
            title = stringResource(Res.string.port4_handsfree4_aside_quiet),
            detail = stringResource(Res.string.moon_device_aside_quiet_short),
            options = HANDSFREE4_ASIDE_QUIET_CHOICES,
            picked = h.asideQuietSeconds.takeIf { it in HANDSFREE4_ASIDE_QUIET_CHOICES } ?: HANDSFREE4_ASIDE_QUIET_CHOICES[1],
            name = { names.getValue(it) },
            icon = Glyphs.Hourglass,
            full = stringResource(Res.string.port4_handsfree4_aside_quiet_detail),
        ) { seconds -> set { copy(asideQuietSeconds = seconds) } }
        Divider()
        DeviceSwitch(
            title = stringResource(Res.string.port4_handsfree4_aside_judge),
            short = stringResource(Res.string.p6_hf4_judge_short),
            full = stringResource(Res.string.port4_handsfree4_aside_judge_detail),
            checked = h.asideJudge,
            onCheckedChange = { on -> set { copy(asideJudge = on) } },
            cost = stringResource(Res.string.p6_hf4_judge_cost),
        )
    }

    Divider()
    DevicePart(stringResource(Res.string.p6_hf4_during))
    if (dndGranted != null) {
        DeviceSwitch(
            title = stringResource(Res.string.port4_handsfree4_quiet),
            short = stringResource(Res.string.p6_hf4_quiet_short),
            full = stringResource(Res.string.port4_handsfree4_quiet_detail),
            checked = h.quietNotificationsInCall,
            onCheckedChange = { on ->
                set { copy(quietNotificationsInCall = on) }
                // Asked for when it's turned on, never before.
                if (on && !dndGranted) onAskDnd()
            },
            // Said before the switch is turned on, so the system screen that follows isn't a surprise.
            cost = if (!dndGranted && !h.quietNotificationsInCall) stringResource(Res.string.p6_hf4_dnd_needed) else null,
        )
        if (!dndGranted && h.quietNotificationsInCall) {
            DeviceNeed(
                stringResource(Res.string.port4_handsfree4_quiet_needs_access),
                stringResource(Res.string.port4_handsfree4_quiet_allow),
                onClick = onAskDnd,
            )
        }
        Divider()
    }
    DeviceSwitch(
        title = stringResource(Res.string.port4_handsfree4_mmhm),
        short = stringResource(Res.string.p6_hf4_mmhm_short),
        full = stringResource(Res.string.port4_handsfree4_mmhm_detail),
        checked = h.backchannel,
        onCheckedChange = { on -> set { copy(backchannel = on) } },
    )

    Divider()
    DevicePart(stringResource(Res.string.p6_hf4_after))
    DeviceSwitch(
        title = stringResource(Res.string.port4_handsfree4_review),
        short = stringResource(Res.string.p6_hf4_review_short),
        full = stringResource(Res.string.port4_handsfree4_review_detail),
        checked = h.memoryReview,
        onCheckedChange = { on -> set { copy(memoryReview = on) } },
        cost = stringResource(Res.string.p6_hf4_review_cost),
    )
}

/** A quiet time as its menu says it: whole minutes, else seconds. */
@Composable
private fun quietLabel(seconds: Int): String =
    if (seconds % 60 == 0) stringResource(Res.string.port4_handsfree4_minutes, seconds / 60) else stringResource(Res.string.port4_handsfree4_seconds, seconds)
