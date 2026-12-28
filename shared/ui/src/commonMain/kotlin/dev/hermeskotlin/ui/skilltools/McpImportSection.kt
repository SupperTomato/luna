package dev.hermeskotlin.ui.skilltools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.skilltools.McpImport
import dev.hermeskotlin.core.skilltools.McpImportEntry
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.ClipboardPaste
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.admin.AdminAsk
import dev.hermeskotlin.ui.admin.AdminAskSheet
import dev.hermeskotlin.ui.admin.AdminOutcome
import dev.hermeskotlin.ui.admin.AdminRow
import dev.hermeskotlin.ui.admin.AdminSaid
import dev.hermeskotlin.ui.admin.AdminSheet
import dev.hermeskotlin.ui.admin.AdminSheetKey
import dev.hermeskotlin.ui.admin.AdminSheetWords
import dev.hermeskotlin.ui.admin.AdminWorldWords
import dev.hermeskotlin.ui.bots.RadioMark
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetRowEdge
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** A server read out of the pasted text, under the name it will get. */
private class FoundServer(val entry: McpImportEntry) {
    val name = TextFieldState(entry.name)

    /** What to add: with its name wiped it keeps the one it came with. */
    fun chosen(): Pair<String, McpImportEntry> = name.text.toString().trim().ifEmpty { entry.name } to entry
}

/**
 * The MCP page's way in from a README: a row whose sheet takes the pasted text, then shows each server read out of it with
 * exactly what it will run on the gateway's computer (the command, its arguments and environment, or the URL). Adding
 * them asks once more.
 */
@Composable
fun McpImportSection(gateway: GatewayUrl, profile: String?, onAdded: () -> Unit) {
    val model: McpImportViewModel = koinViewModel(key = "st3-mcp-import-${profile ?: "default"}")
    LaunchedEffect(gateway, profile) {
        model.onAdded = onAdded
        model.bind(gateway, profile)
    }
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    val pasted = remember { TextFieldState() }
    // What the text was read into; null while it is still being pasted.
    var found by remember { mutableStateOf<List<FoundServer>?>(null) }
    // What the question is about, while it is asked.
    var chosen by remember { mutableStateOf<List<Pair<String, McpImportEntry>>?>(null) }
    val add = stringResource(Res.string.st3_import_add)
    // One child of the page's column, which would set a gap round each sheet too.
    Column {
        AdminRow(
            stringResource(Res.string.st3_import_mcp_open), stringResource(Res.string.moon_skills_paste_line),
            icon = Glyphs.ClipboardPaste, wide = true, enabled = busy == null,
            end = if (busy == "import") { { Spinner(Modifier.size(18.dp)) } } else null,
            onClick = {
                found = null
                open = true
            },
        )
        notice?.let { AdminSaid(it, start = AdminWorldWords) }
        AdminSheet(
            // The question has a sheet of its own, in this one's place.
            of = pasted.takeIf { open && chosen == null }, onDismiss = { open = false },
            keys = { text ->
                val servers = found.orEmpty()
                if (servers.isEmpty()) {
                    AdminSheetKey(stringResource(Res.string.st3_import_mcp_read), onClick = { found = McpImport.parse(text.text.toString()).map { FoundServer(it) } })
                } else {
                    AdminSheetKey(add, onClick = { chosen = servers.map { it.chosen() } })
                    AdminSheetKey(stringResource(Res.string.common_back), onClick = { found = null }, variant = ButtonVariant.Ghost)
                }
            },
        ) { text ->
            val servers = found
            if (servers.isNullOrEmpty()) {
                PasteText(text, nothing = servers != null)
            } else {
                LunaSheetTitle(pluralStringResource(Res.plurals.st3_import_mcp_found, servers.size, servers.size))
                Column(verticalArrangement = Arrangement.spacedBy(26.dp)) { for (server in servers) WhatItRuns(server) }
            }
        }
        AdminAskSheet(
            // The commands stand under the question in code type, so the sentence comes without them.
            chosen?.let { servers -> AdminAsk(add, stringResource(Res.string.st3_import_add_ask, "").trim(), add) { model.add(servers) } },
            onDismiss = { chosen = null },
            command = chosen?.joinToString("\n\n") { (name, entry) -> describe(name, entry) },
        ) { asked ->
            chosen = null
            open = false
            asked.run()
        }
    }
}

