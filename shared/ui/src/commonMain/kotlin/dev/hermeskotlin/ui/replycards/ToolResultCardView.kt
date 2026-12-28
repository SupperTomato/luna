package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.replycards.ToolResultCard
import dev.hermeskotlin.core.replycards.ToolResultCards
import dev.hermeskotlin.core.uicards4.UiTone
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.icons.ArrowUpRight
import dev.hermeskotlin.designsystem.icons.FileText
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.decodeImageBitmap
import dev.hermeskotlin.ui.chat.hostOf
import dev.hermeskotlin.ui.replyviews5.ToolBody5View
import dev.hermeskotlin.ui.replyviews5.rememberToolBody5
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource
import kotlin.io.encoding.Base64

/**
 * A tool's result drawn as what it is in its expanded row, above the raw output (still there to read or copy): a `ui`
 * part it returned, or an MCP result's text, pictures, resources and structured fields instead of their JSON. It stands
 * in the row's own words, without a pane, as the row is open already.
 */
@Composable
internal fun ToolResultCardView(tool: ToolActivity) {
    if (tool.running) return
    val card = remember(tool.name, tool.output) { runCatching { ToolResultCards.parse(tool.name, tool.output) }.getOrNull() }
    if (card == null) {
        // A web search's sources, opened pages, a file's numbered lines, a table (replyviews5/ToolBody5Views.kt).
        rememberToolBody5(tool)?.let { ToolBody5View(it) }
        return
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(ReplyCardInnerGap)) {
        when (card) {
            is ToolResultCard.Data -> {
                val (title, icon) = dataCardTitle(card.card)
                CardHead(icon, title)
                DataCardBody(card.card)
            }
            is ToolResultCard.Table -> {
                if (card.title.isNotEmpty()) CardWords(card.title)
                CardTable(card.headers, card.rows)
            }
            is ToolResultCard.Options -> {
                if (card.title.isNotEmpty()) CardWords(card.title)
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) { card.options.forEach { CardBullet(it) } }
            }
            is ToolResultCard.Link -> {
                val uris = LocalUriHandler.current
                CardOpenRow(Glyphs.ArrowUpRight, card.title, detail = hostOf(card.url).takeIf { it != card.title }.orEmpty()) { runCatching { uris.openUri(card.url) } }
            }
            is ToolResultCard.Mcp -> McpResult(card)
        }
    }
}

@Composable
private fun McpResult(card: ToolResultCard.Mcp) {
    if (card.error) CardState(stringResource(Res.string.rcards_tool_error), UiTone.Bad)
    card.texts.forEach { MarkdownText(it) }
    card.images.forEach { image ->
        val bitmap = remember(image.base64) { runCatching { decodeImageBitmap(Base64.decode(image.base64), 1024) }.getOrNull() }
        if (bitmap != null) {
            Image(bitmap, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.widthIn(max = 360.dp).heightIn(max = 360.dp).clip(RoundedCornerShape(Theme[radii][radiusSmall])))
        }
    }
    card.resources.forEach { McpResource(it) }
    if (card.facts.isNotEmpty()) CardFacts(card.facts)
}

/** Something an MCP server handed over beside its words: where it comes from, and how it begins. */
@Composable
private fun McpResource(resource: ToolResultCard.Resource) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(CardMarkGap)) {
        Box(Modifier.size(CardMarkColumn), contentAlignment = Alignment.Center) { CardMark(Glyphs.FileText) }
        Column(Modifier.weight(1f)) {
            if (resource.uri.isNotEmpty()) Text(resource.uri, style = Theme[typography][code], color = Theme[colors][textSecondary], maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (resource.text.isNotEmpty()) CardProse(resource.text, lines = 8)
        }
    }
}

/** Rows as a Markdown table, `|` in cells escaped. */
internal fun markdownTable(headers: List<String>, rows: List<List<String>>): String {
    val columns = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0)
    if (columns == 0) return ""
    fun cell(s: String) = s.replace("|", "\\|").replace("\n", " ")
    val head = (0 until columns).map { headers.getOrElse(it) { "" } }
    return buildString {
        append(head.joinToString(" | ", "| ", " |") { cell(it) }).append('\n')
        append((0 until columns).joinToString(" | ", "| ", " |") { "---" })
        rows.forEach { r -> append('\n').append((0 until columns).joinToString(" | ", "| ", " |") { cell(r.getOrElse(it) { "" }) }) }
    }
}
