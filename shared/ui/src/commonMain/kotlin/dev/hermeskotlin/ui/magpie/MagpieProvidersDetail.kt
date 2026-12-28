package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.ProvidersDetail
import dev.hermeskotlin.core.magpie.ProvidersFailureGroup
import dev.hermeskotlin.core.magpie.ProvidersItem
import dev.hermeskotlin.core.magpie.ProvidersProvider
import dev.hermeskotlin.core.magpie.ProvidersQuota
import dev.hermeskotlin.core.magpie.ProvidersUse
import dev.hermeskotlin.core.magpie.ProvidersWorst
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.core.magpie.providersFailPct
import dev.hermeskotlin.core.magpie.providersGrouped
import dev.hermeskotlin.core.magpie.providersItem
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.CopyButton
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.Status
import dev.hermeskotlin.designsystem.components.StatusDot
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.ui.admin.LunaHermesFind
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.seconds
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** How many of its models a provider's page names at first; one that serves more of them can be searched. */
private const val PROVIDER_MODELS = 8

/** From these shares of failed requests on the page says so in the ink of trouble, and from the second as something broken. */
private const val FAILS_SOME = 0.05
private const val FAILS_MANY = 0.2

/** A provider's page over the list, its accounts and latest failures read when it opens. */
@Composable
internal fun MagpieProvidersSheet(p: ProvidersProvider?, dashboardUrl: String, onDismiss: () -> Unit) {
    val quotaWords = providersQuotaWords()
    val magpie = handbookMagpie(dashboardUrl, "providers")
    HandbookSheet(
        p,
        onDismiss,
        // What is wrong with a provider is put right in Magpie, so the way there is the page's key only then.
        foot = { if (magpie != null && it.providersItem(quotaWords).wantsYou) HandbookKey(stringResource(Res.string.magpie_providers_open_magpie), magpie) },
    ) { shown ->
        val detail = rememberMagpie("providers/one", mapOf("id" to shown.id), every = 60.seconds) { it.decodeMagpie<ProvidersDetail>() }
        MagpieProvidersDetailView(shown.providersItem(quotaWords), detail.value, detail.error ?: detail.notes.firstOrNull(), dashboardUrl, onRetry = detail.retry)
    }
}

/** Whether something about a provider waits for the user: a problem, or a sign-in that has run out. Not where it's switched off. */
private val ProvidersItem.wantsYou: Boolean get() = !p.off && (problems.isNotEmpty() || p.signedOut)

/** A provider's page, drawn from [x] and its `/providers/one` reply ([detail], null while it's read). */
@Composable
internal fun MagpieProvidersDetailView(
    x: ProvidersItem,
    detail: ProvidersDetail?,
    error: String?,
    dashboardUrl: String,
    onRetry: () -> Unit = {},
) {
    val p = x.p
    val down = detail?.vendor?.takeIf { it.down }
    Column(Modifier.fillMaxWidth()) {
        LunaSheetTitle(
            p.name,
            subtitle = (providersSub(p) + listOfNotNull(providersAnswers(x))).joinToString(", ").replaceFirstChar { it.uppercase() }.ifEmpty { null },
            leading = { World(p.id, size = 44.dp, mark = providersMark(x.state)) },
        )
        HandbookLeaf {
            if (x.problems.isNotEmpty() || down != null) {
                Column(Modifier.padding(horizontal = HandbookInset).padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    x.problems.forEach { StatusDot(if (it.tone == "bad") Status.Error else Status.Warning, it.text) }
                    if (down != null) StatusDot(Status.Warning, providersVendorWords(down))
                }
            }
            if (error != null) {
                MagpieNotice(error, MagpieTone.Bad, icon = Glyphs.CloudOff) { MagpieLink(stringResource(Res.string.magpie_retry), onRetry) }
            }
            val reached = listOfNotNull(providersAccount(p), if (p.sticky) stringResource(Res.string.moon_magpieb_sticky) else null)
            if (reached.isNotEmpty()) HandbookWords(reached.joinToString(", ").replaceFirstChar { it.uppercase() })
            ProvidersAccounts(detail, failed = error != null)
            ProvidersUseLately(p, detail)
            ProvidersModels(p)
            ProvidersFailures(detail?.recentErrors.orEmpty().providersGrouped())
            Column(Modifier.padding(horizontal = HandbookInset).padding(top = 18.dp)) {
                if (p.host.isNotBlank()) HandbookCode(stringResource(Res.string.moon_admin_address), p.host)
                HandbookCode(stringResource(Res.string.moon_magpieb_magpie_id), p.id)
                val vendor = detail?.vendor
                if (vendor != null && down == null) TrafficFootnote(providersVendorWords(vendor))
                val read = detail?.modelsFetchedAt
                if (read != null) TrafficFootnote(stringResource(Res.string.magpie_providers_models_read, magpieAgo(read)).replaceFirstChar { it.uppercase() })
            }
            if (!x.wantsYou) HandbookOut(dashboardUrl, "providers", Modifier.padding(top = 6.dp))
        }
    }
}

