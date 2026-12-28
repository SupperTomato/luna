package dev.hermeskotlin.core.settings

import kotlinx.serialization.Serializable

/** An empty entry explicitly disables a legacy budget here, not on other profiles. */
@Serializable
data class UsageBudgets(
    val monthlyUsd: Double? = null,
    val alertPercent: Int = 80,
    val dailyTokens: Long? = null,
    val botCaps: Map<String, ModelsUsageSpendCaps> = emptyMap(),
)

fun AppSettings.budgetsAt(key: String?): ModelsUsageSettings {
    val local = key?.let { ops4Device.usageBudgets[it] } ?: return modelsUsage
    return modelsUsage.copy(monthlyBudgetUsd = local.monthlyUsd, budgetAlertPercent = local.alertPercent,
        dailyTokenBudget = local.dailyTokens, botCaps = local.botCaps)
}

fun AppSettings.withBudgetsAt(key: String, transform: (ModelsUsageSettings) -> ModelsUsageSettings): AppSettings {
    val next = transform(budgetsAt(key))
    val local = UsageBudgets(next.monthlyBudgetUsd, next.budgetAlertPercent, next.dailyTokenBudget, next.botCaps)
    return copy(ops4Device = ops4Device.copy(usageBudgets = ops4Device.usageBudgets + (key to local)))
}
