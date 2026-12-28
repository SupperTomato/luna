package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.plugins.GenUiBoardLink
import dev.hermeskotlin.core.plugins.GenUiRevision
import dev.hermeskotlin.core.plugins.links
import dev.hermeskotlin.core.plugins.markdown
import dev.hermeskotlin.core.plugins.versions
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.plainTextClipEntry
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.History
import dev.hermeskotlin.designsystem.icons.Link
import dev.hermeskotlin.ui.replycards.CardFoldKey
import dev.hermeskotlin.ui.replycards.CardMark
import dev.hermeskotlin.ui.replycards.CardOpenRow
import dev.hermeskotlin.ui.replycards.CardQuiet
import dev.hermeskotlin.ui.replycards.CardRow
import dev.hermeskotlin.ui.replycards.ReplyCardPadding
import dev.hermeskotlin.ui.replycards.foldsGently
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * A board's details (upstream #697): its revisions, each a Copy of that revision's Markdown, and the boards it links
 * to, each opening in the same card. Read when opened, from the board's own gateway and profile.
 */
@Composable
internal fun GenUiBoardDetails(boardId: String, source: GenUiBoardSource, open: (String) -> Unit) {
    var retry by remember { mutableIntStateOf(0) }
    val versions by produceState<ApiResult<List<GenUiRevision>>?>(null, retry) {
        value = null
        value = source.api.versions(source.gateway, source.profile, boardId)
    }
    val links by produceState<ApiResult<List<GenUiBoardLink>>?>(null, retry) {
        value = null
        value = source.api.links(source.gateway, source.profile, boardId)
    }
    val clipboard = LocalClipboard.current
    val notice = LocalNotice.current
    val scope = rememberCoroutineScope()
    val failure = stringResource(Res.string.chat_get_failed_named, "Markdown")
    val copied = stringResource(Res.string.port4_genui4_copied)
    var copying by remember { mutableStateOf(false) }
    fun copy(revision: Int?) {
        if (copying) return
        copying = true
        scope.launch {
            try {
                val response = source.api.markdown(source.gateway, source.profile, boardId, revision)
                ensureActive()
                if (response is ApiResult.Success) {
                    clipboard.setClipEntry(plainTextClipEntry(response.value))
                    notice(copied)
                } else notice(failure)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                notice(failure)
            } finally {
                copying = false
            }
        }
    }
    GenUiBoardDetailsView(versions, links, copying, onCopy = { copy(it) }, onOpen = open, onRetry = { retry++ })
}

/** The details as drawn, from what was read ([versions] and [links] null while they load). */
@Composable
internal fun GenUiBoardDetailsView(
    versions: ApiResult<List<GenUiRevision>>?,
    links: ApiResult<List<GenUiBoardLink>>?,
    copying: Boolean,
    onCopy: (Int?) -> Unit,
    onOpen: (String) -> Unit,
    onRetry: () -> Unit,
) {
    val history = (versions as? ApiResult.Success)?.value
    val linked = (links as? ApiResult.Success)?.value.orEmpty()
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = ReplyCardPadding)) {
            when {
                versions == null -> DetailsSkeleton()
                history == null -> Unit
                // A board never updated has no history: its current Markdown is the only one.
                history.isEmpty() -> CopyRow(stringResource(Res.string.port4_genui4_copy_markdown), copying) { onCopy(null) }
                else -> {
                    DetailsLabel(stringResource(Res.string.port4_genui4_markdown))
                    Revisions(history, copying, onCopy)
                }
            }
            if (linked.isNotEmpty()) {
                DetailsLabel(stringResource(Res.string.port4_genui4_linked))
                linked.forEach { link -> CardOpenRow(Glyphs.Link, link.note?.takeIf { it.isNotBlank() } ?: link.id) { onOpen(link.id) } }
            }
        }
        if ((versions != null && versions !is ApiResult.Success) || (links != null && links !is ApiResult.Success)) {
            WidgetProblem(stringResource(Res.string.port4_genui4_details_failed), onRetry)
        }
    }
}

/** What the rows under it are. */
@Composable
private fun DetailsLabel(words: String) = CardQuiet(words, Modifier.padding(top = 8.dp, bottom = 2.dp), color = Theme[colors][textTertiary])

/** Copies one version's Markdown; quiet while another is on its way to the clipboard. */
@Composable
private fun CopyRow(words: String, copying: Boolean, onClick: () -> Unit) =
    CardRow(words, mark = { CardMark(Glyphs.Copy) }, enabled = !copying, onClick = onClick)

/** How many earlier versions stand open under the current one. */
private const val EARLIER_SHOWN = 3

/** A board's versions, the current one first. A longer history folds away, so the boards linked under it stay in sight. */
@Composable
private fun Revisions(history: List<GenUiRevision>, copying: Boolean, onCopy: (Int?) -> Unit) {
    val (current, earlier) = remember(history) { history.partition { it.current } }
    val folds = earlier.size > EARLIER_SHOWN
    var open by remember { mutableStateOf(false) }
    current.forEach { revision ->
        CopyRow(stringResource(Res.string.port4_genui4_copy_current, revision.version), copying) { onCopy(revision.version) }
    }
    Column(Modifier.fillMaxWidth().foldsGently()) {
        if (folds) CardFoldKey(stringResource(Res.string.moon_cards_board_earlier), open, icon = Glyphs.History, end = "${earlier.size}") { open = !open }
        if (!folds || open) earlier.forEach { revision ->
            CopyRow(stringResource(Res.string.port4_genui4_copy_revision, revision.version), copying) { onCopy(revision.version) }
        }
    }
}

/** Two rows on their way. */
@Composable
private fun DetailsSkeleton() {
    val loading = LocalDesignWords.current.loading
    Column(
        Modifier.fillMaxWidth().semantics { contentDescription = loading }.padding(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Skeleton(Modifier.fillMaxWidth(0.5f).height(14.dp))
        Skeleton(Modifier.fillMaxWidth(0.36f).height(14.dp))
    }
}
