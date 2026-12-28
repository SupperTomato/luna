package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.replycards.ReplyArtifacts
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.ReplyFence
import dev.hermeskotlin.designsystem.icons.EyeOff
import dev.hermeskotlin.designsystem.icons.File
import dev.hermeskotlin.designsystem.icons.FileCode
import dev.hermeskotlin.designsystem.icons.Folder
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.PenTool
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.ui.chat.HtmlBody
import dev.hermeskotlin.ui.chat.WidgetWebView
import dev.hermeskotlin.ui.chat.rememberWidgetTheme
import dev.hermeskotlin.ui.chat.svgDocument
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * A whole HTML page or SVG drawing from a reply, as a compact card instead of its hundreds of lines: its title and
 * size, and Open, which shows it in the app's sandboxed viewer only then (the `::preview` widget's: its own opaque
 * origin, no files, cookies, storage, gateway session or network). Save as mini-app is in the reply's ⋯ menu.
 */
@Composable
internal fun ArtifactCard(artifact: ReplyArtifacts.Artifact, fence: ReplyFence) {
    var open by remember { mutableStateOf(false) }
    val html = artifact.kind == ReplyArtifacts.Kind.Html
    val kindName = stringResource(if (html) Res.string.rcards_artifact_html else Res.string.rcards_artifact_svg)
    val title = artifact.title ?: kindName
    FenceCardFrame(title, if (html) Glyphs.FileCode else Glyphs.PenTool, fence.code, fence.language, fence.style) {
        // The card is headed by what it is where the page doesn't name itself.
        SandboxOffer(kindName.takeIf { artifact.title != null }, artifact.lines, stringResource(Res.string.rcards_open)) { open = true }
    }
    if (open) ArtifactViewer(title, artifact, onClose = { open = false })
}

/** Something a reply wrote that runs only when asked to: what it is and how long, where it runs, and the key for it. */
@Composable
internal fun SandboxOffer(kind: String?, lines: Int, action: String, onOpen: () -> Unit) {
    val long = pluralStringResource(Res.plurals.rcards_artifact_lines, lines, lines)
    Beside(
        start = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                CardQuiet(if (kind == null) long else "$kind, $long")
                CardQuiet(stringResource(Res.string.rcards_artifact_sandbox), color = Theme[colors][textTertiary])
            }
        },
        end = { Button(action, onClick = onOpen, modifier = Modifier.padding(vertical = 6.dp), variant = ButtonVariant.Secondary) },
        modifier = Modifier.fillMaxWidth(),
        gap = 24.dp,
        onBaseline = false,
    )
}

/** The artifact in the sandboxed viewer: a page in the widget WebView (scripts, no network), a drawing as a picture. */
@Composable
internal fun ArtifactViewer(title: String, artifact: ReplyArtifacts.Artifact, onClose: () -> Unit) {
    var problem by remember { mutableStateOf<String?>(null) }
    CardViewer(title, onClose) {
        val theme = rememberWidgetTheme()
        when (artifact.kind) {
            ReplyArtifacts.Kind.Html -> if (problem == null) {
                WidgetWebView(artifact.code, theme, title, Modifier.fillMaxSize(), onReport = {}, onFailure = { problem = it })
            }
            ReplyArtifacts.Kind.Svg -> {
                val doc = remember(artifact.code) { svgDocument(artifact.code) }
                if (!HtmlBody(doc, theme, Modifier.fillMaxSize())) ViewerProblem(stringResource(Res.string.rcards_viewer_unavailable))
            }
        }
        problem?.let { ViewerProblem(it) }
    }
}

/** Why there is nothing to see in a viewer, with Retry where trying again can help. */
@Composable
internal fun ViewerProblem(words: String, onRetry: (() -> Unit)? = null) {
    val retry: (@Composable () -> Unit)? =
        if (onRetry != null) ({ Button(stringResource(Res.string.rcards_react_retry), onClick = onRetry, variant = ButtonVariant.Secondary) }) else null
    EmptyState(Glyphs.EyeOff, title = words, body = "", error = true, action = retry)
}

/** How far one folder's entries stand in from it: the middle of its mark is where their line runs. */
private val TREE_STEP = 22.dp

/** A file's mark. */
private val TREE_MARK = 17.dp

/** A file tree: a row per entry under the line of its folder, and what is said about it quieter after or under it. */
@Composable
internal fun FileTreeView(rows: List<ReplyArtifacts.TreeRow>) {
    val rail = Theme[colors][stroke]
    Column {
        rows.forEach { row ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        repeat(row.depth) { step ->
                            val x = (TREE_STEP * step + TREE_MARK / 2).toPx()
                            val at = if (layoutDirection == LayoutDirection.Rtl) size.width - x else x
                            drawLine(rail, Offset(at, 0f), Offset(at, size.height), 1.dp.toPx())
                        }
                    }
                    .padding(start = TREE_STEP * row.depth, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                UnstyledIcon(
                    if (row.folder) Glyphs.Folder.duotone() else Glyphs.File,
                    contentDescription = null,
                    tint = Theme[colors][if (row.folder) accentText else textTertiary],
                    modifier = Modifier.size(TREE_MARK),
                )
                Beside(
                    start = { Text(row.name + if (row.folder) "/" else "", style = Theme[typography][code], color = Theme[colors][if (row.folder) text else textSecondary]) },
                    end = { if (row.note.isNotEmpty()) CardCaption(row.note) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
