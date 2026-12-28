package dev.hermeskotlin.ui.agents4

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hermeskotlin.designsystem.icons.CircleAlert
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Info
import dev.hermeskotlin.designsystem.icons.LogIn
import dev.hermeskotlin.designsystem.icons.LogOut
import dev.hermeskotlin.designsystem.icons.Plug
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.icons.duotone
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.OAuthStart
import dev.hermeskotlin.core.admin.ProvidersApi
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.ConnectLink
import dev.hermeskotlin.core.gateway.ConnectLinkInbox
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.portal4.BillingResult
import dev.hermeskotlin.core.portal4.BillingState
import dev.hermeskotlin.core.portal4.CloudAgent
import dev.hermeskotlin.core.portal4.CloudAgents
import dev.hermeskotlin.core.portal4.PortalDeviceCode
import dev.hermeskotlin.core.portal4.PortalGatewayApi
import dev.hermeskotlin.core.portal4.PortalPoll
import dev.hermeskotlin.core.portal4.PortalRpc
import dev.hermeskotlin.core.portal4.PortalSignIn
import dev.hermeskotlin.core.portal4.StepUpCode
import dev.hermeskotlin.core.portal4.SubscriptionState
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.admin.AdminHint
import dev.hermeskotlin.ui.admin.AdminScaffold
import dev.hermeskotlin.ui.admin.AdminValueRow
import dev.hermeskotlin.ui.admin.LunaHermesActions
import dev.hermeskotlin.ui.admin.LunaHermesFittedRow
import dev.hermeskotlin.ui.admin.LunaHermesInset
import dev.hermeskotlin.ui.admin.LunaHermesNotice
import dev.hermeskotlin.ui.admin.LunaHermesSkeletonRows
import dev.hermeskotlin.ui.admin.LunaHermesStat
import dev.hermeskotlin.ui.admin.LunaHermesTone
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.ActionRow
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaGroupColumn
import dev.hermeskotlin.ui.settings.LunaLinkRow
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * Settings › Account & gateways: the one way in to Nous Portal. Nothing reaches the Portal, from the app or through the
 * gateway, until this row is tapped and its page is open.
 */
@Composable
internal fun PortalSettingsRow() {
    val gateway = rememberConnectedGateway()
    Divider()
    ActionRow(stringResource(Res.string.pt4_settings_row), Glyphs.LogIn) { Agents4Pages.open(Agents4Page.Portal(gateway)) }
}

@Composable
internal fun rememberConnectedGateway(): GatewayUrl? {
    val connection = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<GatewayConnection>() }.getOrNull() } ?: return null
    val state by connection.state.collectAsState()
    return (state as? ConnectionState.Connected)?.gateway
}

/** What the gateway's Nous account read came back as. */
internal sealed interface GatewayAccountLoad {
    data object Loading : GatewayAccountLoad
    data object Unsupported : GatewayAccountLoad
    data object NotConnected : GatewayAccountLoad
    data class Failed(val why: String) : GatewayAccountLoad
    data class Ready(val billing: BillingState?, val plan: SubscriptionState?) : GatewayAccountLoad {
        val signedIn: Boolean get() = billing?.loggedIn == true || plan?.loggedIn == true
    }
}

/** The app's own Portal sign-in, for Hermes Cloud. */
internal sealed interface CloudLoad {
    data object SignedOut : CloudLoad
    data class Waiting(val code: PortalDeviceCode) : CloudLoad
    data object Loading : CloudLoad
    data class Ready(val agents: CloudAgents) : CloudLoad
    data class Failed(val why: String) : CloudLoad
}

/** What a page dialog is asking. */
internal sealed interface PortalAsk {
    data class TopUp(val presets: List<Pair<String, String>>, val card: String?) : PortalAsk
    data class ConfirmTopUp(val amount: String, val shown: String, val card: String?) : PortalAsk
    data class AutoRefill(val current: dev.hermeskotlin.core.portal4.BillingAutoReload?) : PortalAsk
    data class ConfirmAutoRefill(val enabled: Boolean, val threshold: String, val reloadTo: String, val card: String?) : PortalAsk
    data class StepUp(val code: StepUpCode?) : PortalAsk
    data class DeleteFirst(val balance: String?, val plan: String?) : PortalAsk
    data class DeleteSecond(val portalUrl: String) : PortalAsk
    data object SwitchAccount : PortalAsk
    data class Message(val words: String, val error: Boolean) : PortalAsk
}

