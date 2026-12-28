package dev.hermeskotlin.ui.appearance3

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.appearance3.Appearance3FontCategory
import dev.hermeskotlin.core.appearance3.Appearance3FontFamily
import dev.hermeskotlin.core.appearance3.Appearance3FontState
import dev.hermeskotlin.core.appearance3.Appearance3FontStore
import dev.hermeskotlin.core.appearance3.appearance3FontsMatching
import dev.hermeskotlin.core.settings.APPEARANCE3_SYSTEM_FONT
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.LocalAccentPalette
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.heading as headingType
import dev.hermeskotlin.designsystem.hermesFontFamilyFromFiles
import dev.hermeskotlin.designsystem.hermesTheme
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.darkStyleScheme
import dev.hermeskotlin.ui.home.lunaNight
import dev.hermeskotlin.ui.lunaLightScheme
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.lunaRowWords
import dev.hermeskotlin.ui.settings.rememberLunaPress
import dev.hermeskotlin.ui.update.DoneLine
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** The line a typeface is shown with: letters of every shape and a few figures. */
private const val SAMPLE = "The quick brown fox 0123"

/** How tall the list stands where the window has the room, so that a search doesn't pull the sheet down with it. */
private val LIST_HEIGHT = 640.dp

/**
 * The typefaces the app can be set in, the way a specimen shows them: Luna's own pair, the device's and, on a Galaxy, the
 * ones installed on the phone, each with its name and a line of text in its own letters. After them the catalogue, by name
 * and size. One of it is downloaded only when it's tapped; from then on it is shown as the others are, and worn by the app.
 */
@Composable
internal fun Appearance3FontSheet(
    visible: Boolean,
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    val store = remember { KoinPlatform.getKoinOrNull()?.getOrNull<Appearance3FontStore>() }
    val galaxy = rememberAppearance3Galaxy()
    val search = rememberTextFieldState()
    var category by remember { mutableStateOf<Appearance3FontCategory?>(null) }
    val galaxyFont = settings.appearance3Device.galaxyFont
    val typeface = settings.appearance3.typeface
    fun pick(id: String) = onUpdate {
        it.copy(appearance3 = it.appearance3.copy(typeface = id), appearance3Device = it.appearance3Device.copy(galaxyFont = ""))
    }
    BottomSheet(visible = visible, onDismiss = onDismiss) {
        SheetHeader(stringResource(Res.string.a3_typeface), stringResource(Res.string.a3_typeface_detail))
        TextField(
            state = search,
            modifier = Modifier.fillMaxWidth().padding(horizontal = SheetGutter),
            placeholder = stringResource(Res.string.a3_font_search),
            leadingIcon = Glyphs.Search,
            clearable = true,
        )
        val query = search.text.toString()
        val families = remember(query, category) { appearance3FontsMatching(query, category) }
        val galaxyFonts by produceState(emptyList<Appearance3GalaxyChoice>(), galaxy, visible) {
            if (visible && galaxy != null) value = runCatching { galaxy.installed() }.getOrDefault(emptyList())
        }
        val shownGalaxy = galaxyFonts.filter { query.isBlank() || query.trim().lowercase() in it.label.lowercase() }
        // The Galaxy font whose package gave no font when it was tapped.
        var unread by remember { mutableStateOf<String?>(null) }
        val scope = rememberCoroutineScope()
        val list = rememberLazyListState()
        LaunchedEffect(query, category) { list.scrollToItem(0) }
        FadingColumn(Modifier.fillMaxWidth().weight(1f, fill = false).height(LIST_HEIGHT), state = list) {
            // In the list rather than over it: a window with little height has none to spare for them.
            item("kinds") { Kinds(category, onPick = { category = it }) }
            if (query.isBlank() && category == null) {
                item("own") {
                    InOwnTypefaces(settings) {
                        Specimen(
                            stringResource(Res.string.moon_settings_typeface_own),
                            face = null,
                            picked = galaxyFont.isBlank() && typeface.isBlank(),
                            onPick = { pick("") },
                        )
                    }
                }
                item("system") {
                    Specimen(
                        stringResource(Res.string.a3_font_system),
                        face = FontFamily.Default,
                        picked = galaxyFont.isBlank() && typeface == APPEARANCE3_SYSTEM_FONT,
                        onPick = { pick(APPEARANCE3_SYSTEM_FONT) },
                    )
                }
            }
            if (galaxy != null && shownGalaxy.isNotEmpty() && category == null) {
                item("galaxy") { SheetPart(stringResource(Res.string.a3_font_galaxy)) }
                items(shownGalaxy, key = { "galaxy:" + it.pkg }) { choice ->
                    val face by produceState<FontFamily?>(null, choice.pkg) { value = runCatching { galaxy.preview(choice.pkg) }.getOrNull() }
                    Specimen(
                        choice.label,
                        face,
                        picked = galaxyFont == choice.pkg,
                        onPick = {
                            scope.launch {
                                val copied = runCatching { galaxy.copy(choice.pkg) }.getOrDefault(false)
                                unread = if (copied) null else choice.pkg
                                if (copied) onUpdate { it.copy(appearance3Device = it.appearance3Device.copy(galaxyFont = choice.pkg)) }
                            }
                        },
                        problem = if (unread == choice.pkg) stringResource(Res.string.a3_font_galaxy_failed) else null,
                    )
                }
            }
            item("catalogue") { SheetPart(stringResource(Res.string.a3_font_catalogue), stringResource(Res.string.a3_font_tap_download)) }
            if (families.isEmpty()) item("none") { SheetNote(stringResource(Res.string.a3_font_none, query.trim())) }
            items(families, key = { "font:" + it.id }) { family ->
                CatalogueRow(family, store, picked = galaxyFont.isBlank() && typeface == family.id, onPick = { pick(family.id) })
            }
            item("source") { SheetNote(stringResource(Res.string.a3_font_source), Modifier.padding(top = 16.dp)) }
        }
    }
}

