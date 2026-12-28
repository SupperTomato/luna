package dev.hermeskotlin.ui.memorybots

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.MemoryStatus
import dev.hermeskotlin.core.config.ConfigApi
import dev.hermeskotlin.core.config.configPatch
import dev.hermeskotlin.core.config.with
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.memorybots.ChatReviews
import dev.hermeskotlin.core.memorybots.LearningSetting
import dev.hermeskotlin.core.memorybots.MemoryFile
import dev.hermeskotlin.core.memorybots.MemoryFill
import dev.hermeskotlin.core.memorybots.PendingWritesApi
import dev.hermeskotlin.core.memorybots.memoryProviderOf
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.components.DropdownMenu
import dev.hermeskotlin.designsystem.components.MenuChoice
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Ban
import dev.hermeskotlin.designsystem.icons.Eraser
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Inbox
import dev.hermeskotlin.designsystem.icons.Repeat
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.warning
import dev.hermeskotlin.ui.admin.AdminCardLoading
import dev.hermeskotlin.ui.admin.AdminNotice
import dev.hermeskotlin.ui.admin.AdminNoticeLine
import dev.hermeskotlin.ui.admin.AdminValueRow
import dev.hermeskotlin.ui.admin.AdminViewModel
import dev.hermeskotlin.ui.admin.bytesText
import dev.hermeskotlin.ui.admin.noticeText
import dev.hermeskotlin.ui.bots.PickMark
import dev.hermeskotlin.ui.chat.LunaChatSheet
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetRowEdge
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.rooms.Asked
import dev.hermeskotlin.ui.rooms.ChoiceRow
import dev.hermeskotlin.ui.rooms.SheetWords
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaIconTile
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.LunaValueRow
import dev.hermeskotlin.ui.settings.Section
import dev.hermeskotlin.ui.settings.SwitchRow
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

data class MemoryLearningState(
    /** The profile's config values, for the limits and the switches; null until read. */
    val config: JsonObject? = null,
    /** Staged writes waiting, both queues; null when it couldn't be told. */
    val waiting: Int? = null,
    val saving: Set<String> = emptySet(),
    val loadError: AdminNotice? = null,
)

/**
 * The Memory page's learning half: how full each memory file is, the switches that decide what the agent learns, and how
 * many writes wait for the user.
 */
class MemoryLearningViewModel(private val config: ConfigApi, private val pending: PendingWritesApi, diagnostics: DiagnosticsLog?) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(MemoryLearningState())
    val state: StateFlow<MemoryLearningState> = _state.asStateFlow()

    override fun reset() {
        _state.value = MemoryLearningState()
    }

    override fun refresh() {
        load({ url, p -> config.values(url, p) }, onError = { e -> _state.update { it.copy(loadError = e) } }) { values ->
            _state.update { it.copy(config = values, loadError = null) }
        }
        val p = profile
        viewModelScope.launch {
            val count = pendingWritesCount(pending, p)
            if (profile == p) _state.update { it.copy(waiting = count) }
        }
    }

    fun set(setting: LearningSetting, on: Boolean) = write(setting.key, setting.valueFor(on))

    fun setReviews(turns: Int) = write(ChatReviews.KEY, JsonPrimitive(turns))

    /** Shows the change at once and saves it as a patch of one key; a refusal says why and reads the values again. */
    private fun write(key: String, value: JsonElement) {
        val url = gateway ?: return
        val p = profile
        _state.update { it.copy(config = (it.config ?: JsonObject(emptyMap())).with(key, value), saving = it.saving + key) }
        viewModelScope.launch {
            val result = config.save(url, p, configPatch(key, value))
            if (gateway != url || profile != p) return@launch
            _state.update { it.copy(saving = it.saving - key) }
            if (result !is ApiResult.Success) {
                failure(result)?.let(::notify)
                (config.values(url, p) as? ApiResult.Success)?.let { fresh -> _state.update { it.copy(config = fresh.value) } }
            }
        }
    }
}

/**
 * What the Memory page shows of the built-in memory: the way to what waits for a yes, how full each file is, the switches
 * that decide what is learned, and last a reset that asks which file and can't be set off by one tap. [onReset] erases
 * `user`, `memory` or `all` (MemoryViewModel.eraseBuiltin, `POST /api/memory/reset/conditional`).
 */
