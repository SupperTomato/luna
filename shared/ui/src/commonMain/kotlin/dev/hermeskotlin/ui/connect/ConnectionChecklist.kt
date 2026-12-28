package dev.hermeskotlin.ui.connect

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.CheckNote
import dev.hermeskotlin.core.gateway.CheckStage
import dev.hermeskotlin.core.gateway.StageResult
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.components.clientCertificatesAvailable
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.AddressAnswer
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The connection stages in order, each with its outcome: passed, failed with what to do, skipped, or still to come
 * ([pendingNote]). A small moon before each says how far it is: full once it's through, half while it's being checked,
 * copper where it stopped, dark for those not reached.
 */
@Composable
internal fun ConnectionChecklist(
    results: Map<CheckStage, StageResult>,
    running: Boolean,
    modifier: Modifier = Modifier,
    /** What each of the gateway's addresses answered on its own, before the stages: home first. */
    addresses: List<AddressAnswer> = emptyList(),
    /** Whether what to do about a stage is said under it; the connect page says that in its own place. */
    fixes: Boolean = true,
    pendingNote: @Composable (CheckStage) -> String = { stringResource(Res.string.check_not_checked_yet) },
) {
    val current = if (running) CheckStage.entries.firstOrNull { it !in results } else null
    val stages = CheckStage.entries
    Column(modifier.fillMaxWidth()) {
        addresses.forEach { answer -> AddressRow(answer, home = answer.address == addresses.first().address && addresses.size > 1, fixes) }
        stages.forEachIndexed { index, stage ->
            StageRow(
                stageTitle(stage),
                results[stage],
                checking = stage == current,
                pendingNote(stage),
                step = stringResource(Res.string.check_step, index + 1, stages.size),
                fixes,
            )
        }
    }
}

/**
 * One of the gateway's addresses and what a plain probe of it said, in the same words a stage uses: it answers, it
 * answers but is not a dashboard, it is blocked, it wants a certificate, or nothing answered. Shown above the
 * stages so the address to fix is named before the check walks them.
 */
@Composable
private fun AddressRow(answer: AddressAnswer, home: Boolean, fixes: Boolean) {
    val result = answer.result
    CheckLine(
        moonOf(result, checking = false),
        spoken = null,
        detail = when (result) {
            is StageResult.Passed -> checkNoteText(result.detail)
            is StageResult.Failed -> checkNoteText(result.problem)
            is StageResult.Skipped -> checkNoteText(result.reason)
        },
        fix = (result as? StageResult.Failed)?.takeIf { fixes }?.let { checkNoteText(it.fix) },
    ) {
        Text(
            stringResource(if (home) Res.string.gateways_via_home else Res.string.gateways_via_public).replaceFirstChar { it.uppercase() },
            style = lunaRowWords,
            color = Theme[colors][text],
        )
        Text(answer.address.substringAfter("://").trimEnd('/'), style = Theme[typography][code], color = Theme[colors][textSecondary])
    }
}

/**
 * One stage: its name and what came of it. A failure says what to do under it. A stage that was never reached steps
 * back, so the one that stopped the check is the first thing read.
 */
@Composable
private fun StageRow(title: String, result: StageResult?, checking: Boolean, pendingNote: String, step: String, fixes: Boolean) {
    val reached = checking || result is StageResult.Passed || result is StageResult.Failed
    val moon = moonOf(result, checking)
    CheckLine(
        moon,
        spoken = stringResource(Res.string.check_disc, step, stringResource(moon.spoken)),
        detail = when {
            checking -> stringResource(Res.string.common_checking)
            result is StageResult.Passed -> checkNoteText(result.detail)
            result is StageResult.Failed -> checkNoteText(result.problem)
            result is StageResult.Skipped -> checkNoteText(result.reason)
            else -> pendingNote
        },
        fix = when {
            checking || !fixes -> null
            result is StageResult.Failed -> checkNoteText(result.fix)
            // A passed stage can still need something done, such as a Hermes older than Luna supports.
            result is StageResult.Passed -> result.warning?.let { checkNoteText(it) }
            else -> null
        },
    ) {
        Text(title, style = lunaRowWords, color = Theme[colors][if (reached) text else textSecondary])
    }
}

/** How a line of the check stands: how much of its moon is lit, in which light, and the word for it. */
private class CheckMoon(val lit: Float, val tone: PhaseTone, val spoken: StringResource)

