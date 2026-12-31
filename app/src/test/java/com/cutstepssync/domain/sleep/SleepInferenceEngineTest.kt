package com.cutstepssync.domain.sleep

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cutstepssync.data.WorkoutRepository
import com.cutstepssync.data.db.AppDatabase
import com.cutstepssync.data.db.BodyMetricEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class SleepInferenceEngineTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private val wakeDate = LocalDate.of(2026, 12, 23)
    private val prevDate = wakeDate.minusDays(1)

    private fun ms(date: LocalDate, hour: Int, minute: Int, second: Int = 0): Long =
        date.atTime(hour, minute, second).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `clean night and clean morning confirms alarm dismiss via 20 steps instead of extending to 09_00`() {
        val events = listOf(
            // 5s alarm set at 23:30
            UsageSignal(ms(prevDate, 23, 29, 55), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(prevDate, 23, 29, 56), UsageSignalType.CLOCK_OR_ALARM_FOREGROUND, "com.oneplus.deskclock"),
            UsageSignal(ms(prevDate, 23, 30, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // 8s alarm dismiss at 07:00, then phone stays off until 09:00
            UsageSignal(ms(wakeDate, 7, 0, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 0, 1), UsageSignalType.CLOCK_OR_ALARM_FOREGROUND, "com.oneplus.deskclock"),
            UsageSignal(ms(wakeDate, 7, 0, 8), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(wakeDate, 9, 0, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 9, 0, 2), UsageSignalType.KEYGUARD_HIDDEN),
        )
        val steps = listOf(
            StepPulse(ms(wakeDate, 7, 10, 0), ms(wakeDate, 7, 12, 0), 20L),
        )

        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = steps,
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
        )

        assertNotNull(inferred)
        // 23:30 + 10m = 23:40 to 07:00 = 7h20m = 7.3h (NOT 9.3h!)
        assertEquals(7.3, inferred!!.hours, 0.05)
        assertEquals(LocalTime.of(23, 40), inferred.bedTime)
        assertEquals(LocalTime.of(7, 0), inferred.wakeTime)
    }

    @Test
    fun `unlock followed by 90m screen-off with zero steps merges and wakes at 07_45`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 23, 30, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // Brief unlock at 06:15, then back to sleep for 90 minutes (0 steps)
            UsageSignal(ms(wakeDate, 6, 15, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 6, 15, 2), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(wakeDate, 6, 15, 25), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // True wake at 07:45 with sustained activity (no 60m gap in next 2h)
            UsageSignal(ms(wakeDate, 7, 45, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 45, 2), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(wakeDate, 8, 10, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(wakeDate, 8, 35, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 8, 35, 2), UsageSignalType.KEYGUARD_HIDDEN),
        )

        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = emptyList(),
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
        )

        assertNotNull(inferred)
        // 23:40 to 07:45 = 8h05m = 8.1h
        assertEquals(8.1, inferred!!.hours, 0.05)
        assertEquals(LocalTime.of(23, 40), inferred.bedTime)
        assertEquals(LocalTime.of(7, 45), inferred.wakeTime)
    }

    @Test
    fun `midnight 30s non-alarm blip at 03_15 with zero steps merges into one continuous night`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 23, 30, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // 30s screen check at 03:15 AM
            UsageSignal(ms(wakeDate, 3, 15, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 3, 15, 30), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // Final morning wake at 07:10
            UsageSignal(ms(wakeDate, 7, 10, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 10, 2), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(wakeDate, 7, 30, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 50, 0), UsageSignalType.SCREEN_INTERACTIVE),
        )

        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = emptyList(),
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
        )

        assertNotNull(inferred)
        // 23:40 to 07:10 = 7.5h
        assertEquals(7.5, inferred!!.hours, 0.05)
        assertEquals(LocalTime.of(23, 40), inferred.bedTime)
        assertEquals(LocalTime.of(7, 10), inferred.wakeTime)
    }

    @Test
    fun `auto sleep inference never overwrites an existing MANUAL sleep record`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = WorkoutRepository(context = app, db = db)
            db.bodyMetricDao().upsert(
                BodyMetricEntity(
                    date = "2026-12-23",
                    weightKg = 76.2,
                    sleepHours = 8.0,
                    sleepStartMinutes = 23 * 60 + 15,
                    sleepEndMinutes = 7 * 60 + 15,
                    sleepSource = "MANUAL",
                ),
            )

            val applied = repo.applyAutoSleepIfAllowed(
                date = "2026-12-23",
                inferred = InferredSleep(
                    hours = 6.4,
                    bedTime = LocalTime.of(0, 20),
                    wakeTime = LocalTime.of(6, 44),
                    startMinutes = 20,
                    endMinutes = 6 * 60 + 44,
                ),
                syncToWebhook = false,
            )

            assertFalse(applied)
            val stored = repo.observeBodyMetrics().first().first { it.date == "2026-12-23" }
            assertEquals(8.0, stored.sleepHours!!, 0.001)
            assertEquals("MANUAL", stored.sleepSource)
            assertEquals(23 * 60 + 15, stored.sleepStartMinutes)

            // Meanwhile, a new date with no MANUAL record DOES accept AUTO sleep
            val appliedNewDay = repo.applyAutoSleepIfAllowed(
                date = "2026-12-24",
                inferred = InferredSleep(
                    hours = 7.4,
                    bedTime = LocalTime.of(23, 40),
                    wakeTime = LocalTime.of(7, 5),
                    startMinutes = 23 * 60 + 40,
                    endMinutes = 7 * 60 + 5,
                ),
                syncToWebhook = false,
            )
            assertTrue(appliedNewDay)
            val autoStored = repo.observeBodyMetrics().first().first { it.date == "2026-12-24" }
            assertEquals(7.4, autoStored.sleepHours!!, 0.001)
            assertEquals("AUTO", autoStored.sleepSource)
        } finally {
            db.close()
        }
    }

    @Test
    fun `circular average bedtime wraps cleanly across midnight`() {
        val metrics = listOf(
            BodyMetricEntity("2026-12-22", sleepHours = 7.5, sleepStartMinutes = 23 * 60 + 30, sleepEndMinutes = 7 * 60, sleepSource = "AUTO"),
            BodyMetricEntity("2026-12-23", sleepHours = 7.5, sleepStartMinutes = 0 * 60 + 30, sleepEndMinutes = 8 * 60, sleepSource = "AUTO"),
        )

        val stats = SleepInferenceEngine.computeSummaryStats(metrics, wakeDate)

        assertEquals(7.5, stats.sevenDayAvgHours!!, 0.01)
        assertEquals("00:00", SleepInferenceEngine.formatMinutesOfDay(stats.avgBedMinutes))
        assertEquals("07:30", SleepInferenceEngine.formatMinutesOfDay(stats.avgWakeMinutes))
    }

    @Test
    fun `mid-sleep worker poll with unclosed screen-off interval returns null instead of bogus wake`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 23, 0, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
        )
        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = emptyList(),
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
            windowEndOverrideMs = ms(wakeDate, 3, 30, 0),
        )
        assertNull(inferred)
    }

    @Test
    fun `active evening unlocks before midnight are not merged as midnight blips`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 20, 0, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // Active 1-min text replies at 21:30 and 23:15
            UsageSignal(ms(prevDate, 21, 30, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(prevDate, 21, 30, 2), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(prevDate, 21, 30, 5), UsageSignalType.OTHER_FOREGROUND, "com.whatsapp"),
            UsageSignal(ms(prevDate, 21, 31, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(prevDate, 23, 15, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(prevDate, 23, 15, 2), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(prevDate, 23, 15, 5), UsageSignalType.OTHER_FOREGROUND, "com.whatsapp"),
            UsageSignal(ms(prevDate, 23, 16, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // True morning wake at 07:00
            UsageSignal(ms(wakeDate, 7, 0, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 0, 2), UsageSignalType.KEYGUARD_HIDDEN),
        )
        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = emptyList(),
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
        )
        assertNotNull(inferred)
        // Bedtime must be 23:26 (23:16 + 10m), NOT 20:10!
        assertEquals(LocalTime.of(23, 26), inferred!!.bedTime)
        assertEquals(LocalTime.of(7, 0), inferred.wakeTime)
        assertEquals(7.6, inferred.hours, 0.05)
    }

    @Test
    fun `weight-only body check-in preserves AUTO sleep provenance and window`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = WorkoutRepository(context = app, db = db)
            repo.applyAutoSleepIfAllowed(
                date = "2026-12-23",
                inferred = InferredSleep(
                    hours = 7.3,
                    bedTime = LocalTime.of(23, 40),
                    wakeTime = LocalTime.of(7, 0),
                    startMinutes = 23 * 60 + 40,
                    endMinutes = 7 * 60,
                ),
                syncToWebhook = false,
            )

            // Simulate Body Check-In saving weight only (sleepEdited = false)
            repo.saveBodyMetricAndSync(
                metric = BodyMetricEntity(date = "2026-12-23", weightKg = 76.2),
                sleepEdited = false,
            )

            val stored = repo.observeBodyMetrics().first().first { it.date == "2026-12-23" }
            assertEquals(76.2, stored.weightKg!!, 0.001)
            assertEquals(7.3, stored.sleepHours!!, 0.001)
            assertEquals("AUTO", stored.sleepSource)
            assertEquals(23 * 60 + 40, stored.sleepStartMinutes)
            assertEquals(7 * 60, stored.sleepEndMinutes)
        } finally {
            db.close()
        }
    }

    @Test
    fun `room MIGRATION_1_2 preserves v1 body_metrics rows and defaults sleepSource to MANUAL`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dbFile = File.createTempFile("migration_v1_", ".db", app.cacheDir)
        try {
            val config = SupportSQLiteOpenHelper.Configuration.builder(app)
                .name(dbFile.absolutePath)
                .callback(
                    object : SupportSQLiteOpenHelper.Callback(1) {
                        override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                            db.execSQL(
                                """CREATE TABLE body_metrics (
                                    date TEXT NOT NULL PRIMARY KEY,
                                    weightKg REAL,
                                    waistCm REAL,
                                    sleepHours REAL,
                                    notes TEXT
                                )""",
                            )
                            db.execSQL(
                                "INSERT INTO body_metrics VALUES ('2026-12-22', 76.4, 82.0, 7.5, 'v1 row')",
                            )
                        }
                        override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                    },
                )
                .build()
            val helper = FrameworkSQLiteOpenHelperFactory().create(config)
            val writable = helper.writableDatabase
            AppDatabase.MIGRATION_1_2.migrate(writable)
            writable.query("SELECT date, weightKg, sleepHours, sleepStartMinutes, sleepEndMinutes, sleepSource FROM body_metrics").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("2026-12-22", c.getString(0))
                assertEquals(76.4, c.getDouble(1), 0.001)
                assertEquals(7.5, c.getDouble(2), 0.001)
                assertTrue(c.isNull(3))
                assertTrue(c.isNull(4))
                assertEquals("MANUAL", c.getString(5))
            }
            helper.close()
        } finally {
            dbFile.delete()
        }
    }

    @Test
    fun `passive lockscreen notification after 04_30 AM does not prematurely truncate sleep`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 23, 0, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // 5s passive notification at 05:00 AM (no unlock, no alarm, no foreground app, 0 steps)
            UsageSignal(ms(wakeDate, 5, 0, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 5, 0, 5), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // True morning wake at 07:00 AM
            UsageSignal(ms(wakeDate, 7, 0, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 0, 2), UsageSignalType.KEYGUARD_HIDDEN),
        )
        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = emptyList(),
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
        )
        assertNotNull(inferred)
        assertEquals(LocalTime.of(23, 10), inferred!!.bedTime)
        assertEquals(LocalTime.of(7, 0), inferred.wakeTime)
        assertEquals(7.8, inferred.hours, 0.05)
    }

    @Test
    fun `passive notification inside a 90m back-to-sleep gap does not split look-ahead`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 23, 30, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // Brief unlock at 06:00 with 0 steps, back to sleep 06:00:15..07:30
            UsageSignal(ms(wakeDate, 6, 0, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 6, 0, 2), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(wakeDate, 6, 0, 15), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // 5s silent push notification at 06:45 (must NOT break the 90m back-to-sleep gap)
            UsageSignal(ms(wakeDate, 6, 45, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 6, 45, 5), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // True morning wake at 07:30 with activity
            UsageSignal(ms(wakeDate, 7, 30, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 30, 2), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(wakeDate, 7, 50, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(wakeDate, 8, 10, 0), UsageSignalType.SCREEN_INTERACTIVE),
        )
        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = emptyList(),
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
        )
        assertNotNull(inferred)
        assertEquals(LocalTime.of(23, 40), inferred!!.bedTime)
        assertEquals(LocalTime.of(7, 30), inferred.wakeTime)
        assertEquals(7.8, inferred.hours, 0.05)
    }

    @Test
    fun `40s lockscreen check at 07_00 followed by activity confirms wake at 07_00 without stretching`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 23, 0, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // 40s lockscreen check at 07:00, then active again at 07:20 (no >=60m gap ahead)
            UsageSignal(ms(wakeDate, 7, 0, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 0, 40), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 20, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 20, 2), UsageSignalType.KEYGUARD_HIDDEN),
        )
        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = emptyList(),
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
        )
        assertNotNull(inferred)
        assertEquals(LocalTime.of(23, 10), inferred!!.bedTime)
        assertEquals(LocalTime.of(7, 0), inferred.wakeTime)
        assertEquals(7.8, inferred.hours, 0.05)
    }

    @Test
    fun `morning steps after real wake do not bleed backward into a silent notification 40m earlier`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 23, 0, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // 5s silent push notification at 06:20 while asleep
            UsageSignal(ms(wakeDate, 6, 20, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 6, 20, 5), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // Real wake at 07:00 followed by 20 steps at 07:02
            UsageSignal(ms(wakeDate, 7, 0, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 0, 2), UsageSignalType.KEYGUARD_HIDDEN),
        )
        val steps = listOf(
            StepPulse(ms(wakeDate, 7, 2, 0), ms(wakeDate, 7, 4, 0), 20L),
        )
        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = steps,
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
        )
        assertNotNull(inferred)
        assertEquals(LocalTime.of(23, 10), inferred!!.bedTime)
        assertEquals(LocalTime.of(7, 0), inferred.wakeTime)
        assertEquals(7.8, inferred.hours, 0.05)
    }

    @Test
    fun `completed night followed by brief lockscreen blip and unclosed trailing screen-off still infers wake`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 23, 0, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 0, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 0, 15), UsageSignalType.SCREEN_NON_INTERACTIVE),
        )
        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = emptyList(),
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
            windowEndOverrideMs = ms(wakeDate, 7, 20, 0),
        )
        assertNotNull(inferred)
        assertEquals(LocalTime.of(23, 10), inferred!!.bedTime)
        assertEquals(LocalTime.of(7, 0), inferred.wakeTime)
        assertEquals(7.8, inferred.hours, 0.05)
    }

    @Test
    fun `silent push notification before a 105m unclosed trailing screen-off returns null instead of premature wake`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 23, 0, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // 5s silent push notification at 04:45 while user remains asleep until 06:30 worker poll
            UsageSignal(ms(wakeDate, 4, 45, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 4, 45, 5), UsageSignalType.SCREEN_NON_INTERACTIVE),
        )
        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = emptyList(),
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
            windowEndOverrideMs = ms(wakeDate, 6, 30, 0),
        )
        assertNull(inferred)
    }

    @Test
    fun `active pre-midnight phone session after 3_5h idle does not pull bedtime back to 20_00`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 20, 0, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // Active 20m phone use 23:30..23:50 before bed
            UsageSignal(ms(prevDate, 23, 30, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(prevDate, 23, 30, 2), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(prevDate, 23, 30, 5), UsageSignalType.OTHER_FOREGROUND, "com.instagram.android"),
            UsageSignal(ms(prevDate, 23, 50, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // Real wake at 07:00
            UsageSignal(ms(wakeDate, 7, 0, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 0, 2), UsageSignalType.KEYGUARD_HIDDEN),
        )
        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = emptyList(),
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
        )
        assertNotNull(inferred)
        assertEquals(LocalTime.of(0, 0), inferred!!.bedTime)
        assertEquals(LocalTime.of(7, 0), inferred.wakeTime)
        assertEquals(7.0, inferred.hours, 0.05)
    }

    @Test
    fun `40m active morning phone session followed by 80m desk idle confirms wake at 07_00`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 23, 0, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // Active 40m morning scrolling 07:00..07:40, then phone left on desk 07:40..09:00
            UsageSignal(ms(wakeDate, 7, 0, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 0, 2), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(wakeDate, 7, 0, 5), UsageSignalType.OTHER_FOREGROUND, "com.chrome"),
            UsageSignal(ms(wakeDate, 7, 40, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(wakeDate, 9, 0, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 9, 0, 2), UsageSignalType.KEYGUARD_HIDDEN),
        )
        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = emptyList(),
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
        )
        assertNotNull(inferred)
        assertEquals(LocalTime.of(23, 10), inferred!!.bedTime)
        assertEquals(LocalTime.of(7, 0), inferred.wakeTime)
        assertEquals(7.8, inferred.hours, 0.05)
    }

    @Test
    fun `late bedtime night 01_30 to 08_30 merges brief 10s unlock at 04_45 instead of splitting`() {
        val events = listOf(
            UsageSignal(ms(wakeDate, 1, 30, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(wakeDate, 4, 45, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 4, 45, 2), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(wakeDate, 4, 45, 10), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(wakeDate, 8, 30, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 8, 30, 2), UsageSignalType.KEYGUARD_HIDDEN),
        )
        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = emptyList(),
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
        )
        assertNotNull(inferred)
        assertEquals(LocalTime.of(1, 40), inferred!!.bedTime)
        assertEquals(LocalTime.of(8, 30), inferred.wakeTime)
        assertEquals(6.8, inferred.hours, 0.05)
    }

    @Test
    fun `look-ahead stops at intervening active phone session and does not stretch wake into later desk idle`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 23, 0, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // 5m wake in bed at 07:00, then 45m shower (07:05..07:50), then 40m active phone use (07:50..08:30), then 80m desk idle
            UsageSignal(ms(wakeDate, 7, 0, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 0, 2), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(wakeDate, 7, 5, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 50, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 50, 2), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(wakeDate, 8, 30, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(wakeDate, 9, 50, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 9, 50, 2), UsageSignalType.KEYGUARD_HIDDEN),
        )
        val steps = listOf(
            StepPulse(ms(wakeDate, 7, 51, 0), ms(wakeDate, 8, 0, 0), 300L),
        )
        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = steps,
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
        )
        assertNotNull(inferred)
        assertEquals(LocalTime.of(23, 10), inferred!!.bedTime)
        assertEquals(LocalTime.of(7, 0), inferred.wakeTime)
        assertEquals(7.8, inferred.hours, 0.05)
    }

    @Test
    fun `consumed mid-sleep sub-block cannot emit a bogus wake while trailing sleep block is still unclosed`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 23, 0, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(wakeDate, 4, 35, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 4, 35, 2), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(wakeDate, 4, 35, 15), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 50, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 50, 2), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(wakeDate, 7, 50, 15), UsageSignalType.SCREEN_NON_INTERACTIVE),
        )
        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = emptyList(),
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
            windowEndOverrideMs = ms(wakeDate, 9, 0, 0),
        )
        assertNull(inferred)
    }

    @Test
    fun `local body and manual sleep saves persist immediately without touching network and coalesce updates`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        var webhookCalls = 0
        val failingWebhook = com.cutstepssync.WebhookClient(
            endpointUrlProvider = {
                webhookCalls++
                throw AssertionError("Network must not be called during instant local save")
            },
            tokenProvider = { "unused" },
        )
        try {
            val repo = WorkoutRepository(context = app, db = db, webhookClient = failingWebhook)
            repo.saveBodyMetricLocal(
                metric = BodyMetricEntity(date = "2026-12-23", weightKg = 76.2),
                sleepEdited = false,
            )
            repo.saveBodyMetricLocal(
                metric = BodyMetricEntity(date = "2026-12-23", waistCm = 82.1),
                sleepEdited = false,
            )
            repo.saveManualSleepLocal(
                date = "2026-12-23",
                hours = 7.6,
                startMinutes = 23 * 60 + 30,
                endMinutes = 7 * 60 + 6,
            )

            assertEquals(0, webhookCalls)
            val stored = repo.observeBodyMetrics().first().first { it.date == "2026-12-23" }
            assertEquals(76.2, stored.weightKg!!, 0.001)
            assertEquals(82.1, stored.waistCm!!, 0.001)
            assertEquals(7.6, stored.sleepHours!!, 0.001)
            assertEquals("MANUAL", stored.sleepSource)
        } finally {
            db.close()
        }
    }

    @Test
    fun `7-day auto-sleep backfill loops today-7 through today, skips nulls, and protects MANUAL nights`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = WorkoutRepository(context = app, db = db)
            val today = LocalDate.of(2026, 12, 23)
            val manualDate = today.minusDays(2).toString() // 2026-12-21
            val missingDate = today.minusDays(5) // 2026-12-18 returns null (<3h)

            repo.saveManualSleepLocal(
                date = manualDate,
                hours = 8.4,
                startMinutes = 23 * 60,
                endMinutes = 7 * 60 + 24,
            )

            val queriedDates = mutableListOf<LocalDate>()
            val written = repo.backfillAutoSleepWindow(
                today = today,
                daysBack = 7L,
                hasUsageAccessCheck = { true },
                inferForDate = { d, _ ->
                    queriedDates.add(d)
                    if (d == missingDate) {
                        null
                    } else {
                        InferredSleep(
                            hours = 7.2,
                            bedTime = LocalTime.of(23, 45),
                            wakeTime = LocalTime.of(6, 57),
                            startMinutes = 23 * 60 + 45,
                            endMinutes = 6 * 60 + 57,
                        )
                    }
                },
            )

            // Queried 7 non-manual dates out of the 8-day [today-7 .. today] window; skipped MANUAL before querying
            assertEquals(7, queriedDates.size)
            assertEquals(today.minusDays(7), queriedDates.first())
            assertEquals(today, queriedDates.last())
            assertEquals(6, written.size)

            val stored = repo.observeBodyMetrics().first().associateBy { it.date }
            assertEquals(7, stored.size) // 6 AUTO + 1 MANUAL
            assertEquals(8.4, stored.getValue(manualDate).sleepHours!!, 0.001)
            assertEquals("MANUAL", stored.getValue(manualDate).sleepSource)
            assertNull(stored[missingDate.toString()])
            assertEquals("AUTO", stored.getValue(today.toString()).sleepSource)
            assertEquals("AUTO", stored.getValue(today.minusDays(7).toString()).sleepSource)

            // Second run with identical inference is idempotent and writes 0 dates
            val secondRun = repo.backfillAutoSleepWindow(
                today = today,
                daysBack = 7L,
                hasUsageAccessCheck = { true },
                inferForDate = { d, _ ->
                    if (d == missingDate) null else InferredSleep(7.2, LocalTime.of(23, 45), LocalTime.of(6, 57), 23 * 60 + 45, 6 * 60 + 57)
                },
            )
            assertTrue(secondRun.isEmpty())

            // Summary stats compute bedtime and wake over the exact same 7-day window as 7-Day Avg
            val stats = SleepInferenceEngine.computeSummaryStats(stored.values.toList(), today)
            assertNotNull(stats.sevenDayAvgHours)
            assertNotNull(stats.avgBedMinutes)
            assertNotNull(stats.avgWakeMinutes)
        } finally {
            db.close()
        }
    }

    @Test
    fun `waking at 07_00 to set alarm 30 minutes later and sleeping until 07_30 infers 07_30 even with steps at 07_35`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 23, 30, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // 07:00 alarm -> user unlocks, opens Clock, sets alarm for 07:30, screen off in 25s
            UsageSignal(ms(wakeDate, 7, 0, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 0, 2), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(wakeDate, 7, 0, 4), UsageSignalType.CLOCK_OR_ALARM_FOREGROUND, "com.oneplus.deskclock"),
            UsageSignal(ms(wakeDate, 7, 0, 25), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // Sleeps 30 more minutes -> real wake at 07:30
            UsageSignal(ms(wakeDate, 7, 30, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 30, 2), UsageSignalType.CLOCK_OR_ALARM_FOREGROUND, "com.oneplus.deskclock"),
            UsageSignal(ms(wakeDate, 7, 30, 10), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(wakeDate, 8, 50, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 8, 50, 2), UsageSignalType.KEYGUARD_HIDDEN),
        )
        // Steps at 07:35 (within 45m of 07:00!) must NOT bleed backward into the 07:00 alarm
        val steps = listOf(
            StepPulse(ms(wakeDate, 7, 35, 0), ms(wakeDate, 7, 37, 0), 25L),
        )

        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = steps,
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
        )

        assertNotNull(inferred)
        assertEquals(LocalTime.of(23, 40), inferred!!.bedTime)
        assertEquals(LocalTime.of(7, 30), inferred.wakeTime)
        assertEquals(7.8, inferred.hours, 0.05)
    }

    @Test
    fun `repeating alarm snooze loop at 07_00 07_09 07_18 merges until real wake at 07_27`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 23, 30, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // Unattended / snoozed alarm rings at 07:00, 07:09, 07:18
            UsageSignal(ms(wakeDate, 7, 0, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 0, 1), UsageSignalType.CLOCK_OR_ALARM_FOREGROUND, "com.oplus.alarmclock"),
            UsageSignal(ms(wakeDate, 7, 1, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 9, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 9, 1), UsageSignalType.CLOCK_OR_ALARM_FOREGROUND, "com.oplus.alarmclock"),
            UsageSignal(ms(wakeDate, 7, 10, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 18, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 18, 1), UsageSignalType.CLOCK_OR_ALARM_FOREGROUND, "com.oplus.alarmclock"),
            UsageSignal(ms(wakeDate, 7, 19, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // Real wake at 07:27 with unlock + messaging app
            UsageSignal(ms(wakeDate, 7, 27, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 27, 2), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(wakeDate, 7, 27, 5), UsageSignalType.OTHER_FOREGROUND, "com.whatsapp"),
            UsageSignal(ms(wakeDate, 7, 45, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(wakeDate, 8, 5, 0), UsageSignalType.SCREEN_INTERACTIVE),
        )

        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = emptyList(),
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
        )

        assertNotNull(inferred)
        assertEquals(LocalTime.of(23, 40), inferred!!.bedTime)
        assertEquals(LocalTime.of(7, 27), inferred.wakeTime)
        assertEquals(7.8, inferred.hours, 0.05)
    }

    @Test
    fun `OEM lockscreen-only repeating alarm without clock ACTIVITY_RESUMED merges until real unlock`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 23, 30, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // Lockscreen alarm rings 1 min at 06:45, 06:55, 07:05 without emitting clock package or unlock
            UsageSignal(ms(wakeDate, 6, 45, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 6, 46, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(wakeDate, 6, 55, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 6, 56, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 5, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 6, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // Real wake at 07:15 with unlock
            UsageSignal(ms(wakeDate, 7, 15, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 15, 2), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(wakeDate, 7, 15, 5), UsageSignalType.OTHER_FOREGROUND, "com.instagram.android"),
        )

        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = emptyList(),
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
        )

        assertNotNull(inferred)
        assertEquals(LocalTime.of(23, 40), inferred!!.bedTime)
        assertEquals(LocalTime.of(7, 15), inferred.wakeTime)
        assertEquals(7.6, inferred.hours, 0.05)
    }

    @Test
    fun `glancing at another app while resetting alarm 30m later still merges back to sleep`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 23, 30, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // 07:00 wake -> quick unlock + message peek + open Clock to push alarm to 07:35 (all in 45s)
            UsageSignal(ms(wakeDate, 7, 0, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 0, 2), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(wakeDate, 7, 0, 5), UsageSignalType.OTHER_FOREGROUND, "com.whatsapp"),
            UsageSignal(ms(wakeDate, 7, 0, 20), UsageSignalType.CLOCK_OR_ALARM_FOREGROUND, "com.oneplus.deskclock"),
            UsageSignal(ms(wakeDate, 7, 0, 45), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // Sleeps 34 min -> rescheduled alarm fires at 07:35
            UsageSignal(ms(wakeDate, 7, 35, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 35, 1), UsageSignalType.CLOCK_OR_ALARM_FOREGROUND, "com.oneplus.deskclock"),
            UsageSignal(ms(wakeDate, 7, 35, 2), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(wakeDate, 7, 35, 5), UsageSignalType.OTHER_FOREGROUND, "com.whatsapp"),
        )

        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = emptyList(),
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
        )

        assertNotNull(inferred)
        assertEquals(LocalTime.of(23, 40), inferred!!.bedTime)
        assertEquals(LocalTime.of(7, 35), inferred.wakeTime)
        assertEquals(7.9, inferred.hours, 0.05)
    }

    @Test
    fun `dismissing 07_00 alarm and leaving phone on nightstand during a 25m shower reports 07_00 wake`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 23, 30, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // 07:00 alarm rings -> user dismisses cleanly and puts phone down for a 25m shower
            UsageSignal(ms(wakeDate, 7, 0, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 0, 2), UsageSignalType.CLOCK_OR_ALARM_FOREGROUND, "com.oneplus.deskclock"),
            UsageSignal(ms(wakeDate, 7, 0, 20), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // Phone unlocked after shower at 07:25 (no second alarm!)
            UsageSignal(ms(wakeDate, 7, 25, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 25, 2), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(wakeDate, 7, 25, 5), UsageSignalType.OTHER_FOREGROUND, "com.whatsapp"),
        )

        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = emptyList(),
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
        )

        assertNotNull(inferred)
        assertEquals(LocalTime.of(23, 40), inferred!!.bedTime)
        assertEquals(LocalTime.of(7, 0), inferred.wakeTime)
        assertEquals(7.3, inferred.hours, 0.05)
    }

    @Test
    fun `missing Health Connect step permission (null stepPulses) still merges alarm-to-alarm reschedule without blind no-step merge`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 23, 30, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 0, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 0, 3), UsageSignalType.CLOCK_OR_ALARM_FOREGROUND, "com.oneplus.deskclock"),
            UsageSignal(ms(wakeDate, 7, 0, 20), UsageSignalType.SCREEN_NON_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 30, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 30, 2), UsageSignalType.CLOCK_OR_ALARM_FOREGROUND, "com.oneplus.deskclock"),
            UsageSignal(ms(wakeDate, 7, 30, 15), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // 10m gap after final alarm without another alarm and with null step data must stay at 07:30
            UsageSignal(ms(wakeDate, 7, 40, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 40, 2), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(wakeDate, 7, 40, 5), UsageSignalType.OTHER_FOREGROUND, "com.whatsapp"),
        )

        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = null,
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
        )

        assertNotNull(inferred)
        assertEquals(LocalTime.of(23, 40), inferred!!.bedTime)
        assertEquals(LocalTime.of(7, 30), inferred.wakeTime)
        assertEquals(7.8, inferred.hours, 0.05)
    }

    @Test
    fun `lockscreen snooze without clock foreground followed 30m later by second alarm merges to 07_30`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 23, 30, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // 07:00 lockscreen snooze (hardware button / lockscreen tap: no CLOCK foreground, no other app)
            UsageSignal(ms(wakeDate, 7, 0, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 0, 35), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // 07:30 follow-up alarm rings with Clock foreground -> real wake
            UsageSignal(ms(wakeDate, 7, 30, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 30, 1), UsageSignalType.CLOCK_OR_ALARM_FOREGROUND, "com.oneplus.deskclock"),
            UsageSignal(ms(wakeDate, 7, 30, 4), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(wakeDate, 7, 30, 10), UsageSignalType.OTHER_FOREGROUND, "com.whatsapp"),
        )

        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = emptyList(),
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
        )

        assertNotNull(inferred)
        assertEquals(LocalTime.of(23, 40), inferred!!.bedTime)
        assertEquals(LocalTime.of(7, 30), inferred.wakeTime)
        assertEquals(7.8, inferred.hours, 0.05)
    }

    @Test
    fun `unattended 8-minute ringing alarm timeout followed 15m later by next alarm merges to final wake`() {
        val events = listOf(
            UsageSignal(ms(prevDate, 23, 30, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // 07:00 alarm rings unattended for 8 min before auto-silencing (no unlock, no other app)
            UsageSignal(ms(wakeDate, 7, 0, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 0, 1), UsageSignalType.CLOCK_OR_ALARM_FOREGROUND, "com.oneplus.deskclock"),
            UsageSignal(ms(wakeDate, 7, 8, 0), UsageSignalType.SCREEN_NON_INTERACTIVE),
            // 07:23 next alarm fires -> user wakes up
            UsageSignal(ms(wakeDate, 7, 23, 0), UsageSignalType.SCREEN_INTERACTIVE),
            UsageSignal(ms(wakeDate, 7, 23, 1), UsageSignalType.CLOCK_OR_ALARM_FOREGROUND, "com.oneplus.deskclock"),
            UsageSignal(ms(wakeDate, 7, 23, 3), UsageSignalType.KEYGUARD_HIDDEN),
            UsageSignal(ms(wakeDate, 7, 23, 8), UsageSignalType.OTHER_FOREGROUND, "com.instagram.android"),
        )

        val inferred = SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = events,
            stepPulses = emptyList(),
            zoneId = zone,
            fallAsleepOffsetMinutes = 10,
        )

        assertNotNull(inferred)
        assertEquals(LocalTime.of(23, 40), inferred!!.bedTime)
        assertEquals(LocalTime.of(7, 23), inferred.wakeTime)
        assertEquals(7.7, inferred.hours, 0.05)
    }
}
