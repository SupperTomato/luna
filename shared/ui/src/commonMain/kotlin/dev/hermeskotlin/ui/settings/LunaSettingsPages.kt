package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.appearance3.Appearance3HighContrast
import dev.hermeskotlin.core.bots.SidebarMode
import dev.hermeskotlin.core.gateway.HermesVersion
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.phone.enabledPhoneTools
import dev.hermeskotlin.core.push.PushStatus
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.Approvals3Confirm
import dev.hermeskotlin.core.settings.CallTarget
import dev.hermeskotlin.core.settings.DictationEngine
import dev.hermeskotlin.core.settings.RunningSend
import dev.hermeskotlin.core.settings.WallpaperStrength
import dev.hermeskotlin.core.settings.showsSidebarPage
import dev.hermeskotlin.core.voice.dictationLanguageFor
import dev.hermeskotlin.designsystem.DarkStyle
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.heading as headingType
import dev.hermeskotlin.designsystem.icons.Activity
import dev.hermeskotlin.designsystem.icons.ArrowLeftRight
import dev.hermeskotlin.designsystem.icons.CloudDownload
import dev.hermeskotlin.designsystem.icons.CloudUpload
import dev.hermeskotlin.designsystem.icons.Download
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Image
import dev.hermeskotlin.designsystem.icons.KeyRound
import dev.hermeskotlin.designsystem.icons.Languages
import dev.hermeskotlin.designsystem.icons.LayoutGrid
import dev.hermeskotlin.designsystem.icons.LayoutList
import dev.hermeskotlin.designsystem.icons.LogOut
import dev.hermeskotlin.designsystem.icons.MessageSquarePlus
import dev.hermeskotlin.designsystem.icons.MessagesSquare
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.Send
import dev.hermeskotlin.designsystem.icons.Smartphone
import dev.hermeskotlin.designsystem.icons.Undo2
import dev.hermeskotlin.designsystem.icons.Upload
import dev.hermeskotlin.designsystem.icons.Watch
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.designsystem.label as labelStyle
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.LocalAppVersion
import dev.hermeskotlin.ui.QuickEntryHotkey
import dev.hermeskotlin.ui.Shortcut
import dev.hermeskotlin.ui.admin.LunaHermesActions
import dev.hermeskotlin.ui.appearance3.Appearance3BlobFacesRow
import dev.hermeskotlin.ui.appearance3.Appearance3PhoneRows
import dev.hermeskotlin.ui.appearance3.Appearance3ThemeRows
import dev.hermeskotlin.ui.appearance3.Appearance3TypefaceRow
import dev.hermeskotlin.ui.appearance3.LookLights
import dev.hermeskotlin.ui.appearance3.LookSample
import dev.hermeskotlin.ui.appearance3.LookTimeOfDay
import dev.hermeskotlin.ui.appearance3.appearance3HighContrastName
import dev.hermeskotlin.ui.appearance3.lookTimeName
import dev.hermeskotlin.ui.bots.BotFaces
import dev.hermeskotlin.ui.hasVoice
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.keysLabel
import dev.hermeskotlin.ui.macKeys
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.navIcon
import dev.hermeskotlin.ui.sessions.navLabel
import dev.hermeskotlin.ui.sessions.navPages
import dev.hermeskotlin.ui.systemTraySupported
import dev.hermeskotlin.ui.update.LocalUpdateOffer
import dev.hermeskotlin.ui.update.UpdateBanner
import dev.hermeskotlin.ui.zoomAfter
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Everything Settings' pages are drawn from, as [SettingsView] got it. */
internal class LunaSettingsDeps(
    val settings: AppSettings,
    val info: GatewayInfo = GatewayInfo(),
    val gatewayUrl: String = "https://gateway.example",
    val onUpdate: ((AppSettings) -> AppSettings) -> Unit = {},
    val onSignOut: () -> Unit = {},
    val onOpenGateways: () -> Unit = {},
    val gatewayName: String = gatewayUrl.substringAfter("://").trimEnd('/'),
    val onCheckConnection: () -> Unit = {},
    val gateway: SavedGateway? = null,
    val primary: Boolean = true,
    val onSetPrimary: (SavedGateway) -> Unit = {},
    val onRenameGateway: (SavedGateway, String) -> Unit = { _, _ -> },
    val onSetClientCert: (SavedGateway, String?) -> Unit = { _, _ -> },
    val onRemoveGateway: (SavedGateway) -> Unit = {},
    val push: PushStatus = PushStatus(),
    val pushAvailable: Boolean = !isDesktop,
    val pushTest: Boolean? = null,
    val onPushAnywhere: (Boolean) -> Unit = {},
    val onPushTest: () -> Unit = {},
    val onPushUpdate: () -> Unit = {},
    val wallpaper: ImageBitmap? = null,
    val hasWallpaper: Boolean = wallpaper != null,
    val wallpaperError: String? = null,
    val onChooseWallpaper: () -> Unit = {},
    val onRemoveWallpaper: () -> Unit = {},
    val onOpenPhoneTools: () -> Unit = {},
    val desktopAgentCards: @Composable () -> Unit = {},
    val assistantEntryChat: @Composable () -> Unit = {},
    val quickEntryAvailable: Boolean = !macKeys,
    val trayAvailable: Boolean = systemTraySupported,
    val botFaces: BotFaces = BotFaces(),
    val onChooseCallTarget: () -> Unit = {},
    val appIcon: AppIcon = AppIcon.Blue,
    val onOpenAppIcon: () -> Unit = {},
    val language: AppLanguage? = null,
    val onOpenLanguage: () -> Unit = {},
    val onOpenStartInstruction: () -> Unit = {},
    val onOpenConnectedDevices: () -> Unit = {},
    val onOpenSidebarPages: () -> Unit = {},
    val onOpenCredits: () -> Unit = {},
    val onOpenVault: () -> Unit = {},
    val gatewayAdminRows: @Composable () -> Unit = {},
    val suggestions: SuggestionsPlugin = SuggestionsPlugin.Checking,
    val onInstallSuggestions: () -> Unit = {},
    val onCheckSuggestions: () -> Unit = {},
    val backup: BackupRows = BackupRows(),
)

/** Whether [page] has anything on this platform; the root and the category pages leave out those that don't. */
internal fun lunaSettingsPageShown(page: LunaSettingsPage): Boolean = when (page) {
    LunaSettingsPage.Voice, LunaSettingsPage.VoiceChat, LunaSettingsPage.VoiceDictation, LunaSettingsPage.VoiceReadAloud,
    LunaSettingsPage.VoiceEngines -> hasVoice
    LunaSettingsPage.VoiceWake -> hasVoice && !isDesktop
    LunaSettingsPage.Phone, LunaSettingsPage.Shortcuts, LunaSettingsPage.PhoneTools, LunaSettingsPage.ConnectedDevices,
    LunaSettingsPage.SensitivePowers, LunaSettingsPage.Triggers, LunaSettingsPage.Messages4, LunaSettingsPage.PhoneControl4 -> !isDesktop
    LunaSettingsPage.Desktop -> isDesktop
    else -> true
}

/** The rows of [page]: a page Settings draws, or (for the search only) a page of its own it opens. */
@Composable
internal fun LunaSettingsPageBody(page: LunaSettingsPage, d: LunaSettingsDeps, onOpen: (LunaSettingsPage) -> Unit) {
    when (page) {
        LunaSettingsPage.Root, LunaSettingsPage.Search -> Unit
        LunaSettingsPage.Account -> AccountPage(d)
        LunaSettingsPage.Appearance -> AppearancePage(d, onOpen)
        LunaSettingsPage.LookColours -> LookColoursPage(d)
        LunaSettingsPage.LookPictures -> LookPicturesPage(d)
        LunaSettingsPage.LookLayout -> LookLayoutPage(d)
        LunaSettingsPage.Chats -> ChatsPage(d.settings, onOpen)
        LunaSettingsPage.ChatsReading -> ChatsReadingPage(d)
        LunaSettingsPage.ChatsReplies -> ChatsRepliesPage(d)
        LunaSettingsPage.ChatsComposer -> ChatsComposerPage(d)
        LunaSettingsPage.ChatsModels -> ChatsModelsPage(d)
        LunaSettingsPage.ChatsList -> ChatsListPage(d)
        LunaSettingsPage.ChatsEvents -> LunaGroup(null) { GatewayEventsSettingsRows(d.settings, d.onUpdate) }
        LunaSettingsPage.ChatsScreenUse -> LunaStack {
            LunaGroup(null) { ScreenUseSettingsRows(d.settings, d.onUpdate) }
            // Watching a bot's screen: what the gateway offers, and Copy and Paste with it (botscreen/).
            dev.hermeskotlin.ui.botscreen.BotScreenSettingsSection(d.settings, d.onUpdate)
            // Hermes's browser beside the chat, opening by itself while it browses (browser4/).
            dev.hermeskotlin.ui.browser4.Browser4SettingsSection(d.settings, d.onUpdate)
        }
        LunaSettingsPage.Voice -> VoicePage(d, onOpen)
        LunaSettingsPage.VoiceChat -> VoiceChatPage(d)
        LunaSettingsPage.VoiceDictation -> VoiceDictationPage(d)
        LunaSettingsPage.VoiceWake -> VoiceWakePage(d)
        LunaSettingsPage.VoiceReadAloud -> VoiceReadAloudPage(d)
        LunaSettingsPage.VoiceEngines -> LunaGroup(null) {
            SpeechEnginesSettings(d.settings, d.onUpdate, d.gatewayUrl)
            // Whisper's phantom phrases dropped (voice4, Voice4SettingsRows.kt).
            Voice4PhantomRow(d.settings, d.onUpdate)
        }
        LunaSettingsPage.Notifications -> NotificationsPage(d)
        LunaSettingsPage.Phone -> PhonePage(d)
        LunaSettingsPage.Shortcuts -> ShortcutsPage(d)
        LunaSettingsPage.Privacy -> PrivacyPage(d, onOpen)
        LunaSettingsPage.Backup -> BackupPage(d)
        LunaSettingsPage.About -> AboutPage(d)
        LunaSettingsPage.Desktop -> DesktopPage(d)
        // Pages of their own, drawn here only for the search's index (stateless views, no back handler).
        LunaSettingsPage.SidebarPages -> SidebarPagesView(d.settings, d.onUpdate, onBack = {}, pushAvailable = d.pushAvailable)
        LunaSettingsPage.NotifyMore -> Notify3SettingsView(d.settings, d.onUpdate, onBack = {})
        LunaSettingsPage.Approvals -> dev.hermeskotlin.ui.approvals3.Approvals3SettingsView(d.settings, d.onUpdate, onBack = {})
        LunaSettingsPage.PhoneTools -> if (!isDesktop) PhoneToolsView(
            settings = d.settings,
            status = dev.hermeskotlin.core.phone.PhoneToolsStatus(),
            recent = emptyList(),
            onBack = {},
            onAll = {},
            onTool = { _, _ -> },
            onSetUp = {},
        )
        LunaSettingsPage.ConnectedDevices -> if (!isDesktop) ConnectedDevicesView(d.settings, d.onUpdate, onBack = {})
        LunaSettingsPage.SensitivePowers -> if (!isDesktop) SensitiveControlSettingsView(d.settings, d.onUpdate, phone = null, onBack = {})
        LunaSettingsPage.Triggers -> if (!isDesktop) EntryAutomation3SettingsView(d.settings, d.onUpdate, phone = null, onBack = {})
        LunaSettingsPage.Messages4 -> if (!isDesktop) Messages4SettingsView(d.settings, d.onUpdate, phone = null, rules = emptyList(), stats = null, onRemoveRule = {}, onBack = {})
        LunaSettingsPage.PhoneControl4 -> if (!isDesktop) PhoneControl4SettingsView(d.settings, d.onUpdate, phone = null, session = null, now = 0L, onBack = {})
    }
}

