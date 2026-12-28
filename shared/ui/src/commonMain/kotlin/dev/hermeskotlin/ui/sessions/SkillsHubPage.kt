package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.capabilities.HubScan
import dev.hermeskotlin.core.capabilities.HubSkill
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.Surface
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Download
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.icons.Store
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.title as titleStyle
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.PageFoot
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.admin.AdminFold
import dev.hermeskotlin.ui.admin.AdminOutcome
import dev.hermeskotlin.ui.admin.AdminPageKey
import dev.hermeskotlin.ui.admin.AdminRowEnd
import dev.hermeskotlin.ui.admin.AdminSheet
import dev.hermeskotlin.ui.admin.AdminSheetKey
import dev.hermeskotlin.ui.admin.AdminStatementLoading
import dev.hermeskotlin.ui.admin.AdminTextLoading
import dev.hermeskotlin.ui.admin.LunaHermesBar
import dev.hermeskotlin.ui.admin.LunaHermesLabel
import dev.hermeskotlin.ui.admin.LunaHermesLook
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.skilltools.HubExtrasActions
import dev.hermeskotlin.ui.skilltools.HubExtrasSheets
import dev.hermeskotlin.ui.skilltools.OpenRow
import dev.hermeskotlin.ui.skilltools.PageFact
import dev.hermeskotlin.ui.skilltools.PageParagraph
import dev.hermeskotlin.ui.skilltools.PagePart
import dev.hermeskotlin.ui.skilltools.PageSentence
import dev.hermeskotlin.ui.skilltools.ScanFindings
import dev.hermeskotlin.ui.skilltools.ScanVerdict
import dev.hermeskotlin.ui.skilltools.SkillFactLines
import dev.hermeskotlin.ui.skilltools.blocked
import dev.hermeskotlin.ui.skilltools.partName
import dev.hermeskotlin.ui.skilltools.rememberHubExtras
import dev.hermeskotlin.ui.skilltools.skillFacts
import dev.hermeskotlin.ui.skilltools.skillReading
import dev.hermeskotlin.ui.workspace.WordKey
import dev.hermeskotlin.ui.workspace.rowPress
import kotlin.time.Clock
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Browse, search and install skills from the hub, into [profile]'s skills; [profileLabel] is how the subtitle names it. */
@Composable
internal fun SkillsHubPage(
    gateway: SavedGateway,
    profile: String?,
    profileLabel: String?,
    onBack: () -> Unit,
    onSessionExpired: () -> Unit,
    viewModel: SkillsHubViewModel,
) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    // CapabilitiesPage binds the view model and wires onSkillsChanged; bind again only so the
    // load below never runs ahead of a binding change (it does nothing when already bound).
    LaunchedEffect(gateway, profile) {
        viewModel.bind(gateway, profile)
        viewModel.openHub()
    }
    // Back leaves an open skill for the lists before it leaves the hub.
    PlatformBackHandler(enabled = state.detail != null) { viewModel.closeDetail() }
    // The search field stays composed under an open skill; it must not keep the keyboard and the typing.
    val focus = LocalFocusManager.current
    val detailOpen = state.detail != null
    LaunchedEffect(detailOpen) { if (detailOpen) focus.clearFocus() }
    // Whichever way the page leaves, its sheets go with it.
    DisposableEffect(viewModel) { onDispose { viewModel.closeHub() } }
    // The view model debounces; the page only reports what was typed.
    LaunchedEffect(viewModel) { snapshotFlow { viewModel.query.text.toString() }.collect { viewModel.search(it) } }
    LaunchedEffect(state.sessionExpired) {
        if (state.sessionExpired) {
            viewModel.consumeSessionExpired()
            onSessionExpired()
        }
    }
    val into = profileLabel ?: profile
    val extras = rememberHubExtras()
    LunaHermesLook {
        SkillsHubView(
            state,
            viewModel.query,
            viewModel,
            onBack,
            subtitle = if (into != null) stringResource(Res.string.sessions_hub_installs_into, into) else stringResource(Res.string.sessions_hub_installs_into_main),
            headerActions = { HubExtrasActions(extras) },
        )
        HubExtrasSheets(extras, gateway, profile, openInHub = viewModel::open, onSkillsChanged = { viewModel.onSkillsChanged() })
    }
}

