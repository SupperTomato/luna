package dev.hermeskotlin.ui.replyviews5

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.replyviews5.ToolBodies5
import dev.hermeskotlin.core.replyviews5.ToolBody5
import dev.hermeskotlin.core.replyviews5.ToolWebPage5
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.CopyButton
import dev.hermeskotlin.designsystem.components.HorizontalScrollbar
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.SyntaxColors
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.highlightedLine
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.FileCode
import dev.hermeskotlin.designsystem.icons.FilePen
import dev.hermeskotlin.designsystem.icons.Globe
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.replycards.CardFoldKey
import dev.hermeskotlin.ui.replycards.CardHead
import dev.hermeskotlin.ui.replycards.CardMark
import dev.hermeskotlin.ui.replycards.CardMarkColumn
import dev.hermeskotlin.ui.replycards.CardMarkGap
import dev.hermeskotlin.ui.replycards.CardQuiet
import dev.hermeskotlin.ui.replycards.CardTable
import dev.hermeskotlin.ui.replycards.CardWords
import dev.hermeskotlin.ui.replycards.ReplyCardInnerGap
import dev.hermeskotlin.ui.replycards.cardRowPress
import dev.hermeskotlin.ui.replycards.cardRowStyle
import dev.hermeskotlin.ui.replycards.softEdge
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** [tool]'s body by kind, or null when it has none (or the switch is off): its output then shows as text. */
@Composable
internal fun rememberToolBody5(tool: ToolActivity): ToolBody5? {
    val on = LocalAppSettings.current.replyViews5.toolViews
    return remember(on, tool.name, tool.input, tool.output, tool.failed, tool.running) {
        if (!on || tool.running) null else ToolBodies5.of(tool)
    }
}

/**
 * A finished call's result drawn as what it is (replycards/ToolResultCardView.kt calls this when the result is no `ui`
 * part or MCP answer): the pages a search found or a reader opened, a file's numbered lines, a table. It stands in the
 * call's own open row, without a pane. Built from the call's own output: no page is fetched to draw a card.
 */
@Composable
internal fun ToolBody5View(body: ToolBody5) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(ReplyCardInnerGap)) {
        when (body) {
            is ToolBody5.Sources -> {
                CardHead(
                    Glyphs.Search,
                    body.query.ifEmpty { stringResource(Res.string.port_ae_tool_web) },
                    detail = pluralStringResource(Res.plurals.moon_cards_results, body.results.size, body.results.size),
                )
                Column { body.results.forEach { PageRow5(it, excerptLines = 3) } }
            }
            is ToolBody5.Pages -> {
                // One page carries the mark itself; more of them share a head.
                val only = body.pages.singleOrNull()
                if (only != null) {
                    PageRow5(only, icon = Glyphs.Globe, excerptLines = 5)
                } else {
                    CardHead(Glyphs.Globe, stringResource(Res.string.rv5_pages_opened))
                    Column { body.pages.forEach { PageRow5(it, excerptLines = 5) } }
                }
            }
            is ToolBody5.Code -> CodeLines5(body)
            is ToolBody5.Rows -> {
                CardTable(body.headers, body.rows)
                if (body.clipped) CardQuiet(stringResource(Res.string.rv5_rows_clipped), color = Theme[colors][textTertiary])
            }
        }
    }
}

/**
 * The raw output under a drawn body, folded behind one tap; a call without a body shows it as before. ToolRow.kt's
 * details wrap their output block in this.
 */
@Composable
internal fun ToolRawOutput5(tool: ToolActivity, output: @Composable () -> Unit) {
    val body = rememberToolBody5(tool)
    if (body == null) {
        output()
        return
    }
    var open by rememberSaveable(tool.id) { mutableStateOf(false) }
    Column {
        CardFoldKey(stringResource(Res.string.rv5_raw_output), open, ink = Theme[colors][textSecondary]) { open = !open }
        if (open) output()
    }
}

/**
 * One web page: what it is called, the site it's on and up to [excerptLines] of how it begins, or why it couldn't be read.
 * A tap opens it, which is the user's own choice to visit.
 */
