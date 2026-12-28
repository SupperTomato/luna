package dev.hermeskotlin.ui.proactive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ComposeDraft
import dev.hermeskotlin.core.chat.DraftStart
import dev.hermeskotlin.core.proactive.ProactiveMiniApp
import dev.hermeskotlin.core.proactive.ProactiveMiniAppStore
import dev.hermeskotlin.core.proactive.proactiveHtmlApp
import dev.hermeskotlin.core.proactive.proactiveRemixPrompt
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.AppWindow
import dev.hermeskotlin.designsystem.icons.Globe
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Pin
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.icons.WandSparkles
import dev.hermeskotlin.ui.components.messageTime
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.inbox.LunaFeedEmpty
import dev.hermeskotlin.ui.inbox.LunaFeedInset
import dev.hermeskotlin.ui.inbox.LunaFeedSkeleton
import dev.hermeskotlin.ui.inbox.lunaFeedKey
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.ChatFilterGroup
import dev.hermeskotlin.ui.sessions.RowMenuItem
import dev.hermeskotlin.ui.settings.SwitchRow
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Saved mini-apps: single-file HTML apps the agent wrote, kept on this device. Run opens one full screen in a locked
 * WebView (phone); a tap on its row opens what else there is: Pin asks the launcher for an icon; Network lets one app
 * reach the internet (off by default); Remix asks the agent for a change in a new chat, and the new version is saved over
 * it from the reply's menu while the earlier versions stay.
 */
@Composable
internal fun MiniAppsView(opener: ProactiveOpener, onBack: () -> Unit) {
    val store = remember { proactiveKoin<ProactiveMiniAppStore>() } ?: return TodayUnavailable(TodayTab.Apps, onBack)
    val platform = remember { proactiveKoin<ProactivePlatform>() }
    val apps = store.apps.collectAsState().value
    val scope = rememberCoroutineScope()
    var opened by remember { mutableStateOf<String?>(null) }
    var remixing by remember { mutableStateOf<ProactiveMiniApp?>(null) }
    var deleting by remember { mutableStateOf<ProactiveMiniApp?>(null) }
    var pinFailed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { store.load() }
    TodaySubpage(TodayTab.Apps, onBack, subtitle = stringResource(Res.string.luna_today_apps_detail), scrolls = apps == null || apps.isNotEmpty()) {
        when {
            apps == null -> LunaFeedSkeleton(cards = 1, rows = 3, inset = false)
            apps.isEmpty() -> LunaFeedEmpty(stringResource(Res.string.proactive_apps_none), stringResource(Res.string.proactive_apps_none_detail), icon = Glyphs.AppWindow)
            else -> {
                for (app in apps) key(app.id) {
                    MiniAppLine(
                        app,
                        onOpen = {
                            pinFailed = false
                            opened = app.id
                        },
                        onRun = if (platform != null) ({ platform.runApp(app.id) }) else null,
                    )
                }
                if (platform == null) TodayNote(stringResource(Res.string.proactive_apps_phone_only), Modifier.padding(top = 10.dp))
            }
        }
    }
    MiniAppSheet(
        apps?.firstOrNull { it.id == opened },
        canRun = platform != null,
        pinFailed = pinFailed,
        onDismiss = { opened = null },
        onRun = {
            opened = null
            platform?.runApp(it.id)
        },
        onPin = {
            pinFailed = platform?.pinApp(it.id, it.title) != true
            if (!pinFailed) opened = null
        },
        onNetwork = { app, on -> scope.launch { store.update(app.id) { it.copy(network = on) } } },
        onVersion = { app, v -> scope.launch { store.update(app.id) { it.copy(current = v) } } },
        onRemix = {
            opened = null
            remixing = it
        },
        onDelete = {
            opened = null
            deleting = it
        },
    )
    remixing?.let { app ->
        val change = remember(app.id) { TextFieldState() }
        Dialog(
            visible = true,
            onDismissRequest = { remixing = null },
            title = stringResource(Res.string.proactive_apps_remix_title, app.title),
            message = stringResource(Res.string.proactive_apps_remix_detail),
            actions = {
                Button(stringResource(Res.string.proactive_cancel), onClick = { remixing = null }, variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.proactive_apps_remix_send), enabled = change.text.isNotBlank(), onClick = {
                    val asked = change.text.toString()
                    remixing = null
                    scope.launch {
                        val html = store.html(app) ?: return@launch
                        opener.open(app.profile, null, app.title, ComposeDraft(proactiveRemixPrompt(app.title, asked, html), start = DraftStart.Send))
                        change.clearText()
                    }
                })
            },
        ) { TextField(change, label = stringResource(Res.string.proactive_apps_remix_label), singleLine = false, maxLines = 5, autofocus = true) }
    }
    deleting?.let { app ->
        Dialog(
            visible = true,
            onDismissRequest = { deleting = null },
            title = stringResource(Res.string.proactive_apps_delete_title, app.title),
            message = stringResource(Res.string.proactive_apps_delete_detail),
            actions = {
                Button(stringResource(Res.string.proactive_cancel), onClick = { deleting = null }, variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.proactive_delete), variant = ButtonVariant.Danger, onClick = {
                    deleting = null
                    scope.launch { store.delete(app.id) }
                })
            },
        )
    }
}

