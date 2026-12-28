package dev.hermeskotlin.ui.voice

import dev.hermeskotlin.core.auth.SignInGate
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.voice.HandoffAction
import dev.hermeskotlin.core.voice.HandoffKey
import dev.hermeskotlin.core.voice.HandoffPhase
import dev.hermeskotlin.core.voice.HandoffReply
import dev.hermeskotlin.core.voice.HandoffRoute
import dev.hermeskotlin.core.voice.LiveAnswer
import dev.hermeskotlin.core.voice.LiveHistoryMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull

internal enum class HandoffProblem { Unavailable, Missing, Offline, Changed, NotReleased, StartFailed }

/** One chat's manual exchange. The public view contains no capabilities, SDP or conversation. */
internal class LiveHandoff(
    val session: ChatSession,
    private val voice: VoiceController,
    private val current: () -> Boolean,
    private val available: () -> Boolean = { true },
    private val scope: CoroutineScope? = null,
    private val extras: () -> LiveCallExtras,
) {
    data class View(
        val phase: HandoffPhase? = null,
        val sending: Boolean = false,
        val code: String? = null,
        val busy: Boolean = false,
        val problem: HandoffProblem? = null,
        val expiresAt: Long? = null,
        val released: Boolean = false,
    )

    val visible = MutableStateFlow(false)
    val view = MutableStateFlow(View())
    val sessionId = session.state.value.storedSessionId
    private val now = monotonicMillis()
    private val active = Mutex()
    private var route: HandoffRoute? = null
    private var key: HandoffKey? = null
    private var offerId: String? = null
    private var pendingRecap: List<LiveHistoryMessage>? = null
    private val api get() = voice.handoffApi
    private fun valid() = current() && available() && sessionId != null && session.state.value.storedSessionId == sessionId && voice.canManageHandoff()
    fun remaining() = view.value.expiresAt?.let { (it - now()).coerceAtLeast(0) }

    private fun problem(why: HandoffProblem) {
        view.update { it.copy(problem = why) }
    }

    private suspend fun once(block: suspend () -> Unit) {
        if (!active.tryLock()) return
        try {
            if (!valid()) return problem(HandoffProblem.Changed)
            view.update { it.copy(busy = true, problem = null) }
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            problem(HandoffProblem.Offline)
        } finally {
            if (!current()) reset()
            view.update { it.copy(busy = false) }
            active.unlock()
        }
    }

    fun reset() {
        pendingRecap = null
        route = null
        key = null
        offerId = null
        view.value = View()
    }

    private suspend fun step(
        action: HandoffAction,
        code: String? = null,
        history: List<LiveHistoryMessage>? = null,
    ): HandoffReply? {
        val target = route ?: return null
        val peer = key ?: return null
        val result = api.exchange(target, action, peer, offerId, code = code, history = history)
        if (target !== route || peer !== key) return null
        if (!valid()) {
            problem(if (available()) HandoffProblem.Changed else HandoffProblem.Offline)
            return null
        }
        if (result !is ApiResult.Success) {
            problem(when {
                result == ApiResult.SessionExpired -> HandoffProblem.Changed
                result is ApiResult.Failed && result.status in listOf(404, 409) -> HandoffProblem.Missing
                else -> HandoffProblem.Offline
            })
            return null
        }
        val reply = result.value
        offerId = reply.offer
        if (reply.phase !in listOf(HandoffPhase.Claimed, HandoffPhase.Reserved)) pendingRecap = null
        view.update { it.copy(phase = reply.phase, code = reply.code, expiresAt = now() + reply.ttl * 1000L) }
        return reply
    }

    suspend fun offer() = once {
        if (view.value.phase != null) return@once
        val source = voice.handoffSource(session) ?: return@once problem(HandoffProblem.Unavailable)
        route = source.first
        key = source.second
        view.update { it.copy(sending = true) }
        step(HandoffAction.Offer)
    }

    suspend fun claim() = once {
        if (view.value.phase != null) return@once
        if (!voice.canClaimHandoff()) return@once problem(HandoffProblem.Unavailable)
        // Reuse this receiver's key if only the claim response was lost.
        if (route == null || view.value.sending) {
            route = HandoffRoute(session.gateway, session.profile, sessionId ?: return@once, SignInGate.holding { it })
            key = HandoffKey.fresh()
        }
        view.update { it.copy(sending = false) }
        step(HandoffAction.Claim)
    }

    suspend fun refresh() = once { if (offerId != null) step(HandoffAction.Status) }

    suspend fun cancel() = once {
        if (offerId != null && step(HandoffAction.Cancel)?.phase == HandoffPhase.Cancelled) reset()
    }

    /** Compare code first, then revalidate the actual live peer on BOTH sides of the reservation. */
    suspend fun confirm() = once {
        val state = view.value
        if (!state.sending || remaining() == 0L || state.phase !in listOf(HandoffPhase.Claimed, HandoffPhase.Reserved)) return@once
        if (pendingRecap == null) {
            val proof = key ?: return@once
            if (voice.handoffSource(session)?.second !== proof) return@once problem(HandoffProblem.Changed)
            val reserved = step(HandoffAction.Reserve, state.code) ?: return@once
            if (reserved.phase != HandoffPhase.Reserved || reserved.code != state.code) return@once problem(HandoffProblem.Changed)
            if (!valid() || voice.handoffSource(session)?.second !== proof) return@once problem(HandoffProblem.Changed)
            // Once hang-up starts, rotation mustn't lose the only copy available for a manual retry.
            withContext(NonCancellable) {
                val recap = voice.releaseForHandoff(session, proof)
                if (key !== proof) return@withContext
                pendingRecap = recap
                if (pendingRecap != null) {
                    view.update { it.copy(released = true) }
                    val forOffer = offerId
                    scope?.launch {
                        delay(remaining() ?: 0L)
                        if (offerId == forOffer) pendingRecap = null
                    }
                }
            }
            if (pendingRecap == null) return@once problem(HandoffProblem.NotReleased)
        }
        // A lost publication response may be retried, not a second hang-up or another call.
        currentCoroutineContext().ensureActive()
        if (valid() && remaining() != 0L) step(HandoffAction.Release, history = pendingRecap)
    }

    /** Called only by the consent button's current microphone grant, never by refresh or a notification. */
    suspend fun accept() = once {
        if (view.value.phase != HandoffPhase.Ready || remaining() == 0L) return@once
        if (!voice.canReceiveHandoff()) return@once problem(HandoffProblem.Unavailable)
        val target = route ?: return@once
        val peer = key ?: return@once
        val acceptedAt = now()
        val reply = step(if (view.value.sending) HandoffAction.Reclaim else HandoffAction.Accept) ?: return@once
        val attempt = Attempt(target, peer, reply.offer, reply.attempt ?: return@once, acceptedAt + minOf(reply.ttl, 30) * 1000L)
        if (!valid() || !voice.receiveHandoff(session, extras(), attempt)) attempt.failed()
    }

    /** One acceptance; a late result cannot address a new transfer. No fallback to ordinary voice chat. */
    inner class Attempt(
        val target: HandoffRoute,
        private val peer: HandoffKey,
        private val offer: String,
        private val nonce: String,
        private val deadline: Long,
    ) {
        private var submitted = false
        // An unused acceptance can be abandoned. Once dial is sent, a lost answer or an
        // unconfirmed provider close must never be reported as safe to retry.
        private var canAbandon = true
        var mediaOpen = false
        var connected = false
            private set
        var recap = emptyList<LiveHistoryMessage>()
            private set

        suspend fun allowed() = SignInGate.holding { it == target.epoch } && valid() && route === target &&
            offerId == offer && (submitted || now() < deadline)

        suspend fun dial(sdp: String): LiveAnswer {
            check(!submitted && allowed())
            submitted = true
            canAbandon = false
            val result = api.exchange(target, HandoffAction.Dial, peer, offer, attempt = nonce, sdp = sdp)
            if (result !is ApiResult.Success) {
                // No SDP on refusal. The gateway still decides whether this attempt can return to Ready.
                canAbandon = result is ApiResult.Failed && result.status in 400..599
                error("Live call unavailable")
            }
            val response = result.value
            recap = response.history
            return requireNotNull(response.answer)
        }

        /** Called after disposing this attempt’s peer, including on cancellation during setup. */
        suspend fun settle(answer: LiveAnswer) {
            canAbandon = api.settle(target, answer)
        }

        suspend fun ready() {
            check(allowed())
            val result = api.exchange(target, HandoffAction.Connected, peer, offer, attempt = nonce)
            check((result as? ApiResult.Success)?.value?.phase == HandoffPhase.Connected && allowed())
            connected = true
            view.value = View(phase = HandoffPhase.Connected)
        }

        suspend fun failed() {
            if (connected) return
            if (mediaOpen || !canAbandon) {
                if (route === target && current()) problem(HandoffProblem.NotReleased)
                return
            }
            val result = withTimeoutOrNull(10_000L) {
                api.exchange(target, HandoffAction.Failed, peer, offer, attempt = nonce)
            }
            if (route === target && current()) {
                val response = (result as? ApiResult.Success)?.value
                view.update { it.copy(phase = response?.phase ?: it.phase, code = response?.code ?: it.code, problem = HandoffProblem.StartFailed) }
            }
        }
    }
}
