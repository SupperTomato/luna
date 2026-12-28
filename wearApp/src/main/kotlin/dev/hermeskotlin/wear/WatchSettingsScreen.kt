package dev.hermeskotlin.wear

import android.app.role.RoleManager
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text

/**
 * What the watch does by itself, in three parts: how talking starts, what becomes of a reply, and what is felt on the
 * wrist. Under the page's name stands how the phone does, since all of it goes through there.
 */
@Composable
internal fun WatchSettingsScreen(link: WatchLink, store: WatchStore) {
    val phone by link.phone.collectAsState()
    val speak by store.speak.collectAsState()
    val live by store.live.collectAsState()
    val liveVoice by link.liveVoice.collectAsState()
    val context = LocalContext.current
    val wear3 = remember(context) { Wear3WatchPrefs.of(context) }
    val haptics by wear3.haptics.collectAsState()
    val strong by wear3.strongHaptics.collectAsState()
    // The assistant role belongs to the system, so it is asked rather than remembered: it can be taken away in
    // Settings at any time. A watch without the role (some builds drop it) simply doesn't show the row.
    val roles = remember(context) { context.getSystemService(RoleManager::class.java) }
    val canBeAssistant = remember(roles) { roles?.isRoleAvailable(RoleManager.ROLE_ASSISTANT) == true }
    var isAssistant by remember { mutableStateOf(roles?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true) }
    // Wear's own "Digital assistant app" screen is where the role is picked there: some builds refuse the
    // role request itself ("Role is not requestable"). The system picker stays the fallback for the ones that
    // have no such screen.
    val assistantRequest = remember(context, roles) {
        Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).takeIf { context.packageManager.resolveActivity(it, 0) != null }
            ?: roles?.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT)
    }
    // The picker closing with nothing picked is that refusal, so the row says so instead of doing nothing again.
    var refused by remember { mutableStateOf(false) }
    val askAssistant = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isAssistant = roles?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true
        refused = !isAssistant && assistantRequest?.action != Settings.ACTION_VOICE_INPUT_SETTINGS
    }
    val listState = rememberTransformingLazyColumnState()
    LunaWatchList(listState, spacing = 0.dp) {
        item { WatchHeading(stringResource(R.string.wear_settings), phoneLabel(phone)?.text()) }
        item { WatchPart(stringResource(R.string.moon_watch_talking)) }
        // One short line each, and what it means under it: longer labels wrap on a round screen.
        if (liveVoice) {
            item { VoiceSwitch(stringResource(R.string.wear_talk_live), stringResource(R.string.wear_talk_live_detail), live, store::setLive) }
        }
        // Hands-free gestures, each off until turned on (WatchMotionTalk.kt).
        item {
            val motion = remember(context) { WatchMotionPrefs.of(context) }
            val shake by motion.shake.collectAsState()
            VoiceSwitch(stringResource(R.string.wl3_watch_shake), stringResource(R.string.wl3_watch_shake_detail), shake, motion::setShake)
        }
        item {
            val motion = remember(context) { WatchMotionPrefs.of(context) }
            val raise by motion.raise.collectAsState()
            VoiceSwitch(stringResource(R.string.wl3_watch_raise), stringResource(R.string.wl3_watch_raise_detail), raise, motion::setRaise)
        }
        // The wake phrase out of view, once the phone turned it on (talkwatch4, WatchWake.kt).
        item { WatchWakeBackgroundRow() }
        // Round 3 (wear3): the phone mic remote.
        item {
            val phoneMic by wear3.phoneMic.collectAsState()
            VoiceSwitch(stringResource(R.string.wear3_phone_mic), stringResource(R.string.wear3_phone_mic_detail), phoneMic, wear3::setPhoneMic)
        }
        // Not a switch: the system's picker decides it, and it can be taken away there too.
        if (canBeAssistant && assistantRequest != null) {
            item {
                WatchRow(
                    stringResource(R.string.wear_assistant),
                    { askAssistant.launch(assistantRequest) },
                    line = stringResource(
                        when {
                            isAssistant -> R.string.wear_assistant_set
                            refused -> R.string.wear_assistant_refused
                            else -> R.string.wear_assistant_unset
                        },
                    ),
                    end = if (isAssistant) { { StateMoon(MoonState.Lit) } } else null,
                )
            }
        }
        item { WatchPart(stringResource(R.string.wear_port_channel_replies)) }
        item { VoiceSwitch(stringResource(R.string.wear_read_aloud), stringResource(R.string.wear_read_aloud_detail), speak, store::setSpeak) }
        item { WatchPart(stringResource(R.string.moon_watch_wrist)) }
        item { VoiceSwitch(stringResource(R.string.wear3_haptics), stringResource(R.string.wear3_haptics_detail), haptics, wear3::setHaptics) }
        if (haptics) {
            item { VoiceSwitch(stringResource(R.string.wear3_strong_haptics), stringResource(R.string.wear3_strong_haptics_detail), strong, wear3::setStrongHaptics) }
        }
    }
}

/**
 * One switch, the whole row its target, on the page itself: what it does, what that means, and its small moon at the end.
 * One that can't be turned on still says why.
 */
@Composable
internal fun VoiceSwitch(label: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = WatchGutter.onDial - RowReach)
            .clip(WatchRowShape)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = WatchTarget.onDial)
            .padding(horizontal = RowReach, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = sans(14, FontWeight.SemiBold, if (enabled) Ink else InkQuiet, line = 17))
            Text(detail, style = sans(12, color = InkQuiet))
        }
        MoonSwitch(checked, enabled)
    }
}

/**
 * The phone's switch at a wrist's scale: a small moon on its track, a crescent in its ring while off, whole and dark on the
 * lit track while on, so the two differ in light and shape as well as in place. It only draws; the row is the control.
 */
@Composable
private fun MoonSwitch(on: Boolean, enabled: Boolean) {
    val fill = MaterialTheme.colorScheme.primaryContainer
    val ink = MaterialTheme.colorScheme.onPrimaryContainer
    Canvas(Modifier.size(36.dp.onDial, 22.dp.onDial)) {
        val lit = on && enabled
        val end = size.height / 2
        drawRoundRect(if (lit) fill else SoftKey, cornerRadius = CornerRadius(end))
        val rtl = layoutDirection == LayoutDirection.Rtl
        val thumb = Offset(if (on != rtl) size.width - end else end, end)
        val radius = end * 0.69f
        val ring = end * 0.1f
        val face = if (lit) ink else InkQuiet
        drawCircle(face, radius = radius - ring / 2, center = thumb, style = Stroke(ring))
        drawPath(Path().apply { phase(if (on) 1f else 0.2f, thumb, radius, waning = rtl) }, face)
    }
}
