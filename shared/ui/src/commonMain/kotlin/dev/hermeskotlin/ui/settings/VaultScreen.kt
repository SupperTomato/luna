package dev.hermeskotlin.ui.settings

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.vault.LoginIdentifier
import dev.hermeskotlin.core.vault.VaultApi
import dev.hermeskotlin.core.vault.VaultLogin
import dev.hermeskotlin.core.vault.VaultSource
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SegmentedControl
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.Switch
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.halo
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.KeyRound
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.admin.AdminAsk
import dev.hermeskotlin.ui.admin.AdminConfirmDialog
import dev.hermeskotlin.ui.admin.AdminField
import dev.hermeskotlin.ui.admin.AdminForm
import dev.hermeskotlin.ui.admin.AdminFormDialog
import dev.hermeskotlin.ui.admin.LunaHermesActions
import dev.hermeskotlin.ui.admin.LunaHermesLook
import dev.hermeskotlin.ui.admin.rememberAdminConfirm
import dev.hermeskotlin.ui.admin.rememberAdminForm
import dev.hermeskotlin.ui.backup.FootKey
import dev.hermeskotlin.ui.backup.FootedPage
import dev.hermeskotlin.ui.backup.PageProblem
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.gateways.savedLabel
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.text
import dev.hermeskotlin.ui.shell.opensOver
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Settings › Saved logins: the logins Hermes signs in with, in the vault of [profile] (null: the gateway's launch
 * profile) on [gateway]. Back closes the Add login form first, which forgets what was typed in it.
 */
@Composable
fun VaultScreen(
    gateway: SavedGateway,
    profile: String?,
    onBack: () -> Unit,
    onRegisterClose: ((() -> Unit)?) -> Unit = {},
    viewModel: VaultViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(gateway, profile) { viewModel.bind(gateway, profile) }
    DisposableEffect(viewModel) {
        onRegisterClose(viewModel::closeForm)
        onDispose { onRegisterClose(null) }
    }
    val back = { if (state.adding) viewModel.closeForm() else onBack() }
    PlatformBackHandler(enabled = true, onBack = back)
    VaultView(
        state = state,
        form = viewModel.form,
        // Whose vault this is: logins belong to one gateway and profile.
        scope = listOfNotNull(gateway.savedLabel(), profile).joinToString(", "),
        onBack = back,
        onRetry = viewModel::refresh,
        onAdd = viewModel::openForm,
        onIdentifierType = viewModel::setIdentifierType,
        onSave = viewModel::save,
        onRemove = viewModel::remove,
        onSetSource = viewModel::setSource,
        onUnlock = viewModel::unlock,
        onLock = viewModel::lock,
        onEditLogin = viewModel::updateLogin,
    )
}

