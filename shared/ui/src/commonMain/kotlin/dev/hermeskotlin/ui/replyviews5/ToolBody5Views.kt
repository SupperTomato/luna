package dev.hermeskotlin.ui.replyviews5

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.FileCode
import com.composables.icons.lucide.FilePen
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Table
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.replyviews5.ToolBodies5
import dev.hermeskotlin.core.replyviews5.ToolBody5
import dev.hermeskotlin.core.replyviews5.ToolWebPage5
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.CopyButton
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.SyntaxColors
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.highlightedLine
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.resources.*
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
 * part or MCP answer): the sources a search found, the pages a reader opened, a file's numbered lines, a table. Built
 * from the call's own output: no page is fetched to draw a card.
 */
@Composable
internal fun ToolBody5View(body: ToolBody5) {
    when (body) {
        is ToolBody5.Sources -> WebPagesCard5(
            Lucide.Search,
            stringResource(Res.string.rv5_search_results, body.results.size),
            body.query.takeIf { it.isNotEmpty() }?.let { "“$it”" },
            body.results,
            excerptLines = 3,
        )
        is ToolBody5.Pages -> WebPagesCard5(Lucide.Globe, stringResource(Res.string.rv5_pages_opened), null, body.pages, excerptLines = 5)
        is ToolBody5.Code -> CodeCard5(body)
        is ToolBody5.Rows -> RowsCard5(body)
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
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.clip(RoundedCornerShape(Theme[radii][radiusSmall])).handCursor()
                .clickable(role = Role.Button) { open = !open }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            UnstyledIcon(if (open) Lucide.ChevronDown else Lucide.ChevronRight, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(14.dp))
            Text(stringResource(Res.string.rv5_raw_output), style = Theme[typography][caption], color = Theme[colors][textSecondary])
        }
        if (open) output()
    }
}

@Composable
private fun CardHeader5(icon: ImageVector, heading: String, note: String? = null, trailing: @Composable () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        UnstyledIcon(icon, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(13.dp))
        Text(
            heading, style = Theme[typography][caption].copy(fontWeight = FontWeight.Medium), color = Theme[colors][textSecondary],
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (note != null) Text(
            note, Modifier.weight(1f), style = Theme[typography][caption], color = Theme[colors][textTertiary],
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        ) else Box(Modifier.weight(1f))
        trailing()
    }
}

/** Link cards: each page's title, site and first words, opening the page on a tap (the user's own choice to visit). */
@Composable
internal fun WebPagesCard5(icon: ImageVector, heading: String, note: String?, pages: List<ToolWebPage5>, excerptLines: Int) {
    val uris = LocalUriHandler.current
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        CardHeader5(icon, heading, note)
        Column(Modifier.fillMaxWidth().clip(shape).border(1.dp, Theme[colors][stroke], shape)) {
            pages.forEachIndexed { index, page ->
                if (index > 0) Box(Modifier.fillMaxWidth().heightIn(min = 1.dp, max = 1.dp).background(Theme[colors][stroke]))
                val open = stringResource(Res.string.rv5_open_link, page.host.ifEmpty { page.url })
                Column(
                    Modifier.fillMaxWidth().handCursor()
                        .clickable(role = Role.Button) { runCatching { uris.openUri(page.url) } }
                        .semantics { contentDescription = open }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SiteBadge5(page.host)
                        Text(page.host, style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        page.title.ifEmpty { page.url }, style = Theme[typography][label], color = Theme[colors][accentText],
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (page.error.isNotEmpty()) {
                        Text(page.error, style = Theme[typography][caption], color = Theme[colors][danger], maxLines = 2, overflow = TextOverflow.Ellipsis)
                    } else if (page.excerpt.isNotEmpty()) {
                        Text(page.excerpt, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], maxLines = excerptLines, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** A site's first letter in a small round badge, in place of a favicon (fetching one would tell the site). */
@Composable
internal fun SiteBadge5(host: String) {
    val letter = host.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "·"
    Box(
        Modifier.size(16.dp).background(Theme[colors][accentSoft], RoundedCornerShape(Theme[radii][radiusFull])),
        contentAlignment = Alignment.Center,
    ) {
        Text(letter, style = Theme[typography][caption].copy(fontWeight = FontWeight.SemiBold), color = Theme[colors][accentText], maxLines = 1, textAlign = TextAlign.Center)
    }
}

/** A file's lines with their numbers in a gutter, coloured by its kind, scrolling both ways. */
@Composable
private fun CodeCard5(body: ToolBody5.Code) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val name = body.path.substringAfterLast('/').ifEmpty { body.path }
    val dark = Theme[colors][background].luminance() < 0.5f
    val palette = if (dark) SyntaxColors.Dark else SyntaxColors.Light
    val copyText = remember(body) { body.lines.joinToString("\n") { it.second } }
    val gutterChars = (body.lines.lastOrNull()?.first ?: 1).toString().length
    val codeStyle = Theme[typography][code]
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        CardHeader5(
            if (body.written) Lucide.FilePen else Lucide.FileCode,
            stringResource(if (body.written) Res.string.rv5_code_wrote else Res.string.rv5_code_read, name),
            body.path.takeIf { it != name && it.isNotEmpty() },
        ) { CopyButton(copyText) }
        val sideways = rememberScrollState()
        Column(
            Modifier.fillMaxWidth().heightIn(max = 320.dp).clip(shape).border(1.dp, Theme[colors][stroke], shape)
                .background(Theme[colors][well], shape).verticalScrollWithBar().padding(vertical = 8.dp),
        ) {
            Row {
                // The gutter on its own faint band, so the numbers stand apart from the code.
                Column(Modifier.background(Theme[colors][surface2].fade(0.6f)).padding(start = 8.dp, end = 8.dp)) {
                    body.lines.forEach { (n, _) ->
                        BasicText(
                            n.toString().padStart(gutterChars), style = codeStyle.copy(color = Theme[colors][textMuted], textAlign = TextAlign.End),
                            modifier = Modifier.widthIn(min = (gutterChars * 8).dp),
                        )
                    }
                }
                Column(Modifier.weight(1f).horizontalScroll(sideways).padding(start = 8.dp, end = 12.dp)) {
                    body.lines.forEach { (_, line) ->
                        val coloured = remember(line, body.language, palette) { highlightedLine(line, body.language, palette) }
                        BasicText(coloured, style = codeStyle.copy(color = Theme[colors][text]), softWrap = false)
                    }
                }
            }
        }
        if (body.more > 0) Text(stringResource(Res.string.rv5_code_more, body.more), style = Theme[typography][caption], color = Theme[colors][textTertiary])
    }
}

/** A list of records as the reply renderer's own table (fitted, scrolled, with Copy). */
@Composable
private fun RowsCard5(body: ToolBody5.Rows) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        CardHeader5(Lucide.Table, stringResource(Res.string.rv5_rows_title), if (body.clipped) stringResource(Res.string.rv5_rows_clipped) else null)
        MarkdownText(remember(body) { dev.hermeskotlin.ui.replycards.markdownTable(body.headers, body.rows) })
    }
}
