package dev.hermeskotlin.core.admin

import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.errorMessage
import io.ktor.client.HttpClient
import io.ktor.util.date.getTimeMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/** One piece of live work a restart would cut off: a chat turn mid-reply, a cron job, a background delegation. */
@Serializable
data class RestartWait5Unit(
    val kind: String = "work",
    val title: String? = null,
    @SerialName("elapsed_s") val elapsedSeconds: Double? = null,
    @SerialName("waiting_for_user") val waitingForUser: Boolean = false,
)

/** `GET /api/hermes/update/active-work` (hermes_cli/web_routers/actions.py): what a restart would interrupt now. */
@Serializable
data class RestartWait5Work(
    @SerialName("active_work") val activeWork: List<RestartWait5Unit> = emptyList(),
    val count: Int? = null,
) {
    val total: Int get() = count ?: activeWork.size
}

/**
 * The reads a restart that waits needs. Stock Hermes's `POST /api/gateway/restart` always interrupts (it is the
 * dashboard's force path), so the wait is ours: the live work count from `active-work` (the same units the gateway's
 * own restart refusal names), falling back to `/api/status`'s `active_agents` on a gateway without that route.
 */
class RestartWait5Api(client: HttpClient) : AdminRest(client) {

    /** How many chats or jobs a restart would cut off now. */
    suspend fun liveCount(url: GatewayUrl, profile: String?): ApiResult<Int> {
        val work: ApiResult<RestartWait5Work> = getJson(url, "api/hermes/update/active-work", null)
        if (work is ApiResult.Success) return ApiResult.Success(work.value.total)
        // An older gateway: the in-flight turn count every gateway's status carries.
        if (work is ApiResult.Failed && (work.status == 404 || work.status == 405)) {
            val status: ApiResult<JsonObject> = getJson(url, "api/status", profile)
            if (status is ApiResult.Success) {
                return ApiResult.Success(status.value["active_agents"]?.let { runCatching { it.jsonPrimitive.intOrNull }.getOrNull() } ?: 0)
            }
            return status.mapFailure()
        }
        return work.mapFailure()
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> ApiResult<*>.mapFailure(): ApiResult<T> = this as ApiResult<T>
}

/** Where a restart that waits for live chats is. One at a time, app-wide. */
sealed interface RestartWait5State {
    /** Nothing waiting and nothing left to report. */
    data object Idle : RestartWait5State

    /** The gateway and profile it is for. */
    sealed interface ForGateway : RestartWait5State {
        val gateway: GatewayUrl
        val profile: String?
    }

    /** Reading the live chat count for the first time. */
    data class Checking(override val gateway: GatewayUrl, override val profile: String?) : ForGateway

    /** [live] chats or jobs still running; the restart goes once they are done, or never after [deadlineAt]. */
    data class Waiting(
        override val gateway: GatewayUrl,
        override val profile: String?,
        val live: Int,
        val startedAt: Long,
        val deadlineAt: Long,
    ) : ForGateway

    /** Asking the gateway to restart. */
    data class Restarting(override val gateway: GatewayUrl, override val profile: String?, val interrupting: Boolean) : ForGateway

    /** The restart started; [start] names the action to follow. */
    data class Started(override val gateway: GatewayUrl, override val profile: String?, val start: AdminActionStart, val interrupting: Boolean) : ForGateway

    /** Chats were still live when the wait ran out: nothing was stopped. */
    data class GaveUp(override val gateway: GatewayUrl, override val profile: String?, val live: Int) : ForGateway

