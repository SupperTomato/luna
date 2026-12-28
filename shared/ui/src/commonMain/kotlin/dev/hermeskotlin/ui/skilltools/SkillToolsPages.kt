package dev.hermeskotlin.ui.skilltools

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.capabilities.Toolset
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.GraduationCap
import dev.hermeskotlin.designsystem.icons.History
import dev.hermeskotlin.designsystem.icons.Layers
import dev.hermeskotlin.designsystem.icons.Store
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.admin.AdminSheet
import dev.hermeskotlin.ui.agents4.Agents4Page
import dev.hermeskotlin.ui.agents4.Agents4Pages
import dev.hermeskotlin.ui.agents4.LunaSkillOfferCard
import dev.hermeskotlin.ui.chat.LunaSheetCard
import dev.hermeskotlin.ui.chat.LunaSheetRow
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.CapabilitiesActions
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Which of this area's pages is open over Skills and tools, or its sheet of the ways to [more] skills. */
class SkillToolsPages {
    var more by mutableStateOf(false)
    var curator by mutableStateOf(false)
    var teach by mutableStateOf(false)
    var bundles by mutableStateOf(false)
    var toolset by mutableStateOf<Toolset?>(null)
}

@Composable
fun rememberSkillToolsPages(): SkillToolsPages = remember { SkillToolsPages() }

/**
 * What stands over the skills in their list: once, the offer of a skill about Luna, and what became of the tidying of
 * them. [onSkillsChanged] reads the list again after the curator went through it.
 */
@Composable
fun SkillUpkeepStrip(gateway: SavedGateway, profile: String?, pages: SkillToolsPages, onSkillsChanged: () -> Unit) {
    val model = curatorModel(profile)
    LaunchedEffect(gateway, profile) {
        model.onRunEnded = onSkillsChanged
        model.bind(gateway.gatewayUrl, profile)
    }
    val state by model.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Until it's answered.
        LunaSkillOfferCard(gateway.gatewayUrl)
        // A gateway from before the curator has nothing to say of it.
        if (!state.unsupported) CuratorLine(state, onOpen = { pages.curator = true }, onRetry = model::refresh)
    }
}

/**
 * The pages this area opens over Skills and tools, each closing with Back, and the sheet of the ways to more skills.
 * [toolsets] is the list as it is now, so that an open toolset's switch says what the list's does.
 */
@Composable
fun SkillToolsOverlays(
    pages: SkillToolsPages,
    gateway: SavedGateway,
    profile: String?,
    toolsets: List<Toolset>?,
    actions: CapabilitiesActions,
    onSkillsChanged: () -> Unit,
    onToolsetsChanged: () -> Unit,
) {
    if (pages.curator) Overlay(onBack = { pages.curator = false }) { CuratorPage(curatorModel(profile), onBack = { pages.curator = false }) }
    if (pages.teach) Overlay(onBack = { pages.teach = false }) { TeachSkillPage(gateway, profile, onBack = { pages.teach = false }, onSaved = onSkillsChanged) }
    if (pages.bundles) Overlay(onBack = { pages.bundles = false }) { BundlesPage(gateway, profile, onBack = { pages.bundles = false }) }
    pages.toolset?.let { opened ->
        val toolset = toolsets?.firstOrNull { it.name == opened.name } ?: opened
        Overlay(onBack = { pages.toolset = null }) {
            ToolsetSetupPage(gateway, profile, toolset, onBack = { pages.toolset = null }, onChanged = onToolsetsChanged, onEnabled = { actions.setToolsetEnabled(toolset, it) })
        }
    }
    AdminSheet(of = pages.takeIf { it.more }, onDismiss = { pages.more = false }) { shown ->
        LunaSheetTitle(stringResource(Res.string.moon_skills_more))
        LunaSheetCard {
            WayToMore(Res.string.sessions_hub_title, Res.string.moon_skills_hub_line, Glyphs.Store) { shown.more = false; actions.openHub() }
            WayToMore(Res.string.st3_teach_title, Res.string.moon_skills_teach_line, Glyphs.GraduationCap) { shown.more = false; shown.teach = true }
            WayToMore(Res.string.ag4_learned_title, Res.string.moon_skills_learned_line, Glyphs.History) { shown.more = false; Agents4Pages.open(Agents4Page.Learned(gateway.gatewayUrl, profile)) }
            WayToMore(Res.string.st3_bundles_title, Res.string.moon_skills_bundles_line, Glyphs.Layers) { shown.more = false; shown.bundles = true }
        }
    }
}

@Composable
private fun WayToMore(name: StringResource, line: StringResource, icon: ImageVector, onClick: () -> Unit) =
    LunaSheetRow(stringResource(name), subtitle = stringResource(line), icon = icon, onClick = onClick, titleMaxLines = 2, subtitleMaxLines = 3)

/** A page drawn over the one beneath, taking its taps and Back. */
@Composable
internal fun Overlay(onBack: () -> Unit, content: @Composable () -> Unit) {
    PlatformBackHandler(enabled = true, onBack = onBack)
    Box(Modifier.fillMaxSize().background(Theme[colors][background]).pointerInput(Unit) { detectTapGestures { } }) { content() }
}

/** A string with placeholders, read in composition, filled later in a click handler. */
fun interface St3Words {
    fun of(vararg args: String): String
}

@Composable
internal fun st3Words(res: StringResource, count: Int): St3Words {
    val raw = stringResource(res, *Array(count) { "\u0000$it\u0000" })
    return St3Words { args -> args.foldIndexed(raw) { i, acc, a -> acc.replace("\u0000$i\u0000", a) } }
}
