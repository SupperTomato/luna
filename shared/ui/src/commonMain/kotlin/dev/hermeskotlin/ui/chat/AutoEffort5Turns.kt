package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.AutoEffort5
import dev.hermeskotlin.core.chat.AutoEffort5Level
import dev.hermeskotlin.core.chat.AutoEffort5Pick
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.chat.SendOutcome
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.stringResource

/**
 * What the automatic effort did for one turn: [pick], the effort it [set] (null: left as it was), the chat's [own],
 * and the newest prompt before the send ([lastPrompt]), to find the one this send added.
 */
internal data class AutoEffort5Applied(val pick: AutoEffort5Pick, val set: String?, val own: String?, val lastPrompt: String?)

/** A turn's pick, kept for its chip; [text] tells it from another chat's prompt that has the same local key. */
internal data class AutoEffort5Shown(val text: String, val pick: AutoEffort5Pick, val effort: String?)

/**
 * The automatic reasoning effort per turn (Settings › Chats & models, off by default): before a prompt that starts a
 * turn (none running, so a change can't reach a running turn: Hermes's `config.set reasoning` sets the session's
 * effort at once, for its next turn), the chat's effort is set for it from [AutoEffort5]'s rules; once that turn has
 * ended, the chat's own effort is put back, unless something else changed it meanwhile (the user's pick stands). A
 * chip under the prompt says what was picked; a tap on it picks the level for the next message (an explicit choice
 * always wins).
 */
internal object AutoEffort5Turns {
    val shown = MutableStateFlow(emptyMap<String, AutoEffort5Shown>())

    /** The level the user tapped for the next message, with the prompt whose chip took the tap (key, text). */
    val next = MutableStateFlow<Triple<String, String, AutoEffort5Level>?>(null)

    private val lock = Mutex()

    /** The chat whose effort was changed for a turn, its own effort to put back, and the effort set. */
    private var restore: Triple<ChatSession, String, String>? = null

    suspend fun before(chat: ChatSession, settings: AppSettings?, startsTurn: Boolean, text: String, spoken: Boolean): AutoEffort5Applied? = lock.withLock {
        if (settings?.chat5?.autoEffort != true || !startsTurn || chat.state.value.running) return@withLock null
        val messages = chat.state.value.messages
        val lastPrompt = messages.lastOrNull { it is ChatMessage.User }?.key
        val chosen = next.value?.takeIf { (key, said, _) -> messages.any { it.key == key && (it as? ChatMessage.User)?.text == said } }
            ?.third
        next.value = null
        val now = chat.state.value.reasoningEffort
        // A pick not yet put back stands for the chat's own effort only while it is still what was set.
        val own = restore?.takeIf { it.first === chat && it.third == now }?.second ?: now
        val pick = AutoEffort5.pick(text, spoken, chosen)
        val set = AutoEffort5.effortFor(pick.level, own)
        if (set == null || own == null) return@withLock AutoEffort5Applied(pick, null, own, lastPrompt)
        if (set == now) return@withLock AutoEffort5Applied(pick, set, own, lastPrompt)
        try {
            chat.setReasoningEffort(set)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@withLock AutoEffort5Applied(pick, null, own, lastPrompt)
        }
        if (chat.state.value.reasoningEffort != set) return@withLock AutoEffort5Applied(pick, null, own, lastPrompt)
        restore = Triple(chat, own, set)
        AutoEffort5Applied(pick, set, own, lastPrompt)
    }

    /** After the send: the chip, and the chat's own effort put back once the turn is over (or at once if it didn't go). */
    fun after(chat: ChatSession, applied: AutoEffort5Applied?, outcome: SendOutcome, scope: CoroutineScope) {
        applied ?: return
        if (outcome != SendOutcome.NotSent) {
            val prompt = chat.state.value.messages.lastOrNull { it is ChatMessage.User && !it.hidden } as? ChatMessage.User
            if (prompt != null && prompt.key != applied.lastPrompt) {
                shown.update { all -> (all + (prompt.key to AutoEffort5Shown(prompt.text, applied.pick, applied.set))).entries.toList().takeLast(200).associate { it.toPair() } }
            }
        }
        val set = applied.set ?: return
        val own = applied.own ?: return
        if (set == own) return
        scope.launch {
            if (outcome != SendOutcome.NotSent) {
                // Its turn starts, then ends; a turn that never shows as started gives up after a while.
                withTimeoutOrNull(60_000) { chat.state.first { it.running } }
                chat.state.first { !it.running }
            }
            lock.withLock {
                // Something else changed it since (the user's pick, a later turn's): that stands.
                if (chat.state.value.reasoningEffort == set && restore?.let { it.first === chat && it.third == set } != false) {
                    runCatching { chat.setReasoningEffort(own) }
                }
                if (restore?.let { it.first === chat && it.third == set } == true) restore = null
            }
        }
    }
}

/**
 * Under a prompt the automatic effort handled, on its text margin: a small moon as full as the thinking it picked, and the
 * level in words. A tap picks the level for the next message.
 */
@Composable
internal fun AutoEffort5Chip(message: ChatMessage) {
    if (message !is ChatMessage.User || !LocalAppSettings.current.chat5.autoEffort) return
    val all by AutoEffort5Turns.shown.collectAsState()
    val turn = all[message.key]?.takeIf { it.text == message.text } ?: return
    val nextPick by AutoEffort5Turns.next.collectAsState()
    val mine = nextPick?.takeIf { it.first == message.key && it.second == message.text }?.third
    val level = stringResource(levelWord(turn.pick.level))
    val label = if (mine != null) stringResource(Res.string.moon_sheets_effort_next, level, stringResource(levelWord(mine)))
    else stringResource(Res.string.chat5_effort_chip, level)
    Row(
        Modifier
            // What lights up under the finger reaches a little past the words, which stay on the prompt's margin.
            .offset(x = -TAP_EDGE)
            .clip(RoundedCornerShape(Theme[radii][radiusSmall]))
            .handCursor()
            .clickable(onClickLabel = stringResource(Res.string.chat5_effort_change), role = Role.Button) {
                val after = when (mine ?: turn.pick.level) {
                    AutoEffort5Level.Light -> AutoEffort5Level.Normal
                    AutoEffort5Level.Normal -> AutoEffort5Level.Deep
                    AutoEffort5Level.Deep -> AutoEffort5Level.Light
                }
                AutoEffort5Turns.next.value = Triple(message.key, message.text, after)
            }
            .semantics { contentDescription = label }
            .heightIn(min = MinTouchTarget)
            .padding(horizontal = TAP_EDGE),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PhaseMark(levelLight(turn.pick.level), tone = PhaseTone.Quiet)
        Text(label, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
    }
}

private val TAP_EDGE = 10.dp

/** How much of a level's moon is lit. */
private fun levelLight(level: AutoEffort5Level): Float = when (level) {
    AutoEffort5Level.Light -> 0.25f
    AutoEffort5Level.Normal -> 0.5f
    AutoEffort5Level.Deep -> 1f
}

private fun levelWord(level: AutoEffort5Level) = when (level) {
    AutoEffort5Level.Light -> Res.string.chat5_effort_light
    AutoEffort5Level.Normal -> Res.string.chat5_effort_normal
    AutoEffort5Level.Deep -> Res.string.chat5_effort_deep
}
