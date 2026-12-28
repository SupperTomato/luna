package dev.hermeskotlin.ui.composer3

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.composer3.Composer3ChatDisplay
import dev.hermeskotlin.core.composer3.Composer3EmojiGroup
import dev.hermeskotlin.core.composer3.Composer3Mode
import dev.hermeskotlin.core.composer3.Composer3OutlineEntry
import dev.hermeskotlin.core.composer3.Composer3SavedPrompt
import dev.hermeskotlin.core.composer3.Composer3SchedulePhrases
import dev.hermeskotlin.core.composer3.composer3EmojiSearch
import dev.hermeskotlin.core.composer3.composer3ForwardText
import dev.hermeskotlin.core.composer3.composer3HasOutline
import dev.hermeskotlin.core.composer3.composer3Outline
import dev.hermeskotlin.core.composer3.displayFor
import dev.hermeskotlin.core.composer3.filtered
import dev.hermeskotlin.core.composer3.gatewaySchedule
import dev.hermeskotlin.core.composer3.matching
import dev.hermeskotlin.core.composer3.withBuiltInsRestored
import dev.hermeskotlin.core.composer3.withPrompt
import dev.hermeskotlin.core.composer3.withPromptMoved
import dev.hermeskotlin.core.composer3.withoutPrompt
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.DropdownMenu
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MenuChoice
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.Switch
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.TintedIconSize
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.pressFill
import dev.hermeskotlin.designsystem.components.sidewaysScroll
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger as dangerColor
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.ArrowDown
import dev.hermeskotlin.designsystem.icons.ArrowUp
import dev.hermeskotlin.designsystem.icons.Binoculars
import dev.hermeskotlin.designsystem.icons.BookMarked
import dev.hermeskotlin.designsystem.icons.BookmarkPlus
import dev.hermeskotlin.designsystem.icons.CalendarPlus
import dev.hermeskotlin.designsystem.icons.CircleAlert
import dev.hermeskotlin.designsystem.icons.Eye
import dev.hermeskotlin.designsystem.icons.EyeOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.MessageSquarePlus
import dev.hermeskotlin.designsystem.icons.MonitorSmartphone
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.icons.Send
import dev.hermeskotlin.designsystem.icons.Settings2
import dev.hermeskotlin.designsystem.label as labelStyle
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.bots.BotAvatar
import dev.hermeskotlin.ui.bots.LocalBotFaces
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetGroup
import dev.hermeskotlin.ui.chat.LunaSheetLabel
import dev.hermeskotlin.ui.chat.LunaSheetRow
import dev.hermeskotlin.ui.chat.LunaSheetRowEdge
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.composer4.Composer4TextSizeRow
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.home.reach
import dev.hermeskotlin.ui.home.worldSeed
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.onSecondaryPress
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaStack
import dev.hermeskotlin.ui.settings.LunaValueRow
import dev.hermeskotlin.ui.settings.groupNameStyle
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlin.random.Random
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** Every sheet composer3 opens over the chat. Drawn once by the chat screen. */
@Composable
fun Composer3Sheets(chat: Composer3Chat) {
    var transfers by remember(chat, chat.sessionId) { mutableStateOf(false) }
    ToolsSheet(chat) { transfers = true }
    if (transfers) dev.hermeskotlin.ui.chat.TransferSheet86(chat) { transfers = false }
    PromptsSheet(chat)
    ScheduleSheet(chat)
    WatchSheet(chat)
    OutlineSheet(chat)
    DisplaySheet(chat)
    EmojiSheet(chat)
    ForwardSheet(chat)
}

// --- What the composer's sheets share: a list or a form between a title and one key, and a choice among a few. ---

/**
 * What a sheet, or a dialog, is open for. [now] stays what it was once nothing is given any more, so that the words don't go
 * before the sheet has; [time] tells one opening from the next, for what is typed and picked in it.
 */
internal class SheetSubject<T : Any> {
    var now: T? = null
        private set
    var time = 0
        private set
    private var open = false

    fun follow(given: T?): SheetSubject<T> {
        if (given != null) {
            if (!open) time++
            now = given
        }
        open = given != null
        return this
    }
}

/** The tallest a list grows before it scrolls, so a long one still opens as a sheet and not as a page. */
private val SHEET_LIST_MAX = 480.dp

/** Under this height at the standard font a sheet's title and search would leave its list no room, and a page's title its words. */
private val SHEET_SHORT_WINDOW = 480.dp

/**
 * Whether a window, or a page in it, [height] tall is too short, at [fontScale], to hold its title and search still over
 * what is read there: a phone on its side, a cover screen, or, as the words grow with the font, a phone at the largest
 * one. A window not measured yet isn't short.
 */
internal fun composer3ShortWindow(height: Dp, fontScale: Float): Boolean = height > 0.dp && height < SHEET_SHORT_WINDOW * fontScale

/**
 * [composer3ShortWindow] for the window the sheet is in. Settled with the window's width, not again as a keyboard changes
 * its height: moved, a search would lose its focus.
 */
@Composable
internal fun inShortWindow(): Boolean {
    val window = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    return remember(window.width, density) { composer3ShortWindow(with(density) { window.height.toDp() }, density.fontScale) }
}

/**
 * A sheet that is a list: [top] (its title, its search) and [foot] (its key) stay put while [rows] scroll between them,
 * [most] of them in sight at once. The rows give way first, so the key is never pushed off the sheet. In a short window
 * [top] scrolls along with them.
 */
@Composable
internal fun ColumnScope.ComposerSheetList(
    top: @Composable () -> Unit,
    foot: (@Composable ColumnScope.() -> Unit)? = null,
    most: Dp = SHEET_LIST_MAX,
    rows: @Composable ColumnScope.() -> Unit,
) {
    val short = inShortWindow()
    if (!short) top()
    Column(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = most).verticalScrollWithBar()) {
        if (short) top()
        rows()
    }
    if (foot != null) SheetFoot(foot)
}

/**
 * A sheet that is a form: its title and its fields scroll, and the key that sends them stays at the foot. In a short window
 * the key scrolls too, so that a keyboard leaves a field in sight.
 */
