package dev.hermeskotlin.ui.connect

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.ConnectLink
import dev.hermeskotlin.core.gateway.LanGateway
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Link
import dev.hermeskotlin.designsystem.icons.QrCode
import dev.hermeskotlin.designsystem.icons.Radar
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.LunaStack
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Reads a QR code with the camera, where the app has a scanner (the Android app's `full` build sets one: Google's code
 * scanner, which needs no camera permission). Null elsewhere: the F-Droid build, where the phone's own camera app opens
 * a setup link instead, and the desktop, which shows the codes rather than reading them.
 */
object ConnectQrScanners {
    /** Returns the text the code holds, or null when nothing was scanned. */
    var scanner: (suspend () -> String?)? = null
}

/** What the "Search this network" button found, or is finding. */
sealed interface LanSearchUi {
    data object Idle : LanSearchUi
    data object Searching : LanSearchUi
    data class Found(val gateways: List<LanGateway>) : LanSearchUi
}

/**
 * The other ways to an address: scanning the code another device shows (where the app can read one) and searching this
 * network, which only ever starts when it's asked to, with the servers it found right under it to pick from. [link] is
 * named over them where the page doesn't already name it by the address.
 */
@Composable
internal fun ConnectSetupHelpers(
    link: ConnectLink?,
    lan: LanSearchUi,
    onScanned: (String) -> Unit,
    onSearch: () -> Unit,
    onPick: (LanGateway) -> Unit,
    scanner: (suspend () -> String?)? = ConnectQrScanners.scanner,
    /** The code scanned last led nowhere: it held neither a setup link nor an address. */
    misread: Boolean = false,
    /** More rows at the end: the desktop's sign-in from the phone. */
    more: @Composable () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    LunaStack(spacing = 22.dp) {
        if (link != null) ConnectLinkNote(link)
        LunaOnboardingGroup(stringResource(Res.string.luna_onb_ways)) {
            if (scanner != null) {
                LunaOnboardingRow(
                    Glyphs.QrCode,
                    LunaOnbTint.connect,
                    stringResource(Res.string.luna_onb_scan_title),
                    stringResource(Res.string.moon_entry_scan_detail),
                    onClick = { scope.launch { scanner()?.let(onScanned) } },
                )
                if (misread) EntryNews(stringResource(Res.string.moon_entry_scan_misread), modifier = UnderRow, tone = PhaseTone.NeedsYou, live = true)
            }
            val searching = lan == LanSearchUi.Searching
            EntryRow(
                title = stringResource(Res.string.luna_onb_search_title),
                detail = AnnotatedString(stringResource(if (searching) Res.string.luna_onb_searching else Res.string.luna_onb_search_detail)),
                onClick = onSearch.takeIf { !searching },
            ) {
                if (searching) PhaseMark(0.5f, size = 18.dp, tone = PhaseTone.Working) else EntryMark(Glyphs.Radar)
            }
            if (lan is LanSearchUi.Found) {
                if (lan.gateways.isEmpty()) {
                    EntryNews(
                        stringResource(Res.string.moon_entry_search_none),
                        stringResource(Res.string.moon_entry_search_none_detail),
                        modifier = UnderRow,
                        lit = 0f,
                        tone = PhaseTone.Quiet,
                        live = true,
                    )
                }
                for (gateway in lan.gateways) FoundGateway(gateway) { onPick(gateway) }
            }
            more()
        }
    }
}

/** News about the row over it, a little clear of that row and the next. */
private val UnderRow = Modifier.padding(horizontal = LunaRowInset, vertical = 10.dp)

/** Where a setup link that filled the address points, and what's still to check. */
@Composable
internal fun ConnectLinkNote(link: ConnectLink) {
    LunaOnboardingRow(
        Glyphs.Link,
        LunaOnbTint.connect,
        stringResource(Res.string.port2_connect_from_link, link.name ?: link.url.substringAfter("://")),
        stringResource(if (link.sessionToken != null) Res.string.port2_connect_from_link_token else Res.string.port2_connect_from_link_check),
    )
}

/**
 * A server the search found, with the small world its address gives it. The address, which is what tells two of them
 * apart, stands whole under its name, then how it lets one in.
 */
@Composable
private fun FoundGateway(gateway: LanGateway, onClick: () -> Unit) {
    val address = Theme[typography][code].toSpanStyle()
    val entry = stringResource(if (gateway.authRequired) Res.string.port2_connect_found_sign_in else Res.string.port2_connect_found_open)
    EntryRow(
        title = gateway.version?.let { stringResource(Res.string.port2_connect_found_version, it) } ?: "Hermes",
        detail = buildAnnotatedString {
            withStyle(address) { append(gateway.url.substringAfter("://")) }
            append(", ")
            append(entry)
        },
        onClick = onClick,
    ) { World(gateway.url, size = LunaMarkColumn) }
}
