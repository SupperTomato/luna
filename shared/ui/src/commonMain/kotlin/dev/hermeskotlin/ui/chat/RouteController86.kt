package dev.hermeskotlin.ui.chat

import dev.hermeskotlin.core.auth.SignInGate
import dev.hermeskotlin.core.auth.VerifiedAccounts
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.chat.RouteTurn86
import dev.hermeskotlin.core.chat.SendOutcome
import dev.hermeskotlin.core.chat.activeModelFallback
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.models.ModelCatalog
import dev.hermeskotlin.core.models.ModelOption
import dev.hermeskotlin.core.models.RouteRules86
import dev.hermeskotlin.core.models.RouteTarget86
import dev.hermeskotlin.core.models.routeKey86
import dev.hermeskotlin.core.models.routeKind86
import dev.hermeskotlin.core.models.routeOptions86
import dev.hermeskotlin.core.models.routePrefix86
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.getString

internal data class RouteState86(
    val rules: RouteRules86 = RouteRules86(),
    val options: List<ModelOption> = emptyList(),
    val verified: Boolean = false,
    val checking: Boolean = false,
    val failed: Boolean = false,
) {
    fun find(target: RouteTarget86) = options.firstOrNull { it.provider == target.provider && it.id == target.model }
}

/** One model sheet and one composer. Never resolves an ID through another provider or a cached picker from another socket. */
internal class RouteController86(
    private val connection: GatewayConnection,
    private val accounts: VerifiedAccounts?,
    private val settings: SettingsStore,
    private val scope: CoroutineScope,
    private val current: () -> ChatSession?,
) {
    private class Binding(val chat: ChatSession, val link: ConnectionState.Connected) {
        val gateway = chat.gateway.withoutUserInfo().value
        var id = chat.state.value.storedSessionId
        var account: VerifiedAccounts.Verified? = null
        var key: String? = null
        var manual = false
        var restoring: Job? = null
        var remember: Job? = null
        val mutex = Mutex()
    }

    private var binding: Binding? = null
    private var receipt: Any? = null
    private val _state = MutableStateFlow(RouteState86())
    val state = _state.asStateFlow()
    val projectModel get() = binding?.chat?.hasProjectModel86 == true
    private val saved get() = settings.settings.value?.composer4?.routes86.orEmpty()

    private fun Binding.live(): Boolean = binding === this && current() === chat && connection.state.value === link &&
        (id == null || id == chat.state.value.storedSessionId)

    /** Only an enabled, saved chat checks its account on reopen. A fresh draft never inherits another draft's rules. */
    fun bind(): Boolean {
        val chat = current()
        val connected = connection.state.value as? ConnectionState.Connected
        if (binding?.let { it.chat === chat && it.link === connected && it.live() } == true) return false
        binding?.restoring?.cancel()
        binding?.remember?.cancel()
        binding = null
        receipt = null
        _state.value = RouteState86()
        if (accounts == null || chat == null || connected?.gateway != chat.gateway) return false
        val bound = Binding(chat, connected)
        binding = bound
        val id = bound.id ?: return false
        if (saved.isEmpty()) return false
        val prefix = routePrefix86(bound.gateway, chat.profile, id)
        if (saved.none { (key, rules) -> rules.enabled && key.startsWith(prefix) }) return false
        bound.restoring = scope.launch { verify() }
        return true
    }

    /** A receipt for the existing model.options load. A late or failed load supplies no candidates. */
    fun loading(): Any? {
        _state.value = state.value.copy(options = emptyList())
        receipt = binding?.let { Any() }
        return receipt
    }

    fun loaded(receipt: Any?, catalog: ModelCatalog) {
        val bound = binding ?: return
        if (receipt != null && receipt === this.receipt && bound.live()) _state.value = state.value.copy(options = catalog.routeOptions86())
    }

    fun requestVerification() {
        if (!state.value.checking) scope.launch { verify() }
    }

    suspend fun verify() {
        val bound = binding ?: run { _state.value = RouteState86(failed = true); return }
        bound.mutex.withLock {
            if (!bound.live()) return
            _state.value = state.value.copy(checking = true, failed = false)
            val account = accounts?.verified(bound.chat.gateway)
            if (!bound.live()) return
            SignInGate.holding { epoch ->
                if (!bound.live()) return@holding
                if (account == null || account.epoch != epoch) {
                    _state.value = state.value.copy(checking = false, failed = true, verified = false, rules = RouteRules86())
                    return@holding
                }
                val sameDraft = bound.id == null && bound.account == account
                bound.account = account
                bound.key = bound.id?.let { routeKey86(bound.gateway, bound.chat.profile, it, account.owner) }
                val rules = if (sameDraft) state.value.rules else bound.key?.let(saved::get) ?: RouteRules86()
                _state.value = state.value.copy(checking = false, verified = true, rules = rules)
                if (bound.manual && rules.enabled) update(bound, rules.copy(enabled = false))
            }
        }
    }

    /** Settings apply together, never as half-edited rules. [view] is the precise sheet the user approved. */
    suspend fun save(view: RouteState86, rules: RouteRules86): Boolean = SignInGate.holding { epoch ->
        val bound = binding ?: return@holding false
        if (view !== state.value || !bound.live() || !view.verified || view.checking || bound.account?.epoch != epoch ||
            settings.settings.value == null || (rules.enabled && (rules.targets.isEmpty() || rules.targets.values.any { view.find(it) == null }))
        ) return@holding false
        bound.manual = false
        update(bound, rules)
        true
    }

    /** A manual model pick, including a preset or /model, stays put until routing is explicitly enabled again. */
    suspend fun manual(chat: ChatSession) {
        val bound = binding?.takeIf { it.chat === chat && it.live() } ?: return
        bound.manual = true
        if (state.value.rules.enabled) SignInGate.holding { epoch ->
            if (bound.live() && bound.account?.epoch == epoch) update(bound, state.value.rules.copy(enabled = false))
        }
    }

    private fun update(bound: Binding, rules: RouteRules86) {
        _state.value = state.value.copy(rules = rules)
        val key = bound.key
        if (key != null) {
            settings.update { app ->
                val old = app.composer4.routes86
                val next = if (rules.targets.isEmpty()) old - key else old + (key to rules)
                app.copy(composer4 = app.composer4.copy(routes86 = next))
            }
        } else if (bound.remember == null) {
            // Transfer this draft's settings exactly once, when its own session.create returns the durable id.
            bound.remember = scope.launch {
                val id = bound.chat.state.first { it.storedSessionId != null }.storedSessionId ?: return@launch
                SignInGate.holding { epoch ->
                    val account = bound.account ?: return@holding
                    if (!bound.live() || account.epoch != epoch || id != bound.chat.state.value.storedSessionId) return@holding
                    bound.id = id
                    bound.key = routeKey86(bound.gateway, bound.chat.profile, id, account.owner)
                    update(bound, state.value.rules)
                }
            }
        }
    }

    /** The ordinary submit remains the only prompt path, including all admission, quote and attachment handling. */
    suspend fun submit(
        chat: ChatSession,
        text: String,
        attachments: Boolean,
        ask: (ModelOption, String) -> Unit,
        send: suspend (RouteTurn86?) -> SendOutcome,
    ): SendOutcome {
        val bound = binding?.takeIf { it.chat === chat } ?: return send(null)
        if (bound.restoring == null && !state.value.rules.enabled) return send(null)
        bound.restoring?.join()
        if (!bound.live()) return SendOutcome.NotSent
        val view = state.value
        if (bound.manual || (!view.rules.enabled && !view.failed)) return send(null)
        if (chat.state.value.activeModelFallback != null || chat.hasProjectModel86) return send(null)
        val target = view.rules.targets[routeKind86(text, attachments, chat.state.value.usage)]
        if (view.verified && target == null) return send(null)
        val failed = getString(Res.string.route86_failed)
        val pick = target?.let(view::find)
        val epoch = bound.account?.epoch
        if (epoch == null || !view.verified || pick == null) {
            chat.showModel(null, null, error = failed)
            return SendOutcome.NotSent
        }
        return send(RouteTurn86(chat, bound.link.client, epoch, pick, failed, getString(Res.string.route86_confirm), stillCurrent = {
            bound.live() && !bound.manual && state.value == view && (bound.key == null || bound.key?.let(saved::get) == view.rules)
        }, ask = ask))
    }
}
