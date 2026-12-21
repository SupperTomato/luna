package dev.hermeskotlin.core.phonecontrol5

import dev.hermeskotlin.core.phone.PhoneToolException
import dev.hermeskotlin.core.phonecontrol4.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The separate screen as it was opened: its display id, and whether Android let it be trusted and hide its keyboard. */
data class PhoneControl5Opened(val display: Int, val trusted: Boolean = false, val keyboardHidden: Boolean = false)

/** What opens and closes the separate screen (Luna's service in Shizuku's process). */
interface PhoneControl5Opener {
    /** Creates the virtual display; throws [PhoneToolException] saying why when Android refuses. */
    suspend fun openDisplay(): PhoneControl5Opened

    /** Removes it; the apps on it go with it. */
    suspend fun closeDisplay()
}

/**
 * The separate screen's life: it exists only inside a control session the user allowed for it, opened at the session's
 * first step and closed when that session ends in any way (Stop, a lock, its time, the switch, another chat).
 */
class PhoneControl5Screens(private val sessions: PhoneControl4Sessions) {
    private val lock = Mutex()
    private var held: Pair<Long, PhoneControl5Opened>? = null
    private var opener: PhoneControl5Opener? = null

    private val _open = MutableStateFlow<PhoneControl5Opened?>(null)

    /** The separate screen open now, for the live view; null when there's none. */
    val open: StateFlow<PhoneControl5Opened?> = _open.asStateFlow()

    /** The separate screen of the session running now, opened through [with] if it isn't yet. */
    suspend fun displayFor(with: PhoneControl5Opener): PhoneControl5Opened {
        val session = sessions.active.value?.takeIf { it.way == ControlWay.SeparateScreen }
            ?: throw PhoneToolException("No separate-screen session is running; the next call asks the user again.")
        return lock.withLock {
            held?.let { (id, opened) -> if (id == session.id) return@withLock opened }
            closeLocked()
            val opened = with.openDisplay()
            opener = with
            // The session may have ended while the display was being made: then it goes at once.
            if (sessions.active.value?.id != session.id) {
                closeLocked()
                throw PhoneToolException("Screen control ended.")
            }
            held = session.id to opened
            _open.value = opened
            opened
        }
    }

    /** Called whenever the running session changes: a separate screen that isn't [active]'s closes. */
    suspend fun sessionChanged(active: ControlSession?) {
        lock.withLock {
            val (id, _) = held ?: return@withLock
            if (active?.id != id || active.way != ControlWay.SeparateScreen) closeLocked()
        }
    }

    /** Closes the separate screen now (Shizuku switched off, its service gone). */
    suspend fun close() = lock.withLock { closeLocked() }

    /** Forgets the separate screen without asking the service (it died, taking the display with it). */
    fun forget() {
        held = null
        opener = null
        _open.value = null
    }

    private suspend fun closeLocked() {
        val by = opener
        held = null
        opener = null
        _open.value = null
        if (by != null) runCatching { by.closeDisplay() }
    }
}
