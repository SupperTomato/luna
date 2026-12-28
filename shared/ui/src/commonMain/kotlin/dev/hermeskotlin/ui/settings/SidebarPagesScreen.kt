package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.push.PushSetup
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.showsSidebarPage
import dev.hermeskotlin.core.settings.withSidebarPage
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.Switch
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.panelFill
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.GripVertical
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.ui.PageRowHeight
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.SidebarPage
import dev.hermeskotlin.ui.components.ScreenScaffold
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.NAV_PAGES
import dev.hermeskotlin.ui.sessions.navLabel
import dev.hermeskotlin.ui.sessions.navPages
import dev.hermeskotlin.ui.sessions.shownNavPages
import dev.hermeskotlin.ui.shell.LunaDestination
import dev.hermeskotlin.ui.shell.LunaMenuGroup
import dev.hermeskotlin.ui.shell.label
import dev.hermeskotlin.ui.shell.lunaMenuOrder
import dev.hermeskotlin.ui.shell.words
import kotlin.math.abs
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Settings › Sidebar pages, over the settings page: which pages the menu has, and in what order. */
@Composable
fun SidebarPagesScreen(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, onBack: () -> Unit) {
    PlatformBackHandler(enabled = true, onBack = onBack)
    SidebarPagesView(settings, onUpdate, onBack, pushAvailable = koinInject<PushSetup>().available)
}

/** The page itself, stateless so previews can draw it. */
@Composable
internal fun SidebarPagesView(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onBack: () -> Unit,
    desktop: Boolean = isDesktop,
    pushAvailable: Boolean = false,
) {
    ScreenScaffold(stringResource(Res.string.settings_sidebar_pages), onBack = onBack) {
        LunaStack(spacing = 22.dp) {
            LunaPageNote(stringResource(Res.string.settings_sidebar_pages_intro))
            LunaGroup(null) {
                SwitchRow(
                    title = stringResource(Res.string.settings_sidebar_pages_show),
                    detail = stringResource(Res.string.settings_sidebar_pages_show_detail),
                    checked = settings.sidebarNav,
                    // Off keeps which pages were left out, for when it's back on.
                    onCheckedChange = { on -> onUpdate { it.copy(sidebarNav = on) } },
                )
            }
            if (settings.sidebarNav) {
                LunaPageNote(stringResource(Res.string.moon_settings_pages_order))
                MenuPages(settings, remember(desktop, pushAvailable) { navPages(desktop, pushAvailable) }, onUpdate)
            }
        }
    }
}

/**
 * The menu's places in their order and under the names they have there, each with a handle to carry it by and a switch
 * for every page it opens. What the menu has no place for comes last, and stays there.
 */
@Composable
private fun MenuPages(settings: AppSettings, pages: List<SidebarPage>, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val places = remember(pages) { LunaDestination.entries.filter { it.pagesAmong(pages).isNotEmpty() } }
    val heights = remember { mutableMapOf<LunaDestination, Int>() }
    val carried = remember(settings.lunaMenuOrder, places) { CarriedPlaces(lunaMenuOrder(settings.lunaMenuOrder), places, heights) }
    val save = {
        val names = carried.order.map { it.name }
        onUpdate { it.copy(lunaMenuOrder = names) }
    }
    for (group in LunaMenuGroup.entries) {
        val name = group.words
        if (name != null) {
            LunaGroup(stringResource(name)) {
                val inGroup = carried.placesOf(group)
                for (place in inGroup) {
                    // Keyed, so a place that changes with another stays in the hand.
                    key(place) {
                        MenuPlace(place, carried, Modifier.onSizeChanged { heights[place] = it.height }) {
                            place.pagesAmong(pages).forEachIndexed { i, page ->
                                // One alone in its group has nowhere to go: no handle that does nothing.
                                PageRow(page, settings, onUpdate) { if (i == 0 && inGroup.size > 1) PlaceHandle(place, carried, save) }
                            }
                        }
                    }
                }
            }
        }
    }
    LunaGroup(null) {
        for (page in pages) if (LunaDestination.of(page) == null) PageRow(page, settings, onUpdate)
    }
}

