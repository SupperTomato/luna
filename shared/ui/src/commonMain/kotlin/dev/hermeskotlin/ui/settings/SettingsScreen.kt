package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.backup.TurnBackOn
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.bots.SidebarMode
import dev.hermeskotlin.core.gateway.CheckStage
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.gateway.StageResult
import dev.hermeskotlin.core.phone.PhoneTool
import dev.hermeskotlin.core.phone.PhoneToolsBridge
import dev.hermeskotlin.core.phone.PhoneToolsStatus.State
import dev.hermeskotlin.core.phone.enabledPhoneTools
import dev.hermeskotlin.core.plugins.NextPromptApi
import dev.hermeskotlin.core.push.PushStatus
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.CallTarget
import dev.hermeskotlin.core.settings.DictationEngine
import dev.hermeskotlin.core.settings.RunningSend
import dev.hermeskotlin.core.settings.TextSize
import dev.hermeskotlin.core.settings.ThemeMode
import dev.hermeskotlin.core.settings.WallpaperStrength
import dev.hermeskotlin.core.voice.DictationLanguage
import dev.hermeskotlin.core.voice.DictationLanguages
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.DropdownMenu
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MenuAction
import dev.hermeskotlin.designsystem.components.MenuChoice
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.MoonPhase
import dev.hermeskotlin.designsystem.components.RealMoon
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.Surface
import dev.hermeskotlin.designsystem.components.Switch
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.heading as headingType
import dev.hermeskotlin.designsystem.icons.AppWindow
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.Ellipsis
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Languages
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.designsystem.icons.Phone
import dev.hermeskotlin.designsystem.icons.ShieldCheck
import dev.hermeskotlin.designsystem.icons.Smartphone
import dev.hermeskotlin.designsystem.icons.Star
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.strokeStrong
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.LanguagePageReturn
import dev.hermeskotlin.ui.PageRowHeight
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.QuickEntryHotkey
import dev.hermeskotlin.ui.SidebarPage
import dev.hermeskotlin.ui.admin.GatewayAdminOverlays
import dev.hermeskotlin.ui.admin.GatewayAdminSettingsRows
import dev.hermeskotlin.ui.admin.rememberGatewayAdminPages
import dev.hermeskotlin.ui.approvals3.Approvals3SettingsOverlay
import dev.hermeskotlin.ui.approvals3.rememberApprovals3Danger
import dev.hermeskotlin.ui.backup.BackupPages
import dev.hermeskotlin.ui.backup.BackupStep
import dev.hermeskotlin.ui.backup.BackupTarget
import dev.hermeskotlin.ui.backup.BackupViewModel
import dev.hermeskotlin.ui.backup.rememberBackupFilePicker
import dev.hermeskotlin.ui.backup.turnedBackOn
import dev.hermeskotlin.ui.bots.BotAvatar
import dev.hermeskotlin.ui.bots.BotFaces
import dev.hermeskotlin.ui.chat.agentScreenRendererAvailable
import dev.hermeskotlin.ui.connect.ConnectionChecklist
import dev.hermeskotlin.ui.gateways.ClientCertDialog
import dev.hermeskotlin.ui.gateways.RemoveGatewayDialog
import dev.hermeskotlin.ui.gateways.RenameGatewayDialog
import dev.hermeskotlin.ui.gateways.savedLabel
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.keysLabel
import dev.hermeskotlin.ui.macKeys
import dev.hermeskotlin.ui.rememberLanguageChoice
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.shell.LocalOpensOver
import dev.hermeskotlin.ui.shell.comesBack
import dev.hermeskotlin.ui.systemTraySupported
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** App preferences, the signed-in account and version info, as one page over the home screen. */
@Composable
fun SettingsScreen(
    gateway: SavedGateway,
    botFaces: BotFaces = BotFaces(),
    onBack: () -> Unit,
    onSignOut: () -> Unit,
    onOpenGateways: () -> Unit,
    primary: Boolean = true,
    onSetPrimary: (SavedGateway) -> Unit = {},
    onRenameGateway: (SavedGateway, String) -> Unit = { _, _ -> },
    onSetClientCert: (SavedGateway, String?) -> Unit = { _, _ -> },
    onRemoveGateway: (SavedGateway) -> Unit = {},
    /** The profile the chats use, where Suggested replies looks for its plugin; null: the launch profile. */
    profile: String? = null,
    onRegisterVaultClose: ((() -> Unit)?) -> Unit = {},
    /** Opens a chat by id and title (an imported one, from Gateway admin); null where Settings can't. */
    onOpenSession: ((String, String?) -> Unit)? = null,
    viewModel: SettingsViewModel = koinViewModel(),
    backup: BackupViewModel = koinViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val info by viewModel.gateway.collectAsStateWithLifecycle()
    val check by viewModel.check.collectAsStateWithLifecycle()
    val push by viewModel.pushStatus.collectAsStateWithLifecycle()
    val pushTest by viewModel.pushTest.collectAsStateWithLifecycle()
    val wallpaper by viewModel.wallpaper.collectAsStateWithLifecycle()
    var wallpaperError by remember { mutableStateOf<String?>(null) }
    val chooseWallpaper = rememberWallpaperPicker(
        onPicked = {
            wallpaperError = null
            viewModel.setWallpaper(it)
        },
        onError = { wallpaperError = it },
    )
    var checkOpen by remember { mutableStateOf(false) }
    var phoneToolsOpen by remember { mutableStateOf(false) }
    var callTargetOpen by remember { mutableStateOf(false) }
    var appIconOpen by remember { mutableStateOf(false) }
    var startInstructionOpen by remember { mutableStateOf(false) }
    var sidebarPagesOpen by remember { mutableStateOf(false) }
    // Saveable, and open again after a pick redraws the screens, so a new language shows on the page it was picked on.
    var languageOpen by rememberSaveable { mutableStateOf(LanguagePageReturn.take()) }
    var connectedDevicesOpen by remember { mutableStateOf(false) }
    // Saveable (only the flag, never the form): rotation or night-mode keeps Saved logins open with the view model's form.
    var vaultOpen by rememberSaveable { mutableStateOf(false) }
    val admin = rememberGatewayAdminPages()
    // Read again when the App icon page closes, so its row names the icon just applied.
    val appIcons = key(appIconOpen) { rememberAppIcons() }
    val language = rememberLanguageChoice()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    LaunchedEffect(gateway, profile) { viewModel.bind(gateway, profile) }
    // A backup page left open for another gateway closes: its list and its upload were that gateway's.
    LaunchedEffect(gateway.url) { backup.bind(gateway.gatewayUrl) }
    val backupStep by backup.step.collectAsStateWithLifecycle()
    val backupOpen = backupStep != BackupStep.Closed
    val canUndoRestore by backup.canUndo.collectAsStateWithLifecycle()
    val importBackup = rememberBackupFilePicker(onPicked = backup::openFile, onError = backup::openFailed)
    // Notifications anywhere asked for from a restore's summary: the same question its switch asks.
    var pushAsked by remember { mutableStateOf(false) }
    PlatformBackHandler(enabled = !checkOpen && !phoneToolsOpen && !appIconOpen && !startInstructionOpen && !callTargetOpen && !languageOpen && !connectedDevicesOpen && !sidebarPagesOpen && !vaultOpen && !backupOpen && !admin.open, onBack = onBack)
    // A page opened over Settings takes the keyboard from the search, so nothing typed there lands in a hidden query.
    val focus = LocalFocusManager.current
    val pageOver = phoneToolsOpen || appIconOpen || startInstructionOpen || callTargetOpen || languageOpen || connectedDevicesOpen || sidebarPagesOpen || vaultOpen || backupOpen || admin.open
    LaunchedEffect(pageOver) { if (pageOver) focus.clearFocus() }
    val covered = pageOver || Notify3SettingsNav.open || EntryAutomation3Nav.open || SensitiveControlNav.open || Messages4Nav.open ||
        PhoneControl4Nav.open || AntiTheftNav.open || Push4Nav.open || dev.hermeskotlin.ui.approvals3.Approvals3Nav.page != null
    // Signing out and removing a gateway ask for the fingerprint or screen lock first while Confirm Allow is on (approvals3).
    val danger = rememberApprovals3Danger()
    // Which page shows; a page asked for from outside (the Inbox, a backup restore) opens straight away.
    val nav = rememberLunaSettingsNav(LunaSettingsLinks.pending ?: LunaSettingsPage.Root)
    val asked = LunaSettingsLinks.pending
    LaunchedEffect(asked) { LunaSettingsLinks.take()?.let { page -> nav.goTo(page) } }
    LunaSettingsLook(nav.target) {
    Box(Modifier.fillMaxSize().comesBack(covered)) {
        SettingsView(
            settings, info, gateway.url, viewModel::update, onBack, { danger(onSignOut) }, onOpenGateways,
            gatewayName = gateway.savedLabel(),
            gateway = gateway,
            primary = primary,
            onSetPrimary = onSetPrimary,
            onRenameGateway = onRenameGateway,
            onSetClientCert = onSetClientCert,
            onRemoveGateway = { saved -> danger { onRemoveGateway(saved) } },
            onCheckConnection = {
                checkOpen = true
                viewModel.runConnectionCheck()
            },
            push = push,
            pushAvailable = viewModel.pushAvailable,
            pushTest = pushTest,
            onPushAnywhere = viewModel::setPushAnywhere,
            onPushTest = viewModel::sendPushTest,
            onPushUpdate = viewModel::updatePushPlugin,
            wallpaper = rememberWallpaperBitmap(wallpaper),
            hasWallpaper = wallpaper != null,
            wallpaperError = wallpaperError,
            onChooseWallpaper = chooseWallpaper,
            onRemoveWallpaper = {
                wallpaperError = null
                viewModel.removeWallpaper()
            },
            onOpenPhoneTools = { phoneToolsOpen = true },
            assistantEntryChat = { AssistantEntryChatSetting(gateway, settings, viewModel, botFaces) },
            desktopAgentCards = {
                if (agentScreenRendererAvailable()) DesktopAgentCardsSetting(settings, viewModel::update)
            },
            botFaces = botFaces,
            onChooseCallTarget = { callTargetOpen = true },
            appIcon = appIcons.current,
            onOpenAppIcon = { appIconOpen = true },
            language = appLanguage(language.picked),
            onOpenLanguage = { languageOpen = true },
            onOpenStartInstruction = { startInstructionOpen = true },
            onOpenConnectedDevices = { connectedDevicesOpen = true },
            onOpenSidebarPages = { sidebarPagesOpen = true },
            onOpenVault = { vaultOpen = true },
            gatewayAdminRows = { GatewayAdminSettingsRows(admin) },
            suggestions = suggestions,
            onInstallSuggestions = viewModel::installSuggestions,
            onCheckSuggestions = viewModel::checkSuggestions,
            backup = BackupRows(
                canUndo = canUndoRestore,
                onExport = { backup.openExport(BackupTarget.File) },
                onImport = importBackup,
                onBackUpToGateway = { backup.openExport(BackupTarget.Gateway) },
                onRestoreFromGateway = backup::openGatewayList,
                onUndo = backup::undoLast,
            ),
            nav = nav,
        )
    }
    CompositionLocalProvider(LocalOpensOver provides true) {
        if (callTargetOpen) CallTargetPicker(gateway, viewModel, botFaces, onDismiss = { callTargetOpen = false }) { target ->
            viewModel.update { it.copy(callTargets = it.callTargets + (gateway.url to target)) }
            callTargetOpen = false
        }
        if (startInstructionOpen) {
            StartInstructionScreen(
                text = settings.startInstruction,
                onChange = { text -> viewModel.update { it.copy(startInstruction = text) } },
                onBack = { startInstructionOpen = false },
            )
        }
        if (connectedDevicesOpen) {
            ConnectedDevicesScreen(settings, onUpdate = viewModel::update, onOpenPhoneTools = { phoneToolsOpen = true }, onBack = { connectedDevicesOpen = false })
        }
        if (appIconOpen) AppIconScreen(onBack = { appIconOpen = false })
        if (sidebarPagesOpen) SidebarPagesScreen(settings, viewModel::update, onBack = { sidebarPagesOpen = false })
        Notify3SettingsOverlay(settings, viewModel::update)
        EntryAutomation3SettingsOverlay(settings, viewModel::update)
        SensitiveControlSettingsOverlay(settings, viewModel::update)
        Messages4SettingsOverlay(settings, viewModel::update)
        PhoneControl4SettingsOverlay(settings, viewModel::update)
        AntiTheftSettingsOverlay(settings, viewModel::update, onOpenPhoneTools = { phoneToolsOpen = true })
        Push4SettingsOverlay(settings, viewModel::update, gateway.gatewayUrl)
        Approvals3SettingsOverlay(settings, viewModel::update, gateway, profile)
        if (languageOpen) LanguageScreen(onBack = { languageOpen = false })
        if (vaultOpen) VaultScreen(gateway, profile, onBack = { vaultOpen = false }, onRegisterClose = onRegisterVaultClose)
        GatewayAdminOverlays(admin, gateway, profile, onOpenSession)
        BackupPages(
            backup,
            gatewayName = gateway.savedLabel(),
            pushAvailable = viewModel.pushAvailable,
            // The summary stays open under each of these, so what's left on its list is still there afterwards.
            onTurnBackOn = { item ->
                when (item) {
                    TurnBackOn.PhoneTools -> phoneToolsOpen = true
                    TurnBackOn.PushAnywhere -> pushAsked = true
                    TurnBackOn.LiveUpdates -> viewModel.update { it.copy(liveUpdates = true) }
                }
            },
            turnedOn = turnedBackOn(settings),
        )
        // After the backup pages, so that opened from a restore's summary it's drawn over it, and Back returns there.
        if (phoneToolsOpen) PhoneToolsScreen(onBack = { phoneToolsOpen = false })
        PluginInstallDialog(
            visible = pushAsked,
            feature = stringResource(Res.string.settings_notifications_anywhere),
            what = stringResource(if (isDesktop) Res.string.plugin_notifications_what_desktop else Res.string.plugin_notifications_what),
            onDismiss = { pushAsked = false },
        ) {
            pushAsked = false
            viewModel.setPushAnywhere(true)
        }
    }
    ConnectionCheckSheet(
        visible = checkOpen,
        results = check.results,
        running = check.running,
        onDismiss = { checkOpen = false },
        onCheckAgain = viewModel::runConnectionCheck,
        addresses = check.addresses,
    )
    }
}

