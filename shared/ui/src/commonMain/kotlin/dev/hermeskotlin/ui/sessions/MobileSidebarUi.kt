package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.projects.Project
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Badge
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.SectionLabel
import dev.hermeskotlin.designsystem.components.TalkMoonButton
import dev.hermeskotlin.designsystem.components.Tooltip
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.navPressTint
import dev.hermeskotlin.designsystem.components.pressFill
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.earthshine
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.SquarePen
import dev.hermeskotlin.designsystem.label as labelStyle
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.sidebar as sidebarColor
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.SidebarPage
import dev.hermeskotlin.ui.arrowFocus
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaIconTile
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The places of the sidebar's own dock. */
internal enum class MobileSidebarTab { Chats, Bots, Hub }

/**
 * What the chat list can be narrowed to, over it: a project, and the chats that wait for the user or have a turn going. Each
 * shows only while there is something to pick, or while it is what the list is narrowed to.
 */
@Composable
internal fun MobileContextRow(
    projects: List<Project>,
    selectedProject: Project?,
    onSelectProject: (Project?) -> Unit,
    onNewProject: (() -> Unit)?,
    onProjectOptions: (Project, Rect?) -> Unit,
    attentionFilter: AttentionFilter,
    runningCount: Int,
    needsAttentionCount: Int,
    onSelectAttention: (AttentionFilter) -> Unit,
    projectsAsChips: Boolean = false,
) {
    val showNeeds = needsAttentionCount > 0 || attentionFilter == AttentionFilter.NeedsAttention
    val showRunning = runningCount > 0 || attentionFilter == AttentionFilter.Running
    // Without a project yet there is only the way to make one, which stands with the filters.
    val newProject = onNewProject.takeIf { projects.isEmpty() && !projectsAsChips }
    val showProjects = projects.isNotEmpty() || onNewProject != null
    if (!showProjects && !showNeeds && !showRunning) return
    Column(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (showProjects && projectsAsChips) {
            ProjectChips(projects, selectedProject, onSelectProject, onNewProject, onProjectOptions)
        } else if (projects.isNotEmpty()) {
            // On a line of its own, so that a long name keeps its width in a narrow sidebar.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                ProjectMenuButton(projects, selectedProject, onSelectProject)
                ProjectActions(selectedProject, onNewProject, onProjectOptions)
            }
        }
        if (newProject != null || showNeeds || showRunning) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (newProject != null) Chip(stringResource(Res.string.sessions_new_project), selected = false, onClick = newProject)
                if (showNeeds) StateChip(AttentionFilter.NeedsAttention, needsAttentionCount, Theme[colors][eclipse], attentionFilter, onSelectAttention)
                if (showRunning) StateChip(AttentionFilter.Running, runningCount, Theme[colors][earthshine], attentionFilter, onSelectAttention)
            }
        }
    }
}

/** Narrows the list to the chats in one [state], of which there are [count]. Picked again it lets them all back in. */
@Composable
private fun StateChip(state: AttentionFilter, count: Int, light: Color, picked: AttentionFilter, onPick: (AttentionFilter) -> Unit) {
    val words = stringResource(state.label)
    val on = state == picked
    Chip(
        words,
        selected = on,
        onClick = { onPick(if (on) AttentionFilter.All else state) },
        modifier = Modifier.semantics { contentDescription = if (count > 0) "$words, $count" else words },
        count = count.takeIf { it > 0 },
        countColor = light,
    )
}

/**
 * The foot of the sidebar where the app's own bar isn't drawn: its places in words, a small moon under the open one, and New
 * chat as the one lit key beside them. With a single place there is nothing to choose, and New chat has the whole width.
 */
