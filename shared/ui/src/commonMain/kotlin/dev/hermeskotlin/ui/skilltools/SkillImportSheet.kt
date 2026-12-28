package dev.hermeskotlin.ui.skilltools

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.capabilities.HubScan
import dev.hermeskotlin.core.capabilities.HubSkill
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.skilltools.SkillImportApi
import dev.hermeskotlin.core.skilltools.SkillImportSupport
import dev.hermeskotlin.core.skilltools.SkillLink
import dev.hermeskotlin.core.skilltools.ZipSkillScan
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.icons.FileArchive
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Link
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.admin.AdminAsk
import dev.hermeskotlin.ui.admin.AdminAskSheet
import dev.hermeskotlin.ui.admin.AdminFold
import dev.hermeskotlin.ui.admin.AdminNotice
import dev.hermeskotlin.ui.admin.AdminOutcome
import dev.hermeskotlin.ui.admin.AdminRow
import dev.hermeskotlin.ui.admin.AdminSaid
import dev.hermeskotlin.ui.admin.AdminSheet
import dev.hermeskotlin.ui.admin.AdminSheetKey
import dev.hermeskotlin.ui.admin.AdminSheetWords
import dev.hermeskotlin.ui.admin.AdminViewModel
import dev.hermeskotlin.ui.backup.BackupFileProblem
import dev.hermeskotlin.ui.backup.rememberBackupFilePicker
import dev.hermeskotlin.ui.chat.LunaSheetCard
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetGroup
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** A link looked up or a zip scanned, before anything is installed. */
data class SkillImportState(
    val support: SkillImportSupport = SkillImportSupport(),
    val repo: SkillLink? = null,
    val repoSkills: List<HubSkill>? = null,
    val zip: ZipSkillScan? = null,
)

/**
 * Installing a skill from a link or a zip. A link becomes the hub's own identifier and opens in the hub's page, which
 * previews it and runs the gateway's security scan before Install; a zip (on a gateway with the import patch) is
 * scanned there and its findings shown before the user confirms.
 */
class SkillImportViewModel(private val api: SkillImportApi, diagnostics: DiagnosticsLog?) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(SkillImportState())
    val state: StateFlow<SkillImportState> = _state.asStateFlow()

    var onInstalled: () -> Unit = {}

    override fun reset() {
        _state.value = SkillImportState()
    }

    /** Asks what the gateway can import; a stock one can't say (404), which means links only. */
    override fun refresh() {
        val url = gateway ?: return
        val p = profile
        viewModelScope.launch {
            val support = (api.support(url, p) as? ApiResult.Success)?.value ?: SkillImportSupport()
            if (gateway == url && profile == p) _state.update { it.copy(support = support) }
        }
    }

    /** Lists the skills in a whole repo, where the gateway can. */
    fun lookUpRepo(link: SkillLink) {
        val repo = link.repo ?: return
        _state.update { it.copy(repo = link, repoSkills = null) }
        act("repo", { url, p -> api.repoSkills(url, p, repo) }) { skills -> _state.update { it.copy(repoSkills = skills) } }
    }

    fun scanZip(bytes: ByteArray) {
        _state.update { it.copy(zip = null) }
        act("zip-scan", { url, p -> api.scanZip(url, p, "skill.zip", bytes) }) { scan -> _state.update { it.copy(zip = scan) } }
    }

    fun installZip() {
        val scan = _state.value.zip ?: return
        if (scan.policy == "block") return
        act("zip-install", { url, p -> api.installZip(url, p, scan.token) }) {
            _state.update { it.copy(zip = null) }
            notify(AdminNotice(res = Res.string.st3_import_zip_installed, args = listOf(scan.name)))
            onInstalled()
        }
    }

    fun clear() = _state.update { it.copy(repo = null, repoSkills = null, zip = null) }
}

