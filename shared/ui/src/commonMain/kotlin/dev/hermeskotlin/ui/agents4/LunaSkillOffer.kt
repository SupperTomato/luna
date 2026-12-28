package dev.hermeskotlin.ui.agents4

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.BookOpen
import dev.hermeskotlin.designsystem.icons.GraduationCap
import dev.hermeskotlin.designsystem.icons.Glyphs
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.agents4.LunaSkill
import dev.hermeskotlin.core.agents4.LunaSkillState
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.admin.AdminAsk
import dev.hermeskotlin.ui.admin.AdminConfirmDialog
import dev.hermeskotlin.ui.admin.LunaHermesActions
import dev.hermeskotlin.ui.admin.LunaHermesCard
import dev.hermeskotlin.ui.admin.rememberAdminConfirm
import dev.hermeskotlin.ui.chat.WorkMoon
import dev.hermeskotlin.ui.chat.WorkState
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.InfoRow
import dev.hermeskotlin.ui.settings.LunaRowInset
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

@Composable
private fun rememberLunaSkill(): LunaSkill? = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<LunaSkill>() }.getOrNull() }

/** The offer's progress: still to answer, being installed, or what came of it. */
internal sealed interface LunaSkillOfferStep {
    data object Hidden : LunaSkillOfferStep
    data object Asking : LunaSkillOfferStep
    data object Installing : LunaSkillOfferStep
    data object Added : LunaSkillOfferStep
    data class Failed(val why: String) : LunaSkillOfferStep
}

/**
 * The one-time offer on the Skills page (skilltools/SkillToolsPages.kt): shown while this gateway has no Luna skill and
 * the offer was never answered here. "Add the skill" installs it through the skill-writing route; "Not now" and a
 * finished install both mark it answered, so it never comes back. Settings › About Luna can still add it later.
 */
@Composable
fun LunaSkillOfferCard(gateway: GatewayUrl) {
    val skill = rememberLunaSkill() ?: return
    var step by remember(gateway) { mutableStateOf<LunaSkillOfferStep>(LunaSkillOfferStep.Hidden) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(gateway) {
        if (skill.offered(gateway)) return@LaunchedEffect
        when (skill.state(gateway)) {
            LunaSkillState.Missing -> step = LunaSkillOfferStep.Asking
            // Already there (another device added it): nothing to offer, and nothing to ask again.
            LunaSkillState.Installed, LunaSkillState.Outdated -> skill.markOffered(gateway, accepted = true)
            LunaSkillState.Unknown -> Unit
        }
    }
    LunaSkillOfferCardView(
        step,
        onAdd = {
            step = LunaSkillOfferStep.Installing
            scope.launch {
                step = when (val done = skill.install(gateway)) {
                    is ApiResult.Success -> LunaSkillOfferStep.Added.also { skill.markOffered(gateway, accepted = true) }
                    is ApiResult.Failed -> LunaSkillOfferStep.Failed(done.message)
                    is ApiResult.Unavailable -> LunaSkillOfferStep.Failed(done.message)
                    else -> LunaSkillOfferStep.Failed("")
                }
            }
        },
        onNotNow = {
            step = LunaSkillOfferStep.Hidden
            scope.launch { skill.markOffered(gateway, accepted = false) }
        },
        onClose = { step = LunaSkillOfferStep.Hidden },
    )
}

/** The offer as drawn, for snapshots too: on a pane, as it is the one thing on its page that asks something. */
@Composable
internal fun LunaSkillOfferCardView(step: LunaSkillOfferStep, onAdd: () -> Unit, onNotNow: () -> Unit, onClose: () -> Unit) {
    if (step == LunaSkillOfferStep.Hidden) return
    var reading by remember { mutableStateOf(false) }
    val inset = Modifier.padding(horizontal = LunaRowInset)
    LunaHermesCard {
        Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(inset, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(Res.string.ag4_skill_offer_title),
                    style = Theme[typography][section],
                    color = Theme[colors][text],
                    modifier = Modifier.semantics { heading() },
                )
                when (step) {
                    LunaSkillOfferStep.Added -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        WorkMoon(WorkState.Done, Modifier.padding(top = 3.dp))
                        Text(stringResource(Res.string.ag4_skill_added), style = Theme[typography][bodySmall], color = Theme[colors][text])
                    }
                    is LunaSkillOfferStep.Failed -> CopyableOnDesktop {
                        Text(
                            if (step.why.isBlank()) stringResource(Res.string.pt4_didnt_work) else stringResource(Res.string.ag4_skill_failed, step.why),
                            style = Theme[typography][bodySmall],
                            color = Theme[colors][danger],
                        )
                    }
                    else -> Text(stringResource(Res.string.ag4_skill_offer_body), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                }
            }
            if (reading) LunaSkillText()
            LunaHermesActions(inset) {
                if (step == LunaSkillOfferStep.Added) {
                    Button(stringResource(Res.string.ag4_done), onClick = onClose, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
                } else {
                    val installing = step == LunaSkillOfferStep.Installing
                    Button(stringResource(Res.string.ag4_skill_add), onClick = onAdd, size = ButtonSize.Small, enabled = !installing, loading = installing)
                    Button(stringResource(Res.string.ag4_skill_not_now), onClick = onNotNow, variant = ButtonVariant.Ghost, size = ButtonSize.Small, enabled = !installing)
                    Button(
                        stringResource(if (reading) Res.string.ag4_skill_hide_text else Res.string.ag4_skill_read),
                        onClick = { reading = !reading },
                        variant = ButtonVariant.Ghost,
                        size = ButtonSize.Small,
                        leadingIcon = Glyphs.BookOpen,
                    )
                }
            }
        }
    }
}