@Composable
internal fun ColumnScope.ComposerSheetForm(title: String, detail: String? = null, foot: @Composable ColumnScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val short = inShortWindow()
    Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar()) {
        SheetHeader(title, detail)
        Column(Modifier.fillMaxWidth().padding(horizontal = LunaSheetEdge, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(18.dp), content = content)
        if (short) SheetFoot(foot)
    }
    if (!short) SheetFoot(foot)
}

/** Where a sheet's keys stand, one under the other from margin to margin. */
@Composable
private fun SheetFoot(keys: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 14.dp), content = keys)
}

/** A key over the whole width of a sheet's foot: what the sheet is for, or in a quieter [variant] what else one may do there. */
@Composable
internal fun ComposerSheetKey(
    text: String,
    onClick: () -> Unit,
    variant: ButtonVariant = ButtonVariant.Primary,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    Button(
        text, onClick, Modifier.fillMaxWidth().heightIn(min = MinTouchTarget), variant,
        size = if (variant == ButtonVariant.Primary) ButtonSize.Large else ButtonSize.Medium,
        enabled = enabled, loading = loading,
    )
}

/**
 * One of a few ways to have it: its [name], what comes of it ([detail]), and a full moon at the end of the one that is
 * [picked], which stands on a soft pane.
 */
@Composable
internal fun ComposerChoice(name: String, picked: Boolean, onPick: () -> Unit, detail: String? = null, icon: ImageVector? = null) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val press = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = LunaSheetCardEdge)
            .clip(shape)
            .background(pressFill(press, rest = if (picked) Theme[colors][surface2] else Color.Transparent))
            .handCursor()
            .selectable(picked, press, rememberHoverIndication(Theme[colors][textColor], shape), role = Role.RadioButton, onClick = onPick)
            .padding(horizontal = LunaSheetRowEdge, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (icon != null) TintedIcon(icon, Theme[colors][accentText])
        // Its first line stands level with the mark and the moon, however many follow.
        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
            Text(name, style = lunaRowWords, color = Theme[colors][textColor])
            if (detail != null) Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
        // The room is there for every one, so that picking another moves no words.
        Box(Modifier.padding(top = 6.dp).size(18.dp), contentAlignment = Alignment.Center) { if (picked) PhaseMark(1f) }
    }
}

/** A list's search, under its title. */
@Composable
private fun SheetSearch(state: TextFieldState, hint: String) {
    TextField(
        state, Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetEdge, bottom = 8.dp),
        placeholder = hint, leadingIcon = Glyphs.Search, clearable = true,
    )
}

/** What a list says in place of its rows when it has none. */
@Composable
internal fun ComposerSheetNote(words: String) {
    Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.padding(horizontal = LunaSheetEdge, vertical = 16.dp))
}

/** Why a form didn't go through, read out as it shows. */
@Composable
internal fun ComposerSheetError(words: String) {
    Row(
        Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        UnstyledIcon(Glyphs.CircleAlert, contentDescription = null, tint = Theme[colors][dangerColor], modifier = Modifier.padding(top = 1.dp).size(18.dp))
        Text(words, style = Theme[typography][bodySmall], color = Theme[colors][dangerColor], modifier = Modifier.weight(1f))
    }
}

/** What else can be done with all of it, in words alone at the end of a list, on the sheet's margin. */
@Composable
internal fun ComposerSheetLastRow(words: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val press = remember { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = LunaSheetCardEdge)
            .clip(shape)
            .background(pressFill(press))
            .handCursor()
            .clickable(press, rememberHoverIndication(Theme[colors][textColor], shape), role = Role.Button, onClick = onClick)
            .heightIn(min = MinTouchTarget)
            .padding(horizontal = LunaSheetRowEdge, vertical = 11.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(words, style = lunaRowWords, color = Theme[colors][textSecondary])
    }
}

// --- The composer's tools: the mode, saved prompts, Schedule this, Watch. ---

@Composable
private fun ToolsSheet(chat: Composer3Chat, openTransfers: () -> Unit) {
    val mode = chat.mode()
    val typed = chat.actions.composer.text.toString().trim()
    val prompts = LocalAppSettings.current.composer3.savedPrompts
    BottomSheet(visible = chat.toolsOpen, onDismiss = { chat.toolsOpen = false }) {
        Column(Modifier.fillMaxWidth().verticalScrollWithBar()) {
            SheetHeader(stringResource(Res.string.composer3_tools))
            // The mode first, as it's set right here; what opens a sheet of its own is grouped by what it's about.
            LunaSheetLabel(stringResource(Res.string.composer3_mode_title))
            Column(Modifier.selectableGroup()) {
                Composer3Mode.entries.forEach { one ->
                    ComposerChoice(modeLabel(one), picked = one == mode, onPick = { chat.setMode(one) }, detail = modeDetail(one), icon = composer3ModeIcon(one))
                }
            }
            LunaSheetGroup(stringResource(Res.string.luna_settings_group_prompts)) {
                LunaSheetRow(
                    stringResource(Res.string.composer3_prompts_title),
                    subtitle = prompts.joinToString(", ") { it.name }.ifEmpty { null },
                    icon = Glyphs.BookMarked,
                    onClick = {
                        chat.toolsOpen = false
                        chat.promptsOpen = true
                    },
                    titleMaxLines = 2,
                )
                if (typed.isNotEmpty()) {
                    LunaSheetRow(
                        stringResource(Res.string.composer3_prompt_save_draft),
                        subtitle = typed.replace('\n', ' '),
                        icon = Glyphs.BookmarkPlus,
                        onClick = {
                            chat.toolsOpen = false
                            chat.promptsOpen = true
                            chat.promptEdit.editing = Composer3SavedPrompt(newPromptId(), typed.lineSequence().first().take(40), typed)
                        },
                        titleMaxLines = 2,
                    )
                }
            }
            if (chat.jobs != null) {
                // When it would run, where what's typed says so.
                val whenAt = remember(typed) { Composer3SchedulePhrases.parse(typed, composer3Clock())?.whenAt }
                LunaSheetGroup(stringResource(Res.string.app_page_scheduled)) {
                    LunaSheetRow(
                        stringResource(Res.string.composer3_schedule_this),
                        subtitle = if (whenAt != null) composer3WhenWords(whenAt) else stringResource(Res.string.moon_composer_tools_schedule),
                        icon = Glyphs.CalendarPlus,
                        onClick = {
                            chat.toolsOpen = false
                            chat.schedule = scheduleDraftFor(typed, fromComposer = typed.isNotEmpty())
                        },
                        titleMaxLines = 2,
                        subtitleMaxLines = 2,
                    )
                    LunaSheetRow(
                        stringResource(Res.string.composer3_watch_new),
                        subtitle = stringResource(Res.string.moon_composer_tools_watch),
                        icon = Glyphs.Binoculars,
                        onClick = {
                            chat.toolsOpen = false
                            chat.watch = Composer3WatchDraft(typed)
                        },
                        titleMaxLines = 2,
                        subtitleMaxLines = 2,
                    )
                }
            }
            if (chat.actions is dev.hermeskotlin.ui.chat.ChatViewModel && chat.botName == null) {
                LunaSheetGroup(stringResource(Res.string.app_palette_this_chat)) {
                    LunaSheetRow(
                        stringResource(Res.string.sync86_title),
                        subtitle = stringResource(Res.string.moon_composer_tools_transfer),
                        icon = Glyphs.MonitorSmartphone,
                        onClick = {
                            chat.toolsOpen = false
                            openTransfers()
                        },
                        titleMaxLines = 2,
                        subtitleMaxLines = 2,
                    )
                }
            }
        }
    }
}

