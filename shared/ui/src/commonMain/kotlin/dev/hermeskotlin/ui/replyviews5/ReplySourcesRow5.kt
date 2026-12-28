package dev.hermeskotlin.ui.replyviews5

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.replyviews5.ToolBodies5
import dev.hermeskotlin.core.replyviews5.ToolWebPage5
import dev.hermeskotlin.designsystem.icons.Globe
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.replycards.CardFoldKey
import dev.hermeskotlin.ui.replycards.CardMarkColumn
import dev.hermeskotlin.ui.replycards.CardMarkGap
import dev.hermeskotlin.ui.replycards.CardRowsWidth
import dev.hermeskotlin.ui.replycards.foldsGently
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** What a finished reply drew on: the pages its web searches found. Built from the searches' own results; nothing is fetched. */
@Composable
internal fun ReplySourcesRow5(message: ChatMessage.Assistant) {
    if (message.streaming || !LocalAppSettings.current.replyViews5.toolViews) return
    val sources = remember(message.tools) { runCatching { ToolBodies5.turnSources(message.tools) }.getOrDefault(emptyList()) }
    ReplySources5(sources, message.key)
}

/**
 * The [sources] as one quiet row on the page that names their sites, as a book names them in a note. Opened, each page
 * stands under it with its title and first words, a tap from being visited. A single page is that row itself.
 */
@Composable
internal fun ReplySources5(sources: List<ToolWebPage5>, key: String = "") {
    if (sources.isEmpty()) return
    if (sources.size == 1) return PageRow5(sources.first(), Modifier.widthIn(max = CardRowsWidth), icon = Glyphs.Globe)
    var open by rememberSaveable(key) { mutableStateOf(false) }
    val sites = remember(sources) { sources.map { it.host }.filter { it.isNotEmpty() }.distinct().joinToString(", ") }
    Column(Modifier.widthIn(max = CardRowsWidth).fillMaxWidth().foldsGently()) {
        CardFoldKey(stringResource(Res.string.rv5_sources), open, icon = Glyphs.Globe, detail = if (open) "" else sites, end = "${sources.size}") { open = !open }
        if (open) sources.forEach { PageRow5(it, Modifier.padding(start = CardMarkColumn + CardMarkGap), excerptLines = 2) }
    }
}