/** The skill's own words, as they would go to the gateway: a recess across the pane, its lines wrapped, as most of it is prose. */
@Composable
private fun LunaSkillText() {
    CopyableOnDesktop {
        Text(
            LunaSkill.TEXT,
            style = Theme[typography][code],
            color = Theme[colors][textSecondary],
            modifier = Modifier
                .fillMaxWidth()
                .background(Theme[colors][well])
                .heightIn(max = 260.dp)
                .verticalScrollWithBar()
                .padding(horizontal = LunaRowInset, vertical = 12.dp),
        )
    }
}

/**
 * Settings › About Luna: whether this gateway's Hermes has the Luna skill, and Add it (asked first) when it hasn't.
 * Read once as the page opens; hidden without a connection or Koin (the settings' own tests).
 */
@Composable
internal fun LunaSkillSettingsRows() {
    val skill = rememberLunaSkill() ?: return
    val connection = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<GatewayConnection>() }.getOrNull() } ?: return
    val state by connection.state.collectAsState()
    val gateway = (state as? ConnectionState.Connected)?.gateway ?: return
    Divider()
    var known by remember(gateway) { mutableStateOf(LunaSkillState.Unknown) }
    var note by remember(gateway) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(gateway) { known = skill.state(gateway) }
    val confirm = rememberAdminConfirm()
    val title = stringResource(Res.string.ag4_skill_settings_title)
    val ask = AdminAsk(title, stringResource(Res.string.ag4_skill_offer_body), stringResource(Res.string.ag4_skill_add)) {
        scope.launch {
            when (val done = skill.install(gateway)) {
                is ApiResult.Success -> {
                    known = LunaSkillState.Installed
                    skill.markOffered(gateway, accepted = true)
                }
                is ApiResult.Failed -> note = done.message
                is ApiResult.Unavailable -> note = done.message
                else -> Unit
            }
        }
    }
    InfoRow(
        title,
        when (known) {
            LunaSkillState.Installed -> stringResource(Res.string.ag4_skill_settings_on)
            LunaSkillState.Outdated -> stringResource(Res.string.ag4_skill_settings_older)
            LunaSkillState.Missing -> stringResource(Res.string.ag4_skill_settings_off)
            LunaSkillState.Unknown -> stringResource(Res.string.ag4_skill_settings_unknown)
        },
        alert = note?.let { stringResource(Res.string.ag4_skill_failed, it) },
    )
    if (known == LunaSkillState.Missing) SettingsKey(stringResource(Res.string.ag4_skill_add)) { confirm.ask(ask) }
    // An older copy (before the places format, replyviews5) is replaced with this version's text on a tap, asked first.
    if (known == LunaSkillState.Outdated) {
        val update = AdminAsk(title, stringResource(Res.string.rv5_skill_update_body), stringResource(Res.string.rv5_skill_update)) {
            scope.launch {
                when (val done = skill.update(gateway)) {
                    is ApiResult.Success -> known = LunaSkillState.Installed
                    is ApiResult.Failed -> note = done.message
                    is ApiResult.Unavailable -> note = done.message
                    else -> Unit
                }
            }
        }
        SettingsKey(stringResource(Res.string.rv5_skill_update)) { confirm.ask(update) }
    }
    AdminConfirmDialog(confirm)
}

/** What one can do about the row above, at the end of the pane's rows. */
@Composable
private fun SettingsKey(words: String, onClick: () -> Unit) {
    LunaHermesActions(Modifier.padding(start = LunaRowInset, end = LunaRowInset, bottom = 12.dp), Alignment.End) {
        Button(words, onClick = onClick, variant = ButtonVariant.Secondary, size = ButtonSize.Small, leadingIcon = Glyphs.GraduationCap)
    }
}
