package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.phone.PhoneTool
import dev.hermeskotlin.core.phone.access.PhoneAgentAccess
import dev.hermeskotlin.core.phone.tools3.PhoneTools3
import dev.hermeskotlin.core.phonetools4.THEFT_TOOLS
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.PhoneTools3Settings
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Images
import dev.hermeskotlin.designsystem.icons.Megaphone
import dev.hermeskotlin.designsystem.icons.PhoneIncoming
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.icons.Send
import dev.hermeskotlin.designsystem.icons.SlidersHorizontal
import dev.hermeskotlin.designsystem.icons.Video
import dev.hermeskotlin.designsystem.icons.Wifi
import dev.hermeskotlin.designsystem.icons.Wrench
import dev.hermeskotlin.designsystem.icons.Zap
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/*
 * Settings → Phone tools for the round-3 tools: each tool's name, what it does and its icon, the choices on its page once
 * it's on, the page's switch for tap-to-run actions, and the grants on an agent's access page. Called from
 * PhoneToolsScreen.kt and PhoneAccessSettings.kt with one line each.
 */

internal val PhoneTool.tools3TitleRes: StringResource
    get() = when (this) {
        PhoneTool.Media -> Res.string.pt3_tool_media
        PhoneTool.Speak -> Res.string.pt3_tool_speak
        PhoneTool.Intent -> Res.string.pt3_tool_intent
        PhoneTool.Photos -> Res.string.pt3_tool_photos
        PhoneTool.CallLog -> Res.string.pt3_tool_calllog
        PhoneTool.Compose -> Res.string.pt3_tool_compose
        PhoneTool.Wifi -> Res.string.pt3_tool_wifi
        PhoneTool.ScreenRecord -> Res.string.pt3_tool_screenrec
        PhoneTool.LunaSettings -> Res.string.ea3_tool_settings
        // Round 4 (Messages4Settings.kt).
        else -> phoneControl4TitleRes(this) ?: messages4TitleRes(this) ?: phoneTools4TitleRes(this) ?: vehicle5TitleRes(this) ?: Res.string.settings_phone_tools
    }

internal val PhoneTool.tools3DetailRes: StringResource
    get() = when (this) {
        PhoneTool.Media -> Res.string.pt3_tool_media_detail
        PhoneTool.Speak -> Res.string.pt3_tool_speak_detail
        PhoneTool.Intent -> Res.string.pt3_tool_intent_detail
        PhoneTool.Photos -> Res.string.pt3_tool_photos_detail
        PhoneTool.CallLog -> Res.string.pt3_tool_calllog_detail
        PhoneTool.Compose -> Res.string.pt3_tool_compose_detail
        PhoneTool.Wifi -> Res.string.pt3_tool_wifi_detail
        PhoneTool.ScreenRecord -> Res.string.pt3_tool_screenrec_detail
        PhoneTool.LunaSettings -> Res.string.ea3_tool_settings_detail
        else -> phoneControl4DetailRes(this) ?: messages4DetailRes(this) ?: phoneTools4DetailRes(this) ?: vehicle5DetailRes(this) ?: Res.string.settings_phone_tools
    }

internal val PhoneTool.tools3Icon: ImageVector
    get() = when (this) {
        PhoneTool.Media -> Glyphs.Play
        PhoneTool.Speak -> Glyphs.Megaphone
        PhoneTool.Intent -> Glyphs.Zap
        PhoneTool.Photos -> Glyphs.Images
        PhoneTool.CallLog -> Glyphs.PhoneIncoming
        PhoneTool.Compose -> Glyphs.Send
        PhoneTool.Wifi -> Glyphs.Wifi
        PhoneTool.ScreenRecord -> Glyphs.Video
        PhoneTool.LunaSettings -> Glyphs.SlidersHorizontal
        else -> phoneControl4Icon(this) ?: messages4Icon(this) ?: phoneTools4Icon(this) ?: vehicle5Icon(this) ?: Glyphs.Wrench
    }

/** Whether [tool]'s choices have a page of their own in Settings, so that all its page here has is the way there. */
internal fun toolHasOwnPage(tool: PhoneTool): Boolean = tool == PhoneTool.Control || messages4TitleRes(tool) != null || tool in THEFT_TOOLS

