package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.phone.PhoneTool
import dev.hermeskotlin.core.phone.access.ConnectorStatus
import dev.hermeskotlin.core.phone.access.PhoneAccessOps
import dev.hermeskotlin.core.phone.access.PhoneActivity
import dev.hermeskotlin.core.phone.access.PhoneAgentAccess
import dev.hermeskotlin.core.phone.access.PhoneApprovalGrant
import dev.hermeskotlin.core.phone.access.PhoneApprovalSpan
import dev.hermeskotlin.core.phone.access.PhonePerson
import dev.hermeskotlin.core.phone.enabledPhoneTools
import dev.hermeskotlin.core.phone.tools3.PhoneTools3
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Bot
import dev.hermeskotlin.designsystem.icons.Clock
import dev.hermeskotlin.designsystem.icons.Contact
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.HeartPulse
import dev.hermeskotlin.designsystem.icons.History
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.resources.*
import kotlin.time.Clock
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Settings → Phone tools, phone access: the official connector (phone tools on a Hermes without herald-push) with what
 * each agent may use, approvals given for a while, the people list and daily Health summaries, the phone-data guard and
 * the activity log. Called from the Phone tools page with one line; the pages open over it.
 */
@Composable
internal fun PhoneAccessSections(
    settings: AppSettings,
    onPhone: Boolean,
    status: ConnectorStatus,
    agents: List<PhoneAgentAccess>,
    approvals: List<PhoneApprovalGrant>,
    people: Int,
    activity: Int,
    onConnector: (Boolean) -> Unit,
    onOpen: (PhoneAccessPage) -> Unit,
    onRevoke: (String) -> Unit,
    onRevokeAll: () -> Unit,
    onSettings: ((AppSettings) -> AppSettings) -> Unit,
    nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
) {
    if (onPhone && settings.phoneTools) {
        LunaGroup(stringResource(Res.string.p3access_section_connector)) {
            DeviceSwitch(
                title = stringResource(Res.string.p3access_connector_title),
                short = connectorLine(settings, status),
                full = stringResource(Res.string.p3access_connector_detail) + " " + stringResource(Res.string.p3access_connector_note),
                checked = settings.phoneConnector,
                onCheckedChange = onConnector,
            )
            if (settings.phoneConnector) {
                Divider()
                // What each agent can do with the phone, said before anything is shared.
                NavRow(stringResource(Res.string.p3access_agents_title), agentsLine(settings, agents), Glyphs.Bot, onClick = { onOpen(PhoneAccessPage.Agents) })
            }
        }
    }
    if (approvals.isNotEmpty()) {
        LunaGroup(stringResource(Res.string.p3access_section_approvals), flat = true) {
            for (grant in approvals) ApprovalRow(grant, nowMillis, onRevoke = { onRevoke(grant.tool) })
            if (approvals.size > 1) {
                DeviceKeys { Button(stringResource(Res.string.p3access_revoke_all), onClick = onRevokeAll, variant = ButtonVariant.Secondary, size = ButtonSize.Small) }
            }
        }
    }
    if (onPhone) {
        LunaGroup(stringResource(Res.string.p3access_section_shared), flat = true) {
            NavRow(
                stringResource(Res.string.p3access_people_title),
                if (people == 0) stringResource(Res.string.p3access_people_none) else stringResource(Res.string.p3access_people_count, people),
                Glyphs.Contact,
                onClick = { onOpen(PhoneAccessPage.People) },
            )
            NavRow(
                stringResource(Res.string.p3access_health_sync_title),
                stringResource(if (settings.healthDailySync) Res.string.p3access_health_sync_on else Res.string.p3access_health_sync_off),
                Glyphs.HeartPulse,
                onClick = { onOpen(PhoneAccessPage.HealthSync) },
            )
        }
    }
    LunaGroup(stringResource(Res.string.p3access_section_privacy)) {
        DeviceSwitch(
            title = stringResource(Res.string.p3access_guard_title),
            short = stringResource(Res.string.moon_device_guard_short),
            full = stringResource(Res.string.p3access_guard_detail),
            checked = settings.phoneDataGuard,
            onCheckedChange = { on -> onSettings { it.copy(phoneDataGuard = on) } },
        )
        Divider()
        NavRow(
            stringResource(Res.string.p3access_log_title),
            if (activity == 0) stringResource(Res.string.p3access_log_empty) else stringResource(Res.string.p3access_log_count, activity),
            Glyphs.History,
            onClick = { onOpen(PhoneAccessPage.Activity) },
        )
    }
}