// ---- The root ----

/** The root: who is signed in where, the four things changed most as panes, then the other pages as rows that say how they are set. */
@Composable
internal fun LunaSettingsRoot(d: LunaSettingsDeps, onOpen: (LunaSettingsPage) -> Unit) {
    val settings = d.settings
    LunaStack(spacing = 22.dp) {
        LunaStack(spacing = 14.dp) {
            RootAccount(d, onOpen)
            RootPanes(settings, onOpen)
        }
        LunaGroup(stringResource(Res.string.moon_settings_group_chats), flat = true) {
            LunaPageLink(LunaSettingsPage.Chats, chatsLine(settings), onOpen)
            LunaPageLink(
                LunaSettingsPage.Backup,
                stringResource(if (settings.settingsSync) Res.string.moon_settings_sync_on else Res.string.moon_settings_sync_off),
                onOpen,
            )
        }
        LunaGroup(stringResource(if (isDesktop) Res.string.luna_settings_group_computer else Res.string.luna_settings_group_phone), flat = true) {
            if (isDesktop) {
                LunaPageLink(LunaSettingsPage.Desktop, desktopLine(d), onOpen)
            } else {
                LunaPageLink(LunaSettingsPage.Phone, phoneLine(settings), onOpen)
                LunaPageLink(LunaSettingsPage.Shortcuts, shortcutsLine(settings), onOpen)
            }
            LunaPageLink(LunaSettingsPage.Privacy, privacyLine(settings), onOpen)
            LunaPageLink(LunaSettingsPage.About, aboutLine(), onOpen)
        }
    }
}

/**
 * The gateway in use with who is signed in on it, or that its Hermes is too old for Luna. The row opens the page about it;
 * the key at its end goes to another gateway.
 */
@Composable
private fun RootAccount(d: LunaSettingsDeps, onOpen: (LunaSettingsPage) -> Unit) {
    val version = d.info.version
    val user = d.info.userLabel
    val old = version != null && HermesVersion.isUnsupported(version)
    val line = when {
        version == null -> if (user != null) stringResource(Res.string.moon_settings_signed_in_as, user) else stringResource(Res.string.settings_signed_in)
        old -> stringResource(Res.string.moon_settings_hermes_old, version)
        user != null -> stringResource(Res.string.moon_settings_signed_in_as_version, user, version)
        else -> stringResource(Res.string.moon_settings_signed_in_version, version)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .clickable(onClickLabel = stringResource(LunaSettingsPage.Account.titleRes), role = Role.Button) { onOpen(LunaSettingsPage.Account) }
            .padding(horizontal = LunaRowInset, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        World(d.gatewayName, size = 48.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                d.gatewayName,
                style = lunaRowWords.copy(fontWeight = FontWeight.SemiBold),
                color = Theme[colors][textColor],
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(line, style = Theme[typography][bodySmall], color = Theme[colors][if (old) eclipse else textTertiary], maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Button(
            stringResource(Res.string.moon_settings_switch),
            onClick = d.onOpenGateways,
            variant = ButtonVariant.Secondary,
            size = ButtonSize.Small,
            accessibleLabel = stringResource(Res.string.settings_switch_gateway),
        )
    }
}

/** One of the root's panes: the [page] it opens, its [name] there and how that is set, in a [line]. */
private class RootPane(val page: LunaSettingsPage, val name: String, val line: String)

/** Appearance, notifications, voice and approvals, two by two; one under another where their names wouldn't stand whole on a line. */
@Composable
private fun RootPanes(settings: AppSettings, onOpen: (LunaSettingsPage) -> Unit) {
    val panes = buildList {
        add(RootPane(LunaSettingsPage.Appearance, stringResource(Res.string.settings_section_appearance), appearanceLine(settings)))
        add(RootPane(LunaSettingsPage.Notifications, stringResource(Res.string.settings_section_notifications), notificationsLine(settings)))
        if (lunaSettingsPageShown(LunaSettingsPage.Voice)) {
            add(RootPane(LunaSettingsPage.Voice, stringResource(Res.string.settings_section_voice), voiceLine(settings)))
        }
        add(RootPane(LunaSettingsPage.Approvals, stringResource(Res.string.approvals3_section_approvals), approvalsLine(settings)))
    }
    val measurer = rememberTextMeasurer()
    val style = lunaRowWords.copy(fontWeight = FontWeight.SemiBold)
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val widest = with(density) {
            panes.maxOf { measurer.measure(it.name, style, softWrap = false, maxLines = 1).size.width }.toDp()
        }
        val across = if (rootPanesAbreast(maxWidth, widest)) 2 else 1
        Column(verticalArrangement = Arrangement.spacedBy(PANE_GAP)) {
            for (row in panes.chunked(across)) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(PANE_GAP)) {
                    for (pane in row) RootPaneKey(pane, wide = row.size == 1, Modifier.weight(1f).fillMaxHeight()) { onOpen(pane.page) }
                }
            }
        }
    }
}

/** Whether two of the root's panes fit side by side in [room], the longest of their names being [name] across. */
internal fun rootPanesAbreast(room: Dp, name: Dp): Boolean = name <= (room - PANE_GAP) / 2 - LunaRowInset * 2

/** The air between the root's panes. */
private val PANE_GAP = 10.dp

