package dev.hermeskotlin.ui.inbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.inbox.InboxRun
import dev.hermeskotlin.core.inbox.keepLineBreaks
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.proactive.ProactiveInboxReport
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * One run in full, a page to read: whose it is and when in the head, what it said as Markdown on the page's margin, and
 * at its end what one can do with it: ask about it in a new chat with the report attached ([onAsk]), go on in the run's
 * own chat ([onContinue], null when the gateway didn't say which it was), or copy it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RunView(
    run: InboxRun,
    name: String,
    loading: Boolean,
    note: RunNote?,
    onBack: () -> Unit,
    /** A whole report being fetched for [onAsk] or [onCopy], this one's or one asked for from the list. */
    fetching: ReportFetch? = null,
    onAsk: () -> Unit = {},
    onContinue: (() -> Unit)? = null,
    onCopy: () -> Unit = {},
) {
    // One fetch at a time: while one runs, a tap here would do nothing.
    val busy = fetching != null
    val asking = fetching != null && fetching.key == run.key && fetching.ask
    LunaPageHead(name, onBack = onBack, subtitle = runWhen(run), large = false)
    Column(Modifier.fillMaxSize().verticalScrollWithBar().padding(lunaFeedPadding()).padding(horizontal = LunaFeedInset), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // A line of a book is not as long as a desktop's pane is wide.
        Column(Modifier.widthIn(max = READING_WIDTH).fillMaxWidth()) {
            // Task lines as checkboxes, ticked back into the note the report names (ui/proactive/ProactiveTaskReport.kt).
            if (loading && run.text.isEmpty()) ReportOnItsWay() else ProactiveInboxReport(run) {
                MarkdownText(remember(run) { keepLineBreaks(run.reads()) })
            }
        }
        if (note != null) {
            Text(
                stringResource(
                    when (note) {
                        RunNote.Offline -> if (isDesktop) Res.string.inbox_note_offline_computer else Res.string.inbox_note_offline_phone
                        RunNote.Gone -> if (isDesktop) Res.string.inbox_note_gone_computer else Res.string.inbox_note_gone_phone
                        RunNote.Failed -> if (isDesktop) Res.string.inbox_note_failed_computer else Res.string.inbox_note_failed_phone
                    },
                ),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
                modifier = Modifier.widthIn(max = READING_WIDTH),
            )
        }
        // On a narrow page the second key goes under the first, rather than its label breaking over two lines.
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Copy's fetch disables it too, but only Ask's turns it: no chat is on its way for a copy.
            Button(stringResource(Res.string.inbox_ask_about_this), onClick = onAsk, loading = asking, enabled = !busy)
            if (onContinue != null) Button(stringResource(runChatLabel(run)), onClick = onContinue, variant = ButtonVariant.Secondary, enabled = !busy)
            Button(stringResource(Res.string.inbox_copy_report), onClick = onCopy, variant = ButtonVariant.Ghost, enabled = !busy)
        }
    }
}

private val READING_WIDTH = 680.dp

/** A report while it is fetched: its lines, not yet words. */
@Composable
private fun ReportOnItsWay() {
    val loading = stringResource(Res.string.app_loading)
    Column(Modifier.fillMaxWidth().padding(top = 6.dp).semantics(mergeDescendants = true) { contentDescription = loading }, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        for (width in listOf(0.94f, 0.86f, 0.98f, 0.52f, 0.9f, 0.97f, 0.7f)) Skeleton(Modifier.fillMaxWidth(width).height(11.dp), CircleShape)
    }
}