/** The page itself, stateless but for what's open in it and what's being asked, so previews can draw it. */
@Composable
internal fun VaultView(
    state: VaultUiState,
    form: VaultForm,
    scope: String?,
    onBack: () -> Unit,
    onRetry: () -> Unit = {},
    onAdd: () -> Unit = {},
    onIdentifierType: (LoginIdentifier) -> Unit = {},
    onSave: () -> Unit = {},
    onRemove: (VaultLogin) -> Unit = {},
    onSetSource: (String, Boolean) -> Unit = { _, _ -> },
    onUnlock: (String, String) -> Unit = { _, _ -> },
    onLock: (String?) -> Unit = {},
    onEditLogin: (VaultLogin, String, String, String) -> Unit = { _, _, _, _ -> },
) {
    var confirm by remember { mutableStateOf<VaultLogin?>(null) }
    val forms = rememberAdminForm()
    val asks = rememberAdminConfirm()
    val editWords = VaultEditWords.current()
    val sourceActions = VaultSourceActions(
        onToggle = { source, on -> asks.ask(editWords.toggleAsk(source, on) { onSetSource(source.name, on) }) },
        onUnlock = { source -> forms.open(editWords.unlockForm(source) { pw -> onUnlock(source.name, pw) }) },
        onLock = { source -> onLock(source.name) },
    )
    // The shared rows look as they do on the Settings page this opens from.
    LunaHermesLook {
        Box(
            Modifier
                .fillMaxSize()
                .background(Theme[colors][background])
                .halo()
                .opensOver()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
                LunaPageHead(
                    stringResource(if (state.adding) Res.string.vault_add else Res.string.settings_vault),
                    onBack = onBack,
                    subtitle = scope?.takeIf { it.isNotBlank() },
                    large = false,
                ) {
                    // A list read again while it shows, after a reconnect or a save.
                    if (state.loading && state.logins != null && !state.adding) VaultBusy()
                }
                val logins = state.logins
                when {
                    state.adding -> LoginForm(state, form, onIdentifierType, onSave)
                    logins != null -> {
                        // Over the list, not in it: what was refused shows however far down its login is.
                        state.message?.let { PageProblem(it.text(), Modifier.padding(start = PageCardSide, end = PageCardSide, bottom = 12.dp)) }
                        VaultList(
                            state,
                            logins,
                            onAdd = onAdd,
                            onAskRemove = { confirm = it },
                            onEdit = { login -> forms.open(editWords.editForm(login) { label, id, pw -> onEditLogin(login, label, id, pw) }) },
                            sourceActions = sourceActions,
                        )
                    }
                    state.error != null -> EmptyState(Glyphs.CloudOff, stringResource(Res.string.vault_load_failed), state.error, error = true) {
                        Button(stringResource(Res.string.vault_try_again), onClick = onRetry, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw, loading = state.loading)
                    }
                    else -> ListSkeleton()
                }
            }
        }
    }
    RemoveLoginDialog(confirm, onDismiss = { confirm = null }, onRemove = onRemove)
    AdminFormDialog(forms.form, forms::dismiss)
    AdminConfirmDialog(asks)
}

/** What a password manager's row can ask for. */
internal class VaultSourceActions(
    val onToggle: (VaultSource, Boolean) -> Unit,
    val onUnlock: (VaultSource) -> Unit,
    val onLock: (VaultSource) -> Unit,
)

/** The words the vault's forms and questions need, read in composition so they can be built in a click. */
private class VaultEditWords(
    val editTitle: String, val label: String, val account: String, val password: String, val passwordKeep: String, val save: String,
    val unlockDetail: String, val masterPassword: String, val unlock: String,
    val enableDetail: String, val disableDetail: String, val turnOn: String, val turnOff: String,
    val unlockTitle: String, val sourceTitle: String,
) {
    fun editForm(login: VaultLogin, onSave: (String, String, String) -> Unit) = AdminForm(
        title = editTitle,
        message = null,
        fields = listOf(
            AdminField("label", label, initial = login.label),
            AdminField("identifier", account, initial = login.identifier.orEmpty(), required = false),
            AdminField("password", password, password = true, required = false, supporting = passwordKeep),
        ),
        confirm = save,
    ) { v -> onSave(v["label"].orEmpty(), v["identifier"].orEmpty(), v["password"].orEmpty()) }

    fun unlockForm(source: VaultSource, onUnlock: (String) -> Unit) = AdminForm(
        title = unlockTitle.replace("%1\$s", source.displayName),
        message = unlockDetail,
        fields = listOf(AdminField("password", masterPassword, password = true)),
        confirm = unlock,
    ) { v -> onUnlock(v["password"].orEmpty()) }

    fun toggleAsk(source: VaultSource, on: Boolean, run: () -> Unit) = AdminAsk(
        title = sourceTitle.replace("%1\$s", source.displayName),
        message = (if (on) enableDetail else disableDetail).replace("%1\$s", source.displayName),
        confirm = if (on) turnOn else turnOff,
        destructive = !on,
        run = run,
    )

    companion object {
        @Composable
        fun current() = VaultEditWords(
            editTitle = stringResource(Res.string.gwadmin_vault_edit),
            label = stringResource(Res.string.gwadmin_field_name),
            account = stringResource(Res.string.gwadmin_vault_account),
            password = stringResource(Res.string.gwadmin_vault_new_password),
            passwordKeep = stringResource(Res.string.gwadmin_memory_secret_keep),
            save = stringResource(Res.string.app_save),
            unlockDetail = stringResource(Res.string.gwadmin_vault_unlock_detail),
            masterPassword = stringResource(Res.string.gwadmin_vault_master_password),
            unlock = stringResource(Res.string.gwadmin_vault_unlock),
            enableDetail = stringResource(Res.string.gwadmin_vault_source_on_detail),
            disableDetail = stringResource(Res.string.gwadmin_vault_source_off_detail),
            turnOn = stringResource(Res.string.common_turn_on),
            turnOff = stringResource(Res.string.gwadmin_turn_off),
            unlockTitle = stringResource(Res.string.gwadmin_vault_unlock_named),
            sourceTitle = stringResource(Res.string.gwadmin_vault_source_use),
        )
    }
}

