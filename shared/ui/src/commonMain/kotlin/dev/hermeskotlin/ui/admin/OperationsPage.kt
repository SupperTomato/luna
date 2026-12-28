package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.hermeskotlin.designsystem.icons.BookOpen
import dev.hermeskotlin.designsystem.icons.Brain
import dev.hermeskotlin.designsystem.icons.CalendarClock
import dev.hermeskotlin.designsystem.icons.Cat
import dev.hermeskotlin.designsystem.icons.Cpu
import dev.hermeskotlin.designsystem.icons.Folder
import dev.hermeskotlin.designsystem.icons.GitBranch
import dev.hermeskotlin.designsystem.icons.GraduationCap
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.MessageCircle
import dev.hermeskotlin.designsystem.icons.MessagesSquare
import dev.hermeskotlin.designsystem.icons.Monitor
import dev.hermeskotlin.designsystem.icons.Plug
import dev.hermeskotlin.designsystem.icons.Puzzle
import dev.hermeskotlin.designsystem.icons.QrCode
import dev.hermeskotlin.designsystem.icons.RotateCcw
import dev.hermeskotlin.designsystem.icons.Route
import dev.hermeskotlin.designsystem.icons.ServerCog
import dev.hermeskotlin.designsystem.icons.SquareKanban
import dev.hermeskotlin.designsystem.icons.UserRound
import dev.hermeskotlin.core.admin.OpsArea
import dev.hermeskotlin.core.admin.OpsCatalog
import dev.hermeskotlin.core.admin.OpsField
import dev.hermeskotlin.core.admin.OpsInput
import dev.hermeskotlin.core.admin.OpsOperation
import dev.hermeskotlin.core.admin.OpsRunner
import dev.hermeskotlin.core.admin.adminPrettyText
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.JsonNull
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** What the last operation answered: which one, and the answer as text. */
data class OpsResult(val operation: OpsOperation, val text: String)

data class OpsUiState(val query: String = "", val result: OpsResult? = null)

/** The operations console: any catalogued route or method, run from a form the user fills and sends. */
class OpsViewModel(private val runner: OpsRunner, diagnostics: DiagnosticsLog?) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(OpsUiState())
    val state: StateFlow<OpsUiState> = _state.asStateFlow()

    override fun reset() {
        _state.update { it.copy(result = null) }
    }

    override fun refresh() = Unit

    fun search(query: String) = _state.update { it.copy(query = query) }

    fun run(op: OpsOperation, values: Map<String, String>) = act(op.signature, { url, p -> runner.run(url, p, op, values) }) { answer ->
        val text = if (answer == JsonNull) "" else answer.adminPrettyText()
        _state.update { it.copy(result = OpsResult(op, text)) }
        notify(AdminNotice(res = Res.string.gwa3_ops_ran, args = listOf(op.label)))
    }

    fun clearResult() = _state.update { it.copy(result = null) }

    companion object {
        /** The chip that leaves an optional choice unset. */
        const val UNSET = "—"

        /** A form's values as the console sends them: [UNSET] is no value. */
        fun cleaned(values: Map<String, String>): Map<String, String> = values.mapValues { (_, v) -> if (v == UNSET) "" else v }
    }
}

private val OpsArea.title: StringResource
    get() = when (this) {
        OpsArea.Gateway -> Res.string.gwa3_area_gateway
        OpsArea.Models -> Res.string.gwa3_area_models
        OpsArea.Plugins -> Res.string.gwa3_area_plugins
        OpsArea.Connections -> Res.string.gwa3_area_connections
        OpsArea.Memory -> Res.string.gwa3_area_memory
        OpsArea.Learning -> Res.string.gwa3_area_learning
        OpsArea.Library -> Res.string.gwa3_area_library
        OpsArea.Schedules -> Res.string.gwa3_area_schedules
        OpsArea.Projects -> Res.string.gwa3_area_projects
        OpsArea.Git -> Res.string.gwa3_area_git
        OpsArea.Boards -> Res.string.gwa3_area_boards
        OpsArea.Delegation -> Res.string.gwa3_area_delegation
        OpsArea.Messaging -> Res.string.gwa3_area_messaging
        OpsArea.Pairing -> Res.string.gwa3_area_pairing
        OpsArea.Profiles -> Res.string.gwa3_area_profiles
        OpsArea.Rooms -> Res.string.gwa3_area_rooms
        OpsArea.Display -> Res.string.gwa3_area_display
        OpsArea.Pets -> Res.string.gwa3_area_pets
        OpsArea.Recovery -> Res.string.gwa3_area_recovery
    }