/**
 * The Nous Portal page: the Nous account the gateway is signed in to (plan, credits, balance, top-ups, auto-refill,
 * hosted connectors, switching or deleting the account), and Hermes Cloud through Luna's own Portal sign-in. Reads only
 * while it is open; every money step and the account's deletion ask first, showing the amount or what is lost.
 */
@OptIn(kotlin.uuid.ExperimentalUuidApi::class)
@Composable
internal fun PortalPage(gateway: GatewayUrl?, onBack: () -> Unit) {
    val koin = remember { runCatching { KoinPlatform.getKoinOrNull() }.getOrNull() }
    val api = remember(koin) { koin?.getOrNull<PortalGatewayApi>() }
    val signIn = remember(koin) { koin?.getOrNull<PortalSignIn>() }
    val providers = remember(koin) { koin?.getOrNull<ProvidersApi>() }
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var reads by remember { mutableIntStateOf(0) }
    var account by remember { mutableStateOf<GatewayAccountLoad>(GatewayAccountLoad.Loading) }
    var cloud by remember { mutableStateOf<CloudLoad>(CloudLoad.SignedOut) }
    var gatewaySignIn by remember { mutableStateOf<OAuthStart?>(null) }
    var ask by remember { mutableStateOf<PortalAsk?>(null) }
    var busy by remember { mutableStateOf(false) }
    var chargeNote by remember { mutableStateOf<String?>(null) }
    // The write to retry once the billing step-up is granted; held only while its question is up.
    var pendingRetry by remember { mutableStateOf<(() -> Unit)?>(null) }
    val texts = PortalTexts.remember()

    LaunchedEffect(api, reads) {
        if (api == null) {
            account = GatewayAccountLoad.NotConnected
            return@LaunchedEffect
        }
        account = GatewayAccountLoad.Loading
        account = readAccount(api)
    }
    LaunchedEffect(signIn, reads) {
        if (signIn == null || cloud is CloudLoad.Waiting) return@LaunchedEffect
        if (!signIn.signedIn()) {
            cloud = CloudLoad.SignedOut
            return@LaunchedEffect
        }
        cloud = CloudLoad.Loading
        cloud = CloudLoad.Ready(signIn.cloudAgents())
    }
    // The app's device sign-in: polled only while the page is open, at the Portal's own pace, until the code expires.
    val waiting = (cloud as? CloudLoad.Waiting)?.code
    LaunchedEffect(waiting) {
        val code = waiting ?: return@LaunchedEffect
        var interval = code.intervalSeconds
        val deadline = kotlin.time.Clock.System.now().epochSeconds + code.expiresInSeconds
        while (kotlin.time.Clock.System.now().epochSeconds < deadline) {
            delay(interval * 1000)
            val poll = try {
                signIn?.poll(code) ?: return@LaunchedEffect
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                continue
            }
            when (poll) {
                PortalPoll.Pending -> Unit
                PortalPoll.SlowDown -> interval = (interval + 5).coerceAtMost(30)
                is PortalPoll.Done -> {
                    cloud = CloudLoad.Loading
                    cloud = CloudLoad.Ready(signIn?.cloudAgents() ?: CloudAgents.SignInAgain)
                    return@LaunchedEffect
                }
                is PortalPoll.Refused -> {
                    cloud = CloudLoad.Failed(poll.why)
                    return@LaunchedEffect
                }
            }
        }
        cloud = CloudLoad.Failed(texts.expired)
    }
    // The gateway's own Nous sign-in (its provider OAuth), polled while the page is open.
    LaunchedEffect(gatewaySignIn) {
        val started = gatewaySignIn ?: return@LaunchedEffect
        val url = gateway ?: return@LaunchedEffect
        repeat(200) {
            delay(3000)
            when (val poll = providers?.pollOAuth(url, null, NOUS, started.sessionId)) {
                is ApiResult.Success -> when {
                    poll.value.approved -> {
                        gatewaySignIn = null
                        reads++
                        return@LaunchedEffect
                    }
                    !poll.value.pending -> {
                        gatewaySignIn = null
                        ask = PortalAsk.Message(poll.value.errorMessage ?: texts.signInFailed, error = true)
                        return@LaunchedEffect
                    }
                }
                else -> Unit
            }
        }
        gatewaySignIn = null
    }

    fun startGatewaySignIn() {
        val url = gateway ?: return
        scope.launch {
            busy = true
            when (val started = providers?.startOAuth(url, null, NOUS)) {
                is ApiResult.Success -> {
                    gatewaySignIn = started.value
                    (started.value.verificationUrl ?: started.value.authUrl)?.let { runCatching { uri.openUri(it) } }
                }
                is ApiResult.Failed -> ask = PortalAsk.Message(started.message, error = true)
                is ApiResult.Unavailable -> ask = PortalAsk.Message(started.message, error = true)
                else -> ask = PortalAsk.Message(texts.signInFailed, error = true)
            }
            busy = false
        }
    }

    fun runCharge(amount: String, key: String) {
        val a = api ?: return
        scope.launch {
            busy = true
            chargeNote = null
            when (val result = a.charge(amount, key)) {
                is PortalRpc.Ok -> when {
                    result.value.ok && result.value.chargeId != null -> {
                        // Money isn't confirmed by the start: read its status a few times while the page is open.
                        chargeNote = texts.chargePending
                        val id = result.value.chargeId!!
                        repeat(10) {
                            delay(3000)
                            val status = (a.chargeStatus(id) as? PortalRpc.Ok)?.value
                            when (status?.status) {
                                "settled" -> {
                                    chargeNote = texts.chargeSettled
                                    reads++
                                    busy = false
                                    return@launch
                                }
                                "failed" -> {
                                    chargeNote = texts.chargeFailed(status?.reason ?: status?.message.orEmpty())
                                    busy = false
                                    return@launch
                                }
                            }
                        }
                    }
                    result.value.ok -> reads++
                    result.value.needsStepUp -> ask = PortalAsk.StepUp(null).also { pendingRetry = { runCharge(amount, key) } }
                    else -> ask = PortalAsk.Message(billingWords(result.value, texts), error = true)
                }
                is PortalRpc.Refused -> ask = PortalAsk.Message(result.message, error = true)
                else -> ask = PortalAsk.Message(texts.unsupported, error = true)
            }
            busy = false
        }
    }

    // A window plan's "Keep going on credits" (PortalAllowances5View.kt asked first); a step-up retries it.
    fun runKeepGoing(enabled: Boolean) {
        val a = api ?: return
        scope.launch {
            busy = true
            when (val result = a.keepGoingOnCredits(enabled)) {
                is PortalRpc.Ok -> when {
                    result.value.ok -> reads++
                    result.value.needsStepUp -> ask = PortalAsk.StepUp(null).also { pendingRetry = { runKeepGoing(enabled) } }
                    else -> ask = PortalAsk.Message(billingWords(result.value, texts), error = true)
                }
                is PortalRpc.Refused -> ask = PortalAsk.Message(result.message, error = true)
                else -> ask = PortalAsk.Message(texts.unsupported, error = true)
            }
            busy = false
        }
    }

    fun runAutoRefill(enabled: Boolean, threshold: String, reloadTo: String) {
        val a = api ?: return
        scope.launch {
            busy = true
            when (val result = a.autoReload(enabled, threshold.takeIf { enabled }, reloadTo.takeIf { enabled })) {
                is PortalRpc.Ok -> when {
                    result.value.ok -> reads++
                    result.value.needsStepUp -> ask = PortalAsk.StepUp(null).also { pendingRetry = { runAutoRefill(enabled, threshold, reloadTo) } }
                    else -> ask = PortalAsk.Message(billingWords(result.value, texts), error = true)
                }
                is PortalRpc.Refused -> ask = PortalAsk.Message(result.message, error = true)
                else -> ask = PortalAsk.Message(texts.unsupported, error = true)
            }
            busy = false
        }
    }

    // The billing device check: its URL and code arrive as an event while the call waits for the approval.
    val stepping = ask as? PortalAsk.StepUp
    LaunchedEffect(stepping != null) {
        val a = api ?: return@LaunchedEffect
        if (stepping == null) return@LaunchedEffect
        launch { a.stepUpCodes().collect { code -> if (ask is PortalAsk.StepUp) ask = PortalAsk.StepUp(code) } }
        val result = a.stepUp()
        val granted = (result as? PortalRpc.Ok)?.value?.granted == true
        ask = null
        val retry = pendingRetry
        if (granted) retry?.invoke() else ask = PortalAsk.Message(texts.stepUpNotGranted, error = true)
        pendingRetry = null
    }

    PortalView(
        account = account,
        cloud = cloud,
        gatewaySignIn = gatewaySignIn,
        busy = busy,
        chargeNote = chargeNote,
        onBack = onBack,
        onRefresh = { reads++ },
        onGatewaySignIn = { startGatewaySignIn() },
        onOpen = { runCatching { uri.openUri(it) } },
        onTopUp = { billing ->
            ask = PortalAsk.TopUp(billing.chargePresets.zip(billing.chargePresetsDisplay.ifEmpty { billing.chargePresets }), cardLine(billing))
        },
        onAutoRefill = { billing -> ask = PortalAsk.AutoRefill(billing.autoReload) },
        onConnectors = { if (gateway != null) Agents4Pages.open(Agents4Page.PortalConnectors(gateway)) },
        onSwitchAccount = { ask = PortalAsk.SwitchAccount },
        onDelete = { billing, plan -> ask = PortalAsk.DeleteFirst(billing?.balanceDisplay, plan?.current?.tierName ?: plan?.usage?.planName) },
        onCloudSignIn = {
            scope.launch {
                cloud = CloudLoad.Loading
                cloud = try {
                    CloudLoad.Waiting(signIn!!.startDeviceSignIn()).also { runCatching { uri.openUri(it.code.verificationUriComplete) } }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    CloudLoad.Failed(e.message ?: "")
                }
            }
        },
        onCloudSignOut = { scope.launch { signIn?.signOut(); cloud = CloudLoad.SignedOut } },
        onPickOrg = { org -> scope.launch { cloud = CloudLoad.Loading; cloud = CloudLoad.Ready(signIn?.cloudAgents(org) ?: CloudAgents.SignInAgain) } },
        onConnectAgent = { agent ->
            val url = agent.dashboardUrl ?: return@PortalView
            // The normal sign-in takes it from here: the connect screen opens with the agent's address filled in.
            ConnectLinkInbox.offer(ConnectLink(url = url, name = agent.name))
            Agents4Pages.close()
        },
        onKeepGoing = { runKeepGoing(it) },
    )
    PortalDialogs(
        ask = ask,
        onDismiss = { ask = null },
        onTopUp = { amount, shown, card -> ask = PortalAsk.ConfirmTopUp(amount, shown, card) },
        onConfirmTopUp = { amount ->
            ask = null
            runCharge(amount, kotlin.uuid.Uuid.random().toString())
        },
        onAutoRefill = { enabled, threshold, reloadTo -> ask = PortalAsk.ConfirmAutoRefill(enabled, threshold, reloadTo, (account as? GatewayAccountLoad.Ready)?.billing?.let(::cardLine)) },
        onConfirmAutoRefill = { enabled, threshold, reloadTo ->
            ask = null
            runAutoRefill(enabled, threshold, reloadTo)
        },
        onDeleteContinue = {
            val url = ((account as? GatewayAccountLoad.Ready)?.billing?.portalUrl ?: (account as? GatewayAccountLoad.Ready)?.plan?.portalUrl)
                ?.takeIf { it.startsWith("https://") } ?: dev.hermeskotlin.core.portal4.NOUS_PORTAL_ORIGIN
            ask = PortalAsk.DeleteSecond(url)
        },
        onDeleteOpen = { url ->
            ask = null
            runCatching { uri.openUri(url) }
        },
        onSwitchConfirm = {
            ask = null
            val url = gateway ?: return@PortalDialogs
            scope.launch {
                busy = true
                providers?.disconnectOAuth(url, null, NOUS)
                busy = false
                startGatewaySignIn()
            }
        },
        onOpen = { runCatching { uri.openUri(it) } },
    )
}

