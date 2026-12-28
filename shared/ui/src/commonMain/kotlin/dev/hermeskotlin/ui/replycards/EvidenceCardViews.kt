package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.replycards.EvidenceCard
import dev.hermeskotlin.core.replycards.EvidenceCards
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.ReplyFence
import dev.hermeskotlin.designsystem.components.ReplyFenceRenderer
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.icons.BookOpen
import dev.hermeskotlin.designsystem.icons.ExternalLink
import dev.hermeskotlin.designsystem.icons.FileText
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Hash
import dev.hermeskotlin.designsystem.icons.Mail
import dev.hermeskotlin.designsystem.icons.MessageCircle
import dev.hermeskotlin.designsystem.icons.MessageSquare
import dev.hermeskotlin.designsystem.icons.Send
import dev.hermeskotlin.designsystem.icons.Slack
import dev.hermeskotlin.designsystem.icons.Smartphone
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Evidence cards (round 4, replies4): a ```source-card block as citation cards and a ```quote-… block as the quoted
 * message, in the same frame as the other drawn blocks (its source a tap away). Only a web address opens, on a tap,
 * through the reply's own link handler; nothing is fetched to draw them.
 */
internal val EvidenceFenceRenderer = ReplyFenceRenderer { fence ->
    if (fence.streaming) return@ReplyFenceRenderer null
    val card = EvidenceCards.parse(fence.language, fence.code) ?: return@ReplyFenceRenderer null
    { EvidenceCardFence(card, fence) }
}

@Composable
internal fun EvidenceCardFence(card: EvidenceCard, fence: ReplyFence) {
    when (card) {
        is EvidenceCard.Sources -> {
            val heading = if (card.sources.size == 1) stringResource(Res.string.replies4_source) else stringResource(Res.string.replies4_sources, card.sources.size)
            FenceCardFrame(heading, Glyphs.BookOpen, fence.code, fence.language, fence.style) { SourcesView(card) }
        }
        is EvidenceCard.Quote -> {
            val (heading, icon) = quoteHeading(card.kind)
            FenceCardFrame(heading, icon, fence.code, fence.language, fence.style) { QuoteView(card) }
        }
    }
}

@Composable
private fun quoteHeading(kind: EvidenceCard.Kind): Pair<String, ImageVector> = when (kind) {
    EvidenceCard.Kind.WhatsApp -> stringResource(Res.string.replies4_quote_whatsapp) to Glyphs.MessageCircle
    EvidenceCard.Kind.Discord -> stringResource(Res.string.replies4_quote_discord) to Glyphs.Hash
    EvidenceCard.Kind.Telegram -> stringResource(Res.string.replies4_quote_telegram) to Glyphs.Send
    EvidenceCard.Kind.Slack -> stringResource(Res.string.replies4_quote_slack) to Glyphs.Slack
    EvidenceCard.Kind.Sms -> stringResource(Res.string.replies4_quote_sms) to Glyphs.Smartphone
    EvidenceCard.Kind.Signal -> stringResource(Res.string.replies4_quote_signal) to Glyphs.MessageCircle
    EvidenceCard.Kind.Message -> stringResource(Res.string.replies4_quote_message) to Glyphs.MessageSquare
    EvidenceCard.Kind.Email -> stringResource(Res.string.replies4_quote_email) to Glyphs.Mail
    EvidenceCard.Kind.File -> stringResource(Res.string.replies4_quote_file) to Glyphs.FileText
}

/** What someone wrote or said, in the serif, as a book sets a voice that isn't its own. */
@Composable
private fun QuotedWords(words: String, modifier: Modifier = Modifier) =
    Text(words, style = Theme[typography][section].copy(fontSize = 17.sp, lineHeight = 25.sp), color = Theme[colors][text], modifier = modifier)

// ── Sources ──────────────────────────────────────────────────────────────────────────────────────────────────────

