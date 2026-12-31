package com.cutstepssync.ui.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import com.cutstepssync.data.db.BodyMetricEntity
import com.cutstepssync.data.db.WorkoutSetWithExercise
import com.cutstepssync.domain.analytics.SessionTonnageSummary
import com.cutstepssync.domain.analytics.StatsOverviewSummary
import com.cutstepssync.domain.analytics.WorkoutAnalytics
import com.cutstepssync.ui.components.formatKgCompact
import com.cutstepssync.ui.components.formatKgOneDecimal
import com.cutstepssync.ui.components.formatTonnageCompact
import com.cutstepssync.ui.theme.RepsPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * Offscreen `1080×1350` editorial dark-OLED / active-world poster generator for 1-tap session
 * and cut-block summary sharing via Android `FileProvider` + native Share Sheet.
 */
object WorkoutPosterRenderer {
    const val POSTER_WIDTH = 1080
    const val POSTER_HEIGHT = 1350

    private data class PosterExerciseRow(
        val name: String,
        val setCount: Int,
        val bestSetLabel: String,
        val setTrail: String,
        val hasPr: Boolean,
    )

    fun renderSessionPoster(
        date: LocalDate,
        daySets: List<WorkoutSetWithExercise>,
        summary: SessionTonnageSummary,
        palette: RepsPalette,
        templateName: String? = null,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(POSTER_WIDTH, POSTER_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawPosterBackdrop(canvas, palette)

        val dateHeader = date.format(DateTimeFormatter.ofPattern("EEE · MMM d, yyyy", Locale.US)).uppercase(Locale.US)
        val title = templateName?.takeIf { it.isNotBlank() } ?: "Training Session"

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val padX = 76f

        // Top eyebrow + subtle REPS wordmark
        paint.color = palette.accent.toArgb()
        paint.textSize = 28f
        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        paint.letterSpacing = 0.14f
        canvas.drawText(dateHeader, padX, 118f, paint)

        paint.color = palette.textMuted.toArgb()
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("REPS", POSTER_WIDTH - padX, 118f, paint)
        paint.textAlign = Paint.Align.LEFT
        paint.letterSpacing = 0f

        // Hero title
        paint.color = palette.textPrimary.toArgb()
        paint.textSize = 72f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText(ellipsize(title, paint, POSTER_WIDTH - padX * 2f), padX, 206f, paint)

        // Subtle accent hairline
        paint.color = palette.accent.toArgb()
        canvas.drawRoundRect(RectF(padX, 232f, padX + 108f, 239f), 4f, 4f, paint)

        // 3 Hero KPI cards
        val deltaTag = summary.deltaPercentVsPrevious?.let { d ->
            String.format(Locale.US, "%+.0f%% vs last", d)
        } ?: "Logged"
        drawKpiRow(
            canvas = canvas,
            yTop = 284f,
            palette = palette,
            cards = listOf(
                Triple("VOLUME", if (summary.totalTonnageKg > 0.0) formatTonnageCompact(summary.totalTonnageKg) else "—", deltaTag),
                Triple("SETS", summary.totalSets.toString(), "${daySets.map { it.exercise.id }.distinct().size} exercises"),
                Triple("PRS", summary.prCount.toString(), if (summary.prCount > 0) "New records" else "Solid work"),
            ),
            highlightThird = summary.prCount > 0,
        )

        // Exercise breakdown list (up to 6 lifts)
        val rows = daySets
            .groupBy { it.exercise.id }
            .values
            .map { group ->
                val ex = group.first().exercise
                val best = group.maxByOrNull { WorkoutAnalytics.estimate1Rm(it.set.weightKg ?: 0.0, it.set.reps ?: 0) }
                    ?: group.first()
                val w = best.set.weightKg ?: 0.0
                val r = best.set.reps ?: 0
                val bestLabel = when {
                    w > 0.0 && r > 0 -> "${formatKgCompact(w)} kg × $r"
                    r > 0 -> "BW × $r"
                    else -> "${group.size} sets"
                }
                val trail = group.take(5).joinToString(" · ") { item ->
                    val sw = item.set.weightKg ?: 0.0
                    val sr = item.set.reps ?: 0
                    when {
                        sw > 0.0 && sr > 0 -> "${formatKgCompact(sw)}×$sr"
                        sr > 0 -> "BW×$sr"
                        else -> "1 set"
                    }
                }.let { if (group.size > 5) "$it +${group.size - 5}" else it }
                PosterExerciseRow(
                    name = ex.name,
                    setCount = group.size,
                    bestSetLabel = bestLabel,
                    setTrail = trail,
                    hasPr = group.any { it.set.isWeightPr || it.set.isRepPr || it.set.isE1rmPr },
                )
            }
            .take(6)

        var y = 524f
        paint.color = palette.textMuted.toArgb()
        paint.textSize = 24f
        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        paint.letterSpacing = 0.12f
        canvas.drawText("SESSION BREAKDOWN", padX, y, paint)
        paint.letterSpacing = 0f
        y += 28f

        val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.surface.copy(alpha = 0.90f).toArgb()
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = palette.border.toArgb()
        }

        val spaciousShortSession = rows.size in 1..3
        val rowHeight = if (spaciousShortSession) 134f else 96f
        val rowGap = if (spaciousShortSession) 20f else 12f
        rows.forEach { row ->
            val rect = RectF(padX, y, POSTER_WIDTH - padX, y + rowHeight)
            canvas.drawRoundRect(rect, 18f, 18f, cardBgPaint)
            canvas.drawRoundRect(rect, 18f, 18f, borderPaint)

            paint.color = palette.textPrimary.toArgb()
            paint.textSize = if (spaciousShortSession) 36f else 32f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            val maxNameW = POSTER_WIDTH - padX * 2f - 280f
            canvas.drawText(ellipsize(row.name, paint, maxNameW), padX + 28f, y + (if (spaciousShortSession) 50f else 44f), paint)

            paint.color = palette.textSecondary.toArgb()
            paint.textSize = if (spaciousShortSession) 25f else 23f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            val setWord = if (row.setCount == 1) "1 set" else "${row.setCount} sets"
            val subLine = if (spaciousShortSession && row.setTrail.isNotBlank()) {
                "$setWord  ·  ${row.setTrail}"
            } else {
                setWord
            }
            canvas.drawText(
                ellipsize(subLine, paint, POSTER_WIDTH - padX * 2f - 210f),
                padX + 28f,
                y + (if (spaciousShortSession) 96f else 76f),
                paint,
            )

            paint.textAlign = Paint.Align.RIGHT
            paint.color = if (row.hasPr) palette.prAccent.toArgb() else palette.textPrimary.toArgb()
            paint.textSize = if (spaciousShortSession) 35f else 32f
            paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            canvas.drawText(row.bestSetLabel, POSTER_WIDTH - padX - 28f, y + (if (spaciousShortSession) 54f else 49f), paint)

            if (row.hasPr) {
                paint.color = palette.prAccent.toArgb()
                paint.textSize = 22f
                canvas.drawText("★ PR", POSTER_WIDTH - padX - 28f, y + (if (spaciousShortSession) 96f else 78f), paint)
            }
            paint.textAlign = Paint.Align.LEFT
            y += rowHeight + rowGap
        }

        // Subtle editorial footer
        drawPosterFooter(canvas, palette, "${palette.id.label} · Logged offline on Reps")
        return bitmap
    }

