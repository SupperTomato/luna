package dev.hermeskotlin.ui.agents4

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.agents4.ForgetTopic
import dev.hermeskotlin.core.agents4.ForgetTopicBot
import dev.hermeskotlin.core.agents4.ForgetTopicReport
import dev.hermeskotlin.core.agents4.ForgetTopicResult
import dev.hermeskotlin.core.agents4.RememberedEntry
import dev.hermeskotlin.core.bots.BotsApi
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Check
import dev.hermeskotlin.designsystem.icons.CircleAlert
import dev.hermeskotlin.designsystem.icons.Eraser
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Info
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.ui.admin.AdminHint
import dev.hermeskotlin.ui.admin.AdminNotice
import dev.hermeskotlin.ui.admin.AdminNoticeLine
import dev.hermeskotlin.ui.admin.AdminScaffold
import dev.hermeskotlin.ui.admin.LunaHermesActions
import dev.hermeskotlin.ui.admin.LunaHermesInset
import dev.hermeskotlin.ui.admin.LunaHermesNotice
import dev.hermeskotlin.ui.admin.LunaHermesTone
import dev.hermeskotlin.ui.chat.lineHeightDp
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaLinkRow
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.SwitchRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** "Forget a topic" on a profile's Memory page (admin/MemoryPage.kt): opens the page over the app. */
@Composable
internal fun ForgetTopicEntry(gateway: GatewayUrl, profile: String?) {
    LunaGroup(stringResource(Res.string.ag4_forget_section), flat = true) {
        LunaLinkRow(stringResource(Res.string.ag4_forget_title), null, Glyphs.Eraser, onClick = { Agents4Pages.open(Agents4Page.ForgetTopic(gateway, profile)) })
    }
}

/** Where a search stands, and what came back. */
internal data class ForgetTopicUi(
    val searching: Boolean = false,
    val result: ForgetTopicResult? = null,
    val picked: Set<String> = emptySet(),
    val forgetting: Boolean = false,
    val report: ForgetTopicReport? = null,
    val error: String? = null,
) {
    /** The ticked entries, in the list's order. */
    val pickedEntries: List<RememberedEntry> get() = result?.matches.orEmpty().filter { it.key in picked }
}

/** An entry's key in the picked set: one bot's memory id (ids repeat across bots). */
internal val RememberedEntry.key: String get() = "${profile.orEmpty()}|$id"

/**
 * Search everything the bots remember about one topic, tick what to forget, and remove exactly those entries. Nothing
 * goes before the question that lists every ticked entry by bot and text, and its own Forget button.
 */
@Composable
internal fun ForgetTopicPage(gateway: GatewayUrl, profile: String?, onBack: () -> Unit) {
    // Dispose the old scope too: a stale confirm must not dispatch for the previous owner.
    androidx.compose.runtime.key(gateway, profile) { ScopedForgetTopicPage(gateway, profile, onBack) }
}

@Composable
private fun ScopedForgetTopicPage(gateway: GatewayUrl, profile: String?, onBack: () -> Unit) {
    val koin = remember { runCatching { KoinPlatform.getKoinOrNull() }.getOrNull() }
    val forget = remember(koin) { koin?.getOrNull<ForgetTopic>() }
    val bots = remember(koin) { koin?.getOrNull<BotsApi>() }
    val query = rememberTextFieldState()
    var everyBot by remember { mutableStateOf(true) }
    var ui by remember { mutableStateOf(ForgetTopicUi()) }
    var asking by remember { mutableStateOf<List<RememberedEntry>?>(null) }
    val scope = rememberCoroutineScope()
    val hermes = stringResource(Res.string.ag4_forget_hermes)
    fun search() {
        val topic = query.text.toString()
        if (forget == null || topic.isBlank() || asking != null || ui.searching || ui.forgetting) return
        ui = ForgetTopicUi(searching = true)
        scope.launch {
            ui = try {
                val targets = forgetTopicTargets(bots, profile, everyBot, hermes)
                ForgetTopicUi(result = forget.search(gateway, targets, topic))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ForgetTopicUi(error = e.message ?: "")
            }
        }
    }
    ForgetTopicView(
        query = query,
        everyBot = everyBot,
        onEveryBot = { everyBot = it },
        ui = ui,
        onSearch = { search() },
        onToggle = { entry -> ui = ui.copy(picked = if (entry.key in ui.picked) ui.picked - entry.key else ui.picked + entry.key) },
        onAll = { all -> ui = ui.copy(picked = if (all) ui.result?.matches.orEmpty().mapTo(HashSet()) { it.key } else emptySet()) },
        onForget = { if (!ui.forgetting && asking == null) asking = ui.pickedEntries },
        onBack = onBack,
    )
    val going = asking
    ForgetTopicConfirm(
        entries = going.orEmpty(),
        onDismiss = { if (asking === going) asking = null },
        onConfirm = {
            if (going == null || asking !== going || ui.forgetting || going != ui.pickedEntries || going.any { !it.guarded }) return@ForgetTopicConfirm
            asking = null
            val f = forget ?: return@ForgetTopicConfirm
            ui = ui.copy(forgetting = true)
            scope.launch {
                val report = f.forgetReviewed(gateway, going)
                // Memory ids are positions plus text: read again, so what's left is listed as it is now.
                val again = runCatching { f.search(gateway, forgetTopicTargets(bots, profile, everyBot, hermes), query.text.toString()) }.getOrNull()
                ui = ForgetTopicUi(result = again, report = report)
            }
        },
    )
}

