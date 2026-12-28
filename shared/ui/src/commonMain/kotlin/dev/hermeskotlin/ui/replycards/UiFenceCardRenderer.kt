package dev.hermeskotlin.ui.replycards

import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.SquareStack
import dev.hermeskotlin.core.uicards4.UiFenceCards
import dev.hermeskotlin.designsystem.components.ReplyFenceRenderer
import dev.hermeskotlin.ui.resources.*
import androidx.compose.runtime.remember
import org.jetbrains.compose.resources.stringResource

internal val UiFenceCardRenderer = ReplyFenceRenderer { fence ->
    if (fence.streaming || !UiFenceCards.claims(fence.language)) return@ReplyFenceRenderer null
    val card = UiFenceCards.parseOrNull(fence.code) ?: return@ReplyFenceRenderer null
    {
        FenceCardFrame(stringResource(Res.string.uicards4_title), Glyphs.SquareStack, fence.code, fence.language, fence.style) {
            // A card with state or code runs its own program (UiProgramCard5); any other is drawn as before.
            val program = remember(card) { dev.hermeskotlin.core.uicards4.UiCardProgram5.of(card) }
            if (program != null) UiProgramCard5(card, program) else UiFenceCard(card)
        }
    }
}
