package com.disasterconnect.ui.components

import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class TimestampFormatterTest {

    @Test
    fun `formats pg Z timestamp cleanly`() {
        val formatted = formatTimestamp("2026-12-05T16:44:27.228Z", ZoneOffset.UTC)
        assertEquals("2026-12-05 16:44", formatted)
    }

    @Test
    fun `formats postgres json_build_object offset timestamp cleanly`() {
        val formatted = formatTimestamp("2026-12-05T16:44:27.22894+00:00", ZoneOffset.UTC)
        assertEquals("2026-12-05 16:44", formatted)
    }

    @Test
    fun `returns raw string when timestamp is unparseable`() {
        assertEquals("not-a-timestamp", formatTimestamp("not-a-timestamp", ZoneOffset.UTC))
    }
}