@Composable
internal fun MobileBottomDock(
    tabs: List<MobileSidebarTab>,
    selectedTab: MobileSidebarTab,
    onSelectTab: (MobileSidebarTab) -> Unit,
    botsBadge: Int,
    hubBadge: Int,
    message: Said?,
    onDismissMessage: () -> Unit,
    onNewChat: () -> Unit,
    modifier: Modifier = Modifier,
    tabFocus: Map<MobileSidebarTab, FocusRequester> = remember { MobileSidebarTab.entries.associateWith { FocusRequester() } },
) {
    val ground = Theme[colors][sidebarColor]
    val newChat = stringResource(Res.string.sessions_new_chat)
    Column(modifier.fillMaxWidth()) {
        // What scrolls behind the dock goes into the dark before it reaches the words.
        Box(Modifier.fillMaxWidth().height(18.dp).background(Brush.verticalGradient(listOf(ground.copy(alpha = 0f), ground))))
        Column(Modifier.fillMaxWidth().background(ground)) {
            if (message != null) {
                MessageBanner(message.text(), onDismiss = onDismissMessage, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
            }
            if (tabs.size <= 1) {
                Button(
                    newChat, onNewChat, Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                    size = ButtonSize.Large, leadingIcon = Glyphs.SquarePen, accessibleLabel = newChat,
                )
                return@Column
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .height(DOCK_HEIGHT)
                        .onPreviewKeyEvent { event ->
                            if (!isDesktop || event.type != KeyEventType.KeyDown ||
                                event.isAltPressed || event.isCtrlPressed || event.isMetaPressed
                            ) return@onPreviewKeyEvent false
                            val step = when (event.key) {
                                Key.DirectionLeft -> -1
                                Key.DirectionRight -> 1
                                else -> return@onPreviewKeyEvent false
                            }
                            val next = tabs.getOrNull(tabs.indexOf(selectedTab) + step) ?: return@onPreviewKeyEvent false
                            tabFocus.getValue(next).requestFocus()
                            onSelectTab(next)
                            true
                        }
                        .selectableGroup(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEach { tab ->
                        val name = stringResource(
                            when (tab) {
                                MobileSidebarTab.Chats -> Res.string.sessions_mode_chats
                                MobileSidebarTab.Bots -> Res.string.sessions_mode_bots
                                MobileSidebarTab.Hub -> Res.string.sessions_tab_hub
                            },
                        )
                        val waiting = when (tab) {
                            MobileSidebarTab.Chats -> 0
                            MobileSidebarTab.Bots -> botsBadge
                            MobileSidebarTab.Hub -> hubBadge
                        }
                        var cut by remember(name) { mutableStateOf(false) }
                        Tooltip(if (cut) name else "", Modifier.weight(1f).fillMaxHeight()) {
                            DockPlace(name, waiting, open = tab == selectedTab, focus = tabFocus.getValue(tab), onCut = { cut = it }) { onSelectTab(tab) }
                        }
                    }
                }
                TalkMoonButton(onNewChat, newChat, Glyphs.SquarePen, size = DOCK_HEIGHT)
            }
        }
    }
}

private val DOCK_HEIGHT = 54.dp

/**
 * One place of the dock: its [name], how many things are [waiting] there, and under the [open] one a small moon. [onCut] is
 * told whether the name had to be cut short.
 */
@Composable
private fun DockPlace(name: String, waiting: Int, open: Boolean, focus: FocusRequester, onCut: (Boolean) -> Unit, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val ink = Theme[colors][if (open) textColor else textTertiary]
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Box(
        Modifier
            .fillMaxSize()
            .clip(shape)
            .handCursor()
            .navPressTint(press, ink)
            .focusRequester(focus)
            .clickable(press, rememberHoverIndication(ink, shape), role = Role.Tab, onClick = onClick)
            .semantics(mergeDescendants = true) {
                selected = open
                contentDescription = if (waiting > 0) "$name, $waiting" else name
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                name,
                style = Theme[typography][labelStyle].copy(fontWeight = if (open) FontWeight.SemiBold else FontWeight.Medium),
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { onCut(it.isLineEllipsized(0)) },
                modifier = Modifier.weight(1f, fill = false),
            )
            if (waiting > 0) Badge(waiting)
        }
        if (open) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).size(5.dp).background(Theme[colors][accent], CircleShape))
    }
}