    fun renderCutBlockPoster(
        today: LocalDate,
        timeframeLabel: String,
        summary: StatsOverviewSummary,
        allSets: List<WorkoutSetWithExercise>,
        bodyMetrics: List<BodyMetricEntity>,
        daysBack: Long?,
        palette: RepsPalette,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(POSTER_WIDTH, POSTER_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawPosterBackdrop(canvas, palette)

        val padX = 76f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rangeText = if (daysBack == null) {
            "ALL TIME · AS OF ${today.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)).uppercase(Locale.US)}"
        } else {
            val start = today.minusDays(daysBack - 1).format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
            val end = today.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US))
            "$timeframeLabel BLOCK · $start – $end".uppercase(Locale.US)
        }

        paint.color = palette.accent.toArgb()
        paint.textSize = 26f
        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        paint.letterSpacing = 0.12f
        canvas.drawText(rangeText, padX, 118f, paint)
        paint.textAlign = Paint.Align.RIGHT
        paint.color = palette.textMuted.toArgb()
        canvas.drawText("REPS", POSTER_WIDTH - padX, 118f, paint)
        paint.textAlign = Paint.Align.LEFT
        paint.letterSpacing = 0f

        paint.color = palette.textPrimary.toArgb()
        paint.textSize = 68f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Training Block", padX, 202f, paint)

        paint.color = palette.accent.toArgb()
        canvas.drawRoundRect(RectF(padX, 228f, padX + 108f, 235f), 4f, 4f, paint)

        drawKpiRow(
            canvas = canvas,
            yTop = 280f,
            palette = palette,
            cards = listOf(
                Triple("WORKOUTS", summary.workouts.toString(), "${summary.activeWeeklyStreak}w streak"),
                Triple("VOLUME", if (summary.totalVolumeKg > 0.0) formatTonnageCompact(summary.totalVolumeKg) else "—", "${summary.totalSets} sets"),
                Triple("PRS HIT", summary.prCount.toString(), "${summary.e1rmPrCount} 1RM PRs"),
            ),
            highlightThird = summary.prCount > 0,
        )

