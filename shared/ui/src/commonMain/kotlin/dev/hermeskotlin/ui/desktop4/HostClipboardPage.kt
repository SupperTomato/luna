package dev.hermeskotlin.ui.desktop4

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.desktop4.HOST_CLIPBOARD_SEND_MAX
import dev.hermeskotlin.core.desktop4.HostClipboard
import dev.hermeskotlin.core.desktop4.HostClipboardDirection
import dev.hermeskotlin.core.desktop4.HostClipboardException
import dev.hermeskotlin.core.desktop4.HostClipboardFailure
import dev.hermeskotlin.core.desktop4.HostClipboardWays
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.sensitiveTextClipEntry
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.KeyRound
import dev.hermeskotlin.designsystem.icons.MonitorDown
import dev.hermeskotlin.designsystem.icons.MonitorUp
import dev.hermeskotlin.designsystem.icons.Plug
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaIconTile
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.terminal.terminalClipText
import dev.hermeskotlin.ui.workspace.PartName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** The last text moved either way, kept in memory only (never on disk), until Luna closes. */
internal data class HostClipboardLast(val direction: HostClipboardDirection, val text: String)

internal object HostClipboardMemory {
    val last = MutableStateFlow<HostClipboardLast?>(null)
}

/** What the last tap came to: done ([count] characters), or why not. */
internal sealed interface HostClipboardNotice {
    data class Done(val direction: HostClipboardDirection, val count: Int) : HostClipboardNotice
    data class Failed(val kind: HostClipboardFailure, val detail: String) : HostClipboardNotice
}

/**
 * The gateway PC's clipboard: To the gateway PC puts this device's clipboard text there, From the gateway PC brings its
 * clipboard text here, each only on a tap. Through the luna-screen plugin's clipboard routes, else over the gateway's
 * SSH way in. Adapted from csakos1/delve-app (MIT) lib/ui/screens/clipboard_screen.dart.
 */
@Composable
internal fun HostClipboardPage(gateway: String) {
    val koin = remember { runCatching { KoinPlatform.getKoinOrNull() }.getOrNull() }
    val clip = remember(koin) { runCatching { koin?.getOrNull<HostClipboard>() }.getOrNull() }
    val connection = remember(koin) { runCatching { koin?.getOrNull<GatewayConnection>() }.getOrNull() }
    val url = remember(gateway) { GatewayUrl.parseOrNull(gateway) }
    val state = connection?.state?.collectAsState()?.value
    val connected = (state as? ConnectionState.Connected)?.gateway ?: url
    val ways by produceState<HostClipboardWays?>(null, clip, connected) {
        value = if (clip == null || connected == null) HostClipboardWays(plugin = false, ssh = false)
        else runCatching { clip.ways(gateway, connected) }.getOrDefault(HostClipboardWays(plugin = false, ssh = false))
    }
    val sshHost by produceState<String?>(null, clip) { value = clip?.sshFor(gateway)?.let { "${it.user}@${it.host}" } }
    val last by HostClipboardMemory.last.collectAsState()
    var busy by remember { mutableStateOf<HostClipboardDirection?>(null) }
    var notice by remember { mutableStateOf<HostClipboardNotice?>(null) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    fun go(direction: HostClipboardDirection) {
        val api = clip ?: return
        val target = connected ?: return
        if (busy != null) return
        busy = direction
        scope.launch {
            notice = try {
                val text = if (direction == HostClipboardDirection.ToDesktop) {
                    val mine = terminalClipText(clipboard.getClipEntry()).orEmpty()
                    api.send(gateway, target, mine)
                    mine
                } else {
                    val (got, _) = api.fetch(gateway, target)
                    // Marked sensitive: the PC's clipboard may hold a password, which then stays out of the clipboard's previews.
                    clipboard.setClipEntry(sensitiveTextClipEntry(got))
                    got
                }
                HostClipboardMemory.last.value = HostClipboardLast(direction, text)
                HostClipboardNotice.Done(direction, text.length)
            } catch (e: CancellationException) {
                throw e
            } catch (e: HostClipboardException) {
                HostClipboardNotice.Failed(e.kind, e.detail)
            } catch (e: Exception) {
                HostClipboardNotice.Failed(HostClipboardFailure.Failed, e.message.orEmpty())
            } finally {
                busy = null
            }
        }
    }

    Desktop4Scaffold(stringResource(Res.string.d4_clip_page_title), subtitle = stringResource(Res.string.d4_section)) {
        HostClipboardView(ways, sshHost, busy, notice, last, onTo = { go(HostClipboardDirection.ToDesktop) }, onFrom = { go(HostClipboardDirection.FromDesktop) })
    }
}

/** From the page's pane edge to its words. */
private val CLIP_INSET = PageGutter - PageCardSide

/**
 * The page from plain data (also for the snapshots): the text last moved, large, for a glance to say what is on the other
 * side; the two keys; how the last tap went; and which way in they take, or what one needs.
 */
@Composable
internal fun HostClipboardView(
    ways: HostClipboardWays?,
    sshHost: String?,
    busy: HostClipboardDirection?,
    notice: HostClipboardNotice?,
    last: HostClipboardLast?,
    onTo: () -> Unit,
    onFrom: () -> Unit,
) {
    val none = ways != null && !ways.plugin && !ways.ssh
    val ready = ways != null && !none && busy == null
    HostClipboardText(last)
    // One above the other: each label whole in every language, at phone width and on the cover screen.
    Column(Modifier.fillMaxWidth().padding(horizontal = CLIP_INSET), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            stringResource(Res.string.d4_clip_from), onClick = onFrom, modifier = Modifier.fillMaxWidth(), size = ButtonSize.Large,
            leadingIcon = Glyphs.MonitorDown, enabled = ready, loading = busy == HostClipboardDirection.FromDesktop,
        )
        Button(
            stringResource(Res.string.d4_clip_to), onClick = onTo, modifier = Modifier.fillMaxWidth(), variant = ButtonVariant.Secondary, size = ButtonSize.Large,
            leadingIcon = Glyphs.MonitorUp, enabled = ready, loading = busy == HostClipboardDirection.ToDesktop,
        )
    }
    if (notice != null) HostClipboardSaid(notice)
    // Under the keys, so that they stay where they were while the page looks for a way.
    if (none) {
        Column(Modifier.fillMaxWidth().padding(horizontal = CLIP_INSET), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PartName(stringResource(Res.string.d4_clip_need_title))
            HostClipboardNeed(Glyphs.Plug, stringResource(Res.string.d4_clip_need_plugin))
            HostClipboardNeed(Glyphs.KeyRound, stringResource(Res.string.d4_clip_need_ssh))
        }
    } else {
        val way = when {
            ways == null -> stringResource(Res.string.d4_clip_way_checking)
            ways.plugin -> stringResource(Res.string.d4_clip_way_plugin)
            else -> stringResource(Res.string.d4_clip_way_ssh, sshHost.orEmpty())
        }
        Text(
            stringResource(Res.string.moon_workspace_clip_way, stringResource(Res.string.d4_clip_way), way),
            style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.padding(horizontal = CLIP_INSET),
        )
    }
}