@Composable
private fun connectorLine(settings: AppSettings, status: ConnectorStatus): String {
    if (!settings.phoneConnector) return stringResource(Res.string.moon_device_connector_short)
    return when (status.state) {
        ConnectorStatus.State.Off, ConnectorStatus.State.Checking -> stringResource(Res.string.p3access_connector_checking)
        ConnectorStatus.State.Offline -> stringResource(Res.string.phone_status_offline)
        ConnectorStatus.State.HeraldPush -> stringResource(Res.string.p3access_connector_herald_push)
        ConnectorStatus.State.NotInstalled -> stringResource(Res.string.p3access_connector_missing)
        ConnectorStatus.State.NoAgents -> stringResource(Res.string.p3access_connector_no_agents)
        ConnectorStatus.State.On -> stringResource(Res.string.p3access_connector_on, status.registered.sorted().joinToString(", "))
        ConnectorStatus.State.Failed -> status.detail ?: stringResource(Res.string.phone_status_refused)
    }
}

/** Which agent may use what, an agent to a line; that none can, while none has anything. */
@Composable
private fun agentsLine(settings: AppSettings, agents: List<PhoneAgentAccess>): String {
    val names = grantNames()
    val lines = agents.mapNotNull { agent ->
        val grants = agent.effectiveGrants(settings.enabledPhoneTools())
        if (grants.isEmpty()) null else agent.profile + ": " + grants.joinToString(", ") { names[it] ?: it }
    }
    return if (lines.isEmpty()) stringResource(Res.string.p3access_agents_none) else lines.joinToString("\n")
}

/** A tool that runs without asking for now, how long still, and the button that ends it. */
@Composable
private fun ApprovalRow(grant: PhoneApprovalGrant, nowMillis: Long, onRevoke: () -> Unit) {
    val tool = PhoneTool.byId(grant.tool)
    val name = tool?.let { stringResource(it.titleRes) } ?: grant.tool
    val left = ((grant.untilMillis - nowMillis) / 60_000).coerceAtLeast(1)
    DeviceThing(
        tool?.icon ?: Glyphs.Clock,
        name,
        when {
            grant.untilMillis == Long.MAX_VALUE -> stringResource(Res.string.p3access_until_revoked)
            left >= 60 -> stringResource(Res.string.p3access_hours_left, ((left + 30) / 60).toInt())
            else -> stringResource(Res.string.p3access_minutes_left, left.toInt())
        },
    ) {
        IconButton(Glyphs.Trash2, stringResource(Res.string.p3access_revoke, name), onClick = onRevoke)
    }
}

/** Allow for a while, under a phone tool's question in Luna: the next changes of that tool run without asking. */
@Composable
internal fun PhoneQuestionTimedAllow(allowFor: (PhoneApprovalSpan) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.p3access_allow_for), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(stringResource(Res.string.p3access_span_10_min), onClick = { allowFor(PhoneApprovalSpan.TenMinutes) }, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
            Button(stringResource(Res.string.p3access_span_hour), onClick = { allowFor(PhoneApprovalSpan.Hour) }, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
            Button(stringResource(Res.string.p3access_span_revoked), onClick = { allowFor(PhoneApprovalSpan.UntilRevoked) }, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
        }
    }
}

