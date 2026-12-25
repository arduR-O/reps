package app.reps.domain

import app.reps.domain.sleep.RawScreenEvent
import app.reps.domain.sleep.ScreenEventKind
import app.reps.domain.sleep.SleepInferenceEngine
import app.reps.domain.sleep.StepInterval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class SleepInferenceEngineTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private val sleepDate = LocalDate.of(2026, 12, 25)

    private fun ms(dayOffset: Long, hour: Int, minute: Int, second: Int = 0): Long {
        val d = sleepDate.plusDays(dayOffset)
        return LocalDateTime.of(d.year, d.month, d.dayOfMonth, hour, minute, second)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
    }

    @Test
    fun `bedtime adds fall asleep offset after last pre sleep screen off`() {
        val events = listOf(
            RawScreenEvent(ms(-1, 23, 15), ScreenEventKind.SCREEN_OFF),
            RawScreenEvent(ms(0, 6, 45), ScreenEventKind.SCREEN_ON),
            RawScreenEvent(ms(0, 6, 45, 5), ScreenEventKind.KEYGUARD_HIDDEN),
        )

        val inferred = SleepInferenceEngine.inferNight(
            sleepDate = sleepDate,
            zoneId = zone,
            events = events,
            stepIntervals = emptyList(),
            fallAsleepOffsetMinutes = 15,
            evaluationEpochMillis = ms(0, 9, 0),
        )

        assertNotNull(inferred)
        assertEquals("23:30", inferred?.sleepStartHm)
        assertEquals("06:45", inferred?.sleepEndHm)
        assertEquals(7.25, inferred?.durationHours ?: 0.0, 0.01)
    }

    @Test
    fun `silent lockscreen wake merges into surrounding sleep block`() {
        val events = listOf(
            RawScreenEvent(ms(-1, 23, 20), ScreenEventKind.SCREEN_OFF),
            RawScreenEvent(ms(0, 1, 40, 0), ScreenEventKind.SCREEN_ON),
            RawScreenEvent(ms(0, 1, 40, 15), ScreenEventKind.SCREEN_OFF),
            RawScreenEvent(ms(0, 7, 0, 0), ScreenEventKind.SCREEN_ON),
            RawScreenEvent(ms(0, 7, 0, 2), ScreenEventKind.CLOCK_OR_ALARM_FOREGROUND, "com.google.android.deskclock"),
        )

        val inferred = SleepInferenceEngine.inferNight(
            sleepDate = sleepDate,
            zoneId = zone,
            events = events,
            stepIntervals = emptyList(),
            fallAsleepOffsetMinutes = 10,
            evaluationEpochMillis = ms(0, 9, 0),
        )

        assertNotNull(inferred)
        assertEquals("23:30", inferred?.sleepStartHm)
        assertEquals("07:00", inferred?.sleepEndHm)
        assertEquals(7.5, inferred?.durationHours ?: 0.0, 0.01)
    }

    @Test
    fun `brief unlocked check before 0430 merges when steps stay below fifteen`() {
        val events = listOf(
            RawScreenEvent(ms(-1, 23, 20), ScreenEventKind.SCREEN_OFF),
            RawScreenEvent(ms(0, 3, 15, 0), ScreenEventKind.SCREEN_ON),
            RawScreenEvent(ms(0, 3, 15, 5), ScreenEventKind.KEYGUARD_HIDDEN),
            RawScreenEvent(ms(0, 3, 16, 30), ScreenEventKind.SCREEN_OFF),
            RawScreenEvent(ms(0, 7, 0, 0), ScreenEventKind.SCREEN_ON),
            RawScreenEvent(ms(0, 7, 0, 10), ScreenEventKind.KEYGUARD_HIDDEN),
        )
        val steps = listOf(StepInterval(ms(0, 3, 15), ms(0, 3, 17), 4))

        val inferred = SleepInferenceEngine.inferNight(
            sleepDate = sleepDate,
            zoneId = zone,
            events = events,
            stepIntervals = steps,
            fallAsleepOffsetMinutes = 10,
            evaluationEpochMillis = ms(0, 9, 0),
        )

        assertNotNull(inferred)
        assertEquals("23:30", inferred?.sleepStartHm)
        assertEquals("07:00", inferred?.sleepEndHm)
        assertEquals(7.5, inferred?.durationHours ?: 0.0, 0.01)
    }

    @Test
    fun `back to sleep block within two hours merges when wake steps stay below fifteen`() {
        val events = listOf(
            RawScreenEvent(ms(-1, 23, 50), ScreenEventKind.SCREEN_OFF),
            RawScreenEvent(ms(0, 5, 0), ScreenEventKind.SCREEN_ON),
            RawScreenEvent(ms(0, 5, 1), ScreenEventKind.KEYGUARD_HIDDEN),
            RawScreenEvent(ms(0, 5, 30), ScreenEventKind.SCREEN_OFF),
            RawScreenEvent(ms(0, 7, 30), ScreenEventKind.SCREEN_ON),
            RawScreenEvent(ms(0, 7, 31), ScreenEventKind.KEYGUARD_HIDDEN),
        )

        val inferred = SleepInferenceEngine.inferNight(
            sleepDate = sleepDate,
            zoneId = zone,
            events = events,
            stepIntervals = emptyList(),
            fallAsleepOffsetMinutes = 10,
            evaluationEpochMillis = ms(0, 10, 0),
        )

        // 00:00 -> 07:30 = 7.5 h minus 0.5 h awake gap = 7.0 h
        assertNotNull(inferred)
        assertEquals("00:00", inferred?.sleepStartHm)
        assertEquals("07:30", inferred?.sleepEndHm)
        assertEquals(7.0, inferred?.durationHours ?: 0.0, 0.01)
    }

    @Test
    fun `fifteen steps within forty five minutes confirm wake before desk idle block`() {
        val events = listOf(
            RawScreenEvent(ms(-1, 22, 50), ScreenEventKind.SCREEN_OFF),
            RawScreenEvent(ms(0, 6, 0), ScreenEventKind.SCREEN_ON),
            RawScreenEvent(ms(0, 6, 1), ScreenEventKind.KEYGUARD_HIDDEN),
            RawScreenEvent(ms(0, 7, 0), ScreenEventKind.SCREEN_OFF),
            RawScreenEvent(ms(0, 8, 30), ScreenEventKind.SCREEN_ON),
        )
        val steps = listOf(StepInterval(ms(0, 6, 10), ms(0, 6, 25), 28))

        val inferred = SleepInferenceEngine.inferNight(
            sleepDate = sleepDate,
            zoneId = zone,
            events = events,
            stepIntervals = steps,
            fallAsleepOffsetMinutes = 10,
            evaluationEpochMillis = ms(0, 10, 0),
        )

        assertNotNull(inferred)
        assertEquals("23:00", inferred?.sleepStartHm)
        assertEquals("06:00", inferred?.sleepEndHm)
        assertEquals(7.0, inferred?.durationHours ?: 0.0, 0.01)
    }

    @Test
    fun `ongoing sleep block at three am returns null until wake completes`() {
        val events = listOf(
            RawScreenEvent(ms(-1, 23, 30), ScreenEventKind.SCREEN_OFF),
        )

        val ongoingAt3Am = SleepInferenceEngine.inferNight(
            sleepDate = sleepDate,
            zoneId = zone,
            events = events,
            stepIntervals = emptyList(),
            fallAsleepOffsetMinutes = 10,
            evaluationEpochMillis = ms(0, 3, 15),
        )

        assertNull(ongoingAt3Am)
    }

    @Test
    fun `split overnight sleep with four minute unlocked break keeps first segment`() {
        val events = listOf(
            RawScreenEvent(ms(-1, 23, 30), ScreenEventKind.SCREEN_OFF),
            RawScreenEvent(ms(0, 2, 30), ScreenEventKind.SCREEN_ON),
            RawScreenEvent(ms(0, 2, 30, 5), ScreenEventKind.KEYGUARD_HIDDEN),
            RawScreenEvent(ms(0, 2, 34), ScreenEventKind.SCREEN_OFF),
            RawScreenEvent(ms(0, 7, 4), ScreenEventKind.SCREEN_ON),
            RawScreenEvent(ms(0, 7, 4, 10), ScreenEventKind.KEYGUARD_HIDDEN),
        )

        val inferred = SleepInferenceEngine.inferNight(
            sleepDate = sleepDate,
            zoneId = zone,
            events = events,
            stepIntervals = emptyList(),
            fallAsleepOffsetMinutes = 10,
            evaluationEpochMillis = ms(0, 9, 0),
        )

        // (444 min span - 4 min awake) / 60 = 7.3333 h
        assertNotNull(inferred)
        assertEquals("23:40", inferred?.sleepStartHm)
        assertEquals("07:04", inferred?.sleepEndHm)
        assertEquals(7.33, inferred?.durationHours ?: 0.0, 0.01)
    }

    @Test
    fun `two sub three hour sleep blocks across brief zero step break merge into night`() {
        val events = listOf(
            RawScreenEvent(ms(-1, 23, 30), ScreenEventKind.SCREEN_OFF),
            RawScreenEvent(ms(0, 2, 15), ScreenEventKind.SCREEN_ON),
            RawScreenEvent(ms(0, 2, 15, 5), ScreenEventKind.KEYGUARD_HIDDEN),
            RawScreenEvent(ms(0, 2, 19), ScreenEventKind.SCREEN_OFF),
            RawScreenEvent(ms(0, 5, 14), ScreenEventKind.SCREEN_ON),
            RawScreenEvent(ms(0, 5, 14, 10), ScreenEventKind.KEYGUARD_HIDDEN),
        )

        val inferred = SleepInferenceEngine.inferNight(
            sleepDate = sleepDate,
            zoneId = zone,
            events = events,
            stepIntervals = emptyList(),
            fallAsleepOffsetMinutes = 10,
            evaluationEpochMillis = ms(0, 8, 30),
        )

        // (334 min span - 4 min awake) / 60 = 5.50 h
        assertNotNull(inferred)
        assertEquals("23:40", inferred?.sleepStartHm)
        assertEquals("05:14", inferred?.sleepEndHm)
        assertEquals(5.50, inferred?.durationHours ?: 0.0, 0.01)
    }

    @Test
    fun `ongoing back to sleep block at five am withholds premature wake commit`() {
        val events = listOf(
            RawScreenEvent(ms(-1, 23, 0), ScreenEventKind.SCREEN_OFF),
            RawScreenEvent(ms(0, 3, 0), ScreenEventKind.SCREEN_ON),
            RawScreenEvent(ms(0, 3, 0, 5), ScreenEventKind.KEYGUARD_HIDDEN),
            RawScreenEvent(ms(0, 3, 5), ScreenEventKind.SCREEN_OFF),
        )

        val ongoingAt5Am = SleepInferenceEngine.inferNight(
            sleepDate = sleepDate,
            zoneId = zone,
            events = events,
            stepIntervals = emptyList(),
            fallAsleepOffsetMinutes = 10,
            evaluationEpochMillis = ms(0, 5, 0),
        )

        assertNull(ongoingAt5Am)
    }
}
