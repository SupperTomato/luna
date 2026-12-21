package dev.hermeskotlin.ui.sync5

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArchiveRestore
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PackageOpen
import com.composables.icons.lucide.Trash2
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.sync5.Sync5Stash
import dev.hermeskotlin.core.sync5.Sync5Stashed
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.shortAge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** The composer the stash acts on: the open chat's, registered by [Sync5ChatHints]; null outside a chat. */
internal object Sync5StashTarget {
    class Target(val composer: TextFieldState, val gateway: String?, val profile: String?, val session: String?, val title: String?)

    var current by mutableStateOf<Target?>(null)

    /** "Stashed drafts" is open over the chat. */
    var listOpen by mutableStateOf(false)
}

private fun stashAndScope(): Pair<Sync5Stash, CoroutineScope>? {
    val koin = KoinPlatform.getKoinOrNull() ?: return null
    val stash = koin.getOrNull<Sync5Stash>() ?: return null
    val scope = koin.getOrNull<CoroutineScope>() ?: return null
    return stash to scope
}

/**
 * The composer menu's (the + sheet's) stash rows, a block of their own: Stash draft while the box holds words, and
 * Stashed drafts (N) while any wait. [pick] closes the sheet and runs the row.
 */
@Composable
internal fun Sync5StashRows(pick: (() -> Unit) -> Unit) {
    val (stash, scope) = remember { stashAndScope() } ?: return
    val target = Sync5StashTarget.current ?: return
    LaunchedEffect(stash) { stash.load() }
    val items by stash.items.collectAsState()
    val typed = target.composer.text.toString()
    Sync5StashRowsView(
        canStash = typed.isNotBlank(),
        stashed = items?.size ?: 0,
        onStash = {
            pick {
                // The box empties at once, on the main thread; the words are kept behind.
                target.composer.clearText()
                scope.launch { stash.stash(typed, target.gateway, target.profile, target.session, target.title) }
            }
        },
        onList = { pick { Sync5StashTarget.listOpen = true } },
    )
}

/** The two rows as drawn (snapshots draw this): Stash draft while there are words, Stashed drafts (N) while any wait. */
@Composable
internal fun Sync5StashRowsView(canStash: Boolean, stashed: Int, onStash: () -> Unit, onList: () -> Unit) {
    if (canStash) SheetAction(stringResource(Res.string.port5_sync5_stash_draft), Lucide.PackageOpen, onClick = onStash)
    if (stashed > 0) SheetAction(stringResource(Res.string.port5_sync5_stashed_drafts, stashed), Lucide.ArchiveRestore, onClick = onList)
}

/** "Stashed drafts" over the chat (drawn by [Sync5ChatHints]): picking one swaps it with what's in the box. */
@Composable
internal fun Sync5StashSheet() {
    val (stash, scope) = remember { stashAndScope() } ?: return
    val target = Sync5StashTarget.current
    val items by stash.items.collectAsState()
    val open = Sync5StashTarget.listOpen && target != null
    BottomSheet(visible = open, onDismiss = { Sync5StashTarget.listOpen = false }) {
        Sync5StashList(
            items.orEmpty(),
            onPick = { item ->
                val box = target ?: return@Sync5StashList
                val typed = box.composer.text.toString()
                box.composer.setTextAndPlaceCursorAtEnd(item.text)
                Sync5StashTarget.listOpen = false
                scope.launch { stash.swap(item.id, typed, box.gateway, box.profile, box.session, box.title) }
            },
            onRemove = { item -> scope.launch { stash.remove(item.id) } },
        )
    }
}

/** The list as drawn, from plain data (snapshots draw this). */
@Composable
internal fun Sync5StashList(items: List<Sync5Stashed>, onPick: (Sync5Stashed) -> Unit, onRemove: (Sync5Stashed) -> Unit) {
    SheetHeader(stringResource(Res.string.port5_sync5_stash_title), subtitle = stringResource(Res.string.port5_sync5_stash_subtitle))
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        if (items.isEmpty()) {
            Text(
                stringResource(Res.string.port5_sync5_stash_none),
                style = Theme[typography][body],
                color = Theme[colors][textSecondary],
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
            )
        }
        items.forEach { item ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(role = Role.Button, onClick = { onPick(item) })
                    .padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        item.text.replace('\n', ' ').trim(),
                        style = Theme[typography][body],
                        color = Theme[colors][text],
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val from = item.title?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.port5_sync5_stash_new_chat)
                    Text(
                        stringResource(Res.string.port5_sync5_stash_from, from, shortAge(item.atMillis / 1000.0)),
                        style = Theme[typography][caption],
                        color = Theme[colors][textTertiary],
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(Lucide.Trash2, contentDescription = stringResource(Res.string.port5_sync5_stash_remove), onClick = { onRemove(item) })
            }
        }
    }
}