/**
 * The hub as the first page of a small magazine: one skill picked for the day, large, then the featured and the official
 * ones as rows. A skill's own page opens over it.
 */
@Composable
internal fun SkillsHubView(
    state: SkillsHubUiState,
    query: TextFieldState,
    actions: SkillsHubActions,
    onBack: () -> Unit,
    /** Which profile it installs into. */
    subtitle: String,
    /** The head's keys: the update check and installing from a link. Without them the one key there updates everything. */
    headerActions: (@Composable RowScope.() -> Unit)? = null,
) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            // An open skill is a page over the lists; they stay composed (hidden) so they keep their scroll.
            HubBrowse(state, query, actions, onBack, subtitle, headerActions, Modifier.fillMaxSize().then(if (state.detail != null) Modifier.alpha(0f).clearAndSetSemantics { } else Modifier))
            // Swallows taps on its gaps, so none reaches the hidden lists.
            state.detail?.let { HubDetailPage(it, state, actions, into = subtitle, Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) }
        }
        state.message?.let { MessageBanner(it.text(), onDismiss = actions::dismissMessage, modifier = Modifier.padding(bottom = PageFoot)) }
    }
    HubConfirmSheet(state.confirm, actions)
}

/** The hub's head, its search and its lists. */
@Composable
private fun HubBrowse(state: SkillsHubUiState, query: TextFieldState, actions: SkillsHubActions, onBack: () -> Unit, subtitle: String, headerActions: (@Composable RowScope.() -> Unit)?, modifier: Modifier) {
    Column(modifier) {
        LunaHermesBar(stringResource(Res.string.sessions_hub_title), onBack = onBack, subtitle = subtitle) {
            when {
                state.unsupported -> Unit
                headerActions != null -> headerActions()
                UPDATE_ALL in state.running -> Box(Modifier.size(MinTouchTarget), contentAlignment = Alignment.Center) { Spinner(Modifier.size(18.dp)) }
                else -> IconButton(Glyphs.Download, contentDescription = stringResource(Res.string.sessions_hub_update_all), onClick = actions::updateAll)
            }
        }
        if (state.unsupported) {
            Box(Modifier.weight(1f).fillMaxWidth()) { EmptyState(Glyphs.Store, stringResource(Res.string.sessions_hub_unsupported), "") }
        } else {
            TextField(
                state = query,
                placeholder = stringResource(Res.string.sessions_hub_search),
                leadingIcon = Glyphs.Search,
                clearable = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.padding(start = PageCardSide, end = PageCardSide, bottom = 10.dp),
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val results = state.results
                when {
                    results != null -> HubResults(results, state, actions)
                    state.featured.items != null || state.official.items != null -> HubFront(state, actions)
                    state.featured.error != null && state.official.error != null -> HubError(state.featured.error, actions::refresh)
                    else -> ListSkeleton()
                }
            }
        }
    }
}

/** What a search found, with more of each description than the lists have: the words searched for may be in it. */
@Composable
private fun HubResults(results: Loadable<HubSkill>, state: SkillsHubUiState, actions: SkillsHubActions) {
    val found = results.items
    when {
        found == null && results.error != null -> HubError(results.error, actions::refresh)
        found == null -> ListSkeleton()
        else -> HubList {
            if (state.timedOut.isNotEmpty()) item(key = "timeout") { HubNote(stringResource(Res.string.sessions_hub_timed_out, state.timedOut.joinToString())) }
            if (found.isEmpty()) item(key = "none") { PageSentence(stringResource(Res.string.sessions_hub_no_match), Modifier.padding(top = 22.dp)) }
            hubRows("r", found, state, actions, byline = true, lines = 3)
        }
    }
}

