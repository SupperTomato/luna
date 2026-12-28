package dev.hermeskotlin.ui.memorybots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.memorybots.MemoryFile
import dev.hermeskotlin.core.memorybots.PendingListing
import dev.hermeskotlin.core.memorybots.PendingOrigin
import dev.hermeskotlin.core.memorybots.PendingSubsystem
import dev.hermeskotlin.core.memorybots.PendingWrite
import dev.hermeskotlin.core.memorybots.PendingWriteKind
import dev.hermeskotlin.core.memorybots.PendingWritesApi
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.RealMoon
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.title
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.admin.AdminAsk
import dev.hermeskotlin.ui.admin.AdminConfirmDialog
import dev.hermeskotlin.ui.admin.AdminConfirmState
import dev.hermeskotlin.ui.admin.AdminHint
import dev.hermeskotlin.ui.admin.AdminLoadError
import dev.hermeskotlin.ui.admin.AdminLoading
import dev.hermeskotlin.ui.admin.AdminNotice
import dev.hermeskotlin.ui.admin.AdminNoticeLine
import dev.hermeskotlin.ui.admin.AdminScaffold
import dev.hermeskotlin.ui.admin.AdminSessionExpiry
import dev.hermeskotlin.ui.admin.AdminViewModel
import dev.hermeskotlin.ui.admin.LunaHermesActions
import dev.hermeskotlin.ui.admin.LunaHermesCard
import dev.hermeskotlin.ui.admin.LunaHermesInset
import dev.hermeskotlin.ui.admin.LunaHermesLabel
import dev.hermeskotlin.ui.admin.LunaHermesTextInset
import dev.hermeskotlin.ui.admin.rememberAdminConfirm
import dev.hermeskotlin.ui.chat.DiffView
import dev.hermeskotlin.ui.chat.LunaChatSheet
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.rooms.Asked
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

data class PendingWritesState(
    /** Memory, then skills; null until read. */
    val listings: List<PendingListing>? = null,
    val loading: Boolean = false,
    val loadError: AdminNotice? = null,
    /** A skill write's diff being shown: its id and the gateway's diff text. */
    val diff: Pair<String, String>? = null,
) {
    val count: Int get() = listings.orEmpty().sumOf { it.items.size }
}

/**
 * The waiting-for-you list: memory and skill writes Hermes staged until someone approves them, read with the gateway's
 * own `/memory pending` and `/skills pending` and settled with `approve` or `reject` (each after a yes).
 */
class PendingWritesViewModel(private val api: PendingWritesApi, diagnostics: DiagnosticsLog?) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(PendingWritesState())
    val state: StateFlow<PendingWritesState> = _state.asStateFlow()

    override fun reset() {
        _state.value = PendingWritesState()
    }

    override fun refresh() {
        _state.update { it.copy(loading = true, loadError = null) }
        load({ _, p -> rpc { api.listAll(p) } }, onError = { e -> _state.update { it.copy(loading = false, loadError = e) } }) { listings ->
            _state.update { it.copy(listings = listings, loading = false) }
        }
    }

    fun approve(item: PendingWrite) = settle("approve:${item.id}", item.subsystem, item.id, approve = true)

    fun reject(item: PendingWrite) = settle("reject:${item.id}", item.subsystem, item.id, approve = false)

    fun approveAll(subsystem: PendingSubsystem) = settle("approve:all:${subsystem.command}", subsystem, "all", approve = true)

    fun rejectAll(subsystem: PendingSubsystem) = settle("reject:all:${subsystem.command}", subsystem, "all", approve = false)

    private fun settle(key: String, subsystem: PendingSubsystem, id: String, approve: Boolean) =
        actRpc(key, { _, p -> if (approve) api.approve(p, subsystem, id) else api.reject(p, subsystem, id) }) { outcome ->
            notify(AdminNotice(raw = outcome.text.ifBlank { null }, res = Res.string.mbots_pending_done.takeIf { outcome.text.isBlank() }, error = !outcome.ok))
            refresh()
        }

    fun showDiff(item: PendingWrite) = actRpc("diff:${item.id}", { _, p -> api.skillDiff(p, item.id).orEmpty() }) { text ->
        _state.update { it.copy(diff = item.id to text) }
    }

    fun closeDiff() = _state.update { it.copy(diff = null) }
}

/** How many writes wait, both queues together; null when it can't be told (not connected, an older gateway). */
suspend fun pendingWritesCount(api: PendingWritesApi, profile: String?): Int? =
    when (val r = AdminViewModel.rpc { api.listAll(profile) }) {
        is ApiResult.Success -> if (r.value.all { it.unsupported }) null else r.value.sumOf { it.items.size }
        else -> null
    }

/**
 * What waits for a yes, each on a pane of its own: what it would do, the sentence it would do it to, and the two answers.
 * The first is the one that is asked, so its yes is the page's lit key. Every answer is asked about once more.
 */
