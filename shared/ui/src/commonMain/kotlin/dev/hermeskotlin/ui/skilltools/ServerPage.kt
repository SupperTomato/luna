package dev.hermeskotlin.ui.skilltools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.capabilities.McpServer
import dev.hermeskotlin.core.capabilities.McpTestResult
import dev.hermeskotlin.core.capabilities.McpTool
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.LogIn
import dev.hermeskotlin.designsystem.icons.Plug
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.admin.AdminCodeLine
import dev.hermeskotlin.ui.admin.AdminHeadWorld
import dev.hermeskotlin.ui.admin.AdminOutcome
import dev.hermeskotlin.ui.admin.AdminPage
import dev.hermeskotlin.ui.admin.AdminPageKey
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.CapabilitiesActions
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.SwitchRow
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** How a server stands: switched on or off, or what is going on with it, which comes before that. */
internal enum class ServerSign { On, Off, Connecting, Failed, SigningIn }

/** [tests] holds what each test found; a server in it with nothing found yet is being tested. [signingIn] is the one whose sign-in waits in the browser. */
internal fun serverSign(server: McpServer, tests: Map<String, McpTestResult?>, signingIn: String?): ServerSign = when {
    signingIn == server.name -> ServerSign.SigningIn
    server.name in tests && tests[server.name] == null -> ServerSign.Connecting
    tests[server.name]?.ok == false -> ServerSign.Failed
    server.enabled -> ServerSign.On
    else -> ServerSign.Off
}

/** The small moon a server's world wears for it. */
internal fun ServerSign.mark(): WorldMark = when (this) {
    ServerSign.On -> WorldMark(1f, PhaseTone.Lit)
    ServerSign.Off -> WorldMark(0f, PhaseTone.Quiet)
    ServerSign.Connecting -> WorldMark(0.5f, PhaseTone.Working)
    ServerSign.Failed, ServerSign.SigningIn -> WorldMark(1f, PhaseTone.NeedsYou)
}

/** On or off and which plugin it is from, then the [news] of it, or without any how Hermes reaches it. */
@Composable
internal fun serverLine(server: McpServer, news: String? = null): String = listOfNotNull(
    stringResource(if (server.enabled) Res.string.gwa3_on else Res.string.gwa3_off),
    server.plugin?.let { stringResource(Res.string.sessions_mcp_from_plugin, it) },
    news ?: when (server.transport) {
        "http" -> stringResource(Res.string.moon_skills_server_network)
        "stdio" -> stringResource(Res.string.moon_skills_server_program)
        else -> null
    },
).joinToString(", ")

/** What a test or a sign-in has come to so far, to go after a comma; null when there was neither. */
@Composable
internal fun serverNews(sign: ServerSign, test: McpTestResult?): String? = when {
    sign == ServerSign.SigningIn -> stringResource(Res.string.moon_skills_server_waits)
    sign == ServerSign.Connecting -> stringResource(Res.string.moon_skills_server_connecting)
    sign == ServerSign.Failed -> stringResource(Res.string.moon_skills_server_failed)
    test?.ok == true -> pluralStringResource(Res.plurals.moon_skills_server_answers, test.tools.size, test.tools.size)
    else -> null
}

/**
 * One MCP server: its switch, signing in to it where it asks for that, and a test of the connection, which is also what
 * finds the tools it brings. A plugin's server is the plugin's to switch, and the page says so in the switch's place.
 */
@Composable
internal fun ServerPage(server: McpServer, tests: Map<String, McpTestResult?>, signingIn: String?, actions: CapabilitiesActions, onBack: () -> Unit) {
    val sign = serverSign(server, tests, signingIn)
    val test = tests[server.name]
    AdminPage(server.name, onBack, subtitle = serverLine(server), actions = { AdminHeadWorld(server.name, sign.mark()) }) {
        val plugin = server.plugin
        if (plugin == null) {
            LunaGroup(title = null) {
                SwitchRow(stringResource(Res.string.moon_skills_use), null, server.enabled, { actions.setServerEnabled(server, it) })
            }
        } else {
            PageParagraph(stringResource(Res.string.moon_skills_server_plugin, plugin))
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val asksToSignIn = server.auth == "oauth" && server.transport == "http"
            if (asksToSignIn) {
                val active = signingIn == server.name
                AdminPageKey(
                    stringResource(if (active) Res.string.common_cancel else Res.string.signin_title), onClick = { actions.signIn(server) },
                    enabled = active || signingIn == null, icon = Glyphs.LogIn.takeIf { !active },
                    variant = if (active) ButtonVariant.Secondary else ButtonVariant.Primary,
                )
            }
            AdminPageKey(
                stringResource(Res.string.moon_skills_server_test), onClick = { actions.testServer(server) }, loading = sign == ServerSign.Connecting,
                icon = Glyphs.Plug, variant = if (asksToSignIn) ButtonVariant.Secondary else ButtonVariant.Primary,
            )
            val failed = sign == ServerSign.Failed
            val news = if (failed) test?.error?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.sessions_mcp_connect_failed) else serverNews(sign, test)
            if (news != null) {
                AdminOutcome(
                    news.replaceFirstChar { it.uppercase() }, running = sign == ServerSign.Connecting || sign == ServerSign.SigningIn, failed = failed,
                    modifier = Modifier.padding(start = LunaRowInset, end = LunaRowInset, top = 4.dp),
                )
            }
        }
        PagePart(stringResource(Res.string.moon_skills_server_brings)) {
            when {
                test?.ok != true -> PageParagraph(stringResource(Res.string.moon_skills_server_untested))
                test.tools.isEmpty() -> PageParagraph(stringResource(Res.string.moon_skills_server_no_tools))
                else -> for (tool in test.tools) ToolLine(tool)
            }
        }
        if (server.target.isNotBlank()) {
            PagePart(stringResource(Res.string.moon_skills_server_address)) { AdminCodeLine(server.target) }
        }
    }
}

/** A tool by the name Hermes calls it, and the first line on what it does. */
@Composable
private fun ToolLine(tool: McpTool) {
    Column(Modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 5.dp).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(tool.name, style = Theme[typography][code], color = Theme[colors][text])
        val line = tool.description.trim().lineSequence().first()
        if (line.isNotEmpty()) Text(line, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
    }
}