/** The vault as it was read: what it is, its logins, and the password managers that can add theirs. */
@Composable
private fun VaultList(
    state: VaultUiState,
    logins: List<VaultLogin>,
    onAdd: () -> Unit,
    onAskRemove: (VaultLogin) -> Unit,
    onEdit: (VaultLogin) -> Unit,
    sourceActions: VaultSourceActions,
) {
    val managers = state.sources.orEmpty().filterNot { it.local }
    if (logins.isEmpty() && managers.isEmpty()) {
        EmptyState(Glyphs.KeyRound, stringResource(Res.string.moon_settings_vault_none), stringResource(Res.string.moon_settings_vault_none_detail)) {
            Button(stringResource(Res.string.vault_add), onClick = onAdd, leadingIcon = Glyphs.Plus)
        }
        return
    }
    FootedPage(problem = null, keys = { FootKey(stringResource(Res.string.vault_add), onClick = onAdd, icon = Glyphs.Plus) }) {
        LunaPageNote(stringResource(Res.string.vault_intro))
        if (logins.isEmpty()) LunaPageNote(stringResource(Res.string.vault_empty)) else Ledger(state, logins, onAskRemove, onEdit)
        if (managers.isNotEmpty()) Managers(managers, state.sourceBusy, sourceActions)
    }
}

/** The logins by name, one under another on the page itself. A long list has its letters over them, to find a name by. */
@Composable
private fun Ledger(state: VaultUiState, logins: List<VaultLogin>, onAskRemove: (VaultLogin) -> Unit, onEdit: (VaultLogin) -> Unit) {
    val letters = remember(logins) { if (logins.size < LETTERS_FROM) emptyList() else logins.map { loginMonogram(it.label) } }
    Column(Modifier.fillMaxWidth()) {
        logins.forEachIndexed { index, login ->
            val letter = letters.getOrNull(index)
            if (letter != null && letter != letters.getOrNull(index - 1)) {
                Box(Modifier.padding(top = if (index == 0) 0.dp else 16.dp, bottom = 2.dp)) { LunaGroupLabel(letter) }
            }
            key(login.id) {
                LoginEntry(login, busy = login.id in state.removing || state.sourceBusy == login.id, onEdit = { onEdit(login) }, onRemove = { onAskRemove(login) })
            }
        }
    }
}

/**
 * One login: the world of its name, then its account and its site in a quiet line. A tap opens it where it stands, with
 * all of that whole and what can be done to it; a password manager's says where that is done.
 */
