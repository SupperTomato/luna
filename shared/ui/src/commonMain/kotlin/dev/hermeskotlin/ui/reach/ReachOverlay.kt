package dev.hermeskotlin.ui.reach

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.Surface
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.approvals3.rememberAsked
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.ScreenScaffold
import dev.hermeskotlin.ui.components.ScreenScaffoldEdge
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaGroupLabel
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.LunaStack
import dev.hermeskotlin.ui.settings.lunaRowWords
import dev.hermeskotlin.ui.transport.TransportPages
import dev.hermeskotlin.ui.transport.Transports4Overlay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The full-screen pages this area adds, opened from Settings, the help card or the chat. */
sealed interface ReachPage {
    /** Everything the phone needs, checked in one go. */
    data object Doctor : ReachPage

    /** What works on the gateway in use, and why not. */
    data object Capabilities : ReachPage

    /** [gateway]'s certificates, extra headers, proxy and wake-up (by its saved address). */
    data class Options(val gateway: String) : ReachPage

    /** Troubleshooting [gateway], opened at the step that failed. */
    data class Repair(val gateway: String) : ReachPage
}

object ReachPages {
    private val _open = MutableStateFlow<ReachPage?>(null)
    val open: StateFlow<ReachPage?> = _open.asStateFlow()

    fun show(page: ReachPage) {
        _open.value = page
    }

    fun close() {
        _open.value = null
    }
}

/**
 * Drawn once over the whole app (App.kt): the local-network permission's dialogs, its ask when the saved gateway's
 * connection was held back, and whichever page of this area is open.
 */
@Composable
fun ReachOverlay() {
    ReachLocalNetworkDialogs()
    ReachAskOnBlockedConnection()
    val page by ReachPages.open.collectAsState()
    // The page that was open stays to be seen while it fades out.
    val shown = rememberAsked(page)
    AnimatedVisibility(page != null, enter = fadeIn(), exit = fadeOut()) {
        PlatformBackHandler(enabled = page != null) { ReachPages.close() }
        when (shown) {
            null -> Unit
            ReachPage.Doctor -> ReachDoctorPage()
            ReachPage.Capabilities -> ReachCapabilitiesPage()
            is ReachPage.Options -> ReachOptionsPage(shown.gateway)
            is ReachPage.Repair -> ReachRepairPage(shown.gateway)
        }
    }
    // Ways in: a gateway's SSH or relay, the tailnet node, the SSH terminal (transport/Transports4Pages.kt).
    Transports4Overlay()
}

/** Closes the page on top: a way in's, as those are drawn over this area's, else this area's own. */
private fun closeTopPage() {
    if (TransportPages.open.value != null) TransportPages.close() else ReachPages.close()
}

/**
 * A page of this area, or of the ways in: its title with Back, a quiet line under it ([subtitle]) and its parts one after
 * another. [edge] is how far its panes stand in from the page's sides. It is drawn over the app, which gets none of the
 * presses that land beside what the page has.
 */
@Composable
internal fun ReachPageScaffold(title: String, subtitle: String? = null, edge: Dp = ScreenScaffoldEdge, content: @Composable ColumnScope.() -> Unit) {
    ScreenScaffold(title, onBack = ::closeTopPage, modifier = Modifier.pointerInput(Unit) {}) {
        Column(Modifier.fillMaxWidth().padding(horizontal = edge - ScreenScaffoldEdge), verticalArrangement = Arrangement.spacedBy(28.dp)) {
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textSecondary],
                    modifier = Modifier.padding(horizontal = PageGutter - edge),
                )
            }
            content()
        }
    }
}

/** A part of a page on a pane under its name: words, fields and keys as they come, [detail] first. */
@Composable
internal fun ReachGroup(title: String, detail: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LunaGroupLabel(title)
        Surface(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = LunaRowInset, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (detail != null) Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                content()
            }
        }
    }
}

/**
 * Settings that belong together: their name in the serif, what they are for on the page under it, and the [rows] on one
 * pane, or on the page itself where there is only one of them ([flat]).
 */
@Composable
internal fun ReachSection(title: String, detail: String? = null, flat: Boolean = false, rows: @Composable ColumnScope.() -> Unit) {
    LunaStack(spacing = if (flat) 2.dp else 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LunaGroupLabel(title)
            if (detail != null) {
                Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.padding(horizontal = LunaRowInset))
            }
        }
        LunaGroup(null, flat = flat, content = rows)
    }
}

/** A row of a [ReachSection] with more than one thing in it: its words, fields and keys one under another. */
@Composable
internal fun ReachRow(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

/** A key among a row's words: as wide as what it says, and tall enough for a finger. [lit] is for the one thing a page is about. */
@Composable
internal fun ReachKey(words: String, onClick: () -> Unit, lit: Boolean = false, enabled: Boolean = true, loading: Boolean = false) {
    Button(
        words,
        onClick = onClick,
        modifier = Modifier.heightIn(min = MinTouchTarget),
        variant = if (lit) ButtonVariant.Primary else ButtonVariant.Secondary,
        enabled = enabled,
        loading = loading,
    )
}

/**
 * One thing that was looked at: a small moon ([lit], in [tone]) that says how it stands, its [name] with a [value] at the
 * row's end, what was [found], and under them what can be done about it ([fix]). [said] is what a screen reader hears for
 * the moon where no words say it. What waits for the user is said in that colour.
 */
@Composable
internal fun ReachFinding(
    name: String,
    lit: Float,
    tone: PhaseTone = PhaseTone.Lit,
    said: String? = null,
    value: String? = null,
    found: String? = null,
    fix: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val words = lunaRowWords
    // The moon stands on the name's first line, however large the text is and however much follows.
    val line = with(LocalDensity.current) { words.lineHeight.toDp() }
    Column(Modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = if (fix != null) 14.dp else 9.dp)) {
        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(LunaMarkGap)) {
            Box(Modifier.width(LunaMarkColumn).height(line), contentAlignment = Alignment.Center) {
                PhaseMark(lit, size = 14.dp, tone = tone, contentDescription = said)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(name, style = words, color = Theme[colors][text], modifier = Modifier.weight(1f).alignByBaseline())
                    if (value != null) {
                        Text(value, style = Theme[typography][bodySmall].copy(fontFeatureSettings = "tnum"), color = Theme[colors][textSecondary], modifier = Modifier.alignByBaseline())
                    }
                }
                if (found != null) {
                    Text(found, style = Theme[typography][bodySmall], color = Theme[colors][if (tone == PhaseTone.NeedsYou) eclipse else textTertiary])
                }
            }
        }
        if (fix != null) {
            Column(Modifier.padding(start = LunaMarkColumn + LunaMarkGap, top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = fix)
        }
    }
}
