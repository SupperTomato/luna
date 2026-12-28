package dev.hermeskotlin.ui.sessions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.insights.ChatTokenRow
import dev.hermeskotlin.core.insights.InsightsApi
import dev.hermeskotlin.core.insights.UsageExtrasApi
import dev.hermeskotlin.core.insights.UsageReport
import dev.hermeskotlin.core.insights.combineUsageReports
import dev.hermeskotlin.core.insights.costSince
import dev.hermeskotlin.core.insights.isoDateOf
import dev.hermeskotlin.core.insights.tokensOn
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.errorMessage
import dev.hermeskotlin.core.profiles.Profile
import dev.hermeskotlin.core.profiles.ProfilesApi
import dev.hermeskotlin.core.settings.ModelsUsageSettings
import dev.hermeskotlin.core.settings.ModelsUsageSpendCaps
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.settings.budgetsAt
import dev.hermeskotlin.core.settings.spendKey
import dev.hermeskotlin.core.settings.withBudgetsAt
import dev.hermeskotlin.core.settings.withSpendLimit
import dev.hermeskotlin.ui.components.localMoment
import kotlin.time.Clock
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One bot's spend against its caps: today's and this month's cost so far. */
data class BotSpend(val profile: Profile, val caps: ModelsUsageSpendCaps, val today: Double?, val month: Double?)

data class InsightsExtrasState(
    /** The chats active in the period, with their tokens; null until read. */
    val chats: List<ChatTokenRow>? = null,
    val chatsError: String? = null,
    /** Every profile's usage added up, shown instead of the one profile's while [allProfiles] is on. */
    val allProfiles: Boolean = false,
    val combined: UsageReport? = null,
    val combinedLoading: Boolean = false,
    /** This month's cost and today's tokens, for the budgets; null until read or with no budget set. */
    val monthCost: Double? = null,
    val todayTokens: Long? = null,
    /** The gateway's bots, for their spend caps; empty until read. */
    val profiles: List<Profile> = emptyList(),
    val botSpend: List<BotSpend> = emptyList(),
    val budgetKey: String? = null,
    val budgetError: Boolean = false,
)

/**
 * What the Insights page adds to the profile's report: chats ranked by tokens and today's by the hour, every
 * profile's usage together, and the budgets set on this device checked against the month and today.
 */
