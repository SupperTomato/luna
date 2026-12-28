package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.replycards.ChatPullRequest
import dev.hermeskotlin.core.replycards.PullRequestStatus
import dev.hermeskotlin.core.replycards.ReplyCardsPrApi
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.icons.GitMerge
import dev.hermeskotlin.designsystem.icons.GitPullRequest
import dev.hermeskotlin.designsystem.icons.GitPullRequestClosed
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.TriangleAlert
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.proactive.LocalProactiveChat
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** How often the card reads the pull request again while its chat is on screen. */
private const val PR_REFRESH_MS = 90_000L

/**
 * A coding chat's pull request, under its newest reply (Settings › Chat › Pull-request card; off by default): its title,
 * state, size and branches, how its checks stand (with the kyllene-reply-cards plugin), Open on GitHub, Ask the bot to fix
 * the checks or to merge (each a confirm that says it starts a paid turn, merge with a risk warning; or Put in composer),
 * a manual mark as closed, which puts the card away, and the chat's other open pull requests. Read only while the chat is
 * on screen and the app in front, never in the background.
 */
@Composable
internal fun PullRequestCard(last: Boolean) {
    if (!last || !LocalAppSettings.current.replyCards.pullRequestCard) return
    val host = LocalReplyCardsHost.current ?: return
    val folder = host.workingFolder ?: return
    val chat = LocalProactiveChat.current ?: return
    val api = remember { runCatching { org.koin.mp.KoinPlatform.getKoinOrNull()?.getOrNull<ReplyCardsPrApi>() }.getOrNull() } ?: return
    var status by remember(chat.gateway, folder) { mutableStateOf<PullRequestStatus?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(chat.gateway, folder, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                status = api.status(chat.gateway, folder)
                delay(PR_REFRESH_MS)
            }
        }
    }
    var closedMark by rememberSaveable(chat.sessionId) { mutableStateOf(-1) }
    when (val s = status) {
        null, is PullRequestStatus.NoPullRequest, PullRequestStatus.NotARepository, is PullRequestStatus.Failed -> return
        PullRequestStatus.GitHubNotReady -> return CardQuiet(stringResource(Res.string.rcards_pr_gh_missing), color = Theme[colors][textTertiary])
        PullRequestStatus.Unsupported -> return CardQuiet(stringResource(Res.string.rcards_pr_unsupported), color = Theme[colors][textTertiary])
        is PullRequestStatus.Found -> if (s.pr.number != closedMark) PullRequestView(s, host, chat.bot, onClosed = { closedMark = s.pr.number })
    }
}

private enum class PrAsk { Fix, Merge }

@Composable
private fun PullRequestView(found: PullRequestStatus.Found, host: ReplyCardsHost, bot: String?, onClosed: () -> Unit) {
    val pr = found.pr
    val uris = LocalUriHandler.current
    val open: (String) -> Unit = { url -> runCatching { uris.openUri(url) } }
    var asking by remember { mutableStateOf<PrAsk?>(null) }
    val botName = bot ?: stringResource(Res.string.rcards_pr_the_bot)
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(Theme[radii][radiusMedium])).padding(bottom = ReplyCardPadding)) {
        Row(Modifier.padding(start = ReplyCardPadding, end = 2.dp, top = 2.dp)) {
            // Its first line stands on the middle of the key beside it.
            PullRequestHead(pr, Modifier.weight(1f).padding(top = 4.dp))
            IconButton(Glyphs.X, contentDescription = stringResource(Res.string.moon_cards_pr_mark_closed), onClick = onClosed, tint = Theme[colors][textTertiary], iconSize = 18.dp)
        }
        Column(Modifier.padding(horizontal = ReplyCardPadding)) {
            ChecksRow(pr.checks)
            CardKeys(Modifier.padding(top = 6.dp)) {
                Button(stringResource(Res.string.rcards_pr_open_github), onClick = { open(pr.url) }, size = ButtonSize.Small, variant = ButtonVariant.Secondary)
                if (pr.open && (pr.checks?.failed ?: 0) > 0) Button(stringResource(Res.string.rcards_pr_ask_fix, botName), onClick = { asking = PrAsk.Fix }, size = ButtonSize.Small, variant = ButtonVariant.Secondary)
                if (pr.state == "open") Button(stringResource(Res.string.rcards_pr_ask_merge, botName), onClick = { asking = PrAsk.Merge }, size = ButtonSize.Small, variant = ButtonVariant.Secondary)
            }
            if (found.others.isNotEmpty()) OtherPullRequests(found.others.take(5), onOpen = { open(it.url) })
        }
    }
    asking?.let { ask -> AskDialog(ask, pr, botName, host, onDone = { asking = null }) }
}