/** One destination row shown on the sidebar's Hub. */
internal data class HubEntry(
    val page: SidebarPage,
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val badge: Int = 0,
    val selected: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * The Hub: the sidebar's other pages, so that they don't crowd the chats. First what goes on (the inbox, what is scheduled,
 * what was put away), then the agent's own, each with what it is for and how much waits there.
 */
@Composable
internal fun MobileHubView(entries: List<HubEntry>, modifier: Modifier = Modifier) {
    val (activity, agent) = entries.partition { it.page in HUB_ACTIVITY }
    Column(
        modifier
            .fillMaxSize()
            .arrowFocus()
            .verticalScrollWithBar()
            .padding(start = PageCardSide, end = PageCardSide, bottom = LocalFooterInset.current),
    ) {
        HubGroup(stringResource(Res.string.sessions_hub_activity), activity)
        HubGroup(stringResource(Res.string.sessions_hub_agent), agent)
    }
}

private val HUB_ACTIVITY = setOf(SidebarPage.Inbox, SidebarPage.Scheduled, SidebarPage.Archived)

@Composable
private fun HubGroup(name: String, entries: List<HubEntry>) {
    if (entries.isEmpty()) return
    SectionLabel(name, Modifier.padding(start = LunaRowInset, end = LunaRowInset, top = 16.dp, bottom = 4.dp))
    entries.forEach { HubRow(it) }
}

@Composable
private fun HubRow(entry: HubEntry) {
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val ink = Theme[colors][textColor]
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(shape)
            .background(pressFill(press, rest = if (entry.selected) Theme[colors][surface2] else Color.Transparent))
            .handCursor()
            .clickable(press, rememberHoverIndication(ink, shape), role = Role.Button, onClick = entry.onClick)
            .semantics { if (entry.selected) selected = true }
            .padding(horizontal = LunaRowInset, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LunaIconTile(entry.icon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(entry.title, style = lunaRowWords, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(entry.subtitle, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (entry.badge > 0) {
            val unread = pluralStringResource(Res.plurals.sessions_unread_count, entry.badge, entry.badge)
            Badge(entry.badge, Modifier.clearAndSetSemantics { contentDescription = unread })
        }
    }
}

/** Subtitle for each Hub entry, matching the page's purpose in plain words. */
internal fun hubSubtitle(page: SidebarPage): StringResource = when (page) {
    SidebarPage.Inbox -> Res.string.sessions_hub_inbox_detail
    SidebarPage.Scheduled -> Res.string.sessions_hub_scheduled_detail
    SidebarPage.Archived -> Res.string.sessions_hub_archived_detail
    SidebarPage.Capabilities -> Res.string.sessions_hub_capabilities_detail
    SidebarPage.Plugins -> Res.string.sessions_hub_plugins_detail
    SidebarPage.Insights -> Res.string.sessions_hub_insights_detail
    SidebarPage.SubscriptionUsage -> Res.string.sessions_hub_subscription_usage_detail
    SidebarPage.Magpie -> Res.string.sessions_hub_magpie_detail
    SidebarPage.Config -> Res.string.sessions_hub_config_detail
    SidebarPage.Today -> Res.string.proactive_today_detail
    SidebarPage.Chats -> Res.string.sessions_mode_chats
    SidebarPage.Bots -> Res.string.sessions_mode_bots
}

/** The pane under a chat that waits for the user, at the top of the list: the one row that has one, as it is the one that needs them. */
@Composable
internal fun PriorityWaitingCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth().padding(vertical = 2.dp).glass(RoundedCornerShape(Theme[radii][radiusMedium]), Theme[colors][surface2])) { content() }
}