/** The page [page] opens over Settings → Phone tools. */
@Composable
internal fun PhoneAccessPages(
    page: PhoneAccessPage,
    viewModel: PhoneAccessViewModel,
    toolAccess: PhoneToolAccess,
    onOpen: (PhoneAccessPage) -> Unit,
    onBack: () -> Unit,
) {
    PlatformBackHandler(enabled = true, onBack = onBack)
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val agents by viewModel.agents.collectAsStateWithLifecycle()
    val platform = rememberPhoneAccessPlatform { viewModel.addPeople(it) }
    when (page) {
        PhoneAccessPage.Agents -> {
            val profiles by viewModel.profiles.collectAsStateWithLifecycle()
            val names = grantNames()
            LaunchedEffect(Unit) { viewModel.refresh() }
            DevicePage(stringResource(Res.string.p3access_agents_title), onBack, state = stringResource(Res.string.p3access_agents_intro)) {
                LunaGroup(null, flat = true) {
                    for (profile in profiles) {
                        val agent = agents.firstOrNull { it.profile == profile }
                        val grants = agent?.effectiveGrants(settings.enabledPhoneTools()).orEmpty()
                        AgentRow(
                            profile,
                            if (grants.isEmpty()) stringResource(Res.string.p3access_agent_nothing) else grants.joinToString(", ") { names[it] ?: it },
                            onOpen = { onOpen(PhoneAccessPage.Agent(profile)) },
                        )
                    }
                }
            }
        }
        is PhoneAccessPage.Agent -> AgentPage(page.profile, viewModel, settings, toolAccess, platform, onBack)
        PhoneAccessPage.People -> PeoplePage(viewModel, platform, onBack)
        PhoneAccessPage.Activity -> ActivityPage(viewModel, onBack)
        PhoneAccessPage.HealthSync -> HealthSyncPage(viewModel, settings, platform, onBack)
    }
}

/** An agent on the list, by its own world, with what it may use. */
@Composable
private fun AgentRow(profile: String, said: String, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = LunaRowInset, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        World(profile, size = LunaMarkColumn)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(profile, style = lunaRowWords, color = Theme[colors][text])
            LunaCaption(said)
        }
    }
}