/** What it is and where it stands: its title, its state and size in words, and under them its number and branches. */
@Composable
private fun PullRequestHead(pr: ChatPullRequest, modifier: Modifier) {
    val (icon, state) = when (pr.state) {
        "merged" -> Glyphs.GitMerge to stringResource(Res.string.rcards_pr_merged)
        "closed" -> Glyphs.GitPullRequestClosed to stringResource(Res.string.rcards_pr_closed)
        "draft" -> Glyphs.GitPullRequest to stringResource(Res.string.rcards_pr_draft)
        else -> Glyphs.GitPullRequest to stringResource(Res.string.rcards_pr_open)
    }
    val number = "#${pr.number}"
    CardRow(
        pr.title.ifEmpty { number },
        modifier,
        detail = listOfNotNull(
            state,
            pr.changedFiles?.let { stringResource(Res.string.rcards_pr_files, it) },
            changedLines(pr.additions ?: 0, pr.deletions ?: 0).takeIf { it.isNotEmpty() },
        ).joinToString(", "),
        note = listOfNotNull(
            if (pr.repo.isEmpty()) number else stringResource(Res.string.moon_cards_pr_in, number, pr.repo),
            if (pr.baseRef.isEmpty()) pr.headRef.takeIf { it.isNotEmpty() } else if (pr.headRef.isEmpty()) pr.baseRef else stringResource(Res.string.moon_cards_pr_into, pr.headRef, pr.baseRef),
        ).joinToString(", "),
        mark = { CardMark(icon, tint = Theme[colors][if (pr.open || pr.state == "merged") accentText else textTertiary]) },
    )
}

/** How the checks stand, with the names of those that failed. Without the gateway's plugin, what shows them. */
@Composable
private fun ChecksRow(checks: ChatPullRequest.Checks?) {
    if (checks == null) {
        CardQuiet(stringResource(Res.string.rcards_pr_checks_need_plugin), Modifier.padding(start = CardMarkColumn + CardMarkGap, bottom = 6.dp), color = Theme[colors][textTertiary])
        return
    }
    if (checks.total == 0) return
    val allPassed = checks.passed > 0 && checks.failed == 0 && checks.pending == 0
    CardRow(
        if (allPassed) pluralStringResource(Res.plurals.moon_cards_checks_passed, checks.passed, checks.passed)
        else stringResource(Res.string.rcards_pr_checks, checks.passed, checks.failed, checks.pending),
        detail = checks.failing.joinToString(", "),
        mark = {
            when {
                checks.failed > 0 -> UnstyledIcon(Glyphs.TriangleAlert, contentDescription = null, tint = Theme[colors][danger], modifier = Modifier.size(CardRailMark))
                checks.pending > 0 -> PhaseMark(0.5f, size = CardRailMark, tone = PhaseTone.Working)
                else -> PhaseMark(if (allPassed) 1f else 0f, size = CardRailMark)
            }
        },
    )
}

/** The author's other open ones, folded: a row each that opens it. */
@Composable
private fun OtherPullRequests(others: List<ChatPullRequest>, onOpen: (ChatPullRequest) -> Unit) {
    var shown by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.padding(top = 12.dp).foldsGently()) {
        CardHairline()
        CardFoldKey(stringResource(Res.string.rcards_pr_others), shown, end = "${others.size}") { shown = !shown }
        if (shown) others.forEach { other ->
            CardRow(other.title.ifEmpty { "#${other.number}" }, end = { CardCaption("#${other.number}", lines = 1) }, onClick = { onOpen(other) })
        }
    }
}

/** Asks before anything is sent: what it does, and the very words that would go out, in the voice of who says them. */
@Composable
private fun AskDialog(ask: PrAsk, pr: ChatPullRequest, botName: String, host: ReplyCardsHost, onDone: () -> Unit) {
    val message = when (ask) {
        PrAsk.Fix -> stringResource(Res.string.rcards_pr_fix_message, pr.number, pr.checks?.failing?.joinToString(", ").orEmpty().ifEmpty { "—" })
        PrAsk.Merge -> stringResource(Res.string.rcards_pr_merge_message, pr.number)
    }
    Dialog(
        visible = true,
        onDismissRequest = onDone,
        title = stringResource(if (ask == PrAsk.Fix) Res.string.rcards_pr_ask_fix else Res.string.rcards_pr_ask_merge, botName),
        message = stringResource(if (ask == PrAsk.Merge) Res.string.rcards_pr_merge_warning else Res.string.rcards_pr_paid_turn),
        actions = {
            Button(stringResource(Res.string.rcards_cancel), onClick = onDone, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.rcards_pr_to_composer), onClick = { onDone(); host.compose(message) }, variant = ButtonVariant.Ghost)
            val send = host.send
            if (send != null) Button(stringResource(Res.string.rcards_pr_send), onClick = { onDone(); send(message) }, variant = if (ask == PrAsk.Merge) ButtonVariant.Danger else ButtonVariant.Primary)
        },
    ) {
        Text(message, style = Theme[typography][section], color = Theme[colors][text])
    }
}
