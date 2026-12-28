package dev.hermeskotlin.ui.backup

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.backup.BACKUP_MIN_PASSPHRASE
import dev.hermeskotlin.core.backup.BackupError
import dev.hermeskotlin.core.backup.BackupHeader
import dev.hermeskotlin.core.backup.GatewayBackupEntry
import dev.hermeskotlin.core.backup.GatewaysSection
import dev.hermeskotlin.core.backup.SettingsSection
import dev.hermeskotlin.core.backup.SkipReason
import dev.hermeskotlin.core.backup.SkippedItem
import dev.hermeskotlin.core.backup.TurnBackOn
import dev.hermeskotlin.core.backup.WallpaperSection
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.DropdownMenu
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MenuAction
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.icons.Archive
import dev.hermeskotlin.designsystem.icons.CircleAlert
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.icons.Undo2
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.admin.LunaHermesActions
import dev.hermeskotlin.ui.admin.LunaHermesLook
import dev.hermeskotlin.ui.admin.LunaHermesSkeleton
import dev.hermeskotlin.ui.chat.formatBytes
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.components.ScreenScaffold
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.RowContextMenu
import dev.hermeskotlin.ui.sessions.RowMenuItem
import dev.hermeskotlin.ui.sessions.onSecondaryPress
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaGroupLabel
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.LunaPageNote
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.LunaStack
import dev.hermeskotlin.ui.settings.SwitchRow
import dev.hermeskotlin.ui.settings.lunaRowWords
import dev.hermeskotlin.ui.settings.rememberLunaPress
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The backup pages over the screen that opened them: the export form, the restore preview and summary, and the
 * gateway's backups. Draws nothing while none is open.
 */
@Composable
fun BackupPages(
    viewModel: BackupViewModel,
    /** What the gateway in use is called; null where there's none (the connect page). */
    gatewayName: String? = null,
    /** Notifications anywhere can be set up on this device. */
    pushAvailable: Boolean = !isDesktop,
    /**
     * Sets up something the restore left off, over the summary, which stays open under it: a switch turns on in
     * place, and a page or a question the caller opens is drawn over it. Null where Settings can't be opened yet.
     */
    onTurnBackOn: ((TurnBackOn) -> Unit)? = null,
    /** What of that is on by now (see [turnedBackOn]), which the summary shows as done. */
    turnedOn: Set<TurnBackOn> = emptySet(),
    /** The summary of a restore that wasn't undone was closed. */
    onRestored: () -> Unit = {},
) {
    val step by viewModel.step.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val saveName by viewModel.saveName.collectAsStateWithLifecycle()
    val save = rememberBackupFileSaver(viewModel::pendingBytes, viewModel::saveEnded)
    // Once per backup: a rotation while the Save dialog is open doesn't open a second one.
    LaunchedEffect(saveName) { saveName?.let { name -> if (viewModel.beginSave()) save(name) } }
    val notifications = rememberNotificationAccess()
    // Notifications were restored on and Android hasn't been asked to allow them: asked once, as the restore ends.
    LaunchedEffect(step) { if (viewModel.claimNotificationAsk() && !notifications.allowed) notifications.ask() }
    val restored by rememberUpdatedState(onRestored)
    val close = {
        val applied = (step as? BackupStep.Summary)?.undone == false
        viewModel.close()
        if (applied) restored()
    }
    BackupPageView(
        step = step,
        fields = remember(viewModel) { BackupFields(viewModel.passphrase, viewModel.confirm, viewModel.opening) },
        actions = BackupPageActions(
            onBack = { if (step is BackupStep.Summary) close() else viewModel.back() },
            onClose = close,
            onToggleExport = viewModel::toggleExportSection,
            onEncrypt = viewModel::setEncrypt,
            onExport = viewModel::export,
            onSubmitPassphrase = viewModel::submitPassphrase,
            onToggleRestore = viewModel::toggleRestoreSection,
            onRestore = viewModel::restore,
            onUndo = viewModel::undo,
            onOpenEntry = viewModel::openEntry,
            onDelete = viewModel::delete,
            onReload = viewModel::reloadGatewayList,
            onTurnBackOn = onTurnBackOn,
            onNotificationSettings = notifications.openSettings,
        ),
        gatewayName = gatewayName,
        pushAvailable = pushAvailable,
        canUndo = canUndo,
        notificationsAllowed = notifications.allowed,
        turnedOn = turnedOn,
    )
}