/** A pane of the root: its mark over its name and how it is set, or beside them while it has the row to itself ([wide]). */
@Composable
private fun RootPaneKey(pane: RootPane, wide: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val key = modifier.glass(RoundedCornerShape(Theme[radii][radiusLarge])).handCursor().clickable(role = Role.Button, onClick = onClick)
    if (wide) {
        Row(
            key.padding(horizontal = LunaRowInset, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RootPaneMark(pane.page)
            RootPaneWords(pane, Modifier.weight(1f))
        }
    } else {
        Column(key.padding(start = LunaRowInset, end = LunaRowInset, top = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            RootPaneMark(pane.page)
            RootPaneWords(pane, Modifier)
        }
    }
}

@Composable
private fun RootPaneMark(page: LunaSettingsPage) {
    UnstyledIcon(page.icon.duotone(), contentDescription = null, tint = Theme[colors][accentText], modifier = Modifier.size(30.dp))
}

@Composable
private fun RootPaneWords(pane: RootPane, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(pane.name, style = lunaRowWords.copy(fontWeight = FontWeight.SemiBold), color = Theme[colors][textColor])
        Text(pane.line, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
    }
}

/** How the app looks: the time of day it keeps to and what gives it its colours, unless E Ink or the clock decides. */
@Composable
private fun appearanceLine(settings: AppSettings): String = when {
    settings.eInk4.enabled -> stringResource(Res.string.eink4_group)
    settings.look4.schedule -> stringResource(Res.string.moon_settings_look_by_time)
    else -> stringResource(Res.string.moon_settings_look, lookTimeName(settings.theme), ownColoursName(settings) ?: lunaLightName(settings.accent))
}

/** What the colours come from in place of Luna's own light, a look for high contrast or the user's palette; null with neither. */
@Composable
private fun ownColoursName(settings: AppSettings): String? {
    val highContrast = Appearance3HighContrast.of(settings.appearance3.highContrast)
    return when {
        highContrast != null -> appearance3HighContrastName(highContrast)
        settings.appearance3.customPalette -> stringResource(Res.string.a3_palette_on)
        else -> null
    }
}

@Composable
private fun notificationsLine(settings: AppSettings): String = stringResource(
    when {
        settings.notifyReplies && settings.notifyRequests -> Res.string.moon_settings_notify_both
        settings.notifyRequests -> Res.string.moon_settings_notify_requests
        settings.notifyReplies -> Res.string.moon_settings_notify_replies
        else -> Res.string.moon_settings_notify_off
    },
)

@Composable
private fun voiceLine(settings: AppSettings): String = stringResource(
    when {
        settings.listenReadSpokenReplies || !isDesktop && settings.readLaterRepliesAloud -> Res.string.moon_settings_voice_reads
        !isDesktop && settings.wakePhrase -> Res.string.moon_settings_voice_listens
        settings.dictation -> Res.string.moon_settings_voice_dictation
        else -> Res.string.moon_settings_voice_dictation_off
    },
)

/** What an Allow takes: the phone's fingerprint, a slide, or a single tap. */
@Composable
private fun approvalsLine(settings: AppSettings): String {
    val confirm = if (isDesktop) Approvals3Confirm.Off else settings.approvals3Phone.confirmAllow
    return stringResource(
        when {
            confirm == Approvals3Confirm.EveryAllow -> Res.string.moon_settings_approve_every
            confirm == Approvals3Confirm.FirstInChat -> Res.string.moon_settings_approve_first
            settings.approvals3.slideToApprove -> Res.string.approvals3_slide
            isDesktop -> Res.string.moon_settings_approve_click
            else -> Res.string.moon_settings_approve_tap
        },
    )
}

@Composable
private fun chatsLine(settings: AppSettings): String = stringResource(
    when {
        settings.readingMode -> Res.string.moon_settings_chats_reading
        settings.showTimestamps && settings.showReasoning -> Res.string.moon_settings_chats_times_folded
        settings.showTimestamps -> Res.string.moon_settings_chats_times_hidden
        settings.showReasoning -> Res.string.moon_settings_chats_folded
        else -> Res.string.moon_settings_chats_hidden
    },
)

@Composable
private fun phoneLine(settings: AppSettings): String {
    val on = settings.enabledPhoneTools().size
    return when {
        !settings.phoneTools -> stringResource(Res.string.moon_settings_phone_tools_off)
        on == 0 -> stringResource(Res.string.settings_phone_tools_none_on)
        else -> pluralStringResource(Res.plurals.moon_settings_phone_tools, on, on)
    }
}

@Composable
private fun shortcutsLine(settings: AppSettings): String {
    val on = listOf(settings.automationHeadsetButton, settings.automationSelectionMenu, settings.automationAskBar, settings.automationTasker).count { it }
    return if (on == 0) stringResource(Res.string.moon_settings_ways_in_none) else pluralStringResource(Res.plurals.moon_settings_ways_in, on, on)
}

@Composable
private fun desktopLine(d: LunaSettingsDeps): String = stringResource(
    when {
        !d.trayAvailable -> Res.string.moon_settings_desktop_zoom
        d.settings.closeToTray -> Res.string.moon_settings_desktop_tray
        else -> Res.string.moon_settings_desktop_window
    },
    d.settings.zoom,
)

@Composable
private fun privacyLine(settings: AppSettings): String = stringResource(
    when {
        // A computer locks itself: what is kept there is the logins.
        isDesktop -> Res.string.luna_settings_privacy_detail_desktop
        settings.appLock -> Res.string.moon_settings_lock_on
        else -> Res.string.moon_settings_lock_off
    },
)

@Composable
private fun aboutLine(): String {
    val ready = LocalUpdateOffer.current.update?.version
    val version = LocalAppVersion.current
    return when {
        ready != null -> stringResource(Res.string.moon_settings_update_ready, ready)
        version != null -> stringResource(Res.string.luna_settings_about_detail, version)
        else -> stringResource(Res.string.luna_settings_about_detail_unknown)
    }
}

/** How close a pane of settings and the rows on the page that belong to it stand. */
private val PART_GAP = 10.dp

/**
 * A quiet sentence on the page itself, on the margin of its words: what a page of its own is about, under its title, or what
 * to know about the pane above. It goes up with the page: held at the top, it would keep a small screen's room from what one
 * came to do.
 */
@Composable
internal fun LunaPageNote(words: String, modifier: Modifier = Modifier) {
    Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = modifier.padding(horizontal = LunaRowInset))
}

/**
 * A handful of [options], one of them in use: each as wide as its [words], going on to a next line where there are too many.
 * Equal shares of a line would break a long word, or any word in large text.
 */
@Composable
internal fun <T> LunaChoices(options: List<T>, selected: T, onSelect: (T) -> Unit, words: @Composable (T) -> String) {
    FlowRow(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        // A phone's chip brings the air between two lines in the room round it for a finger.
        verticalArrangement = Arrangement.spacedBy(if (LocalDesktopLayout.current) 4.dp else 0.dp),
    ) {
        for (option in options) Chip(words(option), selected = option == selected, onClick = { onSelect(option) })
    }
}

/** What came of a row that does something: a line under its words, which a screen reader says as it appears. */
@Composable
internal fun LunaRowOutcome(words: String, failed: Boolean = false) {
    Text(
        words,
        style = Theme[typography][bodySmall],
        color = Theme[colors][if (failed) danger else textSecondary],
        modifier = Modifier
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(start = LunaRowInset + LunaMarkColumn + LunaMarkGap, end = LunaRowInset, bottom = 8.dp),
    )
}

/**
 * What takes something away, last among the things one can do to it: words in the danger colour in a key's place, as the
 * filled key belongs in the question that follows. Set where a pane starts, they stand on the margin of the page's words.
 * [accessibleLabel] names what goes where the words alone don't.
 */
@Composable
internal fun LunaDangerWords(words: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, accessibleLabel: String? = null) {
    val size = if (LocalDesktopLayout.current) ButtonSize.Small else ButtonSize.Medium
    Box(
        modifier
            .heightIn(min = MinTouchTarget)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor(enabled)
            .clickable(interactionSource = null, indication = rememberLunaPress(), enabled = enabled, role = Role.Button, onClick = onClick)
            .then(if (accessibleLabel == null) Modifier else Modifier.semantics { contentDescription = accessibleLabel })
            .padding(horizontal = LunaRowInset),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            words,
            style = Theme[typography][labelStyle].copy(fontSize = size.fontSize, fontWeight = FontWeight.SemiBold),
            color = Theme[colors][if (enabled) danger else textTertiary],
            modifier = if (accessibleLabel == null) Modifier else Modifier.clearAndSetSemantics {},
        )
    }
}

// ---- Account & gateways ----

@Composable
private fun AccountPage(d: LunaSettingsDeps) {
    LunaStack {
        // Which gateway it is, and the two things done to it most.
        LunaStack(spacing = PART_GAP) {
            AccountRow(
                gatewayName = d.gatewayName,
                gatewayUrl = d.gatewayUrl,
                userLabel = d.info.userLabel,
                gateway = d.gateway,
                primary = d.primary,
                onSetPrimary = d.onSetPrimary,
                onRename = d.onRenameGateway,
                onSetClientCert = d.onSetClientCert,
                onRemove = d.onRemoveGateway,
            )
            LunaGroup(null, flat = true) {
                ActionRow(stringResource(Res.string.common_check_connection), Glyphs.Activity, d.onCheckConnection)
                ActionRow(stringResource(Res.string.settings_switch_gateway), Glyphs.ArrowLeftRight, d.onOpenGateways)
            }
        }
        // The gateway's connection options, troubleshooting, the phone's setup, what works (reach/ReachHooks.kt).
        dev.hermeskotlin.ui.reach.ReachSettingsSection(d.gateway)
        // Ways in: SSH, the encrypted relay, the built-in tailnet node, the SSH terminal (transport/Transports4Pages.kt).
        dev.hermeskotlin.ui.transport.Transports4SettingsSection(d.gateway)
        // The gateway PC's clipboard and the notes vault on it (desktop4/Desktop4Pages.kt).
        dev.hermeskotlin.ui.desktop4.Desktop4GatewaySection(d.gateway)
        LunaGroup(stringResource(Res.string.luna_settings_group_gateway), flat = true) {
            d.gatewayAdminRows()
            // A setup QR code for another device (ConnectPairSettings.kt).
            ConnectPairRow(d.gateway)
            // Sign a computer in from this phone by its QR code (signin4/Signin4PairPhone.kt).
            dev.hermeskotlin.ui.signin4.Signin4PairComputerRow(d.gateway)
            // The reverse proxy's saved login, to change or forget (signin4/Signin4ProxyLogin.kt).
            dev.hermeskotlin.ui.signin4.Signin4ProxyLoginSettingsRow(d.gateway)
            // Nous Portal's account, billing, connectors and Hermes Cloud, behind this one row (agents4/PortalPage.kt).
            dev.hermeskotlin.ui.agents4.PortalSettingsRow()
        }
        // On its own at the end, away from the rows tapped every day.
        LunaGroup(null, flat = true) { ActionRow(stringResource(Res.string.settings_sign_out), Glyphs.LogOut, d.onSignOut) }
    }
}

// ---- Appearance ----

/**
 * How Luna looks, picked by eye: a piece of a conversation that takes every change at once, the time of day and the light
 * as moons, then the size of the text and the sky. What is set once and left is behind the rows at the end.
 */
@Composable
private fun AppearancePage(d: LunaSettingsDeps, onOpen: (LunaSettingsPage) -> Unit) {
    val settings = d.settings
    val onUpdate = d.onUpdate
    LunaStack(spacing = 24.dp) {
        LookSample(settings, d.wallpaper)
        LookTimeOfDay(settings.theme) { mode -> onUpdate { it.copy(theme = mode) } }
        LookLights(settings, onUpdate)
        LunaGroup(null) {
            TextSizeRow(settings, onUpdate)
            Divider()
            // The real Moon and the stars (LunaSkySettingsRows.kt).
            LunaSkySettingsRows(settings, onUpdate)
        }
        LunaGroup(null, flat = true) {
            Appearance3TypefaceRow(settings, onUpdate)
            // The launcher's icon is the phone's; the desktop keeps its own.
            if (!isDesktop) NavRow(title = stringResource(Res.string.settings_app_icon), detail = stringResource(d.appIcon.labelRes), icon = Glyphs.LayoutGrid, onClick = d.onOpenAppIcon)
            NavRow(
                title = stringResource(Res.string.settings_language),
                detail = d.language?.endonym ?: stringResource(Res.string.settings_language_system),
                icon = Glyphs.Languages,
                onClick = d.onOpenLanguage,
            )
            LunaPageLink(LunaSettingsPage.LookColours, coloursLine(settings), onOpen)
            LunaPageLink(
                LunaSettingsPage.LookPictures,
                stringResource(if (d.hasWallpaper) Res.string.moon_settings_picture_on else Res.string.moon_settings_picture_off),
                onOpen,
            )
            LunaPageLink(LunaSettingsPage.LookLayout, menuLine(d), onOpen)
        }
    }
}

