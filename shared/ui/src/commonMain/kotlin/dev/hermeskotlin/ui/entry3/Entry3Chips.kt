package dev.hermeskotlin.ui.entry3

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.ComposeDraft
import dev.hermeskotlin.core.chat.DraftStart
import dev.hermeskotlin.core.entry3.Entry3ShareAction
import dev.hermeskotlin.core.entry3.entry3ShareMessage
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.SectionLabel
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.icons.AlarmClock
import dev.hermeskotlin.designsystem.icons.Brain
import dev.hermeskotlin.designsystem.icons.Eye
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Lightbulb
import dev.hermeskotlin.designsystem.icons.ListTodo
import dev.hermeskotlin.designsystem.icons.Reply
import dev.hermeskotlin.designsystem.icons.ScrollText
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.AppViewModel
import dev.hermeskotlin.ui.assistant.ScreenCapture
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** The app's settings when Koin has them (the app), else none (previews, tests): rows that need them hide. */
@Composable
internal fun rememberEntry3Settings(): AppSettings? {
    val store = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<SettingsStore>() }.getOrNull() } ?: return null
    val settings by store.settings.collectAsState()
    return settings
}

/** A share's one-tap action (R3-15-9, R3-17-13): what was shared goes at once, after its instruction, in a new chat. */
fun entry3ShareQuick(app: AppViewModel, action: Entry3ShareAction) {
    val draft = app.sharePicker.value ?: return
    val quick = entry3QuickDraft(draft, action)
    if (quick.start != DraftStart.Send) return
    app.dismissShare()
    app.newChat(quick)
}

/** [draft] with [action]'s instruction on top, sent once its new chat is connected. */
fun entry3QuickDraft(draft: ComposeDraft, action: Entry3ShareAction): ComposeDraft = ComposeDraft(
    text = entry3ShareMessage(action, draft.text, draft.attachments.size),
    attachments = draft.attachments,
    notice = draft.notice,
    start = if (draft.canQuickShare()) DraftStart.Send else null,
)

// Do not send the successful part of a multi-file share without letting the user see the failure first.
private fun ComposeDraft.canQuickShare() = notice.isNullOrBlank() && (!text.isNullOrBlank() || attachments.isNotEmpty())

@Composable
internal fun ShareActionsForDraft(draft: ComposeDraft, onAction: (Entry3ShareAction) -> Unit) {
    draft.notice?.takeIf { it.isNotBlank() }?.let {
        Text(it, modifier = Modifier.padding(horizontal = SheetGutter, vertical = 8.dp), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
    }
    if (draft.canQuickShare()) Entry3ShareActionsRow(onAction)
}

private val SHARE_LABELS: Map<Entry3ShareAction, StringResource> = mapOf(
    Entry3ShareAction.Summarize to Res.string.ea3_share_summarize,
    Entry3ShareAction.Related to Res.string.ea3_share_related,
    Entry3ShareAction.Task to Res.string.ea3_share_task,
    Entry3ShareAction.Remind to Res.string.ea3_share_remind,
    Entry3ShareAction.Watch to Res.string.ea3_share_watch,
    Entry3ShareAction.Remember to Res.string.ea3_share_remember,
)

private fun shareGlyph(action: Entry3ShareAction): ImageVector = when (action) {
    Entry3ShareAction.Summarize -> Glyphs.ScrollText
    Entry3ShareAction.Related -> Glyphs.Search
    Entry3ShareAction.Task -> Glyphs.ListTodo
    Entry3ShareAction.Remind -> Glyphs.AlarmClock
    Entry3ShareAction.Watch -> Glyphs.Eye
    Entry3ShareAction.Remember -> Glyphs.Brain
}

/**
 * The share sheet's actions, above its chats: each sends the share at once in a new chat (a paid turn, as any message).
 * Hidden while Settings › Triggers and shortcuts › Share actions is off.
 */
@Composable
fun Entry3ShareActionsRow(onAction: (Entry3ShareAction) -> Unit) {
    val settings = rememberEntry3Settings() ?: return
    if (!settings.entryAutomation3.shareQuickActions) return
    SectionLabel(stringResource(Res.string.ea3_share_actions_label), Modifier.padding(horizontal = SheetGutter, vertical = 4.dp))
    QuickActionGrid(
        Entry3ShareAction.entries.map { action -> QuickAction(shareGlyph(action), stringResource(SHARE_LABELS.getValue(action))) { onAction(action) } },
        Modifier.padding(bottom = 12.dp),
    )
}

/** What the assistant panel can ask about the screen without a word typed (R3-3-10); the screen goes with it. */
enum class Entry3PanelPrompt(val prompt: String) {
    Summarize("Summarize what's on my screen."),
    Explain("Explain what's on my screen in plain words."),
    Reply("Help me reply to what's on my screen: draft a short reply I can paste, in the same language."),
}

/**
 * Whether the panel offers its three prompts: a screen came through, nothing has been asked in the chat yet, and Settings ›
 * Triggers and shortcuts has them on.
 */
internal fun entry3OffersPrompts(settings: AppSettings, chat: ChatState, screen: ScreenCapture, connected: Boolean): Boolean =
    settings.entryAutomation3.panelChips && connected && !chat.hasConversation && (screen.items.isNotEmpty() || screen.screenshot != null)

/** Summarize, Explain this and Help me reply, one under the other as a sheet's rows are; each hands its prompt to [onAsk]. */
@Composable
internal fun Entry3PanelPrompts(onAsk: (String) -> Unit) {
    Entry3PanelPrompt.entries.forEach { ask ->
        SheetAction(
            stringResource(
                when (ask) {
                    Entry3PanelPrompt.Summarize -> Res.string.ea3_chip_summarize
                    Entry3PanelPrompt.Explain -> Res.string.ea3_chip_explain
                    Entry3PanelPrompt.Reply -> Res.string.ea3_chip_reply
                },
            ),
            icon = when (ask) {
                Entry3PanelPrompt.Summarize -> Glyphs.ScrollText
                Entry3PanelPrompt.Explain -> Glyphs.Lightbulb
                Entry3PanelPrompt.Reply -> Glyphs.Reply
            },
            onClick = { onAsk(ask.prompt) },
        )
    }
}

/** What a prompt does in the panel: its words in the composer, the screen taken along, sent. */
internal fun entry3AskAboutScreen(composer: TextFieldState, includeScreen: (Boolean) -> Unit, send: () -> Unit, prompt: String) {
    composer.setTextAndPlaceCursorAtEnd(prompt)
    includeScreen(true)
    send()
}