/** The text fields the pages type into, which outlive a rotation in the view model. */
internal class BackupFields(
    val passphrase: TextFieldState = TextFieldState(),
    val confirm: TextFieldState = TextFieldState(),
    val opening: TextFieldState = TextFieldState(),
)

/** What the pages' buttons do. */
internal class BackupPageActions(
    val onBack: () -> Unit = {},
    val onClose: () -> Unit = {},
    val onToggleExport: (String) -> Unit = {},
    val onEncrypt: (Boolean) -> Unit = {},
    val onExport: () -> Unit = {},
    val onSubmitPassphrase: () -> Unit = {},
    val onToggleRestore: (String) -> Unit = {},
    val onRestore: () -> Unit = {},
    val onUndo: () -> Unit = {},
    val onOpenEntry: (GatewayBackupEntry) -> Unit = {},
    val onDelete: (GatewayBackupEntry) -> Unit = {},
    val onReload: () -> Unit = {},
    val onTurnBackOn: ((TurnBackOn) -> Unit)? = null,
    val onNotificationSettings: () -> Unit = {},
)

/** The page for [step], stateless so previews can draw it. */
@Composable
internal fun BackupPageView(
    step: BackupStep,
    fields: BackupFields,
    actions: BackupPageActions,
    gatewayName: String? = null,
    pushAvailable: Boolean = !isDesktop,
    canUndo: Boolean = false,
    notificationsAllowed: Boolean = true,
    turnedOn: Set<TurnBackOn> = emptySet(),
) {
    // The shared rows look as they do in Settings, wherever the backup was opened from.
    LunaHermesLook {
        when (step) {
            BackupStep.Closed -> Unit
            is BackupStep.Export -> ExportPage(step, fields, actions, gatewayName)
            is BackupStep.Exported -> BackupPage(exportTitle(step.target), onBack = actions.onClose) {
                Outcome(
                    Glyphs.Archive,
                    if (step.target == BackupTarget.Gateway && gatewayName != null) stringResource(Res.string.backup_saved_gateway, gatewayName)
                    else stringResource(Res.string.backup_saved),
                ) { Button(stringResource(Res.string.app_done), onClick = actions.onClose, size = ButtonSize.Large) }
            }
            BackupStep.Opening -> BackupPage(stringResource(Res.string.backup_restore_title), onBack = actions.onBack) {
                FootedPage(
                    problem = null,
                    keys = { FootKey(stringResource(Res.string.common_cancel), onClick = actions.onBack, variant = ButtonVariant.Secondary) },
                ) {
                    LunaPageNote(stringResource(Res.string.backup_reading), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    LunaHermesSkeleton(rows = 3)
                }
            }
            is BackupStep.Failed -> BackupPage(stringResource(Res.string.backup_restore_title), onBack = actions.onBack) {
                Outcome(Glyphs.CircleAlert, stringResource(Res.string.moon_settings_backup_failed), backupFailureText(step.failure), failed = true) {
                    Button(stringResource(Res.string.chat_close), onClick = actions.onBack, variant = ButtonVariant.Secondary, size = ButtonSize.Large)
                }
            }
            is BackupStep.Passphrase -> PassphrasePage(step, fields.opening, actions)
            is BackupStep.Preview -> PreviewPage(step, actions)
            is BackupStep.Summary -> SummaryPage(step, actions, pushAvailable, canUndo, notificationsAllowed, turnedOn)
            is BackupStep.Gateway -> GatewayPage(step, actions)
        }
    }
}

@Composable
private fun exportTitle(target: BackupTarget): String =
    stringResource(if (target == BackupTarget.Gateway) Res.string.backup_to_gateway else Res.string.backup_export_title)

/** What to put in the backup, whether to lock it with a passphrase, and the key that makes it. */
@Composable
private fun ExportPage(form: BackupStep.Export, fields: BackupFields, actions: BackupPageActions, gatewayName: String?) {
    val typed = fields.passphrase.text.toString()
    val repeated = fields.confirm.text.toString()
    val problem = exportProblem(form.include, form.encrypt, typed, repeated)
    val toGateway = form.target == BackupTarget.Gateway
    BackupPage(exportTitle(form.target), onBack = actions.onClose) {
        FootedPage(
            problem = form.failure?.let { backupFailureText(it) },
            keys = {
                FootKey(
                    stringResource(if (toGateway) Res.string.backup_back_up else Res.string.backup_save),
                    onClick = actions.onExport,
                    enabled = problem == null,
                    loading = form.busy,
                )
            },
        ) {
            // First what no backup holds, and so what a restore will ask for.
            LunaPageNote(
                if (toGateway && gatewayName != null) stringResource(Res.string.backup_to_gateway_what, gatewayName)
                else stringResource(Res.string.backup_export_what),
            )
            LunaStack(spacing = 10.dp) {
                LunaGroup(title = null) {
                    form.sections.forEachIndexed { index, id ->
                        if (index > 0) Divider()
                        SwitchRow(
                            title = sectionName(id),
                            detail = sectionDetail(id),
                            checked = id in form.include,
                            onCheckedChange = { actions.onToggleExport(id) },
                            enabled = !form.busy,
                        )
                    }
                }
                // Something to put right, not a failure: it says why the key waits.
                if (problem == ExportProblem.NothingChosen) {
                    Text(
                        stringResource(Res.string.backup_nothing_chosen),
                        style = Theme[typography][bodySmall],
                        color = Theme[colors][eclipse],
                        modifier = Modifier.padding(horizontal = LunaRowInset),
                    )
                }
            }
            LunaStack(spacing = 10.dp) {
                LunaGroup(title = null) {
                    SwitchRow(
                        title = stringResource(Res.string.backup_encrypt),
                        detail = null,
                        checked = form.encrypt,
                        onCheckedChange = actions.onEncrypt,
                        enabled = !form.busy,
                    )
                }
                // What it means either way, whole. On a gateway the agent's own tools reach the folder, so a plain backup
                // there is said to be readable.
                val plain = stringResource(Res.string.backup_encrypt_off_detail)
                LunaPageNote(
                    when {
                        form.encrypt -> stringResource(Res.string.backup_encrypt_on_detail)
                        toGateway -> plain + " " + stringResource(Res.string.backup_encrypt_off_gateway)
                        else -> plain
                    },
                )
            }
            if (form.encrypt) {
                TextField(
                    state = fields.passphrase,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = LunaRowInset),
                    label = stringResource(Res.string.backup_passphrase),
                    password = true,
                    enabled = !form.busy,
                    supportingText = stringResource(Res.string.backup_passphrase_min, BACKUP_MIN_PASSPHRASE),
                    // Said once something is typed: an empty field isn't a mistake yet.
                    error = stringResource(Res.string.backup_passphrase_min, BACKUP_MIN_PASSPHRASE)
                        .takeIf { typed.isNotEmpty() && typed.length < BACKUP_MIN_PASSPHRASE },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                )
                TextField(
                    state = fields.confirm,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = LunaRowInset),
                    label = stringResource(Res.string.backup_passphrase_repeat),
                    password = true,
                    enabled = !form.busy,
                    error = stringResource(Res.string.backup_passphrase_mismatch).takeIf { repeated.isNotEmpty() && repeated != typed },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    onKeyboardAction = { closeKeyboard -> if (isDesktop) actions.onExport() else closeKeyboard() },
                )
            }
        }
    }
}

