package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.CopyButton
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.ReplyCardsCodeBlock
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.icons.Code
import dev.hermeskotlin.designsystem.icons.Eye
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Maximize2
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The frame every card drawn from a fence sits in: a header with its icon and title, a switch to the block's source
 * and back, Copy (the source), and optionally full screen; the drawing under it. The source is one tap away always.
 *
 * One level only: a soft pane with its head and the drawing on it, so what a card holds never sits on a card in a card.
 */
@Composable
internal fun FenceCardFrame(
    title: String,
    icon: ImageVector,
    source: String,
    language: String?,
    style: TextStyle,
    fullScreen: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    var showSource by rememberSaveable(source) { mutableStateOf(false) }
    var big by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .glass(RoundedCornerShape(Theme[radii][radiusMedium])),
    ) {
        CardFrameHead(icon, title) {
            if (fullScreen != null && !showSource) CardFrameKey(Glyphs.Maximize2, stringResource(Res.string.rcards_full_screen)) { big = true }
            CardFrameKey(
                if (showSource) Glyphs.Eye else Glyphs.Code,
                stringResource(if (showSource) Res.string.rcards_show_drawing else Res.string.rcards_show_source),
                lit = showSource,
            ) { showSource = !showSource }
            CopyButton(source, Modifier.size(MinTouchTarget))
        }
        if (showSource) {
            Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) { ReplyCardsCodeBlock(source, language, style) }
        } else {
            Box(Modifier.fillMaxWidth().padding(start = ReplyCardPadding, end = ReplyCardPadding, top = 4.dp, bottom = ReplyCardPadding)) { content() }
        }
    }
    if (fullScreen != null && big) {
        CardViewer(title, onClose = { big = false }) {
            ZoomBox(Modifier.fillMaxSize()) { Box(Modifier.padding(horizontal = PageGutter, vertical = 16.dp)) { fullScreen() } }
        }
    }
}

/** The head of a card's pane: its mark, what it is, and its [keys] at the end. Out of a selection, which takes the reply's own words. */
@Composable
internal fun CardFrameHead(icon: ImageVector, title: String, keys: @Composable () -> Unit = {}) {
    DisableSelection {
        Row(
            Modifier.fillMaxWidth().heightIn(min = MinTouchTarget).padding(start = ReplyCardPadding, end = 2.dp, top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UnstyledIcon(icon.duotone(), contentDescription = null, tint = Theme[colors][accentText], modifier = Modifier.size(CardMarkColumn))
            Text(
                title,
                style = Theme[typography][label],
                color = Theme[colors][text],
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = CardMarkGap, vertical = 6.dp),
            )
            keys()
        }
    }
}

/** A key in a card's head, [lit] while what it opens is open. All are equal targets with equal glyphs, so none crowds the next. */
@Composable
internal fun CardFrameKey(icon: ImageVector, words: String, lit: Boolean = false, onClick: () -> Unit) =
    IconButton(icon, contentDescription = words, onClick = onClick, tint = Theme[colors][if (lit) accentText else textTertiary], iconSize = 18.dp)