/** What one agent may use: its grants, then the calendars, Health categories and contact details within them. */
@Composable
private fun AgentPage(
    profile: String,
    viewModel: PhoneAccessViewModel,
    settings: AppSettings,
    toolAccess: PhoneToolAccess,
    platform: PhoneAccessPlatform,
    onBack: () -> Unit,
) {
    val agents by viewModel.agents.collectAsStateWithLifecycle()
    val agent = agents.firstOrNull { it.profile == profile } ?: PhoneAgentAccess(profile)
    val calendars by viewModel.deviceCalendars.collectAsStateWithLifecycle()
    val calendarNeeds = toolAccess.missing(PhoneTool.Calendar)
    LaunchedEffect(calendarNeeds) { viewModel.loadCalendars() }
    val enabled = settings.enabledPhoneTools()
    var removing by remember { mutableStateOf(false) }
    fun save(change: (PhoneAgentAccess) -> PhoneAgentAccess) = viewModel.setAgent(change(agent))
    DevicePage(stringResource(Res.string.p3access_agent_title, profile), onBack, state = stringResource(Res.string.p3access_agent_intro)) {
        LunaGroup(stringResource(Res.string.p3access_section_grants)) {
            for (grant in PhoneAccessOps.GRANTS) {
                Divider()
                val tool = PhoneAccessOps.toolFor(grant)
                val toolOff = tool != null && tool !in enabled
                SwitchRow(
                    title = stringResource(grantTitle(grant)),
                    detail = if (toolOff && tool != null) stringResource(Res.string.p3access_tool_off, stringResource(tool.titleRes)) else stringResource(grantDetail(grant)),
                    checked = grant in agent.grants,
                    onCheckedChange = { on -> save { it.copy(grants = if (on) it.grants + grant else it.grants - grant) } },
                )
            }
        }
        val calendarGrant = PhoneAccessOps.CALENDAR_READ in agent.grants || PhoneAccessOps.CALENDAR_WRITE in agent.grants
        if (calendarGrant) {
            LunaGroup(stringResource(Res.string.p3access_section_calendars)) {
                if (calendarNeeds != null) {
                    DeviceNeed(stringResource(calendarNeeds), stringResource(Res.string.phone_allow), onClick = { toolAccess.request(PhoneTool.Calendar) }, lead = true)
                } else if (calendars.isEmpty()) {
                    LunaCaption(stringResource(Res.string.p3access_no_calendars), modifier = Modifier.padding(horizontal = LunaRowInset, vertical = 14.dp))
                }
                for (cal in calendars) {
                    Divider()
                    val shared = agent.calendars.firstOrNull { it.id == cal.id }
                    SwitchRow(
                        title = cal.title,
                        detail = stringResource(
                            when {
                                shared == null -> Res.string.p3access_calendar_not_shared
                                shared.writable -> Res.string.p3access_calendar_writable
                                else -> Res.string.p3access_calendar_read_only
                            },
                        ),
                        checked = shared != null,
                        onCheckedChange = { on ->
                            save { a ->
                                a.copy(calendars = if (on) (a.calendars + cal.copy(writable = false)).take(PhoneAgentAccess.MAX_CALENDARS) else a.calendars.filter { it.id != cal.id })
                            }
                        },
                    )
                    if (shared != null && cal.writable && PhoneAccessOps.CALENDAR_WRITE in agent.grants) {
                        SwitchRow(
                            title = stringResource(Res.string.p3access_calendar_add_here),
                            detail = null,
                            checked = shared.writable,
                            onCheckedChange = { on -> save { a -> a.copy(calendars = a.calendars.map { if (it.id == cal.id) it.copy(writable = on) else it }) } },
                        )
                    }
                }
            }
        }
        val healthRead = if (PhoneAccessOps.HEALTH_READ in agent.grants) agent.healthRead else emptySet()
        val healthWrite = if (PhoneAccessOps.HEALTH_WRITE in agent.grants) agent.healthWrite else emptySet()
        LunaGroup(stringResource(Res.string.moon_device_agent_reach)) {
            if (PhoneAccessOps.HEALTH_READ in agent.grants) {
                MetricsRow(Res.string.p3access_section_health_read, PhoneAccessOps.HEALTH_READABLE, agent.healthRead) { metric, on ->
                    save { it.copy(healthRead = if (on) it.healthRead + metric else it.healthRead - metric) }
                }
            }
            if (PhoneAccessOps.HEALTH_WRITE in agent.grants) {
                Divider()
                MetricsRow(Res.string.p3access_section_health_write, PhoneAccessOps.HEALTH_LOGGABLE, agent.healthWrite) { metric, on ->
                    save { it.copy(healthWrite = if (on) it.healthWrite + metric else it.healthWrite - metric) }
                }
            }
            if (platform.healthMissing(healthRead, healthWrite)) {
                Divider()
                DeviceNeed(
                    stringResource(Res.string.moon_device_needs_health), stringResource(Res.string.p3access_allow_health),
                    onClick = { platform.requestHealth(healthRead, healthWrite) },
                )
            }
            if (PhoneAccessOps.CONTACTS_READ in agent.grants) {
                Divider()
                DeviceMany(
                    title = stringResource(Res.string.p3access_section_contact_fields),
                    none = stringResource(Res.string.moon_device_none_picked),
                    options = PhoneAccessOps.CONTACT_FIELDS.map { DeviceOption(it, stringResource(contactFieldLabel(it))) },
                    picked = agent.contactFields,
                    onPick = { field, on -> save { it.copy(contactFields = if (on) it.contactFields + field else it.contactFields - field) } },
                )
            }
        }
        // Round 3's tools (PhoneTools3Settings.kt).
        PhoneTools3AgentGrants(agent, enabled) { viewModel.setAgent(it) }
        DeviceDanger(stringResource(Res.string.p3access_agent_remove)) { removing = true }
    }
    SureDialog(
        visible = removing,
        title = stringResource(Res.string.p3access_agent_remove_title, profile),
        message = stringResource(Res.string.p3access_agent_remove_message),
        confirm = stringResource(Res.string.common_remove),
        onDismiss = { removing = false },
    ) {
        removing = false
        viewModel.removeAgent(profile)
        onBack()
    }
}