/** The text last moved, as large as its length allows, and which way it went; before anything was, what the page does. */
@Composable
private fun HostClipboardText(last: HostClipboardLast?) {
    // Room for a few lines in any case, so a first short text doesn't push the keys from under the finger.
    Column(Modifier.fillMaxWidth().heightIn(min = 124.dp).padding(horizontal = CLIP_INSET), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (last == null) {
            Text(stringResource(Res.string.moon_workspace_clip_nothing), style = Theme[typography][headingStyle], color = Theme[colors][textColor], modifier = Modifier.semantics { heading() })
            Text(stringResource(Res.string.d4_clip_intro), style = Theme[typography][body], color = Theme[colors][textSecondary])
            return@Column
        }
        PartName(stringResource(if (last.direction == HostClipboardDirection.ToDesktop) Res.string.d4_clip_last_to else Res.string.d4_clip_last_from))
        CopyableOnDesktop {
            Text(
                last.text.take(CLIP_SHOWN) + if (last.text.length > CLIP_SHOWN) "…" else "",
                style = Theme[typography][if (last.text.length <= CLIP_LARGE) headingStyle else body],
                color = Theme[colors][textColor], maxLines = 14, overflow = TextOverflow.Ellipsis,
            )
        }
        Text(stringResource(Res.string.d4_clip_kept), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
    }
}

/** How much of a long text is shown, and up to where it's set in the page's serif. */
private const val CLIP_SHOWN = 600
private const val CLIP_LARGE = 160

/** How the last tap went, in a sentence after its small moon, read aloud when it comes. */
@Composable
private fun HostClipboardSaid(notice: HostClipboardNotice) {
    val done = notice is HostClipboardNotice.Done
    val words = when (notice) {
        is HostClipboardNotice.Done -> stringResource(if (notice.direction == HostClipboardDirection.ToDesktop) Res.string.d4_clip_sent else Res.string.d4_clip_got, notice.count)
        is HostClipboardNotice.Failed -> hostClipboardFailureText(notice.kind, notice.detail)
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = CLIP_INSET).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.padding(top = 4.dp)) { PhaseMark(1f, tone = if (done) PhaseTone.Good else PhaseTone.NeedsYou) }
        Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textColor], modifier = Modifier.weight(1f))
    }
}

/** One thing that would be a way in to the gateway PC's clipboard: the plugin, or SSH. */
@Composable
private fun HostClipboardNeed(icon: ImageVector, words: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(LunaMarkGap)) {
        LunaIconTile(icon)
        Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.weight(1f))
    }
}

@Composable
private fun hostClipboardFailureText(kind: HostClipboardFailure, detail: String): String {
    val res: StringResource = when (kind) {
        HostClipboardFailure.NoWay -> Res.string.moon_workspace_clip_no_way
        HostClipboardFailure.PhoneEmpty -> Res.string.d4_clip_fail_phone_empty
        HostClipboardFailure.TooLarge -> return stringResource(Res.string.d4_clip_fail_too_large, detail.toIntOrNull()?.toString() ?: (HOST_CLIPBOARD_SEND_MAX / 1024).toString())
        HostClipboardFailure.Unreachable -> Res.string.d4_clip_fail_unreachable
        HostClipboardFailure.NoSession -> Res.string.d4_clip_fail_no_session
        HostClipboardFailure.NoTool -> Res.string.d4_clip_fail_no_tool
        HostClipboardFailure.DesktopEmpty -> Res.string.d4_clip_fail_desktop_empty
        HostClipboardFailure.NotText -> Res.string.d4_clip_fail_not_text
        HostClipboardFailure.Failed -> Res.string.d4_clip_fail_failed
    }
    return stringResource(res)
}