/** Where a claim comes from, one under the other. Several keep their numbers, as the reply may name them by those. */
@Composable
private fun SourcesView(card: EvidenceCard.Sources) {
    Column {
        card.sources.forEachIndexed { i, source ->
            if (i > 0) CardHairline(Modifier.padding(vertical = 6.dp))
            SourceView(source, number = if (card.sources.size > 1) i + 1 else null)
        }
    }
}

@Composable
private fun SourceView(source: EvidenceCard.Source, number: Int?) {
    val uris = LocalUriHandler.current
    val url = source.url
    val heading = source.title.ifEmpty { source.host }
    // Who published it, the site it is on where that says more, and when.
    val byline = listOf(
        source.publisher.ifEmpty { if (source.title.isEmpty()) "" else source.host },
        if (url != null && source.title.isNotEmpty() && source.publisher.isNotEmpty()) source.host else "",
        source.date,
    ).filter { it.isNotBlank() }.joinToString(", ")
    Column {
        CardRow(
            heading,
            detail = byline,
            mark = if (number == null) null else ({ StepNumber(number) }),
            onClick = if (url == null) null else ({ runCatching { uris.openUri(url) } }),
        )
        // The words quoted from it stand under its title.
        Column(Modifier.padding(start = if (number == null) 0.dp else CardMarkColumn + CardMarkGap)) {
            if (source.quote.isNotEmpty()) QuotedWords("“${source.quote}”", Modifier.padding(bottom = 10.dp))
            if (source.note.isNotEmpty()) CardQuiet(source.note, Modifier.padding(bottom = 10.dp))
        }
    }
}

// ── Quotes ───────────────────────────────────────────────────────────────────────────────────────────────────────

@Composable
private fun QuoteView(quote: EvidenceCard.Quote) {
    val uris = LocalUriHandler.current
    val file = quote.kind == EvidenceCard.Kind.File
    Column {
        if (file) {
            val lines = quote.lines.takeIf { it.isNotEmpty() }?.let { stringResource(Res.string.replies4_quote_lines, it) }
            if (quote.place.isNotEmpty()) Text(quote.place, style = Theme[typography][code], color = Theme[colors][text])
            val about = listOfNotNull(lines, quote.sender, quote.time).filter { it.isNotBlank() }.joinToString(", ")
            if (about.isNotEmpty()) CardQuiet(about, Modifier.padding(top = 2.dp))
        } else {
            Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (quote.sender.isNotBlank()) World(quote.sender.trim(), size = 36.dp)
                Column(Modifier.weight(1f)) {
                    if (quote.sender.isNotEmpty()) CardWords(quote.sender)
                    val about = listOf(quote.place, quote.time).filter { it.isNotBlank() }.joinToString(", ")
                    if (about.isNotEmpty()) CardQuiet(about)
                }
            }
        }
        if (quote.subject.isNotEmpty()) CardWords(quote.subject, Modifier.padding(top = 12.dp))
        if (file) {
            Box(
                Modifier.padding(top = 10.dp).fillMaxWidth()
                    .background(Theme[colors][well], RoundedCornerShape(Theme[radii][radiusSmall]))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Text(quote.text, style = Theme[typography][code], color = Theme[colors][text])
            }
        } else {
            QuotedWords(quote.text, Modifier.padding(top = if (quote.subject.isEmpty()) 12.dp else 4.dp))
        }
        // Only what the reply quoted: the original is never fetched to draw the card.
        if (quote.kind == EvidenceCard.Kind.Email) CardQuiet(stringResource(Res.string.replies4_quote_snippet), Modifier.padding(top = 8.dp), color = Theme[colors][textTertiary])
        val url = quote.url
        if (url != null) CardOpenRow(Glyphs.ExternalLink, stringResource(Res.string.replies4_quote_open), Modifier.padding(top = 4.dp)) { runCatching { uris.openUri(url) } }
    }
}
