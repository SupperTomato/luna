package dev.hermeskotlin.ui.replyviews5

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Lucide
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.replyviews5.ToolBodies5
import dev.hermeskotlin.core.replyviews5.ToolWebPage5
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The pages a finished reply's web searches found, as a row of small chips under it (site badge and title): what the
 * answer drew on, a tap from opening. Built from the searches' own results; nothing is fetched. All of them open as
 * link cards on "All N".
 */
@Composable
internal fun ReplySourcesRow5(message: ChatMessage.Assistant) {
    if (message.streaming || !LocalAppSettings.current.replyViews5.toolViews) return
    val sources = remember(message.tools) { runCatching { ToolBodies5.turnSources(message.tools) }.getOrDefault(emptyList()) }
    ReplySourcesChips5(sources, message.key)
}

@Composable
internal fun ReplySourcesChips5(sources: List<ToolWebPage5>, key: String = "") {
    if (sources.isEmpty()) return
    var all by rememberSaveable(key) { mutableStateOf(false) }
    val uris = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            UnstyledIcon(Lucide.Globe, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(13.dp))
            Text(stringResource(Res.string.rv5_sources), style = Theme[typography][caption], color = Theme[colors][textSecondary])
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            sources.take(5).forEach { page ->
                val shape = RoundedCornerShape(Theme[radii][radiusFull])
                val label = stringResource(Res.string.rv5_open_link, page.host.ifEmpty { page.url })
                Row(
                    Modifier.heightIn(min = 32.dp).widthIn(max = 200.dp).clip(shape).border(1.dp, Theme[colors][stroke], shape)
                        .handCursor().clickable(role = Role.Button) { runCatching { uris.openUri(page.url) } }
                        .semantics { contentDescription = label }
                        .padding(start = 6.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SiteBadge5(page.host)
                    Text(
                        page.title.ifEmpty { page.host }, style = Theme[typography][caption], color = Theme[colors][text],
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (sources.size > 1) {
                val shape = RoundedCornerShape(Theme[radii][radiusFull])
                Row(
                    Modifier.heightIn(min = 32.dp).clip(shape).border(1.dp, Theme[colors][stroke], shape)
                        .handCursor().clickable(role = Role.Button) { all = !all }.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(Res.string.rv5_sources_all, sources.size), style = Theme[typography][caption], color = Theme[colors][accentText], maxLines = 1)
                }
            }
        }
        if (all) WebPagesCard5(Lucide.Globe, stringResource(Res.string.rv5_sources), null, sources, excerptLines = 2)
    }
}
