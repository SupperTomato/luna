package dev.hermeskotlin.ui.chatlist4

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.chatlist4.AwayBots
import dev.hermeskotlin.core.chatlist4.AwayBotsReader
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.profiles.Profile
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.ui.bots.BotAvatar
import dev.hermeskotlin.ui.bots.PeopleFace
import dev.hermeskotlin.ui.bots.PeopleHeader
import dev.hermeskotlin.ui.bots.PeopleNotice
import dev.hermeskotlin.ui.bots.peopleRowPadding
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.ChatAway
import dev.hermeskotlin.ui.sessions.ListWords
import dev.hermeskotlin.ui.sessions.onSecondaryPress
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** The app's reader of the other gateways' bots; null where Koin isn't up (previews, tests drawing the roster alone). */
internal fun awayBotsReaderOrNull(): AwayBotsReader? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<AwayBotsReader>() }.getOrNull()

/**
 * The other signed-in gateways' bots, for the Bots roster beside [bound]: read while [shown] (the roster on screen,
 * Settings › Across gateways › Other gateways' bots on) and not at all otherwise. Empty without the reader.
 */
@Composable
internal fun rememberAwayBots(bound: GatewayUrl, shown: Boolean): List<AwayBots> {
    val reader = remember { awayBotsReaderOrNull() } ?: return emptyList()
    LaunchedEffect(reader, bound, shown) {
        if (!shown) {
            reader.clear()
            return@LaunchedEffect
        }
        reader.watch(bound)
    }
    val away by reader.state.collectAsState()
    return if (shown) away else emptyList()
}

/**
 * The roster's "On <gateway>" sections: each other signed-in gateway's bots under its name. A tap switches to that
 * gateway and opens the bot's chat there ([onOpen]); nothing is done to a bot from here, so no action goes to the
 * wrong gateway.
 */
internal fun LazyListScope.awayBotSections(away: List<AwayBots>, onOpen: (ChatAway.Bot) -> Unit) {
    for (gateway in away) {
        if (gateway.bots.isEmpty() && !gateway.loading && !gateway.failed) continue
        item(key = "chatlist4-away:${gateway.gateway.url}") {
            PeopleHeader(stringResource(Res.string.port4_chatlist4_away_section, gateway.gateway.label), count = gateway.bots.size, top = 12.dp)
        }
        if (gateway.bots.isEmpty()) {
            item(key = "chatlist4-away-note:${gateway.gateway.url}") {
                if (gateway.failed) PeopleNotice(Glyphs.CloudOff, stringResource(Res.string.port4_chatlist4_away_failed), trouble = true)
                else ListWords(stringResource(Res.string.port4_chatlist4_away_loading))
            }
        }
        items(gateway.bots, key = { "chatlist4-away:${gateway.gateway.url}:${it.name}" }) { profile ->
            AwayBotRow(profile, gateway.gateway.label) {
                onOpen(ChatAway.Bot(gateway.gateway, profile.name, profile.label))
            }
        }
    }
}

/** Another gateway's bot: its face, its name, and where it is, as a tap goes over to that gateway. */
@Composable
internal fun AwayBotRow(profile: Profile, gatewayLabel: String, onClick: () -> Unit) {
    val bot = remember(profile) { Bot(name = profile.name, isDefault = profile.isDefault, displayName = profile.displayName, description = profile.description) }
    AcrossRow(
        name = profile.label,
        line = listOfNotNull(gatewayLabel, profile.description?.trim()?.takeIf { it.isNotEmpty() }).joinToString(", "),
        onClick = onClick,
        onClickLabel = stringResource(Res.string.port4_chatlist4_away_open, profile.label, gatewayLabel),
    ) { BotAvatar(bot, null, size = PeopleFace) }
}

/**
 * A row of the bots' page for what isn't on this gateway alone, a bot elsewhere or a room of several: its [face], its name
 * with how long ago it last said something ([age]), and a quiet [line]. It lights up as the page's own rows do; a long press
 * and the mouse's right button do the same ([onLongClick]).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AcrossRow(
    name: String,
    line: String,
    onClick: () -> Unit,
    onClickLabel: String,
    age: String = "",
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    face: @Composable () -> Unit,
) {
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val ink = Theme[colors][text]
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(pressFill(press))
            .handCursor()
            .then(if (onLongClick != null) Modifier.onSecondaryPress(onPress = onLongClick) else Modifier)
            .combinedClickable(
                interactionSource = press,
                indication = rememberHoverIndication(ink, shape),
                onClickLabel = onClickLabel,
                role = Role.Button,
                onLongClickLabel = onLongClickLabel,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .peopleRowPadding(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        face()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(name, style = lunaRowWords, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).alignByBaseline())
                if (age.isNotEmpty()) Text(age, style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1, modifier = Modifier.alignByBaseline())
            }
            Text(line, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
