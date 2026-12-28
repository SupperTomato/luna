package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.hermeskotlin.core.admin.AdminActionStart
import dev.hermeskotlin.core.admin.AdminActionStatus
import dev.hermeskotlin.core.admin.CliExecApi
import dev.hermeskotlin.core.admin.CliExecResult
import dev.hermeskotlin.core.admin.GatewayHealth
import dev.hermeskotlin.core.admin.MaintenanceApi
import dev.hermeskotlin.core.admin.SystemStats
import dev.hermeskotlin.core.admin.UpdateCheck
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.SegmentedControl
import dev.hermeskotlin.designsystem.icons.Archive
import dev.hermeskotlin.designsystem.icons.CircleStop
import dev.hermeskotlin.designsystem.icons.Download
import dev.hermeskotlin.designsystem.icons.FileCog
import dev.hermeskotlin.designsystem.icons.FileText
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Pause
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.Ruler
import dev.hermeskotlin.designsystem.icons.ShieldCheck
import dev.hermeskotlin.designsystem.icons.Stethoscope
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** A background action this page started and follows: what it is, and its last status read. */
data class FollowedAction(val name: String, val actionId: String? = null, val status: AdminActionStatus? = null, val lostTrack: Boolean = false) {
    val running: Boolean get() = !lostTrack && (status?.running ?: true)
}

data class MaintenanceUiState(
    val health: GatewayHealth? = null,
    val stats: SystemStats? = null,
    val update: UpdateCheck? = null,
    val loadError: AdminNotice? = null,
    val loading: Boolean = false,
    val action: FollowedAction? = null,
    /** Where the last backup was written on the gateway. */
    val backupArchive: String? = null,
    /** A doctor fix run as `hermes …` from its result, and what it printed. */
    val remedyRun: Pair<String, CliExecResult>? = null,
)