@Composable
private fun modeLabel(mode: Composer3Mode): String = stringResource(
    when (mode) {
        Composer3Mode.Agent -> Res.string.composer3_mode_agent
        Composer3Mode.Plan -> Res.string.composer3_mode_plan
        Composer3Mode.Ask -> Res.string.composer3_mode_ask
    },
)

/** What a message does in [mode]. */
@Composable
private fun modeDetail(mode: Composer3Mode): String = stringResource(
    when (mode) {
        Composer3Mode.Agent -> Res.string.composer3_mode_agent_detail
        Composer3Mode.Plan -> Res.string.composer3_mode_plan_detail
        Composer3Mode.Ask -> Res.string.composer3_mode_ask_detail
    },
)

/** The card's fields for [text]: its schedule read from it when it says when, else left for the user to write. */
internal fun scheduleDraftFor(text: String, fromComposer: Boolean, reminder: Boolean = false): Composer3ScheduleDraft {
    val clock = composer3Clock()
    val intent = Composer3SchedulePhrases.parse(text, clock)
    if (intent != null) {
        return Composer3ScheduleDraft(intent.prompt, intent.whenAt.gatewaySchedule(clock.offsetMinutes), intent.name, intent.whenAt, fromComposer)
    }
    if (reminder) {
        // A reminder about a message: tomorrow at 9 to start with.
        val at = dev.hermeskotlin.core.composer3.Composer3When.Once(clock.epochDay + 1, 9, 0)
        val task = text.trim().take(300)
        val intentLike = dev.hermeskotlin.core.composer3.Composer3ScheduleIntent(at, task, reminder = true)
        return Composer3ScheduleDraft(intentLike.prompt, at.gatewaySchedule(clock.offsetMinutes), intentLike.name, at, fromComposer)
    }
    return Composer3ScheduleDraft(prompt = text, schedule = "", name = text.lineSequence().firstOrNull().orEmpty().take(60), fromComposer = fromComposer)
}

internal fun newPromptId(): String = "p" + Random.nextLong().toULong().toString(36)

/** The saved prompt being edited, if any, in one place (a chat's sheets, or Settings). */
class Composer3PromptEdit {
    var editing by mutableStateOf<Composer3SavedPrompt?>(null)
}

// --- Saved prompts ---

/** What a list calls a prompt: its name, or how it starts where it was given none. */
private val Composer3SavedPrompt.name: String get() = label.ifBlank { text.trim().replace('\n', ' ').take(40) }

@Composable
private fun PromptsSheet(chat: Composer3Chat) {
    val prompts = LocalAppSettings.current.composer3.savedPrompts
    val search = remember { TextFieldState() }
    var managing by remember { mutableStateOf(false) }
    val query = search.text.toString()
    val shown = remember(prompts, query) { prompts.matching(query) }
    // Once: the rows are still there to be tapped while the sheet slides away, and using a prompt may send it.
    val use = { prompt: Composer3SavedPrompt ->
        if (chat.promptsOpen) {
            chat.promptsOpen = false
            chat.usePrompt(prompt)
        }
    }
    BottomSheet(visible = chat.promptsOpen, onDismiss = { chat.promptsOpen = false; managing = false }) {
        val manage: @Composable RowScope.() -> Unit = {
            Button(
                stringResource(Res.string.chat_edit),
                onClick = {
                    // A move goes one place in the whole list, which has to be in sight for it.
                    search.clearText()
                    managing = true
                },
                // Its word ends on the sheet's margin.
                modifier = Modifier.offset(x = ButtonSize.Small.horizontalPadding - LunaSheetRowEdge).heightIn(min = MinTouchTarget),
                variant = ButtonVariant.Ghost,
                size = ButtonSize.Small,
            )
        }
        ComposerSheetList(
            top = {
                LunaSheetTitle(
                    stringResource(Res.string.composer3_prompts_title),
                    stringResource(if (managing) Res.string.composer3_prompts_manage_subtitle else Res.string.composer3_prompts_subtitle),
                    trailing = manage.takeIf { !managing && prompts.isNotEmpty() },
                )
                if (prompts.size > 5 && !managing) SheetSearch(search, stringResource(Res.string.composer3_search))
            },
            foot = {
                if (managing) {
                    ComposerSheetKey(stringResource(Res.string.app_done), onClick = { managing = false })
                } else {
                    ComposerSheetKey(stringResource(Res.string.composer3_prompt_new), onClick = { chat.promptEdit.editing = Composer3SavedPrompt(newPromptId(), "", "") })
                }
            },
        ) {
            if (shown.isEmpty()) ComposerSheetNote(stringResource(Res.string.composer3_prompts_none))
            shown.forEach { prompt ->
                // By its id, so a prompt moved keeps its row, and the button on it the keyboard's focus.
                key(prompt.id) {
                    val edit = { chat.promptEdit.editing = prompt }
                    if (managing) {
                        ManagedPromptRow(prompt, prompts, onEdit = edit, onMove = { by -> chat.update { it.withPromptMoved(prompt.id, by) } })
                    } else {
                        PromptRow(
                            prompt,
                            onUse = { use(prompt) },
                            onSend = { use(prompt.copy(sendNow = true)) }.takeIf { chat.connected },
                            onEdit = edit,
                        )
                    }
                }
            }
            ComposerSheetLastRow(stringResource(Res.string.composer3_prompts_restore)) { chat.update { it.withBuiltInsRestored() } }
        }
    }
    PromptEditor(chat.promptEdit, prompts, chat::update)
}