/** An encrypted backup: where it's from, which anyone may see, and the field for what opens it. */
@Composable
private fun PassphrasePage(step: BackupStep.Passphrase, field: TextFieldState, actions: BackupPageActions) {
    BackupPage(stringResource(Res.string.backup_restore_title), onBack = actions.onBack) {
        FootedPage(
            problem = null,
            keys = {
                FootKey(
                    stringResource(Res.string.sessions_open),
                    onClick = actions.onSubmitPassphrase,
                    enabled = field.text.isNotEmpty(),
                    loading = step.busy,
                )
            },
        ) {
            Origin(step.header)
            LunaPageNote(stringResource(Res.string.backup_encrypted_ask))
            TextField(
                state = field,
                modifier = Modifier.fillMaxWidth().padding(horizontal = LunaRowInset),
                label = stringResource(Res.string.backup_passphrase),
                password = true,
                enabled = !step.busy,
                autofocus = true,
                error = stringResource(Res.string.backup_wrong_passphrase).takeIf { step.wrong },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
                onKeyboardAction = { actions.onSubmitPassphrase() },
            )
        }
    }
}

/** What a backup would change here, part by part, before any of it does. */
@Composable
private fun PreviewPage(step: BackupStep.Preview, actions: BackupPageActions) {
    val preview = step.preview
    BackupPage(stringResource(Res.string.backup_restore_title), onBack = actions.onBack) {
        FootedPage(
            problem = null,
            keys = {
                FootKey(stringResource(Res.string.backup_restore), onClick = actions.onRestore, enabled = step.chosen.isNotEmpty(), loading = step.busy)
                FootKey(stringResource(Res.string.common_cancel), onClick = actions.onBack, variant = ButtonVariant.Ghost)
            },
        ) {
            Origin(preview.header)
            LunaPageNote(stringResource(Res.string.backup_restore_what))
            LunaGroup(title = null) {
                previewLines(preview).forEachIndexed { index, line ->
                    if (index > 0) Divider()
                    if (line.readable) {
                        SwitchRow(
                            title = sectionName(line.section),
                            detail = previewDetail(line),
                            checked = line.section in step.chosen,
                            onCheckedChange = { actions.onToggleRestore(line.section) },
                            enabled = !step.busy,
                        )
                    } else {
                        UnreadableRow(sectionName(line.section), previewDetail(line))
                    }
                    // Each address a restore would add, in full, before anything is added.
                    if (line.hosts.isNotEmpty()) {
                        Column(
                            Modifier.fillMaxWidth().padding(start = LunaRowInset, end = LunaRowInset, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            line.hosts.forEach { host ->
                                CopyableOnDesktop { Text(host, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary]) }
                            }
                        }
                    }
                }
            }
            NewerVersionNotes(unknownKeyCount(preview), preview.unknownSections)
        }
    }
}

