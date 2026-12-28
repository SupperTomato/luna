package dev.hermeskotlin.ui.sessions

import dev.hermeskotlin.ui.components.LocalMoment
import java.time.Instant
import java.time.ZoneId

internal actual fun momentIn(zone: String, epochMillis: Long): LocalMoment? {
    val there = runCatching { ZoneId.of(zone) }.getOrNull() ?: return null
    val at = Instant.ofEpochMilli(epochMillis).atZone(there)
    return LocalMoment(
        epochDay = at.toLocalDate().toEpochDay(),
        year = at.year,
        month = at.monthValue,
        day = at.dayOfMonth,
        dayOfWeek = at.dayOfWeek.value,
        hour = at.hour,
        minute = at.minute,
    )
}