/** What the colours come from, or the dark they stand on while they are Luna's own. */
@Composable
private fun coloursLine(settings: AppSettings): String = when {
    settings.eInk4.enabled -> stringResource(Res.string.eink4_group)
    settings.look4.schedule -> stringResource(Res.string.moon_settings_look_by_time)
    else -> ownColoursName(settings)
        ?: if (settings.pureBlack) {
            stringResource(Res.string.settings_pure_black)
        } else {
            stringResource(Res.string.moon_settings_style_at_night, darkStyleName(DarkStyle.of(settings.darkStyle)))
        }
}

/** Whether the menu has all its pages, or how many are kept out of it. */
@Composable
private fun menuLine(d: LunaSettingsDeps): String {
    val hidden = navPages(isDesktop, d.pushAvailable).count { !d.settings.showsSidebarPage(it.name) }
    return if (hidden == 0) stringResource(Res.string.moon_settings_menu_all) else pluralStringResource(Res.plurals.moon_settings_menu_hidden, hidden, hidden)
}

/** The size of the text with its slider beside it, or under it where a long word or large text leaves no room. */
@Composable
private fun TextSizeRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val title = stringResource(Res.string.settings_text_size)
    val detail = stringResource(if (isDesktop) Res.string.settings_text_size_desktop_detail else Res.string.settings_text_size_detail)
    val size = textSizeLabel(settings.textSize)
    if (!settingRowShown(title, detail, size)) return
    Beside(
        start = {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                LunaRowTitle(title, Theme[colors][textColor])
                Text(size, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            }
        },
        end = { TextSizeSlider(settings.textSize, onSelect = { picked -> onUpdate { it.copy(textSize = picked) } }, modifier = Modifier.width(210.dp)) },
        modifier = Modifier.fillMaxWidth().lunaSettingTarget(title).padding(horizontal = LunaRowInset, vertical = 8.dp),
        onBaseline = false,
    )
}

/** The dark Luna stands on, where its colours come from when they aren't its own, when they change, and how far its light spills. */
@Composable
private fun LookColoursPage(d: LunaSettingsDeps) {
    val settings = d.settings
    val onUpdate = d.onUpdate
    LunaStack {
        LunaGroup(stringResource(Res.string.moon_settings_night)) {
            PortDarkStyleRow(settings, onUpdate)
            Divider()
            SwitchRow(
                title = stringResource(Res.string.settings_pure_black),
                detail = stringResource(Res.string.settings_pure_black_detail),
                checked = settings.pureBlack,
                onCheckedChange = { on -> onUpdate { it.copy(pureBlack = on) } },
            )
        }
        LunaGroup(stringResource(Res.string.moon_settings_group_themes)) {
            // The palette editor with the saved themes, the gateway's skin and the looks for high contrast.
            Appearance3ThemeRows(settings, onUpdate)
            Divider()
            dev.hermeskotlin.ui.look4.Look4ThemeRequestRow()
        }
        LunaGroup(stringResource(Res.string.look4_schedule_title)) { dev.hermeskotlin.ui.look4.Look4ScheduleRows(settings, onUpdate) }
        LunaGroup(stringResource(Res.string.moon_settings_group_light)) { LunaGlowSettingsRows(settings, onUpdate) }
    }
}

/** The picture behind a chat, seen at once on the piece of a conversation over it, and the faces Luna and the bots wear. */
@Composable
private fun LookPicturesPage(d: LunaSettingsDeps) {
    val settings = d.settings
    val onUpdate = d.onUpdate
    LunaStack {
        LunaStack(spacing = PART_GAP) {
            LookSample(settings, d.wallpaper)
            LunaGroup(null) {
                ChatBackgroundRow(d)
                if (d.hasWallpaper) {
                    Divider()
                    Field(stringResource(Res.string.settings_background_strength), detail = stringResource(Res.string.settings_background_strength_detail)) {
                        // The control takes its labels as a plain lambda, so the words are resolved first.
                        val wallpaperLabels = WallpaperStrength.entries.associateWith { wallpaperStrengthLabel(it) }
                        SegmentedControl(
                            options = WallpaperStrength.entries,
                            selected = settings.wallpaperStrength,
                            onSelect = { strength -> onUpdate { it.copy(wallpaperStrength = strength) } },
                            optionLabel = { wallpaperLabels.getValue(it) },
                        )
                    }
                }
                Divider()
                SwitchRow(
                    title = stringResource(Res.string.settings_opaque_composer),
                    detail = stringResource(Res.string.settings_opaque_composer_detail),
                    checked = settings.opaqueComposer,
                    onCheckedChange = { on -> onUpdate { it.copy(opaqueComposer = on) } },
                )
            }
        }
        LunaGroup(stringResource(Res.string.moon_settings_group_faces)) {
            PortAppMarkRow()
            Divider()
            // The face that speaks while a reply is read aloud (look4/Look4Avatar.kt).
            dev.hermeskotlin.ui.look4.Look4AvatarRows(settings, onUpdate)
            Divider()
            Appearance3BlobFacesRow(settings, onUpdate)
        }
        // The pet over other apps and the live wallpaper; a computer has neither.
        Appearance3PhoneRows(settings, onUpdate)
    }
}

/** The picture behind every chat, to choose, change or take away. */
@Composable
private fun ChatBackgroundRow(d: LunaSettingsDeps) {
    Field(stringResource(Res.string.settings_chat_background), detail = stringResource(Res.string.settings_chat_background_detail)) {
        // The buttons go under the picture where large text leaves no room beside it.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            if (d.wallpaper != null) {
                Image(
                    d.wallpaper,
                    contentDescription = stringResource(Res.string.settings_chat_background_current),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 40.dp, height = 64.dp).clip(RoundedCornerShape(Theme[radii][radiusSmall])),
                )
            }
            Button(
                stringResource(if (d.hasWallpaper) Res.string.common_change else Res.string.common_choose_photo),
                onClick = d.onChooseWallpaper,
                variant = ButtonVariant.Secondary,
                leadingIcon = Glyphs.Image,
            )
            if (d.hasWallpaper) Button(stringResource(Res.string.common_remove), onClick = d.onRemoveWallpaper, variant = ButtonVariant.Ghost)
        }
        if (d.wallpaperError != null) {
            CopyableOnDesktop { Text(d.wallpaperError, style = Theme[typography][bodySmall], color = Theme[colors][danger]) }
        }
    }
}

/** What stands where: the sidebar and the pages in it, then the screens that aren't like most, a flip phone's outer one and E Ink. */
@Composable
private fun LookLayoutPage(d: LunaSettingsDeps) {
    val settings = d.settings
    val onUpdate = d.onUpdate
    LunaStack {
        LunaStack(spacing = PART_GAP) {
            LunaGroup(stringResource(Res.string.luna_settings_group_sidebar)) {
                if (isDesktop) {
                    SwitchRow(
                        title = stringResource(Res.string.settings_projects_as_list),
                        detail = stringResource(Res.string.settings_projects_as_list_detail),
                        checked = settings.projectsAsDropdown,
                        onCheckedChange = { on -> onUpdate { it.copy(projectsAsDropdown = on) } },
                    )
                    Divider()
                }
                SwitchRow(
                    title = stringResource(Res.string.settings_sidebar_switch),
                    detail = stringResource(Res.string.settings_sidebar_switch_detail),
                    checked = settings.sidebarModeSwitch,
                    onCheckedChange = { on -> onUpdate { it.copy(sidebarModeSwitch = on) } },
                )
                // Without the switch, which side the sidebar shows is picked here.
                if (!settings.sidebarModeSwitch) {
                    Divider()
                    Field(stringResource(Res.string.settings_sidebar_view), detail = stringResource(Res.string.settings_sidebar_view_detail)) {
                        // The control takes its labels as a plain lambda, so the words are resolved first.
                        val viewLabels = SidebarMode.entries.associateWith { stringResource(navLabel(it.page)) }
                        SegmentedControl(
                            options = SidebarMode.entries,
                            selected = settings.sidebarView,
                            onSelect = { view -> onUpdate { it.copy(sidebarView = view) } },
                            optionLabel = { viewLabels.getValue(it) },
                            optionIcon = { navIcon(it.page) },
                        )
                    }
                }
            }
            LunaGroup(null, flat = true) {
                NavRow(
                    title = stringResource(Res.string.settings_sidebar_pages),
                    detail = sidebarPagesSummary(settings, d.pushAvailable),
                    icon = Glyphs.LayoutList,
                    onClick = d.onOpenSidebarPages,
                )
            }
        }
        LunaGroup(stringResource(Res.string.moon_settings_group_screens)) {
            PortCoverScreenRow(settings, onUpdate)
            Divider()
            // The E Ink look and turning pages with the volume keys (eink4/EInk4SettingsRows.kt).
            dev.hermeskotlin.ui.eink4.EInk4SettingsRows(settings, onUpdate)
        }
    }
}

// ---- Chats & replies ----