class MaintenanceViewModel(
    private val api: MaintenanceApi,
    diagnostics: DiagnosticsLog?,
    /** Runs a doctor finding's `hermes …` fix; without it the fix is only shown. */
    private val cli: CliExecApi? = null,
    /** The app-wide restart that waits for live chats (RestartWait5.kt); without it Restart restarts at once. */
    private val restartWait: dev.hermeskotlin.core.admin.GatewayRestartWait5? = null,
) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(MaintenanceUiState())
    val state: StateFlow<MaintenanceUiState> = _state.asStateFlow()
    private var follow: Job? = null

    override fun reset() {
        follow?.cancel()
        _state.value = MaintenanceUiState()
    }

    override fun refresh() {
        _state.update { it.copy(loading = true, loadError = null) }
        load({ url, _ -> api.health(url) }, onError = { e -> _state.update { it.copy(loading = false, loadError = e) } }) { health ->
            _state.update { it.copy(health = health, loading = false) }
            readStats()
            checkUpdate(force = false)
        }
    }

    private fun readStats() {
        val url = gateway ?: return
        viewModelScope.launch {
            (api.systemStats(url) as? ApiResult.Success)?.value?.let { stats -> if (gateway == url) _state.update { it.copy(stats = stats) } }
        }
    }

    /** Asks whether a newer Hermes is out; [force] skips the gateway's day-long cache. */
    fun checkUpdate(force: Boolean) {
        if (force) {
            act("check", { url, p -> api.checkUpdate(url, p, true) }) { check -> _state.update { it.copy(update = check) } }
        } else {
            val url = gateway ?: return
            val p = profile
            viewModelScope.launch {
                (api.checkUpdate(url, p, false) as? ApiResult.Success)?.value?.let { check -> if (gateway == url) _state.update { it.copy(update = check) } }
            }
        }
    }

    fun startUpdate() = start("update") { url, _ -> api.startUpdate(url) }

    fun cancelUpdate() {
        val id = _state.value.action?.takeIf { it.name == MaintenanceApi.ACTION_UPDATE }?.actionId
        act("cancel-update", { url, _ -> api.cancelUpdate(url, id) }) { notify(AdminNotice(res = Res.string.gwadmin_update_cancel_sent)) }
    }

    fun setChannel(channel: String) =
        act("channel", { url, p -> api.setUpdateChannel(url, p, channel) }) {
            notify(AdminNotice(res = Res.string.gwadmin_update_channel_set, args = listOf(channel)))
            checkUpdate(force = true)
        }

    fun restart() = start("restart") { url, p -> api.restart(url, p) }

    /** Where the restart that waits for live chats is, app-wide; null without one. */
    val restartWaitState: StateFlow<dev.hermeskotlin.core.admin.RestartWait5State>? get() = restartWait?.state

    /** Restart: once no chat is mid-reply (RestartWait5.kt), or at once without the waiter. */
    fun restartWhenIdle() {
        val wait = restartWait ?: return restart()
        val url = gateway ?: return
        if (_state.value.action?.running == true) return
        wait.restartWhenIdle(url, profile)
    }

    /** Restart now: stops any wait and cuts the live chats off, as Restart always did (the page asked first). */
    fun restartNow() {
        gateway?.let { restartWait?.cancel(it) }
        restart()
    }

    /** Stops waiting; nothing was sent. */
    fun cancelRestartWait() {
        val url = gateway ?: return
        restartWait?.cancel(url)
        notify(AdminNotice(res = Res.string.rw5_cancelled))
    }

    /** Takes over a finished wait for this gateway: follows the restart it started, or says why there was none. */
    fun takeRestartWaitOutcome(outcome: dev.hermeskotlin.core.admin.RestartWait5State) {
        if (outcome !is dev.hermeskotlin.core.admin.RestartWait5State.ForGateway || outcome.gateway != gateway) return
        when (outcome) {
            is dev.hermeskotlin.core.admin.RestartWait5State.Started -> {
                if (_state.value.action?.running != true) {
                    _state.update { it.copy(action = FollowedAction(outcome.start.name.ifBlank { MaintenanceApi.ACTION_RESTART }, outcome.start.actionId)) }
                    followAction()
                }
            }
            is dev.hermeskotlin.core.admin.RestartWait5State.GaveUp ->
                notify(AdminNotice(res = Res.string.rw5_gave_up, args = listOf(outcome.live), error = true))
            is dev.hermeskotlin.core.admin.RestartWait5State.Failed ->
                if (outcome.sessionExpired) failure(dev.hermeskotlin.core.network.ApiResult.SessionExpired)
                else notify(AdminNotice(res = Res.string.rw5_failed, args = listOf(outcome.message), error = true))
            else -> return
        }
        restartWait?.clearOutcome()
    }

    fun drain(cancel: Boolean) =
        act("drain", { url, _ -> api.drain(url, cancel) }) {
            notify(AdminNotice(res = if (cancel) Res.string.gwadmin_drain_cancelled else Res.string.gwadmin_drain_started))
        }

    fun doctor() = start("doctor") { url, p -> api.doctor(url, p) }

    fun audit() = start("audit") { url, p -> api.securityAudit(url, p) }

    fun backup() = start("backup") { url, p -> api.backup(url, p) }

    fun promptSize() = start("prompt-size") { url, p -> api.promptSize(url, p) }

    fun dump() = start("dump") { url, p -> api.dump(url, p) }

    fun configMigrate() = start("config-migrate") { url, p -> api.configMigrate(url, p) }

    /** Whether a doctor finding's `hermes …` fix can be run from here. */
    val canRunHermes: Boolean get() = cli != null

    /** Runs `hermes [argv]` on the gateway (the page asked first) and keeps its output under the doctor's results. */
    fun runHermes(argv: List<String>) {
        val run = cli ?: return
        val line = (listOf("hermes") + argv).joinToString(" ")
        actRpc("remedy", { url, p -> run.run(url, p, argv) }) { result ->
            _state.update { it.copy(remedyRun = line to result) }
            notify(
                when {
                    result.blocked -> AdminNotice(raw = result.hint, error = true)
                    result.code == 0 -> AdminNotice(res = Res.string.gwadmin_action_done)
                    else -> AdminNotice(res = Res.string.gwadmin_action_failed, args = listOf(result.code.toString()), error = true)
                },
            )
        }
    }

    /** Starts a background action and follows its log until it ends. */
    private fun start(key: String, call: suspend (GatewayUrl, String?) -> ApiResult<AdminActionStart>) {
        if (_state.value.action?.running == true) return
        act(key, call) { started ->
            when {
                !started.ok -> notify(AdminNotice(raw = started.message ?: started.error, error = true))
                started.name.isBlank() -> notify(AdminNotice(res = Res.string.gwadmin_action_unnamed, error = true))
                else -> {
                    _state.update { it.copy(action = FollowedAction(started.name, started.actionId), backupArchive = started.archive ?: it.backupArchive) }
                    followAction()
                }
            }
        }
    }

    private fun followAction() {
        val url = gateway ?: return
        val p = profile
        follow?.cancel()
        follow = viewModelScope.launch {
            var misses = 0
            while (true) {
                val action = _state.value.action ?: return@launch
                when (val read = api.actionStatus(url, action.name, p, lines = if (action.name == MaintenanceApi.ACTION_DOCTOR) 2000 else 200, actionId = action.actionId)) {
                    is ApiResult.Success -> {
                        misses = 0
                        _state.update { it.copy(action = action.copy(status = read.value)) }
                        if (!read.value.running) {
                            notify(
                                if (read.value.exitCode == 0) AdminNotice(res = Res.string.gwadmin_action_done)
                                else AdminNotice(res = Res.string.gwadmin_action_failed, args = listOf(read.value.exitCode?.toString() ?: "?"), error = true),
                            )
                            if (action.name == MaintenanceApi.ACTION_UPDATE) checkUpdate(force = false)
                            return@launch
                        }
                    }
                    // A restart or an update takes the gateway down for a while: keep asking.
                    is ApiResult.Unavailable -> if (++misses > MAX_MISSES) {
                        _state.update { it.copy(action = action.copy(lostTrack = true)) }
                        notify(AdminNotice(res = Res.string.gwadmin_action_lost, error = true))
                        return@launch
                    }
                    else -> {
                        _state.update { it.copy(action = action.copy(lostTrack = true)) }
                        failure(read)?.let(::notify)
                        return@launch
                    }
                }
                delay(POLL_MS)
            }
        }
    }

    companion object {
        private const val POLL_MS = 1_500L

        /** Reads in a row that may fail while the gateway restarts: about three minutes. */
        private const val MAX_MISSES = 120
    }
}

