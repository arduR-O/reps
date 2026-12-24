package com.cutstepssync

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

data class DayStepWindow(
    val date: LocalDate,
    val start: LocalDateTime,
    val end: LocalDateTime,
)

data class DailySyncWindows(
    val yesterday: DayStepWindow,
    val today: DayStepWindow,
)

object StepRanges {
    private val YESTERDAY_END_TIME: LocalTime = LocalTime.of(23, 59, 59, 999_000_000)

    /** Return local-timezone query windows for yesterday (00:00..23:59:59.999) and today (00:00..now). */
    fun buildWindows(now: LocalDateTime): DailySyncWindows {
        val today = now.toLocalDate()
        val yesterday = today.minusDays(1)
        return DailySyncWindows(
            yesterday = DayStepWindow(
                date = yesterday,
                start = yesterday.atStartOfDay(),
                end = yesterday.atTime(YESTERDAY_END_TIME),
            ),
            today = DayStepWindow(
                date = today,
                start = today.atStartOfDay(),
                end = now,
            ),
        )
    }

    /** Format the JSON body posted to the Google Apps Script webhook with full control-char escaping. */
    fun buildWebhookPayloadJson(token: String, date: LocalDate, steps: Long): String {
        val escapedToken = buildString(token.length) {
            for (ch in token) {
                when (ch) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\b' -> append("\\b")
                    '\u000C' -> append("\\f")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> if (ch.code < 0x20) append(String.format("\\u%04x", ch.code)) else append(ch)
                }
            }
        }
        val formattedDate = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
        return """{"token":"$escapedToken","date":"$formattedDate","steps":$steps}"""
    }
}