/**
 * A saved prompt to use: a tap puts it in the message box, the key at its end sends it as it is ([onSend], null while
 * nothing can be sent), and held down, or with the right mouse button, it opens to be changed.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PromptRow(prompt: Composer3SavedPrompt, onUse: () -> Unit, onSend: (() -> Unit)?, onEdit: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val press = remember { MutableInteractionSource() }
    PromptLine(
        prompt,
        Modifier
            .clip(shape)
            .background(pressFill(press))
            .handCursor()
            .onSecondaryPress(onPress = onEdit)
            .combinedClickable(
                interactionSource = press,
                indication = rememberHoverIndication(Theme[colors][textColor], shape),
                role = Role.Button,
                onLongClickLabel = stringResource(Res.string.composer3_prompt_edit, prompt.name),
                onLongClick = onEdit,
                onClick = onUse,
            ),
    ) {
        if (onSend != null) {
            IconButton(Glyphs.Send, contentDescription = stringResource(Res.string.composer3_prompt_send, prompt.name), onClick = onSend, tint = Theme[colors][textTertiary])
        }
    }
}

/** The same prompt while the list is being put in order: a tap opens it to be changed, and the keys move it among [prompts]. */
@Composable
private fun ManagedPromptRow(prompt: Composer3SavedPrompt, prompts: List<Composer3SavedPrompt>, onEdit: () -> Unit, onMove: (Int) -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val press = remember { MutableInteractionSource() }
    PromptLine(
        prompt,
        Modifier
            .clip(shape)
            .background(pressFill(press))
            .handCursor()
            .clickable(
                press,
                rememberHoverIndication(Theme[colors][textColor], shape),
                onClickLabel = stringResource(Res.string.composer3_prompt_edit, prompt.name),
                role = Role.Button,
                onClick = onEdit,
            ),
    ) {
        // At either end of the list a move that way goes nowhere.
        IconButton(Glyphs.ArrowUp, contentDescription = stringResource(Res.string.composer3_move_up), onClick = { onMove(-1) }, enabled = prompt.id != prompts.first().id)
        IconButton(Glyphs.ArrowDown, contentDescription = stringResource(Res.string.composer3_move_down), onClick = { onMove(1) }, enabled = prompt.id != prompts.last().id)
    }
}