/** The page before anything is searched for. A list that couldn't be read says so in its own place, over or under the one that could. */
@Composable
private fun HubFront(state: SkillsHubUiState, actions: SkillsHubActions) {
    val featured = state.featured.items
    val official = state.official.items
    // Chosen once for these lists: installed, it says so in its place rather than make room for the next one.
    val pick = remember(featured, state.featured.error, official) {
        // Not before the featured ones are in, whose turn it is first.
        if (featured == null && state.featured.error == null) null
        else hubPick(featured.orEmpty(), official.orEmpty(), state.installed, localMoment(Clock.System.now().toEpochMilliseconds()).epochDay)
    }
    val others = remember(featured, pick) { featured.orEmpty().filter { it.installKey != pick?.skill?.installKey } }
    val parts = remember(official, pick) { officialGroups(official.orEmpty().filter { it.installKey != pick?.skill?.installKey }) }
    HubList {
        if (pick != null) item(key = "pick") { PickedSkill(pick, state, actions) }
        if (others.isNotEmpty()) {
            item(key = "h-featured") { HubHeadline(stringResource(Res.string.sessions_hub_featured)) }
            hubRows("f", others, state, actions, byline = true)
        } else if (state.featured.error != null) {
            item(key = "h-featured") { HubHeadline(stringResource(Res.string.sessions_hub_featured)) }
            item(key = "featured-error") { HubTrouble(state.featured.error, actions::refresh) }
        }
        item(key = "h-official") {
            val many = official?.size ?: 0
            HubHeadline(stringResource(Res.string.sessions_hub_official), if (many > 0) pluralStringResource(Res.plurals.moon_skills_hub_official_line, many, many) else null)
        }
        when {
            official == null && state.official.error != null -> item(key = "official-error") { HubTrouble(state.official.error, actions::refresh) }
            official == null -> item(key = "official-loading") { HubRowsLoading() }
            official.isEmpty() -> item(key = "official-none") { HubNote(stringResource(Res.string.sessions_hub_official_empty)) }
            else -> parts.forEach { (category, inPart) ->
                item(key = "c-$category") {
                    // Uncategorised skills group under "other", which is said in the user's language; a category is the skill's own.
                    LunaHermesLabel(partName(if (category == OTHER_CATEGORY) stringResource(Res.string.sessions_skills_other) else category), Modifier.padding(top = 22.dp), count = inPart.size)
                }
                // Whose they are stands over all of them.
                hubRows("o-$category", inPart, state, actions, byline = false)
            }
        }
    }
}

/** The skill the front page shows large, and whether it is one of the [featured] ones or of Hermes's own. */
internal class HubPick(val skill: HubSkill, val featured: Boolean)

/**
 * Today's skill: one the profile doesn't have, from the featured ones while there are any, else from the official ones.
 * They take turns by the [day], so the page shows the same one until midnight.
 */
internal fun hubPick(featured: List<HubSkill>, official: List<HubSkill>, installed: Set<String>, day: Long): HubPick? {
    fun List<HubSkill>.turn(): HubSkill? {
        val missing = filter { it.installKey !in installed && it.description.isNotBlank() }
        return if (missing.isEmpty()) null else missing[day.mod(missing.size)]
    }
    return featured.turn()?.let { HubPick(it, featured = true) } ?: official.turn()?.let { HubPick(it, featured = false) }
}

/** Who a skill is from, as short as a byline is: Hermes for its own, the owner of the repository or the site it was found on, else the source's name. */
internal fun hubMaker(skill: HubSkill): String {
    if (skill.isOfficial) return "Hermes"
    fun owner(place: String): String? = place.substringAfter("://").removePrefix("github.com/").substringBefore('/').trim().ifEmpty { null }
    return skill.repo?.let(::owner)
        ?: skill.identifier.takeIf { "://" in it || skill.source == "github" }?.let(::owner)
        ?: skill.source.trim()
}

/** The official catalog by category, uncategorised ones last as "other". */
internal fun officialGroups(skills: List<HubSkill>): Map<String, List<HubSkill>> =
    skills
        .groupBy { it.category?.trim()?.lowercase()?.takeIf(String::isNotEmpty) ?: OTHER_CATEGORY }
        .toSortedMap(compareBy<String> { it == OTHER_CATEGORY }.thenBy { it })

/** [hubMaker] and how far Hermes trusts the place it is from; null when nobody is named. */
@Composable
private fun hubByline(skill: HubSkill, trust: String = skill.trustLevel): String? {
    val maker = hubMaker(skill)
    return when {
        skill.isOfficial -> stringResource(Res.string.moon_skills_hub_by_hermes)
        maker.isEmpty() -> null
        trust.lowercase() in TRUSTED -> stringResource(Res.string.moon_skills_hub_by_trusted, maker)
        trust.equals("community", ignoreCase = true) -> stringResource(Res.string.moon_skills_hub_by_community, maker)
        else -> stringResource(Res.string.moon_skills_hub_by, maker)
    }
}

