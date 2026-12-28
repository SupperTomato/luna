package dev.hermeskotlin.ui.skilltools

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.ui.admin.AdminAsk
import dev.hermeskotlin.ui.admin.AdminAskSheet
import dev.hermeskotlin.ui.admin.AdminOutcome
import dev.hermeskotlin.ui.admin.AdminRow
import dev.hermeskotlin.ui.admin.AdminSaid
import dev.hermeskotlin.ui.admin.AdminSheet
import dev.hermeskotlin.ui.admin.AdminSheetKey
import dev.hermeskotlin.ui.admin.noticeText
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetGroup
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Which of the skills from the hub have a newer version at their source, and the key that fetches them all. What it asks
 * first stands in this sheet's place, and the sheet comes back to say how it went.
 */
@Composable
internal fun HubUpdatesSheet(gateway: SavedGateway, profile: String?, onDismiss: () -> Unit, onUpdated: () -> Unit) {
    val model: HubUpdatesViewModel = koinViewModel(key = "st3-hub-updates-${profile ?: "default"}")
    LaunchedEffect(gateway, profile) {
        model.onUpdated = onUpdated
        model.unbind()
        model.bind(gateway.gatewayUrl, profile)
    }
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    var asking by remember { mutableStateOf(false) }
    AdminSheet(
        of = state.takeIf { !asking }, onDismiss = onDismiss,
        keys = { shown ->
            val many = shown.updates.orEmpty().size
            if (many > 0) {
                AdminSheetKey(pluralStringResource(Res.plurals.st3_updates_update_n, many, many), onClick = { asking = true }, enabled = busy == null, loading = busy == "update")
            }
            AdminSheetKey(
                stringResource(Res.string.st3_updates_check_again), onClick = model::refresh, variant = ButtonVariant.Ghost,
                enabled = !shown.checking && busy == null, icon = Glyphs.RefreshCw,
            )
        },
    ) { shown ->
        LunaSheetTitle(stringResource(Res.string.st3_updates_title), stringResource(Res.string.st3_updates_detail))
        val side = Modifier.padding(horizontal = LunaSheetEdge)
        val updates = shown.updates
        when {
            shown.checking -> AdminOutcome(stringResource(Res.string.st3_updates_checking), running = true, failed = false, modifier = side)
            shown.loadError != null -> AdminOutcome(noticeText(shown.loadError), running = false, failed = true, modifier = side)
            updates == null -> Unit
            updates.isEmpty() -> AdminOutcome(stringResource(Res.string.st3_updates_none), running = false, failed = false, modifier = side)
            else -> LunaSheetGroup(pluralStringResource(Res.plurals.st3_updates_count, updates.size, updates.size)) {
                for (update in updates) AdminRow(update.name, update.source, more = update.identifier, moreCode = true)
            }
        }
        notice?.let { AdminSaid(it, start = LunaSheetEdge) }
    }
    val names = state.updates.orEmpty().joinToString(", ") { it.name }
    val ask = AdminAsk(
        stringResource(Res.string.st3_updates_title),
        if (profile != null) stringResource(Res.string.st3_updates_ask_profile, names, profile) else stringResource(Res.string.st3_updates_ask, names),
        stringResource(Res.string.st3_updates_confirm),
        run = model::updateAll,
    )
    AdminAskSheet(ask.takeIf { asking }, onDismiss = { asking = false }) { asked ->
        asking = false
        asked.run()
    }
}
