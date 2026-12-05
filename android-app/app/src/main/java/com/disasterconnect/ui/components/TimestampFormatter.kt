package com.disasterconnect.ui.components

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val DISPLAY_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

/**
 * Formats ISO-8601 timestamps from PostgreSQL/Express (both `...Z` and `...+00:00` offsets)
 * into a concise local timestamp string, falling back cleanly to the raw string if unparseable.
 */
fun formatTimestamp(
    iso: String,
    zoneId: ZoneId = ZoneId.systemDefault()
): String {
    val instant = runCatching { Instant.parse(iso) }.getOrNull()
        ?: runCatching { OffsetDateTime.parse(iso).toInstant() }.getOrNull()
        ?: return iso

    return DISPLAY_FORMATTER.format(instant.atZone(zoneId))
}