internal const val NOUS = "nous"

private suspend fun readAccount(api: PortalGatewayApi): GatewayAccountLoad {
    val billing = api.billingState()
    if (billing is PortalRpc.Unsupported) return GatewayAccountLoad.Unsupported
    if (billing is PortalRpc.NotConnected) return GatewayAccountLoad.NotConnected
    val plan = api.subscriptionState()
    val b = (billing as? PortalRpc.Ok)?.value
    val p = (plan as? PortalRpc.Ok)?.value
    if (b == null && p == null) return GatewayAccountLoad.Failed((billing as? PortalRpc.Refused)?.message.orEmpty())
    return GatewayAccountLoad.Ready(b, p)
}

internal fun cardLine(billing: BillingState): String? =
    billing.card?.let { it.display ?: it.masked.ifBlank { "${it.brand} ${it.last4}".trim() } }?.takeIf { it.isNotBlank() }
        ?: billing.paymentMethod?.let { listOfNotNull(it.brand ?: it.wallet, it.last4?.let { l -> "•••• $l" }).joinToString(" ") }?.takeIf { it.isNotBlank() }

private fun billingWords(result: BillingResult, texts: PortalTexts): String =
    result.message?.takeIf { it.isNotBlank() } ?: result.error ?: texts.signInFailed

