package dev.hermeskotlin.android.handsfree5

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import dev.hermeskotlin.core.approvals3.EmergencyStop
import dev.hermeskotlin.core.handsfree5.StopKey5
import dev.hermeskotlin.core.handsfree5.StopKey5Status
import dev.hermeskotlin.core.phonecontrol4.PhoneControl4Sessions
import dev.hermeskotlin.core.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.context.GlobalContext

/**
 * The stop key (B4-1): while the agent controls the phone, volume-down pressed twice within 600 ms stops it, whatever
 * app is in front ([StopKey5]). It never takes a key: the volume changes as always, and the talk key and E Ink paging
 * see the same presses ([StopKey5Paging] says how paging gives way during a session).
 *
 * Its own accessibility service, never a flag on the screen-control service: it can only filter key events, asks for
 * no window content and no events, and looks at keys only while a session runs. Its component is disabled until
 * Settings › Phone › Screen control › Stop key is on, so Android doesn't even list it before that.
 */
class StopKey5Service : AccessibilityService() {
    private val stopKey: StopKey5 by lazy {
        val koin = GlobalContext.getOrNull()
        StopKey5(
            sessions = { runCatching { koin?.getOrNull<PhoneControl4Sessions>() }.getOrNull() },
            stop = { runCatching { koin?.getOrNull<EmergencyStop>() }.getOrNull() },
            enabled = { stopKey5On() },
            scope = runCatching { koin?.getOrNull<CoroutineScope>() }.getOrNull() ?: CoroutineScope(SupervisorJob() + Dispatchers.Default),
            onTripped = ::buzz,
        )
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        StopKey5Status.running(true)
    }

    // Deliberately empty: the service asks for no events and reads nothing on screen.
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = stopKey.reset()

    override fun onUnbind(intent: Intent?): Boolean {
        StopKey5Status.running(false)
        stopKey.reset()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        StopKey5Status.running(false)
        super.onDestroy()
    }

    /** Always false: the key goes on to the system and the app in front. */
    // Public (it is protected in AccessibilityService) so host tests can press keys.
    public override fun onKeyEvent(event: KeyEvent): Boolean = runCatching {
        stopKey.onKey(
            volumeDown = event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN,
            down = event.action == KeyEvent.ACTION_DOWN,
            repeat = event.repeatCount,
            at = event.eventTime,
        )
    }.getOrDefault(false)

    /** Two short buzzes: stopped, felt in a pocket. */
    private fun buzz() {
        runCatching {
            val vibrator = getSystemService(Vibrator::class.java) ?: return
            if (vibrator.hasVibrator()) vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 60, 80, 60), -1))
        }
    }
}

/** Whether Settings › Phone › Screen control › Stop key is on. */
internal fun stopKey5On(): Boolean = runCatching {
    GlobalContext.getOrNull()?.getOrNull<SettingsStore>()?.settings?.value?.handsfree5?.stopKey == true
}.getOrDefault(false)