private val TRUSTED = setOf("trusted", "verified", "builtin", "official")

/** The hub's one column. */
@Composable
private fun HubList(content: LazyListScope.() -> Unit) {
    val list = rememberLazyListState()
    ScrollbarBox(list, Modifier.fillMaxSize(), bottomInset = PageFoot) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(start = PageCardSide, end = PageCardSide, top = 4.dp, bottom = PageFoot), content = content)
    }
}

@Composable
private fun HubError(message: String, onRetry: () -> Unit) =
    EmptyState(Glyphs.CloudOff, stringResource(Res.string.sessions_couldnt_load), message, error = true) {
        Button(stringResource(Res.string.sessions_try_again), onClick = onRetry, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw)
    }

/** Why one of the lists isn't there, and another go at it. */
@Composable
private fun HubTrouble(why: String, onRetry: () -> Unit) {
    Column(Modifier.padding(horizontal = LunaRowInset, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AdminOutcome(why, running = false, failed = true)
        WordKey(stringResource(Res.string.sessions_try_again), onClick = onRetry)
    }
}

/** Something to know about a list, in a line that stays out of its way. */
@Composable
private fun HubNote(words: String) =
    Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.padding(start = LunaRowInset, end = LunaRowInset, top = 4.dp, bottom = 12.dp))

/** Rows on their way under a headline that is there already. */
@Composable
private fun HubRowsLoading() {
    val loading = stringResource(Res.string.sessions_loading)
    Column(Modifier.padding(top = 10.dp).clearAndSetSemantics { contentDescription = loading }, verticalArrangement = Arrangement.spacedBy(22.dp)) {
        repeat(4) { AdminStatementLoading() }
    }
}

/** One of the page's lists, set as a headline over the parts it falls into. */
@Composable
private fun HubHeadline(words: String, line: String? = null) {
    Column(Modifier.fillMaxWidth().padding(start = LunaRowInset, end = LunaRowInset, top = 38.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(words, style = Theme[typography][headingStyle], color = Theme[colors][text], modifier = Modifier.semantics { heading() })
        if (line != null) Text(line, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
    }
}

/**
 * The day's skill, on the page's one pane: why it is here, its name, what it is good for and who made it, all of which open
 * its page, and the page's one lit key.
 */
@Composable
private fun PickedSkill(pick: HubPick, state: SkillsHubUiState, actions: SkillsHubActions) {
    val skill = pick.skill
    val id = skill.installKey
    val shape = RoundedCornerShape(Theme[radii][radiusLarge])
    Surface(Modifier.padding(top = 14.dp).fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .handCursor()
                .clickable(interactionSource = null, indication = rowPress(shape), role = Role.Button) { actions.open(skill) }
                .padding(horizontal = PICK_INSET, vertical = PICK_INSET),
        ) {
            Text(
                stringResource(if (pick.featured) Res.string.moon_skills_hub_pick_featured else Res.string.moon_skills_hub_pick_official),
                style = Theme[typography][bodySmall], color = Theme[colors][textTertiary],
            )
            Text(skill.name, style = Theme[typography][titleStyle], color = Theme[colors][text], modifier = Modifier.padding(top = 6.dp).semantics { heading() })
            Text(
                skill.description.trim(), style = Theme[typography][body], color = Theme[colors][textSecondary],
                maxLines = 6, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp),
            )
            hubByline(skill)?.let { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.padding(top = 10.dp)) }
            if (id in state.installed) {
                AdminOutcome(stringResource(Res.string.sessions_hub_installed_tag), running = false, failed = false, modifier = Modifier.padding(top = 16.dp))
            } else {
                Button(stringResource(Res.string.common_install), onClick = { actions.install(skill) }, modifier = Modifier.padding(top = 18.dp), loading = id in state.running)
            }
        }
    }
}

/** From the pane's edge to what stands on it. */
private val PICK_INSET = 20.dp

