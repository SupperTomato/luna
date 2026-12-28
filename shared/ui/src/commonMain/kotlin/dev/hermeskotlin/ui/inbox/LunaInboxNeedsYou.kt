package dev.hermeskotlin.ui.inbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.approvals3.Approvals3Requests
import dev.hermeskotlin.core.approvals3.Approvals3Waiting
import dev.hermeskotlin.core.chat.ApprovalChoice
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.ClarifyQuestion
import dev.hermeskotlin.core.chat.InputAnswers
import dev.hermeskotlin.core.chat.InputRequest
import dev.hermeskotlin.core.chat.SessionWatcher
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.approvals3.Approvals3SlideToApprove
import dev.hermeskotlin.ui.approvals3.approvals3Koin
import dev.hermeskotlin.ui.approvals3.rememberApprovals3Allow
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.stringResource

/** One request waiting on the user, as the top of the Inbox shows it: an approval's command, or a question. */
internal data class LunaNeedsYouItem(
    val id: String,
    val chatTitle: String,
    val chatId: String?,
    val profile: String?,
    val approval: Boolean,
    /** The command an approval would run, when it names one. */
    val command: String? = null,
    /** What the approval is for, or the question asked. */
    val detail: String? = null,
    /** The question to answer where it stands; null for one that is only answered in its chat ([answeredHere]). */
    val ask: InputRequest.Clarify? = null,
) {
    companion object {
        /** [waiting] as a pane, or null for a request the Inbox doesn't answer (a password stays in its chat). */
        fun of(waiting: Approvals3Waiting): LunaNeedsYouItem? = when (val r = waiting.request) {
            is InputRequest.Approval -> LunaNeedsYouItem(
                r.id, waiting.title, waiting.chatId, waiting.profile, approval = true,
                command = r.command.takeIf { it.isNotBlank() },
                detail = r.description.takeIf { it.isNotBlank() && it != r.command },
            )
            is InputRequest.Clarify -> LunaNeedsYouItem(
                r.id, waiting.title, waiting.chatId, waiting.profile, approval = false,
                detail = r.questions.firstOrNull()?.question?.takeIf { it.isNotBlank() },
                ask = r.takeIf { it.answeredHere },
            )
            else -> null
        }
    }
}

/**
 * Whether the Inbox can take the answer itself: to one question whose choices are short enough to be read whole on a key.
 * Several are one form, sent together, and long choices want a line each: their chat has both.
 */
internal val InputRequest.Clarify.answeredHere: Boolean
    get() = questions.singleOrNull()?.let { one -> one.question.isNotBlank() && one.choices.all { it.length <= if (one.multiSelect) CHIP_CHARS else KEY_CHARS } } == true

/** What a choice may have to fit whole on a key's two lines, or on a chip's one, on a narrow phone. */
private const val KEY_CHARS = 56
private const val CHIP_CHARS = 30

/**
 * What waits on the user in a chat on this gateway: every approval and question ([Approvals3Requests]), read again
 * whenever the open chat's or a followed chat's requests change. Empty where the app has no chats to watch (previews,
 * tests).
 */
@Composable
internal fun rememberLunaNeedsYouItems(): List<LunaNeedsYouItem> {
    val requests = remember { approvals3Koin<Approvals3Requests>() } ?: return emptyList()
    // What the requests are read from, collected only to read them again when one moves: the open chat's own, and
    // those of the running chats the phone follows.
    val watched = remember { approvals3Koin<SessionWatcher>() }?.chats?.collectAsState()?.value
    val open = remember { approvals3Koin<ChatHost>() }?.session?.collectAsState()?.value
    val openRequests = open?.state?.collectAsState()?.value?.inputRequests
    return remember(watched, open, openRequests) {
        runCatching { requests.waiting().mapNotNull(LunaNeedsYouItem::of) }.getOrDefault(emptyList())
    }
}

/**
 * The chats' requests at the top of the Inbox, a pane each, answered where they stand: an approval with Deny or Allow once,
 * through the same checks as in the chat (the fingerprint and the slider when they're on), a question with one of its
 * choices or words of one's own. [onOpenChat] opens the chat one is from, by its id, title and profile. With [lead] the
 * first of them is the page's first.
 */
@Composable
internal fun LunaInboxNeedsYou(items: List<LunaNeedsYouItem>, lead: Boolean, onOpenChat: (chatId: String, title: String, profile: String?) -> Unit) {
    val requests = remember { approvals3Koin<Approvals3Requests>() }
    val allow = rememberApprovals3Allow()
    val scope = rememberCoroutineScope()
    val slide = LocalAppSettings.current.approvals3.slideToApprove
    LunaFolding(items, { it.id }) { item, leaving ->
        var sending by remember { mutableStateOf(false) }
        var failed by remember { mutableStateOf(false) }
        fun send(answer: JsonObject) {
            val to = requests ?: return
            sending = true
            scope.launch {
                failed = !to.answer(item.id, answer)
                sending = false
            }
        }
        fun decide(choice: ApprovalChoice) {
            if (requests != null) allow(choice) { send(InputAnswers.approval(choice)) }
        }
        LunaNeedsYouCard(
            item,
            modifier = Modifier.padding(top = LunaAskAir),
            lead = lead && item.id == items.firstOrNull()?.id,
            sending = sending || leaving,
            failed = failed && !leaving,
            slide = slide,
            onDeny = { decide(ApprovalChoice.Deny) },
            onAllow = { decide(ApprovalChoice.Once) },
            onAnswer = { answer -> item.ask?.let { send(InputAnswers.clarify(it, listOf(answer))) } },
            onOpen = item.chatId?.let { id -> { onOpenChat(id, item.chatTitle, item.profile) } },
        )
    }
}

