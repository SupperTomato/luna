package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.TextInput
import com.composeunstyled.UnstyledTextField
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.commitComposingOnEnter
import dev.hermeskotlin.designsystem.components.highlightColor
import dev.hermeskotlin.designsystem.components.sidewaysScroll
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The comments waiting for the next send, numbered like their order in the message, each with its note.
 * [focusComment] is one just added, whose note takes the focus so it can be typed straight away.
 *
 * One has the composer's whole width. More stand side by side as a page's columns do and scroll sideways, the next one
 * showing at the edge, so the composer is no taller for them.
 */
@Composable
internal fun CommentTray(comments: List<PendingComment>, focusComment: Long?, onFocused: () -> Unit, onRemove: (Long) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // A desktop's composer is wide: room for more of the quote.
        val each = if (comments.size == 1) maxWidth else minOf(maxWidth * 0.84f, if (isDesktop) 320.dp else 260.dp)
        Row(Modifier.fillMaxWidth().sidewaysScroll()) {
            comments.forEachIndexed { index, comment ->
                key(comment.id) {
                    PendingCommentNote(index + 1, comment, each, focus = comment.id == focusComment, onFocused = onFocused, onRemove = { onRemove(comment.id) })
                }
            }
        }
    }
}

/** One comment not sent yet: its number in the margin, the words it is about in the serif, and the note to type under them. */
@Composable
private fun PendingCommentNote(number: Int, comment: PendingComment, width: Dp, focus: Boolean, onFocused: () -> Unit, onRemove: () -> Unit) {
    val requester = remember { FocusRequester() }
    LaunchedEffect(focus) {
        if (focus) {
            requester.requestFocus()
            onFocused()
        }
    }
    // Level with the middle of the key that takes it out again, whatever the text size.
    val top = ((MinTouchTarget - noteStyle.lineHeightDp()) / 2).coerceAtLeast(0.dp)
    Row(Modifier.width(width).padding(start = 12.dp)) {
        Number(number, Modifier.padding(top = top))
        Column(Modifier.weight(1f).padding(top = top)) {
            Text(quoteLine(comment), style = noteStyle, color = Theme[colors][textSecondary], maxLines = 1, overflow = TextOverflow.Ellipsis)
            UnstyledTextField(
                state = comment.note,
                textStyle = Theme[typography][body],
                textColor = Theme[colors][textColor],
                cursorBrush = SolidColor(Theme[colors][accent]),
                selectionColors = LocalTextSelectionColors.current,
                lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).focusRequester(requester).commitComposingOnEnter(comment.note),
            ) {
                TextInput(
                    placeholder = {
                        // Short enough for a note's one line: a longer one wrapped and was cut off.
                        Text(stringResource(Res.string.chat_comment_note_placeholder), maxLines = 1, overflow = TextOverflow.Ellipsis, style = Theme[typography][body], color = Theme[colors][textTertiary])
                    },
                )
            }
        }
        IconButton(Glyphs.X, contentDescription = stringResource(Res.string.chat_comment_remove, number), onClick = onRemove, tint = Theme[colors][textTertiary], iconSize = 18.dp)
    }
}

/**
 * The selected words, then where the comment points: "“retry with backoff”, item 2". Anything but the
 * newest reply also says what it's in, since that isn't the obvious place.
 */
private fun quoteLine(comment: PendingComment): String {
    val quote = comment.quote.replace(Regex("""\s+"""), " ").trim()
    val source = comment.source.label.takeUnless { it == LAST_REPLY }
    // The quote first: in a narrow column, a long source would otherwise push it out of sight.
    return listOfNotNull("“$quote”", source, comment.where).joinToString(", ")
}

/** What a comment is about, in the serif a page speaks in, a step under the name of one of its parts. */
private val noteStyle: TextStyle
    @Composable
    get() = Theme[typography][section].copy(fontSize = 17.sp, lineHeight = 23.sp)

/** The order of a comment, a figure in the margin as a book numbers its notes. */
@Composable
private fun Number(number: Int, modifier: Modifier = Modifier) {
    Text("$number", modifier.widthIn(min = 22.dp).padding(end = 8.dp), style = noteStyle, color = Theme[colors][accentText])
}

/** A sent prompt that carried comments: what was typed around them in [textColor], and each as a note of its own. */
@Composable
internal fun SentReviewContent(review: SentReview, textColor: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (review.before.isNotBlank()) Text(review.before, style = Theme[typography][body], color = textColor)
        review.comments.forEachIndexed { index, comment -> SentCommentNote(index + 1, comment, textColor) }
        if (review.after.isNotBlank()) Text(review.after, style = Theme[typography][body], color = textColor)
    }
}

/** A comment as it went out: its number in the margin, the passage it is about with its words marked, then the note. */
@Composable
private fun SentCommentNote(number: Int, comment: SentComment, textColor: Color) {
    val marker = highlightColor()
    Row {
        Number(number)
        Column(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                remember(comment.quote, marker) { marked(comment.quote, SpanStyle(background = marker)) },
                style = noteStyle,
                color = textColor,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(comment.on.replaceFirstChar { it.uppercaseChar() }, comment.where).joinToString(", "),
                style = Theme[typography][caption],
                color = Theme[colors][textTertiary],
            )
            if (comment.note.isNotBlank()) MarkdownText(comment.note)
        }
    }
}

/** [quote] without its «», the part between them in [style]. */
internal fun marked(quote: String, style: SpanStyle): AnnotatedString = buildAnnotatedString {
    val open = quote.indexOf('«')
    val close = quote.lastIndexOf('»')
    if (open < 0 || close < open) {
        append(quote)
        return@buildAnnotatedString
    }
    append(quote.substring(0, open))
    withStyle(style) { append(quote.substring(open + 1, close)) }
    append(quote.substring(close + 1))
}