private fun moonOf(result: StageResult?, checking: Boolean): CheckMoon = when {
    checking -> CheckMoon(0.5f, PhaseTone.Working, Res.string.check_state_checking)
    result is StageResult.Passed -> CheckMoon(1f, if (result.warning == null) PhaseTone.Lit else PhaseTone.NeedsYou, Res.string.check_state_passed)
    result is StageResult.Failed -> CheckMoon(1f, PhaseTone.NeedsYou, Res.string.check_state_failed)
    result is StageResult.Skipped -> CheckMoon(0f, PhaseTone.Quiet, Res.string.check_state_skipped)
    else -> CheckMoon(0f, PhaseTone.Quiet, Res.string.check_state_not_checked)
}

/**
 * A line of the check: its [moon], what it is ([head]), what came of it ([detail]) and what to do about it ([fix]).
 * [spoken] says how it stands to a screen reader; null where the words beside the moon say it themselves.
 */
@Composable
private fun CheckLine(moon: CheckMoon, spoken: String?, detail: String, fix: String?, head: @Composable () -> Unit) {
    // Level with the name beside it, however large the text is.
    val line = with(LocalDensity.current) { lunaRowWords.lineHeight.toDp() }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(LunaMarkGap)) {
        Box(Modifier.size(LunaMarkColumn, line), contentAlignment = Alignment.Center) {
            PhaseMark(moon.lit, size = 15.dp, tone = moon.tone, contentDescription = spoken)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            head()
            // What went wrong and what to do can be selected and copied on a desktop, for a bug report.
            CopyableOnDesktop { EntryHint(detail) }
            if (fix != null) FixHint(fix)
        }
    }
}

/** What to do about a stage, in the page's main ink: of all that's said here, it's what to read. */
@Composable
private fun FixHint(fix: String) {
    Column(
        Modifier.padding(top = 8.dp).fillMaxWidth().semantics(mergeDescendants = true) { },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(stringResource(Res.string.check_what_to_do), style = Theme[typography][label], color = Theme[colors][textTertiary])
        CopyableOnDesktop { Text(fix, style = Theme[typography][bodySmall], color = Theme[colors][text]) }
    }
}

/** Which address to enter, for the three usual ways of reaching a dashboard. */
@Composable
internal fun AddressGuide(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        GuideItem(stringResource(Res.string.connect_guide_local), stringResource(Res.string.connect_guide_local_detail))
        GuideItem(
            "Tailscale",
            stringResource(if (isDesktop) Res.string.connect_guide_tailscale_detail_desktop else Res.string.connect_guide_tailscale_detail),
        )
        GuideItem("HTTPS", stringResource(Res.string.connect_guide_https_detail))
    }
}

@Composable
private fun GuideItem(title: String, detail: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = Theme[typography][bodySmall].copy(fontWeight = FontWeight.Medium), color = Theme[colors][text])
        EntryHint(detail)
    }
}

/** A stage's name. */
@Composable
internal fun stageTitle(stage: CheckStage): String = stringResource(
    when (stage) {
        CheckStage.Server -> Res.string.check_stage_server
        CheckStage.SignIn -> Res.string.check_stage_sign_in
        CheckStage.Live -> Res.string.check_stage_live
    },
)

