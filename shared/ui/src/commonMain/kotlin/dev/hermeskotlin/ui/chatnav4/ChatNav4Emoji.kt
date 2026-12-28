package dev.hermeskotlin.ui.chatnav4

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chatnav4.ChatEmojiAsk
import dev.hermeskotlin.core.chatnav4.ChatEmojiStore
import dev.hermeskotlin.core.chatnav4.GatewayChatEmojiAsk
import dev.hermeskotlin.core.chatnav4.chatEmojiQualifies
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppSettings
import org.koin.mp.KoinPlatform

/*
 * The chat emoji's two ends in the app (chatnav4, R4-2-15): asking for it once a chat has its first real exchange,
 * and drawing it by the chat's name in the list.
 */

private fun emojiStoreOrNull(): ChatEmojiStore? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<ChatEmojiStore>() }.getOrNull()

private fun connectionOrNull(): GatewayConnection? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<GatewayConnection>() }.getOrNull()

/**
 * The prompt and reply of [messages]' first real exchange: the first prompt that is more than a greeting or a slash
 * command, and the finished reply after it. Null until there is one.
 */
internal fun firstRealExchange(messages: List<ChatMessage>): Pair<String, String>? {
    for ((i, m) in messages.withIndex()) {
        if (m !is ChatMessage.User || m.hidden || !chatEmojiQualifies(m.text)) continue
        val reply = messages.drop(i + 1).takeWhile { it !is ChatMessage.User }
            .filterIsInstance<ChatMessage.Assistant>()
            .firstOrNull { !it.streaming && it.text.isNotBlank() } ?: return null
        return m.text to reply.text
    }
    return null
}

/**
 * Draws [chatId]'s emoji at [size] when the chat emoji is on and one was picked; returns whether it did, so a caller
 * with a face of its own can draw that otherwise.
 */
@Composable
fun ChatEmojiFace(chatId: String, size: Dp): Boolean {
    if (!LocalAppSettings.current.chatNav4.chatEmoji) return false
    val store = remember { emojiStoreOrNull() } ?: return false
    LaunchedEffect(store) { store.load() }
    val all by store.emoji.collectAsState()
    val emoji = all[chatId] ?: return false
    ChatEmojiMark(emoji, size)
    return true
}

/** [emoji] by itself, as large as [size] allows: a picture needs nothing behind it. Said by the chat's name beside it. */
@Composable
internal fun ChatEmojiMark(emoji: String, size: Dp) {
    // Measured by its box, not by the user's text size, which would cut it at the box's edge.
    val style = with(LocalDensity.current) { Theme[typography][body].copy(fontSize = (size * 0.78f).toSp(), lineHeight = size.toSp()) }
    Box(Modifier.size(size).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        Text(emoji, style = style, singleLine = true)
    }
}

/**
 * Asks for the open chat's emoji once its first real exchange is there, while the chat emoji is on: one call per chat,
 * claimed before it goes, so it is never repeated, not even after a failure.
 */
@Composable
internal fun ChatEmojiAsker(host: ChatNav4Host, messages: List<ChatMessage>, ask: ChatEmojiAsk? = null) {
    if (!host.settings.chatEmoji) return
    val chatId = host.openId ?: return
    val exchange = remember(messages) { runCatching { firstRealExchange(messages) }.getOrNull() } ?: return
    val store = remember { emojiStoreOrNull() } ?: return
    LaunchedEffect(chatId, exchange.first) {
        val picker = ask ?: run {
            val connected = connectionOrNull()?.state?.value as? ConnectionState.Connected ?: return@LaunchedEffect
            GatewayChatEmojiAsk(connected.client, host.profile)
        }
        if (!store.claim(chatId)) return@LaunchedEffect
        // A gateway without llm.oneshot, or a model that fails, leaves the chat with its usual face.
        val emoji = runCatching { picker.pick(exchange.first, exchange.second) }.getOrNull() ?: return@LaunchedEffect
        store.set(chatId, emoji)
    }
}
