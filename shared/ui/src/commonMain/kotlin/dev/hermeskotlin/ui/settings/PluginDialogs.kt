package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.core.plugins.NextPromptApi
import dev.hermeskotlin.core.push.PluginUpdate
import dev.hermeskotlin.core.push.PushApi
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.ui.admin.LunaHermesActions
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** Where the plugin comes from, as the dialogs name it. */
private val PLUGIN_SOURCE = PushApi.PLUGIN_REPO.substringAfter("://")

/**
 * Asked before a feature that needs the herald-push plugin is turned on: Luna installs code on the user's
 * gateway, so it says so first. [what] is what the plugin does for this feature.
 */
@Composable
internal fun PluginInstallDialog(visible: Boolean, feature: String, what: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    PluginQuestion(
        visible = visible,
        title = stringResource(Res.string.plugin_install_title),
        message = stringResource(Res.string.plugin_install_message, feature, PushApi.PLUGIN_VERSION, PLUGIN_SOURCE, what),
        no = stringResource(Res.string.common_cancel),
        yes = stringResource(Res.string.common_turn_on),
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    )
}

/**
 * Asked before Luna puts the Next Prompt plugin on the gateway: it's someone else's code, it runs after every
 * turn, and it sends the end of each chat to a model, which costs a call each time.
 */
@Composable
internal fun SuggestionsInstallDialog(visible: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    PluginQuestion(
        visible = visible,
        title = stringResource(Res.string.plugin_next_prompt_title),
        message = stringResource(
            Res.string.plugin_next_prompt_message,
            NextPromptApi.PLUGIN_VERSION,
            NextPromptApi.PLUGIN_REPO.substringAfter("://"),
        ),
        no = stringResource(Res.string.common_cancel),
        yes = stringResource(Res.string.common_install),
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    )
}

/** A newer plugin is available on the gateway or a bot; ask before replacing any installed copies. */
@Composable
internal fun PluginUpdateRow(update: PluginUpdate, onUpdate: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    ActionRow(
        if (update.needed) {
            stringResource(Res.string.plugin_update_needed_row, update.available)
        } else {
            stringResource(Res.string.moon_settings_plugin_update, update.installed, update.available)
        },
        Glyphs.RefreshCw,
    ) { asking = true }
    PluginQuestion(
        visible = asking,
        title = stringResource(Res.string.plugin_update_title),
        // The closing sentence is its own line, so each language can end the paragraph its own way.
        message = stringResource(Res.string.plugin_update_message, update.available, PLUGIN_SOURCE) + " " +
            stringResource(
                if (update.needed) Res.string.plugin_update_needs_it else Res.string.plugin_update_optional,
            ),
        no = stringResource(Res.string.common_not_now),
        yes = stringResource(Res.string.common_update),
        onDismiss = { asking = false },
        onConfirm = {
            asking = false
            onUpdate()
        },
    )
}

/** What Luna is about to put on the gateway and from where, with [no] and [yes]: on two lines where one can't hold both. */
@Composable
private fun PluginQuestion(visible: Boolean, title: String, message: String, no: String, yes: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    Dialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = title,
        message = message,
        actions = {
            LunaHermesActions(alignment = Alignment.End) {
                Button(no, onClick = onDismiss, variant = ButtonVariant.Ghost)
                Button(yes, onClick = onConfirm)
            }
        },
    )
}