/** A section that can't be read has nothing to switch: its name, quieter than the others', and why it stays out. */
@Composable
private fun UnreadableRow(name: String, reason: String) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = LunaRowInset, vertical = 12.dp).semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Text(name, style = lunaRowWords, color = Theme[colors][textSecondary])
        Text(reason, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
    }
}

@Composable
private fun previewDetail(line: PreviewLine): String = when {
    !line.readable -> stringResource(Res.string.backup_section_unreadable)
    line.section == SettingsSection.ID ->
        if (line.changes == 0) stringResource(Res.string.backup_settings_same)
        else pluralStringResource(Res.plurals.backup_settings_differ, line.changes, line.changes)
    line.section == GatewaysSection.ID ->
        if (line.changes == 0) stringResource(Res.string.backup_gateways_none_new)
        else pluralStringResource(Res.plurals.backup_gateways_to_add, line.changes, line.changes)
    line.section == WallpaperSection.ID ->
        stringResource(if (line.changes == 0) Res.string.backup_wallpaper_same else Res.string.backup_wallpaper_differs)
    else -> ""
}

/** What a newer version wrote that this one leaves out: its settings by count, its sections by name. */
@Composable
private fun NewerVersionNotes(unknownKeys: Int, unknownSections: List<String>) {
    val notes = listOfNotNull(
        if (unknownKeys > 0) pluralStringResource(Res.plurals.backup_newer_keys, unknownKeys, unknownKeys) else null,
        if (unknownSections.isNotEmpty()) stringResource(Res.string.backup_newer_sections, unknownSections.joinToString()) else null,
    )
    if (notes.isNotEmpty()) LunaPageNote(notes.joinToString("\n"))
}

