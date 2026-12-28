package dev.hermeskotlin.ui.memorybots

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.bots.BotsApi
import dev.hermeskotlin.core.config.ConfigApi
import dev.hermeskotlin.core.config.ConfigEntry
import dev.hermeskotlin.core.config.configPatch
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.memorybots.ApplyOutcome
import dev.hermeskotlin.core.memorybots.applyToBots
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Users
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.surfaceElevated
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.admin.LunaHermesFittedRow
import dev.hermeskotlin.ui.bots.DialogBody
import dev.hermeskotlin.ui.bots.LocalBotFaces
import dev.hermeskotlin.ui.chat.LunaChatSheet
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetEmpty
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.components.LocalPageEnd
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.rooms.Asked
import dev.hermeskotlin.ui.rooms.BotPicks
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** A per-bot setting just saved on one bot's Config page, offered to the others. */
data class SavedBotSetting(val key: String, val label: String, val value: JsonElement)

/** [entry] saved as [value], as the apply-to-bots bar offers it. */
fun savedBotSetting(entry: ConfigEntry, value: JsonElement) = SavedBotSetting(entry.key, entry.label, value)

private fun JsonElement.shown(): String = (this as? JsonPrimitive)?.content?.ifEmpty { "\"\"" } ?: toString().take(60)

private sealed interface ApplyStep {
    data object Picking : ApplyStep
    data class Confirm(val targets: List<Bot>) : ApplyStep

    /** The setting goes to each of [targets] in turn; [done] is what came of it at those it has been to. */
    class Writing(val targets: List<Bot>) : ApplyStep {
        val done = mutableStateListOf<ApplyOutcome>()
        val whole: Boolean get() = done.size == targets.size
    }
}

/**
 * At the foot of a bot's Config page, once a change was saved there: the offer to give it to other bots as well. The user
 * picks which, reads exactly what goes where and says yes. It is then written to one after another, and a dialog says who
 * has it and, of who hasn't, why.
 */
