package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.hermeskotlin.designsystem.icons.BookMarked
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.ui.composer3.Composer3PromptsManager
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** The prompts kept on this device: how many there are, and the list to change them in. */
@Composable
internal fun SavedPromptsRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val prompts = settings.composer3.savedPrompts
    var managing by rememberSaveable { mutableStateOf(false) }
    NavRow(
        title = stringResource(Res.string.composer3_prompts_title),
        detail = stringResource(Res.string.composer3_settings_prompts_detail, prompts.size),
        icon = Glyphs.BookMarked,
        onClick = { managing = true },
    )
    Composer3PromptsManager(
        visible = managing,
        prompts = prompts,
        update = { change -> onUpdate { it.copy(composer3 = change(it.composer3)) } },
        onDismiss = { managing = false },
    )
}

/**
 * What the message box makes of what is typed: a saved prompt's trigger phrase, a reminder or a question to watch, and the
 * order of the `/` list. Each row starts with its divider.
 */
@Composable
internal fun Composer3SettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val c3 = settings.composer3
    Divider()
    SwitchRow(
        title = stringResource(Res.string.composer3_settings_triggers),
        detail = stringResource(Res.string.composer3_settings_triggers_detail),
        checked = c3.spokenTriggers,
        onCheckedChange = { on -> onUpdate { it.copy(composer3 = it.composer3.copy(spokenTriggers = on)) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.composer3_settings_schedule),
        detail = stringResource(Res.string.composer3_settings_schedule_detail),
        checked = c3.scheduleDetect,
        onCheckedChange = { on -> onUpdate { it.copy(composer3 = it.composer3.copy(scheduleDetect = on)) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.composer3_settings_watch),
        detail = stringResource(Res.string.composer3_settings_watch_detail),
        checked = c3.suggestWatchers,
        onCheckedChange = { on -> onUpdate { it.copy(composer3 = it.composer3.copy(suggestWatchers = on)) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.composer3_settings_rank),
        detail = stringResource(Res.string.composer3_settings_rank_detail),
        checked = c3.rankSlash,
        onCheckedChange = { on -> onUpdate { it.copy(composer3 = it.composer3.copy(rankSlash = on, slashUses = if (on) it.composer3.slashUses else emptyMap())) } },
    )
}

/** Whether a message swiped to the right is quoted; phone only. */
@Composable
internal fun SwipeToQuoteRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (isDesktop) return
    Divider()
    SwitchRow(
        title = stringResource(Res.string.composer3_settings_swipe),
        detail = stringResource(Res.string.composer3_settings_swipe_detail),
        checked = settings.composer3.swipeToQuote,
        onCheckedChange = { on -> onUpdate { it.copy(composer3 = it.composer3.copy(swipeToQuote = on)) } },
    )
}