@Composable
private fun LoginEntry(login: VaultLogin, busy: Boolean, onEdit: () -> Unit, onRemove: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    // Its line breaks taken out: they'd use up the lines a long name wraps onto, and hide what comes after.
    val name = login.label.onOneLine()
    val facts = listOfNotNull(
        login.identifier?.onOneLine()?.takeIf { it.isNotBlank() },
        // The site only when the name isn't already it: a login saved from a page is named by its host.
        login.origin?.let(VaultApi::site)?.takeIf { it != login.label && it != name },
        if (login.hasOtp) stringResource(if (open) Res.string.moon_settings_vault_codes else Res.string.vault_badge_two_factor) else null,
        if (open && !login.removable) stringResource(Res.string.vault_from_source, sourceName(login.backend)) else null,
    )
    val lines = if (open || facts.isEmpty()) facts else listOf(facts.joinToString(", "))
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (open) Modifier.padding(vertical = 4.dp).glass(RoundedCornerShape(Theme[radii][radiusLarge])) else Modifier)
            .then(if (lunaMotionAllowed()) Modifier.animateContentSize() else Modifier),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 66.dp)
                .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                .handCursor()
                .clickable(interactionSource = null, indication = rememberLunaPress(), role = Role.Button) { open = !open }
                .semantics { if (open) collapse { open = false; true } else expand { open = true; true } }
                .padding(horizontal = LunaRowInset, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(WORLD_GAP),
            // Opened, the words grow downward and the world stays by the name.
            verticalAlignment = if (lines.size > 1) Alignment.Top else Alignment.CenterVertically,
        ) {
            World(name, size = WORLD)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(name, style = lunaRowWords, color = Theme[colors][textColor], maxLines = if (open) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                for (line in lines) {
                    Text(
                        line,
                        style = Theme[typography][bodySmall],
                        color = Theme[colors][textTertiary],
                        maxLines = if (open) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (busy) VaultBusy()
        }
        if (open && login.removable) {
            UnderWords {
                VaultKey(stringResource(Res.string.common_change), onEdit, enabled = !busy, spoken = stringResource(Res.string.gwadmin_vault_edit_named, name))
                LunaDangerWords(stringResource(Res.string.common_remove), onRemove, enabled = !busy, accessibleLabel = stringResource(Res.string.vault_remove, name))
            }
        }
    }
}

/** [this] with its line breaks taken out. */
private fun String.onOneLine(): String = lines().joinToString(" ")

/** What can be done to the row over it, starting where its words do. */
@Composable
private fun UnderWords(keys: @Composable () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(start = LunaRowInset + WORLD + WORLD_GAP, end = LunaRowInset, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) { keys() }
}

/** A quiet key under a row, saying [spoken] to a screen reader where what the row is about isn't on it. */
@Composable
private fun VaultKey(words: String, onClick: () -> Unit, enabled: Boolean, spoken: String? = null) {
    Button(
        words,
        onClick = onClick,
        modifier = Modifier.heightIn(min = MinTouchTarget),
        variant = ButtonVariant.Secondary,
        size = if (LocalDesktopLayout.current) ButtonSize.Small else ButtonSize.Medium,
        enabled = enabled,
        accessibleLabel = spoken,
    )
}

/** The first letter or digit of a login's name, as a capital, which a long list is divided by; null when it has neither. */
internal fun loginMonogram(label: String): String? = label.firstOrNull { it.isLetterOrDigit() }?.uppercase()

/** A spinner at a row's end while what it stands for is being changed. */
@Composable
private fun VaultBusy() {
    Box(Modifier.size(MinTouchTarget), contentAlignment = Alignment.Center) { Spinner(Modifier.size(18.dp)) }
}

/** A password manager's name as its own app calls it; one Luna doesn't know keeps the gateway's. */
@Composable
private fun sourceName(backend: String): String = when (backend) {
    "onepassword" -> "1Password"
    "bitwarden" -> "Bitwarden"
    "browser" -> stringResource(Res.string.vault_source_browser)
    else -> backend
}

/** Whether the agent can use a password manager's logins, as its row says it. */
internal enum class VaultStanding { Missing, Off, Locked, Unlocked }

internal fun VaultSource.standing(): VaultStanding = when {
    !installed -> VaultStanding.Missing
    !enabled -> VaultStanding.Off
    unlocked || !needsUnlock -> VaultStanding.Unlocked
    else -> VaultStanding.Locked
}

/** The moon a manager's world wears: lit once its logins can be used, copper while it waits to be unlocked, dark while it's off. */
private fun VaultStanding.mark(): WorldMark? = when (this) {
    VaultStanding.Missing -> null
    VaultStanding.Off -> WorldMark(0f, PhaseTone.Quiet)
    VaultStanding.Locked -> WorldMark(1f, PhaseTone.NeedsYou)
    VaultStanding.Unlocked -> WorldMark(1f, PhaseTone.Lit)
}

/** The password managers on the gateway's machine, and what they are for. */
@Composable
private fun Managers(managers: List<VaultSource>, busy: String?, actions: VaultSourceActions) {
    LunaStack(Modifier.padding(top = 12.dp), spacing = 10.dp) {
        LunaGroup(stringResource(Res.string.gwadmin_vault_sources)) {
            for (manager in managers) {
                Divider()
                ManagerRow(manager, busy, actions)
            }
        }
        LunaPageNote(stringResource(Res.string.gwadmin_vault_sources_intro))
    }
}

/** One password manager: where it stands, its switch, and under them the key that unlocks or locks it. */
@Composable
private fun ManagerRow(source: VaultSource, busy: String?, actions: VaultSourceActions) {
    val standing = source.standing()
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 66.dp)
                .then(
                    if (source.installed) {
                        Modifier
                            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                            .handCursor(busy == null)
                            .toggleable(
                                value = source.enabled,
                                interactionSource = null,
                                indication = rememberLunaPress(),
                                enabled = busy == null,
                                role = Role.Switch,
                                onValueChange = { on -> actions.onToggle(source, on) },
                            )
                    } else {
                        Modifier.semantics(mergeDescendants = true) {}
                    },
                )
                .padding(horizontal = LunaRowInset, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(WORLD_GAP),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            World(source.displayName, size = WORLD, mark = standing.mark())
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(source.displayName, style = lunaRowWords, color = Theme[colors][textColor])
                Text(
                    stringResource(
                        when (standing) {
                            VaultStanding.Missing -> Res.string.gwadmin_vault_not_installed
                            VaultStanding.Off -> Res.string.gwadmin_vault_off
                            VaultStanding.Unlocked -> Res.string.gwadmin_vault_unlocked
                            VaultStanding.Locked -> Res.string.gwadmin_vault_locked
                        },
                    ),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][if (standing == VaultStanding.Locked) eclipse else textTertiary],
                )
            }
            if (busy == source.name) VaultBusy()
            if (source.installed) Switch(source.enabled)
        }
        when {
            // Unlocking is what a locked one waits for.
            standing == VaultStanding.Locked -> UnderWords {
                VaultKey(
                    stringResource(Res.string.gwadmin_vault_unlock),
                    onClick = { actions.onUnlock(source) },
                    enabled = busy == null,
                    spoken = stringResource(Res.string.gwadmin_vault_unlock_named, source.displayName),
                )
            }
            standing == VaultStanding.Unlocked && source.unlocked -> UnderWords {
                VaultKey(stringResource(Res.string.gwadmin_vault_lock_named, source.displayName), onClick = { actions.onLock(source) }, enabled = busy == null)
            }
        }
    }
}

