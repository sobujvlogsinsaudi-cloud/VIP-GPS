package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lightweight bundled Material Design vector icons (24dp viewport) so the app does not
 * need to bundle the 40MB+ `material-icons-extended` dependency inside the APK.
 */
object AppIcons {

    private fun icon(name: String, autoMirror: Boolean = false, pathData: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
            autoMirror = autoMirror
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                fillAlpha = 1f,
                stroke = null,
                strokeAlpha = 1f,
                strokeLineWidth = 1f,
                strokeLineCap = StrokeCap.Butt,
                strokeLineJoin = StrokeJoin.Bevel,
                strokeLineMiter = 1f,
                pathFillType = PathFillType.NonZero,
                pathBuilder = pathData
            )
        }.build()
    }

    val Dashboard: ImageVector by lazy {
        icon("Dashboard") {
            moveTo(3f, 13f); lineTo(11f, 13f); lineTo(11f, 3f); lineTo(3f, 3f); close()
            moveTo(3f, 21f); lineTo(11f, 21f); lineTo(11f, 15f); lineTo(3f, 15f); close()
            moveTo(13f, 21f); lineTo(21f, 21f); lineTo(21f, 11f); lineTo(13f, 11f); close()
            moveTo(13f, 3f); lineTo(13f, 9f); lineTo(21f, 9f); lineTo(21f, 3f); close()
        }
    }

    val DashboardOutlined: ImageVector by lazy {
        icon("DashboardOutlined") {
            moveTo(19f, 5f); lineTo(19f, 7f); lineTo(15f, 7f); lineTo(15f, 5f); lineTo(19f, 5f)
            moveTo(9f, 5f); lineTo(9f, 11f); lineTo(5f, 11f); lineTo(5f, 5f); lineTo(9f, 5f)
            moveTo(19f, 13f); lineTo(19f, 19f); lineTo(15f, 19f); lineTo(15f, 13f); lineTo(19f, 13f)
            moveTo(9f, 17f); lineTo(9f, 19f); lineTo(5f, 19f); lineTo(5f, 17f); lineTo(9f, 17f)
            moveTo(21f, 3f); lineTo(13f, 3f); lineTo(13f, 9f); lineTo(21f, 9f); lineTo(21f, 3f); close()
            moveTo(11f, 3f); lineTo(3f, 3f); lineTo(3f, 13f); lineTo(11f, 13f); lineTo(11f, 3f); close()
            moveTo(21f, 11f); lineTo(13f, 11f); lineTo(13f, 21f); lineTo(21f, 21f); lineTo(21f, 11f); close()
            moveTo(11f, 15f); lineTo(3f, 15f); lineTo(3f, 21f); lineTo(11f, 21f); lineTo(11f, 15f); close()
        }
    }

    val Map: ImageVector by lazy {
        icon("Map") {
            moveTo(20.5f, 3f); lineTo(20.34f, 3.03f); lineTo(15f, 5.1f); lineTo(9f, 3f); lineTo(3.36f, 4.9f)
            curveTo(3.15f, 4.97f, 3f, 5.15f, 3f, 5.38f); lineTo(3f, 20.5f)
            curveTo(3f, 20.78f, 3.22f, 21f, 3.5f, 21f); lineTo(3.66f, 20.97f); lineTo(9f, 18.9f)
            lineTo(15f, 21f); lineTo(20.64f, 19.1f)
            curveTo(20.85f, 19.03f, 21f, 18.85f, 21f, 18.62f); lineTo(21f, 3.5f)
            curveTo(21f, 3.22f, 20.78f, 3f, 20.5f, 3f); close()
            moveTo(15f, 19f); lineTo(9f, 16.89f); lineTo(9f, 5f); lineTo(15f, 7.11f); lineTo(15f, 19f); close()
        }
    }

    val MapOutlined: ImageVector by lazy {
        icon("MapOutlined") {
            moveTo(20.5f, 3f); lineTo(20.34f, 3.03f); lineTo(15f, 5.1f); lineTo(9f, 3f); lineTo(3.36f, 4.9f)
            curveTo(3.15f, 4.97f, 3f, 5.15f, 3f, 5.38f); lineTo(3f, 20.5f)
            curveTo(3f, 20.78f, 3.22f, 21f, 3.5f, 21f); lineTo(3.66f, 20.97f); lineTo(9f, 18.9f)
            lineTo(15f, 21f); lineTo(20.64f, 19.1f)
            curveTo(20.85f, 19.03f, 21f, 18.85f, 21f, 18.62f); lineTo(21f, 3.5f)
            curveTo(21f, 3.22f, 20.78f, 3f, 20.5f, 3f); close()
            moveTo(10f, 5.47f); lineTo(14f, 6.87f); lineTo(14f, 18.53f); lineTo(10f, 17.13f); lineTo(10f, 5.47f); close()
            moveTo(5f, 6.46f); lineTo(8f, 5.45f); lineTo(8f, 17.15f); lineTo(5f, 18.31f); lineTo(5f, 6.46f); close()
            moveTo(19f, 17.54f); lineTo(16f, 18.55f); lineTo(16f, 6.86f); lineTo(19f, 5.7f); lineTo(19f, 17.54f); close()
        }
    }

    val DirectionsCar: ImageVector by lazy {
        icon("DirectionsCar") {
            moveTo(18.92f, 6.01f); curveTo(18.72f, 5.42f, 18.16f, 5f, 17.5f, 5f); lineTo(6.5f, 5f)
            curveTo(5.84f, 5f, 5.29f, 5.42f, 5.08f, 6.01f); lineTo(3f, 12f); lineTo(3f, 20f)
            curveTo(3f, 20.55f, 3.45f, 21f, 4f, 21f); lineTo(5f, 21f)
            curveTo(5.55f, 21f, 6f, 20.55f, 6f, 20f); lineTo(6f, 19f); lineTo(18f, 19f); lineTo(18f, 20f)
            curveTo(18f, 20.55f, 18.45f, 21f, 19f, 21f); lineTo(20f, 21f)
            curveTo(20.55f, 21f, 21f, 20.55f, 21f, 20f); lineTo(21f, 12f); lineTo(18.92f, 6.01f); close()
            moveTo(6.5f, 16f); curveTo(5.67f, 16f, 5f, 15.33f, 5f, 14.5f)
            curveTo(5f, 13.67f, 5.67f, 13f, 6.5f, 13f); curveTo(7.33f, 13f, 8f, 13.67f, 8f, 14.5f)
            curveTo(8f, 15.33f, 7.33f, 16f, 6.5f, 16f); close()
            moveTo(17.5f, 16f); curveTo(16.67f, 16f, 16f, 15.33f, 16f, 14.5f)
            curveTo(16f, 13.67f, 16.67f, 13f, 17.5f, 13f); curveTo(18.33f, 13f, 19f, 13.67f, 19f, 14.5f)
            curveTo(19f, 15.33f, 18.33f, 16f, 17.5f, 16f); close()
            moveTo(5f, 11f); lineTo(6.5f, 6.5f); lineTo(17.5f, 6.5f); lineTo(19f, 11f); lineTo(5f, 11f); close()
        }
    }

    val DirectionsCarOutlined: ImageVector by lazy {
        icon("DirectionsCarOutlined") {
            moveTo(18.92f, 6.01f); curveTo(18.72f, 5.42f, 18.16f, 5f, 17.5f, 5f); lineTo(6.5f, 5f)
            curveTo(5.84f, 5f, 5.29f, 5.42f, 5.08f, 6.01f); lineTo(3f, 12f); lineTo(3f, 20f)
            curveTo(3f, 20.55f, 3.45f, 21f, 4f, 21f); lineTo(5f, 21f)
            curveTo(5.55f, 21f, 6f, 20.55f, 6f, 20f); lineTo(6f, 19f); lineTo(18f, 19f); lineTo(18f, 20f)
            curveTo(18f, 20.55f, 18.45f, 21f, 19f, 21f); lineTo(20f, 21f)
            curveTo(20.55f, 21f, 21f, 20.55f, 21f, 20f); lineTo(21f, 12f); lineTo(18.92f, 6.01f); close()
            moveTo(6.85f, 7f); lineTo(17.14f, 7f); lineTo(18.22f, 10.11f); lineTo(5.77f, 10.11f); lineTo(6.85f, 7f); close()
            moveTo(19f, 17f); lineTo(5f, 17f); lineTo(5f, 12f); lineTo(19f, 12f); lineTo(19f, 17f); close()
            moveTo(7.5f, 16f); curveTo(8.33f, 16f, 9f, 15.33f, 9f, 14.5f)
            curveTo(9f, 13.67f, 8.33f, 13f, 7.5f, 13f); curveTo(6.67f, 13f, 6f, 13.67f, 6f, 14.5f)
            curveTo(6f, 15.33f, 6.67f, 16f, 7.5f, 16f); close()
            moveTo(16.5f, 16f); curveTo(17.33f, 16f, 18f, 15.33f, 18f, 14.5f)
            curveTo(18f, 13.67f, 17.33f, 13f, 16.5f, 13f); curveTo(15.67f, 13f, 15f, 13.67f, 15f, 14.5f)
            curveTo(15f, 15.33f, 15.67f, 16f, 16.5f, 16f); close()
        }
    }

    val NotificationsOutlined: ImageVector by lazy {
        icon("NotificationsOutlined") {
            moveTo(12f, 22f); curveTo(13.1f, 22f, 14f, 21.1f, 14f, 20f); lineTo(10f, 20f)
            curveTo(10f, 21.1f, 10.9f, 22f, 12f, 22f); close()
            moveTo(18f, 16f); lineTo(18f, 11f)
            curveTo(18f, 7.93f, 16.37f, 5.36f, 13.5f, 4.68f); lineTo(13.5f, 4f)
            curveTo(13.5f, 3.17f, 12.83f, 2.5f, 12f, 2.5f)
            curveTo(11.17f, 2.5f, 10.5f, 3.17f, 10.5f, 4f); lineTo(10.5f, 4.68f)
            curveTo(7.64f, 5.36f, 6f, 7.92f, 6f, 11f); lineTo(6f, 16f)
            lineTo(4f, 18f); lineTo(4f, 19f); lineTo(20f, 19f); lineTo(20f, 18f); lineTo(18f, 16f); close()
            moveTo(16f, 17f); lineTo(8f, 17f); lineTo(8f, 11f)
            curveTo(8f, 8.52f, 9.51f, 6.5f, 12f, 6.5f)
            curveTo(14.49f, 6.5f, 16f, 8.52f, 16f, 11f); lineTo(16f, 17f); close()
        }
    }

    val MoreHoriz: ImageVector by lazy {
        icon("MoreHoriz") {
            moveTo(6f, 10f); curveTo(4.9f, 10f, 4f, 10.9f, 4f, 12f); curveTo(4f, 13.1f, 4.9f, 14f, 6f, 14f)
            curveTo(7.1f, 14f, 8f, 13.1f, 8f, 12f); curveTo(8f, 10.9f, 7.1f, 10f, 6f, 10f); close()
            moveTo(18f, 10f); curveTo(16.9f, 10f, 16f, 10.9f, 16f, 12f); curveTo(16f, 13.1f, 16.9f, 14f, 18f, 14f)
            curveTo(19.1f, 14f, 20f, 13.1f, 20f, 12f); curveTo(20f, 10.9f, 19.1f, 10f, 18f, 10f); close()
            moveTo(12f, 10f); curveTo(10.9f, 10f, 10f, 10.9f, 10f, 12f); curveTo(10f, 13.1f, 10.9f, 14f, 12f, 14f)
            curveTo(13.1f, 14f, 14f, 13.1f, 14f, 12f); curveTo(14f, 10.9f, 13.1f, 10f, 12f, 10f); close()
        }
    }

    val LockOpen: ImageVector by lazy {
        icon("LockOpen") {
            moveTo(12f, 17f); curveTo(13.1f, 17f, 14f, 16.1f, 14f, 15f)
            curveTo(14f, 13.9f, 13.1f, 13f, 12f, 13f); curveTo(10.9f, 13f, 10f, 13.9f, 10f, 15f)
            curveTo(10f, 16.1f, 10.9f, 17f, 12f, 17f); close()
            moveTo(18f, 8f); lineTo(17f, 8f); lineTo(17f, 6f)
            curveTo(17f, 3.24f, 14.76f, 1f, 12f, 1f); curveTo(9.24f, 1f, 7f, 3.24f, 7f, 6f)
            lineTo(8.9f, 6f); curveTo(8.9f, 4.29f, 10.29f, 2.9f, 12f, 2.9f)
            curveTo(13.71f, 2.9f, 15.1f, 4.29f, 15.1f, 6f); lineTo(15.1f, 8f); lineTo(6f, 8f)
            curveTo(4.9f, 8f, 4f, 8.9f, 4f, 10f); lineTo(4f, 20f)
            curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f); lineTo(18f, 22f)
            curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f); lineTo(20f, 10f)
            curveTo(20f, 8.9f, 19.1f, 8f, 18f, 8f); close()
            moveTo(18f, 20f); lineTo(6f, 20f); lineTo(6f, 10f); lineTo(18f, 10f); lineTo(18f, 20f); close()
        }
    }

    val Speed: ImageVector by lazy {
        icon("Speed") {
            moveTo(20.38f, 8.57f); lineTo(18.74f, 12.15f)
            curveTo(19.05f, 13.75f, 18.69f, 15.49f, 17.66f, 16.86f)
            lineTo(19.22f, 18.42f)
            curveTo(21.48f, 15.72f, 21.89f, 11.83f, 20.38f, 8.57f); close()
            moveTo(15.93f, 10.38f); lineTo(10.58f, 14.33f)
            curveTo(10.03f, 14.74f, 10.03f, 15.56f, 10.58f, 15.97f)
            curveTo(11.12f, 16.38f, 11.9f, 16.38f, 12.44f, 15.97f)
            lineTo(16.64f, 11.09f)
            curveTo(16.95f, 10.74f, 16.38f, 10.04f, 15.93f, 10.38f); close()
            moveTo(12f, 4f); curveTo(6.48f, 4f, 2f, 8.48f, 2f, 14f)
            curveTo(2f, 16.72f, 3.09f, 19.19f, 4.86f, 21f); lineTo(6.27f, 19.59f)
            curveTo(4.87f, 18.17f, 4f, 16.19f, 4f, 14f)
            curveTo(4f, 9.59f, 7.59f, 6f, 12f, 6f)
            curveTo(13.97f, 6f, 15.77f, 6.72f, 17.16f, 7.91f); lineTo(18.58f, 6.49f)
            curveTo(16.81f, 4.94f, 14.51f, 4f, 12f, 4f); close()
        }
    }

    val PauseCircle: ImageVector by lazy {
        icon("PauseCircle") {
            moveTo(12f, 2f); curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            curveTo(2f, 17.52f, 6.48f, 22f, 12f, 22f); curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
            curveTo(22f, 6.48f, 17.52f, 2f, 12f, 2f); close()
            moveTo(11f, 16f); lineTo(9f, 16f); lineTo(9f, 8f); lineTo(11f, 8f); lineTo(11f, 16f); close()
            moveTo(15f, 16f); lineTo(13f, 16f); lineTo(13f, 8f); lineTo(15f, 8f); lineTo(15f, 16f); close()
        }
    }

    val StopCircle: ImageVector by lazy {
        icon("StopCircle") {
            moveTo(12f, 2f); curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            curveTo(2f, 17.52f, 6.48f, 22f, 12f, 22f); curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
            curveTo(22f, 6.48f, 17.52f, 2f, 12f, 2f); close()
            moveTo(16f, 16f); lineTo(8f, 16f); lineTo(8f, 8f); lineTo(16f, 8f); lineTo(16f, 16f); close()
        }
    }

    val Pause: ImageVector by lazy {
        icon("Pause") {
            moveTo(6f, 19f); lineTo(10f, 19f); lineTo(10f, 5f); lineTo(6f, 5f); lineTo(6f, 19f); close()
            moveTo(14f, 5f); lineTo(14f, 19f); lineTo(18f, 19f); lineTo(18f, 5f); lineTo(14f, 5f); close()
        }
    }

    val Remove: ImageVector by lazy {
        icon("Remove") {
            moveTo(19f, 13f); lineTo(5f, 13f); lineTo(5f, 11f); lineTo(19f, 11f); lineTo(19f, 13f); close()
        }
    }

    val Layers: ImageVector by lazy {
        icon("Layers") {
            moveTo(11.99f, 18.54f); lineTo(4.62f, 12.81f); lineTo(3f, 14.07f)
            lineTo(12f, 21.07f); lineTo(21f, 14.07f); lineTo(19.37f, 12.8f); lineTo(11.99f, 18.54f); close()
            moveTo(12f, 16f); lineTo(19.36f, 10.27f); lineTo(21f, 9f); lineTo(12f, 2f)
            lineTo(3f, 9f); lineTo(4.63f, 10.27f); lineTo(12f, 16f); close()
        }
    }

    val CenterFocusStrong: ImageVector by lazy {
        icon("CenterFocusStrong") {
            moveTo(12f, 8f); curveTo(9.79f, 8f, 8f, 9.79f, 8f, 12f)
            curveTo(8f, 14.21f, 9.79f, 16f, 12f, 16f); curveTo(14.21f, 16f, 16f, 14.21f, 16f, 12f)
            curveTo(16f, 9.79f, 14.21f, 8f, 12f, 8f); close()
            moveTo(5f, 15f); lineTo(3f, 15f); lineTo(3f, 19f)
            curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f); lineTo(9f, 21f); lineTo(9f, 19f); lineTo(5f, 19f); lineTo(5f, 15f); close()
            moveTo(5f, 5f); lineTo(9f, 5f); lineTo(9f, 3f); lineTo(5f, 3f)
            curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f); lineTo(3f, 9f); lineTo(5f, 9f); lineTo(5f, 5f); close()
            moveTo(19f, 3f); lineTo(15f, 3f); lineTo(15f, 5f); lineTo(19f, 5f); lineTo(19f, 9f)
            lineTo(21f, 9f); lineTo(21f, 5f); curveTo(21f, 3.9f, 20.1f, 3f, 19f, 3f); close()
            moveTo(19f, 19f); lineTo(15f, 19f); lineTo(15f, 21f); lineTo(19f, 21f)
            curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f); lineTo(21f, 15f); lineTo(19f, 15f); lineTo(19f, 19f); close()
        }
    }

    val MyLocation: ImageVector by lazy {
        icon("MyLocation") {
            moveTo(12f, 8f); curveTo(9.79f, 8f, 8f, 9.79f, 8f, 12f)
            curveTo(8f, 14.21f, 9.79f, 16f, 12f, 16f); curveTo(14.21f, 16f, 16f, 14.21f, 16f, 12f)
            curveTo(16f, 9.79f, 14.21f, 8f, 12f, 8f); close()
            moveTo(20.94f, 11f); curveTo(20.48f, 6.83f, 17.17f, 3.52f, 13f, 3.06f)
            lineTo(13f, 1f); lineTo(11f, 1f); lineTo(11f, 3.06f)
            curveTo(6.83f, 3.52f, 3.52f, 6.83f, 3.06f, 11f); lineTo(1f, 11f); lineTo(1f, 13f); lineTo(3.06f, 13f)
            curveTo(3.52f, 17.17f, 6.83f, 20.48f, 11f, 20.94f); lineTo(11f, 23f); lineTo(13f, 23f); lineTo(13f, 20.94f)
            curveTo(17.17f, 20.48f, 20.48f, 17.17f, 20.94f, 13f); lineTo(23f, 13f); lineTo(23f, 11f); lineTo(20.94f, 11f); close()
            moveTo(12f, 19f); curveTo(8.13f, 19f, 5f, 15.87f, 5f, 12f)
            curveTo(5f, 8.13f, 8.13f, 5f, 12f, 5f); curveTo(15.87f, 5f, 19f, 8.13f, 19f, 12f)
            curveTo(19f, 15.87f, 15.87f, 19f, 12f, 19f); close()
        }
    }

    val GpsFixed: ImageVector by lazy { MyLocation }

    val GpsOff: ImageVector by lazy {
        icon("GpsOff") {
            moveTo(20.94f, 11f); curveTo(20.48f, 6.83f, 17.17f, 3.52f, 13f, 3.06f)
            lineTo(13f, 1f); lineTo(11f, 1f); lineTo(11f, 3.06f)
            curveTo(9.84f, 3.19f, 8.75f, 3.55f, 7.77f, 4.1f); lineTo(9.26f, 5.59f)
            curveTo(10.1f, 5.21f, 11.02f, 5f, 12f, 5f); curveTo(15.87f, 5f, 19f, 8.13f, 19f, 12f)
            curveTo(19f, 12.98f, 18.79f, 13.9f, 18.41f, 14.74f); lineTo(19.9f, 16.23f)
            curveTo(20.45f, 15.25f, 20.81f, 14.16f, 20.94f, 13f); lineTo(23f, 13f); lineTo(23f, 11f); lineTo(20.94f, 11f); close()
            moveTo(3f, 4.27f); lineTo(5.04f, 6.31f)
            curveTo(3.96f, 7.62f, 3.23f, 9.23f, 3.06f, 11f); lineTo(1f, 11f); lineTo(1f, 13f); lineTo(3.06f, 13f)
            curveTo(3.52f, 17.17f, 6.83f, 20.48f, 11f, 20.94f); lineTo(11f, 23f); lineTo(13f, 23f); lineTo(13f, 20.94f)
            curveTo(14.77f, 20.77f, 16.38f, 20.04f, 17.69f, 18.96f); lineTo(19.73f, 21f); lineTo(21f, 19.73f)
            lineTo(4.27f, 3f); lineTo(3f, 4.27f); close()
        }
    }

    val Explore: ImageVector by lazy {
        icon("Explore") {
            moveTo(12f, 10.9f); curveTo(11.39f, 10.9f, 10.9f, 11.39f, 10.9f, 12f)
            curveTo(10.9f, 12.61f, 11.39f, 13.1f, 12f, 13.1f); curveTo(12.61f, 13.1f, 13.1f, 12.61f, 13.1f, 12f)
            curveTo(13.1f, 11.39f, 12.61f, 10.9f, 12f, 10.9f); close()
            moveTo(12f, 2f); curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            curveTo(2f, 17.52f, 6.48f, 22f, 12f, 22f); curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
            curveTo(22f, 6.48f, 17.52f, 2f, 12f, 2f); close()
            moveTo(14.19f, 14.19f); lineTo(6f, 18f); lineTo(9.81f, 9.81f); lineTo(18f, 6f); lineTo(14.19f, 14.19f); close()
        }
    }

    val History: ImageVector by lazy {
        icon("History") {
            moveTo(13f, 3f); curveTo(8.03f, 3f, 4f, 7.03f, 4f, 12f); lineTo(1f, 12f)
            lineTo(4.89f, 15.89f); lineTo(4.96f, 16.03f); lineTo(9f, 12f); lineTo(6f, 12f)
            curveTo(6f, 8.13f, 9.13f, 5f, 13f, 5f); curveTo(16.87f, 5f, 20f, 8.13f, 20f, 12f)
            curveTo(20f, 15.87f, 16.87f, 19f, 13f, 19f); curveTo(11.07f, 19f, 9.32f, 18.21f, 8.06f, 16.94f)
            lineTo(6.64f, 18.36f); curveTo(8.27f, 19.99f, 10.51f, 21f, 13f, 21f)
            curveTo(17.97f, 21f, 22f, 16.97f, 22f, 12f); curveTo(22f, 7.03f, 17.97f, 3f, 13f, 3f); close()
            moveTo(12f, 8f); lineTo(12f, 13f); lineTo(16.28f, 15.54f); lineTo(17f, 14.33f)
            lineTo(13.5f, 12.25f); lineTo(13.5f, 8f); lineTo(12f, 8f); close()
        }
    }

    val Public: ImageVector by lazy {
        icon("Public") {
            moveTo(12f, 2f); curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            curveTo(2f, 17.52f, 6.48f, 22f, 12f, 22f); curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
            curveTo(22f, 6.48f, 17.52f, 2f, 12f, 2f); close()
            moveTo(11f, 19.93f); curveTo(7.05f, 19.44f, 4f, 16.08f, 4f, 12f)
            curveTo(4f, 11.38f, 4.08f, 10.79f, 4.21f, 10.21f); lineTo(9f, 15f); lineTo(9f, 16f)
            curveTo(9f, 17.1f, 9.9f, 18f, 11f, 18f); lineTo(11f, 19.93f); close()
            moveTo(17.9f, 17.39f); curveTo(17.64f, 16.58f, 16.9f, 16f, 16f, 16f)
            lineTo(15f, 16f); lineTo(15f, 13f); curveTo(15f, 12.45f, 14.55f, 12f, 14f, 12f)
            lineTo(8f, 12f); lineTo(8f, 10f); lineTo(10f, 10f)
            curveTo(10.55f, 10f, 11f, 9.55f, 11f, 9f); lineTo(11f, 7f); lineTo(13f, 7f)
            curveTo(14.1f, 7f, 15f, 6.1f, 15f, 5f); lineTo(15f, 4.59f)
            curveTo(17.93f, 5.78f, 20f, 8.65f, 20f, 12f)
            curveTo(20f, 14.08f, 19.2f, 15.97f, 17.9f, 17.39f); close()
        }
    }

    val Language: ImageVector by lazy { Public }

    val RecordVoiceOver: ImageVector by lazy {
        icon("RecordVoiceOver") {
            moveTo(9f, 13f); curveTo(11.21f, 13f, 13f, 11.21f, 13f, 9f)
            curveTo(13f, 6.79f, 11.21f, 5f, 9f, 5f); curveTo(6.79f, 5f, 5f, 6.79f, 5f, 9f)
            curveTo(5f, 11.21f, 6.79f, 13f, 9f, 13f); close()
            moveTo(9f, 15f); curveTo(6.33f, 15f, 1f, 16.34f, 1f, 19f)
            lineTo(1f, 21f); lineTo(17f, 21f); lineTo(17f, 19f)
            curveTo(17f, 16.34f, 11.67f, 15f, 9f, 15f); close()
            moveTo(16.76f, 5.36f); lineTo(15.08f, 7.05f)
            curveTo(15.92f, 8.21f, 15.92f, 9.79f, 15.08f, 10.95f); lineTo(16.76f, 12.64f)
            curveTo(18.78f, 10.56f, 18.78f, 7.44f, 16.76f, 5.36f); close()
            moveTo(20.07f, 2f); lineTo(18.44f, 3.63f)
            curveTo(21.17f, 6.73f, 21.17f, 11.27f, 18.44f, 14.37f); lineTo(20.07f, 16f)
            curveTo(23.97f, 12.1f, 23.97f, 5.9f, 20.07f, 2f); close()
        }
    }

    val VolumeOff: ImageVector by lazy {
        icon("VolumeOff") {
            moveTo(16.5f, 12f); curveTo(16.5f, 10.23f, 15.48f, 8.71f, 14f, 7.97f)
            lineTo(14f, 10.18f); lineTo(16.45f, 12.63f); curveTo(16.48f, 12.43f, 16.5f, 12.22f, 16.5f, 12f); close()
            moveTo(19f, 12f); curveTo(19f, 12.94f, 18.8f, 13.82f, 18.46f, 14.64f)
            lineTo(19.97f, 16.15f); curveTo(20.63f, 14.91f, 21f, 13.5f, 21f, 12f)
            curveTo(21f, 7.72f, 18.01f, 4.14f, 14f, 3.23f); lineTo(14f, 5.29f)
            curveTo(16.89f, 6.15f, 19f, 8.83f, 19f, 12f); close()
            moveTo(4.27f, 3f); lineTo(3f, 4.27f); lineTo(7.73f, 9f); lineTo(3f, 9f); lineTo(3f, 15f)
            lineTo(7f, 15f); lineTo(12f, 20f); lineTo(12f, 13.27f); lineTo(16.25f, 17.52f)
            curveTo(15.58f, 18.04f, 14.83f, 18.45f, 14f, 18.7f); lineTo(14f, 20.76f)
            curveTo(15.38f, 20.45f, 16.63f, 19.81f, 17.69f, 18.95f); lineTo(19.73f, 21f); lineTo(21f, 19.73f)
            lineTo(12f, 10.73f); lineTo(4.27f, 3f); close()
            moveTo(12f, 4f); lineTo(9.91f, 6.09f); lineTo(12f, 8.18f); lineTo(12f, 4f); close()
        }
    }

    val Login: ImageVector by lazy {
        icon("Login", autoMirror = true) {
            moveTo(11f, 7f); lineTo(9.6f, 8.4f); lineTo(12.2f, 11f); lineTo(2f, 11f)
            lineTo(2f, 13f); lineTo(12.2f, 13f); lineTo(9.6f, 15.6f); lineTo(11f, 17f); lineTo(16f, 12f); lineTo(11f, 7f); close()
            moveTo(20f, 19f); lineTo(12f, 19f); lineTo(12f, 21f); lineTo(20f, 21f)
            curveTo(21.1f, 21f, 22f, 20.1f, 22f, 19f); lineTo(22f, 5f)
            curveTo(22f, 3.9f, 21.1f, 3f, 20f, 3f); lineTo(12f, 3f); lineTo(12f, 5f); lineTo(20f, 5f); lineTo(20f, 19f); close()
        }
    }

    val Logout: ImageVector by lazy {
        icon("Logout", autoMirror = true) {
            moveTo(17f, 7f); lineTo(15.59f, 8.41f); lineTo(18.17f, 11f); lineTo(8f, 11f)
            lineTo(8f, 13f); lineTo(18.17f, 13f); lineTo(15.59f, 15.58f); lineTo(17f, 17f); lineTo(22f, 12f); lineTo(17f, 7f); close()
            moveTo(4f, 5f); lineTo(12f, 5f); lineTo(12f, 3f); lineTo(4f, 3f)
            curveTo(2.9f, 3f, 2f, 3.9f, 2f, 5f); lineTo(2f, 19f)
            curveTo(2f, 20.1f, 2.9f, 21f, 4f, 21f); lineTo(12f, 21f); lineTo(12f, 19f); lineTo(4f, 19f); lineTo(4f, 5f); close()
        }
    }

    val OpenInNew: ImageVector by lazy {
        icon("OpenInNew", autoMirror = true) {
            moveTo(19f, 19f); lineTo(5f, 19f); lineTo(5f, 5f); lineTo(12f, 5f); lineTo(12f, 3f); lineTo(5f, 3f)
            curveTo(3.89f, 3f, 3f, 3.9f, 3f, 5f); lineTo(3f, 19f)
            curveTo(3f, 20.1f, 3.89f, 21f, 5f, 21f); lineTo(19f, 21f)
            curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f); lineTo(21f, 12f); lineTo(19f, 12f); lineTo(19f, 19f); close()
            moveTo(14f, 3f); lineTo(14f, 5f); lineTo(17.59f, 5f); lineTo(7.76f, 14.83f)
            lineTo(9.17f, 16.24f); lineTo(19f, 6.41f); lineTo(19f, 10f); lineTo(21f, 10f); lineTo(21f, 3f); lineTo(14f, 3f); close()
        }
    }

    val ShowChart: ImageVector by lazy {
        icon("ShowChart", autoMirror = true) {
            moveTo(3.5f, 18.49f); lineTo(9.5f, 12.48f); lineTo(13.5f, 16.48f)
            lineTo(22f, 6.92f); lineTo(20.59f, 5.51f); lineTo(13.5f, 13.48f)
            lineTo(9.5f, 9.48f); lineTo(2f, 16.99f); close()
        }
    }

    val Bolt: ImageVector by lazy {
        icon("Bolt") {
            moveTo(11f, 21f); lineTo(10f, 21f); lineTo(11f, 14f); lineTo(7.5f, 14f)
            curveTo(6.9f, 14f, 6.9f, 13.7f, 7.1f, 13.3f); lineTo(13f, 3f); lineTo(14f, 3f)
            lineTo(13f, 10f); lineTo(16.5f, 10f); curveTo(17.1f, 10f, 17.1f, 10.3f, 16.9f, 10.7f); lineTo(11f, 21f); close()
        }
    }

    val Dns: ImageVector by lazy {
        icon("Dns") {
            moveTo(20f, 13f); lineTo(4f, 13f); curveTo(3.45f, 13f, 3f, 13.45f, 3f, 14f)
            lineTo(3f, 20f); curveTo(3f, 20.55f, 3.45f, 21f, 4f, 21f); lineTo(20f, 21f)
            curveTo(20.55f, 21f, 21f, 20.55f, 21f, 20f); lineTo(21f, 14f)
            curveTo(21f, 13.45f, 20.55f, 13f, 20f, 13f); close()
            moveTo(7f, 19f); curveTo(5.9f, 19f, 5f, 18.1f, 5f, 17f)
            curveTo(5f, 15.9f, 5.9f, 15f, 7f, 15f); curveTo(8.1f, 15f, 9f, 15.9f, 9f, 17f)
            curveTo(9f, 18.1f, 8.1f, 19f, 7f, 19f); close()
            moveTo(20f, 3f); lineTo(4f, 3f); curveTo(3.45f, 3f, 3f, 3.45f, 3f, 4f)
            lineTo(3f, 10f); curveTo(3f, 10.55f, 3.45f, 11f, 4f, 11f); lineTo(20f, 11f)
            curveTo(20.55f, 11f, 21f, 10.55f, 21f, 10f); lineTo(21f, 4f)
            curveTo(21f, 3.45f, 20.55f, 3f, 20f, 3f); close()
            moveTo(7f, 9f); curveTo(5.9f, 9f, 5f, 8.1f, 5f, 7f)
            curveTo(5f, 5.9f, 5.9f, 5f, 7f, 5f); curveTo(8.1f, 5f, 9f, 5.9f, 9f, 7f)
            curveTo(9f, 8.1f, 8.1f, 9f, 7f, 9f); close()
        }
    }

    val Visibility: ImageVector by lazy {
        icon("Visibility") {
            moveTo(12f, 4.5f); curveTo(7f, 4.5f, 2.73f, 7.61f, 1f, 12f)
            curveTo(2.73f, 16.39f, 7f, 19.5f, 12f, 19.5f); curveTo(17f, 19.5f, 21.27f, 16.39f, 23f, 12f)
            curveTo(21.27f, 7.61f, 17f, 4.5f, 12f, 4.5f); close()
            moveTo(12f, 17f); curveTo(9.24f, 17f, 7f, 14.76f, 7f, 12f)
            curveTo(7f, 9.24f, 9.24f, 7f, 12f, 7f); curveTo(14.76f, 7f, 17f, 9.24f, 17f, 12f)
            curveTo(17f, 14.76f, 14.76f, 17f, 12f, 17f); close()
            moveTo(12f, 9f); curveTo(10.34f, 9f, 9f, 10.34f, 9f, 12f)
            curveTo(9f, 13.66f, 10.34f, 15f, 12f, 15f); curveTo(13.66f, 15f, 15f, 13.66f, 15f, 12f)
            curveTo(15f, 10.34f, 13.66f, 9f, 12f, 9f); close()
        }
    }

    val VisibilityOff: ImageVector by lazy {
        icon("VisibilityOff") {
            moveTo(12f, 7f); curveTo(14.76f, 7f, 17f, 9.24f, 17f, 12f)
            curveTo(17f, 12.65f, 16.87f, 13.26f, 16.64f, 13.83f); lineTo(19.56f, 16.75f)
            curveTo(21.07f, 15.49f, 22.26f, 13.86f, 23f, 12f)
            curveTo(21.27f, 7.61f, 17f, 4.5f, 12f, 4.5f); curveTo(10.6f, 4.5f, 9.26f, 4.75f, 8.02f, 5.2f)
            lineTo(10.17f, 7.35f); curveTo(10.74f, 7.13f, 11.35f, 7f, 12f, 7f); close()
            moveTo(2f, 4.27f); lineTo(4.28f, 6.55f); lineTo(4.74f, 7.01f)
            curveTo(3.08f, 8.3f, 1.78f, 10.02f, 1f, 12f)
            curveTo(2.73f, 16.39f, 7f, 19.5f, 12f, 19.5f); curveTo(13.55f, 19.5f, 15.03f, 19.2f, 16.38f, 18.66f)
            lineTo(16.8f, 19.08f); lineTo(19.73f, 22f); lineTo(21f, 20.73f)
            lineTo(3.27f, 3f); lineTo(2f, 4.27f); close()
        }
    }

    val AltRoute: ImageVector by lazy {
        icon("AltRoute") {
            moveTo(9.78f, 11.16f); lineTo(8.36f, 9.74f); lineTo(9.78f, 8.32f); lineTo(11.19f, 9.74f); lineTo(9.78f, 11.16f); close()
            moveTo(15f, 6f); lineTo(15f, 9.17f); lineTo(12.2f, 11.97f); lineTo(13.61f, 13.38f)
            lineTo(17f, 10f); lineTo(17f, 6f); lineTo(19f, 6f); lineTo(16f, 2f); lineTo(13f, 6f); lineTo(15f, 6f); close()
            moveTo(7f, 6f); lineTo(9f, 6f); lineTo(6f, 2f); lineTo(3f, 6f); lineTo(5f, 6f)
            lineTo(5f, 10.59f); lineTo(11f, 16.59f); lineTo(11f, 21f); lineTo(13f, 21f)
            lineTo(13f, 15.76f); lineTo(7f, 9.76f); lineTo(7f, 6f); close()
        }
    }

    val BarChart: ImageVector by lazy {
        icon("BarChart") {
            moveTo(4f, 9f); lineTo(8f, 9f); lineTo(8f, 20f); lineTo(4f, 20f); close()
            moveTo(16f, 13f); lineTo(20f, 13f); lineTo(20f, 20f); lineTo(16f, 20f); close()
            moveTo(10f, 4f); lineTo(14f, 4f); lineTo(14f, 20f); lineTo(10f, 20f); close()
        }
    }

    val CheckCircleOutline: ImageVector by lazy {
        icon("CheckCircleOutline") {
            moveTo(16.59f, 7.58f); lineTo(10f, 14.17f); lineTo(7.41f, 11.59f); lineTo(6f, 13f)
            lineTo(10f, 17f); lineTo(18f, 9f); lineTo(16.59f, 7.58f); close()
            moveTo(12f, 2f); curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            curveTo(2f, 17.52f, 6.48f, 22f, 12f, 22f); curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
            curveTo(22f, 6.48f, 17.52f, 2f, 12f, 2f); close()
            moveTo(12f, 20f); curveTo(7.58f, 20f, 4f, 16.42f, 4f, 12f)
            curveTo(4f, 7.58f, 7.58f, 4f, 12f, 4f); curveTo(16.42f, 4f, 20f, 7.58f, 20f, 12f)
            curveTo(20f, 16.42f, 16.42f, 20f, 12f, 20f); close()
        }
    }

    val GridView: ImageVector by lazy {
        icon("GridView") {
            moveTo(3f, 3f); lineTo(11f, 3f); lineTo(11f, 11f); lineTo(3f, 11f); close()
            moveTo(3f, 13f); lineTo(11f, 13f); lineTo(11f, 21f); lineTo(3f, 21f); close()
            moveTo(13f, 3f); lineTo(21f, 3f); lineTo(21f, 11f); lineTo(13f, 11f); close()
            moveTo(13f, 13f); lineTo(21f, 13f); lineTo(21f, 21f); lineTo(13f, 21f); close()
        }
    }

    val HourglassEmpty: ImageVector by lazy {
        icon("HourglassEmpty") {
            moveTo(6f, 2f); lineTo(6f, 8f); lineTo(6.01f, 8f); lineTo(6f, 8.01f)
            lineTo(10f, 12f); lineTo(6f, 16f); lineTo(6.01f, 16.01f); lineTo(6f, 16.01f)
            lineTo(6f, 22f); lineTo(18f, 22f); lineTo(18f, 16.01f); lineTo(17.99f, 16.01f)
            lineTo(18f, 16f); lineTo(14f, 12f); lineTo(18f, 8.01f); lineTo(17.99f, 8f)
            lineTo(18f, 8f); lineTo(18f, 2f); lineTo(6f, 2f); close()
            moveTo(16f, 16.5f); lineTo(16f, 20f); lineTo(8f, 20f); lineTo(8f, 16.5f)
            lineTo(12f, 12.5f); lineTo(16f, 16.5f); close()
            moveTo(12f, 11.5f); lineTo(8f, 7.5f); lineTo(8f, 4f); lineTo(16f, 4f)
            lineTo(16f, 7.5f); lineTo(12f, 11.5f); close()
        }
    }

    val Shield: ImageVector by lazy {
        icon("Shield") {
            moveTo(12f, 1f); lineTo(3f, 5f); lineTo(3f, 11f)
            curveTo(3f, 16.55f, 6.84f, 21.74f, 12f, 23f)
            curveTo(17.16f, 21.74f, 21f, 16.55f, 21f, 11f)
            lineTo(21f, 5f); lineTo(12f, 1f); close()
        }
    }

    val WarningAmber: ImageVector by lazy {
        icon("WarningAmber") {
            moveTo(12f, 5.99f); lineTo(19.53f, 19f); lineTo(4.47f, 19f); lineTo(12f, 5.99f)
            moveTo(12f, 2f); lineTo(1f, 21f); lineTo(23f, 21f); lineTo(12f, 2f); close()
            moveTo(13f, 16f); lineTo(11f, 16f); lineTo(11f, 18f); lineTo(13f, 18f); lineTo(13f, 16f); close()
            moveTo(13f, 10f); lineTo(11f, 10f); lineTo(11f, 14f); lineTo(13f, 14f); lineTo(13f, 10f); close()
        }
    }

    val AccountBalanceWallet: ImageVector by lazy {
        icon("AccountBalanceWallet") {
            moveTo(21f, 18f); lineTo(21f, 19f); curveTo(21f, 20.1f, 20.1f, 21f, 19f, 21f)
            lineTo(5f, 21f); curveTo(3.89f, 21f, 3f, 20.1f, 3f, 19f); lineTo(3f, 5f)
            curveTo(3f, 3.9f, 3.89f, 3f, 5f, 3f); lineTo(19f, 3f)
            curveTo(20.1f, 3f, 21f, 3.9f, 21f, 5f); lineTo(21f, 6f); lineTo(12f, 6f)
            curveTo(10.89f, 6f, 10f, 6.9f, 10f, 8f); lineTo(10f, 16f)
            curveTo(10f, 17.1f, 10.89f, 18f, 12f, 18f); lineTo(21f, 18f); close()
            moveTo(12f, 16f); lineTo(22f, 16f); lineTo(22f, 8f); lineTo(12f, 8f); lineTo(12f, 16f); close()
            moveTo(16f, 13.5f); curveTo(15.17f, 13.5f, 14.5f, 12.83f, 14.5f, 12f)
            curveTo(14.5f, 11.17f, 15.17f, 10.5f, 16f, 10.5f)
            curveTo(16.83f, 10.5f, 17.5f, 11.17f, 17.5f, 12f)
            curveTo(17.5f, 12.83f, 16.83f, 13.5f, 16f, 13.5f); close()
        }
    }

    val AddRoad: ImageVector by lazy {
        icon("AddRoad") {
            moveTo(20f, 18f); lineTo(20f, 15f); lineTo(18f, 15f); lineTo(18f, 18f)
            lineTo(15f, 18f); lineTo(15f, 20f); lineTo(18f, 20f); lineTo(18f, 23f)
            lineTo(20f, 23f); lineTo(20f, 20f); lineTo(23f, 20f); lineTo(23f, 18f); lineTo(20f, 18f); close()
            moveTo(18f, 4f); lineTo(20f, 4f); lineTo(20f, 13f); lineTo(18f, 13f); close()
            moveTo(4f, 4f); lineTo(6f, 4f); lineTo(6f, 20f); lineTo(4f, 20f); close()
            moveTo(11f, 4f); lineTo(13f, 4f); lineTo(13f, 8f); lineTo(11f, 8f); close()
            moveTo(11f, 10f); lineTo(13f, 10f); lineTo(13f, 14f); lineTo(11f, 14f); close()
            moveTo(11f, 16f); lineTo(13f, 16f); lineTo(13f, 20f); lineTo(11f, 20f); close()
        }
    }

    val CalendarMonth: ImageVector by lazy {
        icon("CalendarMonth") {
            moveTo(19f, 4f); lineTo(18f, 4f); lineTo(18f, 2f); lineTo(16f, 2f); lineTo(16f, 4f)
            lineTo(8f, 4f); lineTo(8f, 2f); lineTo(6f, 2f); lineTo(6f, 4f); lineTo(5f, 4f)
            curveTo(3.89f, 4f, 3.01f, 4.9f, 3.01f, 6f); lineTo(3f, 20f)
            curveTo(3f, 21.1f, 3.89f, 22f, 5f, 22f); lineTo(19f, 22f)
            curveTo(20.1f, 22f, 21f, 21.1f, 21f, 20f); lineTo(21f, 6f)
            curveTo(21f, 4.9f, 20.1f, 4f, 19f, 4f); close()
            moveTo(19f, 20f); lineTo(5f, 20f); lineTo(5f, 10f); lineTo(19f, 10f); lineTo(19f, 20f); close()
            moveTo(9f, 14f); lineTo(7f, 14f); lineTo(7f, 12f); lineTo(9f, 12f); lineTo(9f, 14f); close()
            moveTo(13f, 14f); lineTo(11f, 14f); lineTo(11f, 12f); lineTo(13f, 12f); lineTo(13f, 14f); close()
            moveTo(17f, 14f); lineTo(15f, 14f); lineTo(15f, 12f); lineTo(17f, 12f); lineTo(17f, 14f); close()
        }
    }

    val Key: ImageVector by lazy {
        icon("Key") {
            moveTo(12.65f, 10f); curveTo(11.83f, 7.67f, 9.61f, 6f, 7f, 6f)
            curveTo(3.69f, 6f, 1f, 8.69f, 1f, 12f); curveTo(1f, 15.31f, 3.69f, 18f, 7f, 18f)
            curveTo(9.61f, 18f, 11.83f, 16.33f, 12.65f, 14f); lineTo(17f, 14f); lineTo(17f, 18f)
            lineTo(21f, 18f); lineTo(21f, 14f); lineTo(23f, 14f); lineTo(23f, 10f); lineTo(12.65f, 10f); close()
            moveTo(7f, 14f); curveTo(5.9f, 14f, 5f, 13.1f, 5f, 12f)
            curveTo(5f, 10.9f, 5.9f, 10f, 7f, 10f); curveTo(8.1f, 10f, 9f, 10.9f, 9f, 12f)
            curveTo(9f, 13.1f, 8.1f, 14f, 7f, 14f); close()
        }
    }

    val NotificationsNone: ImageVector by lazy { NotificationsOutlined }

    val PowerSettingsNew: ImageVector by lazy {
        icon("PowerSettingsNew") {
            moveTo(13f, 3f); lineTo(11f, 3f); lineTo(11f, 13f); lineTo(13f, 13f); lineTo(13f, 3f); close()
            moveTo(17.83f, 5.17f); lineTo(16.41f, 6.59f)
            curveTo(17.99f, 7.86f, 19f, 9.81f, 19f, 12f)
            curveTo(19f, 15.87f, 15.87f, 19f, 12f, 19f); curveTo(8.13f, 19f, 5f, 15.87f, 5f, 12f)
            curveTo(5f, 9.81f, 6.01f, 7.86f, 7.58f, 6.58f); lineTo(6.17f, 5.17f)
            curveTo(4.23f, 6.82f, 3f, 9.26f, 3f, 12f)
            curveTo(3f, 16.97f, 7.03f, 21f, 12f, 21f); curveTo(16.97f, 21f, 21f, 16.97f, 21f, 12f)
            curveTo(21f, 9.26f, 19.77f, 6.82f, 17.83f, 5.17f); close()
        }
    }

    val PowerOff: ImageVector by lazy { PowerSettingsNew }

    val BookmarkAdd: ImageVector by lazy {
        icon("BookmarkAdd") {
            moveTo(21f, 7f); lineTo(19f, 7f); lineTo(19f, 9f); lineTo(17f, 9f)
            lineTo(17f, 7f); lineTo(15f, 7f); lineTo(15f, 5f); lineTo(17f, 5f)
            lineTo(17f, 3f); lineTo(19f, 3f); lineTo(19f, 5f); lineTo(21f, 5f); lineTo(21f, 7f); close()
            moveTo(19f, 21f); lineTo(12f, 18f); lineTo(5f, 21f); lineTo(5f, 5f)
            curveTo(5f, 3.9f, 5.9f, 3f, 7f, 3f); lineTo(13f, 3f)
            curveTo(13f, 4.9f, 13.7f, 6.6f, 15f, 7.9f); lineTo(15f, 19f)
            lineTo(19f, 19f); lineTo(19f, 21f); close()
        }
    }

    val CloudDone: ImageVector by lazy {
        icon("CloudDone") {
            moveTo(19.35f, 10.04f); curveTo(18.67f, 6.59f, 15.64f, 4f, 12f, 4f)
            curveTo(9.11f, 4f, 6.6f, 5.64f, 5.35f, 8.04f)
            curveTo(2.34f, 8.36f, 0f, 10.91f, 0f, 14f)
            curveTo(0f, 17.31f, 2.69f, 20f, 6f, 20f); lineTo(19f, 20f)
            curveTo(21.76f, 20f, 24f, 17.76f, 24f, 15f)
            curveTo(24f, 12.36f, 21.95f, 10.22f, 19.35f, 10.04f); close()
            moveTo(10f, 17f); lineTo(6f, 13f); lineTo(7.41f, 11.59f); lineTo(10f, 14.17f)
            lineTo(16.59f, 7.58f); lineTo(18f, 9f); lineTo(10f, 17f); close()
        }
    }

    val CloudOff: ImageVector by lazy {
        icon("CloudOff") {
            moveTo(19.35f, 10.04f); curveTo(18.67f, 6.59f, 15.64f, 4f, 12f, 4f)
            curveTo(10.52f, 4f, 9.14f, 4.43f, 7.97f, 5.17f); lineTo(18.59f, 15.79f)
            lineTo(19f, 16f); curveTo(21.76f, 16f, 24f, 13.76f, 24f, 11f)
            curveTo(24f, 8.36f, 21.95f, 10.22f, 19.35f, 10.04f); close()
            moveTo(3f, 5.27f); lineTo(5.75f, 8.01f)
            curveTo(2.56f, 8.15f, 0f, 10.77f, 0f, 14f)
            curveTo(0f, 17.31f, 2.69f, 20f, 6f, 20f); lineTo(17.73f, 20f)
            lineTo(19.73f, 22f); lineTo(21f, 20.73f); lineTo(4.27f, 4f); lineTo(3f, 5.27f); close()
        }
    }

    val CloudSync: ImageVector by lazy {
        icon("CloudSync") {
            moveTo(21.5f, 14.98f); curveTo(21.5f, 12.48f, 19.62f, 10.43f, 17.18f, 10.13f)
            curveTo(16.56f, 7.21f, 13.99f, 5f, 10.88f, 5f)
            curveTo(7.42f, 5f, 4.6f, 7.72f, 4.41f, 11.13f)
            curveTo(2.48f, 11.51f, 1f, 13.21f, 1f, 15.25f)
            curveTo(1f, 17.54f, 2.86f, 19.4f, 5.15f, 19.4f); lineTo(9f, 19.4f); lineTo(9f, 17.4f); lineTo(5.15f, 17.4f)
            curveTo(3.96f, 17.4f, 3f, 16.44f, 3f, 15.25f)
            curveTo(3f, 14.12f, 3.88f, 13.18f, 5.01f, 13.11f); lineTo(6.35f, 13.02f); lineTo(6.41f, 11.68f)
            curveTo(6.51f, 9.07f, 8.65f, 7f, 11.27f, 7f)
            curveTo(13.53f, 7f, 15.46f, 8.56f, 15.96f, 10.76f); lineTo(16.21f, 11.86f); lineTo(17.34f, 12.01f)
            curveTo(18.58f, 12.17f, 19.5f, 13.23f, 19.5f, 14.48f)
            curveTo(19.5f, 15.86f, 18.38f, 16.98f, 17f, 16.98f); lineTo(15f, 16.98f); lineTo(15f, 18.98f)
            lineTo(17f, 18.98f); curveTo(19.49f, 18.98f, 21.5f, 17.19f, 21.5f, 14.98f); close()
        }
    }

    val ContentCopy: ImageVector by lazy {
        icon("ContentCopy") {
            moveTo(16f, 1f); lineTo(4f, 1f); curveTo(2.9f, 1f, 2f, 1.9f, 2f, 3f)
            lineTo(2f, 17f); lineTo(4f, 17f); lineTo(4f, 3f); lineTo(16f, 3f); lineTo(16f, 1f); close()
            moveTo(19f, 5f); lineTo(8f, 5f); curveTo(6.9f, 5f, 6f, 5.9f, 6f, 7f)
            lineTo(6f, 21f); curveTo(6f, 22.1f, 6.9f, 23f, 8f, 23f); lineTo(19f, 23f)
            curveTo(20.1f, 23f, 21f, 22.1f, 21f, 21f); lineTo(21f, 7f)
            curveTo(21f, 5.9f, 20.1f, 5f, 19f, 5f); close()
            moveTo(19f, 21f); lineTo(8f, 21f); lineTo(8f, 7f); lineTo(19f, 7f); lineTo(19f, 21f); close()
        }
    }

    val DeleteOutline: ImageVector by lazy {
        icon("DeleteOutline") {
            moveTo(6f, 19f); curveTo(6f, 20.1f, 6.9f, 21f, 8f, 21f); lineTo(16f, 21f)
            curveTo(17.1f, 21f, 18f, 20.1f, 18f, 19f); lineTo(18f, 7f); lineTo(6f, 7f); lineTo(6f, 19f); close()
            moveTo(8f, 9f); lineTo(16f, 9f); lineTo(16f, 19f); lineTo(8f, 19f); lineTo(8f, 9f); close()
            moveTo(15.5f, 4f); lineTo(14.5f, 3f); lineTo(9.5f, 3f); lineTo(8.5f, 4f)
            lineTo(5f, 4f); lineTo(5f, 6f); lineTo(19f, 6f); lineTo(19f, 4f); lineTo(15.5f, 4f); close()
        }
    }

    val SatelliteAlt: ImageVector by lazy {
        icon("SatelliteAlt") {
            moveTo(21f, 14f); lineTo(19f, 14f); curveTo(19f, 10.69f, 16.31f, 8f, 13f, 8f)
            lineTo(13f, 6f); curveTo(17.42f, 6f, 21f, 9.58f, 21f, 14f); close()
            moveTo(17f, 14f); lineTo(15f, 14f); curveTo(15f, 12.9f, 14.1f, 12f, 13f, 12f)
            lineTo(13f, 10f); curveTo(15.21f, 10f, 17f, 11.79f, 17f, 14f); close()
            moveTo(12f, 14f); lineTo(7.5f, 18.5f); lineTo(4f, 15f); lineTo(8.5f, 10.5f)
            lineTo(12f, 14f); close()
            moveTo(6f, 20f); lineTo(3f, 17f); lineTo(2f, 18f); lineTo(5f, 21f); lineTo(6f, 20f); close()
        }
    }

    val DesktopWindows: ImageVector by lazy {
        icon("DesktopWindows") {
            moveTo(21f, 2f); lineTo(3f, 2f); curveTo(1.9f, 2f, 1f, 2.9f, 1f, 4f)
            lineTo(1f, 16f); curveTo(1f, 17.1f, 1.9f, 18f, 3f, 18f); lineTo(10f, 18f)
            lineTo(10f, 20f); lineTo(8f, 20f); lineTo(8f, 22f); lineTo(16f, 22f); lineTo(16f, 20f)
            lineTo(14f, 20f); lineTo(14f, 18f); lineTo(21f, 18f)
            curveTo(22.1f, 18f, 23f, 17.1f, 23f, 16f); lineTo(23f, 4f)
            curveTo(23f, 2.9f, 22.1f, 2f, 21f, 2f); close()
            moveTo(21f, 16f); lineTo(3f, 16f); lineTo(3f, 4f); lineTo(21f, 4f); lineTo(21f, 16f); close()
        }
    }

    val Fullscreen: ImageVector by lazy {
        icon("Fullscreen") {
            moveTo(7f, 14f); lineTo(5f, 14f); lineTo(5f, 19f); lineTo(10f, 19f); lineTo(10f, 17f)
            lineTo(7f, 17f); lineTo(7f, 14f); close()
            moveTo(5f, 10f); lineTo(7f, 10f); lineTo(7f, 7f); lineTo(10f, 7f); lineTo(10f, 5f)
            lineTo(5f, 5f); lineTo(5f, 10f); close()
            moveTo(17f, 17f); lineTo(14f, 17f); lineTo(14f, 19f); lineTo(19f, 19f); lineTo(19f, 14f)
            lineTo(17f, 14f); lineTo(17f, 17f); close()
            moveTo(14f, 5f); lineTo(14f, 7f); lineTo(17f, 7f); lineTo(17f, 10f); lineTo(19f, 10f)
            lineTo(19f, 5f); lineTo(14f, 5f); close()
        }
    }

    val FullscreenExit: ImageVector by lazy {
        icon("FullscreenExit") {
            moveTo(5f, 16f); lineTo(8f, 16f); lineTo(8f, 19f); lineTo(10f, 19f); lineTo(10f, 14f)
            lineTo(5f, 14f); lineTo(5f, 16f); close()
            moveTo(8f, 8f); lineTo(5f, 8f); lineTo(5f, 10f); lineTo(10f, 10f); lineTo(10f, 5f)
            lineTo(8f, 5f); lineTo(8f, 8f); close()
            moveTo(14f, 19f); lineTo(16f, 19f); lineTo(16f, 16f); lineTo(19f, 16f); lineTo(19f, 14f)
            lineTo(14f, 14f); lineTo(14f, 19f); close()
            moveTo(16f, 8f); lineTo(16f, 5f); lineTo(14f, 5f); lineTo(14f, 10f); lineTo(19f, 10f)
            lineTo(19f, 8f); lineTo(16f, 8f); close()
        }
    }

    val AcUnit: ImageVector by lazy {
        icon("AcUnit") {
            moveTo(22f, 11f); lineTo(17.83f, 11f); lineTo(21.07f, 7.76f); lineTo(19.66f, 6.34f)
            lineTo(15f, 11f); lineTo(13f, 11f); lineTo(13f, 9f); lineTo(17.66f, 4.34f)
            lineTo(16.24f, 2.93f); lineTo(13f, 6.17f); lineTo(13f, 2f); lineTo(11f, 2f)
            lineTo(11f, 6.17f); lineTo(7.76f, 2.93f); lineTo(6.34f, 4.34f); lineTo(11f, 9f)
            lineTo(11f, 11f); lineTo(9f, 11f); lineTo(4.34f, 6.34f); lineTo(2.93f, 7.76f)
            lineTo(6.17f, 11f); lineTo(2f, 11f); lineTo(2f, 13f); lineTo(6.17f, 13f)
            lineTo(2.93f, 16.24f); lineTo(4.34f, 17.66f); lineTo(9f, 13f); lineTo(11f, 13f)
            lineTo(11f, 15f); lineTo(6.34f, 19.66f); lineTo(7.76f, 21.07f); lineTo(11f, 17.83f)
            lineTo(11f, 22f); lineTo(13f, 22f); lineTo(13f, 17.83f); lineTo(16.24f, 21.07f)
            lineTo(17.66f, 19.66f); lineTo(13f, 15f); lineTo(13f, 13f); lineTo(15f, 13f)
            lineTo(19.66f, 17.66f); lineTo(21.07f, 16.24f); lineTo(17.83f, 13f); lineTo(22f, 13f); close()
        }
    }

    val Fence: ImageVector by lazy {
        icon("Fence") {
            moveTo(21f, 12f); lineTo(21f, 10f); lineTo(19f, 10f); lineTo(19f, 7f)
            lineTo(16f, 4f); lineTo(14f, 6f); lineTo(12f, 4f); lineTo(10f, 6f)
            lineTo(8f, 4f); lineTo(5f, 7f); lineTo(5f, 10f); lineTo(3f, 10f)
            lineTo(3f, 12f); lineTo(5f, 12f); lineTo(5f, 14f); lineTo(3f, 14f)
            lineTo(3f, 16f); lineTo(5f, 16f); lineTo(5f, 20f); lineTo(19f, 20f)
            lineTo(19f, 16f); lineTo(21f, 16f); lineTo(21f, 14f); lineTo(19f, 14f)
            lineTo(19f, 12f); lineTo(21f, 12f); close()
            moveTo(11f, 18f); lineTo(7f, 18f); lineTo(7f, 8f); lineTo(11f, 8f); lineTo(11f, 18f); close()
            moveTo(17f, 18f); lineTo(13f, 18f); lineTo(13f, 8f); lineTo(17f, 8f); lineTo(17f, 18f); close()
        }
    }

    val LocalGasStation: ImageVector by lazy {
        icon("LocalGasStation") {
            moveTo(19.77f, 7.23f); lineTo(19.78f, 7.22f); lineTo(16.06f, 3.5f); lineTo(15f, 4.56f)
            lineTo(17.11f, 6.67f); curveTo(16.17f, 7.03f, 15.5f, 7.93f, 15.5f, 9f)
            curveTo(15.5f, 10.38f, 16.62f, 11.5f, 18f, 11.5f); curveTo(18.36f, 11.5f, 18.69f, 11.42f, 19f, 11.29f)
            lineTo(19f, 18.5f); curveTo(19f, 19.05f, 18.55f, 19.5f, 18f, 19.5f)
            curveTo(17.45f, 19.5f, 17f, 19.05f, 17f, 18.5f); lineTo(17f, 14f)
            curveTo(17f, 12.9f, 16.1f, 12f, 15f, 12f); lineTo(14f, 12f); lineTo(14f, 5f)
            curveTo(14f, 3.9f, 13.1f, 3f, 12f, 3f); lineTo(6f, 3f)
            curveTo(4.9f, 3f, 4f, 3.9f, 4f, 5f); lineTo(4f, 21f); lineTo(14f, 21f)
            lineTo(14f, 13.5f); lineTo(15.5f, 13.5f); lineTo(15.5f, 18.5f)
            curveTo(15.5f, 19.88f, 16.62f, 21f, 18f, 21f); curveTo(19.38f, 21f, 20.5f, 19.88f, 20.5f, 18.5f)
            lineTo(20.5f, 9f); curveTo(20.5f, 8.31f, 20.22f, 7.68f, 19.77f, 7.23f); close()
            moveTo(12f, 10f); lineTo(6f, 10f); lineTo(6f, 5f); lineTo(12f, 5f); lineTo(12f, 10f); close()
        }
    }

    val LocalParking: ImageVector by lazy {
        icon("LocalParking") {
            moveTo(13f, 3f); lineTo(6f, 3f); lineTo(6f, 21f); lineTo(10f, 21f)
            lineTo(10f, 15f); lineTo(13f, 15f); curveTo(16.31f, 15f, 19f, 12.31f, 19f, 9f)
            curveTo(19f, 5.69f, 16.31f, 3f, 13f, 3f); close()
            moveTo(13.2f, 11f); lineTo(10f, 11f); lineTo(10f, 7f); lineTo(13.2f, 7f)
            curveTo(14.3f, 7f, 15.2f, 7.9f, 15.2f, 9f); curveTo(15.2f, 10.1f, 14.3f, 11f, 13.2f, 11f); close()
        }
    }

    val NotificationsActive: ImageVector by lazy {
        icon("NotificationsActive") {
            moveTo(7.58f, 4.08f); lineTo(6.15f, 2.65f); curveTo(3.75f, 4.48f, 2.17f, 7.3f, 2.03f, 10.5f)
            lineTo(4.03f, 10.5f); curveTo(4.18f, 7.85f, 5.54f, 5.53f, 7.58f, 4.08f); close()
            moveTo(19.97f, 10.5f); lineTo(21.97f, 10.5f); curveTo(21.82f, 7.3f, 20.24f, 4.48f, 17.85f, 2.65f)
            lineTo(16.42f, 4.08f); curveTo(18.45f, 5.53f, 19.82f, 7.85f, 19.97f, 10.5f); close()
            moveTo(18f, 11f); curveTo(18f, 7.93f, 16.36f, 5.36f, 13.5f, 4.68f); lineTo(13.5f, 4f)
            curveTo(13.5f, 3.17f, 12.83f, 2.5f, 12f, 2.5f); curveTo(11.17f, 2.5f, 10.5f, 3.17f, 10.5f, 4f)
            lineTo(10.5f, 4.68f); curveTo(7.63f, 5.36f, 6f, 7.92f, 6f, 11f); lineTo(6f, 16f)
            lineTo(4f, 18f); lineTo(4f, 19f); lineTo(20f, 19f); lineTo(20f, 18f); lineTo(18f, 16f); lineTo(18f, 11f); close()
            moveTo(12f, 22f); curveTo(13.1f, 22f, 14f, 21.1f, 14f, 20f); lineTo(10f, 20f)
            curveTo(10f, 21.1f, 10.89f, 22f, 12f, 22f); close()
        }
    }

    val PinDrop: ImageVector by lazy {
        icon("PinDrop") {
            moveTo(18f, 8f); curveTo(18f, 4.69f, 15.31f, 2f, 12f, 2f)
            curveTo(8.69f, 2f, 6f, 4.69f, 6f, 8f); curveTo(6f, 12.5f, 12f, 19f, 12f, 19f)
            curveTo(12f, 19f, 18f, 12.5f, 18f, 8f); close()
            moveTo(10f, 8f); curveTo(10f, 6.9f, 10.9f, 6f, 12f, 6f)
            curveTo(13.1f, 6f, 14f, 6.9f, 14f, 8f); curveTo(14f, 9.1f, 13.1f, 10f, 12f, 10f)
            curveTo(10.9f, 10f, 10f, 9.1f, 10f, 8f); close()
            moveTo(5f, 20f); lineTo(5f, 22f); lineTo(19f, 22f); lineTo(19f, 20f); lineTo(5f, 20f); close()
        }
    }

    val Route: ImageVector by lazy { AltRoute }

    val Schedule: ImageVector by lazy { History }

    val TrackChanges: ImageVector by lazy {
        icon("TrackChanges") {
            moveTo(19.07f, 4.93f); lineTo(17.66f, 6.34f)
            curveTo(19.1f, 7.79f, 20f, 9.79f, 20f, 12f); curveTo(20f, 16.42f, 16.42f, 20f, 12f, 20f)
            curveTo(7.58f, 20f, 4f, 16.42f, 4f, 12f); curveTo(4f, 7.92f, 7.05f, 4.56f, 11f, 4.07f)
            lineTo(11f, 6.09f); curveTo(8.16f, 6.57f, 6f, 9.03f, 6f, 12f)
            curveTo(6f, 15.31f, 8.69f, 18f, 12f, 18f); curveTo(15.31f, 18f, 18f, 15.31f, 18f, 12f)
            curveTo(18f, 10.34f, 17.33f, 8.84f, 16.24f, 7.76f); lineTo(14.83f, 9.17f)
            curveTo(15.55f, 9.9f, 16f, 10.9f, 16f, 12f); curveTo(16f, 14.21f, 14.21f, 16f, 12f, 16f)
            curveTo(9.79f, 16f, 8f, 14.21f, 8f, 12f); curveTo(8f, 10.14f, 9.28f, 8.59f, 11f, 8.14f)
            lineTo(11f, 10.28f); curveTo(10.4f, 10.63f, 10f, 11.26f, 10f, 12f)
            curveTo(10f, 13.1f, 10.9f, 14f, 12f, 14f); curveTo(13.1f, 14f, 14f, 13.1f, 14f, 12f)
            curveTo(14f, 10.9f, 13.1f, 10f, 12f, 10f); lineTo(13f, 10f); lineTo(13f, 2f); lineTo(12f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f); curveTo(2f, 17.52f, 6.48f, 22f, 12f, 22f)
            curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
            curveTo(22f, 9.24f, 20.88f, 6.74f, 19.07f, 4.93f); close()
        }
    }

    val WaterDrop: ImageVector by lazy {
        icon("WaterDrop") {
            moveTo(12f, 2f); curveTo(12f, 2f, 6f, 8.54f, 6f, 13.5f)
            curveTo(6f, 17.09f, 8.69f, 20f, 12f, 20f); curveTo(15.31f, 20f, 18f, 17.09f, 18f, 13.5f)
            curveTo(18f, 8.54f, 12f, 2f, 12f, 2f); close()
        }
    }

    val AttachMoney: ImageVector by lazy {
        icon("AttachMoney") {
            moveTo(11.8f, 10.9f); curveTo(9.53f, 10.31f, 8.8f, 9.7f, 8.8f, 8.75f)
            curveTo(8.8f, 7.66f, 9.81f, 6.9f, 11.5f, 6.9f); curveTo(13.28f, 6.9f, 13.94f, 7.75f, 14f, 9f)
            lineTo(16.21f, 9f); curveTo(16.14f, 7.28f, 15.09f, 5.7f, 13f, 5.19f); lineTo(13f, 3f)
            lineTo(10f, 3f); lineTo(10f, 5.16f); curveTo(8.06f, 5.58f, 6.5f, 6.84f, 6.5f, 8.77f)
            curveTo(6.5f, 11.08f, 8.41f, 12.23f, 11.2f, 12.9f)
            curveTo(13.7f, 13.5f, 14.2f, 14.38f, 14.2f, 15.31f)
            curveTo(14.2f, 16f, 13.71f, 17.1f, 11.5f, 17.1f)
            curveTo(9.44f, 17.1f, 8.63f, 16.18f, 8.52f, 15f); lineTo(6.32f, 15f)
            curveTo(6.44f, 17.19f, 8.08f, 18.42f, 10f, 18.83f); lineTo(10f, 21f)
            lineTo(13f, 21f); lineTo(13f, 18.85f); curveTo(14.95f, 18.48f, 16.5f, 17.35f, 16.5f, 15.3f)
            curveTo(16.5f, 12.46f, 14.07f, 11.49f, 11.8f, 10.9f); close()
        }
    }

    val ChatBubble: ImageVector by lazy {
        icon("ChatBubble") {
            moveTo(20f, 2f); lineTo(4f, 2f); curveTo(2.9f, 2f, 2f, 2.9f, 2f, 4f)
            lineTo(2f, 22f); lineTo(6f, 18f); lineTo(20f, 18f)
            curveTo(21.1f, 18f, 22f, 17.1f, 22f, 16f); lineTo(22f, 4f)
            curveTo(22f, 2.9f, 21.1f, 2f, 20f, 2f); close()
        }
    }

    val CleaningServices: ImageVector by lazy {
        icon("CleaningServices") {
            moveTo(16f, 11f); lineTo(16f, 3f); lineTo(14f, 3f); lineTo(14f, 11f); lineTo(8f, 11f)
            curveTo(6.9f, 11f, 6f, 11.9f, 6f, 13f); lineTo(6f, 21f); lineTo(18f, 21f); lineTo(18f, 13f)
            curveTo(18f, 11.9f, 17.1f, 11f, 16f, 11f); close()
            moveTo(16f, 19f); lineTo(8f, 19f); lineTo(8f, 15f); lineTo(16f, 15f); lineTo(16f, 19f); close()
        }
    }

    val Cookie: ImageVector by lazy {
        icon("Cookie") {
            moveTo(12f, 2f); curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            curveTo(2f, 17.52f, 6.48f, 22f, 12f, 22f); curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
            curveTo(22f, 6.48f, 17.52f, 2f, 12f, 2f); close()
            moveTo(8.5f, 10f); curveTo(7.67f, 10f, 7f, 9.33f, 7f, 8.5f)
            curveTo(7f, 7.67f, 7.67f, 7f, 8.5f, 7f); curveTo(9.33f, 7f, 10f, 7.67f, 10f, 8.5f)
            curveTo(10f, 9.33f, 9.33f, 10f, 8.5f, 10f); close()
            moveTo(10.5f, 16f); curveTo(9.67f, 16f, 9f, 15.33f, 9f, 14.5f)
            curveTo(9f, 13.67f, 9.67f, 13f, 10.5f, 13f); curveTo(11.33f, 13f, 12f, 13.67f, 12f, 14.5f)
            curveTo(12f, 15.33f, 11.33f, 16f, 10.5f, 16f); close()
            moveTo(15.5f, 13f); curveTo(14.67f, 13f, 14f, 12.33f, 14f, 11.5f)
            curveTo(14f, 10.67f, 14.67f, 10f, 15.5f, 10f); curveTo(16.33f, 10f, 17f, 10.67f, 17f, 11.5f)
            curveTo(17f, 12.33f, 16.33f, 13f, 15.5f, 13f); close()
        }
    }

    val DarkMode: ImageVector by lazy {
        icon("DarkMode") {
            moveTo(12f, 3f); curveTo(7.03f, 3f, 3f, 7.03f, 3f, 12f)
            curveTo(3f, 16.97f, 7.03f, 21f, 12f, 21f); curveTo(16.65f, 21f, 20.47f, 17.47f, 20.95f, 12.95f)
            curveTo(19.9f, 13.61f, 18.66f, 14f, 17.33f, 14f)
            curveTo(13.47f, 14f, 10.33f, 10.87f, 10.33f, 7f)
            curveTo(10.33f, 5.47f, 10.83f, 4.06f, 11.67f, 2.91f)
            curveTo(11.78f, 2.91f, 11.89f, 3f, 12f, 3f); close()
        }
    }

    val LightMode: ImageVector by lazy {
        icon("LightMode") {
            moveTo(12f, 7f); curveTo(9.24f, 7f, 7f, 9.24f, 7f, 12f)
            curveTo(7f, 14.76f, 9.24f, 17f, 12f, 17f); curveTo(14.76f, 17f, 17f, 14.76f, 17f, 12f)
            curveTo(17f, 9.24f, 14.76f, 7f, 12f, 7f); close()
            moveTo(2f, 13f); lineTo(4f, 13f); lineTo(4f, 11f); lineTo(2f, 11f); lineTo(2f, 13f); close()
            moveTo(20f, 13f); lineTo(22f, 13f); lineTo(22f, 11f); lineTo(20f, 11f); lineTo(20f, 13f); close()
            moveTo(11f, 4f); lineTo(13f, 4f); lineTo(13f, 2f); lineTo(11f, 2f); lineTo(11f, 4f); close()
            moveTo(11f, 22f); lineTo(13f, 22f); lineTo(13f, 20f); lineTo(11f, 20f); lineTo(11f, 22f); close()
        }
    }

    val Fingerprint: ImageVector by lazy { TrackChanges }

    val Group: ImageVector by lazy {
        icon("Group") {
            moveTo(16f, 11f); curveTo(17.66f, 11f, 18.99f, 9.66f, 18.99f, 8f)
            curveTo(18.99f, 6.34f, 17.66f, 5f, 16f, 5f); curveTo(14.34f, 5f, 13f, 6.34f, 13f, 8f)
            curveTo(13f, 9.66f, 14.34f, 11f, 16f, 11f); close()
            moveTo(8f, 11f); curveTo(9.66f, 11f, 10.99f, 9.66f, 10.99f, 8f)
            curveTo(10.99f, 6.34f, 9.66f, 5f, 8f, 5f); curveTo(6.34f, 5f, 5f, 6.34f, 5f, 8f)
            curveTo(5f, 9.66f, 6.34f, 11f, 8f, 11f); close()
            moveTo(8f, 13f); curveTo(5.67f, 13f, 1f, 14.17f, 1f, 16.5f)
            lineTo(1f, 19f); lineTo(15f, 19f); lineTo(15f, 16.5f)
            curveTo(15f, 14.17f, 10.33f, 13f, 8f, 13f); close()
            moveTo(16f, 13f); curveTo(15.71f, 13f, 15.38f, 13.02f, 15.03f, 13.05f)
            curveTo(16.19f, 13.89f, 17f, 15.02f, 17f, 16.5f); lineTo(17f, 19f); lineTo(23f, 19f); lineTo(23f, 16.5f)
            curveTo(23f, 14.17f, 18.33f, 13f, 16f, 13f); close()
        }
    }

    val LocalShipping: ImageVector by lazy {
        icon("LocalShipping") {
            moveTo(20f, 8f); lineTo(17f, 8f); lineTo(17f, 4f); lineTo(3f, 4f)
            curveTo(1.9f, 4f, 1f, 4.9f, 1f, 6f); lineTo(1f, 17f); lineTo(3f, 17f)
            curveTo(3f, 18.66f, 4.34f, 20f, 6f, 20f); curveTo(7.66f, 20f, 9f, 18.66f, 9f, 17f)
            lineTo(15f, 17f); curveTo(15f, 18.66f, 16.34f, 20f, 18f, 20f)
            curveTo(19.66f, 20f, 21f, 18.66f, 21f, 17f); lineTo(23f, 17f); lineTo(23f, 12f); lineTo(20f, 8f); close()
            moveTo(6f, 18.5f); curveTo(5.17f, 18.5f, 4.5f, 17.83f, 4.5f, 17f)
            curveTo(4.5f, 16.17f, 5.17f, 15.5f, 6f, 15.5f); curveTo(6.83f, 15.5f, 7.5f, 16.17f, 7.5f, 17f)
            curveTo(7.5f, 17.83f, 6.83f, 18.5f, 6f, 18.5f); close()
            moveTo(19.5f, 9.5f); lineTo(21.46f, 12f); lineTo(17f, 12f); lineTo(17f, 9.5f); lineTo(19.5f, 9.5f); close()
            moveTo(18f, 18.5f); curveTo(17.17f, 18.5f, 16.5f, 17.83f, 16.5f, 17f)
            curveTo(16.5f, 16.17f, 17.17f, 15.5f, 18f, 15.5f); curveTo(18.83f, 15.5f, 19.5f, 16.17f, 19.5f, 17f)
            curveTo(19.5f, 17.83f, 18.83f, 18.5f, 18f, 18.5f); close()
        }
    }

    val Lock: ImageVector by lazy {
        icon("Lock") {
            moveTo(18f, 8f); lineTo(17f, 8f); lineTo(17f, 6f)
            curveTo(17f, 3.24f, 14.76f, 1f, 12f, 1f); curveTo(9.24f, 1f, 7f, 3.24f, 7f, 6f)
            lineTo(7f, 8f); lineTo(6f, 8f); curveTo(4.9f, 8f, 4f, 8.9f, 4f, 10f); lineTo(4f, 20f)
            curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f); lineTo(18f, 22f)
            curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f); lineTo(20f, 10f)
            curveTo(20f, 8.9f, 19.1f, 8f, 18f, 8f); close()
            moveTo(12f, 17f); curveTo(10.9f, 17f, 10f, 16.1f, 10f, 15f)
            curveTo(10f, 13.9f, 10.9f, 13f, 12f, 13f); curveTo(13.1f, 13f, 14f, 13.9f, 14f, 15f)
            curveTo(14f, 16.1f, 13.1f, 17f, 12f, 17f); close()
            moveTo(15.1f, 8f); lineTo(8.9f, 8f); lineTo(8.9f, 6f)
            curveTo(8.9f, 4.29f, 10.29f, 2.9f, 12f, 2.9f)
            curveTo(13.71f, 2.9f, 15.1f, 4.29f, 15.1f, 6f); lineTo(15.1f, 8f); close()
        }
    }

    val PlayArrow: ImageVector by lazy {
        icon("PlayArrow") {
            moveTo(8f, 5f); lineTo(8f, 19f); lineTo(19f, 12f); lineTo(8f, 5f); close()
        }
    }

    val Traffic: ImageVector by lazy {
        icon("Traffic") {
            moveTo(20f, 10f); lineTo(17f, 10f); lineTo(17f, 8.86f)
            curveTo(18.72f, 8.41f, 20f, 6.86f, 20f, 5f); lineTo(17f, 5f); lineTo(17f, 4f)
            curveTo(17f, 3.45f, 16.55f, 3f, 16f, 3f); lineTo(8f, 3f)
            curveTo(7.45f, 3f, 7f, 3.45f, 7f, 4f); lineTo(7f, 5f); lineTo(4f, 5f)
            curveTo(4f, 6.86f, 5.28f, 8.41f, 7f, 8.86f); lineTo(7f, 10f); lineTo(4f, 10f)
            curveTo(4f, 11.86f, 5.28f, 13.41f, 7f, 13.86f); lineTo(7f, 15f); lineTo(4f, 15f)
            curveTo(4f, 16.86f, 5.28f, 18.41f, 7f, 18.86f); lineTo(7f, 20f)
            curveTo(7f, 20.55f, 7.45f, 21f, 8f, 21f); lineTo(16f, 21f)
            curveTo(16.55f, 21f, 17f, 20.55f, 17f, 20f); lineTo(17f, 18.86f)
            curveTo(18.72f, 18.41f, 20f, 16.86f, 20f, 15f); lineTo(17f, 15f); lineTo(17f, 13.86f)
            curveTo(18.72f, 13.41f, 20f, 11.86f, 20f, 10f); close()
            moveTo(12f, 19f); curveTo(10.9f, 19f, 10f, 18.1f, 10f, 17f)
            curveTo(10f, 15.9f, 10.9f, 15f, 12f, 15f); curveTo(13.1f, 15f, 14f, 15.9f, 14f, 17f)
            curveTo(14f, 18.1f, 13.1f, 19f, 12f, 19f); close()
            moveTo(12f, 14f); curveTo(10.9f, 14f, 10f, 13.1f, 10f, 12f)
            curveTo(10f, 10.9f, 10.9f, 10f, 12f, 10f); curveTo(13.1f, 10f, 14f, 10.9f, 14f, 12f)
            curveTo(14f, 13.1f, 13.1f, 14f, 12f, 14f); close()
            moveTo(12f, 9f); curveTo(10.9f, 9f, 10f, 8.1f, 10f, 7f)
            curveTo(10f, 5.9f, 10.9f, 5f, 12f, 5f); curveTo(13.1f, 5f, 14f, 5.9f, 14f, 7f)
            curveTo(14f, 8.1f, 13.1f, 9f, 12f, 9f); close()
        }
    }

    val DirectionsWalk: ImageVector by lazy {
        icon("DirectionsWalk") {
            moveTo(13.5f, 5.5f); curveTo(14.6f, 5.5f, 15.5f, 4.6f, 15.5f, 3.5f)
            curveTo(15.5f, 2.4f, 14.6f, 1.5f, 13.5f, 1.5f); curveTo(12.4f, 1.5f, 11.5f, 2.4f, 11.5f, 3.5f)
            curveTo(11.5f, 4.6f, 12.4f, 5.5f, 13.5f, 5.5f); close()
            moveTo(9.8f, 8.9f); lineTo(7f, 23f); lineTo(9.1f, 23f); lineTo(10.9f, 15f)
            lineTo(13f, 17f); lineTo(13f, 23f); lineTo(15f, 23f); lineTo(15f, 15.5f)
            lineTo(12.9f, 13.5f); lineTo(13.5f, 10.5f); curveTo(14.8f, 12f, 16.8f, 13f, 19f, 13f)
            lineTo(19f, 11f); curveTo(17.1f, 11f, 15.5f, 10f, 14.7f, 8.6f); lineTo(13.7f, 7f)
            curveTo(13.3f, 6.4f, 12.7f, 6f, 12f, 6f); curveTo(11.7f, 6f, 11.5f, 6.1f, 11.2f, 6.1f)
            lineTo(6f, 8.3f); lineTo(6f, 13f); lineTo(8f, 13f); lineTo(8f, 9.6f); lineTo(9.8f, 8.9f); close()
        }
    }

    val Edit: ImageVector by lazy {
        icon("Edit") {
            moveTo(3f, 17.25f); lineTo(3f, 21f); lineTo(6.75f, 21f)
            lineTo(17.81f, 9.94f); lineTo(14.06f, 6.19f); lineTo(3f, 17.25f); close()
            moveTo(20.71f, 7.04f); curveTo(21.1f, 6.65f, 21.1f, 6.02f, 20.71f, 5.63f)
            lineTo(18.37f, 3.29f); curveTo(17.98f, 2.9f, 17.35f, 2.9f, 16.96f, 3.29f)
            lineTo(15.13f, 5.12f); lineTo(18.88f, 8.87f); lineTo(20.71f, 7.04f); close()
        }
    }

    val Settings: ImageVector by lazy {
        icon("Settings") {
            moveTo(19.14f, 12.94f); curveTo(19.18f, 12.64f, 19.2f, 12.33f, 19.2f, 12f)
            curveTo(19.2f, 11.68f, 19.18f, 11.36f, 19.13f, 11.06f); lineTo(21.16f, 9.48f)
            curveTo(21.34f, 9.34f, 21.39f, 9.07f, 21.28f, 8.87f); lineTo(19.36f, 5.55f)
            curveTo(19.24f, 5.33f, 18.99f, 5.26f, 18.77f, 5.33f); lineTo(16.38f, 6.29f)
            curveTo(15.88f, 5.91f, 15.35f, 5.59f, 14.76f, 5.35f); lineTo(14.4f, 2.81f)
            curveTo(14.36f, 2.57f, 14.16f, 2.4f, 13.92f, 2.4f); lineTo(10.08f, 2.4f)
            curveTo(9.84f, 2.4f, 9.65f, 2.57f, 9.61f, 2.81f); lineTo(9.25f, 5.35f)
            curveTo(8.66f, 5.59f, 8.12f, 5.92f, 7.63f, 6.29f); lineTo(5.24f, 5.33f)
            curveTo(5.02f, 5.25f, 4.77f, 5.33f, 4.65f, 5.55f); lineTo(2.74f, 8.87f)
            curveTo(2.62f, 9.08f, 2.66f, 9.34f, 2.86f, 9.48f); lineTo(4.89f, 11.06f)
            curveTo(4.84f, 11.36f, 4.8f, 11.69f, 4.8f, 12f)
            curveTo(4.8f, 12.31f, 4.82f, 12.64f, 4.87f, 12.94f); lineTo(2.84f, 14.52f)
            curveTo(2.66f, 14.66f, 2.61f, 14.93f, 2.72f, 15.13f); lineTo(4.64f, 18.45f)
            curveTo(4.76f, 18.67f, 5.01f, 18.74f, 5.23f, 18.67f); lineTo(7.62f, 17.71f)
            curveTo(8.12f, 18.09f, 8.65f, 18.41f, 9.24f, 18.65f); lineTo(9.6f, 21.19f)
            curveTo(9.65f, 21.43f, 9.84f, 21.6f, 10.08f, 21.6f); lineTo(13.92f, 21.6f)
            curveTo(14.16f, 21.6f, 14.36f, 21.43f, 14.39f, 21.19f); lineTo(14.75f, 18.65f)
            curveTo(15.34f, 18.41f, 15.88f, 18.09f, 16.37f, 17.71f); lineTo(18.76f, 18.67f)
            curveTo(18.98f, 18.75f, 19.23f, 18.67f, 19.35f, 18.45f); lineTo(21.27f, 15.13f)
            curveTo(21.39f, 14.91f, 21.34f, 14.66f, 21.15f, 14.52f); lineTo(19.14f, 12.94f); close()
            moveTo(12f, 15.6f); curveTo(10.02f, 15.6f, 8.4f, 13.98f, 8.4f, 12f)
            curveTo(8.4f, 10.02f, 10.02f, 8.4f, 12f, 8.4f)
            curveTo(13.98f, 8.4f, 15.6f, 10.02f, 15.6f, 12f)
            curveTo(15.6f, 13.98f, 13.98f, 15.6f, 12f, 15.6f); close()
        }
    }

    val Wifi: ImageVector by lazy {
        icon("Wifi") {
            moveTo(1f, 9f); lineTo(3f, 11f)
            curveTo(7.97f, 6.03f, 16.03f, 6.03f, 21f, 11f); lineTo(23f, 9f)
            curveTo(16.93f, 2.93f, 7.08f, 2.93f, 1f, 9f); close()
            moveTo(9f, 17f); lineTo(12f, 20f); lineTo(15f, 17f)
            curveTo(13.35f, 15.34f, 10.66f, 15.34f, 9f, 17f); close()
            moveTo(5f, 13f); lineTo(7f, 15f)
            curveTo(9.76f, 12.24f, 14.24f, 12.24f, 17f, 15f); lineTo(19f, 13f)
            curveTo(15.14f, 9.14f, 8.87f, 9.14f, 5f, 13f); close()
        }
    }

    val SupportAgent: ImageVector by lazy {
        icon("SupportAgent") {
            moveTo(21f, 12.22f); curveTo(21f, 6.73f, 16.74f, 3f, 12f, 3f)
            curveTo(7.31f, 3f, 3f, 6.65f, 3f, 12.28f)
            curveTo(2.4f, 12.62f, 2f, 13.26f, 2f, 14f); lineTo(2f, 16f)
            curveTo(2f, 17.1f, 2.9f, 18f, 4f, 18f); lineTo(5f, 18f); lineTo(5f, 11.9f)
            curveTo(5f, 8.03f, 8.13f, 4.9f, 12f, 4.9f)
            curveTo(15.87f, 4.9f, 19f, 8.03f, 19f, 11.9f)
            lineTo(19f, 19f); lineTo(11f, 19f); lineTo(11f, 21f); lineTo(19f, 21f)
            curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f); lineTo(21f, 17.78f)
            curveTo(21.59f, 17.47f, 22f, 16.86f, 22f, 16.14f); lineTo(22f, 13.84f)
            curveTo(22f, 13.14f, 21.59f, 12.53f, 21f, 12.22f); close()
            moveTo(9f, 14f); curveTo(9.55f, 14f, 10f, 13.55f, 10f, 13f)
            curveTo(10f, 12.45f, 9.55f, 12f, 9f, 12f); curveTo(8.45f, 12f, 8f, 12.45f, 8f, 13f)
            curveTo(8f, 13.55f, 8.45f, 14f, 9f, 14f); close()
            moveTo(15f, 14f); curveTo(15.55f, 14f, 16f, 13.55f, 16f, 13f)
            curveTo(16f, 12.45f, 15.55f, 12f, 15f, 12f); curveTo(14.45f, 12f, 14f, 12.45f, 14f, 13f)
            curveTo(14f, 13.55f, 14.45f, 14f, 15f, 14f); close()
        }
    }

    val Description: ImageVector by lazy {
        icon("Description") {
            moveTo(14f, 2f); lineTo(6f, 2f); curveTo(4.9f, 2f, 4.01f, 2.9f, 4.01f, 4f)
            lineTo(4f, 20f); curveTo(4f, 21.1f, 4.89f, 22f, 5.99f, 22f); lineTo(18f, 22f)
            curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f); lineTo(20f, 8f); lineTo(14f, 2f); close()
            moveTo(16f, 18f); lineTo(8f, 18f); lineTo(8f, 16f); lineTo(16f, 16f); lineTo(16f, 18f); close()
            moveTo(16f, 14f); lineTo(8f, 14f); lineTo(8f, 12f); lineTo(16f, 12f); lineTo(16f, 14f); close()
            moveTo(13f, 9f); lineTo(13f, 3.5f); lineTo(18.5f, 9f); lineTo(13f, 9f); close()
        }
    }

    val CreditCard: ImageVector by lazy {
        icon("CreditCard") {
            moveTo(20f, 4f); lineTo(4f, 4f); curveTo(2.89f, 4f, 2.01f, 4.89f, 2.01f, 6f)
            lineTo(2f, 18f); curveTo(2f, 19.11f, 2.89f, 20f, 4f, 20f); lineTo(20f, 20f)
            curveTo(21.11f, 20f, 22f, 19.11f, 22f, 18f); lineTo(22f, 6f)
            curveTo(22f, 4.89f, 21.11f, 4f, 20f, 4f); close()
            moveTo(20f, 18f); lineTo(4f, 18f); lineTo(4f, 12f); lineTo(20f, 12f); lineTo(20f, 18f); close()
            moveTo(20f, 8f); lineTo(4f, 8f); lineTo(4f, 6f); lineTo(20f, 6f); lineTo(20f, 8f); close()
        }
    }

    val VolumeUp: ImageVector by lazy {
        icon("VolumeUp") {
            moveTo(3f, 9f); lineTo(3f, 15f); lineTo(7f, 15f); lineTo(12f, 20f); lineTo(12f, 4f)
            lineTo(7f, 9f); lineTo(3f, 9f); close()
            moveTo(16.5f, 12f); curveTo(16.5f, 10.23f, 15.48f, 8.71f, 14f, 7.97f)
            lineTo(14f, 16.02f); curveTo(15.48f, 15.29f, 16.5f, 13.77f, 16.5f, 12f); close()
            moveTo(14f, 3.23f); lineTo(14f, 5.29f); curveTo(16.89f, 6.15f, 19f, 8.83f, 19f, 12f)
            curveTo(19f, 15.17f, 16.89f, 17.85f, 14f, 18.71f); lineTo(14f, 20.77f)
            curveTo(18.01f, 19.86f, 21f, 16.28f, 21f, 12f)
            curveTo(21f, 7.72f, 18.01f, 4.14f, 14f, 3.23f); close()
        }
    }

    val Vibration: ImageVector by lazy {
        icon("Vibration") {
            moveTo(0f, 15f); lineTo(2f, 15f); lineTo(2f, 9f); lineTo(0f, 9f); lineTo(0f, 15f); close()
            moveTo(3f, 17f); lineTo(5f, 17f); lineTo(5f, 7f); lineTo(3f, 7f); lineTo(3f, 17f); close()
            moveTo(22f, 9f); lineTo(22f, 15f); lineTo(24f, 15f); lineTo(24f, 9f); lineTo(22f, 9f); close()
            moveTo(19f, 17f); lineTo(21f, 17f); lineTo(21f, 7f); lineTo(19f, 7f); lineTo(19f, 17f); close()
            moveTo(16.5f, 3f); lineTo(7.5f, 3f); curveTo(6.67f, 3f, 6f, 3.67f, 6f, 4.5f)
            lineTo(6f, 19.5f); curveTo(6f, 20.33f, 6.67f, 21f, 7.5f, 21f); lineTo(16.5f, 21f)
            curveTo(17.33f, 21f, 18f, 20.33f, 18f, 19.5f); lineTo(18f, 4.5f)
            curveTo(18f, 3.67f, 17.33f, 3f, 16.5f, 3f); close()
            moveTo(16f, 19f); lineTo(8f, 19f); lineTo(8f, 5f); lineTo(16f, 5f); lineTo(16f, 19f); close()
        }
    }

    val Print: ImageVector by lazy {
        icon("Print") {
            moveTo(19f, 8f); lineTo(5f, 8f); curveTo(3.34f, 8f, 2f, 9.34f, 2f, 11f)
            lineTo(2f, 17f); lineTo(6f, 17f); lineTo(6f, 21f); lineTo(18f, 21f)
            lineTo(18f, 17f); lineTo(22f, 17f); lineTo(22f, 11f)
            curveTo(22f, 9.34f, 20.66f, 8f, 19f, 8f); close()
            moveTo(16f, 19f); lineTo(8f, 19f); lineTo(8f, 14f); lineTo(16f, 14f); lineTo(16f, 19f); close()
            moveTo(19f, 12f); curveTo(18.45f, 12f, 18f, 11.55f, 18f, 11f)
            curveTo(18f, 10.45f, 18.45f, 10f, 19f, 10f)
            curveTo(19.55f, 10f, 20f, 10.45f, 20f, 11f)
            curveTo(20f, 11.55f, 19.55f, 12f, 19f, 12f); close()
            moveTo(18f, 3f); lineTo(6f, 3f); lineTo(6f, 7f); lineTo(18f, 7f); lineTo(18f, 3f); close()
        }
    }

    val AddPhotoAlternate: ImageVector by lazy {
        icon("AddPhotoAlternate") {
            moveTo(19f, 7f); lineTo(19f, 9.99f); lineTo(17f, 9.99f); lineTo(17f, 7f)
            lineTo(14f, 7f); lineTo(14f, 5f); lineTo(17f, 5f); lineTo(17f, 2f)
            lineTo(19f, 2f); lineTo(19f, 5f); lineTo(22f, 5f); lineTo(22f, 7f); lineTo(19f, 7f); close()
            moveTo(16f, 11f); lineTo(16f, 8f); lineTo(13f, 8f); lineTo(13f, 5f); lineTo(5f, 5f)
            curveTo(3.9f, 5f, 3f, 5.9f, 3f, 7f); lineTo(3f, 19f)
            curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f); lineTo(17f, 21f)
            curveTo(18.1f, 21f, 19f, 20.1f, 19f, 19f); lineTo(19f, 11f); lineTo(16f, 11f); close()
            moveTo(5f, 19f); lineTo(8f, 15f); lineTo(10f, 18f); lineTo(13f, 14f)
            lineTo(17f, 19f); lineTo(5f, 19f); close()
        }
    }

    val Crop: ImageVector by lazy {
        icon("Crop") {
            moveTo(17f, 15f); lineTo(19f, 15f); lineTo(19f, 7f)
            curveTo(19f, 5.9f, 18.1f, 5f, 17f, 5f); lineTo(9f, 5f); lineTo(9f, 7f)
            lineTo(17f, 7f); lineTo(17f, 15f); close()
            moveTo(7f, 17f); lineTo(7f, 1f); lineTo(5f, 1f); lineTo(5f, 5f)
            lineTo(1f, 5f); lineTo(1f, 7f); lineTo(5f, 7f); lineTo(5f, 17f)
            curveTo(5f, 18.1f, 5.9f, 19f, 7f, 19f); lineTo(17f, 19f)
            lineTo(17f, 23f); lineTo(19f, 23f); lineTo(19f, 19f); lineTo(23f, 19f)
            lineTo(23f, 17f); lineTo(7f, 17f); close()
        }
    }

    val FolderOpen: ImageVector by lazy {
        icon("FolderOpen") {
            moveTo(20f, 6f); lineTo(12f, 6f); lineTo(10f, 4f); lineTo(4f, 4f)
            curveTo(2.9f, 4f, 2.01f, 4.9f, 2.01f, 6f); lineTo(2f, 18f)
            curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f); lineTo(20f, 20f)
            curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f); lineTo(22f, 8f)
            curveTo(22f, 6.9f, 21.1f, 6f, 20f, 6f); close()
            moveTo(20f, 18f); lineTo(4f, 18f); lineTo(4f, 8f); lineTo(20f, 8f); lineTo(20f, 18f); close()
        }
    }

    val RotateRight: ImageVector by lazy {
        icon("RotateRight") {
            moveTo(15.55f, 5.55f); lineTo(11f, 1f); lineTo(11f, 4.07f)
            curveTo(7.06f, 4.56f, 4f, 7.92f, 4f, 12f); curveTo(4f, 16.08f, 7.05f, 19.44f, 11f, 19.93f)
            lineTo(11f, 17.91f); curveTo(8.16f, 17.43f, 6f, 14.97f, 6f, 12f)
            curveTo(6f, 9.03f, 8.16f, 6.57f, 11f, 6.09f); lineTo(11f, 10f); lineTo(15.55f, 5.55f); close()
            moveTo(19.93f, 11f); curveTo(19.76f, 9.61f, 19.21f, 8.3f, 18.31f, 7.16f)
            lineTo(16.89f, 8.59f); curveTo(17.45f, 9.35f, 17.81f, 10.15f, 17.92f, 11f)
            lineTo(19.93f, 11f); close()
            moveTo(13f, 17.91f); lineTo(13f, 19.93f)
            curveTo(14.39f, 19.76f, 15.7f, 19.2f, 16.84f, 18.31f)
            lineTo(15.41f, 16.89f); curveTo(14.66f, 17.45f, 13.86f, 17.8f, 13f, 17.91f); close()
            moveTo(16.89f, 15.41f); lineTo(18.31f, 16.84f)
            curveTo(19.21f, 15.7f, 19.77f, 14.39f, 19.93f, 13f)
            lineTo(17.92f, 13f); curveTo(17.81f, 13.85f, 17.45f, 14.66f, 16.89f, 15.41f); close()
        }
    }

    val AutoFixHigh: ImageVector by lazy {
        icon("AutoFixHigh") {
            moveTo(7.5f, 5.6f); lineTo(10f, 7f); lineTo(8.6f, 4.5f); lineTo(10f, 2f)
            lineTo(7.5f, 3.4f); lineTo(5f, 2f); lineTo(6.4f, 4.5f); lineTo(5f, 7f); lineTo(7.5f, 5.6f); close()
            moveTo(19.5f, 15.4f); lineTo(17f, 14f); lineTo(18.4f, 16.5f); lineTo(17f, 19f)
            lineTo(19.5f, 17.6f); lineTo(22f, 19f); lineTo(20.6f, 16.5f); lineTo(22f, 14f); lineTo(19.5f, 15.4f); close()
            moveTo(22f, 2f); lineTo(19.5f, 3.4f); lineTo(17f, 2f); lineTo(18.4f, 4.5f)
            lineTo(17f, 7f); lineTo(19.5f, 5.6f); lineTo(22f, 7f); lineTo(20.6f, 4.5f); lineTo(22f, 2f); close()
            moveTo(14.37f, 7.29f); curveTo(13.98f, 6.9f, 13.35f, 6.9f, 12.96f, 7.29f)
            lineTo(1.29f, 18.96f); curveTo(0.9f, 19.35f, 0.9f, 19.98f, 1.29f, 20.37f)
            lineTo(3.63f, 22.71f); curveTo(4.02f, 23.1f, 4.65f, 23.1f, 5.04f, 22.71f)
            lineTo(16.7f, 11.05f); curveTo(17.1f, 10.65f, 17.1f, 10.02f, 16.71f, 9.63f)
            lineTo(14.37f, 7.29f); close()
            moveTo(13.34f, 12.78f); lineTo(11.22f, 10.66f); lineTo(13.66f, 8.22f)
            lineTo(15.78f, 10.34f); lineTo(13.34f, 12.78f); close()
        }
    }
}
