package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.TimelineWindow
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.LocalCodeBlockAction
import dev.hermeskotlin.designsystem.components.LocalFileLinks
import dev.hermeskotlin.designsystem.components.LocalMarkdownPictures
import dev.hermeskotlin.designsystem.components.LocalReplyFenceRenderers
import dev.hermeskotlin.designsystem.components.LocalReplyLinkRouter
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** The first row is the selected prompt. This list has no tail follower, read receipts or live chat actions. */
@Composable
internal fun TimelineHistory(page: TimelineWindow, modifier: Modifier) = key(page.anchorKey) {
    val settings = LocalAppSettings.current
    val messages = remember(page, settings.showReasoning, settings.showToolActivity, settings.showRoutines) {
        // A specifically selected delivery stays visible; apply normal chat filters to the rest.
        page.messages.take(1) + page.messages.drop(1).withoutBlankReplies(settings.showReasoning, settings.showToolActivity)
            .withVisibleRoutines(settings.showRoutines)
    }
    // Neither load media nor offer to run code, open the live chat's files or render interactive plug-ins here.
    CompositionLocalProvider(
        LocalMarkdownPictures provides null,
        LocalFileLinks provides null,
        LocalCodeBlockAction provides null,
        LocalReplyFenceRenderers provides emptyList(),
        LocalReplyLinkRouter provides null,
    ) {
        FadingColumn(modifier, contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            itemsIndexed(messages, key = { _, row -> row.key }) { index, row ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DaySeparator5(messages, index)
                    when (row) {
                        is ChatMessage.User -> {
                            val shape = userBubbleShape()
                            val anchor = if (row.key == page.anchorKey) Modifier.border(2.dp, Theme[colors][accent], shape) else Modifier
                            Column(Modifier.align(Alignment.End).fillMaxWidth(0.9f).then(anchor)
                                .background(Theme[colors][surface2], shape).padding(14.dp)) {
                                SelectionContainer {
                                    Column {
                                        if (row.text.isNotBlank()) Text(row.text)
                                        row.attachments.forEach { Text(it.name, style = Theme[typography][bodySmall]) }
                                    }
                                }
                            }
                            MessageTimeLabel(row.timestamp, Modifier.align(Alignment.End))
                        }
                        is ChatMessage.Assistant -> {
                            ReplyHeader(row.timestamp)
                            if (settings.showReasoning && row.reasoning.isNotBlank()) Reasoning(row.reasoning, false, row.key)
                            if (settings.showToolActivity && row.tools.isNotEmpty()) {
                                Text(toolRunTitle(row.tools), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                            }
                            val text = remember(row) { row.transcriptText() }
                            if (text.isNotBlank()) SelectionContainer { MarkdownText(text) }
                            row.error?.let { Text(it) }
                            row.warning?.let { Text(it) }
                        }
                        is ChatMessage.Event -> if (row.key == page.anchorKey) {
                            Box(Modifier.fillMaxWidth().border(2.dp, Theme[colors][accent], userBubbleShape()).padding(14.dp)) {
                                TranscriptEventRow(row.event)
                            }
                        } else TranscriptEventRow(row.event)
                        is ChatMessage.Notice -> Text(row.text, color = Theme[colors][textSecondary])
                        is ChatMessage.Command -> Unit // Never part of stored history.
                    }
                }
            }
            if (page.hasNewer) item {
                Text(stringResource(Res.string.timeline85_newer), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            }
        }
    }
}