    /** A read or the restart failed: [message] in the gateway's or the network's words. */
    data class Failed(override val gateway: GatewayUrl, override val profile: String?, val message: String, val sessionExpired: Boolean = false) : ForGateway
}

/**
 * A gateway restart that waits for live chats (the Restart button): reads how many chats or jobs are mid-reply every
 * [pollMs], restarts once none are, and gives up after [maxWaitMs] (30 minutes) without stopping anything. [restartNow]
 * interrupts them on purpose (the page asks first, as Restart always did); [cancel] stops waiting and sends nothing.
 * Held app-wide, so the wait goes on after its page closes (a notification says so on Android).
 *
 * Adapted from SmelterLabs/iris (MIT) src-tauri/src/deploy.rs: RestartStage::WaitingForIdle, the 5-second retry and
 * GATEWAY_RESTART_IDLE_WAIT_MAX. Iris retries a restart the gateway refuses; Hermes's dashboard route never refuses,
 * so this one reads the live count first instead.
 */
class GatewayRestartWait5(
    /** How many chats or jobs a restart would cut off now ([RestartWait5Api.liveCount]); null restarts at once. */
    private val liveCount: (suspend (GatewayUrl, String?) -> ApiResult<Int>)?,
    private val restart: suspend (GatewayUrl, String?) -> ApiResult<AdminActionStart>,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val clock: () -> Long = { getTimeMillis() },
    private val pollMs: Long = POLL_MS,
    private val maxWaitMs: Long = MAX_WAIT_MS,
    /** Reads in a row that may fail (a gateway briefly away) before the wait stops. */
    private val maxMisses: Int = MAX_MISSES,
) {
    private val _state = MutableStateFlow<RestartWait5State>(RestartWait5State.Idle)
    val state: StateFlow<RestartWait5State> = _state.asStateFlow()

    private var job: Job? = null

    /** True while waiting or restarting, for any gateway. */
    val busy: Boolean
        get() = when (_state.value) {
            is RestartWait5State.Checking, is RestartWait5State.Waiting, is RestartWait5State.Restarting -> true
            else -> false
        }

    /** Restarts [gateway] once no chat is mid-reply. Ignored while another wait or restart runs. */
    fun restartWhenIdle(gateway: GatewayUrl, profile: String?) {
        if (busy) return
        val reads = liveCount
        _state.value = RestartWait5State.Checking(gateway, profile)
        job = scope.launch {
            if (reads == null) {
                send(gateway, profile, interrupting = false)
                return@launch
            }
            val started = clock()
            val deadline = started + maxWaitMs
            var misses = 0
            while (true) {
                when (val read = reads(gateway, profile)) {
                    is ApiResult.Success -> {
                        misses = 0
                        if (read.value <= 0) {
                            send(gateway, profile, interrupting = false)
                            return@launch
                        }
                        if (clock() >= deadline) {
                            _state.value = RestartWait5State.GaveUp(gateway, profile, read.value)
                            return@launch
                        }
                        _state.value = RestartWait5State.Waiting(gateway, profile, read.value, started, deadline)
                    }
                    is ApiResult.Unavailable -> if (++misses > maxMisses || clock() >= deadline) {
                        _state.value = RestartWait5State.Failed(gateway, profile, read.message)
                        return@launch
                    }
                    else -> {
                        _state.value = RestartWait5State.Failed(gateway, profile, read.errorMessage.orEmpty(), sessionExpired = read == ApiResult.SessionExpired)
                        return@launch
                    }
                }
                delay(pollMs)
            }
        }
    }

    /** Stops waiting for [gateway]'s restart (or any, when null); nothing is sent. */
    fun cancel(gateway: GatewayUrl? = null) {
        val now = _state.value
        if (gateway != null && (now as? RestartWait5State.ForGateway)?.gateway != gateway) return
        if (now is RestartWait5State.Restarting) return
        job?.cancel()
        job = null
        _state.value = RestartWait5State.Idle
    }

    /** Stops any wait and restarts [gateway] now, cutting off its live chats (the caller asked the user first). */
    fun restartNow(gateway: GatewayUrl, profile: String?) {
        if (_state.value is RestartWait5State.Restarting) return
        job?.cancel()
        job = scope.launch { send(gateway, profile, interrupting = true) }
    }

    /** Forgets a finished outcome (started, gave up, failed) once it has been shown. */
    fun clearOutcome() {
        when (_state.value) {
            is RestartWait5State.Started, is RestartWait5State.GaveUp, is RestartWait5State.Failed -> _state.value = RestartWait5State.Idle
            else -> Unit
        }
    }

    private suspend fun send(gateway: GatewayUrl, profile: String?, interrupting: Boolean) {
        _state.value = RestartWait5State.Restarting(gateway, profile, interrupting)
        val result = try {
            restart(gateway, profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ApiResult.Unavailable(e.message ?: e::class.simpleName.orEmpty())
        }
        _state.value = when (result) {
            is ApiResult.Success ->
                if (result.value.ok) RestartWait5State.Started(gateway, profile, result.value, interrupting)
                else RestartWait5State.Failed(gateway, profile, result.value.message ?: result.value.error.orEmpty())
            else -> RestartWait5State.Failed(gateway, profile, result.errorMessage.orEmpty(), sessionExpired = result == ApiResult.SessionExpired)
        }
    }

    companion object {
        const val POLL_MS = 5_000L
        const val MAX_WAIT_MS = 30 * 60_000L
        const val MAX_MISSES = 24
    }
}