/** "Check connection": each stage on a line down the sheet, then Check again at its foot, whatever the list above it scrolls to. */
@Composable
internal fun ConnectionCheckSheet(
    visible: Boolean,
    results: Map<CheckStage, StageResult>,
    running: Boolean,
    onDismiss: () -> Unit,
    onCheckAgain: () -> Unit,
    /** What each of the gateway's addresses answered on its own, home first. */
    addresses: List<AddressAnswer> = emptyList(),
) {
    BottomSheet(visible = visible, onDismiss = onDismiss) {
        SheetHeader(stringResource(Res.string.common_check_connection), stringResource(Res.string.settings_check_sheet_detail))
        ConnectionChecklist(
            results,
            running = running,
            modifier = Modifier.weight(1f, fill = false).verticalScrollWithBar().padding(horizontal = SheetGutter, vertical = 8.dp),
            addresses = addresses,
        )
        Button(
            stringResource(if (running) Res.string.common_checking else Res.string.common_check_again),
            onClick = onCheckAgain,
            modifier = Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 12.dp, bottom = 4.dp),
            size = ButtonSize.Large,
            loading = running,
        )
    }
}

@Composable
private fun DesktopAgentCardsSetting(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val bridge = koinInject<PhoneToolsBridge>()
    val status by bridge.status.collectAsStateWithLifecycle()
    val id = PhoneTool.ShowUi.id
    val enabled = settings.phoneTools && id in settings.phoneToolsOn
    val title = stringResource(Res.string.phone_tool_show_ui)
    val detail = stringResource(Res.string.phone_tool_show_ui_detail)
    var installAsked by remember { mutableStateOf(false) }
    PluginInstallDialog(installAsked, title, detail, onDismiss = { installAsked = false }) {
        installAsked = false
        bridge.setUp()
    }
    SwitchRow(
        title = title,
        detail = when (status.state) {
            State.NotInstalled -> stringResource(Res.string.phone_status_not_installed)
            State.Outdated -> stringResource(Res.string.phone_status_too_old)
            State.Offline -> stringResource(Res.string.phone_status_offline)
            State.Working -> stringResource(Res.string.phone_status_working)
            State.Failed -> status.detail ?: stringResource(Res.string.phone_status_refused)
            else -> detail
        },
        checked = enabled,
        onCheckedChange = { on ->
            onUpdate {
                it.copy(
                    phoneTools = on || it.phoneTools,
                    phoneToolsOn = if (on) (it.phoneToolsOn + id).distinct() else it.phoneToolsOn - id,
                )
            }
        },
    )
    if (enabled && status.state == State.NotInstalled) {
        ActionRow(stringResource(Res.string.phone_set_up), Glyphs.AppWindow) { installAsked = true }
    }
    if (enabled) status.update?.let { PluginUpdateRow(it, bridge::updatePlugin) }
    Divider()
}