/** The pages this place stands for that belong here: those of [pages], and Chats and Bots, which can't be switched off but have their place in the order. */
private fun LunaDestination.pagesAmong(pages: List<SidebarPage>): List<SidebarPage> = this.pages.filter { it in pages || it !in NAV_PAGES }

/** One place of the menu with its rows ([content]). Carried, it is lifted off the page and goes with the finger. */
@Composable
private fun MenuPlace(place: LunaDestination, carried: CarriedPlaces, modifier: Modifier, content: @Composable () -> Unit) {
    val held = carried.held == place
    Column(
        modifier
            .fillMaxWidth()
            .zIndex(if (held) 1f else 0f)
            .graphicsLayer { translationY = if (held) carried.shift else 0f }
            // Opaque, so that the rows it passes don't read through it.
            .then(if (held) Modifier.glass(RoundedCornerShape(Theme[radii][radiusMedium]), panelFill(), floating = true) else Modifier),
    ) { content() }
}

/** A page by its name with the switch that shows or hides it, and the [handle] of its place before it. */
@Composable
private fun PageRow(page: SidebarPage, settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, handle: @Composable () -> Unit = {}) {
    val name = stringResource(navLabel(page))
    val switched = page in NAV_PAGES
    // Without a switch there is nothing to set, so nothing for the search to find.
    val drawn = if (switched) settingRowShown(name) else LocalLunaSettingsRecorder.current == null
    if (!drawn) return
    val shown = !switched || settings.showsSidebarPage(page.name)
    val presses = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .lunaSettingTarget(name)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .indication(presses, LocalIndication.current),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(HANDLE)) { handle() }
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = PageRowHeight)
                .then(
                    if (!switched) Modifier else Modifier.handCursor().toggleable(
                        value = shown,
                        interactionSource = presses,
                        indication = null,
                        role = Role.Switch,
                        onValueChange = { on -> onUpdate { it.withSidebarPage(page.name, on) } },
                    ),
                )
                // The name stands where every row's words do after a mark.
                .padding(start = LunaRowInset + LunaMarkColumn + LunaMarkGap - HANDLE, end = LunaRowInset, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LunaRowTitle(name, Theme[colors][if (shown) text else textTertiary], Modifier.weight(1f))
            if (switched) Switch(shown)
        }
    }
}

