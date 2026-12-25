package app.reps.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Provide 24dp vector icons with uniform 2dp stroke weight and rounded caps. */
object RepsIcons {

    private fun strokeIcon(name: String, block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block,
            )
        }.build()
    }

    val Barbell: ImageVector = strokeIcon("Barbell") {
        moveTo(2f, 12f); lineTo(22f, 12f)
        moveTo(6f, 7f); lineTo(6f, 17f)
        moveTo(18f, 7f); lineTo(18f, 17f)
        moveTo(3.5f, 9f); lineTo(3.5f, 15f)
        moveTo(20.5f, 9f); lineTo(20.5f, 15f)
    }

    val Calendar: ImageVector = strokeIcon("Calendar") {
        moveTo(4f, 6f); lineTo(20f, 6f); lineTo(20f, 20f); lineTo(4f, 20f); close()
        moveTo(4f, 10f); lineTo(20f, 10f)
        moveTo(8f, 3f); lineTo(8f, 7f)
        moveTo(16f, 3f); lineTo(16f, 7f)
    }

    val Chart: ImageVector = strokeIcon("Chart") {
        moveTo(4f, 19f); lineTo(20f, 19f)
        moveTo(5f, 15f); lineTo(10f, 10f); lineTo(14f, 13f); lineTo(19f, 6f)
    }

    val Scale: ImageVector = strokeIcon("Scale") {
        moveTo(5f, 4f); lineTo(19f, 4f); lineTo(20f, 20f); lineTo(4f, 20f); close()
        moveTo(9f, 8f); lineTo(15f, 8f); lineTo(14f, 12f); lineTo(10f, 12f); close()
        moveTo(12f, 11f); lineTo(13.5f, 9f)
    }

    val Moon: ImageVector = strokeIcon("Moon") {
        moveTo(19f, 14.5f)
        curveTo(17.5f, 15.2f, 15.8f, 15.5f, 14f, 15f)
        curveTo(10.5f, 14f, 8.5f, 10.5f, 9.5f, 7f)
        curveTo(9.8f, 5.8f, 10.4f, 4.8f, 11.2f, 4f)
        curveTo(7.5f, 4.4f, 4.5f, 7.6f, 4.5f, 11.5f)
        curveTo(4.5f, 15.8f, 8f, 19.3f, 12.3f, 19.3f)
        curveTo(15.4f, 19.3f, 18f, 17.4f, 19f, 14.5f)
    }

    val Sync: ImageVector = strokeIcon("Sync") {
        moveTo(20f, 11f)
        curveTo(19.5f, 6.8f, 15.9f, 4f, 12f, 4f)
        curveTo(8.8f, 4f, 6f, 5.8f, 4.7f, 8.5f)
        moveTo(4f, 5f); lineTo(4.5f, 8.8f); lineTo(8.3f, 8.3f)
        moveTo(4f, 13f)
        curveTo(4.5f, 17.2f, 8.1f, 20f, 12f, 20f)
        curveTo(15.2f, 20f, 18f, 18.2f, 19.3f, 15.5f)
        moveTo(20f, 19f); lineTo(19.5f, 15.2f); lineTo(15.7f, 15.7f)
    }

    val Plus: ImageVector = strokeIcon("Plus") {
        moveTo(12f, 5f); lineTo(12f, 19f)
        moveTo(5f, 12f); lineTo(19f, 12f)
    }

    val Check: ImageVector = strokeIcon("Check") {
        moveTo(5f, 12.5f); lineTo(9.5f, 17f); lineTo(19f, 7.5f)
    }

    val ChevronLeft: ImageVector = strokeIcon("ChevronLeft") {
        moveTo(15f, 6f); lineTo(9f, 12f); lineTo(15f, 18f)
    }

    val ChevronRight: ImageVector = strokeIcon("ChevronRight") {
        moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f)
    }

    val ArrowUp: ImageVector = strokeIcon("ArrowUp") {
        moveTo(12f, 19f); lineTo(12f, 5f)
        moveTo(6f, 11f); lineTo(12f, 5f); lineTo(18f, 11f)
    }

    val ArrowDown: ImageVector = strokeIcon("ArrowDown") {
        moveTo(12f, 5f); lineTo(12f, 19f)
        moveTo(6f, 13f); lineTo(12f, 19f); lineTo(18f, 13f)
    }

    val Edit: ImageVector = strokeIcon("Edit") {
        moveTo(4f, 20f); lineTo(8.5f, 19f); lineTo(19f, 8.5f); lineTo(15.5f, 5f); lineTo(5f, 15.5f); close()
    }

    val Trash: ImageVector = strokeIcon("Trash") {
        moveTo(4f, 7f); lineTo(20f, 7f)
        moveTo(9f, 7f); lineTo(9f, 4f); lineTo(15f, 4f); lineTo(15f, 7f)
        moveTo(6f, 7f); lineTo(7f, 20f); lineTo(17f, 20f); lineTo(18f, 7f)
    }

    val Swap: ImageVector = strokeIcon("Swap") {
        moveTo(17f, 4f); lineTo(20f, 7f); lineTo(17f, 10f)
        moveTo(4f, 7f); lineTo(20f, 7f)
        moveTo(7f, 20f); lineTo(4f, 17f); lineTo(7f, 14f)
        moveTo(20f, 17f); lineTo(4f, 17f)
    }

    val Note: ImageVector = strokeIcon("Note") {
        moveTo(5f, 4f); lineTo(19f, 4f); lineTo(19f, 16f); lineTo(14f, 20f); lineTo(5f, 20f); close()
        moveTo(8f, 9f); lineTo(16f, 9f)
        moveTo(8f, 13f); lineTo(13f, 13f)
    }

    val Info: ImageVector = strokeIcon("Info") {
        moveTo(12f, 3f)
        curveTo(16.97f, 3f, 21f, 7.03f, 21f, 12f)
        curveTo(21f, 16.97f, 16.97f, 21f, 12f, 21f)
        curveTo(7.03f, 21f, 3f, 16.97f, 3f, 12f)
        curveTo(3f, 7.03f, 7.03f, 3f, 12f, 3f)
        moveTo(12f, 11f); lineTo(12f, 16f)
        moveTo(12f, 8f); lineTo(12.01f, 8f)
    }

    val Plates: ImageVector = strokeIcon("Plates") {
        moveTo(12f, 3f)
        curveTo(16.97f, 3f, 21f, 7.03f, 21f, 12f)
        curveTo(21f, 16.97f, 16.97f, 21f, 12f, 21f)
        curveTo(7.03f, 21f, 3f, 16.97f, 3f, 12f)
        curveTo(3f, 7.03f, 7.03f, 3f, 12f, 3f)
        moveTo(12f, 9f)
        curveTo(13.66f, 9f, 15f, 10.34f, 15f, 12f)
        curveTo(15f, 13.66f, 13.66f, 15f, 12f, 15f)
        curveTo(10.34f, 15f, 9f, 13.66f, 9f, 12f)
        curveTo(9f, 10.34f, 10.34f, 9f, 12f, 9f)
    }

    val Search: ImageVector = strokeIcon("Search") {
        moveTo(11f, 4f)
        curveTo(14.87f, 4f, 18f, 7.13f, 18f, 11f)
        curveTo(18f, 14.87f, 14.87f, 18f, 11f, 18f)
        curveTo(7.13f, 18f, 4f, 14.87f, 4f, 11f)
        curveTo(4f, 7.13f, 7.13f, 4f, 11f, 4f)
        moveTo(16.2f, 16.2f); lineTo(20f, 20f)
    }

    val Close: ImageVector = strokeIcon("Close") {
        moveTo(6f, 6f); lineTo(18f, 18f)
        moveTo(18f, 6f); lineTo(6f, 18f)
    }

    val MoreVert: ImageVector = strokeIcon("MoreVert") {
        moveTo(12f, 5f); lineTo(12.02f, 5f)
        moveTo(12f, 12f); lineTo(12.02f, 12f)
        moveTo(12f, 19f); lineTo(12.02f, 19f)
    }

    val Copy: ImageVector = strokeIcon("Copy") {
        moveTo(9f, 9f); lineTo(19f, 9f); lineTo(19f, 20f); lineTo(9f, 20f); close()
        moveTo(15f, 9f); lineTo(15f, 4f); lineTo(5f, 4f); lineTo(5f, 15f); lineTo(9f, 15f)
    }

    val Templates: ImageVector = strokeIcon("Templates") {
        moveTo(4f, 5f); lineTo(20f, 5f)
        moveTo(4f, 10f); lineTo(14f, 10f)
        moveTo(4f, 15f); lineTo(20f, 15f)
        moveTo(4f, 20f); lineTo(14f, 20f)
    }

    val Trophy: ImageVector = strokeIcon("Trophy") {
        moveTo(7f, 4f); lineTo(17f, 4f); lineTo(16f, 11f); lineTo(12f, 14f); lineTo(8f, 11f); close()
        moveTo(12f, 14f); lineTo(12f, 19f)
        moveTo(8f, 20f); lineTo(16f, 20f)
        moveTo(7f, 6f); lineTo(4f, 6f); lineTo(5f, 10f); lineTo(7.5f, 10f)
        moveTo(17f, 6f); lineTo(20f, 6f); lineTo(19f, 10f); lineTo(16.5f, 10f)
    }

    val Expand: ImageVector = strokeIcon("Expand") {
        moveTo(15f, 4f); lineTo(20f, 4f); lineTo(20f, 9f)
        moveTo(20f, 4f); lineTo(14f, 10f)
        moveTo(9f, 20f); lineTo(4f, 20f); lineTo(4f, 15f)
        moveTo(4f, 20f); lineTo(10f, 14f)
    }

    val Upload: ImageVector = strokeIcon("Upload") {
        moveTo(12f, 15f); lineTo(12f, 4f)
        moveTo(7f, 9f); lineTo(12f, 4f); lineTo(17f, 9f)
        moveTo(4f, 17f); lineTo(4f, 20f); lineTo(20f, 20f); lineTo(20f, 17f)
    }

    val Download: ImageVector = strokeIcon("Download") {
        moveTo(12f, 4f); lineTo(12f, 15f)
        moveTo(7f, 10f); lineTo(12f, 15f); lineTo(17f, 10f)
        moveTo(4f, 17f); lineTo(4f, 20f); lineTo(20f, 20f); lineTo(20f, 17f)
    }
}