/** What this page can have the gateway do, one row each; the update stands at the head of the page instead. */
internal enum class MaintenanceTask { Update, Restart, Drain, Resume, Doctor, Audit, Backup, PromptSize, Dump, ConfigMigrate }

/** The task the followed action called [name] is; null for one this app doesn't know, which has a place of its own. */
internal fun maintenanceTaskOf(name: String): MaintenanceTask? = when (name) {
    MaintenanceApi.ACTION_UPDATE -> MaintenanceTask.Update
    MaintenanceApi.ACTION_RESTART -> MaintenanceTask.Restart
    MaintenanceApi.ACTION_DOCTOR -> MaintenanceTask.Doctor
    MaintenanceApi.ACTION_AUDIT -> MaintenanceTask.Audit
    MaintenanceApi.ACTION_BACKUP -> MaintenanceTask.Backup
    MaintenanceApi.ACTION_PROMPT_SIZE -> MaintenanceTask.PromptSize
    MaintenanceApi.ACTION_DUMP -> MaintenanceTask.Dump
    MaintenanceApi.ACTION_CONFIG_MIGRATE -> MaintenanceTask.ConfigMigrate
    else -> null
}

/** What a run ended with, which stands under its own row already. */
private val RunEnded = setOf(Res.string.gwadmin_action_done, Res.string.gwadmin_action_failed, Res.string.gwadmin_action_lost)

/** What became of the restart that waited, which stands with it whatever was asked since. */
private val RestartWaited = setOf(Res.string.rw5_gave_up, Res.string.rw5_failed, Res.string.rw5_cancelled)

