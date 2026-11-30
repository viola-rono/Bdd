package com.telefam.company.app.ui.chat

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

val PRIMARY_REACTION_KEYS: List<String> = listOf(
    "heart",
    "thumbs_up",
    "thumbs_down",
    "fire",
    "heart_face",
    "clap",
    "grin"
)

val EXTENDED_REACTION_KEYS: List<String> = listOf(
    "laugh_cry",
    "wow",
    "sad",
    "angry",
    "sparkles",
    "hundred",
    "party"
)

@Composable
fun LucideForwardArrowIcon(
    tint: Color,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.088f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(w * 0.62f, h * 0.24f)
            lineTo(w * 0.86f, h * 0.45f)
            lineTo(w * 0.62f, h * 0.66f)
            moveTo(w * 0.85f, h * 0.45f)
            lineTo(w * 0.36f, h * 0.45f)
            cubicTo(w * 0.20f, h * 0.45f, w * 0.14f, h * 0.56f, w * 0.14f, h * 0.76f)
        }
        drawPath(path, color = tint, style = stroke)
    }
}

@Composable
fun LucidePushPinIcon(
    tint: Color,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val body = Path().apply {
            moveTo(w * 0.54f, h * 0.14f)
            lineTo(w * 0.86f, h * 0.46f)
            lineTo(w * 0.75f, h * 0.56f)
            lineTo(w * 0.64f, h * 0.51f)
            lineTo(w * 0.50f, h * 0.68f)
            lineTo(w * 0.54f, h * 0.77f)
            lineTo(w * 0.23f, h * 0.46f)
            lineTo(w * 0.32f, h * 0.50f)
            lineTo(w * 0.49f, h * 0.36f)
            lineTo(w * 0.44f, h * 0.25f)
            close()
        }
        drawPath(body, color = tint, style = stroke)
        drawLine(
            color = tint,
            start = Offset(w * 0.38f, h * 0.62f),
            end = Offset(w * 0.16f, h * 0.84f),
            strokeWidth = w * 0.088f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun TelefamReactionArtwork(
    reactionKey: String,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        when (reactionKey.lowercase()) {
            "heart" -> {
                val heart = Path().apply {
                    moveTo(w * 0.50f, h * 0.86f)
                    cubicTo(w * 0.16f, h * 0.64f, w * 0.08f, h * 0.36f, w * 0.24f, h * 0.20f)
                    cubicTo(w * 0.35f, h * 0.10f, w * 0.47f, h * 0.17f, w * 0.50f, h * 0.27f)
                    cubicTo(w * 0.53f, h * 0.17f, w * 0.65f, h * 0.10f, w * 0.76f, h * 0.20f)
                    cubicTo(w * 0.92f, h * 0.36f, w * 0.84f, h * 0.64f, w * 0.50f, h * 0.86f)
                    close()
                }
                drawPath(
                    path = heart,
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFFFF4D58), Color(0xFFE01124), Color(0xFFB30A18))
                    )
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.38f),
                    radius = w * 0.09f,
                    center = Offset(w * 0.31f, h * 0.31f)
                )
            }

            "thumbs_up" -> {
                val cuff = Path().apply {
                    addRoundRect(
                        androidx.compose.ui.geometry.RoundRect(
                            left = w * 0.14f,
                            top = h * 0.44f,
                            right = w * 0.34f,
                            bottom = h * 0.84f,
                            cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
                        )
                    )
                }
                val hand = Path().apply {
                    moveTo(w * 0.32f, h * 0.46f)
                    lineTo(w * 0.48f, h * 0.18f)
                    cubicTo(w * 0.53f, h * 0.10f, w * 0.64f, h * 0.14f, w * 0.60f, h * 0.26f)
                    lineTo(w * 0.56f, h * 0.40f)
                    lineTo(w * 0.80f, h * 0.40f)
                    cubicTo(w * 0.88f, h * 0.40f, w * 0.90f, h * 0.50f, w * 0.83f, h * 0.52f)
                    cubicTo(w * 0.88f, h * 0.55f, w * 0.87f, h * 0.63f, w * 0.81f, h * 0.65f)
                    cubicTo(w * 0.85f, h * 0.68f, w * 0.83f, h * 0.75f, w * 0.77f, h * 0.76f)
                    cubicTo(w * 0.80f, h * 0.80f, w * 0.76f, h * 0.86f, w * 0.68f, h * 0.86f)
                    lineTo(w * 0.36f, h * 0.84f)
                    close()
                }
                drawPath(
                    hand,
                    brush = Brush.verticalGradient(listOf(Color(0xFFFFD84D), Color(0xFFF5A623)))
                )
                drawPath(cuff, color = Color(0xFFE08B17))
                drawLine(
                    color = Color(0xFFB76808).copy(alpha = 0.45f),
                    start = Offset(w * 0.60f, h * 0.52f),
                    end = Offset(w * 0.80f, h * 0.52f),
                    strokeWidth = w * 0.03f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color(0xFFB76808).copy(alpha = 0.45f),
                    start = Offset(w * 0.60f, h * 0.64f),
                    end = Offset(w * 0.79f, h * 0.64f),
                    strokeWidth = w * 0.03f,
                    cap = StrokeCap.Round
                )
            }

            "thumbs_down" -> {
                val cuff = Path().apply {
                    addRoundRect(
                        androidx.compose.ui.geometry.RoundRect(
                            left = w * 0.14f,
                            top = h * 0.16f,
                            right = w * 0.34f,
                            bottom = h * 0.56f,
                            cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
                        )
                    )
                }
                val hand = Path().apply {
                    moveTo(w * 0.32f, h * 0.54f)
                    lineTo(w * 0.48f, h * 0.82f)
                    cubicTo(w * 0.53f, h * 0.90f, w * 0.64f, h * 0.86f, w * 0.60f, h * 0.74f)
                    lineTo(w * 0.56f, h * 0.60f)
                    lineTo(w * 0.80f, h * 0.60f)
                    cubicTo(w * 0.88f, h * 0.60f, w * 0.90f, h * 0.50f, w * 0.83f, h * 0.48f)
                    cubicTo(w * 0.88f, h * 0.45f, w * 0.87f, h * 0.37f, w * 0.81f, h * 0.35f)
                    cubicTo(w * 0.85f, h * 0.32f, w * 0.83f, h * 0.25f, w * 0.77f, h * 0.24f)
                    cubicTo(w * 0.80f, h * 0.20f, w * 0.76f, h * 0.14f, w * 0.68f, h * 0.14f)
                    lineTo(w * 0.36f, h * 0.16f)
                    close()
                }
                drawPath(
                    hand,
                    brush = Brush.verticalGradient(listOf(Color(0xFFFFD84D), Color(0xFFF5A623)))
                )
                drawPath(cuff, color = Color(0xFFE08B17))
                drawLine(
                    color = Color(0xFFB76808).copy(alpha = 0.45f),
                    start = Offset(w * 0.60f, h * 0.48f),
                    end = Offset(w * 0.80f, h * 0.48f),
                    strokeWidth = w * 0.03f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color(0xFFB76808).copy(alpha = 0.45f),
                    start = Offset(w * 0.60f, h * 0.36f),
                    end = Offset(w * 0.79f, h * 0.36f),
                    strokeWidth = w * 0.03f,
                    cap = StrokeCap.Round
                )
            }

            "fire" -> {
                val outerFlame = Path().apply {
                    moveTo(w * 0.50f, h * 0.90f)
                    cubicTo(w * 0.18f, h * 0.86f, w * 0.14f, h * 0.52f, w * 0.34f, h * 0.34f)
                    cubicTo(w * 0.40f, h * 0.26f, w * 0.44f, h * 0.16f, w * 0.48f, h * 0.08f)
                    cubicTo(w * 0.64f, h * 0.20f, w * 0.68f, h * 0.36f, w * 0.64f, h * 0.44f)
                    cubicTo(w * 0.72f, h * 0.38f, w * 0.76f, h * 0.30f, w * 0.76f, h * 0.30f)
                    cubicTo(w * 0.88f, h * 0.52f, w * 0.82f, h * 0.86f, w * 0.50f, h * 0.90f)
                    close()
                }
                drawPath(
                    outerFlame,
                    brush = Brush.verticalGradient(listOf(Color(0xFFFF4B1F), Color(0xFFFF8C1A)))
                )
                val innerFlame = Path().apply {
                    moveTo(w * 0.50f, h * 0.86f)
                    cubicTo(w * 0.34f, h * 0.84f, w * 0.32f, h * 0.62f, w * 0.46f, h * 0.48f)
                    cubicTo(w * 0.52f, h * 0.42f, w * 0.54f, h * 0.35f, w * 0.54f, h * 0.35f)
                    cubicTo(w * 0.66f, h * 0.52f, w * 0.68f, h * 0.84f, w * 0.50f, h * 0.86f)
                    close()
                }
                drawPath(
                    innerFlame,
                    brush = Brush.verticalGradient(listOf(Color(0xFFFFEA61), Color(0xFFFFB703)))
                )
            }

            "heart_face" -> {
                drawCircle(
                    brush = Brush.verticalGradient(listOf(Color(0xFFFFE066), Color(0xFFF6A818))),
                    radius = w * 0.40f,
                    center = Offset(w * 0.50f, h * 0.52f)
                )
                drawCircle(
                    color = Color(0xFFFF7A6E).copy(alpha = 0.45f),
                    radius = w * 0.09f,
                    center = Offset(w * 0.28f, h * 0.58f)
                )
                drawCircle(
                    color = Color(0xFFFF7A6E).copy(alpha = 0.45f),
                    radius = w * 0.09f,
                    center = Offset(w * 0.72f, h * 0.58f)
                )
                val eyeStroke = Stroke(width = w * 0.055f, cap = StrokeCap.Round)
                drawArc(
                    color = Color(0xFF4A2B0C),
                    startAngle = 200f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(w * 0.28f, h * 0.42f),
                    size = Size(w * 0.14f, h * 0.10f),
                    style = eyeStroke
                )
                drawArc(
                    color = Color(0xFF4A2B0C),
                    startAngle = 200f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(w * 0.58f, h * 0.42f),
                    size = Size(w * 0.14f, h * 0.10f),
                    style = eyeStroke
                )
                drawArc(
                    color = Color(0xFF4A2B0C),
                    startAngle = 20f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(w * 0.36f, h * 0.54f),
                    size = Size(w * 0.28f, h * 0.18f),
                    style = eyeStroke
                )
                // Three small floating crimson hearts
                drawMiniHeart(Offset(w * 0.76f, h * 0.20f), w * 0.14f)
                drawMiniHeart(Offset(w * 0.24f, h * 0.70f), w * 0.13f)
                drawMiniHeart(Offset(w * 0.78f, h * 0.74f), w * 0.12f)
            }

            "clap" -> {
                val backHand = Path().apply {
                    moveTo(w * 0.26f, h * 0.76f)
                    lineTo(w * 0.18f, h * 0.44f)
                    lineTo(w * 0.36f, h * 0.22f)
                    lineTo(w * 0.56f, h * 0.50f)
                    lineTo(w * 0.44f, h * 0.84f)
                    close()
                }
                val frontHand = Path().apply {
                    moveTo(w * 0.34f, h * 0.82f)
                    lineTo(w * 0.28f, h * 0.50f)
                    lineTo(w * 0.48f, h * 0.26f)
                    lineTo(w * 0.72f, h * 0.54f)
                    lineTo(w * 0.58f, h * 0.86f)
                    close()
                }
                drawPath(backHand, color = Color(0xFFE59B1B))
                drawPath(
                    frontHand,
                    brush = Brush.verticalGradient(listOf(Color(0xFFFFDC52), Color(0xFFF6A818)))
                )
                val rayTint = Color(0xFFE2E8F0)
                drawLine(rayTint, Offset(w * 0.58f, h * 0.12f), Offset(w * 0.62f, h * 0.22f), strokeWidth = w * 0.055f, cap = StrokeCap.Round)
                drawLine(rayTint, Offset(w * 0.76f, h * 0.18f), Offset(w * 0.70f, h * 0.28f), strokeWidth = w * 0.055f, cap = StrokeCap.Round)
                drawLine(rayTint, Offset(w * 0.84f, h * 0.36f), Offset(w * 0.74f, h * 0.39f), strokeWidth = w * 0.055f, cap = StrokeCap.Round)
            }

            "grin" -> {
                drawCircle(
                    brush = Brush.verticalGradient(listOf(Color(0xFFFFE26A), Color(0xFFF5A623))),
                    radius = w * 0.42f,
                    center = Offset(w * 0.50f, h * 0.50f)
                )
                val eyeStroke = Stroke(width = w * 0.06f, cap = StrokeCap.Round)
                drawArc(
                    color = Color(0xFF4A2B0C),
                    startAngle = 195f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(w * 0.26f, h * 0.33f),
                    size = Size(w * 0.15f, h * 0.12f),
                    style = eyeStroke
                )
                drawArc(
                    color = Color(0xFF4A2B0C),
                    startAngle = 195f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(w * 0.59f, h * 0.33f),
                    size = Size(w * 0.15f, h * 0.12f),
                    style = eyeStroke
                )
                val smile = Path().apply {
                    moveTo(w * 0.25f, h * 0.55f)
                    lineTo(w * 0.75f, h * 0.55f)
                    cubicTo(w * 0.75f, h * 0.78f, w * 0.25f, h * 0.78f, w * 0.25f, h * 0.55f)
                    close()
                }
                drawPath(smile, color = Color.White)
                drawPath(smile, color = Color(0xFF4A2B0C), style = Stroke(width = w * 0.04f))
            }

            "laugh_cry" -> {
                drawCircle(
                    brush = Brush.verticalGradient(listOf(Color(0xFFFFE26A), Color(0xFFF5A623))),
                    radius = w * 0.42f,
                    center = Offset(w * 0.50f, h * 0.50f)
                )
                drawCircle(color = Color(0xFF38BDF8), radius = w * 0.11f, center = Offset(w * 0.18f, h * 0.56f))
                drawCircle(color = Color(0xFF38BDF8), radius = w * 0.11f, center = Offset(w * 0.82f, h * 0.56f))
                val smile = Path().apply {
                    moveTo(w * 0.27f, h * 0.56f)
                    lineTo(w * 0.73f, h * 0.56f)
                    cubicTo(w * 0.73f, h * 0.78f, w * 0.27f, h * 0.78f, w * 0.27f, h * 0.56f)
                    close()
                }
                drawPath(smile, color = Color.White)
                drawPath(smile, color = Color(0xFF4A2B0C), style = Stroke(width = w * 0.04f))
                drawLine(Color(0xFF4A2B0C), Offset(w * 0.26f, h * 0.38f), Offset(w * 0.40f, h * 0.42f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
                drawLine(Color(0xFF4A2B0C), Offset(w * 0.74f, h * 0.38f), Offset(w * 0.60f, h * 0.42f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
            }

            "wow" -> {
                drawCircle(
                    brush = Brush.verticalGradient(listOf(Color(0xFFFFE26A), Color(0xFFF5A623))),
                    radius = w * 0.42f,
                    center = Offset(w * 0.50f, h * 0.50f)
                )
                drawCircle(color = Color(0xFF4A2B0C), radius = w * 0.065f, center = Offset(w * 0.34f, h * 0.38f))
                drawCircle(color = Color(0xFF4A2B0C), radius = w * 0.065f, center = Offset(w * 0.66f, h * 0.38f))
                drawOval(
                    color = Color(0xFF4A2B0C),
                    topLeft = Offset(w * 0.38f, h * 0.54f),
                    size = Size(w * 0.24f, h * 0.26f)
                )
            }

            "sad" -> {
                drawCircle(
                    brush = Brush.verticalGradient(listOf(Color(0xFFFFE26A), Color(0xFFF5A623))),
                    radius = w * 0.42f,
                    center = Offset(w * 0.50f, h * 0.50f)
                )
                drawCircle(color = Color(0xFF4A2B0C), radius = w * 0.06f, center = Offset(w * 0.34f, h * 0.40f))
                drawCircle(color = Color(0xFF4A2B0C), radius = w * 0.06f, center = Offset(w * 0.66f, h * 0.40f))
                drawArc(
                    color = Color(0xFF4A2B0C),
                    startAngle = 200f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(w * 0.34f, h * 0.60f),
                    size = Size(w * 0.32f, h * 0.16f),
                    style = Stroke(width = w * 0.055f, cap = StrokeCap.Round)
                )
                drawCircle(color = Color(0xFF38BDF8), radius = w * 0.08f, center = Offset(w * 0.30f, h * 0.54f))
            }

            "angry" -> {
                drawCircle(
                    brush = Brush.verticalGradient(listOf(Color(0xFFFF6B4A), Color(0xFFD9261C))),
                    radius = w * 0.42f,
                    center = Offset(w * 0.50f, h * 0.50f)
                )
                drawLine(Color(0xFF4A120A), Offset(w * 0.26f, h * 0.34f), Offset(w * 0.42f, h * 0.42f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
                drawLine(Color(0xFF4A120A), Offset(w * 0.74f, h * 0.34f), Offset(w * 0.58f, h * 0.42f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
                drawArc(
                    color = Color(0xFF4A120A),
                    startAngle = 200f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(w * 0.34f, h * 0.60f),
                    size = Size(w * 0.32f, h * 0.14f),
                    style = Stroke(width = w * 0.055f, cap = StrokeCap.Round)
                )
            }

            "sparkles" -> {
                drawFourPointStar(Offset(w * 0.46f, h * 0.48f), w * 0.36f, Color(0xFFFFD84D))
                drawFourPointStar(Offset(w * 0.78f, h * 0.26f), w * 0.16f, Color(0xFFFFEC99))
                drawFourPointStar(Offset(w * 0.74f, h * 0.76f), w * 0.14f, Color(0xFFFBBF24))
            }

            "hundred" -> {
                val stroke = Stroke(width = w * 0.10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                drawLine(Color(0xFFE01124), Offset(w * 0.22f, h * 0.26f), Offset(w * 0.22f, h * 0.64f), strokeWidth = w * 0.10f, cap = StrokeCap.Round)
                drawOval(Color(0xFFE01124), topLeft = Offset(w * 0.34f, h * 0.26f), size = Size(w * 0.22f, h * 0.38f), style = stroke)
                drawOval(Color(0xFFE01124), topLeft = Offset(w * 0.64f, h * 0.26f), size = Size(w * 0.22f, h * 0.38f), style = stroke)
                drawLine(Color(0xFFE01124), Offset(w * 0.16f, h * 0.78f), Offset(w * 0.84f, h * 0.74f), strokeWidth = w * 0.07f, cap = StrokeCap.Round)
                drawLine(Color(0xFFE01124), Offset(w * 0.22f, h * 0.88f), Offset(w * 0.80f, h * 0.84f), strokeWidth = w * 0.07f, cap = StrokeCap.Round)
            }

            else -> {
                // "party"
                val cone = Path().apply {
                    moveTo(w * 0.16f, h * 0.84f)
                    lineTo(w * 0.34f, h * 0.34f)
                    lineTo(w * 0.66f, h * 0.66f)
                    close()
                }
                drawPath(cone, brush = Brush.linearGradient(listOf(Color(0xFFFFD166), Color(0xFFF77F00))))
                drawCircle(Color(0xFFE63946), radius = w * 0.07f, center = Offset(w * 0.72f, h * 0.24f))
                drawCircle(Color(0xFF38BDF8), radius = w * 0.06f, center = Offset(w * 0.54f, h * 0.22f))
                drawCircle(Color(0xFFA855F7), radius = w * 0.065f, center = Offset(w * 0.82f, h * 0.44f))
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMiniHeart(center: Offset, size: Float) {
    val half = size * 0.5f
    val path = Path().apply {
        moveTo(center.x, center.y + half * 0.9f)
        cubicTo(center.x - size, center.y + half * 0.2f, center.x - size, center.y - half * 0.6f, center.x, center.y - half * 0.15f)
        cubicTo(center.x + size, center.y - half * 0.6f, center.x + size, center.y + half * 0.2f, center.x, center.y + half * 0.9f)
        close()
    }
    drawPath(path, color = Color(0xFFE01124))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFourPointStar(
    center: Offset,
    radius: Float,
    color: Color
) {
    val inner = radius * 0.28f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + radius, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - radius, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
    drawPath(path, color = color)
}
