package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.plainTextClipEntry
import dev.hermeskotlin.designsystem.icons.Check
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.Eraser
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.ui.LocalAppVersion
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.chat.rememberMediaActions
import dev.hermeskotlin.ui.chat.shareText
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.shareIcon
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * Settings › Diagnostics log: what the app recorded lately (connection changes, gateway-admin errors), kept in
 * memory only. The page is the log itself; Copy and Share, at its foot, send it redacted, ready for a bug report.
 */
@Composable
internal fun DiagnosticsPage(onBack: () -> Unit, log: DiagnosticsLog = koinInject()) {
    PlatformBackHandler(enabled = true, onBack = onBack)
    val events by log.events.collectAsStateWithLifecycle()
    val clipboard = LocalClipboard.current
    val media = rememberMediaActions()
    val scope = rememberCoroutineScope()
    val confirm = rememberAdminConfirm()
    var copied by remember { mutableStateOf(false) }
    val header = "Luna ${LocalAppVersion.current ?: "?"} (${if (isDesktop) "desktop" else "android"})"
    AdminTextPage(
        stringResource(Res.string.gwadmin_diagnostics), onBack,
        subtitle = "${stringResource(Res.string.gwadmin_diagnostics_count, events.size)}. ${stringResource(Res.string.gwadmin_diagnostics_intro)}",
        actions = {
            val clear = stringResource(Res.string.gwadmin_diagnostics_clear)
            val ask = AdminAsk(clear, stringResource(Res.string.gwadmin_diagnostics_clear_detail), clear, destructive = true) {
                log.clear()
                copied = false
            }
            if (events.isNotEmpty()) IconButton(Glyphs.Eraser, contentDescription = clear, onClick = { confirm.ask(ask) })
        },
        foot = {
            Row(Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    stringResource(if (copied) Res.string.gwadmin_diagnostics_copied else Res.string.gwadmin_diagnostics_copy),
                    modifier = Modifier.weight(1f), leadingIcon = if (copied) Glyphs.Check else Glyphs.Copy,
                    onClick = {
                        scope.launch {
                            clipboard.setClipEntry(plainTextClipEntry(log.exportText(header)))
                            copied = true
                        }
                    },
                )
                Button(shareText(), modifier = Modifier.weight(1f), variant = ButtonVariant.Secondary, leadingIcon = shareIcon, onClick = {
                    val bytes = log.exportText(header).encodeToByteArray()
                    if (isDesktop) scope.launch { media.saveOutcome(bytes, FILE_NAME) } else media.share(bytes, FILE_NAME)
                })
            }
        },
    ) { end ->
        // Already redacted when recorded; newest last, as a log reads.
        if (events.isEmpty()) AdminTextNote(stringResource(Res.string.gwadmin_diagnostics_empty))
        else AdminLogText(events.takeLast(300).map { "${DiagnosticsLog.formatTime(it.timeMillis)}  ${it.category}  ${it.message}" }, end)
    }
    AdminConfirmSheet(confirm)
}

private const val FILE_NAME = "luna-diagnostics.txt"