@Composable
internal fun PageRow5(page: ToolWebPage5, modifier: Modifier = Modifier, icon: ImageVector? = null, excerptLines: Int = 0) {
    val uris = LocalUriHandler.current
    val name = page.title.ifEmpty { page.url }
    val open = stringResource(Res.string.rv5_open_link, page.host.ifEmpty { page.url })
    val spoken = listOf(name, page.error, open).filter { it.isNotEmpty() }.joinToString(", ")
    val firstLine = with(LocalDensity.current) { cardRowStyle().lineHeight.toDp() }
    Row(
        modifier
            .fillMaxWidth()
            .cardRowPress { runCatching { uris.openUri(page.url) } }
            .semantics { contentDescription = spoken }
            .heightIn(min = MinTouchTarget)
            .padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(CardMarkGap),
    ) {
        if (icon != null) Box(Modifier.width(CardMarkColumn).height(firstLine), contentAlignment = Alignment.Center) { CardMark(icon) }
        Column(Modifier.weight(1f)) {
            CardWords(name, lines = 2)
            // An address standing in for a title names its site already.
            if (page.title.isNotEmpty() && page.host.isNotEmpty()) CardQuiet(page.host, Modifier.padding(top = 1.dp), lines = 1)
            if (page.error.isNotEmpty()) {
                CardQuiet(page.error, Modifier.padding(top = 1.dp), color = Theme[colors][danger], lines = 2)
            } else if (page.excerpt.isNotEmpty() && excerptLines > 0) {
                CardQuiet(page.excerpt, Modifier.padding(top = 1.dp), color = Theme[colors][textTertiary], lines = excerptLines)
            }
        }
    }
}

/**
 * A file's lines on recessed ground, coloured by the file's kind. They scroll both ways while their numbers stay in sight
 * beside them, and Copy takes the lines without the numbers.
 */
@Composable
private fun CodeLines5(body: ToolBody5.Code) {
    val name = body.path.substringAfterLast('/').ifEmpty { body.path }
    val palette = if (Theme[colors][background].luminance() < 0.5f) SyntaxColors.Dark else SyntaxColors.Light
    val numbers = remember(body) { body.lines.joinToString("\n") { "${it.first}" } }
    val plain = remember(body) { body.lines.joinToString("\n") { it.second } }
    val coloured = remember(body, palette) {
        buildAnnotatedString {
            body.lines.forEachIndexed { i, (_, line) ->
                if (i > 0) append('\n')
                append(highlightedLine(line, body.language, palette))
            }
        }
    }
    val style = Theme[typography][code]
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    val sideways = rememberScrollState()
    CardHead(
        if (body.written) Glyphs.FilePen else Glyphs.FileCode,
        stringResource(if (body.written) Res.string.rv5_code_wrote else Res.string.rv5_code_read, name).trim(),
        detail = body.path.substringBeforeLast('/', ""),
        end = { CopyButton(plain, Modifier.size(MinTouchTarget)) },
    )
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
                .clip(shape)
                .background(Theme[colors][well])
                .border(1.dp, softEdge(), shape)
                .verticalScrollWithBar()
                .padding(vertical = 10.dp),
        ) {
            BasicText(
                numbers,
                Modifier.padding(start = 12.dp, end = 10.dp).clearAndSetSemantics {},
                style.copy(color = Theme[colors][textMuted], textAlign = TextAlign.End),
            )
            Box(Modifier.weight(1f).fadeWhereMore(sideways, sideways = true).horizontalScroll(sideways).padding(end = 12.dp)) {
                SelectionContainer { BasicText(coloured, style = style.copy(color = Theme[colors][text]), softWrap = false) }
            }
        }
        // The desktop's bar along the foot, for the long lines.
        Box(Modifier.matchParentSize()) { HorizontalScrollbar(sideways, Modifier.align(Alignment.BottomStart).fillMaxWidth()) }
    }
    if (body.more > 0) CardQuiet(stringResource(Res.string.rv5_code_more, body.more), color = Theme[colors][textTertiary])
}
