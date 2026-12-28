package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Where another gateway's chat lives, as its row says it: the gateway's name, then its profile unless that is
 * the default one ("Box, ops", "Mac"). This gateway's own rows say nothing.
 */
internal fun chatOriginBadge(gatewayLabel: String, profile: String?): String =
    if (profile.isNullOrBlank() || profile == "default") gatewayLabel else "$gatewayLabel, $profile"

/**
 * The other gateway (and profile) a chat is on, at the end of its row's quiet line: the words after the world that gateway
 * has everywhere, in a firmer ink than the preview beside them. Capped in width, so a long name can't take the row.
 */
@Composable
internal fun ChatOriginBadge(origin: String, modifier: Modifier = Modifier) {
    val said = stringResource(Res.string.port4_chatnav4_origin_badge, origin)
    Row(
        modifier.widthIn(max = 132.dp).clearAndSetSemantics { contentDescription = said },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The gateway's own, whatever profile the chat is on.
        World(origin.substringBefore(", "), size = 14.dp)
        Text(origin, style = Theme[typography][caption], color = Theme[colors][textSecondary], maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
