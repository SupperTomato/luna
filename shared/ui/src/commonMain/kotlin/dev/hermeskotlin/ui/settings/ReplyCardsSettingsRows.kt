package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.ReplyCardsSettings
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** Whether a reply's own options become buttons to answer with. */
@Composable
internal fun ReplyChoicesRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    SwitchRow(
        title = stringResource(Res.string.rcards_settings_choices),
        detail = stringResource(Res.string.rcards_settings_choices_detail),
        checked = settings.replyCards.replyChoices,
        onCheckedChange = { on -> onUpdate { it.copy(replyCards = it.replyCards.copy(replyChoices = on)) } },
    )
}

/** What is drawn in a reply in place of its text: diagrams, charts and cards, and videos. Each row starts with its divider. */
@Composable
internal fun ReplyCardsSettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val r = settings.replyCards
    fun set(change: (ReplyCardsSettings) -> ReplyCardsSettings) = onUpdate { it.copy(replyCards = change(it.replyCards)) }
    Divider()
    SwitchRow(
        title = stringResource(Res.string.rcards_settings_fences),
        detail = stringResource(Res.string.rcards_settings_fences_detail),
        checked = r.drawnFences,
        onCheckedChange = { on -> set { it.copy(drawnFences = on) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.rcards_settings_video),
        detail = stringResource(Res.string.rcards_settings_video_detail),
        checked = r.videoCards,
        onCheckedChange = { on -> set { it.copy(videoCards = on) } },
    )
}

/**
 * What stands by a reply about the work behind it: the files it changed, its steps, the pull request and the memory it was
 * given. Each row starts with its divider.
 */
@Composable
internal fun ReplyWorkSettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val r = settings.replyCards
    fun set(change: (ReplyCardsSettings) -> ReplyCardsSettings) = onUpdate { it.copy(replyCards = change(it.replyCards)) }
    Divider()
    SwitchRow(
        title = stringResource(Res.string.rcards_settings_files),
        detail = stringResource(Res.string.rcards_settings_files_detail),
        checked = r.filesChanged,
        onCheckedChange = { on -> set { it.copy(filesChanged = on) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.rcards_settings_flow),
        detail = stringResource(Res.string.rcards_settings_flow_detail),
        checked = r.taskFlow,
        onCheckedChange = { on -> set { it.copy(taskFlow = on) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.rcards_settings_pr),
        detail = stringResource(Res.string.rcards_settings_pr_detail),
        checked = r.pullRequestCard,
        onCheckedChange = { on -> set { it.copy(pullRequestCard = on) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.rcards_settings_memory),
        detail = stringResource(Res.string.rcards_settings_memory_detail),
        checked = r.foldMemoryContext,
        onCheckedChange = { on -> set { it.copy(foldMemoryContext = on) } },
    )
}
