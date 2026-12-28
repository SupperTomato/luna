package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalUriHandler
import dev.hermeskotlin.core.phone.tools3.PhoneActionTile
import dev.hermeskotlin.core.phone.tools3.PhoneActionTile.Kind
import dev.hermeskotlin.core.phone.tools3.PhoneActionTiles
import dev.hermeskotlin.designsystem.components.plainTextClipEntry
import dev.hermeskotlin.designsystem.icons.AlarmClock
import dev.hermeskotlin.designsystem.icons.AppWindow
import dev.hermeskotlin.designsystem.icons.CalendarPlus
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.ExternalLink
import dev.hermeskotlin.designsystem.icons.Flashlight
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Mail
import dev.hermeskotlin.designsystem.icons.MessageSquare
import dev.hermeskotlin.designsystem.icons.Music
import dev.hermeskotlin.designsystem.icons.Navigation
import dev.hermeskotlin.designsystem.icons.Phone
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.icons.Share2
import dev.hermeskotlin.designsystem.icons.Timer
import dev.hermeskotlin.ui.chatextras4.ReceiptCardView
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Phone actions the agent proposed in a reply (`⟦kyllene:do|…⟧`), as rows under it that run on a tap: the tap is the
 * consent. Only with Settings › Phone tools › Actions in replies on. Links, searches and places open through the chat's
 * link handler, so the phone-data guard asks first in a chat that read phone data; the rest go to the phone's own apps
 * filled in (the dialer, messages, mail, the clock, the calendar), where the user still presses Call, Send or Save.
 */

/** [reply] with its valid markers taken out while tiles are [on]; as it is otherwise. */
fun phoneTilesText(reply: String, on: Boolean): String = if (!on) reply else PhoneActionTiles.find(reply).text

/** One row for each action, set as what Hermes did is ([ReceiptCardView]): what a tap does, and under it what goes along. */
@Composable
internal fun PhoneActionTilesRow(reply: String, on: Boolean) {
    if (!on) return
    val tiles = remember(reply) { PhoneActionTiles.find(reply).tiles }
    if (tiles.isEmpty()) return
    val runner = rememberPhoneTileRunner()
    val uris = LocalUriHandler.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val shown = tiles.filter { it.kind in COMMON || runner.supports(it.kind) }
    if (shown.isEmpty()) return
    Column {
        for (tile in shown) {
            ReceiptCardView(
                icon = tileIcon(tile.kind),
                title = tileLabel(tile),
                lines = listOfNotNull(tileDetail(tile)),
                flag = null,
                onOpen = {
                    when (tile.kind) {
                        Kind.Url -> uris.openUri(tile.primary)
                        Kind.Search -> uris.openUri(searchUri(tile.primary))
                        Kind.Navigate -> uris.openUri(placeUri(tile.primary, runner.mapsByGeo))
                        Kind.Copy -> scope.launch { clipboard.setClipEntry(plainTextClipEntry(tile.primary)) }
                        else -> runner.run(tile)
                    }
                },
                openLabel = null,
            )
        }
    }
}

/** Kinds every platform runs from common code. */
private val COMMON = setOf(Kind.Url, Kind.Search, Kind.Navigate, Kind.Copy)

internal fun searchUri(query: String): String = "https://www.google.com/search?q=" + encodeQuery(query)

/** A place: Android's geo: for the maps app, a maps search on the web elsewhere. */
internal fun placeUri(place: String, geo: Boolean): String =
    if (geo) "geo:0,0?q=" + encodeQuery(place) else "https://www.google.com/maps/search/?api=1&query=" + encodeQuery(place)

internal fun encodeQuery(text: String): String = buildString {
    for (b in text.encodeToByteArray()) {
        val c = b.toInt().toChar()
        if (c.isLetterOrDigit() && b >= 0 || c in "-_.~") append(c)
        else append('%').append(((b.toInt() and 0xff) or 0x100).toString(16).substring(1).uppercase())
    }
}

