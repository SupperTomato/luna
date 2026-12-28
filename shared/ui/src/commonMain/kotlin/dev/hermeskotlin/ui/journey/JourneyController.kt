package dev.hermeskotlin.ui.journey

import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.journey.JourneyApi
import dev.hermeskotlin.core.journey.JourneyChange
import dev.hermeskotlin.core.journey.JourneyCommit
import dev.hermeskotlin.core.journey.commit
import dev.hermeskotlin.core.journey.guardedFor
import dev.hermeskotlin.core.journey.JourneyGraph
import dev.hermeskotlin.core.journey.JourneyNode
import dev.hermeskotlin.core.journey.JourneyNodeDetail
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.errorMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.getString

data class JourneyState(
    val graph: JourneyGraph? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

/**
 * `/journey`: what the profile's agent has learned, newest first, read from the gateway on demand; a memory or
 * skill can be rewritten or deleted ([JourneyEdits]), after which the list is read again.
 */
class JourneyController(private val api: JourneyApi, private val scope: CoroutineScope) : JourneyEdits {

    private val _state = MutableStateFlow(JourneyState())
    val state: StateFlow<JourneyState> = _state.asStateFlow()

    override var versionScope: Pair<GatewayUrl, String?>? = null
        private set
    private var loadJob: Job? = null

    private var active: () -> Boolean = { true }
    private var legacy = false

    fun load(gateway: GatewayUrl, profile: String?, isCurrent: (() -> Boolean)? = null) {
        versionScope = gateway to profile // A fresh opening invalidates even same-profile callbacks.
        active = isCurrent ?: { true }
        legacy = isCurrent == null
        refresh(gateway, profile)
    }

    fun close() {
        versionScope = null
        active = { false }
        legacy = false
        loadJob?.cancel()
        _state.value = JourneyState()
    }

    private fun refresh(gateway: GatewayUrl, profile: String?) {
        // A mutation can move every memory id. Never leave an old, actionable list after a failed refresh.
        _state.value = JourneyState(loading = true)
        loadJob?.cancel()
        loadJob = scope.launch {
            val result = if (active()) api.graph(gateway, profile) else null
            if (!isActive) return@launch
            if (result == null || !active()) {
                _state.value = JourneyState(error = getString(Res.string.journey_error))
                return@launch
            }
            when (result) {
                is ApiResult.Success -> _state.value = JourneyState(graph = result.value)
                else -> _state.value = JourneyState(error = result.errorMessage ?: getString(Res.string.journey_error))
            }
        }
    }

    suspend fun detail(node: JourneyNode): JourneyNodeDetail? {
        val owner = versionScope?.takeIf { active() } ?: return null
        val detail = (api.node(owner.first, node.id, owner.second) as? ApiResult.Success)?.value ?: return null
        if (versionScope === owner && (detail.revision != null || detail.anchor != null)) legacy = false
        return detail.takeIf {
            active() && versionScope === owner && it.ok && (it.id == null || it.id == node.id) && (it.kind == null || it.kind == node.kind)
        }
    }

    /** Re-check what was reviewed, then send exactly that revision, never a newly fetched one. */
    override suspend fun commit(
        node: JourneyNode,
        owner: Pair<GatewayUrl, String?>?,
        snapshot: JourneyNodeDetail,
        draft: String?,
    ): JourneyCommit {
        if (owner == null || versionScope !== owner || !active()) return JourneyCommit.Unchecked
        legacy = false
        val target = node.copy(id = snapshot.id ?: return JourneyCommit.Unsupported)
        if (!snapshot.guardedFor(target, owner.second) || !snapshot.guardedFor(node, owner.second, snapshot)) return JourneyCommit.Unsupported
        val result = api.node(owner.first, target.id, owner.second ?: snapshot.writeProfile, snapshot.anchor)
        currentCoroutineContext().ensureActive()
        if (versionScope !== owner || !active()) return JourneyCommit.Unchecked
        val latest = (result as? ApiResult.Success)?.value ?: return when ((result as? ApiResult.Failed)?.status) {
            404, 409, 412 -> JourneyCommit.Conflict(null)
            else -> JourneyCommit.Unchecked
        }
        if (!latest.guardedFor(target, owner.second, snapshot)) return JourneyCommit.Unsupported
        if (draft != null && latest.content?.replace("\r\n", "\n") == draft.replace("\r\n", "\n")) {
            refresh(owner.first, owner.second)
            return JourneyCommit.Done(null, alreadyCurrent = true)
        }
        if (latest.id != snapshot.id || latest.content != snapshot.content || latest.revision != snapshot.revision) {
            return JourneyCommit.Conflict(latest.takeIf { it.revision != snapshot.revision })
        }
        val outcome = api.commit(owner.first, owner.second, target, snapshot, draft)
        currentCoroutineContext().ensureActive()
        if (versionScope !== owner || !active()) return JourneyCommit.Unconfirmed
        if (outcome is JourneyCommit.Done) refresh(owner.first, owner.second)
        return outcome
    }

    // Explicit legacy callers only. The sheet never falls back to these unversioned operations.
    override suspend fun current(node: JourneyNode): String? = detail(node)?.content?.takeIf { it.isNotBlank() }

    override suspend fun save(node: JourneyNode, content: String): JourneyEditOutcome =
        change { gateway, profile -> api.update(gateway, node.id, content, profile) }

    override suspend fun delete(node: JourneyNode): JourneyEditOutcome =
        change { gateway, profile -> api.delete(gateway, node.id, profile) }

    /** Runs [call] for the gateway and profile the list was read from, then reads the list again. */
    private suspend fun change(call: suspend (GatewayUrl, String?) -> ApiResult<JourneyChange>): JourneyEditOutcome {
        if (!legacy || !active()) return JourneyEditOutcome.Failed(getString(Res.string.mem86_update))
        val owner = versionScope ?: return JourneyEditOutcome.Failed(getString(Res.string.journey_error))
        val result = call(owner.first, owner.second)
        if (versionScope !== owner) return JourneyEditOutcome.Failed(getString(Res.string.mem85_unconfirmed))
        return when (result) {
            is ApiResult.Success -> {
                val message = result.value.message?.takeIf { it.isNotBlank() }
                if (!result.value.ok) return JourneyEditOutcome.Failed(message ?: getString(Res.string.mem85_unconfirmed))
                refresh(owner.first, owner.second)
                JourneyEditOutcome.Done(message)
            }
            else -> JourneyEditOutcome.Failed(result.errorMessage?.takeIf { it.isNotBlank() } ?: getString(Res.string.mem85_unconfirmed))
        }
    }
}
