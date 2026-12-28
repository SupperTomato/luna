package dev.hermeskotlin.ui.replycards

import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.ui.LocalAppSettings

/**
 * What reply-cards adds under a reply, called once from AssistantReply: its video links as cards, then on the newest reply
 * the answers it offers, right under the question they answer. What the work left behind follows as quiet rows, the files
 * the turn changed and its task flow, and last the chat's pull request.
 */
@Composable
internal fun ReplyCardsUnderReply(message: ChatMessage.Assistant, text: String, last: Boolean) {
    VideoCards(message, text)
    ReplyChoicesRow(message, last)
    FilesChangedCard(message)
    // The newest task step by step, when it ran two or more tools.
    if (LocalAppSettings.current.replyCards.taskFlow) TaskFlowButton(message, last)
    // The chat's pull request, under its newest reply only.
    PullRequestCard(last && !message.streaming)
}