/** How a saved prompt looks in either list: its name, enough of its words to know it by, what else sets it off, and its [keys] at the end. */
@Composable
private fun PromptLine(prompt: Composer3SavedPrompt, modifier: Modifier, keys: @Composable RowScope.() -> Unit) {
    val quiet = Theme[typography][bodySmall]
    Row(
        Modifier.fillMaxWidth().padding(horizontal = LunaSheetCardEdge).then(modifier).heightIn(min = 62.dp).padding(start = LunaSheetRowEdge),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(top = 10.dp, bottom = 10.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(prompt.name, style = lunaRowWords, color = Theme[colors][textColor], maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(prompt.text.replace('\n', ' '), style = quiet, color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (prompt.trigger.isNotBlank()) Text(stringResource(Res.string.composer3_prompt_trigger_shown, prompt.trigger), style = quiet, color = Theme[colors][textSecondary])
            if (prompt.sendNow) Text(stringResource(Res.string.composer3_prompt_send_now), style = quiet, color = Theme[colors][textSecondary])
        }
        keys()
    }
}

@Composable
private fun PromptEditor(
    edit: Composer3PromptEdit,
    prompts: List<Composer3SavedPrompt>,
    update: ((dev.hermeskotlin.core.composer3.Composer3Settings) -> dev.hermeskotlin.core.composer3.Composer3Settings) -> Unit,
) {
    val about = remember { SheetSubject<Composer3SavedPrompt>() }.follow(edit.editing)
    val editing = about.now
    // As it opens: a new one that has just been saved is still the new one while the dialog goes.
    val existing = remember(about.time) { prompts.any { it.id == editing?.id } }
    val labelField = remember(about.time) { TextFieldState(editing?.label.orEmpty()) }
    val textField = remember(about.time) { TextFieldState(editing?.text.orEmpty()) }
    val triggerField = remember(about.time) { TextFieldState(editing?.trigger.orEmpty()) }
    var sendNow by remember(about.time) { mutableStateOf(editing?.sendNow == true) }
    var pinned by remember(about.time) { mutableStateOf(editing?.pinned == true) }
    Dialog(
        visible = edit.editing != null,
        onDismissRequest = { edit.editing = null },
        title = stringResource(if (existing) Res.string.composer3_prompt_edit_title else Res.string.composer3_prompt_new),
        actions = {
            Button(stringResource(Res.string.composer3_cancel), onClick = { edit.editing = null }, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.composer3_save), onClick = {
                val e = edit.editing ?: return@Button
                val body = textField.text.toString()
                if (body.isBlank()) return@Button
                update {
                    it.withPrompt(
                        e.copy(
                            label = labelField.text.toString().ifBlank { body.trim().lineSequence().first().take(40) },
                            text = body,
                            trigger = triggerField.text.toString(),
                            sendNow = sendNow,
                            pinned = pinned,
                        ),
                    )
                }
                edit.editing = null
            }, enabled = textField.text.isNotBlank())
        },
    ) {
        // The fields scroll and Cancel and Save don't, so the keyboard over a long prompt can't push them off the screen.
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            TextField(labelField, Modifier.fillMaxWidth(), label = stringResource(Res.string.composer3_prompt_label))
            TextField(textField, Modifier.fillMaxWidth(), label = stringResource(Res.string.composer3_prompt_text), singleLine = false, maxLines = 8)
            TextField(
                triggerField, Modifier.fillMaxWidth(),
                label = stringResource(Res.string.composer3_prompt_trigger),
                supportingText = stringResource(Res.string.composer3_prompt_trigger_detail),
            )
            Column {
                ToggleRow(stringResource(Res.string.composer3_prompt_send_now), sendNow) { sendNow = it }
                ToggleRow(stringResource(Res.string.composer3_prompt_pinned), pinned) { pinned = it }
                // In words of its own at the end of the form, away from Save.
                if (existing) {
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = MinTouchTarget).handCursor().clickable(role = Role.Button) {
                            edit.editing?.let { e -> update { it.withoutPrompt(e.id) } }
                            edit.editing = null
                        },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(stringResource(Res.string.composer3_delete), style = lunaRowWords, color = Theme[colors][dangerColor])
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = MinTouchTarget).handCursor().toggleable(value = checked, role = Role.Switch, onValueChange = onChange).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(title, style = lunaRowWords, color = Theme[colors][textColor], modifier = Modifier.weight(1f))
        Switch(checked)
    }
}

// --- Schedule this: the card that makes a cron job, only on the user's Schedule. ---

@Composable
private fun ScheduleSheet(chat: Composer3Chat) {
    val about = remember { SheetSubject<Composer3ScheduleDraft>() }.follow(chat.schedule)
    val draft = about.now
    val promptField = remember(about.time, draft?.prompt, draft?.name) { TextFieldState(draft?.prompt.orEmpty()) }
    val scheduleField = remember(about.time, draft?.prompt, draft?.name) { TextFieldState(draft?.schedule.orEmpty()) }
    var editingWhen by remember(about.time, draft?.prompt, draft?.name) { mutableStateOf(draft?.words == null) }
    val made = stringResource(Res.string.composer3_schedule_made, draft?.name.orEmpty())
    val failed = stringResource(Res.string.composer3_schedule_failed)
    val create = create@{
        // Null once the sheet is on its way out, its key with it.
        val asked = chat.schedule ?: return@create
        val jobs = chat.jobs ?: return@create
        val schedule = scheduleField.text.toString().trim()
        val prompt = promptField.text.toString().trim()
        if (schedule.isEmpty() || prompt.isEmpty()) return@create
        chat.schedule = asked.copy(busy = true, error = null)
        chat.launch {
            when (val r = jobs.create(chat.gateway, asked.name.ifBlank { prompt.take(60) }, prompt, schedule, chat.profile)) {
                is ApiResult.Success -> {
                    if (asked.fromComposer) chat.actions.composer.clearText()
                    chat.schedule = null
                    chat.say(made)
                }
                is ApiResult.Failed -> chat.schedule = asked.copy(busy = false, error = r.message.ifBlank { failed })
                else -> chat.schedule = asked.copy(busy = false, error = failed)
            }
        }
        Unit
    }
    BottomSheet(visible = chat.schedule != null, onDismiss = { chat.schedule = null }) {
        if (draft != null) {
            ComposerSheetForm(
                stringResource(Res.string.composer3_schedule_title),
                foot = {
                    ComposerSheetKey(
                        stringResource(Res.string.composer3_schedule_confirm),
                        onClick = create,
                        loading = draft.busy,
                        enabled = !draft.busy && chat.connected && promptField.text.isNotBlank() && scheduleField.text.isNotBlank(),
                    )
                    if (draft.fromComposer) {
                        ComposerSheetKey(stringResource(Res.string.composer3_schedule_just_send), onClick = {
                            if (chat.schedule != null) {
                                chat.schedule = null
                                chat.dismissedSuggestion = chat.actions.composer.text.toString()
                                chat.actions.send()
                            }
                        }, variant = ButtonVariant.Ghost, enabled = chat.connected && !draft.busy)
                    }
                },
            ) {
                val words = draft.words
                if (words != null && !editingWhen) {
                    // What it read from the message, large enough to check at a glance.
                    Column {
                        Text(stringResource(Res.string.composer3_schedule_when), style = Theme[typography][labelStyle], color = Theme[colors][textSecondary])
                        Beside(
                            start = { Text(composer3WhenWords(words), style = Theme[typography][headingStyle], color = Theme[colors][textColor]) },
                            end = {
                                Button(
                                    stringResource(Res.string.composer3_change),
                                    onClick = { editingWhen = true },
                                    modifier = Modifier.heightIn(min = MinTouchTarget),
                                    variant = ButtonVariant.Ghost,
                                    size = ButtonSize.Small,
                                )
                            },
                            modifier = Modifier.reach(0.dp, ButtonSize.Small.horizontalPadding),
                        )
                    }
                } else {
                    TextField(
                        scheduleField, Modifier.fillMaxWidth(),
                        label = stringResource(Res.string.composer3_schedule_when),
                        placeholder = stringResource(Res.string.composer3_schedule_when_hint),
                        supportingText = stringResource(Res.string.composer3_schedule_when_detail),
                    )
                }
                TextField(promptField, Modifier.fillMaxWidth(), label = stringResource(Res.string.composer3_schedule_what), singleLine = false, maxLines = 6)
                draft.error?.let { ComposerSheetError(it) }
                // What it costs, whole and by the key that spends it.
                Text(stringResource(Res.string.composer3_schedule_cost), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            }
        }
    }
}

// --- Watch: a cron job named "Watch: …" that reports one value each run. ---

private val WATCH_EVERY = listOf("every 1h", "every 6h", "0 9 * * *")

@Composable
private fun WatchSheet(chat: Composer3Chat) {
    val about = remember { SheetSubject<Composer3WatchDraft>() }.follow(chat.watch)
    val draft = about.now
    val whatField = remember(about.time, draft?.what) { TextFieldState(draft?.what.orEmpty()) }
    var every by remember(about.time, draft?.what) { mutableStateOf(draft?.schedule ?: WATCH_EVERY.first()) }
    val everyLabels = mapOf(
        WATCH_EVERY[0] to stringResource(Res.string.composer3_when_every_hour),
        WATCH_EVERY[1] to stringResource(Res.string.composer3_when_every_hours, 6),
        WATCH_EVERY[2] to stringResource(Res.string.composer3_when_daily, "09:00"),
    )
    val made = stringResource(Res.string.composer3_watch_made)
    val failed = stringResource(Res.string.composer3_schedule_failed)
    val watch = watch@{
        val asked = chat.watch ?: return@watch
        val jobs = chat.jobs ?: return@watch
        val what = whatField.text.toString().trim()
        if (what.isEmpty()) return@watch
        chat.watch = asked.copy(busy = true, error = null)
        chat.launch {
            when (val r = jobs.watch(chat.gateway, what, every, chat.profile)) {
                is ApiResult.Success -> {
                    chat.watch = null
                    chat.say(made)
                }
                is ApiResult.Failed -> chat.watch = asked.copy(busy = false, error = r.message.ifBlank { failed })
                else -> chat.watch = asked.copy(busy = false, error = failed)
            }
        }
        Unit
    }
    BottomSheet(visible = chat.watch != null, onDismiss = { chat.watch = null }) {
        if (draft != null) {
            ComposerSheetForm(
                stringResource(Res.string.composer3_watch_title),
                foot = {
                    ComposerSheetKey(
                        stringResource(Res.string.composer3_watch_confirm),
                        onClick = watch,
                        loading = draft.busy,
                        enabled = !draft.busy && chat.connected && whatField.text.isNotBlank(),
                    )
                },
            ) {
                TextField(whatField, Modifier.fillMaxWidth(), label = stringResource(Res.string.composer3_watch_what), placeholder = stringResource(Res.string.composer3_watch_what_hint), singleLine = false, maxLines = 4)
                // Level with the fields, the picked one's pane a step out from them as in any list.
                Column(Modifier.reach(LunaSheetEdge, LunaSheetEdge).selectableGroup()) {
                    LunaSheetLabel(stringResource(Res.string.composer3_watch_how_often))
                    WATCH_EVERY.forEach { one -> ComposerChoice(everyLabels.getValue(one), picked = one == every, onPick = { every = one }) }
                }
                draft.error?.let { ComposerSheetError(it) }
                Text(stringResource(Res.string.composer3_watch_cost), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            }
        }
    }
}

// --- Outline: prompts and the headings inside replies. ---

@Composable
private fun OutlineSheet(chat: Composer3Chat) {
    val search = remember { TextFieldState() }
    val entries = remember(chat.messages) { composer3Outline(chat.messages) }
    val query = search.text.toString()
    val shown = remember(entries, query) { entries.filtered(query) }
    BottomSheet(visible = chat.outlineOpen, onDismiss = { chat.outlineOpen = false }) {
        ComposerSheetList(
            top = {
                SheetHeader(stringResource(Res.string.composer3_outline_title), stringResource(Res.string.composer3_outline_subtitle))
                SheetSearch(search, stringResource(Res.string.composer3_outline_filter))
            },
        ) {
            if (shown.isEmpty()) ComposerSheetNote(stringResource(Res.string.composer3_outline_none))
            shown.forEachIndexed { at, entry ->
                OutlineRow(entry, first = at == 0) {
                    chat.outlineOpen = false
                    chat.jumpTo(entry.index, entry.messageKey, entry.fraction)
                }
            }
        }
    }
}

/** How far in an outline [level]'s words start: a prompt on the margin, its headings in from it, stepping in to the fourth. */
internal fun composer3OutlineIndent(level: Int): Dp = if (level <= 0) 0.dp else 16.dp + 12.dp * (level - 1).coerceAtMost(3)

/**
 * One line of the outline, which reads like a book's contents: what was asked in the serif, as it stands over its reply,
 * and the reply's own headings under it, smaller and quieter. Air before every prompt but the [first] keeps each with its own.
 */
@Composable
private fun OutlineRow(entry: Composer3OutlineEntry, first: Boolean, onClick: () -> Unit) {
    val prompt = entry.level == 0
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val press = remember { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = LunaSheetCardEdge, end = LunaSheetCardEdge, top = if (prompt && !first) 10.dp else 0.dp)
            .clip(shape)
            .background(pressFill(press))
            .handCursor()
            .clickable(press, rememberHoverIndication(Theme[colors][textColor], shape), role = Role.Button, onClick = onClick)
            .heightIn(min = MinTouchTarget)
            .padding(start = LunaSheetRowEdge + composer3OutlineIndent(entry.level), end = LunaSheetRowEdge, top = 8.dp, bottom = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            entry.title,
            style = if (prompt) groupNameStyle else Theme[typography][bodySmall],
            color = Theme[colors][if (prompt) textColor else textSecondary],
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// --- Chat display: this chat's own display settings. ---

@Composable
private fun DisplaySheet(chat: Composer3Chat) {
    val settings = LocalAppSettings.current
    val display = settings.composer3.displayFor(chat.key)
    BottomSheet(visible = chat.displayOpen, onDismiss = { chat.displayOpen = false }) {
        ComposerSheetList(
            top = { SheetHeader(stringResource(Res.string.composer3_display_title), stringResource(Res.string.composer3_display_subtitle)) },
            foot = {
                ComposerSheetKey(
                    stringResource(Res.string.composer3_display_reset),
                    onClick = { chat.setDisplay(Composer3ChatDisplay()) },
                    variant = ButtonVariant.Secondary,
                    enabled = !display.isEmpty,
                )
            },
        ) {
            LunaStack(Modifier.padding(horizontal = LunaSheetCardEdge, vertical = 6.dp), spacing = 22.dp) {
                LunaGroup(stringResource(Res.string.luna_settings_chats_reading)) {
                    // First, so it's there without scrolling.
                    Composer4TextSizeRow(display.textScale) { chat.setDisplay(display.copy(textScale = it)) }
                    Divider()
                    DisplayRow(stringResource(Res.string.composer3_display_times), display.showTimestamps, settings.showTimestamps) { chat.setDisplay(display.copy(showTimestamps = it)) }
                    Divider()
                    DisplayRow(stringResource(Res.string.composer3_display_links), display.showLinkPreviews, settings.showLinkPreviews) { chat.setDisplay(display.copy(showLinkPreviews = it)) }
                    Divider()
                    DisplayRow(stringResource(Res.string.composer3_display_wrap), display.wrapCode, settings.wrapCode) { chat.setDisplay(display.copy(wrapCode = it)) }
                }
                LunaGroup(stringResource(Res.string.luna_settings_group_replies)) {
                    DisplayRow(stringResource(Res.string.composer3_display_tools), display.showToolActivity, settings.showToolActivity) { chat.setDisplay(display.copy(showToolActivity = it)) }
                    Divider()
                    DisplayRow(stringResource(Res.string.composer3_display_thinking), display.showReasoning, settings.showReasoning) { chat.setDisplay(display.copy(showReasoning = it)) }
                    Divider()
                    DisplayRow(stringResource(Res.string.composer3_display_usage), display.showUsage, settings.showUsage) { chat.setDisplay(display.copy(showUsage = it)) }
                }
            }
        }
    }
}

/** One thing a chat shows or doesn't: on, off, or as Settings has it (null), which is said with what that is ([global]). */
@Composable
private fun DisplayRow(title: String, value: Boolean?, global: Boolean, onChange: (Boolean?) -> Unit) {
    val on = stringResource(Res.string.composer3_display_on)
    val off = stringResource(Res.string.composer3_display_off)
    val usual = "${stringResource(Res.string.composer3_display_default)} (${if (global) on else off})"
    var open by remember { mutableStateOf(false) }
    DropdownMenu(
        expanded = open,
        onExpandedChange = { open = it },
        items = {
            MenuChoice(usual, Glyphs.Settings2, selected = value == null, onClick = { onChange(null) })
            MenuChoice(on, Glyphs.Eye, selected = value == true, onClick = { onChange(true) })
            MenuChoice(off, Glyphs.EyeOff, selected = value == false, onClick = { onChange(false) })
        },
    ) {
        LunaValueRow(
            title,
            detail = null,
            value = when (value) {
                null -> usual
                true -> on
                false -> off
            },
            onClick = { open = true },
        )
    }
}

// --- Reactions with any emoji. ---

/** How far in the grid of emoji starts: each stands in the middle of its cell, which puts the first of a line on the margin. */
private val EMOJI_EDGE = 12.dp

@Composable
private fun EmojiSheet(chat: Composer3Chat) {
    val key = chat.reactingTo
    val search = remember { TextFieldState() }
    var group by remember { mutableStateOf<Composer3EmojiGroup?>(null) }
    val query = search.text.toString()
    val current = (chat.messages.firstOrNull { it.key == key } as? ChatMessage.Assistant)?.userReaction
    val shown = remember(query, group) {
        val found = composer3EmojiSearch(query)
        if (query.isBlank() && group != null) found.filter { it.group == group } else found
    }
    BottomSheet(visible = key != null, onDismiss = { chat.reactingTo = null }) {
        val top = @Composable {
            Column(Modifier.fillMaxWidth()) {
                SheetHeader(stringResource(Res.string.composer3_react_title), stringResource(Res.string.composer3_react_subtitle))
                SheetSearch(search, stringResource(Res.string.composer3_react_search))
                if (query.isBlank()) {
                    Row(Modifier.fillMaxWidth().sidewaysScroll().padding(horizontal = LunaSheetEdge), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip(stringResource(Res.string.composer3_react_all), selected = group == null, onClick = { group = null })
                        Composer3EmojiGroup.entries.forEach { g -> Chip(emojiGroupName(g), selected = group == g, onClick = { group = g }) }
                    }
                }
            }
        }
        val short = inShortWindow()
        val shape = RoundedCornerShape(Theme[radii][radiusSmall])
        if (!short) top()
        LazyVerticalGrid(
            GridCells.Adaptive(48.dp),
            Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 340.dp),
            contentPadding = PaddingValues(horizontal = EMOJI_EDGE, vertical = 8.dp),
        ) {
            // In a short window what is over the emoji goes up with them, from side to side as it stands elsewhere.
            if (short) item(key = "top", span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.reach(EMOJI_EDGE, EMOJI_EDGE)) { top() } }
            items(shown, key = { it.emoji + it.group }) { e ->
                val on = e.emoji == current
                // The whole cell, so the columns share the width evenly and each emoji sits in the middle of its own.
                Box(
                    Modifier.fillMaxWidth().height(48.dp)
                        .clip(shape)
                        .then(if (on) Modifier.background(Theme[colors][surface3]) else Modifier)
                        .handCursor()
                        .clickable {
                            val reply = key ?: return@clickable
                            chat.reactingTo = null
                            chat.actions.reactWithEmoji(reply, e.emoji)
                        }
                        .semantics {
                            role = Role.Button
                            contentDescription = e.words.substringBefore(' ').ifEmpty { e.emoji }
                            selected = on
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(e.emoji, style = Theme[typography][body].copy(fontSize = 24.sp, lineHeight = 30.sp))
                }
            }
        }
        if (shown.isEmpty()) ComposerSheetNote(stringResource(Res.string.composer3_react_none))
    }
}

@Composable
private fun emojiGroupName(group: Composer3EmojiGroup): String = stringResource(
    when (group) {
        Composer3EmojiGroup.Smileys -> Res.string.composer3_emoji_smileys
        Composer3EmojiGroup.People -> Res.string.composer3_emoji_people
        Composer3EmojiGroup.Nature -> Res.string.composer3_emoji_nature
        Composer3EmojiGroup.Food -> Res.string.composer3_emoji_food
        Composer3EmojiGroup.Activities -> Res.string.composer3_emoji_activities
        Composer3EmojiGroup.Travel -> Res.string.composer3_emoji_travel
        Composer3EmojiGroup.Objects -> Res.string.composer3_emoji_objects
        Composer3EmojiGroup.Symbols -> Res.string.composer3_emoji_symbols
    },
)

// --- Forward: pick a chat or bot, see what goes where, then it lands as a draft there. ---

/** Where a forward goes: a stored chat, a bot's chat, or a new chat. */
private sealed interface ForwardTarget {
    val name: String

    data class Chat(val summary: SessionSummary, override val name: String) : ForwardTarget
    data class Bot(val bot: String, override val name: String) : ForwardTarget
    data class New(override val name: String) : ForwardTarget
}

@Composable
private fun ForwardSheet(chat: Composer3Chat) {
    val about = remember { SheetSubject<ChatMessage>() }.follow(chat.forwarding)
    val message = about.now
    val open = chat.forwarding != null
    val search = remember(about.time) { TextFieldState() }
    var picked by remember(about.time) { mutableStateOf<ForwardTarget?>(null) }
    var chats by remember(about.time) { mutableStateOf<List<SessionSummary>?>(null) }
    val query = search.text.toString().trim()
    val api = chat.sessionsApi
    LaunchedEffect(about.time, open, api) {
        if (!open || api == null) return@LaunchedEffect
        snapshotFlow { search.text.toString().trim() }.collect { q ->
            if (q.isNotEmpty()) delay(300)
            val result = if (q.isEmpty()) {
                (api.list(chat.gateway, limit = 40, profile = chat.profile) as? ApiResult.Success)?.value?.sessions
            } else {
                (api.search(chat.gateway, q, 30, chat.profile) as? ApiResult.Success)?.value
            }
            chats = result.orEmpty().filter { it.id != chat.sessionId && !it.archived }
        }
    }
    val faces = LocalBotFaces.current
    val bots = remember(faces, query, chat.botName) {
        faces.bots.filter { it.name != chat.botName && (query.isEmpty() || it.label.contains(query, ignoreCase = true) || it.name.contains(query, ignoreCase = true)) }
    }
    val title = chat.title?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.composer3_forward_this_chat)
    val header = stringResource(if (message is ChatMessage.User) Res.string.composer3_forward_header_prompt else Res.string.composer3_forward_header_reply, title)
    val newChat = stringResource(Res.string.composer3_forward_new_chat)
    BottomSheet(visible = open, onDismiss = { chat.forwarding = null }, onEscape = { if (picked != null) picked = null else chat.forwarding = null }) {
        val target = picked
        if (target == null) {
            ComposerSheetList(
                top = {
                    SheetHeader(stringResource(Res.string.composer3_forward_title), stringResource(Res.string.composer3_forward_subtitle))
                    SheetSearch(search, stringResource(Res.string.composer3_forward_search))
                },
            ) {
                if (chat.sessionId != null && query.isEmpty()) {
                    LunaSheetGroup(words = null) { LunaSheetRow(newChat, icon = Glyphs.MessageSquarePlus, onClick = { picked = ForwardTarget.New(newChat) }) }
                }
                if (bots.isNotEmpty()) {
                    LunaSheetGroup(stringResource(Res.string.app_page_bots)) {
                        bots.forEach { bot ->
                            // Said in full, as the heading isn't read with each row.
                            val spoken = stringResource(Res.string.composer3_forward_bot, bot.label)
                            LunaSheetRow(
                                bot.label,
                                Modifier.semantics { contentDescription = spoken },
                                onClick = { picked = ForwardTarget.Bot(bot.name, bot.label) },
                                leading = { BotAvatar(bot, faces.picture(bot), size = TintedIconSize.Row.size) },
                            )
                        }
                    }
                }
                val list = chats
                if (list == null) {
                    LunaSheetSkeleton()
                } else {
                    if (list.isNotEmpty()) {
                        LunaSheetGroup(stringResource(if (query.isEmpty()) Res.string.port4_chatnav4_recents_title else Res.string.app_page_chats)) {
                            list.forEach { s -> ForwardChatRow(s) { picked = ForwardTarget.Chat(s, s.displayTitle) } }
                        }
                    }
                    if (list.isEmpty() && bots.isEmpty()) ComposerSheetNote(stringResource(Res.string.composer3_forward_none))
                }
            }
        } else {
            ComposerSheetForm(
                stringResource(Res.string.composer3_forward_to, target.name),
                stringResource(Res.string.composer3_forward_review),
                foot = {
                    ComposerSheetKey(stringResource(Res.string.composer3_forward_confirm), onClick = {
                        // Once: the key is still there while the sheet goes.
                        chat.forwarding?.let { from ->
                            val forwarded = composer3ForwardText(header, forwardBody(from))
                            chat.forwarding = null
                            when (target) {
                                is ForwardTarget.Chat -> chat.forwardToChat(target.summary.id, target.summary.displayTitle, forwarded)
                                is ForwardTarget.Bot -> chat.forwardToBot(target.bot, forwarded)
                                is ForwardTarget.New -> chat.forwardToNewChat(forwarded)
                            }
                        }
                    })
                    ComposerSheetKey(stringResource(Res.string.composer3_back), onClick = { picked = null }, variant = ButtonVariant.Ghost)
                },
            ) {
                // Set as the quotation it will be there: where it is from, then the words themselves.
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(header, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                    Text(
                        message?.let { forwardBody(it).trim() }.orEmpty(),
                        style = Theme[typography][section].copy(fontSize = 18.sp),
                        color = Theme[colors][textColor],
                        maxLines = 10,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** A chat to forward to, by its world, its title and when it was last active. */
@Composable
private fun ForwardChatRow(chat: SessionSummary, onPick: () -> Unit) {
    LunaSheetRow(
        chat.displayTitle,
        seed = chat.worldSeed,
        onClick = onPick,
        titleMaxLines = 2,
        trailing = { Text(ledgerTime(chat.activityAt), style = Theme[typography][caption], color = Theme[colors][textMuted], maxLines = 1) },
    )
}

/** What a forward quotes: a prompt's or a reply's text. */
internal fun forwardBody(message: ChatMessage): String = when (message) {
    is ChatMessage.User -> message.text
    is ChatMessage.Assistant -> message.text
    else -> ""
}

/** Whether the chat menu offers the outline. */
fun Composer3Chat.offersOutline(): Boolean = composer3HasOutline(messages)

/**
 * Settings › Saved prompts: the list to add to, edit, reorder and delete, and the ready-made ones to bring back. The
 * prompts stay on this device (and in its settings backup).
 */
@Composable
fun Composer3PromptsManager(
    visible: Boolean,
    prompts: List<Composer3SavedPrompt>,
    update: ((dev.hermeskotlin.core.composer3.Composer3Settings) -> dev.hermeskotlin.core.composer3.Composer3Settings) -> Unit,
    onDismiss: () -> Unit,
) {
    val edit = remember { Composer3PromptEdit() }
    BottomSheet(visible = visible, onDismiss = onDismiss) {
        ComposerSheetList(
            top = { SheetHeader(stringResource(Res.string.composer3_prompts_title), stringResource(Res.string.composer3_prompts_manage_subtitle)) },
            foot = { ComposerSheetKey(stringResource(Res.string.composer3_prompt_new), onClick = { edit.editing = Composer3SavedPrompt(newPromptId(), "", "") }) },
        ) {
            prompts.forEach { prompt ->
                key(prompt.id) {
                    ManagedPromptRow(prompt, prompts, onEdit = { edit.editing = prompt }, onMove = { by -> update { it.withPromptMoved(prompt.id, by) } })
                }
            }
            ComposerSheetLastRow(stringResource(Res.string.composer3_prompts_restore)) { update { it.withBuiltInsRestored() } }
        }
    }
    PromptEditor(edit, prompts, update)
}