/** Settings' pages (LunaSettingsHost.kt), stateless so previews can draw them. */
@Composable
internal fun SettingsView(
    settings: AppSettings,
    info: GatewayInfo,
    gatewayUrl: String,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onBack: () -> Unit,
    onSignOut: () -> Unit,
    onOpenGateways: () -> Unit,
    /** What the gateway is called: its given name, else its address. */
    gatewayName: String = gatewayUrl.substringAfter("://").trimEnd('/'),
    onCheckConnection: () -> Unit = {},
    /** The gateway itself, for the card's menu. */
    gateway: SavedGateway? = null,
    primary: Boolean = true,
    onSetPrimary: (SavedGateway) -> Unit = {},
    onRenameGateway: (SavedGateway, String) -> Unit = { _, _ -> },
    onSetClientCert: (SavedGateway, String?) -> Unit = { _, _ -> },
    onRemoveGateway: (SavedGateway) -> Unit = {},
    push: PushStatus = PushStatus(),
    pushAvailable: Boolean = !isDesktop,
    pushTest: Boolean? = null,
    onPushAnywhere: (Boolean) -> Unit = {},
    onPushTest: () -> Unit = {},
    onPushUpdate: () -> Unit = {},
    /** The chat background, once decoded. */
    wallpaper: ImageBitmap? = null,
    hasWallpaper: Boolean = wallpaper != null,
    wallpaperError: String? = null,
    onChooseWallpaper: () -> Unit = {},
    onRemoveWallpaper: () -> Unit = {},
    onOpenPhoneTools: () -> Unit = {},
    desktopAgentCards: @Composable () -> Unit = {},
    /** The Digital assistant chat row, with its picker (AssistantEntrySettings.kt); phone only. */
    assistantEntryChat: @Composable () -> Unit = {},
    quickEntryAvailable: Boolean = !macKeys,
    trayAvailable: Boolean = systemTraySupported,
    botFaces: BotFaces = BotFaces(),
    onChooseCallTarget: () -> Unit = {},
    appIcon: AppIcon = AppIcon.Blue,
    onOpenAppIcon: () -> Unit = {},
    /** The language picked in Settings › Language; null for System default. */
    language: AppLanguage? = null,
    onOpenLanguage: () -> Unit = {},
    onOpenStartInstruction: () -> Unit = {},
    onOpenConnectedDevices: () -> Unit = {},
    onOpenSidebarPages: () -> Unit = {},
    onOpenVault: () -> Unit = {},
    /** Gateway admin and the diagnostics log, under Account. */
    gatewayAdminRows: @Composable () -> Unit = {},
    /** Where the Next Prompt plugin behind Suggested replies stands on the gateway. */
    suggestions: SuggestionsPlugin = SuggestionsPlugin.Checking,
    onInstallSuggestions: () -> Unit = {},
    onCheckSuggestions: () -> Unit = {},
    backup: BackupRows = BackupRows(),
    /** The page it opens on (tests and previews open one straight away). */
    startPage: LunaSettingsPage = LunaSettingsPage.Root,
    /** Which page shows; [SettingsScreen] keeps it, so the pages it draws over Settings can reach it. */
    nav: LunaSettingsNav = rememberLunaSettingsNav(startPage),
) {
    val deps = LunaSettingsDeps(
        settings = settings,
        info = info,
        gatewayUrl = gatewayUrl,
        onUpdate = onUpdate,
        onSignOut = onSignOut,
        onOpenGateways = onOpenGateways,
        gatewayName = gatewayName,
        onCheckConnection = onCheckConnection,
        gateway = gateway,
        primary = primary,
        onSetPrimary = onSetPrimary,
        onRenameGateway = onRenameGateway,
        onSetClientCert = onSetClientCert,
        onRemoveGateway = onRemoveGateway,
        push = push,
        pushAvailable = pushAvailable,
        pushTest = pushTest,
        onPushAnywhere = onPushAnywhere,
        onPushTest = onPushTest,
        onPushUpdate = onPushUpdate,
        wallpaper = wallpaper,
        hasWallpaper = hasWallpaper,
        wallpaperError = wallpaperError,
        onChooseWallpaper = onChooseWallpaper,
        onRemoveWallpaper = onRemoveWallpaper,
        onOpenPhoneTools = onOpenPhoneTools,
        desktopAgentCards = desktopAgentCards,
        assistantEntryChat = assistantEntryChat,
        quickEntryAvailable = quickEntryAvailable,
        trayAvailable = trayAvailable,
        botFaces = botFaces,
        onChooseCallTarget = onChooseCallTarget,
        appIcon = appIcon,
        onOpenAppIcon = onOpenAppIcon,
        language = language,
        onOpenLanguage = onOpenLanguage,
        onOpenStartInstruction = onOpenStartInstruction,
        onOpenConnectedDevices = onOpenConnectedDevices,
        onOpenSidebarPages = onOpenSidebarPages,
        onOpenVault = onOpenVault,
        gatewayAdminRows = gatewayAdminRows,
        suggestions = suggestions,
        onInstallSuggestions = onInstallSuggestions,
        onCheckSuggestions = onCheckSuggestions,
        backup = backup,
    )
    LunaSettingsHost(deps, nav, onBack)
}