// Accounts, and what they have left.

/** Whether every account of this [label] is switched off; an account the reply doesn't list is taken to be on. */
private fun ProvidersDetail.switchedOff(label: String): Boolean = accounts.any { it.label == label } && accounts.none { it.label == label && it.on }

/** The accounts and keys behind a provider: those with a quota and how much of it is used, then the others. */
@Composable
private fun ProvidersAccounts(detail: ProvidersDetail?, failed: Boolean) {
    val accounts = detail?.accounts.orEmpty()
    HandbookPart(
        stringResource(Res.string.magpie_providers_accounts_quota),
        line = if (accounts.isEmpty()) null else pluralStringResource(Res.plurals.moon_magpieb_accounts_on, accounts.size, accounts.count { it.on }, accounts.size),
    ) {
        when {
            detail == null && failed -> HandbookWords(stringResource(Res.string.magpie_providers_not_available))
            detail == null -> HandbookWaiting(2)
            detail.quotas.isEmpty() && accounts.isEmpty() -> HandbookWords(stringResource(Res.string.magpie_providers_no_accounts))
            else -> {
                detail.quotas.forEach { ProvidersQuotaRow(it, off = detail.switchedOff(it.label)) }
                accounts.filter { a -> detail.quotas.none { it.label == a.label } }.forEach { a ->
                    HandbookRow(
                        providersAccountName(a.label),
                        line = listOfNotNull(
                            if (a.key) stringResource(Res.string.magpie_providers_kind_key) else null,
                            a.plan.ifBlank { null },
                            stringResource(if (a.on) Res.string.moon_magpieb_account_on else Res.string.moon_magpieb_account_off),
                        ).joinToString(", "),
                        dim = !a.on,
                        mark = { HandbookMoon(if (a.on) 1f else 0f, if (a.on) PhaseTone.Lit else PhaseTone.Quiet) },
                    )
                }
            }
        }
    }
}

/** An account's shortened name as it's written, or that it is one where Magpie knows no name for it. */
@Composable
private fun providersAccountName(label: String): String {
    val name = label.removeSuffix("…").ifBlank { stringResource(Res.string.magpie_providers_account).replaceFirstChar { it.uppercase() } }
    return if (label.endsWith("…")) "$name…" else name
}

