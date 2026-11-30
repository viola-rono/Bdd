package com.telefam.company.app.ui.auth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.telefam.company.app.ui.theme.TelefamColors

@Composable
fun TelefamTopWave(
    modifier: Modifier = Modifier,
    height: Dp = 92.dp
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(w, 0f)
            lineTo(w, h * 0.72f)
            cubicTo(
                w * 0.80f, h * 0.94f,
                w * 0.56f, h * 0.24f,
                w * 0.34f, h * 0.44f
            )
            cubicTo(
                w * 0.16f, h * 0.60f,
                w * 0.08f, h * 0.78f,
                0f, h * 0.62f
            )
            close()
        }
        drawPath(path = path, color = TelefamColors.CrimsonRed)
    }
}

@Composable
fun TelefamBottomWave(
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(140.dp)
    ) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(0f, h * 0.18f)
            cubicTo(
                w * 0.18f, h * 0.58f,
                w * 0.38f, h * 0.62f,
                w * 0.54f, h * 0.28f
            )
            cubicTo(
                w * 0.68f, h * 0.00f,
                w * 0.84f, h * 0.08f,
                w, h * 0.38f
            )
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(path = path, color = TelefamColors.CrimsonRed)
    }
}

@Composable
fun TelefamLogoBadge(
    contentDescriptionText: String,
    modifier: Modifier = Modifier,
    size: Dp = 72.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(TelefamColors.CrimsonRed)
            .semantics { contentDescription = contentDescriptionText },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize(0.62f)) {
            val w = this.size.width
            val h = this.size.height

            // Outer white paper plane pointing diagonally up-right
            val planePath = Path().apply {
                moveTo(w * 0.95f, h * 0.08f)
                lineTo(w * 0.04f, h * 0.46f)
                lineTo(w * 0.34f, h * 0.60f)
                lineTo(w * 0.82f, h * 0.21f)
                lineTo(w * 0.44f, h * 0.66f)
                lineTo(w * 0.72f, h * 0.94f)
                close()
            }
            drawPath(path = planePath, color = TelefamColors.PureWhite)

            // Center lower fold wing (subtle lighter triangle)
            val foldPath = Path().apply {
                moveTo(w * 0.34f, h * 0.60f)
                lineTo(w * 0.37f, h * 0.88f)
                lineTo(w * 0.52f, h * 0.73f)
                lineTo(w * 0.44f, h * 0.66f)
                close()
            }
            drawPath(path = foldPath, color = Color(0xFFF3F4F6))
        }
    }
}

@Composable
fun GoogleGIcon(
    contentDescriptionText: String,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = contentDescriptionText }
    ) {
        val strokeWidth = this.size.width * 0.21f
        val inset = strokeWidth / 2f
        val arcSize = Size(this.size.width - strokeWidth, this.size.height - strokeWidth)
        val topLeft = Offset(inset, inset)

        // Blue right-bottom arc
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -15f,
            sweepAngle = 72f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Green bottom arc
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 55f,
            sweepAngle = 92f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Yellow left arc
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 145f,
            sweepAngle = 68f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Red top arc
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = 212f,
            sweepAngle = 104f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Horizontal blue bar
        val barY = this.size.height / 2f
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(this.size.width * 0.50f, barY),
            end = Offset(this.size.width - inset * 0.4f, barY),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Butt
        )
    }
}