/** Words the page's code needs outside composition, read once while composing. */
internal class PortalTexts(
    val expired: String,
    val signInFailed: String,
    val chargePending: String,
    val chargeSettled: String,
    val chargeFailedFormat: String,
    val unsupported: String,
    val stepUpNotGranted: String,
) {
    fun chargeFailed(why: String) = chargeFailedFormat.replace("%1\$s", why)

    companion object {
        @Composable
        fun remember() = PortalTexts(
            expired = stringResource(Res.string.pt4_code_expired),
            signInFailed = stringResource(Res.string.pt4_sign_in_failed),
            chargePending = stringResource(Res.string.pt4_charge_pending),
            chargeSettled = stringResource(Res.string.pt4_charge_settled),
            chargeFailedFormat = stringResource(Res.string.pt4_charge_failed, "%1\$s"),
            unsupported = stringResource(Res.string.pt4_unsupported),
            stepUpNotGranted = stringResource(Res.string.pt4_step_up_refused),
        )
    }
}

/**
 * The page as drawn, apart from its reads, so snapshots can draw it from sample data: the gateway's Nous account, then
 * Hermes Cloud, both on the page itself. At most one key is lit: the gateway's sign-in while that is missing, else the
 * cloud's once it waits for its code or is all the page can do.
 */
