package dev.hermeskotlin.ui.appearance3

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.appearance3.Appearance3Marketplace
import dev.hermeskotlin.core.appearance3.Appearance3MarketplaceExtension
import dev.hermeskotlin.core.appearance3.Appearance3Tokens
import dev.hermeskotlin.core.appearance3.Appearance3VsCodeTheme
import dev.hermeskotlin.core.appearance3.appearance3ParsePalette
import dev.hermeskotlin.core.appearance3.appearance3ParseVsCodeTheme
import dev.hermeskotlin.core.appearance3.appearance3VsCodeIsDark
import dev.hermeskotlin.core.appearance3.appearance3VsCodePalette
import dev.hermeskotlin.core.chat.compactCount
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.Appearance3Settings
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.backup.FootKey
import dev.hermeskotlin.ui.chat.LunaSheetRow
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** What the VS Code sheet shows: a search's results, one extension's themes, or where it went wrong. */
internal sealed interface Appearance3VsCodeStep {
    data object Idle : Appearance3VsCodeStep
    data object Searching : Appearance3VsCodeStep
    data class Results(val found: List<Appearance3MarketplaceExtension>) : Appearance3VsCodeStep
    data class Fetching(val extension: Appearance3MarketplaceExtension) : Appearance3VsCodeStep
    data class Themes(val extension: Appearance3MarketplaceExtension, val themes: List<Appearance3VsCodeTheme>) : Appearance3VsCodeStep
    data class Failed(val message: String?) : Appearance3VsCodeStep
}

/**
 * Colour themes from the VS Code Marketplace. A search on a tap finds extensions; one of them, fetched on a tap, takes the
 * sheet over with its themes, each a piece of its own sky; and one of those sets the dark colours of the palette or the
 * light ones, whichever it is. Only a theme's JSON is read: the extension is kept in memory and dropped.
 */
