package dev.hermeskotlin.ui.sessions

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.TextInput
import com.composeunstyled.UnstyledTextField
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.projects.FolderListing
import dev.hermeskotlin.core.projects.Project
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ActionSheet
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.components.pressFill
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Folder
import dev.hermeskotlin.designsystem.icons.FolderOpen
import dev.hermeskotlin.designsystem.icons.FolderPlus
import dev.hermeskotlin.designsystem.icons.FolderUp
import dev.hermeskotlin.designsystem.icons.Folders
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.House
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.label as labelStyle
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.strokeStrong
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.title as titleStyle
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.chats3.Chats3ProjectBriefAction
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.projects5.Projects5ProjectActions
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.coroutines.cancellation.CancellationException

/** What a new project starts with: blank, or a folder the gateway grouped chats by, to keep as a project. */
internal data class ProjectDraft(val name: String = "", val folder: String = "")

/**
 * A project's own sheet: its world, its name and its folder, then what is in it, then what can be changed. One the user made
 * can be renamed or deleted; a folder the gateway only grouped chats by can be saved as a project, which keeps it (and its
 * name) even when its chats go.
 */
@Composable
internal fun ProjectActionsSheet(
    project: Project?,
    onDismiss: () -> Unit,
    onRename: (Project) -> Unit,
    onDelete: (Project) -> Unit,
    onSave: (Project) -> Unit,
    /** Looks at the project's folder on the gateway; null leaves the action out. */
    onOpenFiles: ((Project) -> Unit)? = null,
    /** Whether an auto grouping can be saved as a project here; false hides that action. */
    canSave: Boolean = true,
    /** The options button it opened from, on the desktop; null opens it at the pointer. */
    anchor: Rect? = null,
    /** The gateway the project is on, for its brief (chats3); null leaves Project brief out. */
    gateway: GatewayUrl? = null,
    /** The profile the project is listed for, for its pinboard and sharing (projects5). */
    profile: String? = null,
    onManage: ((Project) -> Unit)? = null,
) {
    var shown by remember(gateway, profile) { mutableStateOf(project) }
    if (project != null) shown = project
    val p = shown ?: return
    ActionSheet(visible = project != null, onDismiss = onDismiss, anchor = anchor) {
        val act = { action: (Project) -> Unit -> { if (project != null) { onDismiss(); action(p) } } }
        if (LocalDesktopLayout.current) SheetHeader(p.label, p.path) else WorldHead(p.label, p.path)
        MenuRows {
            if (p.path != null && onOpenFiles != null) {
                SheetAction(stringResource(Res.string.portmedia_project_files), Glyphs.FolderOpen, act(onOpenFiles))
            }
            if (gateway != null) {
                Chats3ProjectBriefAction(gateway, p, onDismiss)
                Projects5ProjectActions(gateway, profile, p, onDismiss)
            }
            // What is in a project is in its folder; without one there is nothing above to part from.
            if (p.path != null && (gateway != null && !p.isNoProject || onOpenFiles != null)) MenuRule()
            if (p.isUserMade) {
                if (onManage != null) SheetAction(stringResource(Res.string.projects85_manage), Glyphs.Folders, act(onManage))
                SheetAction(stringResource(Res.string.sessions_rename), Glyphs.Pencil, act(onRename))
            } else if (p.path != null && canSave) {
                SheetAction(stringResource(Res.string.sessions_save_as_project), Glyphs.FolderPlus, act(onSave))
            }
            if (!p.isNoProject) ProjectMuteSheetAction(p.id, onDismiss)
            if (p.isUserMade) {
                MenuRule()
                SheetAction(stringResource(Res.string.sessions_delete_project), Glyphs.Trash2, act(onDelete), destructive = true)
            }
        }
    }
}

/**
 * What a sheet is about: the world its [name] has, the name in the serif, and the [path] it lives at. Where the words say
 * more than the name ("Pinned in …"), [seed] is the name alone, so the thing keeps its world.
 */
