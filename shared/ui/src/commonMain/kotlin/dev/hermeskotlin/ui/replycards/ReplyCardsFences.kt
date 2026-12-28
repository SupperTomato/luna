package dev.hermeskotlin.ui.replycards

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.hermeskotlin.core.replycards.EmailDraft
import dev.hermeskotlin.core.replycards.MermaidDiagram
import dev.hermeskotlin.core.replycards.MermaidParser
import dev.hermeskotlin.core.replycards.ReactComponents
import dev.hermeskotlin.core.replycards.ReplyArtifacts
import dev.hermeskotlin.core.replycards.ReplyDataCards
import dev.hermeskotlin.designsystem.components.DefaultReplyFenceRenderers
import dev.hermeskotlin.designsystem.components.ReplyFence
import dev.hermeskotlin.designsystem.components.ReplyFenceRenderer
import dev.hermeskotlin.designsystem.icons.ChartPie
import dev.hermeskotlin.designsystem.icons.FolderTree
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Waypoints
import dev.hermeskotlin.designsystem.icons.Workflow
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The fences reply-cards draws as something other than code, ahead of the reply renderer's own ([DefaultReplyFenceRenderers]):
 * provided at the app's root, so chats, rooms, a reply's picture and the canvas all get them. A block still being written
 * stays code until it's complete (a half-written diagram isn't drawn), and one that doesn't parse stays code.
 */
internal val ReplyCardsFenceRenderers: List<ReplyFenceRenderer> = listOf(
    // Mermaid: a ```mermaid block, or an unlabelled one that starts with a diagram keyword.
    ReplyFenceRenderer { fence ->
        if (fence.streaming) return@ReplyFenceRenderer null
        val lang = fence.language?.lowercase().orEmpty()
        if (lang != "mermaid" && lang != "mmd" && !(lang.isEmpty() && MermaidParser.looksLikeMermaid(fence.code))) return@ReplyFenceRenderer null
        val diagram = MermaidParser.parse(fence.code) ?: return@ReplyFenceRenderer null
        { MermaidCard(diagram, fence) }
    },
    // A whole HTML page or SVG drawing: a card that opens it in the sandboxed viewer on a tap.
    ReplyFenceRenderer { fence ->
        if (fence.streaming) return@ReplyFenceRenderer null
        val artifact = ReplyArtifacts.artifact(fence.language, fence.code) ?: return@ReplyFenceRenderer null
        { ArtifactCard(artifact, fence) }
    },
    // ```chart, ```timeline, ```progress, ```swatch and ```card (a typed card's JSON too: stats, steps, weather…).
    ReplyFenceRenderer { fence ->
        if (fence.streaming) return@ReplyFenceRenderer null
        val card = ReplyDataCards.parse(fence.language, fence.code) ?: return@ReplyFenceRenderer null
        { DataCardFence(card, fence) }
    },
    // A React component: a card that runs it in the sandbox on a tap.
    ReplyFenceRenderer { fence ->
        if (fence.streaming) return@ReplyFenceRenderer null
        val component = ReactComponents.detect(fence.language, fence.code) ?: return@ReplyFenceRenderer null
        { ReactCard(component, fence) }
    },
    // An email draft: a card whose Send opens the mail app filled in.
    ReplyFenceRenderer { fence ->
        if (fence.streaming) return@ReplyFenceRenderer null
        val draft = EmailDraft.parse(fence.language, fence.code) ?: return@ReplyFenceRenderer null
        { EmailCard(draft, fence) }
    },
    // A file tree, drawn with folders and files.
    ReplyFenceRenderer { fence ->
        if (fence.streaming) return@ReplyFenceRenderer null
        val rows = ReplyArtifacts.fileTree(fence.language, fence.code) ?: return@ReplyFenceRenderer null
        { FenceCardFrame(stringResource(Res.string.rcards_file_tree), Glyphs.FolderTree, fence.code, fence.language, fence.style) { FileTreeView(rows) } }
    },
)

/** The renderers for the reply renderer, reply-cards' first when [on] (Settings › Chat), else only the default ones. */
@Composable
internal fun rememberReplyCardsFenceRenderers(on: Boolean, uiFences: Boolean = false, openUiCards: Boolean = false): List<ReplyFenceRenderer> =
    remember(on, uiFences, openUiCards) {
        buildList {
            if (on) {
                addAll(ReplyCardsFenceRenderers)
                addAll(Replies4FenceRenderers)
                // A ```places block as a list with a tap-to-load map (replyviews5/PlacesCard5.kt).
                add(dev.hermeskotlin.ui.replyviews5.Places5FenceRenderer)
            }
            if (uiFences) add(UiFenceCardRenderer)
            if (openUiCards) add(OpenUiFenceRenderer)
            addAll(DefaultReplyFenceRenderers)
        }
    }

@Composable
private fun MermaidCard(diagram: MermaidDiagram, fence: ReplyFence) {
    val title = when (diagram) {
        is MermaidDiagram.Flow -> stringResource(Res.string.rcards_diagram_flow)
        is MermaidDiagram.Sequence -> stringResource(Res.string.rcards_diagram_sequence)
        is MermaidDiagram.Pie -> diagram.title.ifEmpty { stringResource(Res.string.rcards_diagram_pie) }
    }
    val icon = when (diagram) {
        is MermaidDiagram.Flow -> Glyphs.Workflow
        is MermaidDiagram.Sequence -> Glyphs.Waypoints
        is MermaidDiagram.Pie -> Glyphs.ChartPie
    }
    FenceCardFrame(title, icon, fence.code, fence.language ?: "mermaid", fence.style, fullScreen = { MermaidDrawing(diagram, fit = false) }) {
        MermaidDrawing(diagram)
    }
}