/** Where the text goes, and what kinds of it are understood; [nothing], that the text as it is names no server. */
@Composable
private fun PasteText(text: TextFieldState, nothing: Boolean) {
    LunaSheetTitle(stringResource(Res.string.st3_import_mcp_title))
    AdminSheetWords(stringResource(Res.string.st3_import_mcp_hint))
    TextField(
        text, Modifier.padding(start = LunaSheetCardEdge, end = LunaSheetCardEdge, top = 20.dp),
        label = stringResource(Res.string.st3_import_mcp_paste), placeholder = "npx -y @modelcontextprotocol/server-filesystem ~/notes",
        error = if (nothing) stringResource(Res.string.st3_import_mcp_nothing) else null, singleLine = false, maxLines = 10,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
    )
}

/** What a server will run, in plain words for the question before it is added. */
internal fun describe(name: String, e: McpImportEntry): String = buildString {
    append(name).append(": ")
    if (e.url != null) {
        append(e.url)
        if (e.bearerToken != null) append(" (Authorization: Bearer …)")
    } else {
        append(listOfNotNull(e.command).plus(e.args).joinToString(" ") { if (it.any(Char::isWhitespace)) "\"$it\"" else it })
        if (e.env.isNotEmpty()) append("\n").append(e.env.entries.joinToString("\n") { (k, v) -> "$k=$v" })
    }
}

/** One server found: its name, which can be changed, and in a well what Hermes will start or call, whole. */
@Composable
private fun WhatItRuns(server: FoundServer) {
    val entry = server.entry
    val url = entry.url
    Column(Modifier.fillMaxWidth().padding(horizontal = LunaSheetCardEdge), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TextField(server.name, label = stringResource(Res.string.gwadmin_field_name), keyboardOptions = KeyboardOptions(autoCorrectEnabled = false))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(Theme[radii][radiusMedium])).background(Theme[colors][well]).padding(horizontal = LunaSheetRowEdge, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (url != null) {
                NamedCode(stringResource(Res.string.st3_import_url), url)
                if (entry.bearerToken != null) NamedCode(stringResource(Res.string.st3_import_auth), "Authorization: Bearer ••••")
            } else {
                NamedCode(stringResource(Res.string.st3_import_command), entry.command.orEmpty())
                if (entry.args.isNotEmpty()) NamedCode(stringResource(Res.string.st3_import_args), entry.args.joinToString("\n"))
                if (entry.env.isNotEmpty()) NamedCode(stringResource(Res.string.st3_import_env), entry.env.entries.joinToString("\n") { (k, v) -> "$k=$v" })
            }
        }
        if (url == null) {
            Text(
                stringResource(Res.string.st3_import_runs_on_gateway), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary],
                modifier = Modifier.padding(horizontal = LunaSheetRowEdge),
            )
        }
        if (entry.dropped.isNotEmpty()) {
            AdminOutcome(
                stringResource(Res.string.st3_import_dropped, entry.dropped.joinToString(", ")), running = false, failed = true,
                modifier = Modifier.padding(horizontal = LunaSheetRowEdge),
            )
        }
    }
}

@Composable
private fun NamedCode(name: String, value: String) {
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(name, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        Text(value, style = Theme[typography][code], color = Theme[colors][text])
    }
}

/**
 * Over a server's tool switches: whether they're saved as "all but these" (exclude) or "only these" (include), which is
 * what becomes of tools the server adds later.
 */
@Composable
fun McpFilterModeRow(asInclude: Boolean, onChange: (Boolean) -> Unit) {
    Column(Modifier.fillMaxWidth().selectableGroup()) {
        FilterMode(stringResource(Res.string.st3_filter_exclude), stringResource(Res.string.st3_filter_exclude_hint), selected = !asInclude) { onChange(false) }
        FilterMode(stringResource(Res.string.st3_filter_include), stringResource(Res.string.st3_filter_include_hint), selected = asInclude) { onChange(true) }
    }
}

@Composable
private fun FilterMode(name: String, line: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .handCursor()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 56.dp)
            .padding(horizontal = LunaRowInset, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(name, style = lunaRowWords, color = Theme[colors][text])
            Text(line, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
        RadioMark(selected)
    }
}