/** Which kind of letters the list keeps to; all of them to begin with. */
@Composable
private fun Kinds(category: Appearance3FontCategory?, onPick: (Appearance3FontCategory?) -> Unit) {
    val kinds = listOf<Pair<Appearance3FontCategory?, String>>(
        null to stringResource(Res.string.a3_font_all),
        Appearance3FontCategory.Sans to stringResource(Res.string.a3_font_sans),
        Appearance3FontCategory.Rounded to stringResource(Res.string.a3_font_rounded),
        Appearance3FontCategory.Serif to stringResource(Res.string.a3_font_serif),
        Appearance3FontCategory.Mono to stringResource(Res.string.a3_font_mono),
    )
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = SheetGutter, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((kind, name) in kinds) Chip(name, selected = category == kind, onClick = { onPick(kind) })
    }
}

/**
 * [content] in the typefaces Luna ships with, whatever the app is set in: its serif for a name and its sans for a line. The
 * colours stay the ones [settings] give.
 */
@Composable
private fun InOwnTypefaces(settings: AppSettings, content: @Composable () -> Unit) {
    val plain = remember(settings) {
        settings.copy(appearance3 = settings.appearance3.copy(typeface = ""), appearance3Device = settings.appearance3Device.copy(galaxyFont = ""))
    }
    val theme = rememberAppearance3Theme(plain, LocalAccentPalette.current)
    hermesTheme(theme.palette, theme.look)(if (lunaNight()) darkStyleScheme(settings) else lunaLightScheme(settings)) { content() }
}

