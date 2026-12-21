package dev.hermeskotlin.core.handsfree5

import dev.hermeskotlin.core.approvals3.EmergencyStop
import dev.hermeskotlin.core.approvals3.EmergencyStopLevel
import dev.hermeskotlin.core.phonecontrol4.ControlEnd
import dev.hermeskotlin.core.phonecontrol4.PhoneControl4Sessions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/*
 * The stop key (B4-1): volume-down pressed twice while the agent controls the phone stops it, eyes-free, from a pocket
 * or the cover screen, whatever app is in front. After Jilazem's Hermes Android app (MIT) @effd844ed
 * (data/AgentKillSwitch.kt: a 600 ms double press of volume-down) and @0ce64cb3d (HermesAccessibilityService's
 * onKeyEvent, which lets the key through); reimplemented on Luna's emergency stop and screen-control sessions.
 */

/**
 * Counts presses of volume-down: [onKey] is true on the second press that lands within [windowMs] of the first. A
 * press is a key going down for the first time (not a held key's repeats); any other key, or a held key, starts over.
 */
class StopKey5Presses(private val windowMs: Long = WINDOW_MS) {
    private var firstAt: Long? = null

    /** One key event: [volumeDown] the key, [down] its action, [repeat] its repeat count, [at] its time in ms. */
    fun onKey(volumeDown: Boolean, down: Boolean, repeat: Int, at: Long): Boolean {
        if (!volumeDown) {
            // Another key between the two presses: not a double press of volume-down.
            if (down) firstAt = null
            return false
        }
        if (!down) return false
        if (repeat > 0) {
            // Held down: a long press, not a tap.
            firstAt = null
            return false
        }
        val first = firstAt
        if (first != null && at - first in 0..windowMs) {
            firstAt = null
            return true
        }
        firstAt = at
        return false
    }

    fun reset() {
        firstAt = null
    }

    companion object {
        const val WINDOW_MS = 600L
    }
}

/**
 * The stop key's decisions, apart from Android: it watches only while [enabled] and a screen-control session runs in
 * [sessions], never consumes a key (the volume still changes), and on a double press ends the session and engages
 * [stop] for phone actions, so every later step the agent asks for is refused until the user resumes.
 */
class StopKey5(
    private val sessions: () -> PhoneControl4Sessions?,
    private val stop: () -> EmergencyStop?,
    private val enabled: () -> Boolean,
    private val scope: CoroutineScope,
    private val onTripped: () -> Unit = {},
) {
    private val presses = StopKey5Presses()

    /** Whether the key is being watched now: the switch is on and a session runs. */
    fun watching(): Boolean = enabled() && sessions()?.active?.value != null

    /**
     * One key event, as [StopKey5Presses.onKey] takes it. Always false: the key goes on to the system and the app in
     * front (the volume changes, E Ink paging and the talk key see it as before). True only in [tripped]'s sense.
     */
    fun onKey(volumeDown: Boolean, down: Boolean, repeat: Int, at: Long): Boolean {
        if (!watching()) {
            presses.reset()
            return false
        }
        if (presses.onKey(volumeDown, down, repeat, at)) trip()
        return false
    }

    /** Ends the session at once, then engages the emergency stop's phone part (written before anything waits). */
    private fun trip() {
        sessions()?.end(ControlEnd.Stopped)
        StopKey5Status.tripped()
        onTripped()
        val emergency = stop() ?: return
        scope.launch { runCatching { emergency.engage(EmergencyStopLevel.PhoneActions) } }
    }

    fun reset() = presses.reset()
}

/** Where the stop key stands, for the settings page: its service running, and how often it tripped. */
object StopKey5Status {
    private val _running = MutableStateFlow(false)

    /** The accessibility service is on in Android's settings and bound. */
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _trips = MutableStateFlow(0)
    val trips: StateFlow<Int> = _trips.asStateFlow()

    fun running(on: Boolean) {
        _running.value = on
    }

    internal fun tripped() {
        _trips.value += 1
    }
}