        var y = 516f

        // Cut / Bodyweight summary banner when weigh-ins exist
        val cutoffStr = daysBack?.let { today.minusDays(it - 1).toString() }
        val periodWeights = bodyMetrics
            .filter { it.weightKg != null && (cutoffStr == null || it.date >= cutoffStr) }
            .sortedBy { it.date }
        val latestBw = periodWeights.lastOrNull()?.weightKg
            ?: bodyMetrics.filter { it.weightKg != null }.maxByOrNull { it.date }?.weightKg

        if (periodWeights.size >= 2) {
            val firstW = periodWeights.first().weightKg!!
            val lastW = periodWeights.last().weightKg!!
            val deltaW = lastW - firstW
            val rect = RectF(padX, y, POSTER_WIDTH - padX, y + 116f)
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.surface.copy(alpha = 0.90f).toArgb() }
            val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = palette.accent.copy(alpha = 0.50f).toArgb()
            }
            canvas.drawRoundRect(rect, 20f, 20f, bg)
            canvas.drawRoundRect(rect, 20f, 20f, stroke)

            paint.color = palette.textMuted.toArgb()
            paint.textSize = 22f
            paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            canvas.drawText("BODYWEIGHT TRAJECTORY", padX + 28f, y + 42f, paint)

            paint.color = palette.textPrimary.toArgb()
            paint.textSize = 38f
            paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            canvas.drawText(
                "${formatKgOneDecimal(firstW)} → ${formatKgOneDecimal(lastW)} kg",
                padX + 28f,
                y + 90f,
                paint,
            )

            paint.textAlign = Paint.Align.RIGHT
            paint.color = if (deltaW <= 0.0) palette.gain.toArgb() else palette.accent.toArgb()
            canvas.drawText(
                String.format(Locale.US, "%+.1f kg", deltaW),
                POSTER_WIDTH - padX - 28f,
                y + 88f,
                paint,
            )
            paint.textAlign = Paint.Align.LEFT
            y += 148f
        }

        // Top 4 lifts by Est. 1RM (with ×BW Relative Strength when bodyweight exists)
        val topLifts = WorkoutAnalytics.buildTopExercisesBreakdown(
            allSets = allSets,
            today = today,
            daysBack = daysBack,
            metric = com.cutstepssync.domain.analytics.BreakdownMetric.VOLUME,
        ).filter { it.bestE1rmKg > 0.0 }.take(4)

        paint.color = palette.textMuted.toArgb()
        paint.textSize = 24f
        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        paint.letterSpacing = 0.12f
        canvas.drawText("TOP LIFTS · EST. 1RM", padX, y, paint)
        paint.letterSpacing = 0f
        y += 28f

        val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.surface.copy(alpha = 0.90f).toArgb() }
        val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = palette.border.toArgb()
        }

        topLifts.forEach { lift ->
            val rect = RectF(padX, y, POSTER_WIDTH - padX, y + 112f)
            canvas.drawRoundRect(rect, 20f, 20f, cardBg)
            canvas.drawRoundRect(rect, 20f, 20f, cardBorder)

            paint.color = palette.textPrimary.toArgb()
            paint.textSize = 34f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(ellipsize(lift.exercise.name, paint, POSTER_WIDTH - padX * 2f - 320f), padX + 28f, y + 50f, paint)

            paint.color = palette.textSecondary.toArgb()
            paint.textSize = 24f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            canvas.drawText("${lift.sets} sets · ${formatTonnageCompact(lift.volumeKg)}", padX + 28f, y + 88f, paint)

            paint.textAlign = Paint.Align.RIGHT
            paint.color = palette.accent.toArgb()
            paint.textSize = 36f
            paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            canvas.drawText("${formatKgOneDecimal(lift.bestE1rmKg)} kg", POSTER_WIDTH - padX - 28f, y + 54f, paint)

            if (latestBw != null && latestBw > 20.0) {
                val rel = lift.bestE1rmKg / latestBw
                val dots = WorkoutAnalytics.calculateDotsScore(lift.bestE1rmKg, latestBw)
                paint.color = palette.gain.toArgb()
                paint.textSize = 22f
                canvas.drawText(
                    String.format(Locale.US, "%.2f× BW · DOTS %.0f", rel, dots),
                    POSTER_WIDTH - padX - 28f,
                    y + 88f,
                    paint,
                )
            }
            paint.textAlign = Paint.Align.LEFT
            y += 128f
        }

        drawPosterFooter(canvas, palette, "${palette.id.label} · Relative strength tracked on Reps")
        return bitmap
    }

    /**
     * Compresses [bitmap] to PNG on [Dispatchers.IO], recycles the bitmap, and returns a
     * `FileProvider` [Uri] ready for [launchPosterShareChooser] on the Main thread.
     */
    suspend fun writePosterToCacheUri(
        context: Context,
        bitmap: Bitmap,
        filenamePrefix: String,
    ): Uri? = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.cacheDir, "posters").apply { mkdirs() }
            val uniqueName = "${filenamePrefix}_${System.currentTimeMillis()}.png"
            val outFile = File(dir, uniqueName)
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 96, fos)
            }
            dir.listFiles()
                ?.sortedByDescending { it.lastModified() }
                ?.drop(2)
                ?.forEach { old -> old.delete() }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        } catch (_: Throwable) {
            null
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    /** Launches the native Android Share Sheet with `ClipData` preview permissions on Android 10–15. */
    fun launchPosterShareChooser(context: Context, uri: Uri): Boolean = try {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("Workout Poster", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share Workout Poster").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        true
    } catch (_: Throwable) {
        false
    }

    /** Writes [bitmap] off the Main thread and opens the native Android Share Sheet on Main. */
    suspend fun sharePosterBitmap(
        context: Context,
        bitmap: Bitmap,
        filenamePrefix: String,
    ): Boolean {
        val uri = writePosterToCacheUri(context, bitmap, filenamePrefix) ?: return false
        return withContext(Dispatchers.Main) {
            launchPosterShareChooser(context, uri)
        }
    }

    private fun drawPosterBackdrop(canvas: Canvas, palette: RepsPalette) {
        val w = POSTER_WIDTH.toFloat()
        val h = POSTER_HEIGHT.toFloat()
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(palette.canvas.toArgb(), palette.surface.toArgb(), palette.canvas.toArgb()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w, h, basePaint)

        // Subtle atmospheric corner glow tinted by active world accent
        val glow1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.85f, h * 0.14f, w * 0.62f,
                intArrayOf(palette.accent.copy(alpha = if (palette.isLight) 0.16f else 0.24f).toArgb(), 0x00000000),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w, h, glow1)

        val glow2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.16f, h * 0.86f, w * 0.58f,
                intArrayOf(palette.ambientSecondary.copy(alpha = if (palette.isLight) 0.12f else 0.18f).toArgb(), 0x00000000),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w, h, glow2)

        // Crisp inner editorial frame
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = palette.borderStrong.copy(alpha = 0.65f).toArgb()
        }
        canvas.drawRoundRect(RectF(32f, 32f, w - 32f, h - 32f), 28f, 28f, framePaint)
    }

    private fun drawKpiRow(
        canvas: Canvas,
        yTop: Float,
        palette: RepsPalette,
        cards: List<Triple<String, String, String>>,
        highlightThird: Boolean,
    ) {
        val padX = 76f
        val gap = 22f
        val cardW = (POSTER_WIDTH - padX * 2f - gap * 2f) / 3f
        val cardH = 186f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.surface.copy(alpha = 0.92f).toArgb() }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = palette.border.toArgb()
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        cards.forEachIndexed { idx, (label, value, sub) ->
            val left = padX + idx * (cardW + gap)
            val rect = RectF(left, yTop, left + cardW, yTop + cardH)
            canvas.drawRoundRect(rect, 22f, 22f, bgPaint)
            borderPaint.color = if (idx == 2 && highlightThird) palette.prAccent.copy(alpha = 0.65f).toArgb() else palette.border.toArgb()
            canvas.drawRoundRect(rect, 22f, 22f, borderPaint)

            paint.color = palette.textMuted.toArgb()
            paint.textSize = 22f
            paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            canvas.drawText(label, left + 24f, yTop + 44f, paint)

            paint.color = if (idx == 2 && highlightThird) palette.prAccent.toArgb() else palette.textPrimary.toArgb()
            paint.textSize = 52f
            paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            canvas.drawText(ellipsize(value, paint, cardW - 44f), left + 24f, yTop + 112f, paint)

            paint.color = if (idx == 0 && sub.startsWith("+")) palette.gain.toArgb() else palette.textSecondary.toArgb()
            paint.textSize = 22f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            canvas.drawText(ellipsize(sub, paint, cardW - 44f), left + 24f, yTop + 156f, paint)
        }
    }

    private fun drawPosterFooter(canvas: Canvas, palette: RepsPalette, note: String) {
        val padX = 76f
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.border.toArgb()
            strokeWidth = 2f
        }
        canvas.drawLine(padX, POSTER_HEIGHT - 110f, POSTER_WIDTH - padX, POSTER_HEIGHT - 110f, linePaint)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textMuted.toArgb()
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText(note, padX, POSTER_HEIGHT - 64f, textPaint)
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }
}
