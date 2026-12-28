package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.models.ComparisonIssue
import dev.hermeskotlin.core.models.ComparisonTurns
import dev.hermeskotlin.core.models.HiddenTurnResult
import dev.hermeskotlin.core.models.ModelCatalog
import dev.hermeskotlin.core.models.ModelOption
import dev.hermeskotlin.core.models.ModelsApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Held by the chat view model across rotation. Nothing is saved or started again after process death. */
internal class LiveComparisons(
    private val connection: GatewayConnection,
    private val models: ModelsApi,
    private val scope: CoroutineScope,
    private val host: ChatHost? = null,
    private val current: () -> ChatSession?,
) {
    var panel by mutableStateOf<LiveComparison?>(null)
        private set

    fun open(chat: ChatSession, text: String) {
        val link = connection.state.value as? ConnectionState.Connected ?: return
        if (chat !== current() || link.gateway != chat.gateway || chat.state.value.savedCopyAt != null) return
        if (panel?.active() == true) return
        close()
        val child = CoroutineScope(scope.coroutineContext + SupervisorJob(scope.coroutineContext[Job]))
        val stored = chat.state.value.storedSessionId
        val next = LiveComparison(chat, link, text, models, child, host) {
            val state = chat.state.value
            chat === current() && link === connection.state.value && stored == state.storedSessionId && state.savedCopyAt == null
        }
        panel = next
        child.launch {
            combine(connection.state, chat.state) { _, _ -> next.active() }.first { !it }
            if (panel === next) close()
        }
        if (host != null) child.launch {
            combine(host.session, host.ownerVersion) { _, _ -> next.active() }.first { !it }
            if (panel === next) close()
        }
        next.refresh()
    }

    fun close() {
        val old = panel ?: return
        panel = null
        old.dispose()
    }
}

internal enum class ComparisonPhase { Running, Complete, Failed, Stopped, TimedOut, Unverified, Blocked, TooLarge }

internal data class ComparisonAnswer(
    val requested: ModelOption,
    val phase: ComparisonPhase = ComparisonPhase.Running,
    val text: String = "",
    val model: String? = null,
    val provider: String? = null,
    val errorCode: String? = null,
) {
    val canRetry get() = phase != ComparisonPhase.Running && phase != ComparisonPhase.Complete
}

/** An immutable, single-use consent. A retry contains just one route and the original reviewed text. */
internal class ComparisonApproval(val text: String, val routes: List<ModelOption>, val retry: Int?)

/** Only [approve] can start turns. Answers are inert text, never input to the chat, its commands or its tools. */
internal class LiveComparison(
    val chat: ChatSession,
    val link: ConnectionState.Connected,
    initialText: String,
    private val models: ModelsApi,
    private val scope: CoroutineScope,
    host: ChatHost?,
    private val current: () -> Boolean,
) {
    private val turns = ComparisonTurns(chat, link, host, ::active)
    private val jobs = arrayOfNulls<Job>(2)
    val question = TextFieldState(initialText)
    var catalog by mutableStateOf<ModelCatalog?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var picks by mutableStateOf(listOf<ModelOption?>(null, null))
        private set
    var pending by mutableStateOf<ComparisonApproval?>(null)
        private set
    var answers by mutableStateOf(emptyList<ComparisonAnswer>())
        private set
    var picking by mutableStateOf<Int?>(null)
    private var approvedText = ""

    fun active() = scope.isActive && current()
    fun dispose() = scope.cancel()

    fun refresh() {
        if (!active() || loading || pending != null || answers.isNotEmpty()) return
        loading = true
        scope.launch {
            if (!active()) return@launch
            val available = try {
                models.options(chat.state.value.runtimeSessionId, chat.profile).usable()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (active()) {
                catalog = available?.takeIf { it.providers.isNotEmpty() }?.copy(currentModel = null, currentProvider = null)
                picks = listOf(null, null)
                loading = false
            }
        }
    }

    fun select(index: Int, option: ModelOption) {
        if (!active() || loading || index !in picks.indices || pending != null || answers.isNotEmpty()) return
        picking = null
        val choice = catalog?.find(option.provider, option.id)?.takeIf {
            it.provider == option.provider && it.id.validIdentifier() && it.provider.validIdentifier()
        }
        picks = picks.toMutableList().also { it[index] = choice }
    }

    val ready: Boolean get() = !loading && picks.all { it != null } && picks[0] != picks[1] &&
        question.text.isNotBlank() && question.text.length <= ComparisonTurns.MAX_QUESTION

    fun review(retry: Int? = null) {
        if (!active() || pending != null || picking != null) return
        if (retry == null) {
            if (!ready || answers.isNotEmpty()) return
            pending = ComparisonApproval(question.text.toString(), picks.filterNotNull(), null)
        } else {
            val answer = answers.getOrNull(retry)?.takeIf { it.canRetry } ?: return
            pending = ComparisonApproval(approvedText, listOf(answer.requested), retry)
        }
    }

    fun back() { pending = null }

    fun approve(approval: ComparisonApproval) {
        if (approval !== pending || !active()) return
        pending = null
        val retry = approval.retry
        if (retry == null) {
            if (question.text.toString() != approval.text || answers.isNotEmpty()) return
            approvedText = approval.text
            answers = approval.routes.map { ComparisonAnswer(it) }
            answers.indices.forEach(::launchSide)
        } else {
            if (!answers[retry].canRetry) return
            update(retry, ComparisonAnswer(approval.routes.single()))
            launchSide(retry)
        }
    }

    fun cancel(index: Int) {
        val answer = answers.getOrNull(index)?.takeIf { it.phase == ComparisonPhase.Running } ?: return
        jobs[index]?.cancel()
        update(index, answer.copy(phase = ComparisonPhase.Stopped))
    }

    private fun update(index: Int, answer: ComparisonAnswer) {
        answers = answers.toMutableList().also { it[index] = answer }
    }

    private fun launchSide(index: Int) {
        val initial = answers[index]
        jobs[index] = scope.launch {
            val result = try {
                turns.ask(initial.requested, approvedText) { text ->
                    if (isActive && active()) update(index, initial.copy(text = text))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                HiddenTurnResult(status = "error")
            }
            if (!isActive || !active()) return@launch
            update(index, initial.copy(
                phase = result.phase(), text = result.text.ifEmpty { answers[index].text },
                model = result.model?.takeIf { it.validIdentifier() }, provider = result.provider?.takeIf { it.validIdentifier() },
                errorCode = result.errorCode,
            ))
        }
    }
}

private fun String.validIdentifier() = isNotBlank() && length <= 256 && trim() == this && none {
    it.isISOControl() || it.category == CharCategory.FORMAT
}

private fun HiddenTurnResult.phase() = when {
    comparisonIssue == ComparisonIssue.Unverified -> ComparisonPhase.Unverified
    comparisonIssue == ComparisonIssue.Blocked -> ComparisonPhase.Blocked
    comparisonIssue == ComparisonIssue.TooLarge -> ComparisonPhase.TooLarge
    timedOut -> ComparisonPhase.TimedOut
    status == "interrupted" -> ComparisonPhase.Stopped
    dropped || error != null || status != "complete" || text.isBlank() -> ComparisonPhase.Failed
    else -> ComparisonPhase.Complete
}