@Composable
internal fun MemoryBotsMemorySections(
    gateway: GatewayUrl,
    profile: String?,
    status: MemoryStatus,
    resetting: Boolean,
    onReset: (String) -> Unit,
    onOpenWaiting: () -> Unit,
    model: MemoryLearningViewModel = koinViewModel(),
) {
    LaunchedEffect(gateway, profile) { model.bind(gateway, profile) }
    // The sizes change after a reset or an approval: read the rest again with them.
    var seenSizes by remember { mutableStateOf<Map<String, Long>?>(null) }
    LaunchedEffect(status.builtinFiles) {
        if (seenSizes != null && seenSizes != status.builtinFiles) model.refresh()
        seenSizes = status.builtinFiles
    }
    val state by model.state.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    var request by remember(gateway, profile, status) { mutableStateOf<Any?>(null) }
    val fills = remember(status.builtinFiles, state.config) { MemoryFill.of(status.builtinFiles, state.config) }

    WaitingRow(state.waiting, onOpenWaiting)
    LunaGroup(stringResource(Res.string.mbots_fill_section), flat = true) { fills.forEach { FillRow(it) } }
    AdminNoticeLine(notice)
    Section(stringResource(Res.string.mbots_learning_section)) {
        val values = state.config
        val error = state.loadError
        if (values == null) {
            if (error != null) Unanswered(noticeText(error), LunaRowInset, model::refresh) else AdminCardLoading()
            return@Section
        }
        LearningSetting.entries.forEach { setting ->
            val (head, detail) = learningWords(setting)
            SwitchRow(head, detail, setting.isOn(values), onCheckedChange = { model.set(setting, it) }, enabled = setting.key !in state.saving)
            Divider()
        }
        ReviewsRow(ChatReviews.of(values), enabled = ChatReviews.KEY !in state.saving, onPick = model::setReviews)
        Divider()
        AdminValueRow(
            stringResource(Res.string.mbots_provider),
            memoryProviderOf(values).ifBlank { status.active }.ifBlank { stringResource(Res.string.mbots_provider_builtin) },
        )
    }
    ResetRow(status.canReset, resetting) { if (request == null) request = Any() }
    Asked(request) { asked, open ->
        ResetSheet(open, profile, status, onDismiss = { if (request === asked) request = null }) { target ->
            // Only the sheet that is asking erases anything, and only once.
            if (request === asked && !resetting && status.canReset) {
                request = null
                onReset(target)
            }
        }
    }
}

/**
 * The way to the writes that wait for a yes. Some that do are what needs the user most here: the row stands on a pane of
 * its own then, under a copper moon. With none it is a row that opens a page, like any other.
 */
@Composable
private fun WaitingRow(waiting: Int?, onOpen: () -> Unit) {
    val some = waiting != null && waiting > 0
    LunaGroup(null, flat = !some) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 62.dp)
                .clip(RoundedCornerShape(Theme[radii][if (some) radiusLarge else radiusMedium]))
                .handCursor()
                .clickable(role = Role.Button, onClick = onOpen)
                .padding(horizontal = LunaRowInset, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (some) {
                Box(Modifier.size(LunaMarkColumn), contentAlignment = Alignment.Center) { PhaseMark(1f, size = 16.dp, tone = PhaseTone.NeedsYou) }
            } else {
                LunaIconTile(Glyphs.Inbox)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    when (waiting) {
                        null -> stringResource(Res.string.mbots_waiting_unknown)
                        0 -> stringResource(Res.string.mbots_waiting_none)
                        else -> stringResource(Res.string.mbots_waiting_count, waiting)
                    },
                    style = lunaRowWords,
                    color = Theme[colors][text],
                )
                Text(stringResource(Res.string.moon_people_waiting_detail), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            }
        }
    }
}

@Composable
private fun learningWords(setting: LearningSetting): Pair<String, String> = when (setting) {
    LearningSetting.Remember -> stringResource(Res.string.mbots_learn_remember) to stringResource(Res.string.mbots_learn_remember_detail)
    LearningSetting.AboutYou -> stringResource(Res.string.mbots_learn_about_you) to stringResource(Res.string.mbots_learn_about_you_detail)
    LearningSetting.AskMemory -> stringResource(Res.string.mbots_learn_ask_memory) to stringResource(Res.string.mbots_learn_ask_memory_detail)
    LearningSetting.AskSkills -> stringResource(Res.string.mbots_learn_ask_skills) to stringResource(Res.string.mbots_learn_ask_skills_detail)
    LearningSetting.InChatUpdates -> stringResource(Res.string.mbots_learn_in_chat) to stringResource(Res.string.mbots_learn_in_chat_detail)
}

/** What a memory file is about, in place of its name. */
@Composable
internal fun memoryFileName(file: MemoryFile): String = stringResource(if (file == MemoryFile.User) Res.string.mbots_file_user else Res.string.mbots_file_notes)

/** How full one memory file is: its share at the end of the line with its name, a thin line lit as far, and the same in figures. */
@Composable
private fun FillRow(fill: MemoryFill) {
    val alarm = when {
        fill.full -> Theme[colors][danger]
        fill.nearlyFull -> Theme[colors][warning]
        else -> null
    }
    Column(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = LunaRowInset, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Beside(
            start = { Text(memoryFileName(fill.file), style = lunaRowWords, color = Theme[colors][text]) },
            end = { Text("${fill.percent}%", style = Theme[typography][caption], color = alarm ?: Theme[colors][textSecondary]) },
        )
        Box(Modifier.fillMaxWidth().height(3.dp).background(Theme[colors][surface3], CircleShape)) {
            Box(Modifier.fillMaxWidth(fill.fraction).fillMaxHeight().background(alarm ?: Theme[colors][accent], CircleShape))
        }
        Text(
            stringResource(Res.string.moon_people_fill, fill.used.toString(), fill.limit.toString(), fill.file.fileName, fill.left.toString()),
            style = Theme[typography][bodySmall],
            color = Theme[colors][textTertiary],
        )
        if (alarm != null) {
            Text(stringResource(if (fill.full) Res.string.mbots_fill_full else Res.string.mbots_fill_nearly), style = Theme[typography][bodySmall], color = alarm)
        }
    }
}