/**
 * Status and updates: which Hermes runs and whether a newer one is out, what the gateway can be asked to do, one row each
 * with how it went under it, then the computer it runs on, live while the page is in sight.
 */
@Composable
internal fun MaintenancePage(
    gateway: GatewayUrl,
    profile: String?,
    onBack: () -> Unit,
    onSessionExpired: () -> Unit,
    /** Opens another admin page: a doctor finding's fix may be on it. */
    onOpen: (AdminSection) -> Unit = {},
    model: MaintenanceViewModel = koinViewModel(),
) {
    LaunchedEffect(gateway, profile) { model.bind(gateway, profile) }
    AdminSessionExpiry(model, onSessionExpired)
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val confirm = rememberAdminConfirm()
    // Which row was asked last: the gateway's words go under that one.
    var asked by rememberSaveable { mutableStateOf<String?>(null) }
    AdminScaffold(stringResource(Res.string.gwadmin_maintenance), onBack, loading = state.loading, onRefresh = model::refresh) {
        val error = state.loadError
        if (state.health == null) {
            if (error != null) {
                AdminLoadError(error, model::refresh)
            } else {
                AdminStatementLoading()
                AdminRowsLoading()
            }
            return@AdminScaffold
        }
        val refused = state.remedyRun?.second?.takeIf { it.blocked }?.hint
        val said = notice?.takeUnless { it.res in RunEnded && (state.action != null || state.remedyRun != null) || it.raw != null && it.raw == refused }
        val saidOf = if (said?.res in RestartWaited) MaintenanceTask.Restart.name else asked
        val running = state.action?.running == true
        // A doctor run that ended is read into what it found, under its row.
        val examined = state.action?.takeIf { it.name == MaintenanceApi.ACTION_DOCTOR && it.status?.running == false }

        val task: @Composable (MaintenanceTask, ImageVector, String, String, String, () -> Unit) -> Unit = { which, icon, title, line, key, onClick ->
            AdminTask(
                icon, title, line,
                onClick = {
                    asked = which.name
                    onClick()
                },
                enabled = !running && busy == null,
                loading = busy == key && asked == which.name,
                action = state.action?.takeIf { maintenanceTaskOf(it.name) == which && it != examined },
                notice = said?.takeIf { saidOf == which.name },
                // These are run for what they print.
                readsOut = which == MaintenanceTask.Audit || which == MaintenanceTask.PromptSize || which == MaintenanceTask.Dump,
            )
        }

        if (saidOf == null) AdminNoticeLine(said)
        HermesNow(state, busy, confirm, model, said?.takeIf { saidOf == MaintenanceTask.Update.name }, onAsk = { asked = MaintenanceTask.Update.name })

        LunaGroup(stringResource(Res.string.gwadmin_section_gateway), flat = true) {
            // Restart waits for live chats; Restart now cuts them off (RestartWait5Section.kt).
            val waitState = model.restartWaitState?.collectAsStateWithLifecycle()?.value
            LaunchedEffect(waitState) { waitState?.let(model::takeRestartWaitOutcome) }
            RestartWait5Rows(
                waitState, gateway, running, busy, confirm, waits = model.restartWaitState != null,
                onRestart = model::restartWhenIdle, onRestartNow = model::restartNow, onCancel = model::cancelRestartWait,
                onAsk = { asked = MaintenanceTask.Restart.name },
                action = state.action?.takeIf { maintenanceTaskOf(it.name) == MaintenanceTask.Restart },
                notice = said?.takeIf { saidOf == MaintenanceTask.Restart.name },
            ) {
                val drain = stringResource(Res.string.gwadmin_drain)
                val drainAsk = AdminAsk(drain, stringResource(Res.string.gwadmin_drain_detail), drain) { model.drain(cancel = false) }
                task(MaintenanceTask.Drain, Glyphs.Pause, drain, stringResource(Res.string.moon_admin_task_drain), "drain") { confirm.ask(drainAsk) }
                val resume = stringResource(Res.string.gwadmin_drain_cancel)
                val resumeAsk = AdminAsk(resume, stringResource(Res.string.gwadmin_drain_cancel_detail), resume) { model.drain(cancel = true) }
                task(MaintenanceTask.Resume, Glyphs.Play, resume, stringResource(Res.string.moon_admin_task_resume), "drain") { confirm.ask(resumeAsk) }
            }
        }

        LunaGroup(stringResource(Res.string.obsidian_workspace_checks), flat = true) {
            task(MaintenanceTask.Doctor, Glyphs.Stethoscope, stringResource(Res.string.gwadmin_doctor), stringResource(Res.string.moon_admin_task_doctor), "doctor", model::doctor)
            if (examined != null) {
                DoctorResults(
                    examined, state.remedyRun, busy, confirm, model.canRunHermes, onOpen = onOpen,
                    onRunHermes = { argv ->
                        asked = MaintenanceTask.Doctor.name
                        model.runHermes(argv)
                    },
                )
            }
            task(MaintenanceTask.Audit, Glyphs.ShieldCheck, stringResource(Res.string.gwadmin_audit), stringResource(Res.string.moon_admin_task_audit), "audit", model::audit)
            val backup = stringResource(Res.string.gwadmin_backup)
            val backupAsk = AdminAsk(backup, stringResource(Res.string.gwadmin_backup_detail), backup, run = model::backup)
            task(MaintenanceTask.Backup, Glyphs.Archive, backup, stringResource(Res.string.moon_admin_task_backup), "backup") { confirm.ask(backupAsk) }
            state.backupArchive?.let { path ->
                Column(Modifier.padding(start = AdminIconWords - LunaHermesInset, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AdminHint(stringResource(Res.string.gwadmin_backup_where))
                    AdminCodeLine(path)
                }
            }
        }

        LunaGroup(stringResource(Res.string.luna_hermes_config_more), flat = true) {
            // Prompt size, the support dump and config migration: more `hermes` upkeep, each followed as the others are.
            task(MaintenanceTask.PromptSize, Glyphs.Ruler, stringResource(Res.string.gwa3_ops_prompt_size), stringResource(Res.string.moon_admin_task_prompt_size), "prompt-size", model::promptSize)
            task(MaintenanceTask.Dump, Glyphs.FileText, stringResource(Res.string.gwa3_ops_dump), stringResource(Res.string.moon_admin_task_dump), "dump", model::dump)
            val migrate = stringResource(Res.string.gwa3_ops_config_migrate)
            val migrateAsk = AdminAsk(migrate, stringResource(Res.string.gwa3_ops_config_migrate_detail), migrate, run = model::configMigrate)
            task(MaintenanceTask.ConfigMigrate, Glyphs.FileCog, migrate, stringResource(Res.string.moon_admin_task_migrate), "config-migrate") { confirm.ask(migrateAsk) }
        }
        // One a newer gateway names differently still has somewhere to show.
        state.action?.takeIf { maintenanceTaskOf(it.name) == null }?.let { action ->
            LunaGroup(stringResource(Res.string.gwadmin_section_output, action.name), flat = true) { AdminActionOutcome(action, start = LunaHermesInset) }
        }

        // The host every few seconds while this page is in sight, with a pause (GatewayEvents3HostStats.kt).
        GevLiveHostStats(gateway, profile, first = state.stats)
        HostExtrasSection(gateway)
    }
    AdminConfirmSheet(confirm)
}

/** Which Hermes runs, whether a newer one is out, and the key that brings it here, or how the host does where this gateway can't. */
@Composable
private fun HermesNow(state: MaintenanceUiState, busy: String?, confirm: AdminConfirmState, model: MaintenanceViewModel, notice: AdminNotice?, onAsk: () -> Unit) {
    val health = state.health ?: return
    val check = state.update
    val action = state.action?.takeIf { it.name == MaintenanceApi.ACTION_UPDATE }
    val updating = action?.running == true
    val name = stringResource(Res.string.moon_admin_hermes, health.displayVersion ?: health.version ?: "?")
    val version = listOfNotNull(name, health.commit?.take(7)?.let { "($it)" }).joinToString(" ")
    val known = check != null && (check.updateAvailable || check.behind == 0 || check.message.isNullOrBlank())
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        AdminStatement(
            when {
                !health.ok -> stringResource(Res.string.moon_admin_unwell)
                updating -> stringResource(Res.string.moon_admin_updating)
                !known -> name
                check?.updateAvailable == true -> stringResource(Res.string.moon_admin_newer)
                else -> stringResource(Res.string.gwadmin_update_current)
            },
            listOfNotNull(
                version.takeIf { known || updating || !health.ok },
                if (check == null) stringResource(Res.string.gwadmin_update_checking) else null,
                check?.takeIf { it.updateAvailable }?.behind?.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.moon_admin_behind, it, it) },
                check?.message,
            ).filter { it.isNotBlank() }.joinToString(", "),
        )
        val checkNow: @Composable (ButtonVariant) -> Unit = { variant ->
            Button(
                stringResource(Res.string.gwadmin_update_check),
                onClick = {
                    onAsk()
                    model.checkUpdate(force = true)
                },
                variant = variant, leadingIcon = Glyphs.RefreshCw, enabled = busy == null, loading = busy == "check",
            )
        }
        LunaHermesActions(Modifier.padding(horizontal = LunaHermesInset)) {
            when {
                updating -> {
                    val stop = stringResource(Res.string.gwadmin_update_cancel)
                    val ask = AdminAsk(stop, stringResource(Res.string.gwadmin_update_cancel_detail), stop, destructive = true, run = model::cancelUpdate)
                    Button(
                        stop,
                        onClick = {
                            onAsk()
                            confirm.ask(ask)
                        },
                        variant = ButtonVariant.Secondary, leadingIcon = Glyphs.CircleStop, enabled = busy == null,
                    )
                }
                check?.updateAvailable == true && check.canApply -> {
                    val update = stringResource(Res.string.gwadmin_update_now)
                    val ask = AdminAsk(update, stringResource(Res.string.gwadmin_update_now_detail), update, run = model::startUpdate)
                    Button(
                        update,
                        onClick = {
                            onAsk()
                            confirm.ask(ask)
                        },
                        leadingIcon = Glyphs.Download, enabled = busy == null && state.action?.running != true, loading = busy == "update",
                    )
                    checkNow(ButtonVariant.Ghost)
                }
                else -> checkNow(ButtonVariant.Secondary)
            }
        }
        if (action != null) AdminActionOutcome(action, start = LunaHermesInset)
        if (notice != null) AdminSaid(notice, start = LunaHermesInset)
        if (check != null && check.commits.isNotEmpty()) {
            AdminFold(pluralStringResource(Res.plurals.moon_admin_changes, check.commits.size, check.commits.size)) {
                AdminWell(check.commits.map { "${it.sha.take(7)}  ${it.summary}" })
            }
        }
        val command = check?.updateCommand
        if (check != null && !check.canApply && !command.isNullOrBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AdminHint(stringResource(Res.string.gwadmin_update_command))
                AdminCodeLine(command)
            }
        }
        if (check?.channelSelectable == true) {
            // One of three, so it reads as a choice rather than as three things to do. Each still asks first.
            val asks = MaintenanceApi.UPDATE_CHANNELS.associateWith { channel ->
                val title = stringResource(Res.string.gwadmin_update_channel, channel)
                AdminAsk(title, stringResource(Res.string.gwadmin_update_channel_detail, channel), title) { model.setChannel(channel) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminHint(stringResource(Res.string.moon_admin_channel))
                SegmentedControl<String?>(
                    MaintenanceApi.UPDATE_CHANNELS,
                    selected = check.channel,
                    onSelect = { channel ->
                        if (channel != null && channel != check.channel) {
                            onAsk()
                            confirm.ask(asks.getValue(channel))
                        }
                    },
                    optionLabel = { it.orEmpty() },
                    modifier = Modifier.padding(horizontal = LunaHermesInset),
                    enabled = busy == null,
                )
            }
        }
    }
}