@Composable
internal fun PortalView(
    account: GatewayAccountLoad,
    cloud: CloudLoad,
    gatewaySignIn: OAuthStart?,
    busy: Boolean,
    chargeNote: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onGatewaySignIn: () -> Unit,
    onOpen: (String) -> Unit,
    onTopUp: (BillingState) -> Unit,
    onAutoRefill: (BillingState) -> Unit,
    onConnectors: () -> Unit,
    onSwitchAccount: () -> Unit,
    onDelete: (BillingState?, SubscriptionState?) -> Unit,
    onCloudSignIn: () -> Unit,
    onCloudSignOut: () -> Unit,
    onPickOrg: (String) -> Unit,
    onConnectAgent: (CloudAgent) -> Unit,
    /** A window plan's "Keep going on credits" switch, after its question (PortalAllowances5View.kt). */
    onKeepGoing: (Boolean) -> Unit = {},
) {
    val cloudLeads = when (account) {
        GatewayAccountLoad.NotConnected, GatewayAccountLoad.Unsupported -> true
        is GatewayAccountLoad.Ready -> account.signedIn && cloud is CloudLoad.Waiting
        GatewayAccountLoad.Loading, is GatewayAccountLoad.Failed -> cloud is CloudLoad.Waiting
    }
    AdminScaffold(stringResource(Res.string.pt4_title), onBack, loading = account is GatewayAccountLoad.Loading || busy, onRefresh = onRefresh) {
        AdminHint(stringResource(Res.string.pt4_intro))
        LunaGroup(stringResource(Res.string.pt4_account_section), flat = true) {
            when (account) {
                GatewayAccountLoad.Loading -> PageRowsLoading(rows = 3)
                GatewayAccountLoad.NotConnected -> PartNotice(stringResource(Res.string.pt4_not_connected))
                GatewayAccountLoad.Unsupported -> PartNotice(stringResource(Res.string.pt4_unsupported))
                is GatewayAccountLoad.Failed -> PartNotice(account.why.ifBlank { stringResource(Res.string.pt4_sign_in_failed) }, failed = true)
                is GatewayAccountLoad.Ready -> when {
                    account.signedIn -> AccountRows(account, busy, chargeNote, onTopUp, onAutoRefill, onKeepGoing, onConnectors, onSwitchAccount, onDelete)
                    gatewaySignIn != null -> CodeWait(gatewaySignIn.userCode, gatewaySignIn.verificationUrl ?: gatewaySignIn.authUrl, leads = true, onOpen = onOpen)
                    else -> SignInFirst(
                        stringResource(Res.string.pt4_gateway_signed_out),
                        stringResource(Res.string.pt4_gateway_signed_out_detail),
                        key = stringResource(Res.string.pt4_gateway_sign_in),
                        leads = true,
                        onSignIn = onGatewaySignIn,
                    )
                }
            }
        }
        LunaGroup(stringResource(Res.string.pt4_cloud_section), flat = true) {
            CloudRows(cloud, cloudLeads, onCloudSignIn, onCloudSignOut, onPickOrg, onConnectAgent, onOpen)
        }
    }
}

/**
 * The account the gateway is signed in to. What is left to spend is the page's one large figure, with what brings it
 * back up right under it; the facts follow as a table, then what one can do with the account, its deletion last.
 */