@Composable
private fun ChatsPage(settings: AppSettings, onOpen: (LunaSettingsPage) -> Unit) {
    LunaStack(spacing = 22.dp) {
        LunaGroup(stringResource(Res.string.luna_settings_group_conversation), flat = true) {
            LunaPageLink(LunaSettingsPage.ChatsReading, chatsLine(settings), onOpen)
            LunaPageLink(
                LunaSettingsPage.ChatsReplies,
                stringResource(if (settings.suggestedReplies) Res.string.moon_settings_replies_suggest else Res.string.moon_settings_replies_plain),
                onOpen,
            )
            LunaPageLink(LunaSettingsPage.ChatsComposer, stringResource(Res.string.luna_settings_chats_composer_detail), onOpen)
        }
        LunaGroup(stringResource(Res.string.luna_settings_group_chats_more), flat = true) {
            LunaPageLink(
                LunaSettingsPage.ChatsModels,
                stringResource(if (settings.showUsage) Res.string.moon_settings_usage_on else Res.string.moon_settings_usage_off),
                onOpen,
            )
            LunaPageLink(LunaSettingsPage.ChatsList, stringResource(Res.string.luna_settings_chats_list_detail), onOpen)
        }
        LunaGroup(stringResource(Res.string.luna_settings_group_activity), flat = true) {
            LunaPageLink(LunaSettingsPage.ChatsEvents, stringResource(Res.string.luna_settings_chats_events_detail), onOpen)
            LunaPageLink(LunaSettingsPage.ChatsScreenUse, stringResource(Res.string.luna_settings_chats_screen_detail), onOpen)
        }
    }
}

@Composable
private fun ChatsReadingPage(d: LunaSettingsDeps) {
    val settings = d.settings
    val onUpdate = d.onUpdate
    LunaStack {
        LunaGroup(stringResource(Res.string.luna_settings_group_replies_show)) {
            PortReadingModeRow(settings, onUpdate)
            Divider()
            SwitchRow(
                title = stringResource(Res.string.settings_show_reasoning),
                detail = stringResource(Res.string.settings_show_reasoning_detail),
                checked = settings.showReasoning,
                onCheckedChange = { on -> onUpdate { it.copy(showReasoning = on) } },
            )
            Divider()
            SwitchRow(
                title = stringResource(Res.string.settings_show_tool_activity),
                detail = stringResource(Res.string.settings_show_tool_activity_detail),
                checked = settings.showToolActivity,
                onCheckedChange = { on -> onUpdate { it.copy(showToolActivity = on) } },
            )
            Divider()
            SwitchRow(
                title = stringResource(Res.string.settings_message_timestamps),
                detail = stringResource(Res.string.settings_message_timestamps_detail),
                checked = settings.showTimestamps,
                onCheckedChange = { on -> onUpdate { it.copy(showTimestamps = on) } },
            )
            Divider()
            SwitchRow(
                title = stringResource(Res.string.settings_wrap_code),
                detail = stringResource(Res.string.settings_wrap_code_detail),
                checked = settings.wrapCode,
                onCheckedChange = { on -> onUpdate { it.copy(wrapCode = on) } },
            )
            Divider()
            SwitchRow(
                title = stringResource(Res.string.settings_show_pet),
                detail = stringResource(Res.string.settings_show_pet_detail),
                checked = settings.showPet,
                onCheckedChange = { on -> onUpdate { it.copy(showPet = on) } },
            )
        }
        LunaGroup(stringResource(Res.string.luna_settings_group_links)) {
            SwitchRow(
                title = stringResource(Res.string.settings_link_previews),
                detail = stringResource(Res.string.settings_link_previews_detail),
                checked = settings.showLinkPreviews,
                onCheckedChange = { on -> onUpdate { it.copy(showLinkPreviews = on) } },
            )
            if (!isDesktop) {
                Divider()
                SwitchRow(
                    title = stringResource(Res.string.settings_open_web_links_in_browser),
                    detail = stringResource(Res.string.settings_open_web_links_in_browser_detail),
                    checked = settings.openWebLinksInBrowser,
                    onCheckedChange = { on -> onUpdate { it.copy(openWebLinksInBrowser = on) } },
                )
            }
        }
    }
}

/**
 * What becomes of a reply, by what one looks for: what it offers to answer with, what is drawn in it, what Hermes did for
 * it, its tables, its text and its links.
 */
@Composable
private fun ChatsRepliesPage(d: LunaSettingsDeps) {
    val settings = d.settings
    val onUpdate = d.onUpdate
    LunaStack {
        LunaStack(spacing = PART_GAP) {
            LunaGroup(stringResource(Res.string.luna_settings_group_suggestions)) {
                ReplyChoicesRow(settings, onUpdate)
                Divider()
                SwitchRow(
                    title = stringResource(Res.string.settings_suggested_replies),
                    detail = suggestionsDetail(settings.suggestedReplies, d.suggestions),
                    checked = settings.suggestedReplies,
                    onCheckedChange = { on -> onUpdate { it.copy(suggestedReplies = on) } },
                )
            }
            LunaGroup(null, flat = true) { SuggestionsPluginRows(d) }
        }
        LunaStack(spacing = PART_GAP) {
            LunaGroup(stringResource(Res.string.luna_settings_group_cards)) {
                // Diagrams, charts and videos: ReplyCardsSettingsRows.kt.
                ReplyCardsSettingsRows(settings, onUpdate)
                PlacesMapRow(settings, onUpdate)
                // The cards Hermes writes itself, and OpenUI Lang: UiCards4SettingsRows.kt and OpenUiSettingsRow.kt.
                UiCards4SettingsRow(settings, onUpdate)
                OpenUiSettingsRow(settings, onUpdate)
            }
            LunaGroup(null, flat = true) { UiCards4SkillRow(settings, d.gateway) }
        }
        LunaGroup(stringResource(Res.string.moon_settings_group_work)) {
            // Tool results by their kind, and the pictures tools made: ReplyViews5SettingsRows.kt.
            ReplyViews5SettingsRows(settings, onUpdate)
            // Files changed, task flow, the pull request, folded memory: ReplyCardsSettingsRows.kt.
            ReplyWorkSettingsRows(settings, onUpdate)
        }
        LunaStack(spacing = PART_GAP) {
            LunaGroup(stringResource(Res.string.moon_settings_group_tables)) { Replies4SettingsRows(settings, onUpdate) }
            // The formats themselves, only while they're used: Replies4SettingsRows.kt.
            if (settings.replies4.replyFormats) {
                LunaGroup(null) { ReplyFormatRows(settings, onUpdate) }
                LunaGroup(null, flat = true) { ReplyFormatsFoot(settings) }
            }
        }
        LunaGroup(stringResource(Res.string.luna_settings_group_markdown)) { Markdown3SettingsRows(settings, onUpdate) }
        // Notes in Obsidian and the user's own rules: Markdown3SettingsRows.kt.
        LunaGroup(stringResource(Res.string.luna_settings_group_links)) { Markdown3LinkRows(settings, onUpdate) }
        dev.hermeskotlin.ui.chatextras4.ChatExtras4SettingsGroup(settings, onUpdate) // For me (chatextras4)
    }
}

/** What the gateway's plugin for suggested replies still needs: to be installed, which is asked about first, or to be looked for once more. */
@Composable
private fun SuggestionsPluginRows(d: LunaSettingsDeps) {
    var installAsked by remember { mutableStateOf(false) }
    SuggestionsInstallDialog(installAsked, onDismiss = { installAsked = false }) {
        installAsked = false
        d.onInstallSuggestions()
    }
    if (!d.settings.suggestedReplies) return
    val plugin = d.suggestions
    if (plugin == SuggestionsPlugin.Missing || plugin is SuggestionsPlugin.Failed || plugin == SuggestionsPlugin.NotListed) {
        ActionRow(stringResource(Res.string.settings_suggestions_install_row), Glyphs.Download) { installAsked = true }
    }
    if (plugin == SuggestionsPlugin.NeedsRestart || plugin == SuggestionsPlugin.Unknown) {
        ActionRow(stringResource(Res.string.common_check_again), Glyphs.RefreshCw, onClick = d.onCheckSuggestions)
    }
}

@Composable
private fun ChatsComposerPage(d: LunaSettingsDeps) {
    val settings = d.settings
    val onUpdate = d.onUpdate
    LunaStack {
        LunaGroup(stringResource(Res.string.luna_settings_group_sending)) {
            Field(
                stringResource(Res.string.settings_running_send),
                detail = stringResource(Res.string.settings_running_send_detail, runningSendSummary(settings.runningSend)),
            ) {
                LunaChoices(RunningSend.entries, settings.runningSend, onSelect = { mode -> onUpdate { it.copy(runningSend = mode) } }) { mode ->
                    runningSendLabel(mode)
                }
            }
            Divider()
            SwitchRow(
                title = stringResource(Res.string.settings_use_last_project),
                detail = stringResource(Res.string.settings_use_last_project_detail),
                checked = settings.useLastProject,
                onCheckedChange = { on -> onUpdate { it.copy(useLastProject = on) } },
            )
            // Phone only: TranscriptPortSettings.kt.
            HideKeyboardRow(settings, onUpdate)
            // The outbox and background work: ConnectNotifySettings.kt.
            ConnectNotifyChatRows(settings, onUpdate)
            dev.hermeskotlin.ui.chatfinish5.ChatFinish5ComposerRows(settings, onUpdate) // Luna's own camera (chatfinish5)
        }
        LunaStack(spacing = PART_GAP) {
            LunaGroup(stringResource(Res.string.luna_settings_group_prompts), flat = true) {
                NavRow(
                    title = stringResource(Res.string.settings_start_instruction),
                    // ifEmpty's lambda isn't composable, so the fallback is picked before the words are.
                    detail = settings.startInstruction.trim().takeIf { it.isNotEmpty() }
                        ?: stringResource(Res.string.settings_start_instruction_none),
                    icon = Glyphs.MessageSquarePlus,
                    onClick = d.onOpenStartInstruction,
                    detailLines = 2,
                )
                SavedPromptsRow(settings, onUpdate)
            }
            LunaGroup(null) {
                // Trigger phrases, offers to schedule and to watch, the order of the `/` list: Composer3SettingsRows.kt.
                Composer3SettingsRows(settings, onUpdate)
                Divider()
                SwitchRow(
                    title = stringResource(Res.string.gwadmin_prompt_history),
                    detail = stringResource(Res.string.gwadmin_prompt_history_detail),
                    checked = settings.promptHistory,
                    onCheckedChange = { on -> onUpdate { it.copy(promptHistory = on) } },
                )
            }
        }
        LunaGroup(stringResource(Res.string.luna_settings_group_attachments)) {
            // Pasted links, long pastes, video frames (files/FilesSettingsRows.kt).
            dev.hermeskotlin.ui.files.FilesAttachmentsSettingsRows(settings, onUpdate)
        }
    }
}

