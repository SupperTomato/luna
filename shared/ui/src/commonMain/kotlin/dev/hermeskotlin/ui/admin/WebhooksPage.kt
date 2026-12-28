package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.CliExecApi
import dev.hermeskotlin.core.admin.WebhookDraft
import dev.hermeskotlin.core.admin.WebhookList
import dev.hermeskotlin.core.admin.WebhookSubscription
import dev.hermeskotlin.core.admin.WebhooksApi
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.heading
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.KeyRound
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.Power
import dev.hermeskotlin.designsystem.icons.Send
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaGroupLabel
import dev.hermeskotlin.ui.settings.SwitchRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

data class WebhooksUiState(
    val list: WebhookList? = null,
    val loading: Boolean = false,
    val loadError: AdminNotice? = null,
    /** A secret the gateway just made (on create or rotate), shown once with the route it signs. */
    val freshSecret: Pair<String, String>? = null,
    /** What the last test post got back: the route and the gateway's log of it. */
    val testOutput: Pair<String, String>? = null,
)

/** The webhook platform and its subscriptions; test posts go through `hermes webhook test` on the gateway. */
class WebhooksViewModel(private val api: WebhooksApi, private val cli: CliExecApi, diagnostics: DiagnosticsLog?) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(WebhooksUiState())
    val state: StateFlow<WebhooksUiState> = _state.asStateFlow()

    override fun reset() {
        _state.value = WebhooksUiState()
    }

    override fun refresh() {
        _state.update { it.copy(loading = true, loadError = null) }
        load({ url, p -> api.list(url, p) }, onError = { e -> _state.update { it.copy(loading = false, loadError = e) } }) { list ->
            _state.update { it.copy(list = list, loading = false) }
        }
    }

    fun enablePlatform() = act("enable", { url, p -> api.enablePlatform(url, p) }) {
        notify(AdminNotice(res = Res.string.gwa3_webhooks_enabled))
        refresh()
    }

    fun create(draft: WebhookDraft) {
        if (!draft.nameValid) {
            notify(AdminNotice(res = Res.string.gwa3_webhooks_name_invalid, error = true))
            return
        }
        act("create", { url, p -> api.create(url, p, draft) }) { sub ->
            _state.update { it.copy(freshSecret = sub.secret?.let { s -> sub.name to s }) }
            notify(AdminNotice(res = Res.string.gwa3_webhooks_created, args = listOf(sub.name)))
            refresh()
        }
    }

    fun setEnabled(sub: WebhookSubscription, enabled: Boolean) = act("toggle:${sub.name}", { url, p -> api.setEnabled(url, p, sub.name, enabled) }) {
        refresh()
    }

    fun delete(sub: WebhookSubscription) = act("delete:${sub.name}", { url, p -> api.delete(url, p, sub.name) }) {
        notify(AdminNotice(res = Res.string.gwa3_webhooks_deleted, args = listOf(sub.name)))
        refresh()
    }

    fun rotate(sub: WebhookSubscription) = act("rotate:${sub.name}", { url, p -> api.rotateSecret(url, p, sub) }) { fresh ->
        _state.update { it.copy(freshSecret = fresh.secret?.let { s -> fresh.name to s }) }
        notify(AdminNotice(res = Res.string.gwa3_webhooks_rotated, args = listOf(sub.name)))
    }

    /** Has the gateway sign and post a test event to [sub]'s own address; [payload] JSON or blank for its default. */
    fun test(sub: WebhookSubscription, payload: String) = actRpc("test:${sub.name}", { url, p -> cli.run(url, p, WebhooksApi.testArgv(sub.name, payload), timeoutSeconds = 30) }) { result ->
        val text = result.hint ?: result.output
        _state.update { it.copy(testOutput = sub.name to text) }
        val status = WebhooksApi.testStatus(result.output)
        notify(
            when {
                result.blocked -> AdminNotice(raw = result.hint, error = true)
                status != null && status in 200..299 -> AdminNotice(res = Res.string.gwa3_webhooks_test_ok, args = listOf(status))
                status != null -> AdminNotice(res = Res.string.gwa3_webhooks_test_status, args = listOf(status), error = true)
                else -> AdminNotice(res = Res.string.gwa3_webhooks_test_failed, error = true)
            },
        )
    }

    fun dismissSecret() = _state.update { it.copy(freshSecret = null) }
}