@Composable
private fun AccountRows(
    account: GatewayAccountLoad.Ready,
    busy: Boolean,
    chargeNote: String?,
    onTopUp: (BillingState) -> Unit,
    onAutoRefill: (BillingState) -> Unit,
    onKeepGoing: (Boolean) -> Unit,
    onConnectors: () -> Unit,
    onSwitchAccount: () -> Unit,
    onDelete: (BillingState?, SubscriptionState?) -> Unit,
) {
    val billing = account.billing
    val plan = account.plan
    // The free tier has no balance, so nothing to pay it with either.
    val paid = billing?.takeIf { !it.freeTier }
    val balance = paid?.balanceDisplay
    val credits = plan?.current?.creditsRemaining ?: plan?.usage?.totalSpendable
    val renews = plan?.usage?.renewsDisplay?.let { stringResource(Res.string.pt4_renews, it) }
    if (balance != null) {
        LeftToSpend(balance, stringResource(Res.string.pt4_balance))
    } else if (credits != null) {
        LeftToSpend(credits, listOfNotNull(stringResource(Res.string.pt4_credits_left), renews).joinToString(", "))
    }
    if (paid != null) BalanceKeys(paid, onTopUp, onAutoRefill)
    chargeNote?.let { note ->
        LunaHermesNotice(
            Glyphs.Info,
            note,
            LunaHermesTone.Info,
            Modifier.padding(vertical = 8.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        )
    }

    val org = listOfNotNull(billing?.orgName ?: plan?.orgName, (billing?.role ?: plan?.role)?.lowercase()).joinToString(", ")
    if (org.isNotBlank()) AdminValueRow(stringResource(Res.string.pt4_org), org)
    val tier = plan?.current?.tierName ?: plan?.usage?.planName ?: if (billing?.freeTier == true) stringResource(Res.string.pt4_free_tier) else null
    if (tier != null) {
        val monthly = plan?.current?.monthlyCredits?.let { stringResource(Res.string.pt4_monthly_credits, it) }
        AdminValueRow(stringResource(Res.string.pt4_plan), listOfNotNull(tier, monthly).joinToString(", "))
    }
    if (paid != null && balance == null) AdminValueRow(stringResource(Res.string.pt4_balance), stringResource(Res.string.common_unknown))
    if (balance != null && credits != null) AdminValueRow(stringResource(Res.string.pt4_credits_left), listOfNotNull(credits, renews).joinToString(", "))
    plan?.current?.pendingDowngrade?.let { AdminValueRow(stringResource(Res.string.pt4_plan_change), it) }
    plan?.current?.takeIf { it.cancelAtPeriodEnd }?.cancellationDisplay?.let { AdminValueRow(stringResource(Res.string.pt4_plan_ends), it) }
    billing?.freeTierModel?.let { AdminValueRow(stringResource(Res.string.pt4_included_model), it) }
    if (paid != null) {
        cardLine(paid)?.let { AdminValueRow(stringResource(Res.string.pt4_payment), it) }
        val auto = paid.autoReload
        AdminValueRow(
            stringResource(Res.string.pt4_auto_refill),
            if (auto?.enabled == true) stringResource(Res.string.pt4_auto_refill_on, auto.thresholdDisplay, auto.reloadToDisplay) else stringResource(Res.string.pt4_auto_refill_off),
        )
        paid.monthlyCap?.let { AdminValueRow(stringResource(Res.string.pt4_monthly_cap), stringResource(Res.string.magpie_voice_amount_of, it.spentDisplay, it.limitDisplay)) }
    }
    // A usage-window plan's allowances and its "Keep going on credits" (PortalAllowances5View.kt).
    PortalAllowances5Rows(billing, busy, onKeepGoing)

    LunaLinkRow(stringResource(Res.string.pt4_connectors), null, Glyphs.Plug, onClick = onConnectors, modifier = Modifier.padding(top = 12.dp))
    LunaLinkRow(stringResource(Res.string.pt4_switch_account), null, Glyphs.RefreshCw, onClick = onSwitchAccount)
    DeleteRow(stringResource(Res.string.pt4_delete_account)) { onDelete(billing, plan) }
}

/** The page's one large figure, on its words' margin. */
@Composable
private fun LeftToSpend(amount: String, words: String) {
    LunaHermesStat(amount, words, Modifier.fillMaxWidth().padding(start = LunaHermesInset, end = LunaHermesInset, top = 6.dp, bottom = 8.dp), big = true)
}

/** What brings a paid account's balance back up, as far as this account may. Neither is lit, as both spend; both ask first. */
@Composable
private fun BalanceKeys(billing: BillingState, onTopUp: (BillingState) -> Unit, onAutoRefill: (BillingState) -> Unit) {
    val canTopUp = billing.canCharge != false && billing.chargePresets.isNotEmpty()
    val canRefill = billing.isAdmin != false
    if (!canTopUp && !canRefill) return
    LunaHermesActions(Modifier.padding(start = LunaHermesInset, end = LunaHermesInset, top = 6.dp, bottom = 12.dp)) {
        if (canTopUp) Button(stringResource(Res.string.pt4_top_up), onClick = { onTopUp(billing) }, variant = ButtonVariant.Secondary)
        if (canRefill) {
            Button(stringResource(Res.string.pt4_auto_refill), onClick = { onAutoRefill(billing) }, variant = if (canTopUp) ButtonVariant.Ghost else ButtonVariant.Secondary)
        }
    }
}

/** The last thing one can do with the account, in the danger's own words. Its questions come after the tap. */
@Composable
private fun DeleteRow(words: String, onClick: () -> Unit) {
    val ink = Theme[colors][danger]
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (LocalDesktopLayout.current) 52.dp else 62.dp)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = LunaHermesInset, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(LunaMarkColumn), contentAlignment = Alignment.Center) {
            UnstyledIcon(Glyphs.Trash2.duotone(), contentDescription = null, tint = ink, modifier = Modifier.size(26.dp))
        }
        Text(words, style = lunaRowWords, color = ink)
    }
}