/** The headings the console's areas are listed under, in order, named as the hub's own groups are. */
internal enum class OpsGroup(val title: StringResource) {
    Running(Res.string.luna_hermes_admin_running),
    Agent(Res.string.luna_hermes_admin_agent),
    Apps(Res.string.obsidian_workspace_ops_apps),
    Work(Res.string.obsidian_workspace_ops_work),
}

internal val OpsArea.group: OpsGroup
    get() = when (this) {
        OpsArea.Gateway, OpsArea.Display, OpsArea.Recovery -> OpsGroup.Running
        OpsArea.Models, OpsArea.Plugins, OpsArea.Memory, OpsArea.Learning, OpsArea.Delegation, OpsArea.Profiles, OpsArea.Pets -> OpsGroup.Agent
        OpsArea.Connections, OpsArea.Messaging, OpsArea.Pairing -> OpsGroup.Apps
        OpsArea.Library, OpsArea.Schedules, OpsArea.Projects, OpsArea.Git, OpsArea.Boards, OpsArea.Rooms -> OpsGroup.Work
    }

internal val OpsArea.icon: ImageVector
    get() = when (this) {
        OpsArea.Gateway -> Glyphs.ServerCog
        OpsArea.Models -> Glyphs.Cpu
        OpsArea.Plugins -> Glyphs.Puzzle
        OpsArea.Connections -> Glyphs.Plug
        OpsArea.Memory -> Glyphs.Brain
        OpsArea.Learning -> Glyphs.GraduationCap
        OpsArea.Library -> Glyphs.BookOpen
        OpsArea.Schedules -> Glyphs.CalendarClock
        OpsArea.Projects -> Glyphs.Folder
        OpsArea.Git -> Glyphs.GitBranch
        OpsArea.Boards -> Glyphs.SquareKanban
        OpsArea.Delegation -> Glyphs.Route
        OpsArea.Messaging -> Glyphs.MessageCircle
        OpsArea.Pairing -> Glyphs.QrCode
        OpsArea.Profiles -> Glyphs.UserRound
        OpsArea.Rooms -> Glyphs.MessagesSquare
        OpsArea.Display -> Glyphs.Monitor
        OpsArea.Pets -> Glyphs.Cat
        OpsArea.Recovery -> Glyphs.RotateCcw
    }

/**
 * The operations console: every route and method by the area it is in, or found by a word of it. Each row opens its form,
 * and what the gateway answers stands under the row that asked.
 */
@Composable
internal fun OperationsPage(gateway: GatewayUrl, profile: String?, onBack: () -> Unit, onSessionExpired: () -> Unit, model: OpsViewModel = koinViewModel()) {
    LaunchedEffect(gateway, profile) { model.bind(gateway, profile) }
    AdminSessionExpiry(model, onSessionExpired)
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val forms = rememberAdminForm()
    var openArea by rememberSaveable(gateway.toString()) { mutableStateOf<String?>(null) }
    // Which operation was sent last, by its signature: a refusal goes under its row as an answer does.
    var asked by rememberSaveable(gateway.toString()) { mutableStateOf<String?>(null) }
    val search = rememberTextFieldState(state.query)
    LaunchedEffect(search) { snapshotFlow { search.text.toString() }.collect(model::search) }
    val row: @Composable (OpsOperation) -> Unit = { op ->
        OperationRow(op, state.result?.takeIf { it.operation == op }, notice?.takeIf { it.error && asked == op.signature }, busy, forms, model, onAsk = { asked = op.signature })
    }
    AdminEntryOver(
        openArea?.let { n -> OpsArea.entries.firstOrNull { it.name == n } }, onClose = { openArea = null },
        entry = { area ->
            val ops = OpsCatalog.areas.firstOrNull { it.first == area }?.second.orEmpty()
            AdminScaffold(stringResource(area.title), onBack = { openArea = null }, subtitle = stringResource(Res.string.gwa3_ops_count, ops.size)) {
                LunaGroup(title = null, flat = true) { for (op in ops) row(op) }
            }
        },
    ) {
        AdminScaffold(stringResource(Res.string.gwa3_ops), onBack, subtitle = profile) {
            LunaHermesFind(search, stringResource(Res.string.gwa3_ops_search))
            if (state.query.isNotBlank()) {
                val found = OpsCatalog.search(state.query)
                if (found.isEmpty()) WorkspaceNothingFound(state.query)
                else LunaGroup(stringResource(Res.string.gwa3_ops_found, found.size), flat = true) { for ((_, op) in found.take(60)) row(op) }
            } else {
                for ((group, areas) in OpsCatalog.areas.inGroups(OpsGroup.entries) { it.first.group }) {
                    LunaGroup(stringResource(group.title), flat = true) {
                        for ((area, ops) in areas) AdminRow(stringResource(area.title), stringResource(Res.string.gwa3_ops_count, ops.size), icon = area.icon, onClick = { openArea = area.name })
                    }
                }
                AdminHint(stringResource(Res.string.gwa3_ops_intro))
            }
        }
    }
    AdminFormDialog(forms.form, forms::dismiss)
}

