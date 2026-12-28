package dev.hermeskotlin.ui.magpie

import androidx.compose.ui.graphics.vector.ImageVector
import dev.hermeskotlin.designsystem.icons.Bot
import dev.hermeskotlin.designsystem.icons.BookOpen
import dev.hermeskotlin.designsystem.icons.Boxes
import dev.hermeskotlin.designsystem.icons.ChartColumn
import dev.hermeskotlin.designsystem.icons.ChartLine
import dev.hermeskotlin.designsystem.icons.FlaskConical
import dev.hermeskotlin.designsystem.icons.Gauge
import dev.hermeskotlin.designsystem.icons.GitMerge
import dev.hermeskotlin.designsystem.icons.LayoutDashboard
import dev.hermeskotlin.designsystem.icons.Layers
import dev.hermeskotlin.designsystem.icons.LibraryBig
import dev.hermeskotlin.designsystem.icons.ListOrdered
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.MessagesSquare
import dev.hermeskotlin.designsystem.icons.Mic
import dev.hermeskotlin.designsystem.icons.Plug
import dev.hermeskotlin.designsystem.icons.RadioTower
import dev.hermeskotlin.designsystem.icons.Ruler
import dev.hermeskotlin.designsystem.icons.Server
import dev.hermeskotlin.designsystem.icons.Shield
import dev.hermeskotlin.designsystem.icons.Wrench
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.StringResource

/** The plugin's own three groups of tabs, which also set the tabs' order. The page lists them by [MagpiePart]. */
enum class MagpieGroup(val label: StringResource, val icon: ImageVector) {
    Usage(Res.string.magpie_group_usage, Glyphs.ChartColumn),
    Accounts(Res.string.magpie_group_accounts, Glyphs.Layers),
    Gateway(Res.string.magpie_group_gateway, Glyphs.Server),
}

/**
 * The Magpie page's tabs, the desktop page's eighteen, in its order: each with its group, name, one-line [hint] and
 * icon. Each tab reads its own routes of the plugin, so one that fails leaves the others working.
 */
enum class MagpieTab(val group: MagpieGroup, val label: StringResource, val hint: StringResource, val icon: ImageVector) {
    Overview(MagpieGroup.Usage, Res.string.magpie_tab_overview, Res.string.magpie_hint_overview, Glyphs.LayoutDashboard),
    Live(MagpieGroup.Usage, Res.string.magpie_tab_live, Res.string.magpie_hint_live, Glyphs.RadioTower),
    Traffic(MagpieGroup.Usage, Res.string.magpie_tab_traffic, Res.string.magpie_hint_traffic, Glyphs.ChartLine),
    Models(MagpieGroup.Usage, Res.string.magpie_tab_models, Res.string.magpie_hint_models, Glyphs.Boxes),
    Chats(MagpieGroup.Usage, Res.string.magpie_tab_chats, Res.string.magpie_hint_chats, Glyphs.MessagesSquare),
    Context(MagpieGroup.Usage, Res.string.magpie_tab_context, Res.string.magpie_hint_context, Glyphs.Ruler),
    Requests(MagpieGroup.Usage, Res.string.magpie_tab_requests, Res.string.magpie_hint_requests, Glyphs.ListOrdered),
    Quotas(MagpieGroup.Accounts, Res.string.magpie_tab_quotas, Res.string.magpie_hint_quotas, Glyphs.Gauge),
    Providers(MagpieGroup.Accounts, Res.string.magpie_tab_providers, Res.string.magpie_hint_providers, Glyphs.Plug),
    Routing(MagpieGroup.Accounts, Res.string.magpie_tab_routing, Res.string.magpie_hint_routing, Glyphs.GitMerge),
    Gateway(MagpieGroup.Gateway, Res.string.magpie_tab_gateway, Res.string.magpie_hint_gateway, Glyphs.Server),
    Agents(MagpieGroup.Gateway, Res.string.magpie_tab_agents, Res.string.magpie_hint_agents, Glyphs.Bot),
    Tools(MagpieGroup.Gateway, Res.string.magpie_tab_tools, Res.string.magpie_hint_tools, Glyphs.Wrench),
    Library(MagpieGroup.Gateway, Res.string.magpie_tab_library, Res.string.magpie_hint_library, Glyphs.BookOpen),
    Privacy(MagpieGroup.Gateway, Res.string.magpie_tab_privacy, Res.string.magpie_hint_privacy, Glyphs.Shield),
    Voice(MagpieGroup.Gateway, Res.string.magpie_tab_voice, Res.string.magpie_hint_voice, Glyphs.Mic),
    Playground(MagpieGroup.Gateway, Res.string.magpie_tab_playground, Res.string.magpie_hint_playground, Glyphs.FlaskConical),
    Catalogue(MagpieGroup.Gateway, Res.string.magpie_tab_catalogue, Res.string.magpie_hint_catalogue, Glyphs.LibraryBig),
    ;

    companion object {
        /** [group]'s tabs, in order. */
        fun of(group: MagpieGroup): List<MagpieTab> = entries.filter { it.group == group }
    }
}

/**
 * The parts of the page's list of tabs, by what one comes for: what happens at this moment, what it adds up to, what
 * answers, and what is set up once. Every tab stands in one of them, in the tabs' own order.
 */
internal enum class MagpiePart(val label: StringResource, val tabs: List<MagpieTab>) {
    Now(Res.string.moon_magpiea_part_now, listOf(MagpieTab.Overview, MagpieTab.Live, MagpieTab.Requests)),
    Usage(Res.string.magpie_group_usage, listOf(MagpieTab.Traffic, MagpieTab.Chats, MagpieTab.Context, MagpieTab.Quotas)),
    Models(
        Res.string.moon_magpiea_part_models,
        listOf(MagpieTab.Models, MagpieTab.Providers, MagpieTab.Routing, MagpieTab.Voice, MagpieTab.Playground, MagpieTab.Catalogue),
    ),
    Setup(Res.string.moon_magpiea_part_setup, listOf(MagpieTab.Gateway, MagpieTab.Agents, MagpieTab.Tools, MagpieTab.Library, MagpieTab.Privacy)),
    ;

    companion object {
        /** The part [tab] stands in. */
        fun of(tab: MagpieTab): MagpiePart = entries.first { tab in it.tabs }
    }
}
