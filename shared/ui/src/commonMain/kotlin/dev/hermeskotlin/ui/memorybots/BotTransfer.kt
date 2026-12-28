package dev.hermeskotlin.ui.memorybots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.bots.BotDraft
import dev.hermeskotlin.core.bots.BotsApi
import dev.hermeskotlin.core.bots.botLook
import dev.hermeskotlin.core.bots.cssHex
import dev.hermeskotlin.core.memorybots.BotArchiveSummary
import dev.hermeskotlin.core.memorybots.BotArchives
import dev.hermeskotlin.core.memorybots.BotExport
import dev.hermeskotlin.core.memorybots.BotLookFile
import dev.hermeskotlin.core.memorybots.BotTransferApi
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.errorMessage
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.FileDown
import dev.hermeskotlin.designsystem.icons.FileUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.admin.bytesText
import dev.hermeskotlin.ui.bots.BotFace
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaLinkRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform
import kotlin.time.Clock

private fun transferApi(): BotTransferApi? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<BotTransferApi>() }.getOrNull()
private fun botsApi(): BotsApi? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<BotsApi>() }.getOrNull()

private sealed interface ExportStep {
    data object Asking : ExportStep
    data object Working : ExportStep
    data class Ready(val export: BotExport) : ExportStep
    data class Failed(val why: String) : ExportStep
}

/**
 * The row of a bot's page that exports it: after a yes that says what goes in the file and what stays out, the gateway packs
 * the bot (`/api/profiles/{name}/export/download`, which leaves `.env`, `auth.json` and other key files out), the app checks
 * the archive for key files again and takes any out, and the user saves it where they like.
 */
@Composable
fun BotExportRow(bot: Bot) {
    val api = remember { transferApi() } ?: return
    var step by remember { mutableStateOf<ExportStep?>(null) }
    var saved by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val offline = stringResource(Res.string.inbox_not_connected)
    val failed = stringResource(Res.string.inbox_failed)
    val ready = (step as? ExportStep.Ready)?.export
    val save = rememberBotArchiveSaver(bytes = { ready?.bytes }, onEnded = { ok -> saved = ok; if (ok) step = null })
    LunaLinkRow(
        stringResource(Res.string.mbots_export_row),
        stringResource(if (saved) Res.string.mbots_export_saved else Res.string.mbots_export_row_detail),
        Glyphs.FileDown,
        onClick = { saved = false; step = ExportStep.Asking },
    )
    val current = step
    Dialog(
        visible = current != null,
        onDismissRequest = { if (current !is ExportStep.Working) step = null },
        title = stringResource(Res.string.mbots_export_title, bot.label),
        message = when (current) {
            ExportStep.Asking -> stringResource(Res.string.mbots_export_detail)
            ExportStep.Working -> stringResource(Res.string.mbots_export_working)
            is ExportStep.Ready -> summaryWords(current.export.summary) + current.export.removedSecrets.takeIf { it.isNotEmpty() }
                ?.let { "\n\n" + stringResource(Res.string.mbots_export_removed, fileNames(it)) }.orEmpty()
            is ExportStep.Failed -> current.why
            null -> null
        },
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = { step = null }, variant = ButtonVariant.Ghost, size = ButtonSize.Small, enabled = current !is ExportStep.Working)
            when (current) {
                ExportStep.Asking, is ExportStep.Failed -> Button(stringResource(Res.string.mbots_export_make), onClick = {
                    val gateway = botsApi()?.gateway
                    if (gateway == null) {
                        step = ExportStep.Failed(offline)
                        return@Button
                    }
                    step = ExportStep.Working
                    scope.launch {
                        val look = botLook(bot)
                        val file = BotLookFile(bot.name, bot.meta.title, bot.description, cssHex(look.color), look.shape.name.lowercase())
                        step = when (val r = api.export(gateway, bot.name, file)) {
                            is ApiResult.Success -> ExportStep.Ready(r.value)
                            else -> ExportStep.Failed(r.errorMessage ?: failed)
                        }
                    }
                }, size = ButtonSize.Small)
                ExportStep.Working -> Button(stringResource(Res.string.mbots_export_make), onClick = {}, size = ButtonSize.Small, loading = true)
                is ExportStep.Ready -> Button(stringResource(Res.string.mbots_export_save), onClick = { save(BotArchives.fileName(bot.name, today())) }, size = ButtonSize.Small)
                null -> Unit
            }
        },
    )
}

private fun today(): String {
    val t = localMoment(Clock.System.now().toEpochMilliseconds())
    return "${t.year}${t.month.toString().padStart(2, '0')}${t.day.toString().padStart(2, '0')}"
}

/** What an archive holds, a line for each kind of thing. */
@Composable
private fun summaryWords(summary: BotArchiveSummary?): String {
    summary ?: return ""
    val parts = buildList {
        add(stringResource(Res.string.mbots_archive_files, summary.files, bytesText(summary.bytes)))
        if (summary.hasSoul) add(stringResource(Res.string.mbots_archive_soul))
        if (summary.hasConfig) add(stringResource(Res.string.mbots_archive_config))
        if (summary.skills.isNotEmpty()) add(stringResource(Res.string.mbots_archive_skills, summary.skills.size, summary.skills.take(6).joinToString(", ") + if (summary.skills.size > 6) "…" else ""))
        if (summary.memoryFiles.isNotEmpty()) add(stringResource(Res.string.mbots_archive_memory, summary.memoryFiles.joinToString(", ")))
    }
    return parts.joinToString("\n")
}