@Composable
private fun ChatsModelsPage(d: LunaSettingsDeps) {
    val settings = d.settings
    val onUpdate = d.onUpdate
    LunaStack {
        LunaGroup(stringResource(Res.string.luna_settings_group_replies)) {
            ModelsUsageChatRows(settings, onUpdate)
            // The thinking per message and the provider that served a reply (Chat5SettingsRows.kt).
            Chat5SettingsRows(settings, onUpdate)
            Divider()
            SwitchRow(
                title = stringResource(Res.string.settings_show_usage),
                detail = stringResource(Res.string.settings_show_usage_detail),
                checked = settings.showUsage,
                onCheckedChange = { on -> onUpdate { it.copy(showUsage = on) } },
            )
            // The running reply's step meter and the chat's scheduled-jobs chip (Ops4SettingsRows.kt).
            Ops4ChatSettingsRows(settings, onUpdate)
        }
        LunaGroup(stringResource(Res.string.luna_settings_group_recaps)) {
            // Recaps, the summary across bots, ticking tasks back into notes (ui/proactive).
            dev.hermeskotlin.ui.proactive.ProactiveSettingsRows(settings, onUpdate)
        }
    }
}

/** What stands in and round a chat, how one gets from one to the next, and which of them are kept on this device. */
@Composable
private fun ChatsListPage(d: LunaSettingsDeps) {
    val settings = d.settings
    val onUpdate = d.onUpdate
    LunaStack {
        LunaStack(spacing = PART_GAP) {
            LunaGroup(stringResource(Res.string.luna_settings_group_transcript)) {
                TranscriptPortSettingsRows(settings, onUpdate)
                Transcript2SettingsRows(settings, onUpdate)
            }
            // What was allowed and declined before: ApprovalHistory.kt.
            LunaGroup(null, flat = true) { ApprovalHistoryRow() }
        }
        // A computer has no swipes.
        LunaGroup(stringResource(Res.string.moon_settings_group_swipes)) {
            ChatSwipeLeftRow(settings, onUpdate)
            SwipeToQuoteRow(settings, onUpdate)
        }
        LunaGroup(stringResource(Res.string.luna_settings_group_chat_list)) { Chats3SettingsRows(settings, onUpdate) }
        LunaGroup(stringResource(Res.string.port4_chatlist4_settings_group)) { dev.hermeskotlin.ui.chatlist4.ChatList4SettingsRows(settings, onUpdate) }
        LunaGroup(stringResource(Res.string.port4_chatnav4_settings_group)) { dev.hermeskotlin.ui.chatnav4.ChatNav4SettingsRows(settings, onUpdate) }
        LunaGroup(stringResource(Res.string.moon_settings_group_kept)) { Chats3KeptRows(settings, onUpdate) }
    }
}

// ---- Voice ----

@Composable
private fun VoicePage(d: LunaSettingsDeps, onOpen: (LunaSettingsPage) -> Unit) {
    val settings = d.settings
    val onUpdate = d.onUpdate
    LunaStack {
        // What is changed most of it: whom a call goes to, and dictating.
        LunaGroup(null) {
            CallTargetRow(settings.callTargets[d.gatewayUrl] ?: CallTarget(), d.botFaces, d.onChooseCallTarget)
            Divider()
            SwitchRow(
                title = stringResource(Res.string.settings_dictation),
                detail = stringResource(Res.string.settings_dictation_detail),
                checked = settings.dictation,
                onCheckedChange = { on -> onUpdate { it.copy(dictation = on) } },
            )
            if (settings.dictation) {
                Divider()
                Field(
                    stringResource(Res.string.settings_dictate_with),
                    detail = when (settings.dictationEngine) {
                        DictationEngine.Device -> stringResource(Res.string.settings_dictate_device)
                        DictationEngine.Gateway -> stringResource(Res.string.settings_dictate_gateway)
                    },
                ) {
                    // The control takes its labels as a plain lambda, so the words are resolved first.
                    val dictationLabels = DictationEngine.entries.associateWith { dictationEngineLabel(it) }
                    SegmentedControl(
                        options = DictationEngine.entries,
                        selected = settings.dictationEngine,
                        onSelect = { engine -> onUpdate { it.copy(dictationEngine = engine) } },
                        optionLabel = { dictationLabels.getValue(it) },
                    )
                }
                // Only the phone's recognizer takes it: the gateway listens for the profile's stt.language.
                if (settings.dictationEngine == DictationEngine.Device) {
                    Divider()
                    DictationLanguageRow(
                        selected = dictationLanguageFor(settings.dictationLanguage),
                        onSelect = { language -> onUpdate { it.copy(dictationLanguage = language?.tag) } },
                    )
                }
            }
        }
        LunaGroup(null, flat = true) {
            LunaPageLink(LunaSettingsPage.VoiceChat, stringResource(Res.string.luna_settings_voice_chat_detail), onOpen)
            LunaPageLink(
                LunaSettingsPage.VoiceDictation,
                stringResource(Res.string.luna_settings_voice_dictation_detail),
                onOpen,
                title = stringResource(Res.string.luna_settings_voice_dictation_more),
            )
            if (lunaSettingsPageShown(LunaSettingsPage.VoiceWake)) {
                LunaPageLink(
                    LunaSettingsPage.VoiceWake,
                    stringResource(if (settings.wakePhrase) Res.string.moon_settings_voice_listens else Res.string.moon_settings_wake_off),
                    onOpen,
                )
            }
            LunaPageLink(LunaSettingsPage.VoiceReadAloud, stringResource(Res.string.luna_settings_voice_read_detail), onOpen)
            LunaPageLink(LunaSettingsPage.VoiceEngines, stringResource(Res.string.luna_settings_voice_engines_detail), onOpen)
        }
        LunaGroup(stringResource(Res.string.luna_settings_group_bedside)) {
            // Bedside mode: Port2ConnectLayoutSettings.kt.
            BedsideModeRow()
            Divider()
            BedsideSettingsRows(settings, onUpdate)
            // The desk screen's glance and opening on charge (composer4/DeskScreen.kt).
            dev.hermeskotlin.ui.composer4.DeskScreenSettingsRows(settings, onUpdate)
        }
    }
}

@Composable
private fun VoiceChatPage(d: LunaSettingsDeps) {
    val settings = d.settings
    val onUpdate = d.onUpdate
    LunaStack {
        LunaGroup(stringResource(Res.string.luna_settings_group_voice_chat)) {
            VoiceAudioSettings(settings, onUpdate)
            TalkPhoneSettingsRows(settings, onUpdate)
            // Round 4's speech in and out: priming, the silent earphone microphone, digests, volume (Voice4SettingsRows.kt).
            Voice4ChatRows(settings, onUpdate)
            TalkWatch4SettingsRows(settings, onUpdate)
            Spoken4ChatSettings(settings, onUpdate)
            // Hermes ends the voice chat after your goodbye (handsfree5, Hangup5SettingsRow.kt).
            Hangup5SettingsRow(settings, onUpdate)
        }
        LunaGroup(stringResource(Res.string.luna_settings_group_listening)) {
            // From Short to Very patient, as a menu (Listening2Settings.kt).
            Listening2PauseRow(settings, onUpdate)
            VoiceListeningSettings(settings, onUpdate)
        }
        LunaGroup(stringResource(Res.string.luna_settings_group_live_calls)) {
            LiveCallSettings(settings, onUpdate, callControls = liveCallControlsAvailable(), watch = !isDesktop)
            LiveCalls3SettingsRows(settings, onUpdate)
        }
        // Round 4's hands-free calls: own voice, room asides, quiet notifications, 'mm-hm', memory review (Handsfree4SettingsRows.kt).
        Handsfree4SettingsGroup(settings, onUpdate)
        LunaGroup(stringResource(Res.string.luna_settings_group_commands)) {
            InstantCommandsSettings(settings, onUpdate)
        }
    }
}

@Composable
private fun VoiceDictationPage(d: LunaSettingsDeps) {
    LunaStack {
        LunaGroup(stringResource(Res.string.luna_settings_group_cleanup)) {
            Listening2Settings(d.settings, d.onUpdate)
        }
        LunaGroup(stringResource(Res.string.luna_settings_group_memos)) {
            Dictation3SettingsRows(d.settings, d.onUpdate, d.gatewayUrl)
        }
        // Other apps' audio, written down on the phone (listen4, Listen4PlaybackRows.kt).
        if (!isDesktop) LunaGroup(stringResource(Res.string.listen4_group_playback)) { Listen4PlaybackRows(d.settings, d.onUpdate) }
    }
}

