package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import dev.hermeskotlin.designsystem.icons.Activity
import dev.hermeskotlin.designsystem.icons.AppWindow
import dev.hermeskotlin.designsystem.icons.Archive
import dev.hermeskotlin.designsystem.icons.AudioLines
import dev.hermeskotlin.designsystem.icons.Bell
import dev.hermeskotlin.designsystem.icons.BookOpen
import dev.hermeskotlin.designsystem.icons.Cpu
import dev.hermeskotlin.designsystem.icons.Fingerprint
import dev.hermeskotlin.designsystem.icons.Gauge
import dev.hermeskotlin.designsystem.icons.Info
import dev.hermeskotlin.designsystem.icons.LayoutGrid
import dev.hermeskotlin.designsystem.icons.LayoutList
import dev.hermeskotlin.designsystem.icons.LayoutTemplate
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.MessageCircle
import dev.hermeskotlin.designsystem.icons.Mic
import dev.hermeskotlin.designsystem.icons.Monitor
import dev.hermeskotlin.designsystem.icons.MoonStar
import dev.hermeskotlin.designsystem.icons.Palette
import dev.hermeskotlin.designsystem.icons.PenLine
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.icons.Server
import dev.hermeskotlin.designsystem.icons.ShieldCheck
import dev.hermeskotlin.designsystem.icons.Smartphone
import dev.hermeskotlin.designsystem.icons.Sparkles
import dev.hermeskotlin.designsystem.icons.Volume2
import dev.hermeskotlin.designsystem.icons.Wallpaper
import dev.hermeskotlin.designsystem.icons.Zap
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.StringResource

/**
 * The pages of Settings: a short root page of categories, each category a page of its own, and some of those split
 * further into sub-pages (never more than two levels below the root). [overlay] pages are the full pages of their own
 * that a row has always opened over Settings (More notification settings, Phone tools…): they stay where they were,
 * and the search finds their rows too.
 */
internal enum class LunaSettingsPage(val parent: LunaSettingsPage?, val overlay: Boolean = false) {
    Root(null),
    Search(Root),
    Account(Root),
    Appearance(Root),
    Chats(Root),
    Voice(Root),
    Notifications(Root),
    Phone(Root),
    Shortcuts(Root),
    Privacy(Root),
    Backup(Root),
    About(Root),
    Desktop(Root),

    LookColours(Appearance),
    LookPictures(Appearance),
    LookLayout(Appearance),

    ChatsReading(Chats),
    ChatsReplies(Chats),
    ChatsComposer(Chats),
    ChatsModels(Chats),
    ChatsList(Chats),
    ChatsEvents(Chats),
    ChatsScreenUse(Chats),

    VoiceChat(Voice),
    VoiceDictation(Voice),
    VoiceWake(Voice),
    VoiceReadAloud(Voice),
    VoiceEngines(Voice),

    SidebarPages(Appearance, overlay = true),
    NotifyMore(Notifications, overlay = true),
    Approvals(Notifications, overlay = true),
    PhoneTools(Phone, overlay = true),
    ConnectedDevices(Phone, overlay = true),
    SensitivePowers(Phone, overlay = true),
    Messages4(Phone, overlay = true),
    PhoneControl4(Phone, overlay = true),
    Triggers(Shortcuts, overlay = true),
    ;

    /** The pages from the root down to this one, the root first. */
    val path: List<LunaSettingsPage> get() = generateSequence(this) { it.parent }.toList().reversed()

    /** How deep below the root it is: 1 for a category. */
    val depth: Int get() = path.size - 1

    /** The category a sub-page is under; null for a category itself, the root and the search. */
    val category: LunaSettingsPage? get() = parent?.takeIf { it != Root }

    companion object {
        /** The category pages, in the root page's order: what is changed most first. */
        val categories = listOf(Account, Appearance, Notifications, Voice, Chats, Backup, Phone, Shortcuts, Desktop, Privacy, About)

        /** The pages Settings draws itself (everything but the root, the search and the pages of their own). */
        val drawn = entries.filter { it != Root && it != Search && !it.overlay }
    }
}

