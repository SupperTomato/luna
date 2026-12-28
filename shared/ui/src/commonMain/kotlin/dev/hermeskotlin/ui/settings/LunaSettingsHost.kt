package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.FoldsItsHead
import dev.hermeskotlin.designsystem.components.TellsTheHead
import dev.hermeskotlin.designsystem.components.VerticalScrollbar
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.components.rememberHeadFold
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.shell.turnsPage
import dev.hermeskotlin.ui.windowControlsHeight
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import org.jetbrains.compose.resources.stringResource

/**
 * The Luna look for Settings and the pages it opens: the shared rows take their settings look, tags by their titles,
 * every row answers a finger the same way, and the row a search result asked for lights up.
 */
@Composable
internal fun LunaSettingsLook(target: LunaSettingsTarget?, content: @Composable () -> Unit) {
    val tags = LunaSettingsTags.entries.associate { (title, tags) -> stringResource(title) to tags }
    CompositionLocalProvider(
        LocalLunaSettingsLook provides true,
        LocalLunaSettingsTags provides tags,
        LocalLunaSettingsTarget provides target,
        LocalIndication provides rememberLunaPress(),
        content = content,
    )
}

/** Opens a page of its own over Settings, as its row does. */
internal fun lunaOpenOverlay(page: LunaSettingsPage, d: LunaSettingsDeps) {
    when (page) {
        LunaSettingsPage.SidebarPages -> d.onOpenSidebarPages()
        LunaSettingsPage.NotifyMore -> Notify3SettingsNav.open = true
        LunaSettingsPage.Approvals -> dev.hermeskotlin.ui.approvals3.Approvals3Nav.page = dev.hermeskotlin.ui.approvals3.Approvals3Page.Main
        LunaSettingsPage.PhoneTools -> d.onOpenPhoneTools()
        LunaSettingsPage.ConnectedDevices -> d.onOpenConnectedDevices()
        LunaSettingsPage.SensitivePowers -> SensitiveControlNav.open = true
        LunaSettingsPage.Messages4 -> Messages4Nav.open = true
        LunaSettingsPage.PhoneControl4 -> PhoneControl4Nav.open = true
        LunaSettingsPage.Triggers -> EntryAutomation3Nav.open = true
        else -> Unit
    }
}

/**
 * Settings as pages: the root's categories with the search over them, a category's groups or sub-pages, and the
 * search's results. Back climbs the pages, then leaves Settings ([onBack]).
 */