/** What Settings › Backup's rows do, and whether there's a restore to take back. */
internal class BackupRows(
    val canUndo: Boolean = false,
    val onExport: () -> Unit = {},
    val onImport: () -> Unit = {},
    val onBackUpToGateway: () -> Unit = {},
    val onRestoreFromGateway: () -> Unit = {},
    val onUndo: () -> Unit = {},
)

/** The sidebar page each side of the Chats / Bots switch is, for its name and icon. */
internal val SidebarMode.page: SidebarPage
    get() = when (this) {
        SidebarMode.Chats -> SidebarPage.Chats
        SidebarMode.Bots -> SidebarPage.Bots
    }

/** The Phone tools row's line: off, or how many tools the agent may use. */
@Composable
internal fun phoneToolsSummary(settings: AppSettings): String {
    val count = settings.enabledPhoneTools().size
    return when {
        !settings.phoneTools -> stringResource(Res.string.settings_phone_tools_off)
        count == 0 -> stringResource(Res.string.settings_phone_tools_none_on)
        else -> pluralStringResource(Res.plurals.settings_phone_tools_count, count, count)
    }
}

/**
 * Which line Suggested replies shows: its own description, or where the Next Prompt plugin stands. Kept apart
 * from the words so a test can check the choice without Compose.
 */
internal sealed interface SuggestionsLine {
    /** The switch is off, or there is nothing to report: the line only says what the feature does. */
    data object What : SuggestionsLine
    data object Missing : SuggestionsLine
    data object Installing : SuggestionsLine
    data object NeedsRestart : SuggestionsLine

    /** [message] is why the install failed, as the gateway said it; null when it didn't. */
    data class Failed(val message: String?) : SuggestionsLine

    /** Installed, but the gateway doesn't list it yet. */
    data object NotListed : SuggestionsLine

    /** [have] is the version on the gateway; [need] the one this Luna asks for. */
    data class Outdated(val have: String?, val need: String) : SuggestionsLine
}

