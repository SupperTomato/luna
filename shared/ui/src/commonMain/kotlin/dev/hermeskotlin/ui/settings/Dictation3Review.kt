package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog as WindowDialog
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.voice.DictationReviewStore
import dev.hermeskotlin.core.voice.ReviewedDictation
import dev.hermeskotlin.core.voice.SpeechPlayer
import dev.hermeskotlin.core.voice.SpokenAudio
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.icons.AudioLines
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.icons.Square
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.ui.DialogStatusBarAppearance
import dev.hermeskotlin.ui.chat.dictation3Clock
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.fullScreenDialogProperties
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.voice.Listening2
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Voice › Keep dictations to review (off) and Review dictations: the gateway's dictations of the last seven
 * days with their recordings, kept on this device in [store], to play back and put right. A correction is learned like one
 * made in the composer (Learn words), so the same mistake is spelled right next time.
 */
@Composable
internal fun Dictation3ReviewRows(store: DictationReviewStore, settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    LaunchedEffect(store) { store.load() }
    val items by store.items.collectAsState()
    val keep = settings.dictation3.keepForReview
    DeviceSwitch(
        title = stringResource(Res.string.dict3_review_keep),
        short = stringResource(Res.string.moon_device_review_keep_short),
        full = stringResource(Res.string.dict3_review_keep_detail),
        checked = keep,
        onCheckedChange = { on -> onUpdate { it.copy(dictation3 = it.dictation3.copy(keepForReview = on)) } },
        cost = stringResource(Res.string.moon_device_review_keep_cost),
    )
    var open by remember { mutableStateOf(false) }
    // An open page stays when its last dictation goes, and says that there are none.
    if (!keep && items.isEmpty() && !open) return
    Divider()
    NavRow(
        stringResource(Res.string.dict3_review_title),
        if (items.isEmpty()) stringResource(Res.string.dict3_review_none) else pluralStringResource(Res.plurals.dict3_review_count, items.size, items.size),
        Glyphs.AudioLines,
        onClick = { open = true },
    )
    if (open) Dictation3ReviewPage(store, items, settings, onDismiss = { open = false })
}

/** A [DevicePage] over everything, for what a row inside a page opens. The phone's Back and Escape do what its own Back does. */
@Composable
internal fun DevicePageDialog(
    title: String,
    onBack: () -> Unit,
    state: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit,
) = WindowDialog(onDismissRequest = onBack, properties = fullScreenDialogProperties()) {
    DialogStatusBarAppearance(lightBackground = Theme[colors][background].luminance() > 0.5f)
    DevicePage(title, onBack, state, scroll = null, actions = actions, content = content)
}

