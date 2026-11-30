package com.telefam.company.app.ui.auth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Custom 3D-material and Lucide-inspired vector icons matching Image 1 & 2
 * without relying on any Unicode emojis.
 */

@Composable
fun LucideShieldLock3DIcon(
    modifier: Modifier = Modifier,
    size: Dp = 42.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        // 3D Crimson Shield silhouette with top-left highlight & deep crimson bottom
        val shield = Path().apply {
            moveTo(w * 0.50f, h * 0.06f)
            lineTo(w * 0.88f, h * 0.20f)
            cubicTo(w * 0.88f, h * 0.56f, w * 0.72f, h * 0.82f, w * 0.50f, h * 0.94f)
            cubicTo(w * 0.28f, h * 0.82f, w * 0.12f, h * 0.56f, w * 0.12f, h * 0.20f)
            close()
        }
        drawPath(
            path = shield,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFEF2323), Color(0xFFB30007)),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            )
        )
        // Specular rim on left edge
        drawPath(
            path = shield,
            color = Color.White.copy(alpha = 0.25f),
            style = Stroke(width = w * 0.03f)
        )

        // Crisp white padlock inside shield
        val shackleStroke = w * 0.075f
        drawArc(
            color = Color.White,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.37f, h * 0.32f),
            size = Size(w * 0.26f, h * 0.24f),
            style = Stroke(width = shackleStroke, cap = StrokeCap.Round)
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.32f, h * 0.44f),
            size = Size(w * 0.36f, h * 0.27f),
            cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
        )
        drawCircle(
            color = Color(0xFFD60808),
            radius = w * 0.042f,
            center = Offset(w * 0.50f, h * 0.57f)
        )
    }
}

@Composable
fun LucideHeaderLockIcon(
    tint: Color = Color.White,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawArc(
            color = tint,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.28f, h * 0.14f),
            size = Size(w * 0.44f, h * 0.40f),
            style = Stroke(width = w * 0.11f, cap = StrokeCap.Round)
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.18f, h * 0.40f),
            size = Size(w * 0.64f, h * 0.48f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
        )
        drawCircle(
            color = Color(0xFF9E0606),
            radius = w * 0.075f,
            center = Offset(w * 0.50f, h * 0.63f)
        )
    }
}

@Composable
fun LucideCamera3DIcon(modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        // Top viewfinder hump
        val topHump = Path().apply {
            moveTo(w * 0.32f, h * 0.28f)
            lineTo(w * 0.39f, h * 0.16f)
            lineTo(w * 0.61f, h * 0.16f)
            lineTo(w * 0.68f, h * 0.28f)
            close()
        }
        drawPath(topHump, color = Color(0xFFDC0000))
        // 3D Camera body
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFFFF2424), Color(0xFFCC0000))),
            topLeft = Offset(w * 0.08f, h * 0.26f),
            size = Size(w * 0.84f, h * 0.58f),
            cornerRadius = CornerRadius(w * 0.16f, w * 0.16f)
        )
        // Outer white ring lens
        drawCircle(
            color = Color.White,
            radius = w * 0.18f,
            center = Offset(w * 0.50f, h * 0.55f),
            style = Stroke(width = w * 0.09f)
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.85f),
            radius = w * 0.055f,
            center = Offset(w * 0.50f, h * 0.55f)
        )
    }
}

@Composable
fun LucideOnlineOrb3DIcon(modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val r = w * 0.40f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF56FF56), Color(0xFF00C900), Color(0xFF009A00)),
                center = Offset(w * 0.38f, w * 0.34f),
                radius = r * 1.4f
            ),
            radius = r,
            center = Offset(w * 0.50f, w * 0.50f)
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.35f),
            radius = r * 0.26f,
            center = Offset(w * 0.38f, w * 0.35f)
        )
    }
}

@Composable
fun LucideTypingBubble3DIcon(modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val bubble = Path().apply {
            moveTo(w * 0.18f, h * 0.18f)
            lineTo(w * 0.82f, h * 0.18f)
            cubicTo(w * 0.90f, h * 0.18f, w * 0.92f, h * 0.22f, w * 0.92f, h * 0.30f)
            lineTo(w * 0.92f, h * 0.64f)
            cubicTo(w * 0.92f, h * 0.72f, w * 0.88f, h * 0.76f, w * 0.80f, h * 0.76f)
            lineTo(w * 0.34f, h * 0.76f)
            lineTo(w * 0.16f, h * 0.90f)
            lineTo(w * 0.20f, h * 0.76f)
            lineTo(w * 0.18f, h * 0.76f)
            cubicTo(w * 0.10f, h * 0.76f, w * 0.08f, h * 0.72f, w * 0.08f, h * 0.64f)
            lineTo(w * 0.08f, h * 0.30f)
            cubicTo(w * 0.08f, h * 0.22f, w * 0.10f, h * 0.18f, w * 0.18f, h * 0.18f)
            close()
        }
        drawPath(
            path = bubble,
            brush = Brush.verticalGradient(listOf(Color(0xFF289BFF), Color(0xFF006AE6)))
        )
        val dotY = h * 0.47f
        val dotR = w * 0.055f
        drawCircle(Color.White, radius = dotR, center = Offset(w * 0.32f, dotY))
        drawCircle(Color.White, radius = dotR, center = Offset(w * 0.50f, dotY))
        drawCircle(Color.White, radius = dotR, center = Offset(w * 0.68f, dotY))
    }
}