/** The webhooks: where the gateway listens, and its subscriptions, each with a page of its own. */
@Composable
internal fun WebhooksPage(gateway: GatewayUrl, profile: String?, onBack: () -> Unit, onSessionExpired: () -> Unit, model: WebhooksViewModel = koinViewModel()) {
    LaunchedEffect(gateway, profile) { model.bind(gateway, profile) }
    AdminSessionExpiry(model, onSessionExpired)
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val confirm = rememberAdminConfirm()
    val forms = rememberAdminForm()
    var open by rememberSaveable(gateway, profile) { mutableStateOf<String?>(null) }
    AdminEntryOver(
        state.list?.subscriptions?.firstOrNull { it.name == open }, onClose = { open = null },
        entry = { WebhookPage(it, state, notice, busy, confirm, forms, model, onBack = { open = null }) },
    ) {
        AdminScaffold(stringResource(Res.string.gwa3_webhooks), onBack, subtitle = profile, loading = state.loading, onRefresh = model::refresh) {
            val list = state.list
            val error = state.loadError
            if (list == null) {
                if (error != null) AdminLoadError(error, model::refresh) else AdminRowsLoading()
                return@AdminScaffold
            }
            AdminNews(notice)
            state.freshSecret?.let { (name, secret) -> FreshSecret(name, secret, onDone = model::dismissSecret) }
            if (!list.enabled) {
                val enable = stringResource(Res.string.gwa3_webhooks_enable)
                val ask = AdminAsk(enable, stringResource(Res.string.gwa3_webhooks_enable_detail), enable, run = model::enablePlatform)
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    AdminStatement(stringResource(Res.string.moon_admin_webhooks_off), stringResource(Res.string.gwa3_webhooks_intro))
                    AdminPageKey(enable, onClick = { confirm.ask(ask) }, enabled = busy == null, loading = busy == "enable", icon = Glyphs.Power)
                }
            }
            LunaGroup(stringResource(Res.string.gwa3_webhooks_subscriptions), flat = true) {
                if (list.subscriptions.isEmpty()) AdminHint(stringResource(Res.string.gwa3_webhooks_none))
                for (sub in list.subscriptions) AdminRow(sub.name, webhookState(sub), seed = sub.name, state = webhookMark(sub), onClick = { open = sub.name })
                val add = stringResource(Res.string.gwa3_webhooks_add)
                val form = webhookForm(add) { model.create(it) }
                AdminRow(add, icon = Glyphs.Plus, wide = true, enabled = busy == null && list.enabled, onClick = { forms.open(form) })
            }
            if (list.baseUrl.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdminHint(stringResource(Res.string.gwa3_webhooks_base_url))
                    AdminCodeLine(list.baseUrl)
                }
            }
            if (list.enabled) AdminHint(stringResource(Res.string.gwa3_webhooks_intro))
        }
    }
    AdminConfirmSheet(confirm)
    AdminFormDialog(forms.form, forms::dismiss)
}

/** Whether it takes events, and where the agent's answer to one goes. */
@Composable
private fun webhookState(sub: WebhookSubscription): String = listOfNotNull(
    stringResource(if (sub.enabled) Res.string.gwa3_webhooks_active else Res.string.gwa3_off),
    sub.deliver.takeIf { it.isNotBlank() }?.let { stringResource(Res.string.gwa3_webhooks_deliver_to, it) },
).joinToString(", ")

