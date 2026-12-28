package dev.hermeskotlin.ui.automation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import dev.hermeskotlin.core.chat.ChatLink
import dev.hermeskotlin.core.chat.ComposeDraft
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.ThemeMode
import dev.hermeskotlin.ui.chat.LocalLunaSheetInline
import dev.hermeskotlin.ui.entry3.Entry3TaskerEventContent
import dev.hermeskotlin.ui.entry3.Entry3TaskerEventForm
import dev.hermeskotlin.ui.magpie.magpieSnapshot
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * What other apps open of Luna (the text-selection picker, the Tasker action's and event's settings, a link's message),
 * drawn to PNGs in build/magpie-snapshots to look at. All invented.
 */
class AutomationSnapshotTest {

    private fun draw(name: String, heightDp: Int = 860, content: @Composable () -> Unit) {
        for (dark in listOf(false, true)) {
            val settings = AppSettings(theme = if (dark) ThemeMode.Dark else ThemeMode.Light)
            val file = magpieSnapshot("$name-${if (dark) "dark" else "light"}", 412, heightDp, dark) { AutomationThemed(settings, content) }
            assertTrue(file.length() > 0)
        }
    }

    @Test
    fun theSelectionPickerDraws() = draw("automation-selection") {
        SelectionAskCard(
            selected = "The mitochondria is the powerhouse of the cell, producing most of its chemical energy.",
            language = "English",
            onPick = { _, _ -> },
            onDismiss = {},
        )
    }

    @Test
    fun theTaskerSettingsDraw() = draw("automation-tasker", heightDp = 980) {
        TaskerActionContent(
            host = "Tasker",
            approved = false,
            initial = TaskerActionForm(prompt = "What's on my calendar today?", timeoutSeconds = 90, speak = true),
            onSave = {},
            onCancel = {},
        )
    }

    @Test
    fun theTaskerEventDraws() = draw("automation-tasker-event") {
        Entry3TaskerEventContent(on = true, initial = Entry3TaskerEventForm(), onSave = {}, onCancel = {})
    }

    @Test
    fun aPageThatCannotBeUsedSaysWhy() = draw("automation-tasker-off") {
        Entry3TaskerEventContent(on = false, initial = Entry3TaskerEventForm(), onSave = {}, onCancel = {})
    }

    @Test
    fun aLinksMessageDrawsBeforeItIsSent() = draw("automation-link") {
        CompositionLocalProvider(LocalLunaSheetInline provides true) {
            NewChatLinkDialog(
                ChatLink(storedSessionId = null, title = null, draft = ComposeDraft("Add oat milk and lamp oil to the errands list, then read me the list."), confirmSend = true),
                onSend = {}, onEdit = {}, onDismiss = {},
            )
        }
    }
}
