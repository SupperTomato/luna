package dev.hermeskotlin.core.portal4

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * One allowance of a usage-window plan, in the server's order (`billing.state` → `plan_usage.gauges`;
 * tui_gateway/contracts/common.py `PlanUsageGauge`). [label] is the server's id: `day`, `week`, `month` and
 * `top_tier` have words of their own, any other shows [title]. [scope] says which models a full one stops.
 */
@Serializable
data class PlanUsageGauge5(
    val label: String = "",
    @SerialName("left_fraction") val leftFraction: Double = 1.0,
    /** `green`, `yellow` (half used) or `red` (80% used). */
    val style: String = "green",
    @SerialName("resets_at_ms") val resetsAtMs: Long? = null,
    val scope: String = "all",
    val title: String = "",
) {
    /** The share used, 0–100. */
    val usedPercent: Int get() = ((1.0 - leftFraction.coerceIn(0.0, 1.0)) * 100).let { kotlin.math.round(it).toInt() }.coerceIn(0, 100)
}

/** `plan_usage` (hermes_cli/model_picker_usage.py `PickerUsage.to_payload`): null for any plan without usage windows. */
@Serializable
data class PlanUsage5(
    val kind: String = "",
    val plan: String? = null,
    val gauges: List<PlanUsageGauge5> = emptyList(),
    @SerialName("paused_reason") val pausedReason: String? = null,
    /** Past a full allowance, top-up credits pay; false: the turn stops; null: an older Portal. */
    @SerialName("credits_pay") val creditsPay: Boolean? = null,
)

/**
 * Plan allowances in the Portal page, from `billing.state`'s `plan_usage` and `keep_going_on_credits`.
 * Adapted from cedricziel/hermes-app (Apache-2.0) lib/src/server_care/usage_allowances.dart: one bar per allowance,
 * the share used and when it resets.
 */
object PortalAllowances5 {
    /** The bars to draw: none unless the plan has usage windows. */
    fun gauges(billing: BillingState?): List<PlanUsageGauge5> =
        billing?.planUsage?.takeIf { it.kind == "usage_window" || it.gauges.isNotEmpty() }?.gauges.orEmpty()

    /**
     * Whether the "Keep going on credits" switch may show: a window plan, the gateway reporting the setting (null is
     * an older gateway or another plan) and an account that may change billing.
     */
    fun canSwitch(billing: BillingState?): Boolean =
        billing != null && gauges(billing).isNotEmpty() && billing.keepGoingOnCredits != null && billing.isAdmin != false

    /** "in 3 h", "in 2 days": how far off [resetsAtMs] is from [now], as a count and its unit; null when past. */
    fun resetIn(resetsAtMs: Long?, now: Long): Pair<Long, ResetUnit>? {
        val left = (resetsAtMs ?: return null) - now
        if (left <= 0) return null
        val minutes = (left + 59_999) / 60_000
        return when {
            minutes < 60 -> minutes to ResetUnit.Minutes
            minutes < 48 * 60 -> (minutes + 59) / 60 to ResetUnit.Hours
            else -> (minutes + 24 * 60 - 1) / (24 * 60) to ResetUnit.Days
        }
    }

    enum class ResetUnit { Minutes, Hours, Days }
}