/** The line Suggested replies shows, from its switch and where its plugin stands on the gateway. */
internal fun suggestionsLine(on: Boolean, plugin: SuggestionsPlugin): SuggestionsLine {
    if (!on) return SuggestionsLine.What
    return when (plugin) {
        SuggestionsPlugin.Missing -> SuggestionsLine.Missing
        SuggestionsPlugin.Installing -> SuggestionsLine.Installing
        SuggestionsPlugin.NeedsRestart -> SuggestionsLine.NeedsRestart
        is SuggestionsPlugin.Failed -> SuggestionsLine.Failed(plugin.message)
        SuggestionsPlugin.NotListed -> SuggestionsLine.NotListed
        is SuggestionsPlugin.Installed -> if (plugin.outdated) {
            SuggestionsLine.Outdated(plugin.version, NextPromptApi.PLUGIN_VERSION)
        } else {
            SuggestionsLine.What
        }
        SuggestionsPlugin.Checking, SuggestionsPlugin.Unknown -> SuggestionsLine.What
    }
}

/** [line] in the app's language. */
@Composable
internal fun suggestionsDetail(on: Boolean, plugin: SuggestionsPlugin): String =
    when (val line = suggestionsLine(on, plugin)) {
        // A click on the desktop, a tap on the phone.
        SuggestionsLine.What ->
            stringResource(if (isDesktop) Res.string.settings_suggestions_what_desktop else Res.string.settings_suggestions_what)
        SuggestionsLine.Missing -> stringResource(Res.string.settings_suggestions_missing)
        SuggestionsLine.Installing -> stringResource(Res.string.settings_suggestions_installing)
        SuggestionsLine.NeedsRestart -> stringResource(Res.string.settings_suggestions_needs_restart)
        is SuggestionsLine.Failed ->
            stringResource(Res.string.settings_suggestions_failed, line.message ?: stringResource(Res.string.app_suggestions_no_reason))
        // Installed: not under "wasn't installed", which would say both.
        SuggestionsLine.NotListed -> stringResource(Res.string.app_suggestions_not_listed)
        is SuggestionsLine.Outdated -> stringResource(Res.string.settings_suggestions_outdated, line.have.orEmpty(), line.need)
    }

/** What Notifications anywhere does, or where its setup on the gateway stands. */
@Composable
internal fun pushDetail(on: Boolean, push: PushStatus): String {
    if (!on) return stringResource(if (isDesktop) Res.string.settings_notifications_anywhere_desktop_detail else Res.string.settings_notifications_anywhere_detail)
    return when (push.state) {
        PushStatus.State.On -> push.detail ?: stringResource(Res.string.settings_push_on)
        PushStatus.State.Working -> push.detail ?: stringResource(Res.string.settings_push_working)
        PushStatus.State.NotInstalled -> stringResource(Res.string.settings_push_not_installed)
        PushStatus.State.Outdated -> push.update?.let {
            stringResource(Res.string.settings_push_outdated, it.installed, it.available)
        } ?: stringResource(Res.string.settings_push_too_old)
        PushStatus.State.Failed -> stringResource(
            Res.string.settings_push_failed,
            push.detail ?: stringResource(Res.string.settings_error_unknown),
        )
        PushStatus.State.Unknown, PushStatus.State.Off -> stringResource(Res.string.settings_push_unknown)
    }
}

/**
 * The gateway in use as the head of the Account & gateways page: its world, its name, who is signed in and where it is,
 * with what can be done to the gateway itself in the menu at its end.
 */