/** The Add login form: Save goes once the site, the account and the password are in. */
@Composable
private fun LoginForm(state: VaultUiState, form: VaultForm, onIdentifierType: (LoginIdentifier) -> Unit, onSave: () -> Unit) {
    val editable = !state.saving
    FootedPage(
        problem = state.formError?.text(),
        keys = {
            FootKey(
                stringResource(if (state.saving) Res.string.vault_saving else Res.string.vault_save),
                onClick = onSave,
                enabled = form.complete && !state.saving,
                loading = state.saving,
            )
        },
    ) {
        // What the login is for, then how Hermes signs in there.
        TextField(
            state = form.site,
            label = stringResource(Res.string.vault_site),
            placeholder = SITE_PLACEHOLDER,
            supportingText = stringResource(Res.string.vault_site_detail),
            enabled = editable,
            autofocus = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, imeAction = ImeAction.Next),
        )
        TextField(
            state = form.label,
            label = stringResource(Res.string.vault_name),
            // What it's called when left empty.
            placeholder = VaultApi.origin(form.site.text.toString())?.let(VaultApi::host),
            supportingText = stringResource(Res.string.vault_name_detail),
            enabled = editable,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        )
        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LunaGroupLabel(stringResource(Res.string.vault_sign_in_with))
            // The control takes its labels as a plain lambda, so the words are resolved first.
            val labels = LoginIdentifier.entries.associateWith { identifierLabel(it) }
            SegmentedControl(
                options = LoginIdentifier.entries,
                selected = state.identifierType,
                onSelect = onIdentifierType,
                optionLabel = { labels.getValue(it) },
                enabled = editable,
            )
        }
        TextField(
            state = form.identifier,
            label = identifierLabel(state.identifierType),
            enabled = editable,
            keyboardOptions = KeyboardOptions(
                keyboardType = when (state.identifierType) {
                    LoginIdentifier.Email -> KeyboardType.Email
                    LoginIdentifier.Phone -> KeyboardType.Phone
                    LoginIdentifier.Username -> KeyboardType.Text
                },
                autoCorrectEnabled = false,
                imeAction = ImeAction.Next,
            ),
            // Paired with the password below, so the phone's password manager can fill both.
            contentType = ContentType.Username,
        )
        TextField(
            state = form.password,
            label = stringResource(Res.string.vault_password),
            password = true,
            supportingText = stringResource(Res.string.vault_password_detail),
            enabled = editable,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            contentType = ContentType.Password,
        )
        TextField(
            state = form.otp,
            label = stringResource(Res.string.vault_two_factor),
            password = true,
            supportingText = stringResource(Res.string.vault_two_factor_detail),
            enabled = editable,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
            onKeyboardAction = { onSave() },
        )
    }
}