/** Which Health categories go along: their names on the row, all of them behind it. */
@Composable
private fun MetricsRow(title: StringResource, metrics: List<String>, chosen: Set<String>, onChange: (String, Boolean) -> Unit) {
    DeviceMany(
        title = stringResource(title),
        none = stringResource(Res.string.moon_device_none_picked),
        options = metrics.map { DeviceOption(it, stringResource(metricLabel(it))) },
        picked = chosen,
        onPick = onChange,
    )
}

/** Asks before something that can't be taken back: only here is there a key in the danger colour. */
@Composable
private fun SureDialog(visible: Boolean, title: String, message: String?, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    Dialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = title,
        message = message,
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(confirm, onClick = onConfirm, variant = ButtonVariant.Danger, size = ButtonSize.Small)
        },
    )
}

/** The people list: who to tell Hermes about, with who they are to the user. With nobody on it, what becomes of it is said first. */
@Composable
private fun PeoplePage(viewModel: PhoneAccessViewModel, platform: PhoneAccessPlatform, onBack: () -> Unit) {
    val people by viewModel.people.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<PhonePerson?>(null) }
    var clearing by remember { mutableStateOf(false) }
    val pick = platform.pickPeople
    val add: (@Composable () -> Unit)? = if (pick == null) null else ({ Button(stringResource(Res.string.p3access_people_add), onClick = pick) })
    val title = stringResource(Res.string.p3access_people_title)
    if (people.isEmpty()) {
        DevicePage(title, onBack, scroll = null) {
            EmptyState(Glyphs.Contact, stringResource(Res.string.p3access_people_none), stringResource(Res.string.p3access_people_intro), action = add)
        }
    } else {
        DevicePage(title, onBack) {
            DeviceIntro(stringResource(Res.string.moon_device_people_short), stringResource(Res.string.p3access_people_intro))
            LunaGroup(null, flat = true) {
                for (person in people) LunaLinkRow(person.name, personLine(person), Glyphs.Contact, onClick = { editing = person })
            }
            LunaGroup(null, flat = true) {
                if (add != null) DeviceKeys(add)
                DeviceDanger(stringResource(Res.string.p3access_people_clear)) { clearing = true }
            }
        }
    }
    PersonDialog(editing, onDismiss = { editing = null }, onSave = { id, relation, birthday ->
        viewModel.setRelation(id, relation)
        viewModel.setBirthday(id, birthday)
        editing = null
    }, onRemove = {
        viewModel.removePerson(it)
        editing = null
    })
    SureDialog(
        visible = clearing,
        title = stringResource(Res.string.p3access_people_clear_title),
        message = stringResource(Res.string.p3access_people_clear_message),
        confirm = stringResource(Res.string.common_remove),
        onDismiss = { clearing = false },
    ) {
        clearing = false
        viewModel.clearPeople()
    }
}

/** Who [person] is and when their birthday is; until something is known, that a tap says it. */
@Composable
private fun personLine(person: PhonePerson): String =
    listOfNotNull(person.relation, person.birthday?.let { stringResource(Res.string.p3access_birthday_line, it) })
        .joinToString(", ").ifEmpty { stringResource(Res.string.p3access_person_tap) }

