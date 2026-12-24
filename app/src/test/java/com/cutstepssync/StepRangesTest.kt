package com.cutstepssync

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class StepRangesTest {
    @Test
    fun `yesterday spans 00_00 to 23_59_59_999 and today spans 00_00 to now`() {
        val now = LocalDateTime.of(2026, 12, 23, 18, 42, 15)

        val windows = StepRanges.buildWindows(now)

        assertEquals(LocalDate.of(2026, 12, 22), windows.yesterday.date)
        assertEquals(LocalDateTime.of(2026, 12, 22, 0, 0, 0), windows.yesterday.start)
        assertEquals(LocalDateTime.of(LocalDate.of(2026, 12, 22), LocalTime.of(23, 59, 59, 999_000_000)), windows.yesterday.end)

        assertEquals(LocalDate.of(2026, 12, 23), windows.today.date)
        assertEquals(LocalDateTime.of(2026, 12, 23, 0, 0, 0), windows.today.start)
        assertEquals(now, windows.today.end)
    }

    @Test
    fun `month boundary yields last day of previous month for yesterday`() {
        val now = LocalDateTime.of(2026, 3, 1, 9, 0, 0)

        val windows = StepRanges.buildWindows(now)

        assertEquals(LocalDate.of(2026, 2, 28), windows.yesterday.date)
        assertEquals(LocalDate.of(2026, 3, 1), windows.today.date)
    }

    @Test
    fun `webhook payload formats token, ISO date, and integer steps`() {
        val json = StepRanges.buildWebhookPayloadJson(
            token = "example-token",
            date = LocalDate.of(2026, 12, 23),
            steps = 10432L,
        )

        assertEquals(
            """{"token":"example-token","date":"2026-12-23","steps":10432}""",
            json,
        )
    }
}