/** What the restore did, then what's left for the user to do, then what a newer version had that this one can't use. */
@Composable
private fun SummaryPage(
    step: BackupStep.Summary,
    actions: BackupPageActions,
    pushAvailable: Boolean,
    canUndo: Boolean,
    notificationsAllowed: Boolean,
    turnedOn: Set<TurnBackOn>,
) {
    if (step.undone) {
        // The page no longer says that the backup is restored.
        BackupPage(stringResource(Res.string.backup_restore_title), onBack = actions.onClose) {
            Outcome(Glyphs.Undo2, stringResource(Res.string.backup_undone)) {
                Button(stringResource(Res.string.app_done), onClick = actions.onClose, size = ButtonSize.Large)
            }
        }
        return
    }
    val lists = summaryLists(step.summary, phone = !isDesktop, pushAvailable = pushAvailable)
    BackupPage(stringResource(Res.string.backup_summary_title), onBack = actions.onClose) {
        FootedPage(
            problem = null,
            keys = {
                FootKey(stringResource(Res.string.app_done), onClick = actions.onClose)
                if (canUndo) FootKey(stringResource(Res.string.sessions_undo), onClick = actions.onUndo, variant = ButtonVariant.Ghost, loading = step.busy)
            },
        ) {
            LunaGroup(title = null, flat = true) {
                lists.applied.forEach { (section, count) -> Line(appliedText(section, count), changed = count > 0) }
                if (lists.applied.isEmpty()) Line(stringResource(Res.string.backup_nothing_restored), changed = false)
            }
            LunaGroup(stringResource(Res.string.backup_skipped), flat = true) {
                lists.skipped.forEach { Line(skippedText(it), changed = false) }
            }
            if (step.summary.notificationPermissionWanted && !notificationsAllowed) {
                // What waits for the user now has a pane to itself.
                LunaGroup(title = null) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Line(stringResource(Res.string.backup_notifications_off), changed = true, tone = PhaseTone.NeedsYou)
                        // The key under the line, not beside it: its words are long in some languages.
                        Button(
                            stringResource(Res.string.backup_notification_settings),
                            onClick = actions.onNotificationSettings,
                            modifier = Modifier.padding(start = LunaRowInset + LunaMarkColumn + LunaMarkGap, end = LunaRowInset).heightIn(min = MinTouchTarget),
                            variant = ButtonVariant.Secondary,
                            size = ButtonSize.Small,
                        )
                    }
                }
            }
            if (lists.turnBackOn.isNotEmpty()) {
                val turnOn = actions.onTurnBackOn
                LunaStack(spacing = 10.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LunaGroupLabel(stringResource(Res.string.backup_turn_back_on))
                        LunaPageNote(stringResource(if (turnOn != null) Res.string.backup_turn_back_on_detail else Res.string.backup_turn_back_on_later))
                    }
                    LunaGroup(title = null) {
                        lists.turnBackOn.forEachIndexed { index, item ->
                            if (index > 0) Divider()
                            TurnBackOnRow(item, on = item in turnedOn, onTurnOn = turnOn)
                        }
                    }
                }
            }
            NewerVersionNotes(lists.unknownKeys, lists.unknownSections)
        }
    }
}

/**
 * One thing a restore did, behind a full moon, or left as it was ([changed] false), behind a dark one. The moon is level
 * with the first line however the words wrap.
 */
@Composable
private fun Line(words: String, changed: Boolean, tone: PhaseTone = if (changed) PhaseTone.Lit else PhaseTone.Quiet) {
    val style = lunaRowWords
    Row(Modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(LunaMarkGap)) {
        Box(Modifier.size(width = LunaMarkColumn, height = with(LocalDensity.current) { style.lineHeight.toDp() }), contentAlignment = Alignment.Center) {
            PhaseMark(if (changed) 1f else 0f, tone = tone)
        }
        Text(words, style = style, color = Theme[colors][if (changed) textColor else textSecondary], modifier = Modifier.weight(1f))
    }
}

/**
 * Something that was on in the backup and has to be set up again here: its name, and at its end the key that does it, or
 * "On" once it is. Without [onTurnOn], where Settings can't be opened yet, only the name.
 */
