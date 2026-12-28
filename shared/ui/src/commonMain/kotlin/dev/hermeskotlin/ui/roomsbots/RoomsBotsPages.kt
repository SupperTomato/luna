package dev.hermeskotlin.ui.roomsbots

import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.profiles.ProfileRoster
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.ui.chats3.Chats3Opener
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.RowStatus
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** The pages of all bots together that the sidebar opens in place of its list: the Fleet and the Bot Arena. */
enum class RoomsBotsPage { Fleet, Arena }

internal inline fun <reified T : Any> koinOrNull(): T? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<T>() }.getOrNull()

/**
 * The entries to them, among the chat list's other chips (in the row the list puts them in): Fleet always, Bot Arena
 * with two bots or more.
 */
@Composable
internal fun RoomsBotsListEntries(roster: ProfileRoster?, onOpen: (RoomsBotsPage) -> Unit) {
    val bots = roster?.profiles?.size ?: 0
    Chip(text = stringResource(Res.string.fleet_title), selected = false, onClick = { onOpen(RoomsBotsPage.Fleet) })
    if (bots >= 2) Chip(text = stringResource(Res.string.arena_title), selected = false, onClick = { onOpen(RoomsBotsPage.Arena) })
}

@Composable
internal fun RoomsBotsPageView(
    page: RoomsBotsPage,
    gateway: SavedGateway,
    roster: ProfileRoster?,
    opener: Chats3Opener,
    statuses: Map<String, RowStatus>,
    onBack: () -> Unit,
) {
    when (page) {
        RoomsBotsPage.Fleet -> FleetPage(gateway, roster, opener, statuses, onBack)
        RoomsBotsPage.Arena -> ArenaPage(roster, onBack)
    }
}