/** A line of the check in the app's language, its [CheckNote.args] filled in as they came. */
@Composable
internal fun checkNoteText(note: CheckNote): String {
    val res = when (note.kind) {
        CheckNote.Kind.ServerAnswers -> Res.string.check_server_answers
        CheckNote.Kind.ServerAnswersWithoutVersion -> Res.string.check_server_answers_without_version
        CheckNote.Kind.SignedInAs -> Res.string.check_signed_in_as
        CheckNote.Kind.LiveReady -> Res.string.check_live_ready
        CheckNote.Kind.NeedsServer -> Res.string.check_needs_server
        CheckNote.Kind.NeedsSignIn -> Res.string.check_needs_sign_in
        CheckNote.Kind.SignInExpired -> Res.string.check_sign_in_expired
        CheckNote.Kind.SignInRateLimited -> Res.string.check_sign_in_rate_limited
        CheckNote.Kind.SignInUnavailable -> Res.string.check_sign_in_unavailable
        CheckNote.Kind.SignInRefused -> Res.string.check_sign_in_refused
        CheckNote.Kind.TicketExpired -> Res.string.check_ticket_expired
        CheckNote.Kind.TicketUnavailable -> Res.string.check_ticket_unavailable
        CheckNote.Kind.RequestsRateLimited -> Res.string.check_requests_rate_limited
        CheckNote.Kind.TicketRefused -> Res.string.check_ticket_refused
        CheckNote.Kind.NeverReady -> Res.string.check_never_ready
        CheckNote.Kind.NoChatEndpoint -> Res.string.check_no_chat_endpoint
        CheckNote.Kind.ChatGuarded -> Res.string.check_chat_guarded
        CheckNote.Kind.ChatLoginRedirect -> Res.string.check_chat_login_redirect
        CheckNote.Kind.ChatRefused -> Res.string.check_chat_refused
        CheckNote.Kind.TicketRejected -> Res.string.check_ticket_rejected
        CheckNote.Kind.ChatCertRequired -> Res.string.check_chat_cert_required
        CheckNote.Kind.ChatFailed -> Res.string.check_chat_failed
        CheckNote.Kind.ServerCertRequired -> Res.string.check_server_cert_required
        CheckNote.Kind.NotHermes -> Res.string.check_not_hermes
        CheckNote.Kind.NotHermesStatus -> Res.string.check_not_hermes_status
        CheckNote.Kind.AccessTokenRefused -> Res.string.check_access_token_refused
        CheckNote.Kind.AccessBlocked -> Res.string.check_access_blocked
        CheckNote.Kind.PangolinTokenRefused -> Res.string.port4_endpoints4_pangolin_refused
        CheckNote.Kind.Unreachable -> Res.string.check_unreachable
        CheckNote.Kind.FixSignInAgain -> Res.string.check_fix_sign_in_again
        CheckNote.Kind.FixSignInPasswordOrBrowser -> Res.string.check_fix_sign_in_password_or_browser
        CheckNote.Kind.FixWaitAMinute -> Res.string.check_fix_wait_a_minute
        CheckNote.Kind.FixSignInOrUpdate -> Res.string.check_fix_sign_in_or_update
        CheckNote.Kind.FixUpdateHermesTryAgain -> Res.string.check_fix_update_hermes_try_again
        CheckNote.Kind.FixUpdateHermes -> Res.string.hermes_unsupported_version
        CheckNote.Kind.FixProxyForwardsWs -> Res.string.check_fix_proxy_forwards_ws
        CheckNote.Kind.FixAgentRunning -> Res.string.check_fix_agent_running
        CheckNote.Kind.FixExactAddress -> Res.string.check_fix_exact_address
        CheckNote.Kind.FixAccessTokenOrProxy -> Res.string.check_fix_access_token_or_proxy
        CheckNote.Kind.FixAllowUpgrades -> Res.string.check_fix_allow_upgrades
        CheckNote.Kind.FixAllowUpgradesOrRetry -> Res.string.check_fix_allow_upgrades_or_retry
        // Android picks a system-store alias; the Linux Flatpak imports a PKCS#12 file; other desktops have neither.
        CheckNote.Kind.FixClientCert -> when {
            !isDesktop -> Res.string.check_fix_client_cert
            clientCertificatesAvailable() -> Res.string.check_fix_client_cert_desktop
            else -> Res.string.check_fix_client_cert_unsupported
        }
        CheckNote.Kind.FixDashboardPort -> Res.string.check_fix_dashboard_port
        CheckNote.Kind.FixCheckAccessToken -> Res.string.check_fix_check_access_token
        CheckNote.Kind.FixAddAccessToken -> Res.string.check_fix_add_access_token
        CheckNote.Kind.FixCheckPangolinToken -> Res.string.port4_endpoints4_pangolin_fix
        CheckNote.Kind.FixLoopback -> Res.string.check_fix_loopback
        CheckNote.Kind.FixTailscale -> Res.string.check_fix_tailscale
        CheckNote.Kind.FixHttps -> Res.string.check_fix_https
        CheckNote.Kind.FixLocalNetwork -> Res.string.check_fix_local_network
        CheckNote.Kind.FixReachable -> Res.string.check_fix_reachable
        // Reaching the gateway (reach/): Android 17's local network, the round trip, certificates.
        CheckNote.Kind.LocalNetworkBlocked -> Res.string.reach_check_lnp_blocked
        CheckNote.Kind.FixAllowLocalNetwork -> Res.string.reach_check_fix_lnp
        CheckNote.Kind.LiveReadyRoundTrip -> Res.string.reach_check_live_ready_rtt
        CheckNote.Kind.CertUntrusted -> Res.string.reach_check_cert_untrusted
        CheckNote.Kind.CertChanged -> Res.string.reach_check_cert_changed
        CheckNote.Kind.FixReviewCertificate -> Res.string.reach_check_fix_cert
        CheckNote.Kind.ProxyLoginNeeded -> Res.string.port4_signin4_proxy_needed
        CheckNote.Kind.ProxyLoginRefused -> Res.string.port4_signin4_proxy_refused
        CheckNote.Kind.FixProxyLogin -> Res.string.port4_signin4_proxy_fix
    }
    return stringResource(res, *note.args.toTypedArray())
}