@Composable
internal fun AccountRow(
    gatewayName: String,
    gatewayUrl: String,
    userLabel: String?,
    gateway: SavedGateway? = null,
    primary: Boolean = true,
    onSetPrimary: (SavedGateway) -> Unit = {},
    onRename: (SavedGateway, String) -> Unit = { _, _ -> },
    onSetClientCert: (SavedGateway, String?) -> Unit = { _, _ -> },
    onRemove: (SavedGateway) -> Unit = {},
) {
    var menuOpen by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<SavedGateway?>(null) }
    var certTarget by remember { mutableStateOf<SavedGateway?>(null) }
    var removeTarget by remember { mutableStateOf<SavedGateway?>(null) }
    // The menu's button brings a margin of its own: with this much less of the row's, its dots end where the page's words do.
    val end = if (gateway != null) (LunaRowInset + 11.dp - MinTouchTarget / 2).coerceAtLeast(0.dp) else LunaRowInset
    Row(
        Modifier.fillMaxWidth().padding(start = LunaRowInset, end = end, top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        World(gatewayName, size = 64.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(gatewayName, style = Theme[typography][headingType], color = Theme[colors][text], maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                if (userLabel != null) stringResource(Res.string.moon_settings_signed_in_as, userLabel) else stringResource(Res.string.settings_signed_in),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val address = gatewayUrl.substringAfter("://").trimEnd('/').takeIf { it != gatewayName.trimEnd('/') }
            // Two lines: a long host has nowhere to wrap but mid-name, and one line would cut it short.
            if (address != null) Text(address, style = Theme[typography][code], color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (gateway != null) {
            DropdownMenu(
                expanded = menuOpen,
                onExpandedChange = { menuOpen = it },
                // Under its button: this row heads the Account & gateways page, and opened above it the menu was pushed
                // against the top of the screen, over its own button and the page title (seen on an emulator).
                items = {
                    if (!primary) MenuAction(stringResource(Res.string.gateways_make_primary), Glyphs.Star, onClick = { menuOpen = false; onSetPrimary(gateway) })
                    MenuAction(stringResource(Res.string.gateways_rename), Glyphs.Pencil, onClick = { menuOpen = false; renameTarget = gateway })
                    if (!isDesktop || gateway.url.startsWith("https://")) MenuAction(stringResource(Res.string.gateways_client_cert), Glyphs.ShieldCheck, onClick = { menuOpen = false; certTarget = gateway })
                    MenuAction(stringResource(Res.string.common_remove), Glyphs.Trash2, onClick = { menuOpen = false; removeTarget = gateway })
                },
            ) {
                IconButton(Glyphs.Ellipsis, stringResource(Res.string.gateways_more_for, gatewayName), onClick = { menuOpen = true })
            }
        }
    }

    RenameGatewayDialog(renameTarget, onDismiss = { renameTarget = null }, onRename = onRename)
    RemoveGatewayDialog(removeTarget, onDismiss = { removeTarget = null }, onRemove = onRemove)
    ClientCertDialog(certTarget, onDismiss = { certTarget = null }, onSet = { g, alias -> certTarget = null; onSetClientCert(g, alias) })
}

/** Where each [Section] of a page starts in its scroll, for the desktop's list of sections beside the page. */
internal val LocalSectionAnchors = staticCompositionLocalOf<SnapshotStateMap<String, Int>?> { null }

/** Under this, a section's anchor is only its place in the list: it hasn't been laid out yet. */
private const val UNPLACED_SECTION = Int.MIN_VALUE / 2

/**
 * The settings search: what's typed in it, which each row checks its title and detail against. Empty, all rows
 * show.
 */
internal val LocalSettingsQuery = compositionLocalOf { "" }

/** Whether each [Section] has anything showing for the search, so the page can say when nothing matched. */
private val LocalSectionsShown = staticCompositionLocalOf<SnapshotStateMap<String, Boolean>?> { null }

/**
 * True when a row saying [texts] (its title first) is one to draw. Drawn unseen for the search, it only tells the
 * search's index (LunaSettingsSearch.kt) and draws nothing. A row a search result asked for gets a mark that scrolls
 * to it and lights it.
 */
@Composable
internal fun settingShown(vararg texts: String?): Boolean {
    if (lunaSettingRecorded(texts)) return false
    val shown = settingMatches(LocalSettingsQuery.current, *texts)
    if (shown) LunaSettingTargetMark(texts.firstOrNull())
    return shown
}

/** The same for the shared rows, which light themselves up ([lunaSettingTarget]) rather than take a mark. */
@Composable
internal fun settingRowShown(vararg texts: String?): Boolean {
    if (lunaSettingRecorded(texts)) return false
    return settingMatches(LocalSettingsQuery.current, *texts)
}

/** True when [query] is empty, or one of [texts] has it in, whatever the case and the apostrophe. */
internal fun settingMatches(query: String, vararg texts: String?): Boolean {
    // The catalogue writes ’ where a search box gets ', so both count as the same apostrophe.
    val words = query.trim().replace('’', '\'')
    return words.isEmpty() || texts.any { it?.replace('’', '\'')?.contains(words, ignoreCase = true) == true }
}

/** A named group of a page's rows on one pane, which the settings search can narrow or leave out. */
@Composable
internal fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    if (LocalLunaSettingsRecorder.current != null) {
        Column(content = content)
        return
    }
    if (LocalLunaSettingsLook.current) {
        LunaGroup(title, content = content)
        return
    }
    val anchors = LocalSectionAnchors.current
    val query = LocalSettingsQuery.current.trim()
    val searching = query.isNotEmpty()
    // Searching, a section whose name matches shows whole; any other shows only its rows that match, and none of
    // itself when none do. Its rows are still laid out then, unseen, so it knows when one comes to match.
    val whole = !searching || settingMatches(query, title)
    var empty by remember { mutableStateOf(false) }
    val hidden = searching && empty
    val shown = LocalSectionsShown.current
    SideEffect { shown?.set(title, !hidden) }
    // Listed in the page's order from its first frame; where each starts is known once it's laid out.
    if (anchors != null && title !in anchors) anchors[title] = UNPLACED_SECTION - 100 + anchors.size
    Column(
        (if (anchors != null) Modifier.onGloballyPositioned { anchors[title] = it.positionInParent().y.roundToInt() } else Modifier)
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                if (hidden) layout(placeable.width, 0) {} else layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
            // Searching, the page sets no gap between sections, as hidden ones would leave theirs.
            .padding(bottom = if (searching) 28.dp else 0.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LunaGroupLabel(title)
        Surface(Modifier.fillMaxWidth()) {
            CompositionLocalProvider(LocalSettingsQuery provides if (whole) "" else query) {
                Column(Modifier.onSizeChanged { empty = it.height == 0 }, content = content)
            }
        }
    }
}

@Composable
internal fun Divider() {
    // Searching, the rows that are left stand alone; a rule would mark where hidden ones were.
    if (LocalSettingsQuery.current.isNotBlank() || LocalLunaSettingsRecorder.current != null) return
    Box(Modifier.lunaDivider().padding(horizontal = LunaRowInset).fillMaxWidth().height(1.dp).background(Theme[colors][stroke]))
}

/** The whole row opens the picker; a bot keeps its face, either session choice uses the phone. */
@Composable
internal fun CallTargetRow(target: CallTarget, faces: BotFaces, onClick: () -> Unit) {
    val bot = target.profile?.let { name -> faces.bots.firstOrNull { it.name == name } ?: Bot(name = name, displayName = target.label) }
    val title = stringResource(Res.string.settings_call_target)
    // A new session's stored label is English: it's said in the app's language (upstream #418).
    val label = if (target.profile == null && target.sessionId == null) stringResource(Res.string.call_target_new_session) else bot?.label ?: target.label
    val detail = stringResource(Res.string.settings_call_target_detail)
    if (!settingRowShown(title, label, detail)) return
    if (LocalLunaSettingsLook.current) {
        LunaValueRow(title, detail, label, onClick, Modifier.lunaSettingTarget(title))
        return
    }
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = LunaRowInset, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (bot != null) BotAvatar(bot, faces.picture(bot), size = 32.dp)
        else LunaIconTile(Glyphs.Phone)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = lunaRowWords, color = Theme[colors][text], maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(label, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
        UnstyledIcon(Glyphs.ChevronDown, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(13.dp))
    }
}

/** A label with its control underneath, for controls too wide to sit at the end of a row. */
@Composable
internal fun Field(title: String, detail: String? = null, value: String? = null, control: @Composable () -> Unit) {
    if (!settingRowShown(title, detail, value)) return
    val luna = LocalLunaSettingsLook.current
    Column(Modifier.fillMaxWidth().lunaSettingTarget(title).padding(horizontal = LunaRowInset, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (luna) {
                // A slider's value sits at the end of its title.
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    LunaRowTitle(title, Theme[colors][text], Modifier.weight(1f))
                    if (value != null) Text(value, style = Theme[typography][bodySmall].copy(fontFeatureSettings = "tnum"), color = Theme[colors][textSecondary])
                }
                if (detail != null) LunaCaption(detail)
            } else {
                Text(title, style = lunaRowWords, color = Theme[colors][text])
                if (detail != null) Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            }
        }
        control()
    }
}

/** A setting that's on or off: the whole row toggles. An [icon] stands before the title, but in Settings, where a switch has none. */
@Composable
internal fun SwitchRow(title: String, detail: String?, checked: Boolean, onCheckedChange: (Boolean) -> Unit, icon: ImageVector? = null, enabled: Boolean = true, titleColor: Color? = null) {
    if (!settingRowShown(title, detail)) return
    val luna = LocalLunaSettingsLook.current
    Row(
        Modifier
            .fillMaxWidth()
            .lunaSettingTarget(title)
            .heightIn(min = PageRowHeight)
            .handCursor(enabled)
            .alpha(if (enabled) 1f else 0.45f)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = LunaRowInset, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // A switch has no icon in Settings, so every row's words start at one edge.
        if (icon != null && !luna) IconTile(icon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            if (luna) {
                LunaRowTitle(title, titleColor ?: Theme[colors][text])
                if (detail != null) LunaCaption(detail)
            } else {
                Text(title, style = lunaRowWords, color = titleColor ?: Theme[colors][text])
                if (detail != null) Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            }
        }
        Switch(checked)
    }
}

/** The mark a row starts with, the same on every page ([LunaIconTile]). */
@Composable
internal fun IconTile(icon: ImageVector) = LunaIconTile(icon)

/**
 * The text sizes as stops on a thin line between a small A and a large one, a full moon standing at the one in use. Tap
 * or drag to a stop; screen readers adjust it like any slider.
 */
@Composable
internal fun TextSizeSlider(selected: TextSize, onSelect: (TextSize) -> Unit, modifier: Modifier = Modifier) {
    val sizes = TextSize.entries
    val index = sizes.indexOf(selected)
    val last = sizes.lastIndex
    val onPick by rememberUpdatedState(onSelect)
    val current by rememberUpdatedState(index)
    // Only a new stop is saved: a drag reports every move.
    val pick = { to: Int -> if (to != current) onPick(sizes[to]) }
    // The "A"s keep one size whatever text size is picked, so the track never moves under the finger.
    val fontScale = LocalDensity.current.fontScale
    val textSizeA11y = stringResource(Res.string.settings_text_size)
    val sizeName = textSizeLabel(selected)
    // Right to left, the small "A" is on the right: the finger and the arrow keys go by what's on screen.
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val smallerKey = if (rtl) Key.DirectionRight else Key.DirectionLeft
    val largerKey = if (rtl) Key.DirectionLeft else Key.DirectionRight
    // A keyboard reaches it with Tab and steps it with the arrows, Home and End, as a desktop's sliders go.
    var keyFocused by remember { mutableStateOf(false) }
    val keys = if (!isDesktop) Modifier else Modifier
        .onFocusChanged { keyFocused = it.isFocused }
        .focusable()
        .onKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
            val to = when (event.key) {
                smallerKey, Key.DirectionDown -> current - 1
                largerKey, Key.DirectionUp -> current + 1
                Key.MoveHome -> 0
                Key.MoveEnd -> last
                else -> return@onKeyEvent false
            }
            pick(to.coerceIn(0, last))
            true
        }
    val ahead = Theme[colors][strokeStrong]
    val passed = Theme[colors][accentText]
    val ring = Theme[colors][accent]
    val letter = Theme[typography][headingType]
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("A", style = letter.copy(fontSize = (17 / fontScale).sp), color = Theme[colors][textSecondary], modifier = Modifier.clearAndSetSemantics { })
        Box(
            Modifier
                .weight(1f)
                .height(MinTouchTarget)
                .handCursor()
                .then(keys)
                .semantics {
                    contentDescription = textSizeA11y
                    stateDescription = sizeName
                    progressBarRangeInfo = ProgressBarRangeInfo(index.toFloat(), 0f..last.toFloat(), steps = last - 1)
                    setProgress { target ->
                        pick(target.roundToInt().coerceIn(0, last))
                        true
                    }
                }
                .pointerInput(last, rtl) {
                    val inset = (SLIDER_THUMB / 2).toPx()
                    detectTapGestures { pick(sliderStopAt(it.x, size.width.toFloat(), inset, last, rtl)) }
                }
                .pointerInput(last, rtl) {
                    val inset = (SLIDER_THUMB / 2).toPx()
                    detectHorizontalDragGestures { change, _ -> pick(sliderStopAt(change.position.x, size.width.toFloat(), inset, last, rtl)) }
                }
                .drawBehind {
                    val inset = (SLIDER_THUMB / 2).toPx()
                    val line = 2.dp.toPx()
                    // Where the moon's centre stands at each stop, from the small A to the large one.
                    val stops = List(sizes.size) { i ->
                        val along = inset + (size.width - inset * 2) * i / last
                        Offset(if (rtl) size.width - along else along, size.height / 2)
                    }
                    drawLine(ahead, stops.first(), stops.last(), line, StrokeCap.Round)
                    drawLine(passed, stops.first(), stops[index], line, StrokeCap.Round)
                    stops.forEachIndexed { i, stop -> drawCircle(if (i <= index) passed else ahead, radius = 3.dp.toPx(), center = stop) }
                    // The keyboard's focus shows as a ring in the page's light, as a button's does.
                    if (keyFocused) drawCircle(ring, radius = inset + 3.dp.toPx(), center = stops[index], style = Stroke(line))
                },
        ) {
            RealMoon(SLIDER_THUMB, Modifier.align(BiasAlignment(2f * index / last - 1f, 0f)), phase = MoonPhase.Full)
        }
        Text("A", style = letter.copy(fontSize = (28 / fontScale).sp, lineHeight = 32.sp), color = Theme[colors][textSecondary], modifier = Modifier.clearAndSetSemantics { })
    }
}

