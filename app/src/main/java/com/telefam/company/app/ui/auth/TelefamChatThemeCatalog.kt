package com.telefam.company.app.ui.auth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.telefam.company.app.data.repository.TelefamChatThemeId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class ChatThemePalette(
    val bgTop: Color,
    val bgBottom: Color,
    val doodleStroke: Color,
    val outgoingStart: Color,
    val outgoingEnd: Color,
    val outgoingText: Color,
    val incomingBg: Color,
    val incomingText: Color,
    val incomingNameAccent: Color,
    val incomingTimeText: Color,
    val outgoingTimeText: Color,
    val selectionBorder: Color
)

object TelefamChatThemeCatalog {
    fun paletteFor(id: TelefamChatThemeId, isDark: Boolean): ChatThemePalette = when (id) {
        TelefamChatThemeId.CLASSIC_HOME -> if (isDark) {
            ChatThemePalette(
                bgTop = Color(0xFF0E1721),
                bgBottom = Color(0xFF14212F),
                doodleStroke = Color(0xFF283A4E),
                outgoingStart = Color(0xFF2B88DF),
                outgoingEnd = Color(0xFF3A9BF5),
                outgoingText = Color.White,
                incomingBg = Color(0xFF28333F),
                incomingText = Color(0xFFF3F4F6),
                incomingNameAccent = Color(0xFF4EC2B4),
                incomingTimeText = Color(0xFF9CA3AF),
                outgoingTimeText = Color(0xFFD6EAFF),
                selectionBorder = Color(0xFF3B9BF4)
            )
        } else {
            ChatThemePalette(
                bgTop = Color(0xFFEAF3FC),
                bgBottom = Color(0xFFD9EAF9),
                doodleStroke = Color(0xFFB5CEE6),
                outgoingStart = Color(0xFF2882D8),
                outgoingEnd = Color(0xFF3E9CF5),
                outgoingText = Color.White,
                incomingBg = Color(0xFFFFFFFF),
                incomingText = Color(0xFF18222C),
                incomingNameAccent = Color(0xFF0E8E82),
                incomingTimeText = Color(0xFF6B7280),
                outgoingTimeText = Color(0xFFE2F0FF),
                selectionBorder = Color(0xFF2B88DF)
            )
        }

        TelefamChatThemeId.SPRING_MEADOW -> if (isDark) {
            ChatThemePalette(
                bgTop = Color(0xFF0A140D),
                bgBottom = Color(0xFF122116),
                doodleStroke = Color(0xFF486F45),
                outgoingStart = Color(0xFF4D8969),
                outgoingEnd = Color(0xFF69A479),
                outgoingText = Color.White,
                incomingBg = Color(0xFF2E382E),
                incomingText = Color(0xFFF3F4F6),
                incomingNameAccent = Color(0xFF8CD69B),
                incomingTimeText = Color(0xFF9CA3AF),
                outgoingTimeText = Color(0xFFDDF5E3),
                selectionBorder = Color(0xFF6AA57B)
            )
        } else {
            ChatThemePalette(
                bgTop = Color(0xFFEDF7EE),
                bgBottom = Color(0xFFDDF0DF),
                doodleStroke = Color(0xFFA2CFA6),
                outgoingStart = Color(0xFF478561),
                outgoingEnd = Color(0xFF64A173),
                outgoingText = Color.White,
                incomingBg = Color(0xFFFFFFFF),
                incomingText = Color(0xFF1A241B),
                incomingNameAccent = Color(0xFF2F7D4C),
                incomingTimeText = Color(0xFF6B7280),
                outgoingTimeText = Color(0xFFE6F7EA),
                selectionBorder = Color(0xFF4D8969)
            )
        }

        TelefamChatThemeId.WINTER_FROST -> if (isDark) {
            ChatThemePalette(
                bgTop = Color(0xFF081017),
                bgBottom = Color(0xFF0E1B26),
                doodleStroke = Color(0xFF337094),
                outgoingStart = Color(0xFF4985AE),
                outgoingEnd = Color(0xFF61A4C8),
                outgoingText = Color.White,
                incomingBg = Color(0xFF27323C),
                incomingText = Color(0xFFF3F4F6),
                incomingNameAccent = Color(0xFF72C9EE),
                incomingTimeText = Color(0xFF9CA3AF),
                outgoingTimeText = Color(0xFFDFF2FC),
                selectionBorder = Color(0xFF5FA2C7)
            )
        } else {
            ChatThemePalette(
                bgTop = Color(0xFFEAF6FC),
                bgBottom = Color(0xFFD7ECF7),
                doodleStroke = Color(0xFF99CAE2),
                outgoingStart = Color(0xFF397CA8),
                outgoingEnd = Color(0xFF569EC4),
                outgoingText = Color.White,
                incomingBg = Color(0xFFFFFFFF),
                incomingText = Color(0xFF16222B),
                incomingNameAccent = Color(0xFF216E9A),
                incomingTimeText = Color(0xFF6B7280),
                outgoingTimeText = Color(0xFFE5F4FC),
                selectionBorder = Color(0xFF4985AE)
            )
        }

        TelefamChatThemeId.OCEAN_REEF -> if (isDark) {
            ChatThemePalette(
                bgTop = Color(0xFF080F15),
                bgBottom = Color(0xFF0E1B24),
                doodleStroke = Color(0xFF335C73),
                outgoingStart = Color(0xFF448CA6),
                outgoingEnd = Color(0xFF4DB3B6),
                outgoingText = Color.White,
                incomingBg = Color(0xFF2D2E39),
                incomingText = Color(0xFFF3F4F6),
                incomingNameAccent = Color(0xFF5ED4D6),
                incomingTimeText = Color(0xFF9CA3AF),
                outgoingTimeText = Color(0xFFD9F7F8),
                selectionBorder = Color(0xFF4DB3B6)
            )
        } else {
            ChatThemePalette(
                bgTop = Color(0xFFE7F6F8),
                bgBottom = Color(0xFFD4EEF2),
                doodleStroke = Color(0xFF91C9D4),
                outgoingStart = Color(0xFF33839C),
                outgoingEnd = Color(0xFF40AAAE),
                outgoingText = Color.White,
                incomingBg = Color(0xFFFFFFFF),
                incomingText = Color(0xFF152226),
                incomingNameAccent = Color(0xFF1B7B80),
                incomingTimeText = Color(0xFF6B7280),
                outgoingTimeText = Color(0xFFE2F9FA),
                selectionBorder = Color(0xFF40AAAE)
            )
        }

        TelefamChatThemeId.SCHOLAR_CHALK -> if (isDark) {
            ChatThemePalette(
                bgTop = Color(0xFF0B1211),
                bgBottom = Color(0xFF121E1C),
                doodleStroke = Color(0xFF4E7870),
                outgoingStart = Color(0xFF4D778F),
                outgoingEnd = Color(0xFF67928A),
                outgoingText = Color.White,
                incomingBg = Color(0xFF2B3737),
                incomingText = Color(0xFFF3F4F6),
                incomingNameAccent = Color(0xFF88C3B9),
                incomingTimeText = Color(0xFF9CA3AF),
                outgoingTimeText = Color(0xFFDDF0EE),
                selectionBorder = Color(0xFF67928A)
            )
        } else {
            ChatThemePalette(
                bgTop = Color(0xFFEDF4F2),
                bgBottom = Color(0xFFDFECE8),
                doodleStroke = Color(0xFFA0BFB8),
                outgoingStart = Color(0xFF436F87),
                outgoingEnd = Color(0xFF5B877F),
                outgoingText = Color.White,
                incomingBg = Color(0xFFFFFFFF),
                incomingText = Color(0xFF182221),
                incomingNameAccent = Color(0xFF2E6B64),
                incomingTimeText = Color(0xFF6B7280),
                outgoingTimeText = Color(0xFFE6F4F2),
                selectionBorder = Color(0xFF4D778F)
            )
        }

        TelefamChatThemeId.DUSK_BLOSSOM -> if (isDark) {
            ChatThemePalette(
                bgTop = Color(0xFF120B12),
                bgBottom = Color(0xFF1C101B),
                doodleStroke = Color(0xFF724D6C),
                outgoingStart = Color(0xFF9E4A5A),
                outgoingEnd = Color(0xFFBB696B),
                outgoingText = Color.White,
                incomingBg = Color(0xFF392B2E),
                incomingText = Color(0xFFF9FAFB),
                incomingNameAccent = Color(0xFFE48FA0),
                incomingTimeText = Color(0xFFADA2A6),
                outgoingTimeText = Color(0xFFFCE4E7),
                selectionBorder = Color(0xFFBB696B)
            )
        } else {
            ChatThemePalette(
                bgTop = Color(0xFFFAEEF2),
                bgBottom = Color(0xFFF2E0E7),
                doodleStroke = Color(0xFFD6ABC0),
                outgoingStart = Color(0xFFA14759),
                outgoingEnd = Color(0xFFC1646C),
                outgoingText = Color.White,
                incomingBg = Color(0xFFFFFFFF),
                incomingText = Color(0xFF24171B),
                incomingNameAccent = Color(0xFF9E3F57),
                incomingTimeText = Color(0xFF6B7280),
                outgoingTimeText = Color(0xFFFFEBEF),
                selectionBorder = Color(0xFFA14759)
            )
        }

        TelefamChatThemeId.VELVET_NEON -> if (isDark) {
            ChatThemePalette(
                bgTop = Color(0xFF0C0913),
                bgBottom = Color(0xFF161022),
                doodleStroke = Color(0xFF58407D),
                outgoingStart = Color(0xFF6E50AB),
                outgoingEnd = Color(0xFF9462BC),
                outgoingText = Color.White,
                incomingBg = Color(0xFF2D2837),
                incomingText = Color(0xFFF9FAFB),
                incomingNameAccent = Color(0xFFC192F0),
                incomingTimeText = Color(0xFFA39DB0),
                outgoingTimeText = Color(0xFFEDE2FC),
                selectionBorder = Color(0xFF9462BC)
            )
        } else {
            ChatThemePalette(
                bgTop = Color(0xFFF2EEFB),
                bgBottom = Color(0xFFE6DCF7),
                doodleStroke = Color(0xFFC1AFE2),
                outgoingStart = Color(0xFF6B4BA8),
                outgoingEnd = Color(0xFF8C5DB5),
                outgoingText = Color.White,
                incomingBg = Color(0xFFFFFFFF),
                incomingText = Color(0xFF1D1629),
                incomingNameAccent = Color(0xFF6D45A8),
                incomingTimeText = Color(0xFF6B7280),
                outgoingTimeText = Color(0xFFF3EBFF),
                selectionBorder = Color(0xFF6B4BA8)
            )
        }

        TelefamChatThemeId.FESTIVE_HEARTH -> if (isDark) {
            ChatThemePalette(
                bgTop = Color(0xFF0E0E0A),
                bgBottom = Color(0xFF181710),
                doodleStroke = Color(0xFF6A5C36),
                outgoingStart = Color(0xFFC76B48),
                outgoingEnd = Color(0xFFD39848),
                outgoingText = Color.White,
                incomingBg = Color(0xFF35392C),
                incomingText = Color(0xFFF9FAFB),
                incomingNameAccent = Color(0xFFE8B45E),
                incomingTimeText = Color(0xFFA9AB9E),
                outgoingTimeText = Color(0xFFFFEED9),
                selectionBorder = Color(0xFFD39848)
            )
        } else {
            ChatThemePalette(
                bgTop = Color(0xFFFAF4E8),
                bgBottom = Color(0xFFF3E9D2),
                doodleStroke = Color(0xFFD8C294),
                outgoingStart = Color(0xFFBF6341),
                outgoingEnd = Color(0xFFCC8E3E),
                outgoingText = Color.White,
                incomingBg = Color(0xFFFFFFFF),
                incomingText = Color(0xFF231E15),
                incomingNameAccent = Color(0xFFB16B27),
                incomingTimeText = Color(0xFF6B7280),
                outgoingTimeText = Color(0xFFFFF2DF),
                selectionBorder = Color(0xFFBF6341)
            )
        }

        TelefamChatThemeId.RETRO_ARCADE -> if (isDark) {
            ChatThemePalette(
                bgTop = Color(0xFF080C14),
                bgBottom = Color(0xFF0F1624),
                doodleStroke = Color(0xFF315B84),
                outgoingStart = Color(0xFFE7862A),
                outgoingEnd = Color(0xFFC14AB8),
                outgoingText = Color.White,
                incomingBg = Color(0xFF292A36),
                incomingText = Color(0xFFF9FAFB),
                incomingNameAccent = Color(0xFFF29B4B),
                incomingTimeText = Color(0xFF9EA2B0),
                outgoingTimeText = Color(0xFFFFECE2),
                selectionBorder = Color(0xFFE7862A)
            )
        } else {
            ChatThemePalette(
                bgTop = Color(0xFFEDF3FA),
                bgBottom = Color(0xFFDDE7F6),
                doodleStroke = Color(0xFFA1BBE0),
                outgoingStart = Color(0xFFDF7922),
                outgoingEnd = Color(0xFFB541AC),
                outgoingText = Color.White,
                incomingBg = Color(0xFFFFFFFF),
                incomingText = Color(0xFF181C26),
                incomingNameAccent = Color(0xFFC85D1F),
                incomingTimeText = Color(0xFF6B7280),
                outgoingTimeText = Color(0xFFFFEFE6),
                selectionBorder = Color(0xFFDF7922)
            )
        }
    }
}

