package dev.hermeskotlin.ui.sessions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboard
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.insights.usageCsv
import dev.hermeskotlin.core.rpc.spendAccount
import dev.hermeskotlin.core.settings.spendKey
import dev.hermeskotlin.designsystem.components.plainTextClipEntry
import dev.hermeskotlin.ui.chat.rememberMediaActions
import dev.hermeskotlin.ui.gateways.savedLabel
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * Gives the Insights page its extras ([LocalInsightsExtras]) and hands [content] the page's state, with every
 * profile's usage in it while that view is on.
 */
@Composable
internal fun ProvideInsightsExtras(
    gateway: SavedGateway,
    profile: String?,
    state: InsightsUiState,
    onOpenChat: ((String, String?) -> Unit)?,
    viewModel: InsightsExtrasViewModel = koinViewModel(),
    connection: GatewayConnection = koinInject(),
    content: @Composable (InsightsUiState) -> Unit,
) {
    LaunchedEffect(gateway, profile, state.period, state.loading) {
        viewModel.bind(gateway, profile, state.period.days, refreshExisting = state.loading)
    }
    val extras = viewModel.state.collectAsStateWithLifecycle().value
    val link = connection.state.collectAsStateWithLifecycle().value as? ConnectionState.Connected
    val key = spendKey(gateway.gatewayUrl, profile)
    val account = link?.takeIf { it.gateway == gateway.gatewayUrl && extras.budgetKey == key }?.ready?.spendAccount()
    val actions = rememberMediaActions()
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var poster by remember { mutableStateOf<UsagePosterData?>(null) }
    val who = profile ?: gateway.savedLabel() ?: "Hermes"
    val host = InsightsExtrasHost(
        state = extras,
        setAllProfiles = viewModel::setAllProfiles,
        updateSettings = { change ->
            if (extras.budgetKey == viewModel.state.value.budgetKey) viewModel.updateSettings(change)
        },
        retryBudgets = viewModel::refreshBudgets,
        spendAccount = account,
        changeSpend = { previous, next ->
            if (account != null && connection.state.value === link) viewModel.setSpendLimit(key, account, previous, next)
        },
        onOpenChat = onOpenChat,
        exportCsv = { days ->
            val csv = usageCsv(days)
            val name = "hermes-usage-${days.firstOrNull()?.day.orEmpty()}-${days.lastOrNull()?.day.orEmpty()}.csv"
            scope.launch {
                // On the clipboard for a spreadsheet, and saved as a file.
                clipboard.setClipEntry(plainTextClipEntry(csv))
                actions.save(csv.encodeToByteArray(), name)
            }
        },
        shareCard = { report ->
            val range = listOfNotNull(report.daily.firstOrNull()?.day, report.daily.lastOrNull()?.day).distinct().joinToString(" – ")
            poster = report.posterData(if (extras.allProfiles) "Hermes" else who, range)
        },
    )
    CompositionLocalProvider(LocalInsightsExtras provides host) {
        content(state.withAllProfiles(extras))
    }
    UsagePosterDialog(poster, onDismiss = { poster = null })
}