@Composable
internal fun Appearance3VsCodeSheet(
    visible: Boolean,
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    val market = remember(visible) { if (visible) KoinPlatform.getKoinOrNull()?.getOrNull<Appearance3Marketplace>() else null }
    val query = rememberTextFieldState()
    var step by remember { mutableStateOf<Appearance3VsCodeStep>(Appearance3VsCodeStep.Idle) }
    // What the last search found: one goes back to it from an extension without asking again.
    var found by remember { mutableStateOf<Appearance3VsCodeStep.Results?>(null) }
    var applied by remember { mutableStateOf<ThemeLook?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    fun run(next: Appearance3VsCodeStep, work: suspend () -> Appearance3VsCodeStep) {
        job?.cancel()
        step = next
        job = scope.launch {
            step = try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Appearance3VsCodeStep.Failed(e.message)
            }
        }
    }
    fun search() {
        if (market == null) return
        found = null
        run(Appearance3VsCodeStep.Searching) { Appearance3VsCodeStep.Results(market.search(query.text.toString())).also { found = it } }
    }
    fun open(extension: Appearance3MarketplaceExtension) {
        if (market == null) return
        run(Appearance3VsCodeStep.Fetching(extension)) {
            val themes = market.themes(extension.id).themes.mapNotNull { appearance3ParseVsCodeTheme(it.contents, it.label, it.uiTheme) }
            if (themes.isEmpty()) Appearance3VsCodeStep.Failed(null) else Appearance3VsCodeStep.Themes(extension, themes)
        }
    }
    fun back() {
        job?.cancel()
        applied = null
        step = found ?: Appearance3VsCodeStep.Idle
    }
    val extension = when (val now = step) {
        is Appearance3VsCodeStep.Fetching -> now.extension
        is Appearance3VsCodeStep.Themes -> now.extension
        else -> null
    }
    BottomSheet(visible = visible, onDismiss = { job?.cancel(); onDismiss() }, onEscape = if (extension != null) ({ back() }) else null) {
        if (extension != null) {
            SheetHeader(extension.displayName, extensionLine(extension))
        } else {
            SheetHeader(stringResource(Res.string.a3_vscode_title), stringResource(Res.string.a3_vscode_detail))
            // The hint is a label, not a placeholder: it is too long to stand whole in the field.
            TextField(
                state = query,
                modifier = Modifier.fillMaxWidth().padding(horizontal = SheetGutter),
                label = stringResource(Res.string.a3_vscode_search_hint),
                leadingIcon = Glyphs.Search,
                clearable = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = { search() },
            )
        }
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(min = 140.dp).verticalScrollWithBar()) {
            when (val now = step) {
                Appearance3VsCodeStep.Idle -> SheetNote(stringResource(Res.string.a3_vscode_idle), Modifier.padding(top = 16.dp))
                Appearance3VsCodeStep.Searching, is Appearance3VsCodeStep.Fetching -> LunaSheetSkeleton(rows = 5)
                is Appearance3VsCodeStep.Results -> Extensions(now.found, { open(it) })
                is Appearance3VsCodeStep.Themes -> Themes(now.themes, settings.appearance3) { look ->
                    val source = "VS Code · ${look.name} (${now.extension.id})"
                    onUpdate {
                        val a3 = it.appearance3
                        it.copy(
                            appearance3 = if (look.dark) a3.copy(customPalette = true, paletteDark = look.palette, paletteSource = source)
                            else a3.copy(customPalette = true, paletteLight = look.palette, paletteSource = source),
                        )
                    }
                    applied = look
                }
                is Appearance3VsCodeStep.Failed -> {
                    SheetProblem(now.message ?: stringResource(Res.string.a3_vscode_failed), Modifier.padding(top = 16.dp))
                    // An extension that can't be read leaves the others to try.
                    found?.let { Extensions(it.found, { open(it) }) }
                }
            }
            if (extension == null) SheetNote(stringResource(Res.string.a3_vscode_privacy), Modifier.padding(top = 16.dp, bottom = 4.dp))
        }
        Column(Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (extension != null) {
                applied?.let {
                    Text(
                        stringResource(if (it.dark) Res.string.a3_vscode_applied_dark else Res.string.a3_vscode_applied_light, it.name),
                        style = Theme[typography][bodySmall],
                        color = Theme[colors][textSecondary],
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                FootKey(stringResource(Res.string.a3_vscode_back), onClick = { back() }, variant = ButtonVariant.Secondary)
            } else {
                FootKey(
                    stringResource(Res.string.a3_vscode_search),
                    onClick = { search() },
                    enabled = market != null,
                    loading = step == Appearance3VsCodeStep.Searching,
                )
            }
        }
    }
}

/** Who made [extension] and how many have it. */
@Composable
private fun extensionLine(extension: Appearance3MarketplaceExtension): String =
    stringResource(Res.string.moon_settings_vscode_by, extension.publisher, compactCount(extension.installs))

@Composable
private fun Extensions(found: List<Appearance3MarketplaceExtension>, onOpen: (Appearance3MarketplaceExtension) -> Unit) {
    if (found.isEmpty()) {
        SheetNote(stringResource(Res.string.a3_vscode_none), Modifier.padding(top = 16.dp))
        return
    }
    Column(Modifier.fillMaxWidth().padding(start = PageCardSide, end = PageCardSide, top = 8.dp)) {
        for (extension in found) {
            LunaSheetRow(extension.displayName, subtitle = extensionLine(extension), onClick = { onOpen(extension) }, titleMaxLines = 2, subtitleMaxLines = 2)
        }
    }
}

/** One theme of an extension as the palette would take it: whether it's for the dark colours, and what it makes of them. */
private class ThemeLook(theme: Appearance3VsCodeTheme) {
    val name = theme.name
    val dark = appearance3VsCodeIsDark(theme)
    val palette = appearance3VsCodePalette(theme)
    private val seen = appearance3ParsePalette(palette)
    val ground = Color(seen.getValue(Appearance3Tokens.BACKGROUND))
    val light = Color(seen.getValue(Appearance3Tokens.ACCENT))
}

/** An extension's [themes], the dark ones apart from the light, the one in use lit. */
@Composable
private fun Themes(themes: List<Appearance3VsCodeTheme>, a3: Appearance3Settings, onPick: (ThemeLook) -> Unit) {
    val looks = remember(themes) { themes.map(::ThemeLook) }
    for (dark in listOf(true, false)) {
        val these = looks.filter { it.dark == dark }
        if (these.isNotEmpty()) {
            SheetPart(stringResource(if (dark) Res.string.a3_vscode_dark else Res.string.a3_vscode_light))
            val worn = if (dark) a3.paletteDark else a3.paletteLight
            Box(Modifier.padding(horizontal = SheetGutter, vertical = 4.dp)) {
                SkyChoices(these.map { Sky(it.name, it.ground, it.light, a3.customPalette && worn == it.palette) { onPick(it) } })
            }
        }
    }
}