@Composable
internal fun PendingWritesPage(gateway: GatewayUrl, profile: String?, onBack: () -> Unit, onSessionExpired: () -> Unit, model: PendingWritesViewModel = koinViewModel()) {
    PlatformBackHandler(enabled = true, onBack = onBack)
    LaunchedEffect(gateway, profile) { model.bind(gateway, profile) }
    AdminSessionExpiry(model, onSessionExpired)
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val confirm = rememberAdminConfirm()
    AdminScaffold(stringResource(Res.string.mbots_pending_title), onBack, subtitle = profile, loading = state.loading, onRefresh = model::refresh) {
        val listings = state.listings
        if (listings == null) {
            state.loadError?.let { AdminLoadError(it, model::refresh) } ?: AdminLoading()
            return@AdminScaffold
        }
        AdminNoticeLine(notice)
        if (state.count == 0) {
            NothingWaiting(listings)
            return@AdminScaffold
        }
        AdminHint(stringResource(Res.string.moon_people_pending_intro))
        val first = listings.firstNotNullOfOrNull { it.items.firstOrNull() }
        listings.forEachIndexed { index, listing -> PendingQueue(PendingSubsystem.entries[index], listing, first, busy, confirm, model) }
    }
    Asked(state.diff) { (id, shown), open ->
        val write = state.listings.orEmpty().firstNotNullOfOrNull { listing -> listing.items.firstOrNull { it.id == id } }
        ChangesSheet(open, write?.target ?: id, shown, model::closeDiff)
    }
    AdminConfirmDialog(confirm)
}

/** What waits of one kind: its name and how many, each with its own answer, and past one a single answer to them all. */
@Composable
private fun PendingQueue(subsystem: PendingSubsystem, listing: PendingListing, first: PendingWrite?, busy: String?, confirm: AdminConfirmState, model: PendingWritesViewModel) {
    val name = stringResource(if (subsystem == PendingSubsystem.Memory) Res.string.mbots_pending_memory else Res.string.mbots_pending_skills)
    val count = listing.items.size
    Column(Modifier.fillMaxWidth()) {
        LunaHermesLabel(name, count = count.takeIf { it > 0 })
        if (count == 0) {
            AdminHint(stringResource(listing.quiet ?: Res.string.mbots_pending_none))
            return@Column
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listing.items.forEach { write -> key(write.id) { PendingWriteCard(write, write === first, busy, confirm, model) } }
        }
        if (count > 1) {
            val approve = stringResource(Res.string.mbots_pending_approve_all)
            val reject = stringResource(Res.string.mbots_pending_reject_all)
            val approveAsk = AdminAsk(approve, stringResource(Res.string.mbots_pending_approve_all_detail, count, name), approve) { model.approveAll(subsystem) }
            val rejectAsk = AdminAsk(reject, stringResource(Res.string.mbots_pending_reject_all_detail, count, name), reject, destructive = true) { model.rejectAll(subsystem) }
            LunaHermesActions(Modifier.padding(start = LunaHermesInset, end = LunaHermesInset, top = 14.dp)) {
                Button(approve, onClick = { confirm.ask(approveAsk) }, variant = ButtonVariant.Secondary, size = ButtonSize.Small, enabled = busy == null)
                Button(reject, onClick = { confirm.ask(rejectAsk) }, variant = ButtonVariant.Ghost, size = ButtonSize.Small, enabled = busy == null)
            }
        }
    }
}

/** Why nothing can wait in this queue; null when it's only empty. */
private val PendingListing.quiet: StringResource?
    get() = when {
        unsupported -> Res.string.mbots_pending_unsupported
        gateOff -> Res.string.mbots_pending_gate_off
        else -> null
    }

/**
 * Nothing to answer: tonight's Moon over the page's own words, as on any page that is all clear, and what would bring
 * something here or keeps it away. A block in the page, not an EmptyState, which scrolls by itself: inside a page that
 * scrolls too, it can't be measured.
 */
@Composable
private fun NothingWaiting(listings: List<PendingListing>) {
    val why = listings.mapNotNull { it.quiet }.distinct()
    Column(Modifier.fillMaxWidth().padding(horizontal = LunaHermesTextInset, vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RealMoon(112.dp, Modifier.padding(bottom = 14.dp))
        Text(stringResource(Res.string.mbots_waiting_none), style = Theme[typography][title], color = Theme[colors][text], modifier = Modifier.semantics { heading() })
        if (listings.any { !it.unsupported }) Text(stringResource(Res.string.moon_people_pending_clear), style = Theme[typography][body], color = Theme[colors][textSecondary])
        why.forEach { Text(stringResource(it), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary]) }
    }
}

