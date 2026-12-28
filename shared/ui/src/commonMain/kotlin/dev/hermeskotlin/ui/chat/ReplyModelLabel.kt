package dev.hermeskotlin.ui.chat

import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.models.displayModelName
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The model that wrote a reply watched live, as the gateway named it when the turn ended (`usage.model`), for the reply's
 * facts ([ReplyFacts]); said to be a fallback when one wrote it instead of the chat's own. Replies read back from the
 * transcript carry no model, so there is none rather than a guess.
 */
@Composable
internal fun replyModelWords(message: ChatMessage.Assistant): String? {
    val model = message.answeredBy?.takeIf { !message.streaming && it.isNotBlank() } ?: return null
    // A fallback is worth its exact name: it isn't the one the user picked.
    return if (message.answeredByFallback) stringResource(Res.string.models_usage_reply_fallback, model) else displayModelName(model)
}
