package dev.hermeskotlin.ui.voice

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.approvals3.Approvals3VoiceCommand
import dev.hermeskotlin.core.approvals3.parseApprovals3Voice
import dev.hermeskotlin.core.voice.GoAheadCheck
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.section as sectionStyle
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.approvals3.AskAnswers
import dev.hermeskotlin.ui.approvals3.AskKey
import dev.hermeskotlin.ui.approvals3.AskPane
import dev.hermeskotlin.ui.approvals3.AskTitle
import dev.hermeskotlin.ui.approvals3.AskWord
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** A single pending decision bound to the exact request shown on the card. */
class Spoken4Decision internal constructor(val request: String) {
    internal val result = CompletableDeferred<Boolean>()
    fun answer(allow: Boolean) { result.complete(allow) }
}

internal fun spoken4VoiceDecision(words: String): Boolean? = when (parseApprovals3Voice(words)) {
    Approvals3VoiceCommand.Yes -> true
    Approvals3VoiceCommand.No -> false
    else -> when (words.trim().trimEnd('.', '!', '?').lowercase()) {
        "oui", "sí", "si", "sim", "ja", "igen", "是", "确认" -> true
        "non", "não", "nein", "nem", "不", "取消" -> false
        else -> null
    }
}

internal const val SPOKEN4_CONFIRM_MS = 25_000L

internal suspend fun spoken4ConfirmPrompt(): String = runCatching { getString(Res.string.spoken4_ahead_prompt) }
    .getOrElse { "Send this request? Say yes to send it or no to cancel." }

internal fun MutableStateFlow<VoiceChatState>.spoken4Show(decision: Spoken4Decision?) = update { it.copy(spoken4Decision = decision) }

/**
 * The go-ahead before a spoken request with effects reaches Hermes. It holds the call, so it is asked as everything Hermes
 * asks for is ([AskPane]): the question, the request as it was said with its action picked out, how to answer by voice and
 * that silence sends nothing, then the lit key and, in plain words, the way out. [listening] says that a spoken yes or no is
 * being heard for. [compact] (a short screen, a chat's voice panel) keeps it to the essentials.
 */
@Composable
internal fun Spoken4DecisionCard(decision: Spoken4Decision?, listening: Boolean = false, compact: Boolean = false) {
    decision ?: return
    AskPane(floating = true, foot = { Spoken4Answers(decision) }) {
        AskTitle(stringResource(Res.string.spoken4_ahead_card))
        // Where the panel leaves the chat in view, a long request scrolls where it is.
        Spoken4Said(decision.request, if (compact) Modifier.heightIn(max = 112.dp).verticalScrollWithBar() else Modifier)
        Spoken4Hint(listening, timeout = !compact)
    }
}

@Composable
private fun Spoken4Answers(decision: Spoken4Decision) {
    AskAnswers(words = { AskWord(stringResource(Res.string.spoken4_ahead_cancel), onClick = { decision.answer(false) }) }) {
        AskKey(stringResource(Res.string.spoken4_ahead_send), onClick = { decision.answer(true) })
    }
}

/** The request in the voice of the page, as it was said; what it would do stands out of it where it says so. */
@Composable
private fun Spoken4Said(request: String, modifier: Modifier = Modifier) {
    val lit = Theme[colors][textColor]
    val said = remember(request, lit) {
        val effect = runCatching { GoAheadCheck.effect(request) }.getOrNull()
        val at = effect?.let { request.indexOf(it, ignoreCase = true) } ?: -1
        buildAnnotatedString {
            append(request)
            if (effect != null && at >= 0) addStyle(SpanStyle(color = lit, fontWeight = FontWeight.SemiBold), at, at + effect.length)
        }
    }
    Text(said, style = Theme[typography][sectionStyle], color = Theme[colors][textSecondary], modifier = modifier.fillMaxWidth())
}

/** That a spoken yes or no answers too, or that it is being heard for, and what no answer does ([timeout]). */
@Composable
private fun Spoken4Hint(listening: Boolean, timeout: Boolean) {
    Column {
        Text(
            stringResource(if (listening) Res.string.port4_polish5_ahead_listening else Res.string.port4_polish5_ahead_voice),
            style = Theme[typography][bodySmall],
            color = Theme[colors][if (listening) textColor else textSecondary],
        )
        if (timeout) {
            Text(
                stringResource(Res.string.port4_polish5_ahead_timeout, (SPOKEN4_CONFIRM_MS / 1000).toInt()),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textTertiary],
            )
        }
    }
}