@Composable
private fun VoiceWakePage(d: LunaSettingsDeps) {
    LunaStack {
        // The page is named after these, so they need no label.
        LunaGroup(null) {
            // The phrase, its words, listening in the background (AssistantEntrySettings.kt).
            WakePhraseRows(d.settings, d.onUpdate)
            // Listen with: the recognizer or a keyword model (listen4, Listen4SettingsRows.kt).
            Listen4WakeRows(d.settings, d.onUpdate)
        }
        LunaGroup(stringResource(Res.string.luna_settings_group_hands_free)) {
            // Hands-free listening, round 3: WakeListening3Settings.kt.
            WakeListening3SettingsRows(d.settings, d.onUpdate)
            Listen4CommandRow(d.settings, d.onUpdate)
        }
    }
}

@Composable
private fun VoiceReadAloudPage(d: LunaSettingsDeps) {
    LunaStack {
        // The page is named after these, so they need no label.
        LunaGroup(null) {
            VoiceOutputSettings(d.settings, d.onUpdate)
            Spoken4ListeningSettings(d.settings, d.onUpdate, d.gatewayUrl)
        }
        LunaGroup(stringResource(Res.string.luna_settings_group_voices)) {
            VoiceOutput3SettingsRows(d.settings, d.onUpdate, d.gatewayUrl)
        }
    }
}

// ---- Notifications & inbox ----

@Composable
private fun NotificationsPage(d: LunaSettingsDeps) {
    val settings = d.settings
    val onUpdate = d.onUpdate
    LunaStack {
        LunaGroup(stringResource(Res.string.luna_settings_group_alerts)) {
            SwitchRow(
                title = stringResource(Res.string.settings_notify_requests),
                detail = if (isDesktop) stringResource(Res.string.settings_notify_requests_desktop_detail) else stringResource(Res.string.settings_notify_requests_detail),
                checked = settings.notifyRequests,
                onCheckedChange = { on -> onUpdate { it.copy(notifyRequests = on) } },
            )
            Divider()
            SwitchRow(
                title = stringResource(Res.string.settings_notify_replies),
                detail = if (isDesktop) stringResource(Res.string.settings_notify_replies_desktop_detail) else stringResource(Res.string.settings_notify_replies_detail),
                checked = settings.notifyReplies,
                onCheckedChange = { on -> onUpdate { it.copy(notifyReplies = on) } },
            )
            if (!isDesktop) {
                Divider()
                SwitchRow(
                    title = stringResource(Res.string.settings_live_updates),
                    detail = stringResource(Res.string.settings_live_updates_detail),
                    checked = settings.liveUpdates,
                    onCheckedChange = { on -> onUpdate { it.copy(liveUpdates = on) } },
                )
            }
        }
        // The chats that aren't on screen, while Luna is open.
        LunaGroup(stringResource(Res.string.obsidian_settings_group_other_chats)) {
            SwitchRow(
                title = stringResource(Res.string.settings_notify_other_in_app),
                detail = stringResource(Res.string.settings_notify_other_in_app_detail),
                checked = settings.notifyOtherChatsInApp,
                onCheckedChange = { on -> onUpdate { it.copy(notifyOtherChatsInApp = on) } },
            )
            Divider()
            SwitchRow(
                title = stringResource(Res.string.settings_alerts_other_chats),
                detail = stringResource(Res.string.settings_alerts_other_chats_detail) + " " +
                    if (isDesktop) {
                        stringResource(Res.string.settings_alerts_desktop_next, keysLabel("Ctrl+Tab"))
                    } else {
                        stringResource(Res.string.settings_alerts_phone_next)
                    },
                checked = settings.otherChatsAlerts,
                onCheckedChange = { on -> onUpdate { it.copy(otherChatsAlerts = on) } },
            )
            // What the alerts do, only while they're on.
            if (settings.otherChatsAlerts) {
                Divider()
                SwitchRow(
                    title = stringResource(Res.string.settings_banner_other_chats),
                    detail = stringResource(Res.string.settings_banner_other_chats_detail),
                    checked = settings.otherChatsBanner,
                    onCheckedChange = { on -> onUpdate { it.copy(otherChatsBanner = on) } },
                )
                // A computer doesn't buzz.
                if (!isDesktop) Divider()
                if (!isDesktop) SwitchRow(
                    title = stringResource(Res.string.settings_vibrate_other_chats),
                    detail = stringResource(Res.string.settings_vibrate_other_chats_detail),
                    checked = settings.otherChatsVibrate,
                    onCheckedChange = { on -> onUpdate { it.copy(otherChatsVibrate = on) } },
                )
            }
        }
        LunaGroup(stringResource(Res.string.luna_settings_group_rules), flat = true) {
            // Categories, quiet hours, Desktop messages, sounds, hooks: Notify3SettingsScreen.kt.
            Notify3SettingsEntry()
            // Approvals and calls from Hermes: approvals3/Approvals3SettingsScreen.kt.
            dev.hermeskotlin.ui.approvals3.Approvals3SettingsEntry()
        }
        // How they get here: what is on or off, then what each of the ways is set up with.
        LunaStack(spacing = PART_GAP) {
            LunaGroup(stringResource(Res.string.luna_settings_group_delivery)) {
                var installAsked by remember { mutableStateOf(false) }
                PluginInstallDialog(
                    visible = installAsked,
                    feature = stringResource(Res.string.settings_notifications_anywhere),
                    what = stringResource(if (isDesktop) Res.string.plugin_notifications_what_desktop else Res.string.plugin_notifications_what),
                    onDismiss = { installAsked = false },
                ) {
                    installAsked = false
                    d.onPushAnywhere(true)
                }
                if (d.pushAvailable) SwitchRow(
                    title = stringResource(Res.string.settings_notifications_anywhere),
                    detail = pushDetail(settings.pushAnywhere, d.push),
                    checked = settings.pushAnywhere,
                    // On installs code on the gateway: said first, done only once the user agrees.
                    onCheckedChange = { on -> if (on) installAsked = true else d.onPushAnywhere(false) },
                )
                // Battery Saver and quick replies in a notification: ConnectNotifySettings.kt.
                ConnectNotifyPushRows(settings, d.pushAvailable, onUpdate)
                // Scheduled-job results from local alarms: Port2ConnectLayoutSettings.kt.
                CronAlarmSettingsRow(settings, onUpdate)
                // Host health alerts, phone only and off by default (Ops4SettingsRows.kt).
                Ops4HostAlertsRows(settings, onUpdate)
                // Clearing what was read or answered on another device, off by default (sync5/Sync5SettingsRows.kt).
                dev.hermeskotlin.ui.sync5.Sync5NotificationRows(settings.sync5.clearReadElsewhere) { on -> onUpdate { it.copy(sync5 = it.sync5.copy(clearReadElsewhere = on)) } }
            }
            LunaGroup(null, flat = true) {
                // The ntfy server and a UnifiedPush distributor: ConnectNotifySettings.kt.
                ConnectNotifyServerRows(settings, d.pushAvailable, onUpdate)
                // Whether Android may put the app to sleep in the background (reach/ReachDevice.kt).
                dev.hermeskotlin.ui.reach.ReachBatteryRow()
                val pushUpdate = d.push.update
                if (d.pushAvailable && settings.pushAnywhere && pushUpdate != null) PluginUpdateRow(pushUpdate, d.onPushUpdate)
                if (d.pushAvailable && settings.pushAnywhere && d.push.state == PushStatus.State.On) {
                    ActionRow(
                        when (d.pushTest) {
                            true -> stringResource(Res.string.settings_push_test_sent)
                            false -> stringResource(Res.string.settings_push_test_failed)
                            null -> stringResource(Res.string.settings_push_test)
                        },
                        Glyphs.Send,
                        d.onPushTest,
                    )
                }
                // The connector's push, which profiles notify, the push log, outside approvals: Push4Settings.kt.
                Push4SettingsEntry(settings)
            }
        }
    }
}

// ---- Phone & devices, Shortcuts & automation ----

@Composable
private fun PhonePage(d: LunaSettingsDeps) {
    LunaGroup(null, flat = true) {
        NavRow(
            title = stringResource(Res.string.settings_phone_tools),
            detail = phoneToolsSummary(d.settings),
            icon = Glyphs.Smartphone,
            onClick = d.onOpenPhoneTools,
        )
        // The Hermes keyboard, the talk key, Run in Termux: SensitiveControlSettingsScreen.kt.
        SensitiveControlSettingsEntry(d.settings)
        // Texts and other apps' notifications for Hermes, with privacy filters: Messages4Settings.kt.
        Messages4SettingsEntry(d.settings)
        // The agent driving the screen, each session asked: PhoneControl4Settings.kt.
        PhoneControl4SettingsEntry(d.settings)
        // Anti-theft tools, armed with a code: AntiTheftSettings.kt (phonetools4).
        AntiTheftSettingsEntry(d.settings)
        NavRow(
            title = stringResource(Res.string.settings_connected_devices),
            detail = connectedDevicesSummary(d.settings),
            icon = Glyphs.Watch,
            onClick = d.onOpenConnectedDevices,
        )
    }
}

@Composable
private fun ShortcutsPage(d: LunaSettingsDeps) {
    LunaStack {
        LunaStack(spacing = PART_GAP) {
            LunaGroup(stringResource(Res.string.luna_settings_group_assistant)) {
                AssistantEntrySettingsRows(d.settings, d.gatewayUrl, d.onUpdate, d.assistantEntryChat, wakeRows = false)
            }
            LunaGroup(null, flat = true) { AssistantModelRow(d.settings, d.onUpdate) }
        }
        LunaStack(spacing = PART_GAP) {
            // The ways in for automations: AutomationEntrySettings.kt.
            LunaGroup(stringResource(Res.string.luna_settings_group_ways_in)) { AutomationEntrySettingsRows(d.settings, d.onUpdate) }
            // Triggers, share actions, shortcuts, the assistant's gestures, Tasker events: EntryAutomation3SettingsScreen.kt.
            LunaGroup(null, flat = true) { EntryAutomation3SettingsEntry(d.settings) }
        }
    }
}