@Composable
fun ApplyToBotsBar(gateway: GatewayUrl, profile: String, saved: SavedBotSetting?, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val config = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<ConfigApi>() }.getOrNull() } ?: return
    val bots = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<BotsApi>() }.getOrNull() } ?: return
    var step by remember { mutableStateOf<ApplyStep?>(null) }
    var roster by remember(gateway, profile) { mutableStateOf<List<Bot>?>(null) }
    var failed by remember(gateway, profile) { mutableStateOf(false) }
    val chosen = remember { mutableStateListOf<String>() }
    val scope = rememberCoroutineScope()
    val picking = step == ApplyStep.Picking
    LaunchedEffect(picking, failed, gateway, profile) {
        if (!picking || failed || roster != null) return@LaunchedEffect
        val read = runCatching { bots.roster().bots }
        // Put away before they came: they are read again when they are next asked for.
        ensureActive()
        roster = read.getOrNull()?.filter { it.name != profile }
        failed = read.isFailure
    }

    // Still drawn while it leaves, once it is taken up or put away.
    var offered by remember { mutableStateOf(saved) }
    if (saved != null) offered = saved
    val motion = lunaMotionAllowed()
    AnimatedVisibility(
        visible = saved != null,
        modifier = modifier,
        enter = if (motion) slideInVertically { it } else EnterTransition.None,
        exit = if (motion) slideOutVertically { it } else ExitTransition.None,
    ) {
        offered?.let {
            ApplyOffer(
                stringResource(Res.string.mbots_apply_bar, it.label),
                onOpen = {
                    chosen.clear()
                    failed = false
                    step = ApplyStep.Picking
                },
                onClose = onDismiss,
            )
        }
    }
    val setting = offered ?: return

    LunaChatSheet(visible = picking, onDismiss = { step = null }) {
        LunaSheetTitle(stringResource(Res.string.mbots_apply_title, setting.label), stringResource(Res.string.mbots_apply_detail, setting.value.shown()))
        val all = roster
        when {
            failed -> LunaSheetEmpty(Glyphs.Users, stringResource(Res.string.bots_load_failed), error = true) {
                Button(stringResource(Res.string.bots_try_again), onClick = { failed = false }, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
            }
            all == null -> LunaSheetSkeleton()
            all.isEmpty() -> LunaSheetEmpty(Glyphs.Users, stringResource(Res.string.mbots_apply_no_bots))
            else -> {
                DialogBody { BotPicks(all, chosen, LocalBotFaces.current, most = all.size) }
                PickedOf(all, chosen)
                SheetKey(
                    stringResource(Res.string.mbots_apply_go, chosen.size),
                    onClick = { step = ApplyStep.Confirm(all.filter { it.name in chosen }) },
                    enabled = chosen.isNotEmpty(),
                )
            }
        }
    }

    fun write(targets: List<Bot>) {
        val writing = ApplyStep.Writing(targets)
        step = writing
        scope.launch {
            applyToBots(targets.map { it.name }, write = { bot -> config.save(gateway, bot, configPatch(setting.key, setting.value)) }) { writing.done += it }
        }
    }

    Asked(step as? ApplyStep.Confirm) { confirm, open ->
        Dialog(
            visible = open,
            onDismissRequest = { step = ApplyStep.Picking },
            title = stringResource(Res.string.mbots_apply_confirm_title, setting.label),
            message = stringResource(Res.string.moon_people_apply_detail, setting.key, setting.value.shown(), confirm.targets.joinToString(", ") { it.label }),
            actions = {
                Button(stringResource(Res.string.common_cancel), onClick = { step = ApplyStep.Picking }, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
                Button(stringResource(Res.string.mbots_apply_confirm), onClick = { write(confirm.targets) }, size = ButtonSize.Small)
            },
        )
    }

    Asked(step as? ApplyStep.Writing) { writing, open ->
        fun close() {
            step = null
            onDismiss()
        }
        val took = writing.done.count { it.ok }
        Dialog(
            visible = open,
            // Not before it has been to all of them: there would be no way back to what came of it.
            onDismissRequest = { if (writing.whole) close() },
            title = stringResource(Res.string.mbots_apply_result_title, setting.label),
            message = if (writing.whole) {
                stringResource(Res.string.mbots_apply_result, took, writing.done.size - took)
            } else {
                stringResource(Res.string.mbots_apply_running, writing.done.size, writing.targets.size)
            },
            actions = { Button(stringResource(Res.string.mbots_close), onClick = { close() }, size = ButtonSize.Small, enabled = writing.whole) },
        ) {
            DialogBody {
                writing.targets.forEachIndexed { i, bot ->
                    WrittenTo(bot, writing.done.firstOrNull { it.profile == bot.name }, underWay = i == writing.done.size)
                }
            }
        }
    }
}

/** The offer over the page's foot, in [words]: a way to take it up and one to put it away. It comes unasked, so it is read out. */
@Composable
private fun ApplyOffer(words: String, onOpen: () -> Unit, onClose: () -> Unit) {
    LunaHermesFittedRow(
        Modifier
            .padding(start = PageCardSide, end = PageCardSide, bottom = 12.dp + LocalPageEnd.current)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .glass(RoundedCornerShape(Theme[radii][radiusLarge]), Theme[colors][surfaceElevated], floating = true)
            .semantics { liveRegion = LiveRegionMode.Polite }
            // The cross stands well inside its own target, which can reach the pane's edge.
            .padding(start = PageGutter - PageCardSide, top = 8.dp, bottom = 8.dp),
        controls = {
            Button(stringResource(Res.string.mbots_apply_open), onClick = onOpen, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
            IconButton(Glyphs.X, contentDescription = stringResource(Res.string.mbots_close), onClick = onClose, iconSize = 18.dp)
        },
        wordsEnd = PageGutter - PageCardSide,
    ) {
        Text(words, style = Theme[typography][bodySmall], color = Theme[colors][text], modifier = Modifier.padding(vertical = 6.dp))
    }
}

/** How many of [all] are picked, and beside it the short ways to every one of them and to none. */
@Composable
private fun PickedOf(all: List<Bot>, chosen: SnapshotStateList<String>) {
    Row(
        // The words of a quiet key stand well inside it: this much further out they end on the sheet's margin.
        Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetEdge - ButtonSize.Small.horizontalPadding, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            pluralStringResource(Res.plurals.rooms_picked, chosen.size, chosen.size),
            style = Theme[typography][caption],
            color = Theme[colors][textSecondary],
            modifier = Modifier.weight(1f),
        )
        Button(
            stringResource(Res.string.mbots_apply_all),
            onClick = {
                chosen.clear()
                chosen.addAll(all.map { it.name })
            },
            variant = ButtonVariant.Ghost,
            size = ButtonSize.Small,
            enabled = chosen.size < all.size,
        )
        Button(stringResource(Res.string.mbots_apply_none), onClick = { chosen.clear() }, variant = ButtonVariant.Ghost, size = ButtonSize.Small, enabled = chosen.isNotEmpty())
    }
}

/** One of the bots the setting goes to: a dark moon until it is its turn, half lit while it is written, full once the bot has it, or why it hasn't. */
@Composable
private fun WrittenTo(bot: Bot, outcome: ApplyOutcome?, underWay: Boolean) {
    val took = outcome?.ok == true
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PhaseMark(
            if (took) 1f else if (underWay) 0.5f else 0f,
            // On the middle of the name's line.
            Modifier.padding(top = 6.dp),
            tone = if (underWay) PhaseTone.Working else PhaseTone.Lit,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(bot.label, style = Theme[typography][body], color = Theme[colors][if (took) text else textSecondary])
            val why = outcome?.error
            if (why != null) CopyableOnDesktop { Text(why, style = Theme[typography][bodySmall], color = Theme[colors][danger]) }
        }
    }
}
