package dev.hermeskotlin.ui.chatfinish5

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.hermeskotlin.designsystem.icons.BellDot
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.ui.chatextras4.ChatExtras4Chat
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jetbrains.compose.resources.stringResource

/**
 * A For me notification's tap (androidApp chatfinish5/ChatFinish5Android.kt): the app opens the chat it names, and
 * that chat, once open, opens its For me list. Asked here before the chat opens, taken by the chat whose stored id
 * it names.
 */
object ChatFinish5ForMeOpen {
    private val pending = MutableStateFlow<String?>(null)

    /** The stored chat whose For me list a notification asked for; null when none is waiting. */
    val asked: StateFlow<String?> = pending.asStateFlow()

    fun request(storedSessionId: String) {
        pending.value = storedSessionId
    }

    /** True once, for the chat [storedSessionId] the ask names; the ask is used up. */
    fun take(storedSessionId: String?): Boolean {
        if (storedSessionId == null || pending.value != storedSessionId) return false
        pending.value = null
        return true
    }

    internal fun clear() {
        pending.value = null
    }
}

/** The open chat opens its For me list when a notification asked for it. */
@Composable
internal fun ChatFinish5ForMeOpenHost(chat: ChatExtras4Chat) {
    val asked by ChatFinish5ForMeOpen.asked.collectAsStateWithLifecycle()
    LaunchedEffect(asked, chat.storedSessionId) {
        if (ChatFinish5ForMeOpen.take(chat.storedSessionId)) chat.forMeOpen = true
    }
}

/** Settings › Chats › Replies › For me: whether open steps count on Luna's icon (off by default). */
@Composable
fun ChatFinish5ForMeRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    dev.hermeskotlin.ui.settings.SwitchRow(
        title = stringResource(Res.string.cf5_forme_badge),
        detail = stringResource(Res.string.cf5_forme_badge_detail),
        checked = settings.forMeBadge,
        onCheckedChange = { on -> onUpdate { it.copy(forMeBadge = on) } },
        icon = Glyphs.BellDot,
    )
}