/** The moon that stands at the text size in use. */
private val SLIDER_THUMB = 24.dp

/**
 * Which stop of a slider, 0 to [last], a finger at [x] is nearest. The stops run between [inset] in from either end of
 * its [width], where the thumb's centre can reach, and from the right when it reads right to left ([rtl]).
 */
internal fun sliderStopAt(x: Float, width: Float, inset: Float, last: Int, rtl: Boolean): Int {
    val along = (if (rtl) width - x else x) - inset
    // Before its first layout, or squeezed to nothing, it has no track to share out.
    val track = (width - inset * 2).coerceAtLeast(1f)
    return (along / track * last).roundToInt().coerceIn(0, last)
}

/** The theme modes as the Theme control names them. */
@Composable
internal fun themeModeLabel(mode: ThemeMode): String = stringResource(
    when (mode) {
        ThemeMode.System -> Res.string.settings_theme_system
        ThemeMode.Light -> Res.string.settings_theme_light
        ThemeMode.Dark -> Res.string.settings_theme_dark
    },
)

/** How faintly the chat background shows, as the Background strength control names it. */
@Composable
internal fun wallpaperStrengthLabel(strength: WallpaperStrength): String = stringResource(
    when (strength) {
        WallpaperStrength.Faint -> Res.string.wallpaper_faint
        WallpaperStrength.Medium -> Res.string.wallpaper_medium
        WallpaperStrength.Strong -> Res.string.wallpaper_strong
    },
)