/** What [tool] lets the user choose on its page, once it's on (an empty call for a tool with nothing more). */
@Composable
internal fun PhoneTools3ToolRows(tool: PhoneTool, settings: AppSettings, onSettings: ((AppSettings) -> AppSettings) -> Unit) {
    val platform = rememberPhoneTools3Platform()
    fun change(edit: (PhoneTools3Settings) -> PhoneTools3Settings) = onSettings { it.copy(phoneTools3 = edit(it.phoneTools3)) }
    val mine = settings.phoneTools3
    when (tool) {
        PhoneTool.Alarms -> {
            DeviceSwitch(
                title = stringResource(Res.string.pt3_alarms_in_app_title),
                short = stringResource(Res.string.moon_device_alarms_short),
                full = stringResource(Res.string.pt3_alarms_in_app_detail),
                checked = mine.alarmsInApp,
                onCheckedChange = { on ->
                    change { it.copy(alarmsInApp = on) }
                    // Asked for only now, when the user chose it.
                    if (on && platform.missing(PhoneTools3Need.ExactAlarms)) platform.request(PhoneTools3Need.ExactAlarms)
                },
            )
            if (mine.alarmsInApp) {
                NeedRow(platform, PhoneTools3Need.ExactAlarms, Res.string.pt3_alarms_allow_exact)
                NeedRow(platform, PhoneTools3Need.FullScreen, Res.string.pt3_alarms_allow_full_screen)
            }
        }
        PhoneTool.Compose -> {
            DeviceSwitch(
                title = stringResource(Res.string.pt3_compose_call_direct_title),
                short = stringResource(Res.string.moon_device_call_direct_short),
                full = stringResource(Res.string.pt3_compose_call_direct_detail),
                checked = mine.callDirect,
                onCheckedChange = { on ->
                    change { it.copy(callDirect = on) }
                    if (on && platform.missing(PhoneTools3Need.CallPhone)) platform.request(PhoneTools3Need.CallPhone)
                },
            )
            if (mine.callDirect) NeedRow(platform, PhoneTools3Need.CallPhone, Res.string.pt3_compose_allow_call)
            Divider()
            DeviceSwitch(
                title = stringResource(Res.string.pt3_compose_sms_direct_title),
                short = stringResource(Res.string.moon_device_sms_direct_short),
                full = stringResource(Res.string.pt3_compose_sms_direct_detail),
                checked = mine.smsDirect,
                onCheckedChange = { on ->
                    change { it.copy(smsDirect = on) }
                    if (on && platform.missing(PhoneTools3Need.SendSms)) platform.request(PhoneTools3Need.SendSms)
                },
            )
            if (mine.smsDirect) NeedRow(platform, PhoneTools3Need.SendSms, Res.string.pt3_compose_allow_sms)
        }
        PhoneTool.Intent -> PhoneTools3Allowlist(mine.intentAllow) { list -> change { it.copy(intentAllow = list) } }
        // Round 4: screen control's page (PhoneControl4Settings.kt).
        PhoneTool.Control -> PhoneControl4ToolRows(tool)
        // Round 4: the way to Messages and notifications (Messages4Settings.kt); phonetools4's (PhoneTools4Settings.kt).
        else -> {
            Messages4ToolRows(tool)
            PhoneTools4ToolRows(tool, settings, onSettings)
        }
    }
}

/** The approval's words for the round-3 tools that read something and ask first; null for the others. */
internal fun tools3ApprovalTitle(tool: PhoneTool): StringResource? = when (tool) {
    PhoneTool.Photos -> Res.string.pt3_approval_photos
    PhoneTool.CallLog -> Res.string.pt3_approval_calllog
    else -> messages4ApprovalTitle(tool)
}

/** Allow [need], while Android still needs it. */
@Composable
private fun NeedRow(platform: PhoneTools3Platform, need: PhoneTools3Need, label: StringResource) {
    if (!platform.missing(need)) return
    Divider()
    DeviceNeed(stringResource(Res.string.moon_device_needs_android), stringResource(label), onClick = { platform.request(need) })
}

/** On the page's pane for what stands in chats: a tile under a reply for each phone action the agent writes. */
@Composable
internal fun PhoneTools3ChatRow(settings: AppSettings, onSettings: ((AppSettings) -> AppSettings) -> Unit) {
    DeviceSwitch(
        title = stringResource(Res.string.pt3_tiles_title),
        short = stringResource(Res.string.moon_device_tiles_short),
        full = stringResource(Res.string.pt3_tiles_detail),
        checked = settings.phoneTools3.actionTiles,
        onCheckedChange = { on -> onSettings { it.copy(phoneTools3 = it.phoneTools3.copy(actionTiles = on)) } },
    )
}

/**
 * On an agent's access page: Luna's own round-3 tools, each given to this agent or not. Like the other grants,
 * one only counts while its tool is switched on, which is all there is to say of it: what it does stands on its own page.
 */
@Composable
internal fun PhoneTools3AgentGrants(agent: PhoneAgentAccess, enabled: Set<PhoneTool>, onChange: (PhoneAgentAccess) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LunaGroup(stringResource(Res.string.pt3_agent_section)) {
            for (tool in PhoneTools3.TOOLS) {
                val grant = PhoneTools3.grantFor(tool) ?: continue
                Divider()
                SwitchRow(
                    title = stringResource(tool.titleRes),
                    detail = if (tool !in enabled) stringResource(Res.string.p3access_tool_off, stringResource(tool.titleRes)) else null,
                    checked = grant in agent.grants,
                    onCheckedChange = { on -> onChange(agent.copy(grants = if (on) agent.grants + grant else agent.grants - grant)) },
                )
            }
        }
        LunaCaption(stringResource(Res.string.pt3_agent_note), modifier = Modifier.padding(horizontal = LunaRowInset))
    }
}