/** Between two panes that wait for the user. */
internal val LunaAskAir = 10.dp

/**
 * One request of a chat on its pane: what it asks as the title, the chat it is in, the command in its well, and the
 * answers. The [lead]ing one's likely answer is the page's one lit key. A question that can't be answered here has one
 * key, to its chat; one that can has the chat behind its head instead ([onOpen], null when its chat isn't known).
 */
@Composable
internal fun LunaNeedsYouCard(
    item: LunaNeedsYouItem,
    onDeny: () -> Unit,
    onAllow: () -> Unit,
    onOpen: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onAnswer: (List<String>) -> Unit = {},
    lead: Boolean = true,
    sending: Boolean = false,
    failed: Boolean = false,
    slide: Boolean = false,
) {
    val question = item.ask?.questions?.singleOrNull()
    LunaAskPane(
        title = item.detail?.replaceFirstChar { it.uppercase() } ?: stringResource(if (item.approval) Res.string.luna_inbox_wants_to_run else Res.string.luna_inbox_has_question),
        where = listOfNotNull(item.chatTitle.takeIf { it.isNotBlank() }, item.profile?.let(::push4BotLabel)).joinToString(", "),
        face = { World(item.chatId ?: item.chatTitle, size = LunaAskFace) },
        modifier = modifier,
        lead = lead,
        onOpen = onOpen.takeIf { question != null },
    ) {
        item.command?.let { LunaCommandWell(it) }
        // Which key was pressed, for the one that turns while the answer is on its way.
        var pressed by remember(item.id) { mutableStateOf(ApprovalChoice.Once) }
        when {
            question != null -> LunaQuestionKeys(question, lead, sending, onAnswer)
            item.approval -> {
                if (slide) Approvals3SlideToApprove(enabled = !sending, onApprove = onAllow)
                LunaAskKeys {
                    val deny = stringResource(Res.string.common_deny)
                    val refuse = {
                        pressed = ApprovalChoice.Deny
                        onDeny()
                    }
                    if (slide) {
                        LunaAskKey(deny, refuse, enabled = !sending, loading = sending && pressed == ApprovalChoice.Deny)
                    } else {
                        LunaVerdictKeys(
                            allow = stringResource(Res.string.chat_approval_once),
                            deny = deny,
                            onAllow = {
                                pressed = ApprovalChoice.Once
                                onAllow()
                            },
                            onDeny = refuse,
                            lit = lead,
                            enabled = !sending,
                            allowing = sending && pressed == ApprovalChoice.Once,
                            denying = sending && pressed == ApprovalChoice.Deny,
                        )
                    }
                    if (onOpen != null) LunaAskKey(stringResource(Res.string.sessions_open), onOpen)
                }
            }
            onOpen != null -> LunaAskKeys { LunaAskKey(stringResource(Res.string.luna_inbox_answer), onOpen, lit = lead) }
        }
        if (failed) Text(stringResource(Res.string.approvals3_board_failed), style = Theme[typography][bodySmall], color = Theme[colors][danger])
    }
}

/**
 * The answers to one [question]: its choices as keys, the one pressed being the answer, or as chips and a Send where
 * several may be picked; and a field for one's own words, which a question with choices opens on a key.
 */
@Composable
private fun LunaQuestionKeys(question: ClarifyQuestion, lead: Boolean, sending: Boolean, onAnswer: (List<String>) -> Unit) {
    val own = rememberTextFieldState()
    var typing by rememberSaveable { mutableStateOf(question.choices.isEmpty()) }
    val picked = remember { mutableStateListOf<String>() }
    var sent by remember { mutableStateOf<String?>(null) }
    val typed = own.text.toString().trim().takeIf { typing && it.isNotEmpty() }
    val answer = question.choices.filter { it in picked } + listOfNotNull(typed)
    val send = {
        if (answer.isNotEmpty() && !sending) {
            sent = null
            onAnswer(answer)
        }
    }
    if (question.choices.isNotEmpty()) LunaAskKeys {
        for (choice in question.choices) {
            if (question.multiSelect) {
                Chip(choice, selected = choice in picked, onClick = { if (!picked.remove(choice)) picked.add(choice) })
            } else {
                LunaAskKey(
                    choice,
                    onClick = {
                        sent = choice
                        onAnswer(listOf(choice))
                    },
                    enabled = !sending,
                    loading = sending && sent == choice,
                )
            }
        }
        if (!typing) LunaAskKey(stringResource(Res.string.moon_feed_type_answer), onClick = { typing = true }, enabled = !sending)
    }
    if (typing || question.multiSelect) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (typing) {
            val field = remember { FocusRequester() }
            // Only for the one who asked for it: a question that has nothing but the field mustn't bring up the keyboard by itself.
            if (question.choices.isNotEmpty()) LaunchedEffect(Unit) { field.requestFocus() }
            TextField(
                own,
                placeholder = stringResource(Res.string.chat_clarify_answer),
                enabled = !sending,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                onKeyboardAction = { send() },
                focusRequester = field,
            )
        }
        LunaAskKeys {
            LunaAskKey(stringResource(Res.string.chat_send), send, enabled = answer.isNotEmpty() && !sending, loading = sending && sent == null, lit = lead)
        }
    }
}