private fun LazyListScope.hubRows(part: String, skills: List<HubSkill>, state: SkillsHubUiState, actions: SkillsHubActions, byline: Boolean, lines: Int = 1) {
    itemsIndexed(skills, key = { i, skill -> "$part-$i-${skill.installKey}" }) { _, skill -> HubRow(skill, state, actions, byline, lines) }
}

/** A skill as a line of contents: its name, who made it ([byline]) in quieter ink after it, what it is good for, and the word that installs it. */
@Composable
private fun HubRow(skill: HubSkill, state: SkillsHubUiState, actions: SkillsHubActions, byline: Boolean, lines: Int) {
    val maker = if (byline) hubMaker(skill) else ""
    val quiet = SpanStyle(color = Theme[colors][textTertiary], fontSize = Theme[typography][bodySmall].fontSize, fontWeight = FontWeight.Normal)
    OpenRow(
        buildAnnotatedString {
            append(skill.name)
            if (maker.isNotEmpty()) withStyle(quiet) { append("\u2002$maker") }
        },
        skill.description.trim(), onOpen = { actions.open(skill) }, lines = lines,
    ) { InstallWord(skill, state, actions) }
}

/** What a row ends with: the word that installs the skill, which turns into how the skill stands. */
@Composable
private fun InstallWord(skill: HubSkill, state: SkillsHubUiState, actions: SkillsHubActions) {
    val id = skill.installKey
    val end = Modifier.padding(end = LunaRowInset - AdminRowEnd)
    if (id in state.installed) {
        Text(stringResource(Res.string.sessions_hub_installed_tag), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = end)
    } else {
        val says = stringResource(Res.string.moon_skills_hub_install, skill.name)
        WordKey(
            stringResource(Res.string.common_install), onClick = { actions.install(skill) }, loading = id in state.running,
            modifier = end.heightIn(min = MinTouchTarget).semantics { contentDescription = says },
        )
    }
}

/**
 * One of the hub's skills, written as a catalogue would: what it is, what the gateway's security scan says of it and only
 * then the key that installs it, what it may touch, where it comes from, and the text itself. [into] is where it goes.
 */
@Composable
private fun HubDetailPage(d: HubDetail, state: SkillsHubUiState, actions: SkillsHubActions, into: String, modifier: Modifier = Modifier) {
    val skill = d.skill
    val id = skill.installKey
    val preview = d.preview
    Column(modifier) {
        LunaHermesBar(skill.name, onBack = actions::closeDetail, subtitle = hubByline(skill, preview?.trustLevel?.ifBlank { null } ?: skill.trustLevel), large = false)
        // Each skill opens at its top.
        key(id) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScrollWithBar().padding(start = PageCardSide, end = PageCardSide, top = 4.dp, bottom = PageFoot),
                verticalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                val about = preview?.description?.ifBlank { null } ?: skill.description
                if (about.isNotBlank()) PageSentence(about.trim())
                HubInstall(d, state, actions, into)
                val findings = d.scan?.findings.orEmpty()
                if (findings.isNotEmpty()) {
                    AdminFold(pluralStringResource(Res.plurals.moon_skills_scan_findings, findings.size, findings.size), openAtFirst = d.scan?.blocked == true) {
                        ScanFindings(findings, Modifier.padding(start = LunaRowInset, end = LunaRowInset, top = 6.dp))
                    }
                }
                if (preview != null) {
                    PagePart(stringResource(Res.string.moon_skills_touch)) {
                        PageParagraph(stringResource(Res.string.moon_skills_touch_detail))
                        SkillFactLines(remember(preview) { skillFacts(preview.skillMd) })
                    }
                }
                HubOrigin(d)
                HubText(d, actions)
            }
        }
    }
}