private const val OPS_MAX_LINES = 600

/** One operation: what it does, how it is called, and whether it changes anything. Its answer stands under it until it is cleared. */
@Composable
private fun OperationRow(op: OpsOperation, answer: OpsResult?, refusal: AdminNotice?, busy: String?, forms: AdminFormState, model: OpsViewModel, onAsk: () -> Unit) {
    val form = opsForm(op) { values ->
        onAsk()
        model.run(op, OpsViewModel.cleaned(values))
    }
    Column {
        AdminRow(
            op.label, op.signature, lineCode = true, more = stringResource(if (op.readOnly) Res.string.gwa3_ops_reads else Res.string.gwa3_ops_changes).replaceFirstChar { it.uppercase() },
            enabled = busy == null, end = if (busy == op.signature) { { Spinner(Modifier.size(18.dp)) } } else null, onClick = { forms.open(form) },
        )
        if (refusal != null) AdminSaid(refusal, start = LunaHermesInset)
        if (answer != null) {
            AdminOutcome(
                stringResource(if (op.confidential) Res.string.gwa3_ops_confidential else Res.string.gwadmin_action_done), running = false, failed = false,
                modifier = Modifier.padding(horizontal = LunaHermesInset, vertical = 4.dp),
            )
            AdminPrinted(answer.text.ifBlank { stringResource(Res.string.gwa3_ops_empty) }.lines().take(OPS_MAX_LINES), openAtFirst = true)
            Button(stringResource(Res.string.gwa3_clear), onClick = { model.clearResult() }, size = ButtonSize.Small, variant = ButtonVariant.Ghost)
        }
    }
}

/** The operation's fields as a form; its button sends it, so it's also the confirmation. */
@Composable
private fun opsForm(op: OpsOperation, onRun: (Map<String, String>) -> Unit): AdminForm {
    val message = listOfNotNull(
        op.signature,
        if (op.readOnly) stringResource(Res.string.gwa3_ops_reads_detail) else stringResource(Res.string.gwa3_ops_changes_detail),
        if (op.hostWide) stringResource(Res.string.gwa3_ops_host_wide) else null,
    ).joinToString("\n\n")
    val linesHint = stringResource(Res.string.gwa3_ops_hint_lines)
    val propsHint = stringResource(Res.string.gwa3_ops_hint_props)
    val fields = op.fields.map { field -> adminField(field, linesHint, propsHint) }
    return AdminForm(op.label, message, fields, if (op.readOnly) stringResource(Res.string.gwa3_run) else stringResource(Res.string.gwa3_ops_run_change), onRun)
}

private fun adminField(field: OpsField, linesHint: String, propsHint: String): AdminField {
    val unset = OpsViewModel.UNSET
    val options = when {
        field.options.isNotEmpty() -> (if (field.required) emptyList() else listOf(unset)) + field.options
        field.type == OpsInput.Boolean -> (if (field.required) emptyList() else listOf(unset)) + listOf("true", "false")
        else -> emptyList()
    }
    val multiline = field.type in setOf(OpsInput.Lines, OpsInput.Integers, OpsInput.Object, OpsInput.Array, OpsInput.Records, OpsInput.Properties, OpsInput.JsonValue, OpsInput.SecretObject, OpsInput.SecretProperties)
    val hint = when (field.type) {
        OpsInput.Lines, OpsInput.Integers -> linesHint
        OpsInput.Properties, OpsInput.SecretProperties -> propsHint
        OpsInput.Object, OpsInput.SecretObject -> "{ … }"
        OpsInput.Array, OpsInput.Records -> "[ … ]"
        OpsInput.Integer -> "0"
        OpsInput.Decimal -> "0.0"
        else -> null
    }
    return AdminField(
        key = field.key,
        label = "${field.label} (${field.key})",
        placeholder = hint,
        initial = field.initial.ifEmpty { if (options.isNotEmpty() && !field.required) unset else "" },
        password = field.sensitive && !multiline,
        required = field.required,
        multiline = multiline,
        options = options,
    )
}