/** An account with a quota: how it stands on its moon and in words, then each window of the quota under its name. */
@Composable
private fun ProvidersQuotaRow(q: ProvidersQuota, off: Boolean) {
    val broken = !q.error.isNullOrBlank()
    val served = q.lastServedAt
    val balance = q.balance
    HandbookRow(
        providersAccountName(q.label),
        line = listOfNotNull(
            q.plan.ifBlank { null },
            if (off) stringResource(Res.string.moon_magpieb_account_off) else null,
            if (q.serving) stringResource(Res.string.moon_magpieb_answering_now) else null,
            if (served != null) stringResource(Res.string.magpie_providers_used_ago, magpieAgo(served)) else null,
            if (balance.isNullOrBlank()) null else stringResource(Res.string.moon_magpieb_balance, balance.replace(" · ", ", ")),
        ).joinToString(", ").ifEmpty { null },
        lines = 4,
        trouble = if (broken) q.error else null,
        dim = off,
        mark = {
            when {
                off -> HandbookMoon(0f, PhaseTone.Quiet)
                broken -> HandbookMoon(1f, PhaseTone.NeedsYou)
                q.serving -> HandbookMoon(0.5f, PhaseTone.Working)
                else -> HandbookMoon(1f)
            }
        },
    )
    if (q.windows.isNotEmpty()) {
        Column(Modifier.padding(start = HandbookInset + LunaMarkColumn + LunaMarkGap, end = HandbookInset, bottom = 6.dp)) {
            q.windows.forEach { ProvidersWindow(it) }
        }
    }
}

/** One window of a quota: how much of it is used and when it starts again. */
@Composable
private fun ProvidersWindow(w: ProvidersWorst) {
    val used = w.used
    val reset = w.resetsAt
    HandbookUsed(
        w.name.ifBlank { stringResource(Res.string.magpie_providers_quota) },
        when {
            w.unlimited -> stringResource(Res.string.magpie_quotas_unlimited)
            used != null -> "${used.roundToLong()}%"
            else -> "—"
        },
        used = if (used == null || w.unlimited) null else used / 100,
        tone = if (used == null || w.unlimited) MagpieTone.Neutral else quotasTone(used),
        line = listOfNotNull(
            if (w.stale) stringResource(Res.string.magpie_quotas_not_read) else null,
            if (reset != null) stringResource(Res.string.magpie_quotas_resets, magpieUntil(reset)) else null,
        ).joinToString(", ").ifEmpty { null },
    )
}

// What it did lately.

/** The provider's last 30 days: Hermes's requests and every app's, how fast it answers and what it's busy with. */
@Composable
private fun ProvidersUseLately(p: ProvidersProvider, detail: ProvidersDetail?) {
    HandbookPart(stringResource(Res.string.magpie_providers_last30)) {
        ProvidersUseRow(stringResource(Res.string.magpie_providers_hermes), p.hermes)
        ProvidersUseRow(stringResource(Res.string.magpie_providers_every_app), p.gateway)
        Column(Modifier.padding(horizontal = HandbookInset).padding(top = 4.dp)) {
            MagpieKeyValue(stringResource(Res.string.magpie_providers_first_token), magpieDuration(p.speed?.ttftMs))
            MagpieKeyValue(stringResource(Res.string.magpie_providers_output_speed), trafficTps(p.speed?.tps))
            val lanes = detail?.lanes.orEmpty()
            if (lanes.isEmpty()) MagpieKeyValue(stringResource(Res.string.magpie_providers_lanes), stringResource(Res.string.magpie_providers_idle))
            // One line each, so that a provider with many of them doesn't lose the last.
            lanes.forEachIndexed { i, lane ->
                MagpieKeyValue(
                    if (i == 0) stringResource(Res.string.magpie_providers_lanes) else "",
                    listOfNotNull(
                        if (lane.limit > 0) stringResource(Res.string.moon_magpieb_busy_of, lane.busy, lane.limit) else stringResource(Res.string.magpie_providers_busy, lane.busy),
                        if (lane.waiting > 0) stringResource(Res.string.magpie_providers_waiting, lane.waiting) else null,
                    ).joinToString(", "),
                )
            }
            MagpieKeyValue(stringResource(Res.string.magpie_providers_last_served), magpieAgo(detail?.lastServedAt))
        }
    }
}