/** The bots to search: every bot on the gateway, or only [profile]'s. The launch profile is null. */
internal suspend fun forgetTopicTargets(bots: BotsApi?, profile: String?, everyBot: Boolean, hermesLabel: String): List<ForgetTopicBot> {
    val own = ForgetTopicBot(profile, profile ?: hermesLabel)
    if (!everyBot || bots == null) return listOf(own)
    val roster = runCatching { bots.roster().bots }.getOrNull() ?: return listOf(own)
    return roster.map { bot -> ForgetTopicBot(if (bot.isDefault) null else bot.name, bot.label) }.ifEmpty { listOf(own) }
}

/**
 * The page as drawn, apart from its reads, so snapshots can draw it from sample data: what to look for, then what was
 * found, all on the page itself. The lit key is Search until there is something to forget, and Forget from then on.
 */
@Composable
internal fun ForgetTopicView(
    query: TextFieldState,
    everyBot: Boolean,
    onEveryBot: (Boolean) -> Unit,
    ui: ForgetTopicUi,
    onSearch: () -> Unit,
    onToggle: (RememberedEntry) -> Unit,
    onAll: (Boolean) -> Unit,
    onForget: () -> Unit,
    onBack: () -> Unit,
) {
    val matches = ui.result?.matches.orEmpty()
    AdminScaffold(stringResource(Res.string.ag4_forget_title), onBack, loading = ui.searching || ui.forgetting) {
        AdminHint(stringResource(Res.string.ag4_forget_hint))
        LunaGroup(stringResource(Res.string.ag4_forget_topic), flat = true) {
            TextField(
                query,
                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
                placeholder = stringResource(Res.string.ag4_forget_placeholder),
                leadingIcon = Glyphs.Search,
                clearable = true,
                onKeyboardAction = { onSearch() },
            )
        }
        LunaGroup(null) {
            SwitchRow(
                stringResource(Res.string.ag4_forget_every_bot),
                stringResource(Res.string.ag4_forget_every_bot_detail),
                checked = everyBot,
                onCheckedChange = onEveryBot,
            )
        }
        Button(
            stringResource(Res.string.ag4_forget_search),
            onClick = onSearch,
            modifier = Modifier.padding(horizontal = LunaHermesInset),
            variant = if (matches.isEmpty()) ButtonVariant.Primary else ButtonVariant.Secondary,
            enabled = !ui.searching && !ui.forgetting,
        )
        ui.report?.let { AdminNoticeLine(AdminNotice(raw = reportWords(it), error = it.refused.isNotEmpty())) }
        ui.error?.let { AdminNoticeLine(AdminNotice(raw = it.ifBlank { stringResource(Res.string.pt4_didnt_work) }, error = true)) }
        val result = ui.result ?: return@AdminScaffold
        if (result.unreadable.isNotEmpty()) {
            LunaHermesNotice(Glyphs.CircleAlert, stringResource(Res.string.ag4_forget_unreadable, result.unreadable.joinToString(", ")), LunaHermesTone.Warn)
        }
        if (matches.isEmpty()) {
            AdminHint(stringResource(Res.string.ag4_forget_none))
            return@AdminScaffold
        }
        if (matches.any { !it.guarded }) LunaHermesNotice(Glyphs.Info, stringResource(Res.string.mem86_update), LunaHermesTone.Info)
        LunaGroup(stringResource(Res.string.ag4_forget_found, matches.size), flat = true) {
            for (entry in matches) EntryRow(entry, picked = entry.key in ui.picked, onToggle = { onToggle(entry) })
            LunaHermesActions(Modifier.padding(start = LunaHermesInset, end = LunaHermesInset, top = 14.dp)) {
                Button(
                    stringResource(Res.string.ag4_forget_button, ui.picked.size),
                    onClick = onForget,
                    leadingIcon = Glyphs.Eraser,
                    enabled = ui.picked.isNotEmpty() && ui.pickedEntries.all { it.guarded } && !ui.forgetting,
                    loading = ui.forgetting,
                )
                val all = ui.picked.size == matches.size
                Button(
                    stringResource(if (all) Res.string.ag4_forget_none_picked else Res.string.ag4_forget_all),
                    onClick = { onAll(!all) },
                    variant = ButtonVariant.Ghost,
                )
            }
        }
    }
}