/** Hermes Cloud, through Luna's own sign-in: the agents one has there, or what stands between Luna and them. */
@Composable
private fun CloudRows(
    cloud: CloudLoad,
    leads: Boolean,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onPickOrg: (String) -> Unit,
    onConnect: (CloudAgent) -> Unit,
    onOpen: (String) -> Unit,
) {
    when (cloud) {
        CloudLoad.SignedOut -> SignInFirst(
            stringResource(Res.string.pt4_cloud_signed_out),
            stringResource(Res.string.pt4_cloud_signed_out_detail),
            key = stringResource(Res.string.pt4_cloud_sign_in),
            leads = leads,
            onSignIn = onSignIn,
        )
        is CloudLoad.Waiting -> CodeWait(cloud.code.userCode, cloud.code.verificationUriComplete, leads, onOpen)
        CloudLoad.Loading -> PageRowsLoading(rows = 2)
        is CloudLoad.Failed -> {
            PartNotice(cloud.why.ifBlank { stringResource(Res.string.pt4_sign_in_failed) }, failed = true)
            Button(
                stringResource(Res.string.pt4_cloud_sign_in),
                onClick = onSignIn,
                modifier = Modifier.padding(horizontal = LunaHermesInset, vertical = 12.dp),
                variant = if (leads) ButtonVariant.Primary else ButtonVariant.Secondary,
            )
        }
        is CloudLoad.Ready -> when (val agents = cloud.agents) {
            CloudAgents.SignInAgain -> SignInFirst(stringResource(Res.string.pt4_cloud_again), null, key = stringResource(Res.string.pt4_cloud_sign_in), leads = leads, onSignIn = onSignIn)
            is CloudAgents.Failed -> PartNotice(agents.why.ifBlank { stringResource(Res.string.pt4_sign_in_failed) }, failed = true)
            is CloudAgents.PickOrg -> {
                AdminHint(stringResource(Res.string.pt4_cloud_pick_org))
                for (org in agents.orgs) {
                    CloudRow(org.name, org.role.lowercase(), key = stringResource(Res.string.pt4_cloud_choose)) { onPickOrg(org.slug ?: org.id) }
                }
            }
            is CloudAgents.Listed -> {
                if (agents.agents.isEmpty()) AdminHint(stringResource(Res.string.pt4_cloud_none))
                for (agent in agents.agents) CloudAgentRow(agent) { onConnect(agent) }
            }
        }
    }
    if (cloud is CloudLoad.Ready || cloud is CloudLoad.Failed) {
        LunaLinkRow(stringResource(Res.string.pt4_cloud_sign_out), null, Glyphs.LogOut, onClick = onSignOut, modifier = Modifier.padding(top = 8.dp))
    }
}