@Composable
private fun ProvidersUseRow(who: String, u: ProvidersUse?) {
    val failed = u?.failRate ?: 0.0
    val share = stringResource(Res.string.moon_magpieb_failed_share, providersFailPct(u))
    HandbookRow(
        who,
        figure = magpieCount(u?.calls ?: 0L),
        line = if (u == null) {
            stringResource(Res.string.magpie_providers_no_requests)
        } else {
            listOfNotNull(magpieUsd(u.cost), stringResource(Res.string.magpie_routing_tokens_n, magpieCount(u.tokens)), share.takeIf { failed < FAILS_SOME }).joinToString(", ")
        },
        trouble = share.takeIf { failed >= FAILS_SOME },
        waits = failed < FAILS_MANY,
    )
}

// What it serves.

/** The provider's chat models by the ids they're asked for with, to copy one or all of them. */
@Composable
private fun ProvidersModels(p: ProvidersProvider) {
    val ids = remember(p.modelIds) { p.modelIds.sortedBy { it.lowercase() } }
    val others = p.mediaModels.map { (kind, n) -> "${providersMediaLabel(kind)} $n" }.joinToString(", ")
    HandbookPart(
        stringResource(Res.string.magpie_providers_models),
        count = p.chatModels.takeIf { it > 0 },
        end = if (ids.isEmpty()) null else ({ CopyButton(ids.joinToString("\n"), visibleLabel = stringResource(Res.string.magpie_providers_copy_all)) }),
    ) {
        if (ids.isEmpty()) {
            HandbookWords(
                stringResource(
                    when {
                        (p.models["none"] ?: 0) > 0 -> Res.string.magpie_providers_models_usage_only_long
                        p.mediaModels.isNotEmpty() -> Res.string.moon_magpieb_providers_no_chat
                        else -> Res.string.magpie_providers_models_none_long
                    },
                ),
            )
        } else {
            var all by remember(p.id) { mutableStateOf(false) }
            val search = rememberTextFieldState()
            val needle = search.text.toString().trim()
            val found = remember(ids, needle) { if (needle.isEmpty()) ids else ids.filter { it.contains(needle, ignoreCase = true) } }
            if (ids.size > PROVIDER_MODELS) LunaHermesFind(search, stringResource(Res.string.magpie_providers_filter_models), Modifier.padding(vertical = 4.dp))
            Column(Modifier.padding(horizontal = HandbookInset)) {
                (if (all || needle.isNotEmpty()) found else found.take(PROVIDER_MODELS)).forEach { HandbookCode(null, it) }
            }
            if (found.isEmpty()) HandbookWords(stringResource(Res.string.magpie_providers_no_model_match, needle))
            if (needle.isEmpty() && ids.size > PROVIDER_MODELS) HandbookMore(all, ids.size) { all = !all }
        }
        if (p.modelIdsMore > 0) HandbookWords(stringResource(Res.string.magpie_providers_models_more, p.modelIdsMore), ink = Theme[colors][textTertiary])
        if (others.isNotEmpty()) HandbookWords(stringResource(Res.string.moon_magpieb_providers_other_kinds, others), ink = Theme[colors][textTertiary])
    }
}

/** The latest requests that failed here, those that failed alike in one line. */
@Composable
private fun ProvidersFailures(failures: List<ProvidersFailureGroup>) {
    if (failures.isEmpty()) return
    HandbookPart(stringResource(Res.string.moon_magpieb_latest_failures), line = stringResource(Res.string.moon_magpieb_from_every_app)) {
        failures.forEach { e ->
            val at = e.t
            val status = e.status.ifBlank { stringResource(Res.string.magpie_providers_failed_word) }.replaceFirstChar { it.uppercase() }
            HandbookRow(
                if (e.count > 1) "$status, " + pluralStringResource(Res.plurals.moon_magpieb_times, e.count, e.count) else status,
                line = listOf(
                    e.text.ifBlank { stringResource(Res.string.magpie_providers_no_reason) },
                    (e.models + e.app).filter { it.isNotBlank() }.joinToString(", "),
                ).filter { it.isNotEmpty() }.joinToString("\n"),
                lines = 8,
                stamp = at?.let { magpieAgo(it) },
            )
        }
    }
}