/** What went, and what the gateway kept, each with its reason. */
@Composable
private fun reportWords(report: ForgetTopicReport): String =
    if (report.refused.isEmpty()) stringResource(Res.string.ag4_forget_done, report.removed)
    else stringResource(
        Res.string.ag4_forget_done_some,
        report.removed,
        report.refused.joinToString("; ") { (entry, why) -> "${entry.botLabel}: ${entry.title}" + if (why.isNotBlank()) " ($why)" else "" },
    )

/** One remembered thing in full, as it is what would go, then whose memory it is in. The whole row ticks it. */
@Composable
private fun EntryRow(entry: RememberedEntry, picked: Boolean, onToggle: () -> Unit) {
    val state = stringResource(if (picked) Res.string.ag4_forget_ticked else Res.string.ag4_forget_unticked)
    val style = Theme[typography][body]
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .toggleable(value = picked, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics { stateDescription = state }
            .padding(horizontal = LunaHermesInset, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
    ) {
        // Level with the first line, however many there are.
        Box(Modifier.width(LunaMarkColumn).padding(top = ((style.lineHeightDp() - TICK) / 2).coerceAtLeast(0.dp)), contentAlignment = Alignment.TopCenter) { Tick(picked) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(entry.body.trim(), style = style, color = Theme[colors][text])
            Text(
                stringResource(if (entry.source == "profile") Res.string.moon_work_about_you else Res.string.moon_work_kept_in_mind, entry.botLabel),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textTertiary],
            )
        }
    }
}

/** A row's tick, drawn as Home draws the one of a picked chat. The row says how it stands. */
@Composable
private fun Tick(on: Boolean) {
    if (on) {
        Box(Modifier.size(TICK).background(Theme[colors][accent], CircleShape), contentAlignment = Alignment.Center) {
            UnstyledIcon(Glyphs.Check, contentDescription = null, tint = Theme[colors][onAccent], modifier = Modifier.size(14.dp))
        }
    } else {
        Box(Modifier.size(TICK).border(1.5.dp, Theme[colors][textMuted], CircleShape))
    }
}

private val TICK = 23.dp

/** The question before anything goes: every ticked entry in full with whose it is, and Forget. */
@Composable
internal fun ForgetTopicConfirm(entries: List<RememberedEntry>, onDismiss: () -> Unit, onConfirm: () -> Unit, inPlace: Boolean = false) {
    var shown by remember { mutableStateOf(entries) }
    if (entries.isNotEmpty()) shown = entries
    if (shown.isEmpty()) return
    val title = stringResource(Res.string.ag4_forget_confirm_title, shown.size)
    val message = stringResource(Res.string.ag4_forget_confirm_detail)
    val actions: @Composable RowScope.() -> Unit = {
        LunaHermesActions(alignment = Alignment.End) {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.ag4_forget_confirm), onClick = onConfirm, variant = ButtonVariant.Danger, size = ButtonSize.Small)
        }
    }
    val content: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.fillMaxWidth().heightIn(max = 260.dp).verticalScrollWithBar(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            for (entry in shown) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(entry.body.trim(), style = Theme[typography][bodySmall], color = Theme[colors][text])
                    Text(entry.botLabel, style = Theme[typography][caption], color = Theme[colors][textTertiary])
                }
            }
        }
    }
    if (inPlace) DialogCard(title, message, actions = actions, content = content)
    else Dialog(visible = entries.isNotEmpty(), onDismissRequest = onDismiss, title = title, message = message, actions = actions, content = content)
}