@Composable
private fun TurnBackOnRow(item: TurnBackOn, on: Boolean, onTurnOn: ((TurnBackOn) -> Unit)?) {
    val name = stringResource(
        when (item) {
            TurnBackOn.PhoneTools -> Res.string.settings_phone_tools
            TurnBackOn.PushAnywhere -> Res.string.settings_notifications_anywhere
            TurnBackOn.LiveUpdates -> Res.string.settings_live_updates
        },
    )
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = LunaRowInset, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, style = lunaRowWords, color = Theme[colors][textColor], modifier = Modifier.weight(1f))
        if (on) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PhaseMark(1f, size = 10.dp)
                Text(stringResource(Res.string.config_on), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            }
        } else if (onTurnOn != null) {
            Button(
                // Phone tools has a page of its own to set up; the other two are switches.
                stringResource(if (item == TurnBackOn.PhoneTools) Res.string.sessions_open else Res.string.common_turn_on),
                onClick = { onTurnOn(item) },
                modifier = Modifier.heightIn(min = MinTouchTarget),
                variant = ButtonVariant.Secondary,
                size = ButtonSize.Small,
            )
        }
    }
}

@Composable
private fun appliedText(section: String, count: Int): String = when (section) {
    SettingsSection.ID ->
        if (count == 0) stringResource(Res.string.backup_settings_unchanged)
        else pluralStringResource(Res.plurals.backup_settings_restored, count, count)
    GatewaysSection.ID ->
        if (count == 0) stringResource(Res.string.backup_gateways_none_added)
        else pluralStringResource(Res.plurals.backup_gateways_added, count, count)
    WallpaperSection.ID -> stringResource(if (count == 0) Res.string.backup_wallpaper_unchanged else Res.string.backup_wallpaper_restored)
    else -> section
}

/** Why [item] was left as it is here, in the user's terms. */
@Composable
private fun skippedText(item: SkippedItem): String {
    val key = item.key
    return when {
        item.reason == SkipReason.NoScreenLock -> stringResource(Res.string.backup_skip_no_screen_lock)
        item.reason == SkipReason.SectionFailed || key == null -> stringResource(Res.string.backup_skip_section, sectionName(item.section))
        else -> stringResource(Res.string.backup_skip_unreadable, key)
    }
}

/** The backups on the gateway, each of which can be opened or deleted. */
@Composable
private fun GatewayPage(step: BackupStep.Gateway, actions: BackupPageActions) {
    var asking by remember { mutableStateOf<GatewayBackupEntry?>(null) }
    val entries = step.entries
    val failure = step.failure
    BackupPage(stringResource(Res.string.backup_from_gateway_title), onBack = actions.onClose) {
        when {
            !entries.isNullOrEmpty() -> {
                val again: @Composable ColumnScope.() -> Unit = {
                    FootKey(stringResource(Res.string.app_try_again), onClick = actions.onReload, variant = ButtonVariant.Secondary, icon = Glyphs.RefreshCw)
                }
                FootedPage(problem = failure?.let { backupFailureText(it) }, keys = if (failure != null && step.deleting == null) again else null) {
                    LunaGroup(title = null, flat = true) {
                        entries.forEach { entry ->
                            EntryRow(
                                entry,
                                deleting = step.deleting == entry.path,
                                enabled = step.deleting == null,
                                onOpen = { actions.onOpenEntry(entry) },
                                onDelete = { asking = entry },
                            )
                        }
                    }
                }
            }
            // Without a list, what went wrong is all the page has to say.
            failure != null -> Outcome(Glyphs.CircleAlert, stringResource(Res.string.moon_settings_backup_list_failed), backupFailureText(failure), failed = true) {
                Button(stringResource(Res.string.app_try_again), onClick = actions.onReload, variant = ButtonVariant.Secondary, size = ButtonSize.Large, leadingIcon = Glyphs.RefreshCw)
            }
            entries == null -> {
                LunaPageNote(
                    stringResource(Res.string.backup_gateway_loading),
                    Modifier.padding(horizontal = LunaRowInset).semantics { liveRegion = LiveRegionMode.Polite },
                )
                ListSkeleton()
            }
            else -> Outcome(Glyphs.Archive, stringResource(Res.string.backup_gateway_empty), nothing = true)
        }
    }
    DeleteBackupDialog(
        asking?.takeIf { asked -> entries?.any { it.path == asked.path } == true },
        onDismiss = { asking = null },
        onDelete = actions.onDelete,
    )
}

