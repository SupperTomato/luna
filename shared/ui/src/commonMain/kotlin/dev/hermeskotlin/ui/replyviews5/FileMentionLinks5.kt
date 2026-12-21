package dev.hermeskotlin.ui.replyviews5

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.replyviews5.FileMentions5
import dev.hermeskotlin.ui.LocalAppSettings

/**
 * The files a finished reply's own calls read or changed, for linking the names it writes plainly (FileMentions5); none
 * while it streams, or with Settings › Chats › Replies' tool views off.
 */
@Composable
internal fun rememberFileMentionPaths5(message: ChatMessage.Assistant): List<String> {
    val on = LocalAppSettings.current.replyViews5.toolViews
    return remember(on, message.streaming, message.tools) {
        if (!on || message.streaming) emptyList() else runCatching { FileMentions5.paths(message.tools) }.getOrDefault(emptyList())
    }
}

/** [markdown] with the names of [paths] linked; as written when there are none or anything goes wrong. */
internal fun linkFileMentions5(markdown: String, paths: List<String>): String =
    if (paths.isEmpty()) markdown else FileMentions5.link(markdown, paths)