/** What the scan says, and under it the key: it is off until the scan has spoken, and stays off when the gateway refuses the skill. */
@Composable
private fun HubInstall(d: HubDetail, state: SkillsHubUiState, actions: SkillsHubActions, into: String) {
    val skill = d.skill
    val id = skill.installKey
    val side = Modifier.padding(horizontal = LunaRowInset)
    // Hermes's own are installed without waiting for it.
    val heard = d.scan != null || d.scanError != null || skill.isOfficial
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        when {
            d.scan != null -> ScanVerdict(d.scan, side)
            d.scanError != null -> AdminOutcome(d.scanError.text(), running = false, failed = true, modifier = side)
            else -> AdminOutcome(stringResource(Res.string.moon_skills_scan_running), running = true, failed = false, modifier = side)
        }
        if (id in state.installed) {
            AdminOutcome(stringResource(Res.string.sessions_hub_installed_tag), running = false, failed = false, modifier = side)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminPageKey(stringResource(Res.string.common_install), onClick = { actions.install(skill) }, enabled = heard && d.scan?.blocked != true, loading = id in state.running)
                Text(into, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = side)
            }
        }
    }
}

/** Where the skill was found and is kept, what it is filed under, and the files it brings. */
@Composable
private fun HubOrigin(d: HubDetail) {
    val skill = d.skill
    val found = skill.source.trim().takeIf { it.isNotEmpty() && !skill.isOfficial }
    val repo = (skill.repo ?: d.preview?.repo)?.trim()?.ifEmpty { null }
    val topics = d.preview?.tags?.ifEmpty { null } ?: skill.tags
    val files = d.preview?.files.orEmpty()
    if (found == null && repo == null && topics.isEmpty() && files.isEmpty()) return
    PagePart(stringResource(Res.string.moon_skills_hub_from)) {
        Column {
            if (found != null) PageFact(stringResource(Res.string.moon_skills_hub_source), found)
            if (repo != null) PageFact(stringResource(Res.string.moon_skills_hub_repo), repo, mono = true)
            if (topics.isNotEmpty()) PageFact(stringResource(Res.string.moon_skills_hub_topics), topics.joinToString(", "))
            if (files.isNotEmpty()) {
                AdminFold(pluralStringResource(Res.plurals.moon_skills_hub_files, files.size, files.size)) {
                    Column(Modifier.padding(horizontal = LunaRowInset), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        files.forEach { file -> CopyableOnDesktop { Text(file, style = Theme[typography][code], color = Theme[colors][textSecondary]) } }
                    }
                }
            }
        }
    }
}

/** The text itself. A page that a refused install opened has only its scan; there the text comes when it is asked for. */
@Composable
private fun HubText(d: HubDetail, actions: SkillsHubActions) {
    var awaited by remember { mutableStateOf(d.scan == null) }
    val read = {
        awaited = true
        actions.open(d.skill)
    }
    val words = remember(d.preview) { d.preview?.let { skillReading(it.body, it.name.ifBlank { d.skill.name }) } }
    if (words != null && words.isEmpty()) return
    val side = Modifier.padding(horizontal = LunaRowInset)
    PagePart(stringResource(Res.string.moon_skills_text)) {
        when {
            words != null -> Box(side) { CopyableOnDesktop { MarkdownText(words) } }
            d.error != null -> {
                AdminOutcome(d.error, running = false, failed = true, modifier = side)
                WordKey(stringResource(Res.string.sessions_try_again), onClick = read, modifier = side)
            }
            awaited -> AdminTextLoading(side = LunaRowInset)
            else -> WordKey(stringResource(Res.string.moon_skills_hub_read), onClick = read, modifier = side)
        }
    }
}

/** A skill the scan didn't clear outright: what it says and what it found, and the user's yes or no. */
@Composable
internal fun HubConfirmSheet(scan: HubScan?, actions: SkillsHubActions) = AdminSheet(
    scan, onDismiss = actions::cancelConfirm,
    keys = {
        AdminSheetKey(stringResource(Res.string.sessions_hub_install_anyway), onClick = actions::confirmInstall, variant = ButtonVariant.Danger)
        AdminSheetKey(stringResource(Res.string.common_cancel), onClick = actions::cancelConfirm, variant = ButtonVariant.Ghost)
    },
) { asked ->
    LunaSheetTitle(stringResource(Res.string.moon_skills_hub_ask, asked.name.ifBlank { asked.identifier.substringAfterLast('/') }))
    ScanVerdict(asked, Modifier.padding(horizontal = LunaSheetEdge))
    if (asked.findings.isNotEmpty()) ScanFindings(asked.findings, Modifier.padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 20.dp))
}