/**
 * One backup on the gateway, which opens it. It leads with when it was made, as that tells two from the same device apart;
 * then the device, which also gives the row its world, and the size. The key at its end deletes it, as does Delete in the
 * menu of a long press or a right-click.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntryRow(entry: GatewayBackupEntry, deleting: Boolean, enabled: Boolean, onOpen: () -> Unit, onDelete: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    var menuOpen by remember { mutableStateOf(false) }
    var contextMenuOpen by remember { mutableStateOf(false) }
    val device = entry.deviceLabel()
    val moment = backupMoment(entry.madeAtMillis(), uses24HourClock())
    val delete = stringResource(Res.string.backup_delete)
    DropdownMenu(
        expanded = menuOpen,
        onExpandedChange = { menuOpen = it },
        items = {
            MenuAction(delete, Glyphs.Trash2, destructive = true) {
                menuOpen = false
                onDelete()
            }
        },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 66.dp)
                .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                .handCursor(enabled)
                .combinedClickable(
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onOpen,
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuOpen = true
                    },
                    onLongClickLabel = stringResource(Res.string.backup_actions_of, device),
                    interactionSource = null,
                    indication = rememberLunaPress(),
                )
                .then(if (isDesktop && enabled) Modifier.onSecondaryPress { contextMenuOpen = true } else Modifier)
                // The key brings its own room round its glyph, which is what ends on the page's margin.
                .padding(start = LunaRowInset, end = if (LocalDesktopLayout.current) 4.dp else 0.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                // While another is being deleted this one waits, and looks it.
                Modifier.weight(1f).alpha(if (enabled || deleting) 1f else WAITING_ALPHA),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                World(device, size = 42.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(moment.ifEmpty { device }, style = lunaRowWords, color = Theme[colors][textColor], maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(device.takeIf { moment.isNotEmpty() }, formatBytes(entry.size)).joinToString(),
                        style = Theme[typography][bodySmall],
                        color = Theme[colors][textTertiary],
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (deleting) {
                Box(Modifier.size(MinTouchTarget), contentAlignment = Alignment.Center) { Spinner(Modifier.size(18.dp)) }
            } else {
                IconButton(Glyphs.Trash2, contentDescription = delete, onClick = onDelete, enabled = enabled, tint = Theme[colors][textTertiary], iconSize = 20.dp)
            }
        }
        // A desktop's way to the same action: a right-click, with the menu at the pointer.
        RowContextMenu(contextMenuOpen, onDismiss = { contextMenuOpen = false }) {
            listOf(RowMenuItem(delete, Glyphs.Trash2, destructive = true, run = onDelete))
        }
    }
}

/** Asks before [entry] is deleted from the gateway, naming the device and the time it's from. */
@Composable
private fun DeleteBackupDialog(entry: GatewayBackupEntry?, onDismiss: () -> Unit, onDelete: (GatewayBackupEntry) -> Unit) {
    // Kept while the dialog fades out, so its words don't go blank.
    var shown by remember { mutableStateOf(entry) }
    if (entry != null) shown = entry
    val asked = shown ?: return
    val moment = backupMoment(asked.madeAtMillis(), uses24HourClock())
    Dialog(
        visible = entry != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.backup_delete_title),
        message = if (moment.isEmpty()) stringResource(Res.string.backup_delete_detail_undated, asked.deviceLabel())
        else stringResource(Res.string.backup_delete_detail, asked.deviceLabel(), moment),
        actions = {
            // They wrap where words run long, as the other questions' buttons do.
            LunaHermesActions(alignment = Alignment.End) {
                Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.sessions_delete), onClick = { onDismiss(); onDelete(asked) }, variant = ButtonVariant.Danger)
            }
        },
    )
}