/** The text sizes as the slider names them. */
@Composable
internal fun textSizeLabel(size: TextSize): String = stringResource(
    when (size) {
        TextSize.Small -> Res.string.text_size_small
        TextSize.Default -> Res.string.text_size_default
        TextSize.Large -> Res.string.text_size_large
        TextSize.Largest -> Res.string.text_size_largest
    },
)

/**
 * What the phone's speech recognizer listens for, picked from a menu under the row: System default (the phone's
 * own language) first, then [DictationLanguages] by their own names, so anyone finds theirs whatever the app is in.
 */
@Composable
internal fun DictationLanguageRow(selected: DictationLanguage?, onSelect: (DictationLanguage?) -> Unit) {
    val title = stringResource(Res.string.settings_dictation_language)
    val system = stringResource(Res.string.settings_language_system)
    val detail = selected?.endonym ?: system
    if (!settingRowShown(title, detail)) return
    var open by remember { mutableStateOf(false) }
    val luna = LocalLunaSettingsLook.current
    DropdownMenu(
        expanded = open,
        onExpandedChange = { open = it },
        maxHeight = 420.dp,
        items = {
            MenuChoice(system, Glyphs.Smartphone, selected = selected == null, onClick = { onSelect(null) })
            for (language in DictationLanguages) {
                MenuChoice(language.endonym, Glyphs.Languages, selected = language == selected, onClick = { onSelect(language) })
            }
        },
    ) {
        if (luna) {
            LunaValueRow(title, null, detail, onClick = { open = true }, Modifier.lunaSettingTarget(title))
            return@DropdownMenu
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { open = true }.padding(horizontal = 14.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconTile(Glyphs.Languages)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title, style = Theme[typography][body], color = Theme[colors][text])
                Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            }
            UnstyledIcon(Glyphs.ChevronDown, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(16.dp))
        }
    }
}

/** Who writes down dictation, as the Dictate with control names it. */
@Composable
internal fun dictationEngineLabel(engine: DictationEngine): String = stringResource(
    when (engine) {
        DictationEngine.Device -> Res.string.dictation_device
        DictationEngine.Gateway -> Res.string.dictation_gateway
    },
)

/** What a message sent mid-reply does, as the Send control names it. */
@Composable
internal fun runningSendLabel(mode: RunningSend): String = stringResource(
    when (mode) {
        RunningSend.Steer -> Res.string.running_send_steer_label
        RunningSend.Queue -> Res.string.running_send_queue_label
        RunningSend.StopAndSend -> Res.string.running_send_stop_and_send_label
        RunningSend.Redirect -> Res.string.composer3_redirect_label
    },
)

/** The same, as the sentence under the control quotes it. */
@Composable
internal fun runningSendSummary(mode: RunningSend): String = stringResource(
    when (mode) {
        RunningSend.Steer -> Res.string.running_send_steer
        RunningSend.Queue -> Res.string.running_send_queue
        RunningSend.StopAndSend -> Res.string.running_send_stop_and_send
        RunningSend.Redirect -> Res.string.composer3_redirect
    },
)

/** A setting that only shows a [value]; [alert], when set, says under it what needs doing. */
@Composable
internal fun InfoRow(title: String, value: String, alert: String? = null) {
    if (!settingRowShown(title, value)) return
    Column(Modifier.fillMaxWidth().lunaSettingTarget(title).padding(horizontal = LunaRowInset, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        LunaRowTitle(title, Theme[colors][text])
        // A desktop's mouse can select and copy it (a version, an address), as a desktop's About panel allows.
        CopyableOnDesktop { Text(value, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis) }
        if (alert != null) CopyableOnDesktop { Text(alert, style = Theme[typography][bodySmall], color = Theme[colors][eclipse]) }
    }
}

/** A row that does something at once: its mark and what it does. */
@Composable
internal fun ActionRow(title: String, icon: ImageVector, onClick: () -> Unit) {
    if (!settingRowShown(title)) return
    Row(
        Modifier.fillMaxWidth().heightIn(min = PageRowHeight).lunaSettingTarget(title).handCursor().clickable(role = Role.Button, onClick = onClick).padding(horizontal = LunaRowInset, vertical = if (isDesktop) 6.dp else 8.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon)
        LunaRowTitle(title, Theme[colors][text])
    }
}

// What the feature does, then (where the desktop grants the shortcut) where that stands.
@Composable
internal fun quickEntryDetail(): String {
    val status = QuickEntryHotkey.status ?: return stringResource(Res.string.settings_quick_entry_detail, keysLabel("Ctrl+Shift+Space"))
    return stringResource(Res.string.settings_quick_entry_detail_portal) + " " + when (status.state) {
        QuickEntryHotkey.State.Off -> stringResource(Res.string.settings_quick_entry_off)
        QuickEntryHotkey.State.Binding -> stringResource(Res.string.settings_quick_entry_binding)
        QuickEntryHotkey.State.Bound -> stringResource(Res.string.settings_quick_entry_bound,
            status.trigger ?: stringResource(Res.string.settings_quick_entry_desktop_choice))
        QuickEntryHotkey.State.Unassigned -> stringResource(Res.string.settings_quick_entry_unassigned)
        QuickEntryHotkey.State.Declined -> stringResource(Res.string.settings_quick_entry_declined)
        QuickEntryHotkey.State.Unavailable -> stringResource(Res.string.settings_quick_entry_unavailable)
    }
}