/** One write: what it would do and where it came from in a quiet line, the words it is about, whole, and the answers to it. */
@Composable
private fun PendingWriteCard(write: PendingWrite, lit: Boolean, busy: String?, confirm: AdminConfirmState, model: PendingWritesViewModel) {
    val where = placeOf(write)
    val does = stringResource(whatItDoes(write), where)
    val from = stringResource(if (write.origin == PendingOrigin.Background) Res.string.mbots_pending_from_review else Res.string.mbots_pending_from_chat)
    LunaHermesCard {
        Column(Modifier.fillMaxWidth().padding(horizontal = LunaHermesInset, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("$does, $from", style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            CopyableOnDesktop {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    write.oldText?.let { old ->
                        // Struck through to the eye; read out it says that this is what was there.
                        val was = stringResource(Res.string.moon_people_pending_was, old)
                        Text(
                            old,
                            style = Theme[typography][body].copy(textDecoration = TextDecoration.LineThrough),
                            color = Theme[colors][textTertiary],
                            modifier = Modifier.semantics { contentDescription = was },
                        )
                    }
                    // The gateway's own gist where it doesn't say what is written.
                    val new = write.newText ?: write.summary.takeIf { write.oldText == null || write.kind == PendingWriteKind.Replace }
                    if (new != null) Text(new, style = Theme[typography][body], color = Theme[colors][text])
                }
            }
            val approve = stringResource(Res.string.mbots_pending_approve)
            val reject = stringResource(Res.string.mbots_pending_reject)
            val approveAsk = AdminAsk(approve, approveDetail(write, where), approve) { model.approve(write) }
            val rejectAsk = AdminAsk(reject, stringResource(Res.string.mbots_pending_reject_detail, where), reject, destructive = true) { model.reject(write) }
            LunaHermesActions(Modifier.padding(top = 6.dp)) {
                Button(
                    approve,
                    onClick = { confirm.ask(approveAsk) },
                    variant = if (lit) ButtonVariant.Primary else ButtonVariant.Secondary,
                    size = ButtonSize.Small,
                    enabled = busy == null,
                    loading = busy == "approve:${write.id}",
                )
                Button(
                    reject,
                    onClick = { confirm.ask(rejectAsk) },
                    variant = ButtonVariant.Ghost,
                    size = ButtonSize.Small,
                    enabled = busy == null,
                    loading = busy == "reject:${write.id}",
                )
                if (write.subsystem == PendingSubsystem.Skills) Button(
                    stringResource(Res.string.mbots_pending_show_changes),
                    onClick = { model.showDiff(write) },
                    variant = ButtonVariant.Ghost,
                    size = ButtonSize.Small,
                    enabled = busy == null,
                    loading = busy == "diff:${write.id}",
                )
            }
        }
    }
}

/** What saying yes to [write] does, to the place its name goes into. */
internal fun whatItDoes(write: PendingWrite): StringResource = when (write.subsystem) {
    PendingSubsystem.Skills -> if (write.kind == PendingWriteKind.Remove) Res.string.moon_people_pending_skill_gone else Res.string.moon_people_pending_skill
    PendingSubsystem.Memory -> when (write.kind) {
        PendingWriteKind.Add -> Res.string.moon_people_pending_adds
        PendingWriteKind.Remove -> Res.string.moon_people_pending_removes
        else -> Res.string.moon_people_pending_changes
    }
}

/** Where [write] goes: what the memory file is about, or the skill's name; its number when the gateway doesn't say which. */
@Composable
private fun placeOf(write: PendingWrite): String {
    val target = write.target
    if (write.subsystem == PendingSubsystem.Skills) return target ?: write.id
    val file = MemoryFile.entries.firstOrNull { it.statusKey == target }
    return if (file != null) memoryFileName(file) else target ?: stringResource(Res.string.mbots_pending_memory)
}

@Composable
private fun approveDetail(write: PendingWrite, where: String): String {
    val what = (write.newText ?: write.oldText ?: write.summary).lines().first().let { if (it.length > 160) it.take(160) + "…" else it }
    return when {
        write.subsystem == PendingSubsystem.Skills -> stringResource(Res.string.mbots_pending_approve_skill, write.summary.lines().first())
        write.kind == PendingWriteKind.Add -> stringResource(Res.string.mbots_pending_approve_add, what, where)
        write.kind == PendingWriteKind.Remove -> stringResource(Res.string.mbots_pending_approve_remove, what, where)
        else -> stringResource(Res.string.mbots_pending_approve_replace, where)
    }
}

/** What a write would change in the files of its [skill], line by line, or whatever else the gateway [shown] has to say about it. */
@Composable
private fun ChangesSheet(open: Boolean, skill: String, shown: String, onDismiss: () -> Unit) {
    // The gateway puts a title of its own over the lines.
    val lines = remember(shown) { shown.substringAfter("\n\n", shown).takeIf { diff -> diff.lines().any { it.startsWith("@@") || it.startsWith("+++") } } }
    LunaChatSheet(visible = open, onDismiss = onDismiss) {
        LunaSheetTitle(stringResource(Res.string.mbots_pending_changes), skill.takeIf { lines == null })
        if (lines != null) {
            // It names what it is of over its lines, and scrolls by itself.
            Box(Modifier.fillMaxWidth().weight(1f, fill = false).padding(horizontal = LunaSheetEdge)) { DiffView(lines, title = skill) }
        } else {
            SheetReading { CopyableOnDesktop { Text(shown, style = Theme[typography][code], color = Theme[colors][textSecondary]) } }
        }
    }
}