/** Where a backup is from: the device, as a small world of its own, then its platform, the day it was made and the Luna that made it. */
@Composable
private fun Origin(header: BackupHeader) {
    val platform = platformName(header.platform)
    val device = header.device.ifBlank { platform }
    val facts = listOf(
        platform.takeIf { it != device }.orEmpty(),
        backupDay(header.madeAtMillis()).ifEmpty { header.createdAt },
        stringResource(Res.string.moon_settings_backup_made_with, header.appVersion),
    )
    Row(
        Modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 4.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        World(device, size = 48.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            CopyableOnDesktop { Text(device, style = Theme[typography][section], color = Theme[colors][textColor], maxLines = 3, overflow = TextOverflow.Ellipsis) }
            CopyableOnDesktop { Text(facts.filter { it.isNotBlank() }.joinToString(), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary]) }
        }
    }
}

/** A platform as its maker writes it; one this version doesn't know as the backup has it. */
internal fun platformName(platform: String): String = when (platform) {
    "android" -> "Android"
    "linux" -> "Linux"
    "macos" -> "macOS"
    "windows" -> "Windows"
    else -> platform
}

/** A section as Settings names what it holds. */
@Composable
internal fun sectionName(id: String): String = when (id) {
    SettingsSection.ID -> stringResource(Res.string.common_settings)
    GatewaysSection.ID -> stringResource(Res.string.gateways_title)
    WallpaperSection.ID -> stringResource(Res.string.settings_chat_background)
    else -> id
}

@Composable
private fun sectionDetail(id: String): String? = when (id) {
    SettingsSection.ID -> stringResource(Res.string.backup_section_settings_detail)
    GatewaysSection.ID -> stringResource(Res.string.backup_section_gateways_detail)
    else -> null
}

/** Why a backup step stopped, in the user's terms; the gateway's or the error's own words where it has some. */
@Composable
internal fun backupFailureText(failure: BackupFailure): String = when (failure) {
    is BackupFailure.Engine -> when (val error = failure.error) {
        BackupError.NotABackup -> stringResource(Res.string.backup_error_not_a_backup)
        BackupError.TooLarge -> stringResource(Res.string.backup_error_too_large)
        is BackupError.NewerVersion -> stringResource(Res.string.backup_error_newer)
        BackupError.PassphraseNeeded, BackupError.WrongPassphraseOrDamaged -> stringResource(Res.string.backup_wrong_passphrase)
        BackupError.PassphraseTooShort -> stringResource(Res.string.backup_passphrase_min, BACKUP_MIN_PASSPHRASE)
        BackupError.FilesNotForwarded -> stringResource(Res.string.backup_error_proxy)
        BackupError.TooLargeForGateway -> stringResource(Res.string.backup_error_too_large_gateway)
        is BackupError.Gateway -> error.message.takeIf { it.isNotBlank() }?.let { stringResource(Res.string.backup_error_gateway_said, it) }
            ?: stringResource(Res.string.backup_error_gateway)
    }
    is BackupFailure.File -> stringResource(
        when (failure.problem) {
            BackupFileProblem.DialogFailed -> Res.string.wallpaper_dialog_failed
            BackupFileProblem.TooLarge -> Res.string.backup_error_too_large
            BackupFileProblem.ReadFailed -> Res.string.backup_error_read
            BackupFileProblem.WriteFailed -> Res.string.backup_error_write
        },
    )
    is BackupFailure.Unexpected -> failure.message?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.backup_error_unexpected)
}

/**
 * All a step has to say, with the one [key] that goes on from there: under tonight's Moon when it went well, under an eclipse
 * when it [failed], and under a thin crescent when there is [nothing] yet. A screen reader says it as it appears.
 */
@Composable
private fun Outcome(
    icon: ImageVector,
    words: String,
    detail: String = "",
    failed: Boolean = false,
    nothing: Boolean = false,
    key: (@Composable () -> Unit)? = null,
) {
    Box(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        EmptyState(icon, words, detail, error = failed, moon = !failed && !nothing, action = key)
    }
}

/** A backup page's frame, which every step has: a small head with Back, and the rest of the room for [content]. */
@Composable
private fun BackupPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    PlatformBackHandler(enabled = true, onBack = onBack)
    ScreenScaffold(title, onBack = onBack, scrollable = false, content = content)
}

/** A row that waits for another's change, as the shared switches and buttons look while they can't be used. */
private const val WAITING_ALPHA = 0.45f
