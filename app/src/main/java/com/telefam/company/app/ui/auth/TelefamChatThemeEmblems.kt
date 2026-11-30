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
import com.telefam.company.app.data.repository.TelefamChatThemeId

/**
 * 3D-shaded vector emblems rendered directly on Canvas for all 9 chat themes
 * (matching the 9 theme slots in Image 2 with zero Unicode emojis).
 */
@Composable
fun TelefamThemeEmblem3D(
    themeId: TelefamChatThemeId,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        when (themeId) {
            TelefamChatThemeId.CLASSIC_HOME -> {
                // 3D Cozy House
                drawOval(Color.Black.copy(alpha = 0.25f), Offset(w * 0.14f, h * 0.82f), Size(w * 0.72f, h * 0.12f))
                // Chimney
                drawRect(Color(0xFF9E3A2D), Offset(w * 0.64f, h * 0.16f), Size(w * 0.12f, h * 0.24f))
                // House body
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(Color(0xFFFFF8EE), Color(0xFFE5D4C0))),
                    topLeft = Offset(w * 0.22f, h * 0.44f),
                    size = Size(w * 0.56f, h * 0.42f),
                    cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
                )
                // Terracotta pitched roof
                val roof = Path().apply {
                    moveTo(w * 0.12f, h * 0.48f)
                    lineTo(w * 0.50f, h * 0.14f)
                    lineTo(w * 0.88f, h * 0.48f)
                    close()
                }
                drawPath(
                    roof,
                    brush = Brush.verticalGradient(listOf(Color(0xFFE8563A), Color(0xFFB3321C)))
                )
                // Door & warm window
                drawRoundRect(Color(0xFF7D4325), Offset(w * 0.42f, h * 0.58f), Size(w * 0.16f, h * 0.28f), CornerRadius(3f, 3f))
                drawRoundRect(Color(0xFF8FD3F4), Offset(w * 0.27f, h * 0.55f), Size(w * 0.11f, h * 0.12f), CornerRadius(2f, 2f))
                drawCircle(Color(0xFF3EA854), radius = w * 0.09f, center = Offset(w * 0.22f, h * 0.80f))
            }

            TelefamChatThemeId.SPRING_MEADOW -> {
                // 3D Golden Chick
                drawOval(Color.Black.copy(alpha = 0.25f), Offset(w * 0.20f, h * 0.82f), Size(w * 0.60f, h * 0.11f))
                // Legs
                drawLine(Color(0xFFE67E00), Offset(w * 0.42f, h * 0.74f), Offset(w * 0.40f, h * 0.86f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
                drawLine(Color(0xFFE67E00), Offset(w * 0.58f, h * 0.74f), Offset(w * 0.60f, h * 0.86f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
                // Body sphere
                drawOval(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFFFFF066), Color(0xFFFFC107), Color(0xFFD98B00)),
                        center = Offset(w * 0.44f, h * 0.48f),
                        radius = w * 0.45f
                    ),
                    topLeft = Offset(w * 0.20f, h * 0.34f),
                    size = Size(w * 0.60f, h * 0.46f)
                )
                // Head
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFFFFF58A), Color(0xFFFFC812)),
                        center = Offset(w * 0.44f, h * 0.28f),
                        radius = w * 0.28f
                    ),
                    radius = w * 0.24f,
                    center = Offset(w * 0.50f, h * 0.34f)
                )
                // Wing & Beak & Eyes
                drawOval(Color(0xFFE5A400).copy(alpha = 0.65f), Offset(w * 0.52f, h * 0.48f), Size(w * 0.24f, h * 0.18f))
                val beak = Path().apply {
                    moveTo(w * 0.28f, h * 0.34f)
                    lineTo(w * 0.16f, h * 0.39f)
                    lineTo(w * 0.29f, h * 0.44f)
                    close()
                }
                drawPath(beak, Color(0xFFFF7A00))
                drawCircle(Color(0xFF1F2937), radius = w * 0.042f, center = Offset(w * 0.40f, h * 0.32f))
                drawCircle(Color.White, radius = w * 0.014f, center = Offset(w * 0.39f, h * 0.31f))
            }

            TelefamChatThemeId.WINTER_FROST -> {
                // 3D Winter Snowman
                drawOval(Color.Black.copy(alpha = 0.22f), Offset(w * 0.18f, h * 0.84f), Size(w * 0.64f, h * 0.10f))
                // Bottom & top snow spheres
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color.White, Color(0xFFCDE6F5)), center = Offset(w * 0.42f, h * 0.60f), radius = w * 0.32f),
                    radius = w * 0.24f,
                    center = Offset(w * 0.50f, h * 0.68f)
                )
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color.White, Color(0xFFD6ECF8)), center = Offset(w * 0.44f, h * 0.34f), radius = w * 0.24f),
                    radius = w * 0.18f,
                    center = Offset(w * 0.50f, h * 0.39f)
                )
                // Scarf
                drawRoundRect(Color(0xFFDC2626), Offset(w * 0.34f, h * 0.50f), Size(w * 0.32f, h * 0.08f), CornerRadius(6f, 6f))
                // Top hat
                drawRect(Color(0xFF1E293B), Offset(w * 0.36f, h * 0.10f), Size(w * 0.28f, h * 0.14f))
                drawRoundRect(Color(0xFF0F172A), Offset(w * 0.28f, h * 0.22f), Size(w * 0.44f, h * 0.06f), CornerRadius(4f, 4f))
                // Carrot nose & eyes
                val nose = Path().apply {
                    moveTo(w * 0.50f, h * 0.38f)
                    lineTo(w * 0.68f, h * 0.41f)
                    lineTo(w * 0.50f, h * 0.43f)
                    close()
                }
                drawPath(nose, Color(0xFFFF7A00))
                drawCircle(Color(0xFF0F172A), radius = w * 0.028f, center = Offset(w * 0.43f, h * 0.35f))
                drawCircle(Color(0xFF0F172A), radius = w * 0.028f, center = Offset(w * 0.55f, h * 0.35f))
            }

            TelefamChatThemeId.OCEAN_REEF -> {
                // 3D Faceted Diamond
                val crown = Path().apply {
                    moveTo(w * 0.26f, h * 0.20f)
                    lineTo(w * 0.74f, h * 0.20f)
                    lineTo(w * 0.90f, h * 0.42f)
                    lineTo(w * 0.10f, h * 0.42f)
                    close()
                }
                drawPath(crown, brush = Brush.horizontalGradient(listOf(Color(0xFFA5F3FC), Color(0xFF38BDF8), Color(0xFF7DD3FC))))
                val pavilion = Path().apply {
                    moveTo(w * 0.10f, h * 0.42f)
                    lineTo(w * 0.90f, h * 0.42f)
                    lineTo(w * 0.50f, h * 0.86f)
                    close()
                }
                drawPath(pavilion, brush = Brush.verticalGradient(listOf(Color(0xFF0EA5E9), Color(0xFF0369A1))))
                val centerFacet = Path().apply {
                    moveTo(w * 0.34f, h * 0.42f)
                    lineTo(w * 0.66f, h * 0.42f)
                    lineTo(w * 0.50f, h * 0.86f)
                    close()
                }
                drawPath(centerFacet, brush = Brush.verticalGradient(listOf(Color(0xFF7DD3FC), Color(0xFF0284C7))))
                drawLine(Color.White.copy(alpha = 0.65f), Offset(w * 0.26f, h * 0.20f), Offset(w * 0.34f, h * 0.42f), strokeWidth = w * 0.025f)
                drawLine(Color.White.copy(alpha = 0.65f), Offset(w * 0.74f, h * 0.20f), Offset(w * 0.66f, h * 0.42f), strokeWidth = w * 0.025f)
            }

            TelefamChatThemeId.SCHOLAR_CHALK -> {
                // 3D Scholar Mortarboard & Glasses Emblem (no emoji)
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(Color(0xFF2E6B5E), Color(0xFF19423A))),
                    topLeft = Offset(w * 0.14f, h * 0.36f),
                    size = Size(w * 0.72f, h * 0.50f),
                    cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
                )
                val cap = Path().apply {
                    moveTo(w * 0.50f, h * 0.10f)
                    lineTo(w * 0.88f, h * 0.28f)
                    lineTo(w * 0.50f, h * 0.44f)
                    lineTo(w * 0.12f, h * 0.28f)
                    close()
                }
                drawPath(cap, brush = Brush.linearGradient(listOf(Color(0xFF475569), Color(0xFF1E293B))))
                drawLine(Color(0xFFFACC15), Offset(w * 0.80f, h * 0.30f), Offset(w * 0.80f, h * 0.52f), strokeWidth = w * 0.045f, cap = StrokeCap.Round)
                // White glasses highlight on emerald card
                val stroke = Stroke(width = w * 0.055f)
                drawCircle(Color.White, radius = w * 0.12f, center = Offset(w * 0.36f, h * 0.62f), style = stroke)
                drawCircle(Color.White, radius = w * 0.12f, center = Offset(w * 0.64f, h * 0.62f), style = stroke)
                drawLine(Color.White, Offset(w * 0.48f, h * 0.62f), Offset(w * 0.52f, h * 0.62f), strokeWidth = w * 0.05f)
            }

            TelefamChatThemeId.DUSK_BLOSSOM -> {
                // 3D Rose Tulip
                drawLine(Color(0xFF22C55E), Offset(w * 0.50f, h * 0.50f), Offset(w * 0.50f, h * 0.88f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
                val leftLeaf = Path().apply {
                    moveTo(w * 0.50f, h * 0.84f)
                    quadraticTo(w * 0.20f, h * 0.72f, w * 0.24f, h * 0.54f)
                    quadraticTo(w * 0.44f, h * 0.64f, w * 0.50f, h * 0.84f)
                }
                drawPath(leftLeaf, brush = Brush.verticalGradient(listOf(Color(0xFF4ADE80), Color(0xFF15803D))))
                val cup = Path().apply {
                    moveTo(w * 0.26f, h * 0.24f)
                    cubicTo(w * 0.24f, h * 0.54f, w * 0.38f, h * 0.58f, w * 0.50f, h * 0.58f)
                    cubicTo(w * 0.62f, h * 0.58f, w * 0.76f, h * 0.54f, w * 0.74f, h * 0.24f)
                    lineTo(w * 0.60f, h * 0.34f)
                    lineTo(w * 0.50f, h * 0.14f)
                    lineTo(w * 0.40f, h * 0.34f)
                    close()
                }
                drawPath(cup, brush = Brush.verticalGradient(listOf(Color(0xFFFF7CA8), Color(0xFFDB2777), Color(0xFF9D174D))))
            }

            TelefamChatThemeId.VELVET_NEON -> {
                // 3D Glossy Violet Heart
                val heart = Path().apply {
                    moveTo(w * 0.50f, h * 0.84f)
                    cubicTo(w * 0.14f, h * 0.60f, w * 0.08f, h * 0.32f, w * 0.26f, h * 0.20f)
                    cubicTo(w * 0.38f, h * 0.14f, w * 0.48f, h * 0.24f, w * 0.50f, h * 0.32f)
                    cubicTo(w * 0.52f, h * 0.24f, w * 0.62f, h * 0.14f, w * 0.74f, h * 0.20f)
                    cubicTo(w * 0.92f, h * 0.32f, w * 0.86f, h * 0.60f, w * 0.50f, h * 0.84f)
                    close()
                }
                drawPath(
                    heart,
                    brush = Brush.radialGradient(
                        listOf(Color(0xFFD8B4FE), Color(0xFF9333EA), Color(0xFF581C87)),
                        center = Offset(w * 0.36f, h * 0.32f),
                        radius = w * 0.65f
                    )
                )
                drawCircle(Color.White.copy(alpha = 0.45f), radius = w * 0.08f, center = Offset(w * 0.32f, h * 0.32f))
            }

            TelefamChatThemeId.FESTIVE_HEARTH -> {
                // 3D Evergreen Holiday Tree
                drawRect(Color(0xFF78350F), Offset(w * 0.43f, h * 0.72f), Size(w * 0.14f, h * 0.16f))
                val tier3 = Path().apply {
                    moveTo(w * 0.50f, h * 0.40f)
                    lineTo(w * 0.84f, h * 0.74f)
                    lineTo(w * 0.16f, h * 0.74f)
                    close()
                }
                val tier2 = Path().apply {
                    moveTo(w * 0.50f, h * 0.26f)
                    lineTo(w * 0.76f, h * 0.54f)
                    lineTo(w * 0.24f, h * 0.54f)
                    close()
                }
                val tier1 = Path().apply {
                    moveTo(w * 0.50f, h * 0.16f)
                    lineTo(w * 0.68f, h * 0.38f)
                    lineTo(w * 0.32f, h * 0.38f)
                    close()
                }
                val pineBrush = Brush.verticalGradient(listOf(Color(0xFF4ADE80), Color(0xFF15803D)))
                drawPath(tier3, pineBrush)
                drawPath(tier2, pineBrush)
                drawPath(tier1, pineBrush)
                // Star & ruby/gold ornaments
                drawCircle(Color(0xFFFACC15), radius = w * 0.08f, center = Offset(w * 0.50f, h * 0.14f))
                drawCircle(Color(0xFFEF4444), radius = w * 0.045f, center = Offset(w * 0.42f, h * 0.48f))
                drawCircle(Color(0xFFFBBF24), radius = w * 0.045f, center = Offset(w * 0.58f, h * 0.62f))
                drawCircle(Color(0xFFEF4444), radius = w * 0.045f, center = Offset(w * 0.38f, h * 0.66f))
            }

            TelefamChatThemeId.RETRO_ARCADE -> {
                // 3D Retro Gamepad Controller
                val pad = Path().apply {
                    moveTo(w * 0.24f, h * 0.34f)
                    lineTo(w * 0.76f, h * 0.34f)
                    cubicTo(w * 0.88f, h * 0.34f, w * 0.92f, h * 0.68f, w * 0.80f, h * 0.74f)
                    cubicTo(w * 0.72f, h * 0.76f, w * 0.66f, h * 0.62f, w * 0.60f, h * 0.62f)
                    lineTo(w * 0.40f, h * 0.62f)
                    cubicTo(w * 0.34f, h * 0.62f, w * 0.28f, h * 0.76f, w * 0.20f, h * 0.74f)
                    cubicTo(w * 0.08f, h * 0.68f, w * 0.12f, h * 0.34f, w * 0.24f, h * 0.34f)
                    close()
                }
                drawPath(
                    pad,
                    brush = Brush.verticalGradient(listOf(Color(0xFF4B5563), Color(0xFF1F2937)))
                )
                // D-pad
                drawLine(Color(0xFFE5E7EB), Offset(w * 0.24f, h * 0.48f), Offset(w * 0.38f, h * 0.48f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
                drawLine(Color(0xFFE5E7EB), Offset(w * 0.31f, h * 0.41f), Offset(w * 0.31f, h * 0.55f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
                // Glossy arcade buttons
                drawCircle(Color(0xFFF97316), radius = w * 0.045f, center = Offset(w * 0.68f, h * 0.42f))
                drawCircle(Color(0xFFEF4444), radius = w * 0.045f, center = Offset(w * 0.76f, h * 0.50f))
                drawCircle(Color(0xFF38BDF8), radius = w * 0.045f, center = Offset(w * 0.60f, h * 0.50f))
                drawCircle(Color(0xFF22C55E), radius = w * 0.045f, center = Offset(w * 0.68f, h * 0.57f))
            }
        }
    }
}
