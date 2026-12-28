package dev.hermeskotlin.ui.bots

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.hermeskotlin.core.memorybots.CatalogPersona
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.ui.memorybots.CatalogSheet
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** A bundled role only edits this draft. Name, look, model and gateway settings are never imported. */
@Composable
internal fun BotTemplatePicker(soul: TextFieldState, description: TextFieldState, onDismiss: () -> Unit) {
    var replace by remember { mutableStateOf<CatalogPersona?>(null) }
    fun apply(persona: CatalogPersona) {
        soul.setTextAndPlaceCursorAtEnd(persona.text)
        if (description.text.isBlank()) description.setTextAndPlaceCursorAtEnd(persona.description)
        onDismiss()
    }
    val pending = replace
    if (pending == null) {
        CatalogSheet(visible = true, onUse = { persona ->
            if (soul.text.isBlank() || soul.text.toString() == persona.text) apply(persona) else replace = persona
        }, onDismiss = onDismiss)
    } else {
        Dialog(
            visible = true, onDismissRequest = onDismiss,
            title = stringResource(Res.string.tasks85_replace),
            message = stringResource(Res.string.tasks85_replace_hint),
            actions = {
                Button(stringResource(Res.string.common_cancel), onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
                Button(stringResource(Res.string.mbots_kind_replace), { apply(pending) }, variant = ButtonVariant.Danger, size = ButtonSize.Small)
            },
        )
    }
}
