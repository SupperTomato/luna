package dev.hermeskotlin.ui.update

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.crash.CrashRecord
import dev.hermeskotlin.core.crash.CrashReports
import dev.hermeskotlin.core.crash.CrashSender
import dev.hermeskotlin.core.crash.crashCollectorEndpoint
import dev.hermeskotlin.core.crash.reportText
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.sync.SettingsSync
import dev.hermeskotlin.core.update.WhatsNew
import dev.hermeskotlin.core.update.WhatsNewNotes
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.plainTextClipEntry
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.label as labelStyle
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.admin.LunaHermesActions
import dev.hermeskotlin.ui.bots.DialogBody
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.groupNameStyle
import dev.hermeskotlin.ui.settings.rememberLunaPress
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * What the app has to say once as it starts, over whatever screen is open: the last crash (if the app ended in one),
 * then what's new since the version last opened (after an update). Also wakes settings sync, which follows its
 * setting from then on. Each part is skipped where the app's graph doesn't have it (tests, previews).
 */
@Composable
internal fun AppStartNotices(appVersion: String?, releasesRepo: String?) {
    val koin = remember { KoinPlatform.getKoinOrNull() }
    val crashes = remember(koin) { runCatching { koin?.getOrNull<CrashReports>() }.getOrNull() }
    LaunchedEffect(koin) { runCatching { koin?.getOrNull<SettingsSync>() } }
    val crash = crashes?.pending?.collectAsState()?.value
    if (crashes != null && crash != null) {
        CrashReportDialog(crash, onDismiss = crashes::dismiss)
        return
    }
    WhatsNewNotice(appVersion, releasesRepo)
}

/** The last crash: when and what, its redacted trace on demand, Copy, and Send to the user's own collector if set. */
@Composable
internal fun CrashReportDialog(crash: CrashRecord, onDismiss: () -> Unit) {
    val settings = LocalAppSettings.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var details by remember(crash) { mutableStateOf(false) }
    var copied by remember(crash) { mutableStateOf(false) }
    // null: not sent; true / false once it was tried.
    var sent by remember(crash) { mutableStateOf<Boolean?>(null) }
    var sending by remember(crash) { mutableStateOf(false) }
    val collector = crashCollectorEndpoint(settings.crashCollector)
    val sender = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<CrashSender>() }.getOrNull() }
    LaunchedEffect(crash) {
        // Into the diagnostics log as well, so a bug report made later says the last run crashed.
        KoinPlatform.getKoinOrNull()?.getOrNull<DiagnosticsLog>()?.record("crash", "Last run ended: ${crash.kind} ${crash.type}")
    }
    val report = remember(crash) { crash.reportText() }
    Dialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.appdesk_crash_title),
        message = stringResource(Res.string.appdesk_crash_message, DiagnosticsLog.formatTime(crash.atMillis), crash.type.substringAfterLast('.').ifBlank { crash.kind }),
        actions = {
            // Three words run long in some languages: they wrap, as the other questions' answers do.
            LunaHermesActions(alignment = Alignment.End) {
                Button(stringResource(Res.string.appdesk_crash_dismiss), onClick = onDismiss, variant = ButtonVariant.Ghost)
                Button(
                    stringResource(if (copied) Res.string.appdesk_crash_copied else Res.string.appdesk_crash_copy),
                    onClick = { scope.launch { clipboard.setClipEntry(plainTextClipEntry(report)); copied = true } },
                    variant = ButtonVariant.Secondary,
                )
                if (collector != null && sender != null) {
                    Button(
                        when {
                            sending -> stringResource(Res.string.appdesk_crash_sending)
                            sent == true -> stringResource(Res.string.appdesk_crash_sent)
                            else -> stringResource(Res.string.appdesk_crash_send)
                        },
                        onClick = {
                            if (!sending && sent != true) {
                                sending = true
                                scope.launch {
                                    sent = sender.send(collector, crash)
                                    sending = false
                                }
                            }
                        },
                        loading = sending,
                    )
                }
            }
        },
    ) {
        DialogBody(spacing = 8.dp) {
            if (collector != null && sender != null) {
                Text(stringResource(Res.string.appdesk_crash_send_note), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            }
            if (sent == false) Text(stringResource(Res.string.appdesk_crash_send_failed), style = Theme[typography][bodySmall], color = Theme[colors][danger])
            FoldingWords(stringResource(if (details) Res.string.appdesk_crash_hide_details else Res.string.appdesk_crash_details)) { details = !details }
            if (details) {
                SelectionContainer {
                    Text(
                        report,
                        modifier = Modifier.fillMaxWidth().background(Theme[colors][well], RoundedCornerShape(Theme[radii][radiusSmall])).padding(12.dp),
                        style = Theme[typography][code],
                        color = Theme[colors][textSecondary],
                    )
                }
            }
        }
    }
}

/** Words that fold what's under them in and out. They stand on the dialog's own margin; their press reaches past it. */
@Composable
private fun FoldingWords(words: String, onClick: () -> Unit) {
    Box(
        Modifier
            .offset(x = -PRESS_REACH)
            .heightIn(min = MinTouchTarget)
            .clip(RoundedCornerShape(Theme[radii][radiusSmall]))
            .handCursor()
            .clickable(interactionSource = null, indication = rememberLunaPress(), role = Role.Button, onClick = onClick)
            .padding(horizontal = PRESS_REACH),
        contentAlignment = Alignment.Center,
    ) {
        Text(words, style = Theme[typography][labelStyle], color = Theme[colors][accentText])
    }
}

private val PRESS_REACH = 10.dp

/** Once after an update: the notes of the releases since the version last opened, while the setting is on. */
@Composable
private fun WhatsNewNotice(appVersion: String?, releasesRepo: String?) {
    val settings = LocalAppSettings.current
    val whatsNew = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<WhatsNew>() }.getOrNull() } ?: return
    val scope = rememberCoroutineScope()
    var notes by remember { mutableStateOf<WhatsNewNotes?>(null) }
    // Asking GitHub is what checking for updates allows; off, the version is only noted.
    val allowed = settings.whatsNew && settings.checkForUpdates
    LaunchedEffect(appVersion, releasesRepo, allowed) {
        notes = whatsNew.notesFor(releasesRepo.takeIf { allowed }, appVersion)
    }
    val shown = notes ?: return
    WhatsNewDialog(shown) {
        notes = null
        scope.launch { whatsNew.markSeen(shown.current) }
    }
}

/** The releases since the version last opened, newest first: each under its own name in the serif. */
@Composable
internal fun WhatsNewDialog(notes: WhatsNewNotes, onClose: () -> Unit) {
    Dialog(
        visible = true,
        onDismissRequest = onClose,
        title = stringResource(Res.string.appdesk_whats_new_title, notes.current),
        actions = { Button(stringResource(Res.string.appdesk_whats_new_close), onClick = onClose) },
    ) {
        DialogBody(spacing = 20.dp) {
            for (note in notes.notes) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(note.title, style = groupNameStyle, color = Theme[colors][textColor], modifier = Modifier.semantics { heading() })
                    if (note.body.isNotBlank()) MarkdownText(note.body, textStyle = Theme[typography][bodySmall].copy(color = Theme[colors][textSecondary]))
                }
            }
        }
    }
}
