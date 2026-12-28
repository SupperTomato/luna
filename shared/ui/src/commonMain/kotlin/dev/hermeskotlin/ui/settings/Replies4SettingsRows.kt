package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Send
import dev.hermeskotlin.core.replyformats.ReplyFormatSpec
import dev.hermeskotlin.core.replyformats.ReplyFormats
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.Replies4Settings
import dev.hermeskotlin.ui.replycards.layoutName
import dev.hermeskotlin.ui.replycards.rememberReplyFormatKeeper
import dev.hermeskotlin.ui.replycards.rememberReplyFormatSyncWords
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** How a reply's tables and data are read, and whether replies in an approved format become its card. Each row starts with its divider. */
@Composable
internal fun Replies4SettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val r = settings.replies4
    fun set(change: (Replies4Settings) -> Replies4Settings) = onUpdate { it.copy(replies4 = change(it.replies4)) }
    Divider()
    SwitchRow(
        title = stringResource(Res.string.replies4_settings_tables),
        detail = stringResource(Res.string.replies4_settings_tables_detail),
        checked = r.sortableTables,
        onCheckedChange = { on -> set { it.copy(sortableTables = on) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.replies4_settings_pin),
        detail = stringResource(Res.string.replies4_settings_pin_detail),
        checked = r.pinFirstColumn,
        onCheckedChange = { on -> set { it.copy(pinFirstColumn = on) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.replies4_settings_json),
        detail = stringResource(Res.string.replies4_settings_json_detail),
        checked = r.jsonTree,
        onCheckedChange = { on -> set { it.copy(jsonTree = on) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.replies4_settings_formats),
        detail = stringResource(Res.string.replies4_settings_formats_detail),
        checked = r.replyFormats,
        onCheckedChange = { on -> set { it.copy(replyFormats = on) } },
    )
}

/**
 * The formats replies may use, each on or off: the built in ones, then the user's own, which say where they are kept and
 * can be taken away. Each row starts with its divider.
 */
@Composable
internal fun ReplyFormatRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val r = settings.replies4
    fun set(change: (Replies4Settings) -> Replies4Settings) = onUpdate { it.copy(replies4 = change(it.replies4)) }
    val builtIn = stringResource(Res.string.replies4_settings_formats_builtin)
    for (spec in ReplyFormats.BUILT_IN) {
        Divider()
        SwitchRow(
            title = spec.name,
            detail = stringResource(Res.string.moon_settings_look, builtIn, layoutName(spec.layout)),
            checked = spec.id !in r.disabledBuiltInFormats,
            onCheckedChange = { on ->
                set { s -> s.copy(disabledBuiltInFormats = if (on) s.disabledBuiltInFormats - spec.id else (s.disabledBuiltInFormats + spec.id).distinct()) }
            },
        )
    }
    for (spec in r.formats) {
        Divider()
        SwitchRow(
            title = spec.name,
            detail = whereKept(spec).fold(layoutName(spec.layout)) { said, next -> stringResource(Res.string.moon_settings_look, said, next) },
            checked = spec.enabled,
            onCheckedChange = { on -> set { s -> s.copy(formats = s.formats.map { if (it.id == spec.id && it.key == spec.key) it.copy(enabled = on) else it }) } },
        )
        LunaDangerWords(
            stringResource(Res.string.common_remove),
            onClick = { set { s -> s.copy(formats = s.formats.filterNot { it.id == spec.id && it.key == spec.key }) } },
            accessibleLabel = stringResource(Res.string.replies4_settings_format_remove, spec.name),
        )
    }
}

/**
 * Under the formats: how to design one while the user has none of their own, else the row that tells Hermes about them,
 * profile by profile through the gateway's reply cards plugin, and how that went.
 */
@Composable
internal fun ReplyFormatsFoot(settings: AppSettings) {
    val keys = settings.replies4.formats.map { it.key }.distinct()
    if (keys.isEmpty()) {
        LunaPageNote(stringResource(Res.string.replies4_settings_formats_none))
        return
    }
    // Telling the gateway needs the app's objects; Settings drawn without them (tests, the desktop warm-up) skip it.
    val keeper = rememberReplyFormatKeeper() ?: return
    val scope = rememberCoroutineScope()
    val words = rememberReplyFormatSyncWords()
    var told by remember { mutableStateOf<String?>(null) }
    ActionRow(stringResource(Res.string.replies4_settings_formats_tell), Glyphs.Send) {
        told = null
        keys.forEach { key -> keeper.tell(key, scope) { told = words.say(it) } }
    }
    told?.let { LunaRowOutcome(it) }
}

/** Where a format is kept: its gateway's host, and the profile when it isn't the gateway's own. */
private fun whereKept(spec: ReplyFormatSpec): List<String> {
    val (gateway, profile) = ReplyFormats.splitKey(spec.key)
    val host = gateway.substringAfter("://").substringBefore('/').substringAfterLast('@')
    return listOfNotNull(host.takeIf { it.isNotEmpty() }, profile)
}