/** What a tap on [tile] does. */
@Composable
private fun tileLabel(tile: PhoneActionTile): String = when (tile.kind) {
    Kind.Url -> stringResource(Res.string.pt3_tile_url, hostOf(tile.primary))
    Kind.Dial -> stringResource(Res.string.pt3_tile_dial, tile.primary)
    Kind.Sms -> stringResource(Res.string.pt3_tile_sms, tile.primary)
    Kind.Email -> stringResource(Res.string.pt3_tile_email, tile.primary)
    Kind.Calendar -> stringResource(Res.string.moon_composer_tile_calendar)
    Kind.Alarm -> stringResource(Res.string.pt3_tile_alarm, tile.primary)
    Kind.Timer -> stringResource(Res.string.pt3_tile_timer, length(PhoneActionTile.timerSeconds(tile.primary) ?: 0))
    Kind.Navigate -> stringResource(Res.string.pt3_tile_navigate, short(tile.primary))
    Kind.Search -> stringResource(Res.string.pt3_tile_search, short(tile.primary))
    Kind.Play -> stringResource(Res.string.pt3_tile_play, short(tile.primary))
    Kind.Open -> stringResource(Res.string.pt3_tile_open, short(tile.primary))
    Kind.Copy -> stringResource(Res.string.pt3_tile_copy, short(tile.primary))
    Kind.Torch -> stringResource(if (tile.primary.lowercase() == "on") Res.string.pt3_tile_torch_on else Res.string.pt3_tile_torch_off)
    Kind.Share -> stringResource(Res.string.pt3_tile_share, short(tile.primary))
}

/** What [tile] hands to the app it opens, besides what its label names: a message's words, a mail's subject, an event and its place. */
private fun tileDetail(tile: PhoneActionTile): String? = when (tile.kind) {
    Kind.Sms, Kind.Email, Kind.Alarm, Kind.Timer -> tile.arg(1)
    Kind.Calendar -> listOfNotNull(tile.primary, tile.arg(3)).joinToString(", ")
    else -> null
}?.let { short(it.replace('\n', ' '), 160) }

private fun tileIcon(kind: Kind) = when (kind) {
    Kind.Url -> Glyphs.ExternalLink
    Kind.Dial -> Glyphs.Phone
    Kind.Sms -> Glyphs.MessageSquare
    Kind.Email -> Glyphs.Mail
    Kind.Calendar -> Glyphs.CalendarPlus
    Kind.Alarm -> Glyphs.AlarmClock
    Kind.Timer -> Glyphs.Timer
    Kind.Navigate -> Glyphs.Navigation
    Kind.Search -> Glyphs.Search
    Kind.Play -> Glyphs.Music
    Kind.Open -> Glyphs.AppWindow
    Kind.Copy -> Glyphs.Copy
    Kind.Torch -> Glyphs.Flashlight
    Kind.Share -> Glyphs.Share2
}

/** `1 h 30 min`, `10 min`, `45 s`. */
private fun length(seconds: Int): String {
    val h = seconds / 3600
    val m = seconds % 3600 / 60
    val s = seconds % 60
    return listOfNotNull("$h h".takeIf { h > 0 }, "$m min".takeIf { m > 0 }, "$s s".takeIf { s > 0 && h == 0 }).joinToString(" ")
}

private fun short(text: String, n: Int = 60): String = if (text.length <= n) text else text.take(n - 1).trimEnd() + "…"

internal fun hostOf(url: String): String {
    val host = url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#').substringAfter('@').substringBefore(':')
    return host.removePrefix("www.").ifEmpty { short(url, 24) }
}

/** What runs a tile's intent on this platform: the phone's apps on Android; the desktop has none of them. */
interface PhoneTileRunner {
    fun supports(kind: Kind): Boolean

    fun run(tile: PhoneActionTile)

    /** Whether a place opens in the maps app through `geo:` (Android) rather than on the web. */
    val mapsByGeo: Boolean
}

@Composable
internal expect fun rememberPhoneTileRunner(): PhoneTileRunner