/** The page's name, as its top bar, its link row and a search result's path say it. */
internal val LunaSettingsPage.titleRes: StringResource
    get() = when (this) {
        LunaSettingsPage.Root -> Res.string.common_settings
        LunaSettingsPage.Search -> Res.string.luna_settings_search_title
        LunaSettingsPage.Account -> Res.string.luna_settings_account
        LunaSettingsPage.Appearance -> Res.string.settings_section_appearance
        LunaSettingsPage.Chats -> Res.string.luna_settings_chats
        LunaSettingsPage.Voice -> Res.string.settings_section_voice
        LunaSettingsPage.Notifications -> Res.string.luna_settings_notifications
        LunaSettingsPage.Phone -> Res.string.luna_settings_phone
        LunaSettingsPage.Shortcuts -> Res.string.luna_settings_shortcuts
        LunaSettingsPage.Privacy -> Res.string.luna_settings_privacy
        LunaSettingsPage.Backup -> Res.string.luna_settings_backup
        LunaSettingsPage.About -> Res.string.luna_settings_about
        LunaSettingsPage.Desktop -> Res.string.settings_section_desktop
        LunaSettingsPage.LookColours -> Res.string.moon_settings_page_colours
        LunaSettingsPage.LookPictures -> Res.string.moon_settings_page_pictures
        LunaSettingsPage.LookLayout -> Res.string.moon_settings_page_layout
        LunaSettingsPage.ChatsReading -> Res.string.luna_settings_chats_reading
        LunaSettingsPage.ChatsReplies -> Res.string.luna_settings_chats_replies
        LunaSettingsPage.ChatsComposer -> Res.string.luna_settings_chats_composer
        LunaSettingsPage.ChatsModels -> Res.string.luna_settings_chats_models
        LunaSettingsPage.ChatsList -> Res.string.luna_settings_chats_list
        LunaSettingsPage.ChatsEvents -> Res.string.luna_settings_chats_events
        LunaSettingsPage.ChatsScreenUse -> Res.string.luna_settings_chats_screen
        LunaSettingsPage.VoiceChat -> Res.string.luna_settings_voice_chat
        LunaSettingsPage.VoiceDictation -> Res.string.settings_dictation
        LunaSettingsPage.VoiceWake -> Res.string.port_ae_wake
        LunaSettingsPage.VoiceReadAloud -> Res.string.luna_settings_voice_read
        LunaSettingsPage.VoiceEngines -> Res.string.luna_settings_voice_engines
        LunaSettingsPage.SidebarPages -> Res.string.settings_sidebar_pages
        LunaSettingsPage.NotifyMore -> Res.string.notify3_more_settings
        LunaSettingsPage.Approvals -> Res.string.approvals3_settings_title
        LunaSettingsPage.PhoneTools -> Res.string.settings_phone_tools
        LunaSettingsPage.ConnectedDevices -> Res.string.settings_connected_devices
        LunaSettingsPage.SensitivePowers -> Res.string.sc_title
        LunaSettingsPage.Messages4 -> Res.string.m4ui_title
        LunaSettingsPage.PhoneControl4 -> Res.string.pc4ui_title
        LunaSettingsPage.Triggers -> Res.string.ea3_title
    }

/** The icon on the page's link row. */
internal val LunaSettingsPage.icon: ImageVector
    get() = when (this) {
        LunaSettingsPage.Root, LunaSettingsPage.Search -> Glyphs.Search
        LunaSettingsPage.Account -> Glyphs.Server
        LunaSettingsPage.Appearance -> Glyphs.MoonStar
        LunaSettingsPage.LookColours -> Glyphs.Palette
        LunaSettingsPage.LookPictures -> Glyphs.Wallpaper
        LunaSettingsPage.LookLayout -> Glyphs.LayoutTemplate
        LunaSettingsPage.Chats -> Glyphs.MessageCircle
        LunaSettingsPage.Voice -> Glyphs.AudioLines
        LunaSettingsPage.Notifications -> Glyphs.Bell
        LunaSettingsPage.Phone, LunaSettingsPage.PhoneTools, LunaSettingsPage.ConnectedDevices, LunaSettingsPage.SensitivePowers, LunaSettingsPage.Messages4,
        LunaSettingsPage.PhoneControl4 -> Glyphs.Smartphone
        LunaSettingsPage.Shortcuts, LunaSettingsPage.Triggers -> Glyphs.Zap
        LunaSettingsPage.Privacy -> Glyphs.Fingerprint
        LunaSettingsPage.Backup -> Glyphs.Archive
        LunaSettingsPage.About -> Glyphs.Info
        LunaSettingsPage.Desktop -> Glyphs.Monitor
        LunaSettingsPage.ChatsReading -> Glyphs.BookOpen
        LunaSettingsPage.ChatsReplies -> Glyphs.LayoutGrid
        LunaSettingsPage.ChatsComposer -> Glyphs.PenLine
        LunaSettingsPage.ChatsModels -> Glyphs.Gauge
        LunaSettingsPage.ChatsList -> Glyphs.LayoutList
        LunaSettingsPage.ChatsEvents -> Glyphs.Activity
        LunaSettingsPage.ChatsScreenUse -> Glyphs.AppWindow
        LunaSettingsPage.VoiceChat -> Glyphs.AudioLines
        LunaSettingsPage.VoiceDictation -> Glyphs.Mic
        LunaSettingsPage.VoiceWake -> Glyphs.Sparkles
        LunaSettingsPage.VoiceReadAloud -> Glyphs.Volume2
        LunaSettingsPage.VoiceEngines -> Glyphs.Cpu
        LunaSettingsPage.SidebarPages -> Glyphs.LayoutList
        LunaSettingsPage.NotifyMore -> Glyphs.Bell
        LunaSettingsPage.Approvals -> Glyphs.ShieldCheck
    }

/** The tint a round icon takes ([LunaRoundIcon]): the accent or one of the theme's category tints. */
internal enum class LunaTone { Accent, Amber, Lilac, Periwinkle, Mint, Rose, Sky, Silver }