/** What a place is carried by: a finger or the mouse on it, the arrow keys, or a screen reader's own actions. */
@Composable
private fun PlaceHandle(place: LunaDestination, carried: CarriedPlaces, onSave: () -> Unit) {
    val name = stringResource(Res.string.moon_settings_page_move, stringResource(place.label))
    val upWords = stringResource(Res.string.sessions_move_up)
    val downWords = stringResource(Res.string.sessions_move_down)
    val save by rememberUpdatedState(onSave)
    val step = { up: Boolean -> carried.step(place, up).also { moved -> if (moved) save() } }
    val inGroup = carried.placesOf(place.group)
    val presses = remember { MutableInteractionSource() }
    val keys = if (!isDesktop) Modifier else Modifier
        .onKeyEvent { event ->
            when {
                event.type != KeyEventType.KeyDown -> false
                event.key == Key.DirectionUp -> step(true)
                event.key == Key.DirectionDown -> step(false)
                else -> false
            }
        }
        .focusable(interactionSource = presses)
    Box(
        Modifier
            .size(width = HANDLE, height = MinTouchTarget)
            .clip(RoundedCornerShape(Theme[radii][radiusSmall]))
            .indication(presses, LocalIndication.current)
            .handCursor()
            .pointerInput(place, carried) {
                detectVerticalDragGestures(
                    onDragStart = { carried.take(place) },
                    onDragEnd = { if (carried.drop()) save() },
                    onDragCancel = { if (carried.drop()) save() },
                ) { change, by ->
                    change.consume()
                    carried.carry(by)
                }
            }
            .then(keys)
            .semantics {
                contentDescription = name
                customActions = listOfNotNull(
                    CustomAccessibilityAction(upWords) { step(true) }.takeIf { place != inGroup.first() },
                    CustomAccessibilityAction(downWords) { step(false) }.takeIf { place != inGroup.last() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        UnstyledIcon(Glyphs.GripVertical, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(20.dp))
    }
}

/** The handle's target: as wide as keeps its dots in the middle of the column every row's mark stands in. */
private val HANDLE = LunaRowInset * 2 + LunaMarkColumn

/**
 * The menu's [order] while one of its places is carried. It takes its neighbour's place as soon as half of that one's
 * height is behind it, so the others make way under the finger. [places] are the ones on this page, [heights] how tall
 * each stands there: one has two pages, and a long name takes two lines.
 */
private class CarriedPlaces(saved: List<LunaDestination>, private val places: List<LunaDestination>, private val heights: Map<LunaDestination, Int>) {
    var order by mutableStateOf(saved)
        private set
    var held by mutableStateOf<LunaDestination?>(null)
        private set

    /** The order when [held] was taken. */
    private var before = saved

    /** How far the finger has carried [held] from the place it has in [order]. */
    private var offset by mutableFloatStateOf(0f)

    /** How far from its place [held] is drawn: at the top and at the end of its group there is no further to go. */
    val shift: Float
        get() {
            val place = held ?: return 0f
            val group = placesOf(place.group)
            return offset.coerceIn(
                if (place == group.first()) 0f else Float.NEGATIVE_INFINITY,
                if (place == group.last()) 0f else Float.POSITIVE_INFINITY,
            )
        }

    fun placesOf(group: LunaMenuGroup): List<LunaDestination> = order.filter { it.group == group && it in places }

    fun take(place: LunaDestination) {
        held = place
        before = order
        offset = 0f
    }

    fun carry(by: Float) {
        val place = held ?: return
        offset += by
        while (true) {
            val group = placesOf(place.group)
            val down = offset > 0f
            val next = group.getOrNull(group.indexOf(place) + if (down) 1 else -1) ?: return
            val height = heights[next] ?: return
            if (abs(offset) <= height / 2f) return
            order = menuPlaceMoved(order, group, place, up = !down)
            offset += if (down) -height else height
        }
    }

    /** Lets go of [held]; true when it isn't where it was taken from. */
    fun drop(): Boolean {
        held = null
        return order != before
    }

    /** [place] one further [up] or down; false when there is nowhere to go. */
    fun step(place: LunaDestination, up: Boolean): Boolean {
        val next = menuPlaceMoved(order, placesOf(place.group), place, up)
        return (next != order).also { order = next }
    }
}

/**
 * [order] with [place] taken past its neighbour among [shown], [up] or down, and past whatever stands between the two that
 * this device doesn't show. The same order where there is no neighbour on that side.
 */
internal fun menuPlaceMoved(order: List<LunaDestination>, shown: List<LunaDestination>, place: LunaDestination, up: Boolean): List<LunaDestination> {
    val at = shown.indexOf(place)
    val neighbour = (if (at < 0) null else shown.getOrNull(if (up) at - 1 else at + 1)) ?: return order
    val rest = order - place
    val to = rest.indexOf(neighbour) + if (up) 0 else 1
    return rest.take(to) + place + rest.drop(to)
}

/** The Sidebar pages row's line in Settings: all of them, none, or how many of them show. */
@Composable
internal fun sidebarPagesSummary(settings: AppSettings, pushAvailable: Boolean): String {
    val all = navPages(isDesktop, pushAvailable).size
    val shown = shownNavPages(settings, isDesktop, pushAvailable).size
    return when (shown) {
        0 -> stringResource(Res.string.settings_sidebar_pages_off)
        all -> stringResource(Res.string.settings_sidebar_pages_all)
        else -> pluralStringResource(Res.plurals.settings_sidebar_pages_count, shown, shown, all)
    }
}
