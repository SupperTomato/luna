package dev.hermeskotlin.ui.proactive

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.WifiOff
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.inbox.LunaFeedEmpty
import dev.hermeskotlin.ui.inbox.LunaFeedInset
import dev.hermeskotlin.ui.inbox.lunaFeedPadding
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.proactive_offline
import dev.hermeskotlin.ui.resources.proactive_retry
import dev.hermeskotlin.ui.resources.proactive_tab_activity
import dev.hermeskotlin.ui.resources.proactive_tab_apps
import dev.hermeskotlin.ui.resources.proactive_tab_brief
import dev.hermeskotlin.ui.resources.proactive_tab_checkins
import dev.hermeskotlin.ui.resources.proactive_tab_goals
import dev.hermeskotlin.ui.resources.proactive_tab_ideas
import dev.hermeskotlin.ui.resources.proactive_tab_panels
import dev.hermeskotlin.ui.resources.proactive_unavailable
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Today's own pages, each opened from the overview's list. */
enum class TodayTab(val label: StringResource) {
    Brief(Res.string.proactive_tab_brief),
    CheckIns(Res.string.proactive_tab_checkins),
    Panels(Res.string.proactive_tab_panels),
    Apps(Res.string.proactive_tab_apps),
    Activity(Res.string.proactive_tab_activity),
    Ideas(Res.string.proactive_tab_ideas),
    Goals(Res.string.proactive_tab_goals),
}

/**
 * Today: the proactive assistant in one place. It opens on the overview: the day as the Moon's path, what the brief says of
 * it, what is still to come and what Hermes did, then the way into the check-ins, goals, ideas, Home panels, saved
 * mini-apps and activity, each a page of its own (back returns to the overview).
 */
@Composable
fun ProactiveTodayPage(gateway: GatewayUrl, profile: String?, visible: Boolean, onBack: () -> Unit, opener: ProactiveOpener) {
    // Null: the overview.
    var tab by rememberSaveable { mutableStateOf<String?>(null) }
    val open = tab?.let { name -> TodayTab.entries.firstOrNull { it.name == name } }
    val toOverview = { tab = null }
    PlatformBackHandler(enabled = visible && open != null, onBack = toOverview)
    when {
        // Out of sight a page keeps its head and reads nothing.
        !visible -> Column(Modifier.fillMaxSize()) { if (open == null) TodayHeader(onBack) else TodaySubpage(open, toOverview) {} }
        open == null -> TodayOverview(gateway, profile, opener, onBack, onOpen = { tab = it.name })
        else -> when (open) {
            TodayTab.Brief -> TodayBriefPage(gateway, profile, opener, toOverview)
            TodayTab.CheckIns -> CheckInsView(gateway, toOverview)
            TodayTab.Panels -> PanelsView(gateway, toOverview)
            TodayTab.Apps -> MiniAppsView(opener, toOverview)
            TodayTab.Activity -> ActivityView(gateway, profile, opener, toOverview)
            TodayTab.Ideas -> IdeasView(gateway, profile, opener, toOverview)
            TodayTab.Goals -> GoalsView(gateway, opener, toOverview)
        }
    }
}

/**
 * One of Today's own pages: its name and a line about it in the head, with what can be done with all of it ([actions]), and
 * its parts one under another. A page with nothing on it yet doesn't scroll ([scrolls]): what it says instead has the
 * whole of it.
 */
@Composable
internal fun TodaySubpage(
    tab: TodayTab,
    onBack: () -> Unit,
    subtitle: String? = null,
    scrolls: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        LunaPageHead(stringResource(tab.label), onBack = onBack, subtitle = subtitle, large = false, actions = actions)
        val rest = Modifier.fillMaxWidth().weight(1f)
        Column(if (scrolls) rest.verticalScrollWithBar().padding(lunaFeedPadding()) else rest, content = content)
    }
}

/** One of Today's pages where the app has nothing to fill it with. */
@Composable
internal fun TodayUnavailable(tab: TodayTab, onBack: () -> Unit) =
    TodaySubpage(tab, onBack, scrolls = false) { LunaFeedEmpty(stringResource(Res.string.proactive_unavailable), null, icon = Glyphs.CloudOff) }

/** In a page's place while the gateway can't be reached, with the key that tries again. */
@Composable
internal fun TodayOffline(onRetry: () -> Unit) = LunaFeedEmpty(stringResource(Res.string.proactive_offline), null, icon = Glyphs.WifiOff, error = true) {
    Button(stringResource(Res.string.proactive_retry), onClick = onRetry, variant = ButtonVariant.Secondary)
}

/** What went wrong with something done on a page, on the margin of its words. */
@Composable
internal fun TodayProblem(words: String?) {
    if (words == null) return
    CopyableOnDesktop { Text(words, style = Theme[typography][bodySmall], color = Theme[colors][danger], modifier = Modifier.padding(horizontal = LunaFeedInset, vertical = 6.dp)) }
}

/** A quiet line on a page, on the margin of its words. */
@Composable
internal fun TodayNote(words: String, modifier: Modifier = Modifier) =
    Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = modifier.padding(horizontal = LunaFeedInset, vertical = 6.dp))