@Composable
private fun PersonDialog(person: PhonePerson?, onDismiss: () -> Unit, onSave: (String, String, String?) -> Unit, onRemove: (String) -> Unit) {
    // Kept while the dialog fades out, so its words don't go blank first.
    var shown by remember { mutableStateOf(person) }
    if (person != null) shown = person
    val p = shown ?: return
    val relation = remember(p.id) { TextFieldState(p.relation.orEmpty()) }
    val birthday = remember(p.id) { TextFieldState(p.birthday.orEmpty()) }
    Dialog(
        visible = person != null,
        onDismissRequest = onDismiss,
        title = p.name,
        actions = {
            Button(stringResource(Res.string.common_remove), onClick = { onRemove(p.id) }, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.p3access_save), onClick = {
                onSave(p.id, relation.text.toString(), birthday.text.toString().trim().ifEmpty { null })
            }, size = ButtonSize.Small)
        },
    ) {
        TextField(relation, label = stringResource(Res.string.p3access_relation_label), placeholder = stringResource(Res.string.p3access_relation_hint))
        TextField(birthday, label = stringResource(Res.string.p3access_birthday_label), placeholder = "1990-04-21")
    }
}

/** Every action and lookup the agent ran on the phone, newest first, to copy out or clear. */
@Composable
private fun ActivityPage(viewModel: PhoneAccessViewModel, onBack: () -> Unit) {
    val entries by viewModel.activity.collectAsStateWithLifecycle()
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var clearing by remember { mutableStateOf(false) }
    val nowMillis = Clock.System.now().toEpochMilliseconds()
    val title = stringResource(Res.string.p3access_log_title)
    val kept = stringResource(Res.string.p3access_log_intro) + " " + stringResource(Res.string.ptl4_rec_note)
    if (entries.isEmpty()) {
        DevicePage(title, onBack, scroll = null) { EmptyState(Glyphs.History, stringResource(Res.string.p3access_log_empty), kept) }
    } else {
        DevicePage(
            title, onBack,
            actions = {
                IconButton(Glyphs.Copy, stringResource(Res.string.p3access_log_copy), onClick = {
                    scope.launch { clipboard.setClipEntry(plainTextClipEntry(viewModel.logCsv())) }
                })
            },
        ) {
            DeviceIntro(stringResource(Res.string.moon_device_log_short), kept)
            LunaGroup(null, flat = true) {
                for (entry in entries.take(MAX_SHOWN)) ActivityRow(entry, nowMillis)
            }
            DeviceDanger(stringResource(Res.string.p3access_log_clear)) { clearing = true }
        }
    }
    SureDialog(
        visible = clearing,
        title = stringResource(Res.string.p3access_log_clear_title),
        message = null,
        confirm = stringResource(Res.string.p3access_log_clear),
        onDismiss = { clearing = false },
    ) {
        clearing = false
        viewModel.clearLog()
    }
}

private const val MAX_SHOWN = 200

/** One call: when, which tool, how it ended and for whom, and what the agent asked. Only one that failed is in the danger colour. */
@Composable
private fun ActivityRow(entry: PhoneActivity, nowMillis: Long) {
    val known = PhoneTool.byId(entry.what)
    val tool = known ?: PhoneAccessOps.toolForOperation(entry.what)
    val outcome = phoneTools4RefusedText(entry) ?: stringResource(
        when (entry.outcome) {
            PhoneActivity.Outcome.Done -> Res.string.p3access_outcome_done
            PhoneActivity.Outcome.Refused -> Res.string.p3access_outcome_refused
            PhoneActivity.Outcome.Failed -> Res.string.p3access_outcome_failed
        },
    )
    DeviceEntry(ledgerTime(entry.atMillis / 1000.0, nowMillis)) {
        Text(tool?.let { stringResource(it.titleRes) } ?: entry.what, style = lunaRowWords, color = Theme[colors][text])
        Text(
            // The connector names what it did within a tool.
            listOfNotNull(outcome, entry.reason, entry.profile, entry.what.takeIf { known == null && tool != null }).joinToString(", "),
            style = Theme[typography][bodySmall],
            color = Theme[colors][if (entry.outcome == PhoneActivity.Outcome.Failed) danger else textTertiary],
        )
        PhoneTools4AskedLine(entry)
    }
}