/** How often a background review looks back over the chats, picked from a menu; one the config has of its own is in it too. */
@Composable
private fun ReviewsRow(turns: Int, enabled: Boolean, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    DropdownMenu(
        expanded = open,
        onExpandedChange = { open = it },
        items = {
            for (n in (ChatReviews.CHOICES + turns).distinct().sorted()) {
                MenuChoice(reviewsEvery(n), if (n == 0) Glyphs.Ban else Glyphs.Repeat, selected = n == turns, onClick = { if (n != turns) onPick(n) })
            }
        },
    ) {
        LunaValueRow(
            stringResource(Res.string.mbots_learn_reviews),
            stringResource(Res.string.mbots_learn_reviews_detail),
            reviewsEvery(turns),
            onClick = { if (enabled) open = true },
            modifier = Modifier.alpha(if (enabled) 1f else 0.45f),
        )
    }
}

@Composable
private fun reviewsEvery(turns: Int): String = if (turns == 0) stringResource(Res.string.mbots_learn_reviews_off) else stringResource(Res.string.mbots_learn_reviews_every, turns)

/** What ends the list: erasing what was learned, in the danger's colour, or why this gateway can't. It only opens the sheet that asks. */
@Composable
private fun ResetRow(can: Boolean, resetting: Boolean, onOpen: () -> Unit) {
    val ink = Theme[colors][if (can) danger else textTertiary]
    val enabled = can && !resetting
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor(enabled)
            .clickable(enabled = enabled, role = Role.Button, onClick = onOpen)
            .heightIn(min = 62.dp)
            .padding(horizontal = LunaRowInset, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(LunaMarkColumn), contentAlignment = Alignment.Center) {
            if (resetting) Spinner(Modifier.size(20.dp)) else UnstyledIcon(Glyphs.Eraser, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(stringResource(Res.string.mbots_reset_button), style = lunaRowWords, color = ink)
            Text(stringResource(if (can) Res.string.mbots_reset_hint else Res.string.mem86_update), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
    }
}

/** What a reset can erase, as the gateway calls it ([key]): either file, or both. */
private enum class Erasure(val key: String, val words: StringResource, val files: List<MemoryFile>) {
    User("user", Res.string.mbots_file_user, listOf(MemoryFile.User)),
    Notes("memory", Res.string.mbots_file_notes, listOf(MemoryFile.Notes)),
    Both("all", Res.string.mbots_reset_both, MemoryFile.entries),
}

/**
 * Which memory to erase, each with its size now, what that deletes, and a tick to say that it's understood: the key stays
 * off until then, so one stray tap can't wipe what the agent has learned.
 */
@Composable
private fun ResetSheet(open: Boolean, profile: String?, status: MemoryStatus, onDismiss: () -> Unit, onReset: (String) -> Unit) {
    var target by remember { mutableStateOf(Erasure.Notes) }
    // Said of one choice and of the sizes shown with it.
    var understood by remember(status, target) { mutableStateOf(false) }
    val size = { choice: Erasure -> choice.files.sumOf { status.builtinFiles[it.statusKey] ?: 0L } }
    LunaChatSheet(visible = open, onDismiss = onDismiss) {
        LunaSheetTitle(stringResource(Res.string.mbots_reset_title))
        Column(Modifier.weight(1f, fill = false).verticalScrollWithBar()) {
            Erasure.entries.forEach { choice ->
                ChoiceRow(stringResource(choice.words), bytesText(size(choice)), selected = choice == target) { target = choice }
            }
            SheetWords(
                stringResource(
                    Res.string.mbots_reset_detail,
                    target.files.joinToString(", ") { it.fileName },
                    bytesText(size(target)),
                    profile ?: stringResource(Res.string.mbots_default_profile),
                ),
                Modifier.padding(top = 14.dp, bottom = 6.dp),
            )
            UnderstoodRow(understood) { understood = it }
        }
        val shown = target
        SheetKey(
            stringResource(Res.string.mbots_reset_confirm),
            onClick = { if (understood && target == shown) onReset(shown.key) },
            enabled = status.canReset && understood && size(shown) > 0,
            danger = true,
        )
    }
}

/** The tick without which a reset's key does nothing. */
@Composable
private fun UnderstoodRow(understood: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = LunaSheetCardEdge)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .toggleable(understood, role = Role.Checkbox, onValueChange = onChange)
            .heightIn(min = 54.dp)
            .padding(horizontal = LunaSheetRowEdge, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(Res.string.mbots_reset_understood), style = Theme[typography][body], color = Theme[colors][text], modifier = Modifier.weight(1f))
        PickMark(understood)
    }
}