@Composable
fun LucideDoubleCheckIcon(
    tint: Color = Color(0xFF007BFF),
    modifier: Modifier = Modifier,
    size: Dp = 24.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.105f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val check1 = Path().apply {
            moveTo(w * 0.10f, h * 0.54f)
            lineTo(w * 0.30f, h * 0.73f)
            lineTo(w * 0.64f, h * 0.30f)
        }
        val check2 = Path().apply {
            moveTo(w * 0.38f, h * 0.56f)
            lineTo(w * 0.54f, h * 0.73f)
            lineTo(w * 0.90f, h * 0.28f)
        }
        drawPath(check1, color = tint, style = stroke)
        drawPath(check2, color = tint, style = stroke)
    }
}

@Composable
fun LucideForwardArrow3DIcon(modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.56f, h * 0.16f)
            lineTo(w * 0.92f, h * 0.48f)
            lineTo(w * 0.56f, h * 0.78f)
            lineTo(w * 0.56f, h * 0.58f)
            cubicTo(w * 0.34f, h * 0.58f, w * 0.20f, h * 0.68f, w * 0.10f, h * 0.84f)
            cubicTo(w * 0.12f, h * 0.52f, w * 0.28f, h * 0.36f, w * 0.56f, h * 0.35f)
            close()
        }
        drawPath(
            path = path,
            brush = Brush.verticalGradient(listOf(Color(0xFFFF2424), Color(0xFFC80000)))
        )
    }
}

@Composable
fun LucideCopyDocsIcon(modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val backDoc = Path().apply {
            moveTo(w * 0.22f, h * 0.68f)
            lineTo(w * 0.22f, h * 0.18f)
            lineTo(w * 0.64f, h * 0.18f)
        }
        drawPath(backDoc, color = Color(0xFF9300F5), style = stroke)
        drawRoundRect(
            color = Color(0xFF8300E0),
            topLeft = Offset(w * 0.36f, h * 0.30f),
            size = Size(w * 0.48f, h * 0.56f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = stroke
        )
    }
}

@Composable
fun LucideSaveDownloadIcon(modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val arrow = Path().apply {
            moveTo(w * 0.50f, h * 0.16f)
            lineTo(w * 0.50f, h * 0.60f)
            moveTo(w * 0.32f, h * 0.44f)
            lineTo(w * 0.50f, h * 0.62f)
            lineTo(w * 0.68f, h * 0.44f)
        }
        val tray = Path().apply {
            moveTo(w * 0.16f, h * 0.62f)
            lineTo(w * 0.16f, h * 0.80f)
            lineTo(w * 0.84f, h * 0.80f)
            lineTo(w * 0.84f, h * 0.62f)
        }
        drawPath(arrow, color = Color(0xFF00AA3D), style = stroke)
        drawPath(tray, color = Color(0xFF00AA3D), style = stroke)
    }
}

@Composable
fun LucideEnvelope3DIcon(modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFFFF951A), Color(0xFFE66A00))),
            topLeft = Offset(w * 0.10f, h * 0.22f),
            size = Size(w * 0.80f, h * 0.56f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
        )
        val flap = Path().apply {
            moveTo(w * 0.16f, h * 0.30f)
            lineTo(w * 0.50f, h * 0.56f)
            lineTo(w * 0.84f, h * 0.30f)
        }
        drawPath(
            path = flap,
            color = Color.White,
            style = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun LucidePhoneCall3DIcon(modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val phone = Path().apply {
            moveTo(w * 0.26f, h * 0.14f)
            cubicTo(w * 0.16f, h * 0.14f, w * 0.12f, h * 0.24f, w * 0.16f, h * 0.38f)
            cubicTo(w * 0.24f, h * 0.64f, w * 0.42f, h * 0.80f, w * 0.68f, h * 0.86f)
            cubicTo(w * 0.80f, h * 0.88f, w * 0.88f, h * 0.80f, w * 0.86f, h * 0.70f)
            lineTo(w * 0.72f, h * 0.62f)
            cubicTo(w * 0.66f, h * 0.58f, w * 0.60f, h * 0.62f, w * 0.55f, h * 0.64f)
            cubicTo(w * 0.46f, h * 0.60f, w * 0.38f, h * 0.52f, w * 0.35f, h * 0.44f)
            cubicTo(w * 0.37f, h * 0.38f, w * 0.40f, h * 0.32f, w * 0.36f, h * 0.26f)
            close()
        }
        drawPath(
            path = phone,
            brush = Brush.linearGradient(listOf(Color(0xFF00C246), Color(0xFF008F33)))
        )
    }
}

@Composable
fun LucidePaletteIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawCircle(
            color = tint,
            radius = w * 0.40f,
            center = Offset(w * 0.50f, h * 0.50f),
            style = Stroke(width = w * 0.09f)
        )
        drawCircle(tint, radius = w * 0.07f, center = Offset(w * 0.36f, h * 0.40f))
        drawCircle(tint, radius = w * 0.07f, center = Offset(w * 0.54f, h * 0.34f))
        drawCircle(tint, radius = w * 0.07f, center = Offset(w * 0.65f, h * 0.48f))
        drawCircle(tint, radius = w * 0.085f, center = Offset(w * 0.46f, h * 0.64f))
    }
}