@Composable
internal fun SkillImportSheet(gateway: SavedGateway, profile: String?, onDismiss: () -> Unit, openInHub: (HubSkill) -> Unit, onInstalled: () -> Unit) {
    val model: SkillImportViewModel = koinViewModel(key = "st3-import-${profile ?: "default"}")
    LaunchedEffect(gateway, profile) {
        model.onInstalled = onInstalled
        model.unbind()
        model.bind(gateway.gatewayUrl, profile)
    }
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val link = remember { TextFieldState() }
    var badLink by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<BackupFileProblem?>(null) }
    val pickZip = rememberBackupFilePicker(onPicked = { bytes ->
        problem = null
        model.scanZip(bytes)
    }, onError = { problem = it })
    AdminSheet(
        // What it asks has a sheet of its own, in this one's place.
        of = state.takeIf { !asking }, onDismiss = onDismiss,
        keys = { shown ->
            if (shown.zip == null) {
                AdminSheetKey(stringResource(Res.string.st3_import_look_up), loading = busy == "repo", enabled = busy == null, onClick = {
                    val parsed = SkillLink.parse(link.text.toString())
                    badLink = parsed == null
                    when {
                        parsed == null -> Unit
                        parsed.wholeRepo && state.support.repoScan -> model.lookUpRepo(parsed)
                        else -> openInHub(parsed.asHubSkill())
                    }
                })
            } else {
                if (!shown.zip.asHubScan().blocked) {
                    AdminSheetKey(stringResource(Res.string.st3_import_zip_install), onClick = { asking = true }, loading = busy == "zip-install", enabled = busy == null)
                }
                AdminSheetKey(stringResource(Res.string.common_cancel), onClick = model::clear, variant = ButtonVariant.Ghost)
            }
        },
    ) { shown ->
        if (shown.zip != null) {
            ZipSkill(shown.zip)
        } else {
            LunaSheetTitle(stringResource(Res.string.st3_import_title))
            AdminSheetWords(stringResource(Res.string.st3_import_detail))
            TextField(
                link,
                modifier = Modifier.padding(start = LunaSheetCardEdge, end = LunaSheetCardEdge, top = 20.dp),
                label = stringResource(Res.string.st3_import_link),
                placeholder = "https://github.com/owner/repo/tree/main/skills/name",
                leadingIcon = Glyphs.Link,
                error = if (badLink) stringResource(Res.string.st3_import_bad_link) else null,
                supportingText = stringResource(Res.string.st3_import_link_hint),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri),
            )
            shown.repoSkills?.let { skills -> RepoSkills(skills, openInHub) }
            if (shown.support.zip) {
                val scanning = busy == "zip-scan"
                LunaSheetCard(Modifier.padding(top = 14.dp)) {
                    AdminRow(
                        stringResource(Res.string.st3_import_zip_pick), icon = Glyphs.FileArchive, enabled = busy == null, onClick = pickZip,
                        end = if (scanning) { { Spinner(Modifier.size(18.dp)) } } else null,
                    )
                }
            }
            problem?.let { AdminOutcome(problemWords(it), running = false, failed = true, modifier = Modifier.padding(horizontal = LunaSheetEdge, vertical = 6.dp)) }
        }
        notice?.let { AdminSaid(it, start = LunaSheetEdge) }
    }
    val zip = state.zip
    val ask = AdminAsk(
        stringResource(Res.string.st3_import_zip_install),
        stringResource(Res.string.st3_import_zip_ask, zip?.name.orEmpty(), zip?.verdict.orEmpty(), zip?.findings.orEmpty().size),
        stringResource(Res.string.st3_import_zip_install),
        destructive = !zip?.findings.isNullOrEmpty(),
        run = model::installZip,
    )
    AdminAskSheet(ask.takeIf { asking && zip != null }, onDismiss = { asking = false }) { asked ->
        asking = false
        asked.run()
    }
}

/** The skills a whole repository holds. Each opens on the hub's own page, where it is scanned before it can be installed. */
@Composable
private fun RepoSkills(skills: List<HubSkill>, onOpen: (HubSkill) -> Unit) {
    if (skills.isEmpty()) {
        Text(stringResource(Res.string.st3_import_repo_none), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 16.dp))
        return
    }
    LunaSheetGroup(stringResource(Res.string.moon_skills_import_found), Modifier.padding(top = 8.dp), count = skills.size) {
        for (skill in skills) AdminRow(skill.name, skill.description.trim(), onClick = { onOpen(skill) })
    }
}

/** A skill that came as a zip, as the hub shows one: its name, what the gateway's scan says of it and found in it, and its text. */
@Composable
private fun ZipSkill(zip: ZipSkillScan) {
    val scan = zip.asHubScan()
    LunaSheetTitle(zip.name, stringResource(Res.string.st3_import_zip_title))
    ScanVerdict(scan, Modifier.padding(horizontal = LunaSheetEdge))
    if (zip.findings.isNotEmpty()) ScanFindings(zip.findings, Modifier.padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 20.dp))
    if (zip.skillMd.isNotBlank()) {
        AdminFold(stringResource(Res.string.moon_skills_text), Modifier.padding(top = 10.dp), start = LunaSheetEdge) {
            Box(Modifier.padding(horizontal = LunaSheetEdge)) { MarkdownText(remember(zip) { skillReading(zip.skillMd, zip.name) }) }
        }
    }
}

private fun ZipSkillScan.asHubScan() = HubScan(name = name, verdict = verdict, summary = summary, policy = policy, policyReason = policyReason, findings = findings)

@Composable
private fun problemWords(problem: BackupFileProblem): String = stringResource(
    when (problem) {
        BackupFileProblem.DialogFailed -> Res.string.wallpaper_dialog_failed
        BackupFileProblem.TooLarge -> Res.string.moon_skills_zip_large
        BackupFileProblem.ReadFailed, BackupFileProblem.WriteFailed -> Res.string.backup_error_read
    },
)
