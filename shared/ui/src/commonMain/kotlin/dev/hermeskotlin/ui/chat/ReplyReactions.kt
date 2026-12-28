package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.BadgeAlert
import dev.hermeskotlin.designsystem.icons.CircleHelp
import dev.hermeskotlin.designsystem.icons.Heart
import dev.hermeskotlin.designsystem.icons.Laugh
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.SearchCheck
import dev.hermeskotlin.designsystem.icons.StepForward
import dev.hermeskotlin.designsystem.icons.ThumbsDown
import dev.hermeskotlin.designsystem.icons.ThumbsUp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ReplyReaction
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.chat_agent_reaction
import dev.hermeskotlin.ui.resources.chat_react_acknowledge
import dev.hermeskotlin.ui.resources.chat_react_continue
import dev.hermeskotlin.ui.resources.chat_react_explain
import dev.hermeskotlin.ui.resources.chat_react_verify
import org.jetbrains.compose.resources.stringResource

/** What a reaction is called, spoken and in its tooltip. */
@Composable
internal fun ReplyReaction.label(): String = stringResource(
    when (this) {
        ReplyReaction.Acknowledge -> Res.string.chat_react_acknowledge
        ReplyReaction.Continue -> Res.string.chat_react_continue
        ReplyReaction.Verify -> Res.string.chat_react_verify
        ReplyReaction.Explain -> Res.string.chat_react_explain
    },
)

/** The line icon one of the four shows as, in the More menu and beside Copy once chosen. */
internal val ReplyReaction.icon: ImageVector
    get() = when (this) {
        ReplyReaction.Acknowledge -> Glyphs.ThumbsUp
        ReplyReaction.Continue -> Glyphs.StepForward
        ReplyReaction.Verify -> Glyphs.SearchCheck
        ReplyReaction.Explain -> Glyphs.CircleHelp
    }

/**
 * The line icon a reaction shows as, in the style of the reply's other icons. The gateway stores the emoji, so
 * other clients see the same reaction; Desktop's own set gets icons too. Null: shown as the emoji itself.
 */
internal fun reactionIcon(emoji: String): ImageVector? = ReplyReaction.entries.firstOrNull { it.emoji == emoji }?.icon ?: when (emoji) {
    "❤️", "❤" -> Glyphs.Heart
    "👎" -> Glyphs.ThumbsDown
    "😂" -> Glyphs.Laugh
    "‼️", "‼" -> Glyphs.BadgeAlert
    else -> null
}

/**
 * The reaction the user chose, after the reply's keys and as big as they are: its icon in the marks' ink, read out by its
 * name. One set on another client from outside these four shows as its icon, or as its emoji when there's none to match it.
 */
@Composable
internal fun ReplyReactionBadge(emoji: String, glyph: Dp, modifier: Modifier = Modifier) {
    val spoken = ReplyReaction.entries.firstOrNull { it.emoji == emoji }?.label() ?: emoji
    Box(
        modifier.semantics(mergeDescendants = true) {
            contentDescription = spoken
            selected = true
        },
        contentAlignment = Alignment.Center,
    ) { ReactionGlyph(emoji, glyph) }
}

/** How Hermes reacted to a prompt: the mark by itself, on the line of the prompt's time. */
@Composable
internal fun AgentReactionBadge(emoji: String, modifier: Modifier = Modifier) {
    val label = stringResource(Res.string.chat_agent_reaction, emoji)
    Box(modifier.clearAndSetSemantics { contentDescription = label }, contentAlignment = Alignment.Center) { ReactionGlyph(emoji, 16.dp) }
}

/** A reaction's icon, or the emoji itself where there is none; whoever draws it says what it means. */
@Composable
private fun ReactionGlyph(emoji: String, size: Dp) {
    val icon = reactionIcon(emoji)
    if (icon != null) UnstyledIcon(icon, contentDescription = null, tint = Theme[colors][accentText], modifier = Modifier.size(size))
    else Text(emoji, style = Theme[typography][bodySmall], singleLine = true, modifier = Modifier.clearAndSetSemantics {})
}