/** Where a search result goes: the row titled [title], lit up for a moment. [id] tells two visits apart. */
internal data class LunaSettingsTarget(val title: String, val id: Long)

/**
 * Which page of Settings shows, as a stack from the root; Back takes the top one off. [target] is the row a search
 * result asked for, until it has been shown.
 */
@Stable
internal class LunaSettingsNav(stack: List<LunaSettingsPage>) {
    var stack by mutableStateOf(stack.ifEmpty { listOf(LunaSettingsPage.Root) })
        private set
    var target by mutableStateOf<LunaSettingsTarget?>(null)
    private var nextId = 0L

    val page: LunaSettingsPage get() = stack.last()

    fun open(page: LunaSettingsPage) {
        stack = stack + page
    }

    /** Straight to [page], with the pages above it under it, so Back climbs to the root. */
    fun goTo(page: LunaSettingsPage) {
        stack = page.path
    }

    /** False when there's nothing left to go back to on this screen. */
    fun back(): Boolean {
        if (stack.size <= 1) return false
        stack = stack.dropLast(1)
        return true
    }

    fun light(title: String) {
        target = LunaSettingsTarget(title, ++nextId)
    }
}

/** The page stack, kept across a rotation or a language pick redrawing the screens. */
@Composable
internal fun rememberLunaSettingsNav(start: LunaSettingsPage = LunaSettingsPage.Root): LunaSettingsNav =
    rememberSaveable(
        saver = listSaver(
            save = { nav -> nav.stack.map { it.name } },
            restore = { names -> LunaSettingsNav(names.mapNotNull { name -> LunaSettingsPage.entries.firstOrNull { it.name == name } }) },
        ),
    ) { LunaSettingsNav(start.path) }

/**
 * A page of Settings asked for from outside it (the Inbox's "open settings", a backup restore): Settings opens on
 * it the next time it shows, and clears it.
 */
internal object LunaSettingsLinks {
    var pending by mutableStateOf<LunaSettingsPage?>(null)

    fun open(page: LunaSettingsPage) {
        pending = page
    }

    fun take(): LunaSettingsPage? = pending.also { pending = null }
}

/** The small tags a row's title may carry. */
internal enum class LunaSettingsTag {
    /** Needs the gateway, or a plugin on it. */
    Gateway,

    /** Runs a model turn, which costs. */
    Paid,

    /** Needs a step in Android's own settings. */
    Android,
}

/**
 * The rows that carry tags, by their title. Only where the row's own words or code make it certain: each says so in
 * its caption or installs a plugin, runs a paid turn, or sends the user to Android's settings.
 */
internal val LunaSettingsTags: Map<StringResource, Set<LunaSettingsTag>> = mapOf(
    // "asks a model once per turn", through the gateway's Next Prompt plugin it installs.
    Res.string.settings_suggested_replies to setOf(LunaSettingsTag.Gateway, LunaSettingsTag.Paid),
    // "Installs the herald-push plugin on the gateway."
    Res.string.settings_notifications_anywhere to setOf(LunaSettingsTag.Gateway),
    // Read from Hermes on the gateway's machine.
    Res.string.gwadmin_prompt_history to setOf(LunaSettingsTag.Gateway),
    // "Needs the gateway's PR plugin."
    Res.string.rcards_settings_pr to setOf(LunaSettingsTag.Gateway),
    // The profile's vault on the gateway.
    Res.string.settings_vault to setOf(LunaSettingsTag.Gateway),
    Res.string.backup_to_gateway to setOf(LunaSettingsTag.Gateway),
    Res.string.backup_from_gateway to setOf(LunaSettingsTag.Gateway),
    // The gateway's text-to-speech voice.
    Res.string.vo3_gw_voice to setOf(LunaSettingsTag.Gateway),
    // "The gateway writes a memo's words".
    Res.string.dict3_memo_words_setting to setOf(LunaSettingsTag.Gateway),
    // The agent's phone tools work through the herald-push plugin it offers to install.
    Res.string.settings_phone_tools to setOf(LunaSettingsTag.Gateway),
    // "each one is a paid model turn" / "each summary is a paid model turn".
    Res.string.proactive_settings_recap to setOf(LunaSettingsTag.Paid),
    Res.string.proactive_settings_overview to setOf(LunaSettingsTag.Paid),
    // Android's default digital assistant app has to be this one.
    Res.string.settings_assistant_launch to setOf(LunaSettingsTag.Android),
    // "Allow display over other apps".
    Res.string.port2_vo_bubble to setOf(LunaSettingsTag.Android),
    // Notification access, granted in Android's settings.
    Res.string.port2_vo_notif to setOf(LunaSettingsTag.Android),
    // "In App info › Battery choose Unrestricted".
    Res.string.reach_battery_title to setOf(LunaSettingsTag.Android),
    // "Pick … when Android asks which app answers it."
    Res.string.port2_automation_headset to setOf(LunaSettingsTag.Android),
)