@Composable
internal fun LunaSettingsHost(d: LunaSettingsDeps, nav: LunaSettingsNav, onBack: () -> Unit) {
    val search = rememberTextFieldState()
    val query = search.text.toString()

    // Back takes one thing off at a time: the page on top, then words typed over the root's list, then Settings. The
    // search's page takes its words with it, or the root would come up as their results.
    fun back() {
        val left = nav.page
        when {
            nav.back() -> if (left == LunaSettingsPage.Search) search.clearText()
            search.text.isNotBlank() -> search.clearText()
            else -> onBack()
        }
    }
    PlatformBackHandler(enabled = nav.stack.size > 1 || query.isNotBlank()) { back() }

    // A found row stays asked for only until it has lit up.
    val target = nav.target
    LaunchedEffect(target) {
        if (target != null) {
            delay(2600)
            if (nav.target == target) nav.target = null
        }
    }

    // A page under another keeps its place, so Back returns to the row it left; one opened anew starts at its top.
    val places = rememberSaveableStateHolder()
    LaunchedEffect(nav.stack) { LunaSettingsPage.entries.filter { it !in nav.stack }.forEach { places.removeState(it.name) } }

    val open: (LunaSettingsPage) -> Unit = { page -> if (page.overlay) lunaOpenOverlay(page, d) else nav.open(page) }
    val openPage: (LunaSettingsPage) -> Unit = { page ->
        search.clearText()
        // The root under it is its list again, not where the results were scrolled to.
        places.removeState(LunaSettingsPage.Root.name)
        nav.goTo(page)
    }
    val openHit: (LunaSettingsHit) -> Unit = { hit ->
        val page = hit.page
        openPage(if (page.overlay) page.parent ?: LunaSettingsPage.Root else page)
        if (page.overlay) lunaOpenOverlay(page, d)
        nav.light(hit.title)
    }
    LunaSettingsLook(nav.target) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Theme[colors][dev.hermeskotlin.designsystem.background])
                .halo()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            val page = nav.page
            Box(Modifier.fillMaxSize().turnsPage(page, nav.stack.size), contentAlignment = Alignment.TopCenter) {
                key(page) {
                    places.SaveableStateProvider(page.name) {
                        val scroll = rememberScrollState()
                        // New words show their matches from the top.
                        LaunchedEffect(search, scroll) { snapshotFlow { search.text.toString() }.drop(1).collect { scroll.scrollTo(0) } }
                        val fold = rememberHeadFold(page, lunaMotionAllowed())
                        FoldsItsHead(fold) { Column(Modifier.widthIn(max = 640.dp).fillMaxSize().nestedScroll(fold)) {
                            when (page) {
                                LunaSettingsPage.Root -> {
                                    LunaPageHead(stringResource(Res.string.common_settings), { back() }, maxLines = 1)
                                    LunaSearchField(search, Modifier.padding(start = LunaPageGutter, end = LunaPageGutter, bottom = 12.dp))
                                }
                                LunaSettingsPage.Search -> {
                                    LunaPageBar(stringResource(page.titleRes), onBack = { back() }, onSearch = null)
                                    val focus = remember { FocusRequester() }
                                    LunaSearchField(search, Modifier.padding(start = LunaPageGutter, end = LunaPageGutter, bottom = 12.dp).focusRequester(focus))
                                    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                                }
                                else -> LunaPageBar(
                                    stringResource(page.titleRes),
                                    onBack = { back() },
                                    onSearch = { nav.open(LunaSettingsPage.Search) },
                                    category = page.category?.let { stringResource(it.titleRes) },
                                )
                            }
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .fadeWhereMore(scroll)
                                    .verticalScroll(scroll)
                                    .padding(start = LunaPageGutter, end = LunaPageGutter, top = 4.dp, bottom = 32.dp),
                            ) {
                                val searching = page == LunaSettingsPage.Search || (page == LunaSettingsPage.Root && query.isNotBlank())
                                if (searching) {
                                    LunaSearchPane(d, query, openPage, openHit)
                                } else if (page == LunaSettingsPage.Root) {
                                    LunaSettingsRoot(d, open)
                                } else {
                                    CompositionLocalProvider(LocalLunaSettingsPage provides page) {
                                        LunaSettingsPageBody(page, d, open)
                                    }
                                }
                            }
                        }
                            TellsTheHead(scroll)
                        }
                        // Below the window's buttons, which sit over this corner.
                        VerticalScrollbar(
                            scroll,
                            Modifier.align(Alignment.TopEnd).fillMaxHeight().padding(top = windowControlsHeight() + 4.dp, bottom = 4.dp, end = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

/** The search's results for [query]: the pages of that name, and the rows of the pages drawn unseen beside them. */
@Composable
private fun LunaSearchPane(d: LunaSettingsDeps, query: String, onPage: (LunaSettingsPage) -> Unit, onOpen: (LunaSettingsHit) -> Unit) {
    val recorder = remember { LunaSettingsRecorder() }
    if (query.isNotBlank()) {
        LunaSettingsIndex(recorder, lunaSettingsSearchedPages()) { page -> LunaSettingsPageBody(page, d, onOpen = {}) }
        // The rows say their words once the unseen pages are drawn: until then it can't be told that nothing matched.
        if (recorder.entries.isEmpty()) return
    }
    val names = LunaSettingsPage.drawn.filter(::lunaSettingsPageShown).associateWith { stringResource(it.titleRes) }
    val hits by remember(recorder, query) { derivedStateOf { lunaSettingsSearch(recorder.entries, query) } }
    LunaSettingsResults(query, lunaSettingsPageSearch(names, query), hits, onPage, onOpen)
}

/** The pages the search looks through: every page this platform has. */
internal fun lunaSettingsSearchedPages(): List<LunaSettingsPage> =
    LunaSettingsPage.entries.filter { it != LunaSettingsPage.Root && it != LunaSettingsPage.Search && lunaSettingsPageShown(it) }

/** A page's head inside Settings: Back, its title under the [category] it's in on a sub-page, and the search. */
@Composable
internal fun LunaPageBar(title: String, onBack: () -> Unit, onSearch: (() -> Unit)?, category: String? = null) =
    LunaPageHead(title, onBack, over = category, large = false) {
        if (onSearch != null) {
            IconButton(Glyphs.Search, contentDescription = stringResource(Res.string.luna_settings_search_title), onClick = onSearch, tint = Theme[colors][textSecondary])
        }
    }

/** The field the search's words go in. */
@Composable
private fun LunaSearchField(state: TextFieldState, modifier: Modifier) {
    val focus = LocalFocusManager.current
    TextField(
        state = state,
        placeholder = stringResource(Res.string.luna_settings_search_hint),
        leadingIcon = Glyphs.Search,
        clearable = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        // The list already shows the matches; the keyboard's Search key puts the keyboard away to see them.
        onKeyboardAction = { focus.clearFocus() },
        modifier = modifier,
    )
}