class InsightsExtrasViewModel(
    private val insights: InsightsApi,
    private val extras: UsageExtrasApi,
    private val profilesApi: ProfilesApi,
    private val settings: SettingsStore,
) : ViewModel() {

    private val _state = MutableStateFlow(InsightsExtrasState())
    val state: StateFlow<InsightsExtrasState> = _state.asStateFlow()

    private var gateway: SavedGateway? = null
    private var profile: String? = null
    private var days: Int = 0
    private var jobs = mutableListOf<Job>()
    private var budgetJob: Job? = null

    fun bind(gateway: SavedGateway, profile: String?, days: Int, refreshExisting: Boolean = false) {
        if (this.gateway == gateway && this.profile == profile && this.days == days) {
            if (refreshExisting) refresh()
            return
        }
        val sameGateway = this.gateway == gateway
        this.gateway = gateway
        this.profile = profile
        this.days = days
        val key = spendKey(gateway.gatewayUrl, profile)
        _state.update { InsightsExtrasState(budgetKey = key, allProfiles = it.allProfiles && it.budgetKey == key,
            profiles = if (sameGateway) it.profiles else emptyList()) }
        refresh()
    }

    fun refresh() {
        val url = gateway?.gatewayUrl ?: return
        jobs.forEach { it.cancel() }
        jobs.clear()
        val now = Clock.System.now().toEpochMilliseconds()
        val since = now / 1000.0 - days * 86_400.0
        jobs += viewModelScope.launch {
            val result = extras.chatsSince(url, profile, since)
            currentCoroutineContext().ensureActive()
            _state.update {
                when (result) {
                    is ApiResult.Success -> it.copy(chats = result.value, chatsError = null)
                    else -> it.copy(chats = it.chats, chatsError = result.errorMessage.orEmpty())
                }
            }
        }
        refreshBudgets()
        if (_state.value.allProfiles) jobs += viewModelScope.launch { loadCombined() }
    }

    fun setAllProfiles(on: Boolean) {
        if (on == _state.value.allProfiles) return
        _state.update { it.copy(allProfiles = on, combined = if (on) it.combined else null) }
        if (on) jobs += viewModelScope.launch { loadCombined() }
    }

    fun updateSettings(transform: (ModelsUsageSettings) -> ModelsUsageSettings) {
        val key = state.value.budgetKey ?: return
        val before = settings.settings.value?.budgetsAt(key)
        settings.update { it.withBudgetsAt(key, transform) }
        if (settings.settings.value?.budgetsAt(key) != before) refreshBudgets()
    }

    internal fun setSpendLimit(key: String, account: String, previous: Long?, next: Long?) {
        if (state.value.budgetKey != key || settings.settings.value == null) return
        settings.update {
            // Don't approve a different alert, or undo another window's lower limit.
            if (it.ops4Device.spendLimits[key]?.get(account) != previous ||
                next != null && it.spendCandidate(key, account) != next) it
            else it.withSpendLimit(key, account, next)
        }
    }

    fun refreshBudgets() {
        budgetJob?.cancel()
        _state.update { it.copy(budgetError = false, monthCost = null, todayTokens = null, botSpend = emptyList()) }
        budgetJob = viewModelScope.launch { loadBudgets(Clock.System.now().toEpochMilliseconds()) }
    }

    private suspend fun roster(): List<Profile> {
        _state.value.profiles.takeIf { it.isNotEmpty() }?.let { return it }
        val url = gateway?.gatewayUrl ?: return emptyList()
        val profiles = (profilesApi.roster(url) as? ApiResult.Success)?.value?.profiles.orEmpty()
        currentCoroutineContext().ensureActive()
        _state.update { it.copy(profiles = profiles) }
        return profiles
    }

    private suspend fun loadCombined() {
        val url = gateway?.gatewayUrl ?: return
        _state.update { it.copy(combinedLoading = true) }
        val names = roster().map { it.name }
        val reports = extras.usageByProfile(insights, url, days, names)
        currentCoroutineContext().ensureActive()
        _state.update { it.copy(combined = combineUsageReports(reports.values), combinedLoading = false) }
    }

    /** The month so far and today, for the budgets on the profile shown and each bot with caps. */
    private suspend fun loadBudgets(nowMillis: Long) {
        val url = gateway?.gatewayUrl ?: return
        val active = profile
        val s = settings.settings.filterNotNull().first().budgetsAt(state.value.budgetKey)
        val moment = localMoment(nowMillis)
        val today = isoDateOf(moment.epochDay)
        val monthStart = isoDateOf(moment.epochDay - (moment.day - 1))
        val window = moment.day.coerceIn(1, 31)
        val checkProfile = s.monthlyBudgetUsd != null || s.dailyTokenBudget != null
        val capped = s.botCaps.filterValues { it.any }
        if (!checkProfile && capped.isEmpty()) return
        suspend fun report(name: String?) = (insights.usage(url, window, name) as? ApiResult.Success)?.value
        val own = if (checkProfile) report(active) else null
        currentCoroutineContext().ensureActive()
        val bots = if (capped.isEmpty()) emptyList() else roster().filter { it.name in capped }.distinctBy { it.name }
        val spend = coroutineScope {
            bots.map { bot ->
                async {
                    val usage = if (checkProfile && bot.name == active) own else report(bot.name)
                    usage?.let { BotSpend(bot, capped.getValue(bot.name), it.costSince(today), it.costSince(monthStart)) }
                }
            }.mapNotNull { it.await() }
        }
        currentCoroutineContext().ensureActive()
        _state.update { it.copy(monthCost = own?.costSince(monthStart), todayTokens = own?.tokensOn(today),
            botSpend = spend, budgetError = (checkProfile && own == null) || spend.size != capped.size) }
    }
}
