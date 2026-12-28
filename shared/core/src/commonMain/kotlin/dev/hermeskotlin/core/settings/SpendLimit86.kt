package dev.hermeskotlin.core.settings

import dev.hermeskotlin.core.gateway.GatewayUrl

/** Same address as Insights, even when the transport reached the gateway via its LAN address. */
fun spendKey(gateway: GatewayUrl, profile: String?): String =
    gateway.withoutUserInfo().value + (profile?.takeIf { it.isNotEmpty() }?.let { "#$it" } ?: "")

internal const val MAX_SPEND_MICROS = 1_000_000_000_000L

/** Warning edits (including clearing a warning) never silently raise or disable a hard stop. */
fun AppSettings.withSpendLimit(key: String, account: String, micros: Long?): AppSettings {
    require(key.isNotBlank() && account.matches(Regex("[0-9a-f]{64}")))
    require(micros == null || micros in 1..MAX_SPEND_MICROS)
    val before = ops4Device.spendLimits
    val current = before[key].orEmpty()
    val next = if (micros == null) current - account else current + (account to micros)
    return copy(ops4Device = ops4Device.copy(spendLimits = if (next.isEmpty()) before - key else before + (key to next)))
}
