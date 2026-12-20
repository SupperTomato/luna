package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.storage.KeyValueStore
import dev.hermeskotlin.core.uicards4.CardAnswer5
import dev.hermeskotlin.core.uicards4.CardState5Notes
import dev.hermeskotlin.core.uicards4.CardState5Store
import dev.hermeskotlin.core.uicards4.UiCardNode
import dev.hermeskotlin.core.uicards4.UiCardProgram5
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.channels.Channel
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * Runs a live card's program in a sandbox with no network, file or storage access ([CardRuntime5]): the runtime
 * starts it with the values saved for it in this chat, each input or run button goes to it as an event, and what it
 * answers is drawn once it passes the same checks as any card. The values are kept per chat on this device and told
 * to the agent with the next prompt (CardState5Notes).
 */
internal interface CardRuntime5 {
    /** Loads [card] with [saved] values; the raw answer, or null when none came in time. */
    suspend fun load(card: JsonObject, saved: JsonObject?): String?

    /** The user changed the component at [path] to [value] (null: a run button); the raw answer, or null. */
    suspend fun event(path: String, value: JsonElement?): String?
}

/** The platform's sandbox for live cards; null where there is none (the desktop: such cards draw as written). */
@Composable
internal expect fun rememberCardRuntime5(): CardRuntime5?

/** Tests and snapshots put their own runtime here; null uses the platform's. */
internal val LocalCardRuntime5 = staticCompositionLocalOf<CardRuntime5?> { null }

/** What a live card's inputs tell its program: the component's path and its new value (null for a run button). */
internal val LocalUiCardInput5 = staticCompositionLocalOf<((String, JsonElement?) -> Unit)?> { null }

@Composable
internal fun UiProgramCard5(source: UiCardNode, program: UiCardProgram5, modifier: Modifier = Modifier) {
    val runtime = LocalCardRuntime5.current ?: rememberCardRuntime5()
    if (runtime == null) {
        // No sandbox here: drawn as written, its starting values; nothing runs.
        UiFenceCard(source, modifier)
        return
    }
    val sessionId = LocalReplyCardsHost.current?.sessionId
    val store = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<KeyValueStore>() }.getOrNull()?.let(::CardState5Store) }
    var drawn by remember(program.key) { mutableStateOf(source) }
    var stopped by remember(program.key) { mutableStateOf(false) }
    val events = remember(program.key) { Channel<Pair<String, JsonElement?>>(Channel.UNLIMITED) }

    suspend fun take(answer: CardAnswer5?) {
        if (answer == null || answer.timedOut) {
            stopped = true
            return
        }
        answer.card?.let { drawn = it }
        val state = answer.state ?: return
        if (sessionId != null) {
            runCatching { store?.save(sessionId, program.key, state) }
            CardState5Notes.changed(sessionId, program.key, UiCardProgram5.changes(program.title, program.start, state))
        }
    }

    LaunchedEffect(program.key, runtime, sessionId) {
        val saved = sessionId?.let { id -> runCatching { store?.saved(id, program.key) }.getOrNull() }
        var loaded = runtime.load(program.card, saved).let { UiCardProgram5.answer(it) }.also { take(it) }?.timedOut == false
        while (true) {
            var next = events.receive()
            // A drag sends many: only the latest of a run on one component goes.
            while (true) {
                val more = events.tryReceive().getOrNull() ?: break
                if (more.first != next.first) {
                    if (loaded) loaded = handle(runtime, next) { take(it) }
                }
                next = more
            }
            if (!loaded) {
                // A stopped worker starts again from the last values kept.
                val again = sessionId?.let { id -> runCatching { store?.saved(id, program.key) }.getOrNull() }
                val reloaded = UiCardProgram5.answer(runtime.load(program.card, again))
                loaded = reloaded?.timedOut == false
                if (!loaded) continue
                take(reloaded)
            }
            loaded = handle(runtime, next) { take(it) }
            if (loaded) stopped = false
        }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ReplyCardGap)) {
        CompositionLocalProvider(LocalUiCardInput5 provides { path, value -> events.trySend(path to value) }) {
            UiFenceCard(drawn, stableKey = program.key.hashCode())
        }
        if (stopped) {
            Text(stringResource(Res.string.chat5_card_stopped), style = Theme[typography][caption], color = Theme[colors][textMuted])
        }
    }
}

/** Sends one event; false when the runtime gave no answer in time (its worker was stopped). */
private suspend fun handle(runtime: CardRuntime5, event: Pair<String, JsonElement?>, take: suspend (CardAnswer5?) -> Unit): Boolean {
    val answer = UiCardProgram5.answer(runtime.event(event.first, event.second))
    take(answer)
    return answer != null && !answer.timedOut
}