/** A typeface of the catalogue: as a specimen once it's here, before that by its name, how large it is and how far the download is. */
@Composable
private fun CatalogueRow(family: Appearance3FontFamily, store: Appearance3FontStore?, picked: Boolean, onPick: () -> Unit) {
    val state = store?.state(family.id)?.collectAsState()?.value ?: Appearance3FontState.NotInstalled
    val face = remember(family.id, state) {
        if (state == Appearance3FontState.Installed) store?.installedFiles(family.id)?.let { runCatching { hermesFontFamilyFromFiles(it) }.getOrNull() } else null
    }
    val scope = rememberCoroutineScope()
    // A tap downloads the family when it isn't here and makes it the app's: until it's in, the app keeps to its own.
    val take = {
        if (state !is Appearance3FontState.Installed && state !is Appearance3FontState.Downloading) store?.download(family.id)
        onPick()
    }
    if (state == Appearance3FontState.Installed) {
        Specimen(family.name, face, picked, take) {
            // The one in use stays: there is nothing to take its place.
            if (!picked) {
                IconButton(
                    Glyphs.Trash2,
                    contentDescription = stringResource(Res.string.a3_font_delete_named, family.name),
                    onClick = { scope.launch { store?.delete(family.id) } },
                )
            }
        }
        return
    }
    FaceRow(picked, take) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FaceName(family.name, picked, lunaRowWords.copy(fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Medium))
            when (state) {
                is Appearance3FontState.Downloading -> {
                    Text(stringResource(Res.string.a3_font_downloading), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                    DoneLine(if (state.total > 0) (state.bytes * 100 / state.total).toInt() else 0)
                }
                is Appearance3FontState.Failed -> FaceProblem(stringResource(Res.string.a3_font_failed))
                // Picked on another device: this one has yet to fetch it.
                else -> if (picked) Text(stringResource(Res.string.a3_font_tap_download), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            }
        }
        Text(appearance3Size(family.bytes), style = Theme[typography][caption], color = Theme[colors][textTertiary])
    }
}

/** A typeface that is here: its [name] large and a line of text, both in its own [face] (in the app's until that has loaded). */
@Composable
private fun Specimen(
    name: String,
    face: FontFamily?,
    picked: Boolean,
    onPick: () -> Unit,
    problem: String? = null,
    after: @Composable () -> Unit = {},
) {
    FaceRow(picked, onPick, after) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FaceName(name, picked, Theme[typography][headingType].setIn(face))
            Text(SAMPLE, style = Theme[typography][body].setIn(face), color = Theme[colors][textTertiary])
            if (problem != null) FaceProblem(problem)
        }
    }
}

/** This style in the letters of [face], or as it is without one. */
private fun TextStyle.setIn(face: FontFamily?): TextStyle = if (face == null) this else copy(fontFamily = face)

/** The row of one typeface, a tap on which puts it on, and what else can be done with it [after]. */
@Composable
private fun FaceRow(picked: Boolean, onPick: () -> Unit, after: @Composable () -> Unit = {}, content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = PageCardSide), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                .handCursor()
                .selectable(selected = picked, interactionSource = null, indication = rememberLunaPress(), role = Role.RadioButton, onClick = onPick)
                .heightIn(min = 52.dp)
                .padding(horizontal = LunaRowInset, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
        after()
    }
}

/** A typeface's name, with a small moon after the one that's [picked]. */
@Composable
private fun FaceName(name: String, picked: Boolean, style: TextStyle) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = style, color = Theme[colors][if (picked) textColor else textSecondary], modifier = Modifier.weight(1f, fill = false))
        if (picked) PhaseMark(1f, size = 10.dp)
    }
}

/** Why a typeface can't be had, in its own row. */
@Composable
private fun FaceProblem(words: String) {
    Text(
        words,
        style = Theme[typography][bodySmall],
        color = Theme[colors][danger],
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** A size in KB or MB, as the picker shows a download's. */
internal fun appearance3Size(bytes: Long): String =
    if (bytes >= 1_000_000) "${(bytes / 100_000) / 10.0} MB" else "${(bytes + 999) / 1000} KB"

/** One Galaxy font installed on the phone. */
data class Appearance3GalaxyChoice(val pkg: String, val label: String)

/** The Galaxy fonts installed on a Samsung phone, copied into the app when picked. */
interface Appearance3Galaxy {
    /** The installed fonts, by name (reads the package list). */
    suspend fun installed(): List<Appearance3GalaxyChoice>

    /** [pkg]'s font, for its row. */
    suspend fun preview(pkg: String): FontFamily?

    /** Copies [pkg]'s font file into the app, so the next start needs neither the package list nor the package. */
    suspend fun copy(pkg: String): Boolean
}

/** This phone's Galaxy fonts; null where there are none to read (the desktop). */
@Composable
internal expect fun rememberAppearance3Galaxy(): Appearance3Galaxy?