/** Daily Health summaries: where they stand, the switch, the categories, Sync now and Delete all sent. */
@Composable
private fun HealthSyncPage(viewModel: PhoneAccessViewModel, settings: AppSettings, platform: PhoneAccessPlatform, onBack: () -> Unit) {
    val status by viewModel.healthStatus.collectAsStateWithLifecycle()
    val sending by viewModel.sending.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf(false) }
    DevicePage(
        stringResource(Res.string.p3access_health_sync_title),
        onBack,
        state = when {
            sending -> stringResource(Res.string.p3access_health_sync_working)
            status.error != null -> status.error
            !settings.healthDailySync -> stringResource(Res.string.moon_device_health_off)
            status.lastDay != null -> stringResource(Res.string.p3access_health_sync_last, status.lastDay.orEmpty())
            else -> stringResource(Res.string.p3access_health_sync_on)
        },
    ) {
        LunaGroup(null) {
            DeviceSwitch(
                title = stringResource(Res.string.p3access_health_sync_switch),
                short = stringResource(Res.string.moon_device_health_short),
                full = stringResource(Res.string.p3access_health_sync_intro) + " " + stringResource(Res.string.p3access_health_sync_detail),
                checked = settings.healthDailySync,
                onCheckedChange = { on -> viewModel.update { it.copy(healthDailySync = on) } },
            )
            if (settings.healthDailySync) {
                val chosen = settings.healthDailyMetrics.toSet()
                Divider()
                MetricsRow(Res.string.moon_device_health_sends, DAILY_METRICS, chosen) { metric, on ->
                    viewModel.update { s -> s.copy(healthDailyMetrics = if (on) (s.healthDailyMetrics + metric).distinct() else s.healthDailyMetrics - metric) }
                }
                if (platform.healthMissing(chosen, emptySet())) {
                    Divider()
                    DeviceNeed(
                        stringResource(Res.string.moon_device_needs_health), stringResource(Res.string.p3access_allow_health),
                        onClick = { platform.requestHealth(chosen, emptySet()) },
                    )
                }
                DeviceKeys { Button(stringResource(Res.string.p3access_health_sync_now), onClick = viewModel::syncHealthNow, size = ButtonSize.Small, loading = sending) }
            }
        }
        DeviceDanger(stringResource(Res.string.p3access_health_delete)) { deleting = true }
    }
    SureDialog(
        visible = deleting,
        title = stringResource(Res.string.p3access_health_delete_title),
        message = stringResource(Res.string.p3access_health_delete_message),
        confirm = stringResource(Res.string.common_remove),
        onDismiss = { deleting = false },
    ) {
        deleting = false
        viewModel.deleteHealthSent()
    }
}

/** The Health categories a day's summary can have, in the order they're listed. */
private val DAILY_METRICS = listOf(
    "steps", "active_energy", "walking_running_distance", "exercise_minutes", "sleep", "workouts", "heart_rate", "resting_heart_rate", "weight", "water",
)

private fun grantTitle(grant: String): StringResource = when (grant) {
    PhoneAccessOps.CALENDAR_READ -> Res.string.p3access_grant_calendar_read
    PhoneAccessOps.CALENDAR_WRITE -> Res.string.p3access_grant_calendar_write
    PhoneAccessOps.CONTACTS_READ -> Res.string.p3access_grant_contacts
    PhoneAccessOps.LOCATION_READ -> Res.string.p3access_grant_location
    PhoneAccessOps.HEALTH_READ -> Res.string.p3access_grant_health_read
    PhoneAccessOps.HEALTH_WRITE -> Res.string.p3access_grant_health_write
    else -> Res.string.p3access_grant_alarms
}

private fun grantDetail(grant: String): StringResource = when (grant) {
    PhoneAccessOps.CALENDAR_READ -> Res.string.p3access_grant_calendar_read_detail
    PhoneAccessOps.CALENDAR_WRITE -> Res.string.p3access_grant_calendar_write_detail
    PhoneAccessOps.CONTACTS_READ -> Res.string.p3access_grant_contacts_detail
    PhoneAccessOps.LOCATION_READ -> Res.string.p3access_grant_location_detail
    PhoneAccessOps.HEALTH_READ -> Res.string.p3access_grant_health_read_detail
    PhoneAccessOps.HEALTH_WRITE -> Res.string.p3access_grant_health_write_detail
    else -> Res.string.p3access_grant_alarms_detail
}