/** An agent on Hermes Cloud: where it answers and how it is, or that it isn't up yet, which its half moon repeats. */
@Composable
private fun CloudAgentRow(agent: CloudAgent, onConnect: () -> Unit) {
    val status = agent.status.lowercase()
    val address = agent.dashboardUrl?.takeIf { agent.connectable }?.removePrefix("https://")
    val facts = when {
        address != null -> listOf(address, status)
        // The status would only say it again.
        status == PROVISIONING -> listOf(stringResource(Res.string.pt4_cloud_provisioning))
        else -> listOf(stringResource(Res.string.pt4_cloud_provisioning), status)
    }
    CloudRow(
        agent.name,
        facts.filter { it.isNotBlank() }.joinToString(", "),
        key = if (agent.connectable) stringResource(Res.string.pt4_cloud_connect) else null,
        mark = if (agent.connectable) null else WorldMark(0.5f, PhaseTone.Working),
        onClick = onConnect,
    )
}

/** What the Portal calls an agent it is still setting up. */
private const val PROVISIONING = "provisioning"

/** A place on Hermes Cloud, an agent or a team that has some: its world, its name, what is known of it, and its [key], if it has one. */
@Composable
private fun CloudRow(name: String, facts: String, key: String?, mark: WorldMark? = null, onClick: () -> Unit) {
    LunaHermesFittedRow(
        Modifier.fillMaxWidth().heightIn(min = 62.dp).padding(horizontal = LunaHermesInset, vertical = 8.dp),
        lead = { World(name, size = 42.dp, mark = mark) },
        controls = { if (key != null) Button(key, onClick = onClick, variant = ButtonVariant.Secondary, size = ButtonSize.Small) },
    ) {
        Text(name, style = lunaRowWords, color = Theme[colors][text])
        if (facts.isNotBlank()) Text(facts, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
    }
}

/** Why a part of the page shows nothing, in the place of what it would show. */
@Composable
private fun PartNotice(words: String, failed: Boolean = false) {
    LunaHermesNotice(
        if (failed) Glyphs.CircleAlert else Glyphs.Info,
        words,
        if (failed) LunaHermesTone.Bad else LunaHermesTone.Info,
        Modifier.padding(top = 6.dp),
    )
}

/** A part that is empty until someone signs in: what it will show then, and the key that starts the sign-in. */
@Composable
private fun SignInFirst(title: String, detail: String?, key: String, leads: Boolean, onSignIn: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = LunaHermesInset, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = lunaRowWords, color = Theme[colors][text])
        if (detail != null) Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        Button(key, onClick = onSignIn, modifier = Modifier.padding(top = 12.dp), variant = if (leads) ButtonVariant.Primary else ButtonVariant.Secondary)
    }
}

/** A device sign-in under way: its code, the page to enter it on, and in copper that it waits for the user. */
@Composable
private fun CodeWait(userCode: String?, url: String?, leads: Boolean, onOpen: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            stringResource(Res.string.pt4_code_hint),
            style = Theme[typography][bodySmall],
            color = Theme[colors][textSecondary],
            modifier = Modifier.padding(horizontal = LunaHermesInset),
        )
        if (!userCode.isNullOrBlank()) PortalCode(userCode)
        if (!url.isNullOrBlank() && url.startsWith("https://")) {
            Button(
                stringResource(Res.string.pt4_open_sign_in),
                onClick = { onOpen(url) },
                modifier = Modifier.padding(horizontal = LunaHermesInset),
                variant = if (leads) ButtonVariant.Primary else ButtonVariant.Secondary,
            )
        }
        Row(Modifier.padding(horizontal = LunaHermesInset), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // On the first line's middle, however many the words take.
            PhaseMark(1f, Modifier.padding(top = 4.dp), tone = PhaseTone.NeedsYou)
            Text(stringResource(Res.string.pt4_code_waiting), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
    }
}

/** A sign-in's code in a recess, big enough to read off and type, with a key that copies it. Null while it is on its way, the recess as high as it will be. */
@Composable
internal fun PortalCode(userCode: String?) {
    val style = Theme[typography][code].copy(fontWeight = FontWeight.Medium, fontSize = 26.sp, lineHeight = 32.sp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .background(Theme[colors][well])
            .heightIn(min = 64.dp)
            .padding(start = LunaHermesInset, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (userCode == null) {
            Spinner(Modifier.size(20.dp))
        } else {
            Text(userCode, style = style, color = Theme[colors][text], modifier = Modifier.weight(1f))
            CopyButton(userCode, Modifier.size(MinTouchTarget))
        }
    }
}

/** Rows on their way, as the ones that take their place will stand: on the page itself, with nothing between them. */
@Composable
internal fun PageRowsLoading(rows: Int) {
    val loading = stringResource(Res.string.app_loading)
    Box(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = loading }) {
        LunaGroupColumn(dividers = false) { LunaHermesSkeletonRows(rows) }
    }
}