/** One app: its small world, its name, what it is for and that it may use the network when it may; the key at the line's end runs it. */
@Composable
private fun MiniAppLine(app: ProactiveMiniApp, onOpen: () -> Unit, onRun: (() -> Unit)?) {
    Row(
        // The key's glyph stands on the margin, its target reaches past it.
        Modifier
            .lunaFeedKey(onOpen, label = stringResource(Res.string.sessions_open))
            .heightIn(min = 64.dp)
            .padding(start = LunaFeedInset, end = if (onRun == null) LunaFeedInset else 0.dp, top = 11.dp, bottom = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        World(app.title, size = 40.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            val quiet = Theme[typography][bodySmall]
            Text(app.title, style = lunaRowWords, color = Theme[colors][text])
            app.description?.let { Text(it, style = quiet, color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis) }
            if (app.network) Text(stringResource(Res.string.proactive_apps_network_on), style = quiet, color = Theme[colors][textSecondary])
        }
        if (onRun != null) IconButton(Glyphs.Play, contentDescription = "${stringResource(Res.string.proactive_apps_run)}, ${app.title}", onClick = onRun, tint = Theme[colors][textSecondary])
    }
}

/**
 * All there is to do with one app, over the list: pin it or have it changed, let it use the network, go back to an earlier
 * version, delete it, and run it. The [app] is null once the sheet has been closed or the app is gone.
 */
@Composable
private fun MiniAppSheet(
    app: ProactiveMiniApp?,
    canRun: Boolean,
    pinFailed: Boolean,
    onDismiss: () -> Unit,
    onRun: (ProactiveMiniApp) -> Unit,
    onPin: (ProactiveMiniApp) -> Unit,
    onNetwork: (ProactiveMiniApp, Boolean) -> Unit,
    onVersion: (ProactiveMiniApp, Int) -> Unit,
    onRemix: (ProactiveMiniApp) -> Unit,
    onDelete: (ProactiveMiniApp) -> Unit,
) {
    // Kept while the sheet slides away, so it doesn't empty as it goes.
    var shown by remember { mutableStateOf(app) }
    if (app != null) shown = app
    BottomSheet(visible = app != null, onDismiss = onDismiss) {
        val a = shown ?: return@BottomSheet
        SheetHeader(a.title, a.description)
        Column(Modifier.weight(1f, fill = false).verticalScrollWithBar()) {
            val remix = @Composable { SheetAction(stringResource(Res.string.proactive_apps_remix), Glyphs.WandSparkles, onClick = { onRemix(a) }) }
            if (canRun) {
                SheetTiles {
                    SheetAction(stringResource(Res.string.proactive_apps_pin), Glyphs.Pin, onClick = { onPin(a) })
                    remix()
                }
                if (pinFailed) Text(
                    stringResource(Res.string.proactive_apps_pin_failed), style = Theme[typography][bodySmall], color = Theme[colors][danger],
                    modifier = Modifier.padding(horizontal = SheetGutter, vertical = 6.dp),
                )
            }
            Column(Modifier.padding(horizontal = SheetGutter - LunaFeedInset)) {
                SwitchRow(
                    stringResource(Res.string.proactive_apps_network_allow),
                    stringResource(if (a.network) Res.string.proactive_apps_network_on else Res.string.proactive_apps_network_off),
                    checked = a.network,
                    onCheckedChange = { onNetwork(a, it) },
                )
            }
            if (a.versions.size > 1) Column(Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, bottom = 6.dp)) {
                ChatFilterGroup(stringResource(Res.string.proactive_apps_versions), first = true) {
                    // The newest first: it is the one that runs unless the user went back.
                    for (i in a.versions.indices.reversed()) {
                        Chip(messageTime(a.versions[i] / 1000.0, uses24HourClock()), selected = a.current == i, onClick = { onVersion(a, i) })
                    }
                }
            }
            if (!canRun) remix()
            SheetAction(stringResource(Res.string.proactive_delete), Glyphs.Trash2, onClick = { onDelete(a) }, destructive = true)
        }
        if (canRun) Button(
            stringResource(Res.string.proactive_apps_run), onClick = { onRun(a) }, leadingIcon = Glyphs.Play,
            modifier = Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 12.dp, bottom = 16.dp),
        )
    }
}

/**
 * The reply menu's "Save as mini-app" when the reply holds one whole HTML app; "Save as a new version of …" when an
 * app of that name is saved already (a remix coming back). Saving says where it went, with Run on a phone.
 */
@Composable
internal fun miniAppReplyItems(text: String): List<RowMenuItem> {
    val found = remember(text) { proactiveHtmlApp(text) } ?: return emptyList()
    val store = remember { proactiveKoin<ProactiveMiniAppStore>() } ?: return emptyList()
    val platform = remember { proactiveKoin<ProactivePlatform>() }
    val chat = LocalProactiveChat.current
    val scope = rememberCoroutineScope()
    val apps = store.apps.collectAsState().value
    LaunchedEffect(Unit) { if (apps == null) store.load() }
    var saved by remember { mutableStateOf<ProactiveMiniApp?>(null) }
    val existing = apps?.firstOrNull { it.title == found.title }
    saved?.let { app ->
        Dialog(
            visible = true,
            onDismissRequest = { saved = null },
            title = stringResource(Res.string.proactive_apps_saved_title, app.title),
            message = stringResource(Res.string.proactive_apps_saved_detail),
            actions = {
                Button(stringResource(Res.string.proactive_close), onClick = { saved = null }, variant = ButtonVariant.Ghost)
                if (platform != null) Button(stringResource(Res.string.proactive_apps_run), onClick = {
                    saved = null
                    platform.runApp(app.id)
                })
            },
        )
    }
    val saveLabel = if (existing != null) stringResource(Res.string.proactive_apps_save_version, existing.title) else stringResource(Res.string.proactive_apps_save)
    return listOf(
        RowMenuItem(saveLabel, if (existing != null) Glyphs.Globe else Glyphs.AppWindow) {
            scope.launch {
                saved = if (existing != null) store.addVersion(existing.id, found.html)
                else store.add(found, chat?.gateway?.value, chat?.profile, chat?.sessionId)
            }
        },
    )
}