@Composable
internal fun WorldHead(name: String, path: String? = null, seed: String = name) {
    Row(
        Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 4.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        World(seed, size = HEAD_WORLD)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                name,
                style = Theme[typography][titleStyle],
                color = Theme[colors][textColor],
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            if (path != null) Text(path, style = Theme[typography][code], color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

private val HEAD_WORLD = 52.dp

/**
 * How a sheet begins that makes a thing with a name or changes one: what it is [doing], quietly, then the [name] typed where
 * it will stand, beside the world it gives the thing.
 */
@Composable
internal fun NameHead(
    doing: String,
    name: TextFieldState,
    label: String,
    hint: String,
    enabled: Boolean = true,
    autofocus: Boolean = false,
    imeAction: ImeAction = ImeAction.Done,
    onDone: (() -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(doing, style = Theme[typography][labelStyle], color = Theme[colors][textSecondary], modifier = Modifier.semantics { heading() })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            NameWorld(name.text.toString().trim())
            NameField(name, label, hint, Modifier.weight(1f), enabled, autofocus, imeAction, onDone)
        }
    }
}

/**
 * A row of a sheet for something one can pick or act on, a project, one of its folders, a profile, a pin: its [mark] in the
 * column of the rows' icons, its [name], the [path] it is at and a quiet [detail]. The [line] under them says what a place is
 * used for, or, where a tap does something, what it does. [end] stands at the row's end: whether it is the picked one, or what
 * else can be done with it.
 */
@Composable
internal fun PlaceRow(
    name: String?,
    path: String?,
    line: String? = null,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    detail: String? = null,
    /** Whether it is one of those picked, where several can be: a tap picks it or not, and the row ends in its moon, lit or dark. */
    picked: Boolean? = null,
    end: (@Composable () -> Unit)? = null,
    mark: @Composable () -> Unit,
) {
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val ink = Theme[colors][textColor]
    val light = rememberHoverIndication(ink, shape)
    val tap = when {
        onClick == null -> Modifier
        picked != null -> Modifier.handCursor().toggleable(picked, press, light, role = Role.Checkbox, onValueChange = { onClick() })
        else -> Modifier.handCursor().clickable(press, light, onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PLACE_SIDE)
            .clip(shape)
            .background(pressFill(press))
            .then(tap)
            .heightIn(min = 60.dp)
            .padding(horizontal = SheetGutter - PLACE_SIDE, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.widthIn(min = PLACE_MARK), contentAlignment = Alignment.Center) { mark() }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (name != null) Text(name, style = lunaRowWords, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (path != null) {
                Text(
                    path,
                    style = Theme[typography][code],
                    color = Theme[colors][if (name == null) textColor else textTertiary],
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (detail != null) Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (line != null) Text(line, style = Theme[typography][bodySmall], color = Theme[colors][if (onClick != null) accentText else textSecondary])
        }
        when {
            end != null -> end()
            picked != null -> PhaseMark(if (picked) 1f else 0f, size = 14.dp, tone = if (picked) PhaseTone.Lit else PhaseTone.Quiet)
        }
    }
}

/** How far a place's light stops short of the sheet's sides, as the kit's own rows do. */
private val PLACE_SIDE = 10.dp

/** The room of a sheet row's icon, so a place's words stand under those of the rows about it. */
private val PLACE_MARK = 25.dp

/** The world of a [name] being typed: it turns to the name's own once the typing rests. */
@Composable
internal fun NameWorld(name: String, size: Dp = HEAD_WORLD) {
    var seed by remember { mutableStateOf(name) }
    LaunchedEffect(name) {
        if (name == seed) return@LaunchedEffect
        delay(NAME_RESTS_MILLIS)
        seed = name
    }
    if (lunaMotionAllowed()) Crossfade(seed, label = "world") { World(it, size = size) } else World(seed, size = size)
}

/** How long a name stands still before its world follows it. */
private const val NAME_RESTS_MILLIS = 300L

/**
 * A name, typed where it will stand: large, in the serif, on a line. [hint] stands there until there is one; [label] is what a
 * screen reader calls it.
 */
@Composable
internal fun NameField(
    state: TextFieldState,
    label: String,
    hint: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** On the desktop, takes the focus as it shows, as the kit's own field does. */
    autofocus: Boolean = false,
    imeAction: ImeAction = ImeAction.Done,
    onDone: (() -> Unit)? = null,
) {
    val requester = remember { FocusRequester() }
    if (autofocus && LocalDesktopLayout.current) {
        LaunchedEffect(Unit) {
            // A panel is only put in on the frame after it opens.
            withFrameNanos {}
            withFrameNanos {}
            runCatching { requester.requestFocus() }
        }
    }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val line = Theme[colors][if (focused) accent else strokeStrong]
    val style = Theme[typography][titleStyle]
    UnstyledTextField(
        state = state,
        enabled = enabled,
        accessibilityLabel = label,
        textStyle = style,
        textColor = Theme[colors][if (enabled) textColor else textTertiary],
        cursorBrush = SolidColor(Theme[colors][accent]),
        selectionColors = LocalTextSelectionColors.current,
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(imeAction = imeAction),
        onKeyboardAction = if (onDone != null) KeyboardActionHandler { onDone() } else null,
        interactionSource = interaction,
        modifier = modifier
            .focusRequester(requester)
            .defaultMinSize(minHeight = 52.dp)
            .drawBehind {
                val hair = 1.dp.toPx()
                drawLine(line, Offset(0f, size.height - hair / 2), Offset(size.width, size.height - hair / 2), hair)
            },
    ) {
        Box(Modifier.defaultMinSize(minHeight = 52.dp).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            TextInput(
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(hint, style = style, color = Theme[colors][textMuted], maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }
    }
}

/**
 * The keys at a sheet's foot, under everything that scrolls. The [quiet] one stands before the [lit] one, which takes the
 * width that is left; where their words don't both fit on a line each has the whole width, the lit one first.
 */
@Composable
internal fun SheetKeys(modifier: Modifier = Modifier, quiet: @Composable () -> Unit = {}, lit: @Composable () -> Unit) {
    Layout(
        content = {
            Box(propagateMinConstraints = true) { quiet() }
            Box(propagateMinConstraints = true) { lit() }
        },
        modifier = modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 14.dp),
    ) { (before, main), constraints ->
        val width = constraints.maxWidth
        val gap = 10.dp.roundToPx()
        val wants = before.maxIntrinsicWidth(Constraints.Infinity)
        val beside = wants > 0 && wants + gap + main.maxIntrinsicWidth(Constraints.Infinity) <= width
        val rest = if (beside) width - wants - gap else width
        val lead = main.measure(Constraints(minWidth = rest, maxWidth = rest))
        if (wants == 0) return@Layout layout(width, lead.height) { lead.placeRelative(0, 0) }
        val side = if (beside) wants else width
        val other = before.measure(Constraints(minWidth = side, maxWidth = side))
        if (beside) {
            val height = maxOf(lead.height, other.height)
            layout(width, height) {
                other.placeRelative(0, (height - other.height) / 2)
                lead.placeRelative(wants + gap, (height - lead.height) / 2)
            }
        } else {
            layout(width, lead.height + gap + other.height) {
                lead.placeRelative(0, 0)
                other.placeRelative(0, lead.height + gap)
            }
        }
    }
}

/**
 * Makes a project, on a sheet that begins with its name. [draft] opens it (null closes it); [busy] while the gateway is asked,
 * and [error] is why the last try didn't go through, so the form stays open to fix it. [listFolders] lists a folder's
 * subfolders on the gateway's machine, so the folder can be picked instead of typed; [makeFolder], when the gateway can, makes
 * a new one in the folder being looked through and answers why it couldn't, or null.
 */
@Composable
internal fun NewProjectDialog(
    draft: ProjectDraft?,
    busy: Boolean,
    error: Said?,
    onDismiss: () -> Unit,
    onCreate: (name: String, folder: String) -> Unit,
    listFolders: suspend (dir: String, prefix: String) -> FolderListing,
    makeFolder: (suspend (dir: String, name: String) -> Said?)? = null,
) {
    var shown by remember { mutableStateOf(draft) }
    if (draft != null) shown = draft
    val d = shown ?: return
    val name = rememberTextFieldState(d.name)
    val folder = rememberTextFieldState(d.folder)
    // The folder being looked through, while the picker shows instead of the form.
    var browsing by remember { mutableStateOf<String?>(null) }
    // Put away while the gateway is asked: it comes up again only if there is something to put right.
    var away by remember { mutableStateOf(false) }
    LaunchedEffect(busy) { if (!busy) away = false }
    // On every open, not only a different draft: a blank one equals the last, whose text would stay.
    LaunchedEffect(draft != null, d) {
        if (draft == null) return@LaunchedEffect
        name.edit { replace(0, length, d.name) }
        folder.edit { replace(0, length, d.folder) }
        browsing = null
    }
    val nameText = name.text.toString().trim()
    val submit = { if (nameText.isNotEmpty() && !busy) onCreate(nameText, folder.text.toString().trim()) }
    val dir = browsing
    val open = draft != null && !away
    BottomSheet(
        visible = open,
        onDismiss = { if (busy) away = true else onDismiss() },
        onEscape = if (dir != null) ({ browsing = null }) else null,
    ) {
        if (dir != null) {
            if (!isDesktop) PlatformBackHandler(enabled = open) { browsing = null }
            FolderPicker(dir, onOpen = { browsing = it }, listFolders = listFolders, makeFolder = makeFolder)
            SheetKeys(quiet = { Button(stringResource(Res.string.common_back), onClick = { browsing = null }, variant = ButtonVariant.Ghost, size = ButtonSize.Large) }) {
                Button(
                    stringResource(Res.string.sessions_use_this_folder),
                    onClick = {
                        folder.edit { replace(0, length, FolderPath.picked(dir)) }
                        if (nameText.isEmpty()) FolderPath.name(dir)?.let { n -> name.edit { replace(0, length, n) } }
                        browsing = null
                    },
                    size = ButtonSize.Large,
                )
            }
            return@BottomSheet
        }
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            NameHead(
                stringResource(Res.string.sessions_new_project), name,
                label = stringResource(Res.string.sessions_project_name), hint = stringResource(Res.string.moon_lists_project_hint),
                enabled = !busy, autofocus = true, imeAction = ImeAction.Next,
            )
            TextField(
                state = folder,
                modifier = Modifier.padding(horizontal = SheetGutter),
                label = stringResource(Res.string.sessions_project_folder),
                placeholder = "/home/you/projects/luna",
                supportingText = stringResource(Res.string.sessions_project_folder_hint),
                enabled = !busy,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                onKeyboardAction = { submit() },
            )
            if (!busy) {
                SheetAction(stringResource(Res.string.sessions_browse_folders), Glyphs.FolderOpen, onClick = { browsing = FolderPath.dirOf(folder.text.toString()) })
            }
            SheetNote(error?.text() ?: stringResource(Res.string.sessions_new_project_detail), wrong = error != null)
        }
        SheetKeys {
            Button(stringResource(Res.string.sessions_create), onClick = submit, size = ButtonSize.Large, enabled = nameText.isNotEmpty(), loading = busy)
        }
    }
}

/**
 * The subfolders of [dir] on the gateway's machine: tap one to go in, Up and Home to move about, and a filter
 * that narrows by name. Dot-folders show only when the filter starts with a dot. New folder, with [makeFolder],
 * makes one here and goes into it.
 */
@Composable
internal fun ColumnScope.FolderPicker(
    dir: String,
    onOpen: (String) -> Unit,
    listFolders: suspend (dir: String, prefix: String) -> FolderListing,
    makeFolder: (suspend (dir: String, name: String) -> Said?)?,
) {
    val filter = rememberTextFieldState()
    val newName = rememberTextFieldState()
    var naming by remember(dir) { mutableStateOf(false) }
    var making by remember(dir) { mutableStateOf(false) }
    // Which Create is the field's own; closing the field moves it on, so a Create still waiting is dropped.
    var makeTry by remember(dir) { mutableIntStateOf(0) }
    var relist by remember(dir) { mutableIntStateOf(0) }
    var makeError by remember(dir) { mutableStateOf<Said?>(null) }
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(dir)
    // The gateway lists and creates folders by absolute or ~/ path only.
    val canMake = makeFolder != null && FolderPath.isAbsolute(dir)
    LaunchedEffect(dir) {
        filter.edit { replace(0, length, "") }
        newName.edit { replace(0, length, "") }
    }
    val prefix = filter.text.toString()
    var listing by remember(dir) { mutableStateOf<FolderListing?>(null) }
    var failed by remember(dir) { mutableStateOf<Said?>(null) }
    LaunchedEffect(dir, relist) {
        try {
            listing = listFolders(dir, "")
            failed = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = saidOr(e.message, said(Res.string.sessions_folder_list_failed))
        }
    }
    val aside = Modifier.padding(horizontal = SheetGutter)
    SheetHeader(stringResource(Res.string.sessions_choose_folder))
    Text(dir, style = Theme[typography][code], color = Theme[colors][textSecondary], modifier = aside.padding(bottom = 10.dp))
    // A folder gone into starts at its top.
    key(dir) {
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar()) {
            TextField(state = filter, modifier = aside.padding(bottom = 6.dp), placeholder = stringResource(Res.string.sessions_folder_filter), leadingIcon = Glyphs.Search)
            FolderPath.parent(dir)?.let { up -> SheetAction(stringResource(Res.string.sessions_folder_up), Glyphs.FolderUp, onClick = { onOpen(up) }) }
            if (dir != FolderPath.HOME) SheetAction(stringResource(Res.string.sessions_folder_home), Glyphs.House, onClick = { onOpen(FolderPath.HOME) })
            if (canMake) {
                SheetAction(stringResource(Res.string.sessions_folder_new), Glyphs.FolderPlus, onClick = {
                    naming = !naming
                    makeError = null
                    if (!naming) {
                        // Closed: reopened, it starts empty, and a Create still waiting doesn't open its folder.
                        newName.edit { replace(0, length, "") }
                        makeTry++
                        making = false
                    }
                })
            }
            if (naming && canMake && makeFolder != null) {
                val name = newName.text.toString().trim()
                val valid = FolderPath.isName(name)
                val make: () -> Unit = {
                    if (valid && !making) {
                        // Set before the launch, so Done and Create in the same frame make it once.
                        making = true
                        val asked = dir
                        val thisTry = ++makeTry
                        scope.launch {
                            val error = makeFolder(asked, name)
                            if (thisTry != makeTry) {
                                // The field was closed while the gateway was asked, but it may have made the folder.
                                if (error == null && current == asked) relist++
                                return@launch
                            }
                            makeError = error
                            making = false
                            // Not if Up, Home or a folder moved the picker on while the gateway was asked.
                            if (error == null && current == asked) onOpen(FolderPath.child(asked, name))
                        }
                    }
                }
                Row(aside.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextField(
                        state = newName,
                        modifier = Modifier.weight(1f),
                        placeholder = stringResource(Res.string.sessions_folder_new_name),
                        enabled = !making,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        onKeyboardAction = { make() },
                    )
                    Button(stringResource(Res.string.sessions_create), onClick = make, variant = ButtonVariant.Secondary, enabled = valid, loading = making)
                }
                makeError?.let { Text(it.text(), style = Theme[typography][bodySmall], color = Theme[colors][danger], modifier = aside.padding(bottom = 6.dp)) }
            }
            SheetHairline()
            // Filter the listed folders client-side; dot-folders show only when the filter starts with a dot.
            val folders = listing?.folders.orEmpty()
                .filter { it.startsWith(prefix, ignoreCase = true) && (!it.startsWith(".") || prefix.startsWith(".")) }
            val reason = failed?.text()
            when {
                reason != null -> CopyableOnDesktop { Text(reason, style = Theme[typography][bodySmall], color = Theme[colors][danger], modifier = aside.padding(vertical = 10.dp)) }
                listing == null -> LunaSheetSkeleton(rows = 3)
                folders.isEmpty() -> SheetNote(stringResource(Res.string.sessions_folder_empty))
                else -> folders.forEach { SheetAction(it, Glyphs.Folder, onClick = { onOpen(FolderPath.child(dir, it)) }) }
            }
            if (reason == null && listing?.more == true) SheetNote(stringResource(Res.string.sessions_folder_more))
        }
    }
}

/** A line of a sheet that only tells something, on the sheet's own margin: quiet, or in the danger colour where something went [wrong]. */
@Composable
internal fun SheetNote(words: String, wrong: Boolean = false) = Text(
    words,
    style = Theme[typography][bodySmall],
    color = Theme[colors][if (wrong) danger else textTertiary],
    modifier = Modifier.padding(horizontal = SheetGutter, vertical = 10.dp),
)

/** Folder paths in the picker: `~/` or absolute, `/`-separated, ending in `/`. */
internal object FolderPath {
    const val HOME = "~/"

    /** The folder to start browsing at for what the field holds: home when it's blank. */
    fun dirOf(text: String): String {
        val path = text.trim().replace('\\', '/')
        return when {
            path.isEmpty() -> HOME
            path.endsWith("/") -> path
            else -> "$path/"
        }
    }

    fun child(dir: String, name: String): String = "$dir$name/"

    /** Whether [name] can be a folder's own name: not blank, no separator, not `.` or `..`. */
    fun isName(name: String): Boolean = name.isNotBlank() && '/' !in name && '\\' !in name && name != "." && name != ".."

    /** Whether [dir] starts at a root or home (`/`, `C:/`, `~/`) rather than wherever the gateway runs. */
    fun isAbsolute(dir: String): Boolean = dir.startsWith("/") || dir.startsWith(HOME) || ROOT.matches(dir.take(3))

    /** The folder above [dir], or null at a root (`/`, `C:/`). Above home is `/`. */
    fun parent(dir: String): String? {
        if (dir == HOME) return "/"
        val path = dir.removeSuffix("/")
        val cut = path.lastIndexOf('/')
        return if (cut < 0) null else path.substring(0, cut + 1)
    }

    /** What the folder field gets for [dir]: no trailing `/`, except on a root. */
    fun picked(dir: String): String = if (dir == "/" || ROOT.matches(dir)) dir else dir.removeSuffix("/")

    /** [dir]'s own name, to name a project after; null for home or a root. */
    fun name(dir: String): String? =
        picked(dir).substringAfterLast('/').takeUnless { it.isEmpty() || it == "~" || it.endsWith(":") }

    /** A Windows drive's root, like `C:/`. */
    private val ROOT = Regex("[A-Za-z]:/")
}

@Composable
internal fun RenameProjectDialog(project: Project?, onDismiss: () -> Unit, onRename: (Project, String) -> Unit) {
    var shown by remember { mutableStateOf(project) }
    if (project != null) shown = project
    val p = shown ?: return
    val name = rememberTextFieldState(p.label)
    // On every open, so a cancelled edit doesn't come back.
    val inputMode = LocalInputModeManager.current
    LaunchedEffect(project != null, p.id) { if (project != null) name.resetTo(p.label, inputMode) }
    val nameText = name.text.toString().trim()
    val submit = {
        if (nameText.isNotEmpty()) {
            onDismiss()
            if (nameText != p.label) onRename(p, nameText)
        }
    }
    Dialog(
        visible = project != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.sessions_rename_project),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.sessions_save), onClick = submit, enabled = nameText.isNotEmpty())
        },
    ) {
        NameField(
            name, label = stringResource(Res.string.sessions_project_name), hint = p.label,
            modifier = Modifier.fillMaxWidth(), autofocus = true, onDone = submit,
        )
    }
}

@Composable
internal fun DeleteProjectDialog(project: Project?, onDismiss: () -> Unit, onDelete: (Project) -> Unit) {
    var shown by remember { mutableStateOf(project) }
    if (project != null) shown = project
    val p = shown ?: return
    Dialog(
        visible = project != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.sessions_delete_project_title),
        message = stringResource(Res.string.sessions_delete_project_detail, p.label),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.sessions_delete), onClick = { onDismiss(); onDelete(p) }, variant = ButtonVariant.Danger)
        },
    )
}