// ---- Privacy & security ----

@Composable
private fun PrivacyPage(d: LunaSettingsDeps, onOpen: (LunaSettingsPage) -> Unit) {
    val settings = d.settings
    LunaStack(spacing = 16.dp) {
        if (!isDesktop) {
            val canLock = deviceHasScreenLock()
            LunaGroup(null) {
                SwitchRow(
                    title = stringResource(Res.string.settings_app_lock),
                    detail = stringResource(if (canLock || settings.appLock) Res.string.settings_app_lock_detail else Res.string.settings_app_lock_needs_screen_lock),
                    checked = settings.appLock,
                    onCheckedChange = { on -> if (canLock || !on) d.onUpdate { it.copy(appLock = on) } },
                )
            }
        }
        LunaGroup(null, flat = true) {
            // The gateway's vault for the profile the chats use: what the agent signs in to sites with.
            NavRow(
                title = stringResource(Res.string.settings_vault),
                detail = stringResource(Res.string.settings_vault_detail),
                icon = Glyphs.KeyRound,
                onClick = d.onOpenVault,
            )
            // What an Allow takes is looked for here as often as under Notifications.
            LunaPageLink(LunaSettingsPage.Approvals, approvalsLine(settings), onOpen)
        }
    }
}

// ---- Backup & sync ----

@Composable
private fun BackupPage(d: LunaSettingsDeps) {
    val backup = d.backup
    LunaStack {
        LunaGroup(null, flat = true) {
            NavRow(
                title = stringResource(Res.string.backup_export_file),
                detail = stringResource(Res.string.backup_export_file_detail),
                icon = Glyphs.Upload,
                onClick = backup.onExport,
            )
            NavRow(
                title = stringResource(Res.string.backup_import_file),
                detail = stringResource(Res.string.backup_import_file_detail),
                icon = Glyphs.Download,
                onClick = backup.onImport,
            )
            NavRow(
                title = stringResource(Res.string.backup_to_gateway),
                detail = stringResource(Res.string.backup_to_gateway_detail, d.gatewayName),
                icon = Glyphs.CloudUpload,
                onClick = backup.onBackUpToGateway,
            )
            NavRow(
                title = stringResource(Res.string.backup_from_gateway),
                detail = stringResource(Res.string.backup_from_gateway_detail, d.gatewayName),
                icon = Glyphs.CloudDownload,
                onClick = backup.onRestoreFromGateway,
            )
            // Only while there's a restore to take back: until the next one.
            if (backup.canUndo) {
                var undoAsked by remember { mutableStateOf(false) }
                ActionRow(stringResource(Res.string.backup_undo_last), Glyphs.Undo2) { undoAsked = true }
                Dialog(
                    visible = undoAsked,
                    onDismissRequest = { undoAsked = false },
                    title = stringResource(Res.string.backup_undo_title),
                    message = stringResource(Res.string.backup_undo_detail),
                    actions = {
                        LunaHermesActions(alignment = Alignment.End) {
                            Button(stringResource(Res.string.common_cancel), onClick = { undoAsked = false }, variant = ButtonVariant.Ghost)
                            Button(
                                stringResource(Res.string.sessions_undo),
                                onClick = {
                                    undoAsked = false
                                    backup.onUndo()
                                },
                            )
                        }
                    },
                )
            }
        }
        LunaGroup(stringResource(Res.string.luna_settings_group_sync)) {
            // Settings sync through the gateway (AppDesktopSettings.kt).
            SettingsSyncRows(d.settings, d.onUpdate)
            // Drafts shared through the gateway, off by default (sync5/Sync5SettingsRows.kt).
            dev.hermeskotlin.ui.sync5.Sync5DraftRows(d.settings.sync5.syncDrafts) { on -> d.onUpdate { it.copy(sync5 = it.sync5.copy(syncDrafts = on)) } }
        }
    }
}

// ---- About Luna ----

@Composable
private fun AboutPage(d: LunaSettingsDeps) {
    val settings = d.settings
    val onUpdate = d.onUpdate
    LunaStack {
        LunaStack(spacing = 18.dp) {
            AboutHead()
            // The one thing here that waits for the user, while there is a version to get. The search has nothing to find in it.
            if (LocalLunaSettingsRecorder.current == null) UpdateBanner()
            LunaGroup(null) {
                SwitchRow(
                    title = stringResource(Res.string.settings_check_updates),
                    detail = stringResource(Res.string.settings_check_updates_detail),
                    checked = settings.checkForUpdates,
                    onCheckedChange = { on -> onUpdate { it.copy(checkForUpdates = on) } },
                )
                // Release channel, Wi-Fi only, what's new, the crash collector (AppDesktopSettings.kt).
                AppDesktopUpdateRows(settings, onUpdate)
            }
        }
        // Share diagnostics and the connection timing log (Ops4DiagnosticsRows.kt).
        LunaGroup(stringResource(Res.string.ops4_diag_group)) { Ops4DiagnosticsRows(settings, onUpdate) }
        LunaGroup(stringResource(Res.string.luna_settings_group_hermes), flat = true) {
            InfoRow(
                stringResource(Res.string.settings_gateway),
                d.info.version?.let { stringResource(Res.string.settings_hermes_version, it) }
                    ?: stringResource(Res.string.common_checking),
                alert = if (HermesVersion.isUnsupported(d.info.version)) stringResource(Res.string.hermes_unsupported_version) else null,
            )
            // Whether this Hermes has the skill about Luna, and Add it (agents4/LunaSkillOffer.kt).
            dev.hermeskotlin.ui.agents4.LunaSkillSettingsRows()
        }
        LunaGroup(stringResource(Res.string.luna_settings_group_community), flat = true) {
            val uriHandler = LocalUriHandler.current
        }
        SupportSection(d.onOpenCredits)
        // Whose work Luna contains, and its MIT notice (LunaUpstreamCredit.kt): last on the page.
        LunaGroup(null, flat = true) { LunaUpstreamCredit() }
    }
}

/** What this is: the Moon, Luna's name with the version it is, and on a computer what it does in a sentence. */
@Composable
private fun AboutHead() {
    val version = LocalAppVersion.current ?: stringResource(Res.string.common_unknown)
    val description = if (isDesktop) stringResource(Res.string.desktop_product_description) else null
    if (!settingShown(stringResource(Res.string.settings_app_version), version, description)) return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RealMoon(64.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(Res.string.luna_settings_group_luna), style = Theme[typography][headingType], color = Theme[colors][textColor])
            CopyableOnDesktop {
                Text(stringResource(Res.string.luna_settings_about_detail, version), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            }
            if (description != null) Text(description, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
    }
}

// ---- Desktop ----

@Composable
private fun DesktopPage(d: LunaSettingsDeps) {
    val settings = d.settings
    val onUpdate = d.onUpdate
    LunaStack {
        LunaGroup(stringResource(Res.string.luna_settings_group_computer)) {
            if (d.trayAvailable) {
                SwitchRow(
                    title = stringResource(Res.string.settings_keep_running),
                    detail = stringResource(Res.string.settings_keep_running_detail),
                    checked = settings.closeToTray,
                    onCheckedChange = { on -> onUpdate { it.copy(closeToTray = on) } },
                )
                Divider()
            }
            if (d.quickEntryAvailable) {
                SwitchRow(
                    title = stringResource(Res.string.settings_quick_entry),
                    detail = quickEntryDetail() +
                        // Windows gives a hotkey to one app at a time: say so rather than leave it on and silent.
                        if (settings.quickEntry && QuickEntryHotkey.taken) {
                            " " + stringResource(Res.string.settings_quick_entry_taken)
                        } else {
                            ""
                        },
                    checked = settings.quickEntry,
                    onCheckedChange = { on -> onUpdate { it.copy(quickEntry = on) } },
                )
                Divider()
            }
            // The count on the app's icon and middle-click paste (AppDesktopSettings.kt), each with a Divider after.
            AppDesktopDesktopRows(settings, onUpdate)
            Field(
                stringResource(Res.string.settings_zoom),
                detail = stringResource(
                    Res.string.settings_zoom_detail,
                    settings.zoom,
                    keysLabel("Ctrl+="),
                    keysLabel("Ctrl+-"),
                    keysLabel("Ctrl+0"),
                ),
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // The same steps as the keys take.
                    // Each greys out at its end of the range, and 100% at 100%, rather than doing nothing.
                    Button(stringResource(Res.string.settings_zoom_smaller), onClick = { onUpdate { it.copy(zoom = zoomAfter(Shortcut.ZoomOut, it.zoom) ?: it.zoom) } }, variant = ButtonVariant.Secondary, size = ButtonSize.Small, enabled = zoomAfter(Shortcut.ZoomOut, settings.zoom) != null)
                    Button(stringResource(Res.string.settings_zoom_reset), onClick = { onUpdate { it.copy(zoom = 100) } }, variant = ButtonVariant.Secondary, size = ButtonSize.Small, enabled = settings.zoom != 100)
                    Button(stringResource(Res.string.settings_zoom_bigger), onClick = { onUpdate { it.copy(zoom = zoomAfter(Shortcut.ZoomIn, it.zoom) ?: it.zoom) } }, variant = ButtonVariant.Secondary, size = ButtonSize.Small, enabled = zoomAfter(Shortcut.ZoomIn, settings.zoom) != null)
                }
            }
        }
        // What Hermes may do on this computer.
        LunaGroup(stringResource(Res.string.luna_settings_group_hermes)) {
            d.desktopAgentCards()
            // Hermes running commands on this computer, off by default (desktop4/LocalComputer4Chat.kt).
            dev.hermeskotlin.ui.desktop4.LocalComputer4SettingsRows(settings, onUpdate)
        }
    }
}
