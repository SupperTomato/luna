package dev.hermeskotlin.ui.plugins

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.plugins.DashboardPlugin
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Puzzle
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PageFoot
import dev.hermeskotlin.ui.admin.AdminHint
import dev.hermeskotlin.ui.admin.AdminRow
import dev.hermeskotlin.ui.admin.AdminRowsLoading
import dev.hermeskotlin.ui.admin.LunaHermesBar
import dev.hermeskotlin.ui.admin.LunaHermesLabel
import dev.hermeskotlin.ui.admin.inGroups
import dev.hermeskotlin.ui.admin.tabular
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.app_try_again
import dev.hermeskotlin.ui.resources.gwadmin_plugins_installed
import dev.hermeskotlin.ui.resources.luna_settings_about_detail
import dev.hermeskotlin.ui.resources.moon_skills_plugins_bundled
import dev.hermeskotlin.ui.resources.moon_skills_plugins_elsewhere
import dev.hermeskotlin.ui.resources.plugins_detail
import dev.hermeskotlin.ui.resources.plugins_empty
import dev.hermeskotlin.ui.resources.plugins_empty_detail
import dev.hermeskotlin.ui.resources.plugins_error
import dev.hermeskotlin.ui.resources.plugins_open
import dev.hermeskotlin.ui.resources.plugins_title
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * The sidebar's Plugins page: the gateway's dashboard plugins that bring a page of their own, such as Kanban. Tapping one
 * opens its page in the app, served by the gateway itself.
 */
@Composable
internal fun PluginsPage(
    gateway: SavedGateway,
    profile: String?,
    onBack: () -> Unit,
    onSessionExpired: () -> Unit,
    onOpenPlugin: (DashboardPlugin) -> Unit,
    viewModel: PluginsViewModel = koinViewModel(),
) {
    // A list read for another gateway or profile never shows under this one, even for the frame before bind() runs.
    val state = viewModel.state.collectAsStateWithLifecycle().value.takeIf { it.owner == (gateway.gatewayUrl to profile) } ?: PluginsUiState()
    LaunchedEffect(gateway, profile) { viewModel.bind(gateway, profile) }
    // Consume before the callback: the route changes on it, and the view model outlives the screen,
    // so a stale flag must not bounce the next mount after a fresh sign-in.
    LaunchedEffect(state.sessionExpired) {
        if (state.sessionExpired) {
            viewModel.consumeSessionExpired()
            onSessionExpired()
        }
    }
    // Hermes GenUI opens its dashboards in the app (GenUiDashboardsPage.kt); the rest open their pages.
    GenUiPluginsHost(gateway, profile, onOpenPlugin) { open -> PluginsView(state, onBack = onBack, onOpenPlugin = open, onRetry = viewModel::refresh) }
}

/** The page's layout, apart from its view model, so a preview can draw it from sample data. */
@Composable
internal fun PluginsView(
    state: PluginsUiState,
    onBack: () -> Unit,
    onOpenPlugin: (DashboardPlugin) -> Unit,
    onRetry: () -> Unit,
) {
    val parts = remember(state.plugins) { pluginParts(state.openable) }
    Column(Modifier.fillMaxSize()) {
        LunaHermesBar(stringResource(Res.string.plugins_title), onBack = onBack, subtitle = stringResource(Res.string.plugins_detail))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.plugins == null && state.error != null -> EmptyState(Glyphs.CloudOff, stringResource(Res.string.plugins_error), state.error, error = true) {
                    Button(stringResource(Res.string.app_try_again), onClick = onRetry, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw)
                }
                state.plugins == null -> Box(Modifier.padding(horizontal = PageCardSide, vertical = 4.dp)) { AdminRowsLoading(rows = 4) }
                parts.isEmpty() -> EmptyState(Glyphs.Puzzle, stringResource(Res.string.plugins_empty), stringResource(Res.string.plugins_empty_detail))
                else -> PluginList(parts, onOpenPlugin)
            }
        }
    }
}

/** Whose a plugin is: put on this gateway by the people who use it, or there because it ships with Hermes. */
internal enum class PluginOrigin { Installed, Bundled }

/** The plugins in the page's two parts, the installed ones first, each part in the gateway's own order. A part with nothing in it isn't there. */
internal fun pluginParts(plugins: List<DashboardPlugin>): List<Pair<PluginOrigin, List<DashboardPlugin>>> =
    plugins.inGroups(PluginOrigin.entries) { if (it.source == "bundled") PluginOrigin.Bundled else PluginOrigin.Installed }

@Composable
private fun PluginList(parts: List<Pair<PluginOrigin, List<DashboardPlugin>>>, onOpen: (DashboardPlugin) -> Unit) {
    val list = rememberLazyListState()
    ScrollbarBox(list, Modifier.fillMaxSize(), bottomInset = PageFoot) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(start = PageCardSide, end = PageCardSide, top = 4.dp, bottom = PageFoot)) {
            parts.forEachIndexed { i, (origin, plugins) ->
                item(key = "h-$origin") {
                    val name = stringResource(if (origin == PluginOrigin.Installed) Res.string.gwadmin_plugins_installed else Res.string.moon_skills_plugins_bundled)
                    LunaHermesLabel(name, Modifier.padding(top = if (i > 0) 28.dp else 0.dp), count = plugins.size)
                }
                items(plugins, key = { "p-${it.name}" }) { plugin -> PluginRow(plugin, onOpen = { onOpen(plugin) }) }
            }
            // Where the rest of a plugin's life is: this page only opens them.
            item(key = "elsewhere") { Box(Modifier.padding(top = 28.dp)) { AdminHint(stringResource(Res.string.moon_skills_plugins_elsewhere)) } }
        }
    }
}

/** One plugin: its world, the same it has in the gateway's admin pages, its name, all of what it adds, and its version at the other margin. */
@Composable
private fun PluginRow(plugin: DashboardPlugin, onOpen: () -> Unit) {
    val opens = stringResource(Res.string.plugins_open, plugin.label)
    val version = plugin.version?.trim().orEmpty()
    AdminRow(
        plugin.label, plugin.description,
        // The row takes the tap; a screen reader is told what it does.
        Modifier.semantics { onClick(label = opens, action = null) },
        seed = plugin.name,
        end = if (version.isNotEmpty()) { { PluginVersion(version) } } else null,
        onClick = onOpen,
    )
}

/** A bare figure, as a page number stands in a table of contents; read out, it says what it is. */
@Composable
private fun PluginVersion(version: String) {
    val says = stringResource(Res.string.luna_settings_about_detail, version)
    Text(version, style = Theme[typography][bodySmall].tabular(), color = Theme[colors][textTertiary], modifier = Modifier.clearAndSetSemantics { contentDescription = says })
}