@Composable
private fun identifierLabel(type: LoginIdentifier): String = stringResource(
    when (type) {
        LoginIdentifier.Email -> Res.string.vault_identifier_email
        LoginIdentifier.Phone -> Res.string.vault_identifier_phone
        LoginIdentifier.Username -> Res.string.vault_identifier_username
    },
)

@Composable
private fun RemoveLoginDialog(login: VaultLogin?, onDismiss: () -> Unit, onRemove: (VaultLogin) -> Unit) {
    // Kept while the dialog fades out, so its words don't go blank.
    var shown by remember { mutableStateOf(login) }
    if (login != null) shown = login
    val l = shown ?: return
    Dialog(
        visible = login != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.vault_remove_title),
        message = stringResource(Res.string.vault_remove_detail, l.label.onOneLine()),
        actions = {
            // They wrap where words run long, as the other questions' buttons do.
            LunaHermesActions(alignment = Alignment.End) {
                Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.common_remove), onClick = { onDismiss(); onRemove(l) }, variant = ButtonVariant.Danger)
            }
        },
    )
}

/** The world a row of this page starts with, and the air between it and the words. */
private val WORLD = 42.dp
private val WORLD_GAP = 14.dp

/** From how many logins on their letters stand over them: fewer are seen at a glance. */
private const val LETTERS_FROM = 12

/** An address shown greyed in the empty Site field: the same in every language. */
private const val SITE_PLACEHOLDER = "example.com"