private fun webhookMark(sub: WebhookSubscription) = if (sub.enabled) WorldMark(1f, PhaseTone.Lit) else WorldMark(0f, PhaseTone.Quiet)

/** A signing secret the gateway has just made and never shows again: the one thing to deal with now, on a pane of its own and in sight as it comes. */
@Composable
private fun FreshSecret(name: String, secret: String, onDone: () -> Unit) {
    LunaHermesCard(Modifier.comesIntoSight(secret)) {
        Column(Modifier.padding(start = LunaHermesInset, end = LunaHermesInset, top = 18.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(stringResource(Res.string.gwa3_webhooks_secret_title, name), style = Theme[typography][heading], color = Theme[colors][text])
            Text(stringResource(Res.string.gwa3_webhooks_secret_once), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        }
        AdminSecret(stringResource(Res.string.gwa3_webhooks_secret), secret)
        Column(Modifier.padding(start = LunaHermesInset, end = LunaHermesInset, bottom = LunaHermesInset)) {
            AdminSheetKey(stringResource(Res.string.gwa3_done), onClick = onDone, variant = ButtonVariant.Secondary)
        }
    }
}

/** One subscription's page: its address, whether it takes events and what becomes of one, a test, its secret, and the end of it. */
@Composable
private fun WebhookPage(
    sub: WebhookSubscription,
    state: WebhooksUiState,
    notice: AdminNotice?,
    busy: String?,
    confirm: AdminConfirmState,
    forms: AdminFormState,
    model: WebhooksViewModel,
    onBack: () -> Unit,
) {
    AdminPage(sub.name, onBack, subtitle = webhookState(sub), loading = state.loading || busy != null, actions = { AdminHeadWorld(sub.name, webhookMark(sub)) }) {
        state.freshSecret?.takeIf { it.first == sub.name }?.let { (name, secret) -> FreshSecret(name, secret, onDone = model::dismissSecret) }
        if (sub.url.isNotBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AdminHint(stringResource(Res.string.moon_admin_address))
                AdminCodeLine(sub.url, copyLabel = stringResource(Res.string.gwa3_webhooks_copy_url, sub.name))
            }
        }
        val turnOn = AdminAsk(stringResource(Res.string.gwa3_webhooks_turn_on), stringResource(Res.string.gwa3_webhooks_turn_on_detail, sub.name), stringResource(Res.string.gwa3_webhooks_turn_on)) { model.setEnabled(sub, true) }
        val turnOff = AdminAsk(stringResource(Res.string.gwa3_webhooks_turn_off), stringResource(Res.string.gwa3_webhooks_turn_off_detail, sub.name), stringResource(Res.string.gwa3_webhooks_turn_off), destructive = true) { model.setEnabled(sub, false) }
        LunaGroup(title = null) {
            SwitchRow(stringResource(Res.string.gwa3_webhooks_active), null, checked = sub.enabled, onCheckedChange = { on -> confirm.ask(if (on) turnOn else turnOff) }, enabled = busy == null)
            WebhookFact(stringResource(Res.string.gwa3_webhooks_deliver), sub.deliver)
            WebhookFact(stringResource(Res.string.gwa3_webhooks_events), sub.events.joinToString(", "))
            WebhookFact(stringResource(Res.string.gwa3_webhooks_skills), sub.skills.joinToString(", "))
            WebhookFact(stringResource(Res.string.gwa3_webhooks_signature), sub.signature.orEmpty())
        }
        val asks = sub.prompt.ifBlank { sub.description }
        if (asks.isNotBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LunaGroupLabel(stringResource(Res.string.gwa3_webhooks_prompt))
                CopyableOnDesktop { Text(asks, style = Theme[typography][body], color = Theme[colors][text], modifier = Modifier.padding(horizontal = LunaHermesTextInset)) }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val test = stringResource(Res.string.gwa3_webhooks_test)
            val testForm = AdminForm(
                title = test,
                message = stringResource(Res.string.gwa3_webhooks_test_detail, sub.name),
                fields = listOf(AdminField("payload", stringResource(Res.string.gwa3_webhooks_payload), placeholder = "{\"test\": true}", required = false, multiline = true)),
                confirm = test,
            ) { values -> model.test(sub, values["payload"].orEmpty()) }
            AdminPageKey(test, onClick = { forms.open(testForm) }, enabled = busy == null && sub.enabled, loading = busy == "test:${sub.name}", icon = Glyphs.Send)
            val rotate = stringResource(Res.string.gwa3_webhooks_rotate)
            val rotateAsk = AdminAsk(rotate, stringResource(Res.string.gwa3_webhooks_rotate_detail, sub.name), rotate, destructive = true) { model.rotate(sub) }
            AdminPageKey(rotate, onClick = { confirm.ask(rotateAsk) }, enabled = busy == null, loading = busy == "rotate:${sub.name}", icon = Glyphs.KeyRound, variant = ButtonVariant.Secondary)
            // What came of either is said where it was asked for.
            if (notice != null) AdminSaid(notice, start = LunaHermesInset)
            state.testOutput?.takeIf { it.first == sub.name }?.let { (_, output) -> AdminPrinted(output.lines().takeLast(40), openAtFirst = true) }
        }
        val delete = stringResource(Res.string.gwa3_delete)
        val deleteAsk = AdminAsk(stringResource(Res.string.gwa3_webhooks_delete_title, sub.name), stringResource(Res.string.gwa3_webhooks_delete_detail, sub.name), delete, destructive = true) { model.delete(sub) }
        AdminDangerWords(delete, onClick = { confirm.ask(deleteAsk) }, enabled = busy == null)
    }
}

/** A fact of a subscription, where it has one. */
@Composable
private fun WebhookFact(name: String, value: String) {
    if (value.isBlank()) return
    Divider()
    AdminValueRow(name, value)
}

/** The create form: the button that sends it is the confirmation. */
@Composable
private fun webhookForm(title: String, onCreate: (WebhookDraft) -> Unit): AdminForm {
    val none = stringResource(Res.string.gwa3_webhooks_signature_default)
    return AdminForm(
        title = title,
        message = stringResource(Res.string.gwa3_webhooks_add_detail),
        fields = listOf(
            AdminField("name", stringResource(Res.string.gwa3_webhooks_name), placeholder = "github-push", supporting = stringResource(Res.string.gwa3_webhooks_name_hint)),
            AdminField("prompt", stringResource(Res.string.gwa3_webhooks_prompt), placeholder = stringResource(Res.string.gwa3_webhooks_prompt_hint), required = false, multiline = true),
            AdminField("skills", stringResource(Res.string.gwa3_webhooks_skills), required = false, supporting = stringResource(Res.string.gwa3_comma_separated)),
            AdminField("events", stringResource(Res.string.gwa3_webhooks_events), placeholder = "push, pull_request", required = false, supporting = stringResource(Res.string.gwa3_comma_separated)),
            AdminField("deliver", stringResource(Res.string.gwa3_webhooks_deliver), initial = "log", supporting = stringResource(Res.string.gwa3_webhooks_deliver_hint)),
            AdminField("signature", stringResource(Res.string.gwa3_webhooks_signature), options = listOf(none) + WebhooksApi.SIGNATURES, initial = none),
        ),
        confirm = stringResource(Res.string.gwa3_webhooks_create),
    ) { v ->
        onCreate(
            WebhookDraft(
                name = v["name"].orEmpty(),
                prompt = v["prompt"].orEmpty(),
                skills = v["skills"].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() },
                events = v["events"].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() },
                deliver = v["deliver"].orEmpty(),
                signature = v["signature"]?.takeIf { it in WebhooksApi.SIGNATURES },
            ),
        )
    }
}