@Composable
fun TelefamChatThemeBackgroundCanvas(
    themeId: TelefamChatThemeId,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    compactTileScale: Float = 1f
) {
    val palette = TelefamChatThemeCatalog.paletteFor(themeId, isDark)
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(palette.bgTop, palette.bgBottom)
            )
        )

        val tile = (118f * compactTileScale).coerceIn(52f, 150f)
        val cols = (size.width / tile).toInt() + 2
        val rows = (size.height / tile).toInt() + 2
        val strokeColor = palette.doodleStroke.copy(alpha = if (isDark) 0.58f else 0.72f)
        val stroke = Stroke(width = (1.6f * compactTileScale).coerceAtLeast(1.05f), cap = StrokeCap.Round, join = StrokeJoin.Round)

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val ox = c * tile + if (r % 2 == 1) tile * 0.42f else 0f
                val oy = r * tile
                val cellIndex = (r * 7 + c * 3) % 4
                drawThemePatternMotif(
                    themeId = themeId,
                    ox = ox,
                    oy = oy,
                    tile = tile,
                    variant = cellIndex,
                    color = strokeColor,
                    stroke = stroke
                )
            }
        }
    }
}

private fun DrawScope.drawThemePatternMotif(
    themeId: TelefamChatThemeId,
    ox: Float,
    oy: Float,
    tile: Float,
    variant: Int,
    color: Color,
    stroke: Stroke
) {
    val cx = ox + tile * 0.48f
    val cy = oy + tile * 0.48f
    val s = tile * 0.34f
    when (themeId) {
        TelefamChatThemeId.CLASSIC_HOME -> {
            when (variant) {
                0 -> {
                    // Cozy duck/bird outline
                    drawCircle(color, radius = s * 0.42f, center = Offset(cx - s * 0.1f, cy + s * 0.1f), style = stroke)
                    drawCircle(color, radius = s * 0.24f, center = Offset(cx + s * 0.25f, cy - s * 0.25f), style = stroke)
                    drawLine(color, Offset(cx + s * 0.48f, cy - s * 0.24f), Offset(cx + s * 0.68f, cy - s * 0.18f), strokeWidth = stroke.width)
                }
                1 -> {
                    // Star & crescent sparkle
                    drawSparkle4(cx, cy, s * 0.55f, color, stroke)
                    drawCircle(color, radius = s * 0.14f, center = Offset(cx - s * 0.6f, cy + s * 0.5f), style = stroke)
                }
                2 -> {
                    // Soft cloud
                    drawArc(color, 180f, 180f, false, Offset(cx - s * 0.5f, cy - s * 0.2f), Size(s * 0.55f, s * 0.45f), style = stroke)
                    drawArc(color, 190f, 180f, false, Offset(cx - s * 0.15f, cy - s * 0.34f), Size(s * 0.65f, s * 0.55f), style = stroke)
                    drawLine(color, Offset(cx - s * 0.5f, cy + s * 0.05f), Offset(cx + s * 0.5f, cy + s * 0.05f), strokeWidth = stroke.width)
                }
                else -> {
                    // Mini cottage roof + heart
                    val roof = Path().apply {
                        moveTo(cx - s * 0.5f, cy)
                        lineTo(cx, cy - s * 0.45f)
                        lineTo(cx + s * 0.5f, cy)
                    }
                    drawPath(roof, color, style = stroke)
                    drawRect(color, Offset(cx - s * 0.36f, cy), Size(s * 0.72f, s * 0.45f), style = stroke)
                }
            }
        }

        TelefamChatThemeId.SPRING_MEADOW -> {
            when (variant) {
                0 -> {
                    // Ladybug outline
                    drawCircle(color, radius = s * 0.45f, center = Offset(cx, cy), style = stroke)
                    drawLine(color, Offset(cx, cy - s * 0.45f), Offset(cx, cy + s * 0.45f), strokeWidth = stroke.width)
                    drawCircle(color, radius = s * 0.08f, center = Offset(cx - s * 0.18f, cy - s * 0.1f))
                    drawCircle(color, radius = s * 0.08f, center = Offset(cx + s * 0.18f, cy + s * 0.12f))
                }
                1 -> {
                    // 4-petal botanical flower
                    for (i in 0 until 4) {
                        val ang = i * (PI / 2.0)
                        val px = cx + (cos(ang) * s * 0.32f).toFloat()
                        val py = cy + (sin(ang) * s * 0.32f).toFloat()
                        drawCircle(color, radius = s * 0.22f, center = Offset(px, py), style = stroke)
                    }
                    drawCircle(color, radius = s * 0.14f, center = Offset(cx, cy), style = stroke)
                }
                2 -> {
                    // Leaf curl
                    val leaf = Path().apply {
                        moveTo(cx - s * 0.45f, cy + s * 0.35f)
                        quadraticTo(cx - s * 0.25f, cy - s * 0.45f, cx + s * 0.48f, cy - s * 0.35f)
                        quadraticTo(cx + s * 0.22f, cy + s * 0.42f, cx - s * 0.45f, cy + s * 0.35f)
                    }
                    drawPath(leaf, color, style = stroke)
                    drawLine(color, Offset(cx - s * 0.42f, cy + s * 0.32f), Offset(cx + s * 0.28f, cy - s * 0.18f), strokeWidth = stroke.width * 0.8f)
                }
                else -> {
                    // Snail spiral
                    drawCircle(color, radius = s * 0.36f, center = Offset(cx, cy), style = stroke)
                    drawCircle(color, radius = s * 0.16f, center = Offset(cx + s * 0.04f, cy), style = stroke)
                }
            }
        }

        TelefamChatThemeId.WINTER_FROST -> {
            when (variant) {
                0, 2 -> {
                    // Six-arm snowflake crystal
                    for (i in 0 until 6) {
                        val a = (i * 60.0) * PI / 180.0
                        val ex = cx + (cos(a) * s * 0.65f).toFloat()
                        val ey = cy + (sin(a) * s * 0.65f).toFloat()
                        drawLine(color, Offset(cx, cy), Offset(ex, ey), strokeWidth = stroke.width)
                        val bx = cx + (cos(a) * s * 0.42f).toFloat()
                        val by = cy + (sin(a) * s * 0.42f).toFloat()
                        val a1 = a + 0.65
                        val a2 = a - 0.65
                        drawLine(color, Offset(bx, by), Offset(bx + (cos(a1) * s * 0.20f).toFloat(), by + (sin(a1) * s * 0.20f).toFloat()), strokeWidth = stroke.width * 0.85f)
                        drawLine(color, Offset(bx, by), Offset(bx + (cos(a2) * s * 0.20f).toFloat(), by + (sin(a2) * s * 0.20f).toFloat()), strokeWidth = stroke.width * 0.85f)
                    }
                }
                1 -> {
                    // Diamond frost star
                    drawSparkle4(cx, cy, s * 0.52f, color, stroke)
                }
                else -> {
                    // Ice crystal ring + dots
                    drawCircle(color, radius = s * 0.32f, center = Offset(cx, cy), style = stroke)
                    drawCircle(color, radius = s * 0.08f, center = Offset(cx + s * 0.55f, cy - s * 0.4f), style = stroke)
                }
            }
        }

        TelefamChatThemeId.OCEAN_REEF -> {
            when (variant) {
                0 -> {
                    // Reef fish
                    val fish = Path().apply {
                        moveTo(cx - s * 0.52f, cy)
                        quadraticTo(cx, cy - s * 0.45f, cx + s * 0.34f, cy)
                        lineTo(cx + s * 0.58f, cy - s * 0.24f)
                        lineTo(cx + s * 0.58f, cy + s * 0.24f)
                        lineTo(cx + s * 0.34f, cy)
                        quadraticTo(cx, cy + s * 0.45f, cx - s * 0.52f, cy)
                    }
                    drawPath(fish, color, style = stroke)
                }
                1 -> {
                    // Monstera leaf ribs
                    drawArc(color, -140f, 280f, false, Offset(cx - s * 0.45f, cy - s * 0.45f), Size(s * 0.9f, s * 0.9f), style = stroke)
                    drawLine(color, Offset(cx, cy - s * 0.45f), Offset(cx, cy + s * 0.50f), strokeWidth = stroke.width)
                }
                2 -> {
                    // Ocean waves
                    val wave = Path().apply {
                        moveTo(cx - s * 0.65f, cy)
                        cubicTo(cx - s * 0.30f, cy - s * 0.35f, cx, cy + s * 0.35f, cx + s * 0.65f, cy)
                    }
                    drawPath(wave, color, style = stroke)
                }
                else -> {
                    // Shell / bubble cluster
                    drawCircle(color, radius = s * 0.26f, center = Offset(cx - s * 0.2f, cy + s * 0.1f), style = stroke)
                    drawCircle(color, radius = s * 0.14f, center = Offset(cx + s * 0.3f, cy - s * 0.25f), style = stroke)
                }
            }
        }

        TelefamChatThemeId.SCHOLAR_CHALK -> {
            when (variant) {
                0 -> {
                    // Geometric triangle + right angle
                    val tri = Path().apply {
                        moveTo(cx - s * 0.5f, cy + s * 0.4f)
                        lineTo(cx - s * 0.5f, cy - s * 0.4f)
                        lineTo(cx + s * 0.5f, cy + s * 0.4f)
                        close()
                    }
                    drawPath(tri, color, style = stroke)
                }
                1 -> {
                    // Parabola axes f(x)
                    drawLine(color, Offset(cx - s * 0.55f, cy + s * 0.25f), Offset(cx + s * 0.55f, cy + s * 0.25f), strokeWidth = stroke.width)
                    drawLine(color, Offset(cx, cy - s * 0.50f), Offset(cx, cy + s * 0.45f), strokeWidth = stroke.width)
                    val curve = Path().apply {
                        moveTo(cx - s * 0.45f, cy - s * 0.35f)
                        quadraticTo(cx, cy + s * 0.55f, cx + s * 0.45f, cy - s * 0.35f)
                    }
                    drawPath(curve, color, style = stroke)
                }
                2 -> {
                    // 3D wireframe cube
                    drawRect(color, Offset(cx - s * 0.42f, cy - s * 0.22f), Size(s * 0.58f, s * 0.58f), style = stroke)
                    drawRect(color, Offset(cx - s * 0.18f, cy - s * 0.46f), Size(s * 0.58f, s * 0.58f), style = stroke)
                    drawLine(color, Offset(cx - s * 0.42f, cy - s * 0.22f), Offset(cx - s * 0.18f, cy - s * 0.46f), strokeWidth = stroke.width * 0.8f)
                }
                else -> {
                    // Square root radical symbol
                    val rad = Path().apply {
                        moveTo(cx - s * 0.55f, cy + s * 0.05f)
                        lineTo(cx - s * 0.30f, cy + s * 0.42f)
                        lineTo(cx - s * 0.05f, cy - s * 0.35f)
                        lineTo(cx + s * 0.55f, cy - s * 0.35f)
                    }
                    drawPath(rad, color, style = stroke)
                }
            }
        }

        TelefamChatThemeId.DUSK_BLOSSOM -> {
            when (variant) {
                0 -> {
                    // Crystal prism diamond
                    val dia = Path().apply {
                        moveTo(cx, cy - s * 0.58f)
                        lineTo(cx + s * 0.42f, cy)
                        lineTo(cx, cy + s * 0.58f)
                        lineTo(cx - s * 0.42f, cy)
                        close()
                    }
                    drawPath(dia, color, style = stroke)
                    drawLine(color, Offset(cx, cy - s * 0.58f), Offset(cx, cy + s * 0.58f), strokeWidth = stroke.width * 0.7f)
                }
                1 -> {
                    // 4-point celestial sparkle
                    drawSparkle4(cx, cy, s * 0.55f, color, stroke)
                }
                2 -> {
                    // Delicate leaf sprig
                    drawLine(color, Offset(cx - s * 0.45f, cy + s * 0.45f), Offset(cx + s * 0.45f, cy - s * 0.45f), strokeWidth = stroke.width)
                    drawCircle(color, radius = s * 0.16f, center = Offset(cx - s * 0.15f, cy - s * 0.12f), style = stroke)
                    drawCircle(color, radius = s * 0.16f, center = Offset(cx + s * 0.15f, cy + s * 0.12f), style = stroke)
                }
                else -> {
                    // Crescent moon & tiny star
                    drawArc(color, 35f, 250f, false, Offset(cx - s * 0.36f, cy - s * 0.36f), Size(s * 0.72f, s * 0.72f), style = stroke)
                    drawCircle(color, radius = s * 0.09f, center = Offset(cx + s * 0.45f, cy - s * 0.32f), style = stroke)
                }
            }
        }

        TelefamChatThemeId.VELVET_NEON -> {
            when (variant) {
                0 -> {
                    // Bunny silhouette outline
                    drawCircle(color, radius = s * 0.34f, center = Offset(cx, cy + s * 0.15f), style = stroke)
                    drawOval(color, Offset(cx - s * 0.24f, cy - s * 0.58f), Size(s * 0.18f, s * 0.48f), style = stroke)
                    drawOval(color, Offset(cx + s * 0.06f, cy - s * 0.58f), Size(s * 0.18f, s * 0.48f), style = stroke)
                }
                1 -> {
                    // Postcard stamp
                    rotate(-12f, Offset(cx, cy)) {
                        drawRoundRect(color, Offset(cx - s * 0.5f, cy - s * 0.36f), Size(s, s * 0.72f), CornerRadius(6f, 6f), style = stroke)
                        drawLine(color, Offset(cx - s * 0.3f, cy), Offset(cx + s * 0.3f, cy), strokeWidth = stroke.width * 0.8f)
                    }
                }
                2 -> {
                    // Cupcake
                    drawArc(color, 180f, 180f, true, Offset(cx - s * 0.4f, cy - s * 0.38f), Size(s * 0.8f, s * 0.55f), style = stroke)
                    drawRect(color, Offset(cx - s * 0.32f, cy - s * 0.10f), Size(s * 0.64f, s * 0.48f), style = stroke)
                }
                else -> {
                    drawSparkle4(cx, cy, s * 0.50f, color, stroke)
                }
            }
        }

        TelefamChatThemeId.FESTIVE_HEARTH -> {
            when (variant) {
                0 -> {
                    // Hearth arch & cozy flame
                    drawRoundRect(color, Offset(cx - s * 0.52f, cy - s * 0.40f), Size(s * 1.04f, s * 0.84f), CornerRadius(6f, 6f), style = stroke)
                    drawArc(color, 180f, 180f, false, Offset(cx - s * 0.28f, cy - s * 0.15f), Size(s * 0.56f, s * 0.60f), style = stroke)
                }
                1 -> {
                    // Festive ornament bauble
                    drawLine(color, Offset(cx, cy - s * 0.55f), Offset(cx, cy - s * 0.35f), strokeWidth = stroke.width)
                    drawCircle(color, radius = s * 0.36f, center = Offset(cx, cy + s * 0.05f), style = stroke)
                    drawLine(color, Offset(cx - s * 0.34f, cy + s * 0.05f), Offset(cx + s * 0.34f, cy + s * 0.05f), strokeWidth = stroke.width * 0.8f)
                }
                2 -> {
                    // Film reel / candy swirl
                    drawRect(color, Offset(cx - s * 0.5f, cy - s * 0.32f), Size(s, s * 0.64f), style = stroke)
                    drawLine(color, Offset(cx - s * 0.5f, cy - s * 0.14f), Offset(cx + s * 0.5f, cy - s * 0.14f), strokeWidth = stroke.width * 0.7f)
                    drawLine(color, Offset(cx - s * 0.5f, cy + s * 0.14f), Offset(cx + s * 0.5f, cy + s * 0.14f), strokeWidth = stroke.width * 0.7f)
                }
                else -> {
                    drawSparkle4(cx, cy, s * 0.48f, color, stroke)
                }
            }
        }

        TelefamChatThemeId.RETRO_ARCADE -> {
            when (variant) {
                0 -> {
                    // Retro arcade cabinet outline
                    val cab = Path().apply {
                        moveTo(cx - s * 0.36f, cy + s * 0.52f)
                        lineTo(cx - s * 0.36f, cy - s * 0.45f)
                        lineTo(cx + s * 0.28f, cy - s * 0.52f)
                        lineTo(cx + s * 0.36f, cy - s * 0.10f)
                        lineTo(cx + s * 0.36f, cy + s * 0.52f)
                        close()
                    }
                    drawPath(cab, color, style = stroke)
                    drawRect(color, Offset(cx - s * 0.22f, cy - s * 0.30f), Size(s * 0.44f, s * 0.28f), style = stroke)
                }
                1 -> {
                    // Tetromino L-block
                    val b = s * 0.28f
                    drawRect(color, Offset(cx - b, cy - b), Size(b, b), style = stroke)
                    drawRect(color, Offset(cx - b, cy), Size(b, b), style = stroke)
                    drawRect(color, Offset(cx, cy), Size(b, b), style = stroke)
                }
                2 -> {
                    // Cassette tape
                    drawRoundRect(color, Offset(cx - s * 0.54f, cy - s * 0.32f), Size(s * 1.08f, s * 0.64f), CornerRadius(6f, 6f), style = stroke)
                    drawCircle(color, radius = s * 0.12f, center = Offset(cx - s * 0.22f, cy), style = stroke)
                    drawCircle(color, radius = s * 0.12f, center = Offset(cx + s * 0.22f, cy), style = stroke)
                }
                else -> {
                    // Cyber gear
                    drawCircle(color, radius = s * 0.34f, center = Offset(cx, cy), style = stroke)
                    drawCircle(color, radius = s * 0.14f, center = Offset(cx, cy), style = stroke)
                }
            }
        }
    }
}

private fun DrawScope.drawSparkle4(
    cx: Float,
    cy: Float,
    r: Float,
    color: Color,
    stroke: Stroke
) {
    val p = Path().apply {
        moveTo(cx, cy - r)
        quadraticTo(cx, cy, cx + r, cy)
        quadraticTo(cx, cy, cx, cy + r)
        quadraticTo(cx, cy, cx - r, cy)
        quadraticTo(cx, cy, cx, cy - r)
        close()
    }
    drawPath(p, color, style = stroke)
}