/** Every grant's short name, read where a composable can: the connector's own, and those that are a tool of Luna's. */
@Composable
private fun grantNames(): Map<String, String> =
    PhoneAccessOps.GRANTS.associateWith { stringResource(grantTitle(it)) } +
        PhoneTools3.GRANTS.mapNotNull { grant -> PhoneTools3.toolForGrant(grant)?.let { grant to stringResource(it.titleRes) } }

private fun contactFieldLabel(field: String): StringResource = when (field) {
    "phone" -> Res.string.p3access_field_phone
    "email" -> Res.string.p3access_field_email
    "birthday" -> Res.string.p3access_field_birthday
    else -> Res.string.p3access_field_address
}

/** A Health category's name in the app's language. */
internal fun metricLabel(metric: String): StringResource = when (metric) {
    "steps" -> Res.string.p3access_m_steps
    "walking_running_distance" -> Res.string.p3access_m_distance
    "flights_climbed" -> Res.string.p3access_m_floors
    "active_energy" -> Res.string.p3access_m_active_energy
    "resting_energy" -> Res.string.p3access_m_resting_energy
    "exercise_minutes" -> Res.string.p3access_m_exercise
    "heart_rate" -> Res.string.p3access_m_heart_rate
    "resting_heart_rate" -> Res.string.p3access_m_resting_heart_rate
    "heart_rate_variability" -> Res.string.p3access_m_hrv
    "vo2_max" -> Res.string.p3access_m_vo2_max
    "respiratory_rate" -> Res.string.p3access_m_respiratory_rate
    "blood_oxygen" -> Res.string.p3access_m_blood_oxygen
    "blood_pressure" -> Res.string.p3access_m_blood_pressure
    "blood_glucose" -> Res.string.p3access_m_blood_glucose
    "lean_body_mass" -> Res.string.p3access_m_lean_mass
    "height" -> Res.string.p3access_m_height
    "weight" -> Res.string.p3access_m_weight
    "body_fat" -> Res.string.p3access_m_body_fat
    "sleep" -> Res.string.p3access_m_sleep
    "workouts" -> Res.string.p3access_m_workouts
    "water" -> Res.string.p3access_m_water
    "dietary_energy" -> Res.string.p3access_m_calories
    "protein" -> Res.string.p3access_m_protein
    "carbohydrates" -> Res.string.p3access_m_carbs
    "fat" -> Res.string.p3access_m_fat
    "sugar" -> Res.string.p3access_m_sugar
    "fiber" -> Res.string.p3access_m_fiber
    "sodium" -> Res.string.p3access_m_sodium
    "caffeine" -> Res.string.p3access_m_caffeine
    else -> Res.string.p3access_m_other
}

/** [PhoneAccessSections] fed from [viewModel]: the one line the Phone tools page calls. */
@Composable
internal fun PhoneAccessSectionsFor(viewModel: PhoneAccessViewModel, onOpen: (PhoneAccessPage) -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val agents by viewModel.agents.collectAsStateWithLifecycle()
    val approvals by viewModel.approvals.collectAsStateWithLifecycle()
    val people by viewModel.people.collectAsStateWithLifecycle()
    val activity by viewModel.activity.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refresh() }
    PhoneAccessSections(
        settings = settings,
        onPhone = viewModel.onPhone,
        status = status,
        agents = agents,
        approvals = approvals,
        people = people.size,
        activity = activity.size,
        onConnector = viewModel::setConnector,
        onOpen = onOpen,
        onRevoke = viewModel::revoke,
        onRevokeAll = viewModel::revokeAll,
        onSettings = viewModel::update,
    )
}