/** [paths] of an archive without the bot's own folder, which they all start with. */
private fun fileNames(paths: List<String>): String = paths.joinToString(", ") { it.substringAfter('/') }

private sealed interface ImportStep {
    data object Reading : ImportStep
    data class Preview(val bytes: ByteArray, val summary: BotArchiveSummary) : ImportStep
    data object Working : ImportStep
    data class Failed(val why: String) : ImportStep
}

/**
 * On the page that makes a bot: one from an archive exported here or by Desktop. The file is read on this device first
 * and its contents shown (the persona, skills, memory, settings, and any key files, which are taken out), with the
 * name it will get and the world that name gives it; nothing reaches the gateway until Create. [onImported] gets the new
 * bot's name.
 */
@Composable
fun BotImportEntry(taken: Set<String>, onImported: (String) -> Unit) {
    val api = remember { transferApi() } ?: return
    var step by remember { mutableStateOf<ImportStep?>(null) }
    val name = rememberTextFieldState()
    var typed by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val unreadable = stringResource(Res.string.mbots_import_unreadable)
    val tooLarge = stringResource(Res.string.mbots_import_too_large)
    val failed = stringResource(Res.string.inbox_failed)
    val pick = rememberBotArchivePicker(
        onPicked = { bytes ->
            step = ImportStep.Reading
            scope.launch {
                val summary = withContext(Dispatchers.Default) { BotArchives.summary(bytes) }
                step = if (summary == null || summary.malformed) ImportStep.Failed(unreadable) else {
                    name.setTextAndPlaceCursorAtEnd(summary.root.orEmpty())
                    ImportStep.Preview(bytes, summary)
                }
            }
        },
        onError = { large -> step = ImportStep.Failed(if (large) tooLarge else unreadable) },
    )
    LaunchedEffect(name) { snapshotFlow { name.text.toString() }.collect { typed = it.trim() } }
    LunaLinkRow(stringResource(Res.string.mbots_import_button), stringResource(Res.string.moon_people_import_detail), Glyphs.FileUp, onClick = pick)
    val current = step
    val problem = if (current is ImportStep.Preview) BotDraft(typed).problem(taken) else null
    Dialog(
        visible = current != null,
        onDismissRequest = { if (current !is ImportStep.Working) step = null },
        title = stringResource(Res.string.mbots_import_title),
        message = when (current) {
            ImportStep.Reading, ImportStep.Working -> stringResource(Res.string.mbots_import_working)
            is ImportStep.Preview -> stringResource(Res.string.mbots_import_detail)
            is ImportStep.Failed -> current.why
            null -> null
        },
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = { step = null }, variant = ButtonVariant.Ghost, size = ButtonSize.Small, enabled = current !is ImportStep.Working)
            if (current is ImportStep.Preview || current is ImportStep.Working) {
                Button(
                    stringResource(Res.string.mbots_import_create, typed.ifEmpty { "…" }),
                    onClick = {
                        val preview = current as? ImportStep.Preview ?: return@Button
                        val gateway = botsApi()?.gateway ?: return@Button
                        step = ImportStep.Working
                        scope.launch {
                            val clean = withContext(Dispatchers.Default) { BotArchives.withoutSecrets(preview.bytes) }
                            if (clean == null) {
                                step = ImportStep.Failed(unreadable)
                                return@launch
                            }
                            when (val r = api.import(gateway, clean, typed.takeIf { it != preview.summary.root })) {
                                is ApiResult.Success -> {
                                    step = null
                                    onImported(r.value)
                                }
                                else -> step = ImportStep.Failed(r.errorMessage ?: failed)
                            }
                        }
                    },
                    size = ButtonSize.Small,
                    enabled = current is ImportStep.Preview && problem == null,
                    loading = current is ImportStep.Working,
                )
            }
        },
    ) {
        if (current is ImportStep.Preview) {
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    TextField(name, Modifier.weight(1f), label = stringResource(Res.string.mbots_import_name), error = problem)
                    // Beside the field itself, under its label.
                    BotFace(remember(typed) { Bot(typed.ifEmpty { "agent" }) }, picture = null, 44.dp, Modifier.padding(top = 26.dp))
                }
                Text(summaryWords(current.summary), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                current.summary.secretFiles.takeIf { it.isNotEmpty() }?.let {
                    Text(stringResource(Res.string.mbots_import_secrets, fileNames(it)), style = Theme[typography][bodySmall], color = Theme[colors][text])
                }
                current.summary.soulPreview?.let { soul ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(Res.string.mbots_import_soul_preview), style = Theme[typography][label], color = Theme[colors][textSecondary])
                        Text(soul, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 6, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