/** The kept dictations as a ledger, newest first: when, the words, how long the recording is and the key that plays it. */
@Composable
private fun Dictation3ReviewPage(store: DictationReviewStore, items: List<ReviewedDictation>, settings: AppSettings, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val player = remember { dictation3Koin<SpeechPlayer>() }
    var playing by remember { mutableStateOf<Pair<String, Job>?>(null) }
    var fixing by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    fun play(item: ReviewedDictation) {
        playing?.second?.cancel()
        if (playing?.first == item.id) {
            playing = null
            return
        }
        val speaker = player ?: return
        val job = scope.launch {
            try {
                store.audio(item.id)?.let { speaker.play(SpokenAudio(it, item.mimeType)) }
            } finally {
                if (playing?.first == item.id) playing = null
            }
        }
        playing = item.id to job
    }
    DevicePageDialog(
        title = stringResource(Res.string.dict3_review_title),
        onBack = onDismiss,
        state = if (items.isEmpty()) null else pluralStringResource(Res.plurals.dict3_review_count, items.size, items.size),
    ) {
        if (items.isEmpty()) {
            EmptyState(Glyphs.AudioLines, stringResource(Res.string.dict3_review_none), stringResource(Res.string.dict3_review_empty))
        } else {
            FadingColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = PageCardSide, end = PageCardSide, top = 6.dp, bottom = 32.dp)) {
                items(items, key = { it.id }) { item ->
                    ReviewEntry(
                        item = item,
                        playing = playing?.first == item.id,
                        fixing = fixing == item.id,
                        onPlay = { play(item) },
                        onFix = { fixing = item.id },
                        onSave = { fixed ->
                            fixing = null
                            scope.launch {
                                store.correct(item.id, fixed)
                                // Learned as a correction made in the composer is (Settings › Voice › Learn words).
                                Listening2.learn(item.heard, fixed, settings)
                            }
                        },
                        onCancelFix = { fixing = null },
                        onDelete = { scope.launch { store.delete(item.id) } },
                    )
                }
                item { DeviceDanger(stringResource(Res.string.dict3_review_clear)) { confirmClear = true } }
            }
        }
        Dialog(
            visible = confirmClear,
            onDismissRequest = { confirmClear = false },
            title = stringResource(Res.string.dict3_review_clear),
            message = stringResource(Res.string.dict3_review_clear_detail),
            actions = {
                Button(stringResource(Res.string.common_cancel), onClick = { confirmClear = false }, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
                Button(
                    stringResource(Res.string.dict3_review_clear),
                    onClick = {
                        confirmClear = false
                        scope.launch { store.clear() }
                    },
                    variant = ButtonVariant.Danger,
                    size = ButtonSize.Small,
                )
            },
        )
    }
}

/** One dictation: the words, over a correction the ones first heard, struck out. Put right where it stands, so it can be played meanwhile. */
@Composable
private fun ReviewEntry(
    item: ReviewedDictation,
    playing: Boolean,
    fixing: Boolean,
    onPlay: () -> Unit,
    onFix: () -> Unit,
    onSave: (String) -> Unit,
    onCancelFix: () -> Unit,
    onDelete: () -> Unit,
) {
    val fixed = item.fixed
    val words = fixed ?: item.heard
    val length = dictation3Clock(item.millis)
    DeviceEntry(ledgerTime(item.at / 1000.0)) {
        if (fixing) {
            val typed = rememberTextFieldState(words)
            TextField(typed, Modifier.fillMaxWidth(), singleLine = false, maxLines = 8)
            FlowRow(
                Modifier.padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(stringResource(Res.string.dict3_review_save), onClick = { onSave(typed.text.toString()) }, size = ButtonSize.Small)
                Button(stringResource(Res.string.common_cancel), onClick = onCancelFix, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
            }
        } else {
            if (fixed != null) {
                Text(item.heard, style = Theme[typography][bodySmall].copy(textDecoration = TextDecoration.LineThrough), color = Theme[colors][textTertiary])
            }
            Text(words, style = Theme[typography][body], color = Theme[colors][text])
        }
        DeviceEntryFoot(if (fixed == null) length else stringResource(Res.string.moon_device_review_fixed, length)) {
            RecordingKey(playing, stringResource(Res.string.dict3_review_play), onPlay)
            if (!fixing) {
                DeviceMore(entryName(words)) { close ->
                    MenuAction(stringResource(Res.string.dict3_review_fix), Glyphs.Pencil, onClick = { close(); onFix() })
                    MenuAction(stringResource(Res.string.dict3_notes_delete), Glyphs.Trash2, destructive = true, onClick = { close(); onDelete() })
                }
            }
        }
    }
}

/** Plays a kept recording, or stops it while it is [playing]. */
@Composable
internal fun RecordingKey(playing: Boolean, play: String, onClick: () -> Unit) =
    IconButton(if (playing) Glyphs.Square else Glyphs.Play, if (playing) stringResource(Res.string.dict3_memo_stop_playing) else play, onClick, iconSize = 18.dp)

/** What a screen reader calls an entry by: how its words begin. */
internal fun entryName(words: String): String = words.trim().substringBefore('\n').take(ENTRY_NAME_MOST)

private const val ENTRY_NAME_MOST = 40
