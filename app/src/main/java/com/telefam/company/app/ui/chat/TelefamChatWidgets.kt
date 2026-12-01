package com.telefam.company.app.ui.chat

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telefam.company.app.R
import com.telefam.company.app.data.repository.MessageDeliveryStatus
import com.telefam.company.app.ui.theme.TelefamColors
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun decodeChatAvatarBitmap(base64Raw: String): Bitmap? {
    val clean = base64Raw.trim()
    if (clean.isEmpty()) return null
    return runCatching {
        val bytes = Base64.getDecoder().decode(clean)
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }.getOrNull()
}

@Composable
fun ChatPeerAvatar(
    displayName: String,
    initials: String,
    avatarBase64: String,
    isOnline: Boolean,
    showOnlineDot: Boolean,
    size: Dp,
    avatarBg: Color,
    avatarTextColor: Color,
    ringColor: Color,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(avatarBase64) { decodeChatAvatarBitmap(avatarBase64) }
    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(avatarBg),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = (size.value * 0.36f).sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = avatarTextColor
                )
            }
        }
        if (isOnline && showOnlineDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size((size.value * 0.28f).dp.coerceAtLeast(10.dp))
                    .clip(CircleShape)
                    .background(ringColor)
                    .padding((size.value * 0.04f).dp.coerceAtLeast(1.5.dp))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(Color(0xFF1AD95F))
                )
            }
        }
    }
}

/**
 * Shared delivery & read-receipt indicator used identically across Individual Chat bubbles
 * and Home Chats List rows:
 *  - SENDING: Animated ticking clock
 *  - SENT: Single tick
 *  - DELIVERED: Red circular badge with crisp white checkmark
 *  - SEEN: Miniature circular receiver avatar
 */
@Composable
fun TelefamMessageStatusIcon(
    status: MessageDeliveryStatus,
    tint: Color,
    peerInitials: String,
    peerAvatarBase64: String,
    modifier: Modifier = Modifier,
    size: Dp = 15.dp
) {
    val cd = when (status) {
        MessageDeliveryStatus.SENDING -> stringResource(R.string.cd_chat_status_sending)
        MessageDeliveryStatus.FAILED -> "Message failed to send"
        MessageDeliveryStatus.SENT -> stringResource(R.string.cd_chat_status_sent)
        MessageDeliveryStatus.DELIVERED -> stringResource(R.string.cd_chat_status_delivered)
        MessageDeliveryStatus.SEEN -> stringResource(R.string.cd_chat_status_seen)
    }

    when (status) {
        MessageDeliveryStatus.SENDING -> {
            TelefamTickingClockIcon(
                tint = tint,
                size = size,
                modifier = modifier
                    .semantics { contentDescription = cd }
                    .testTag("msg_status_sending")
            )
        }
        MessageDeliveryStatus.FAILED -> {
            Text(
                text = "!",
                color = Color.Red,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                modifier = modifier.semantics { contentDescription = cd }
            )
        }
        MessageDeliveryStatus.SENT -> {
            TelefamSingleTickIcon(
                tint = tint,
                size = size,
                modifier = modifier
                    .semantics { contentDescription = cd }
                    .testTag("msg_status_sent")
            )
        }
        MessageDeliveryStatus.DELIVERED -> {
            TelefamRedDeliveryCheckIcon(
                size = size,
                modifier = modifier
                    .semantics { contentDescription = cd }
                    .testTag("msg_status_delivered")
            )
        }
        MessageDeliveryStatus.SEEN -> {
            TelefamMiniReceiverAvatar(
                initials = peerInitials,
                avatarBase64 = peerAvatarBase64,
                size = size,
                modifier = modifier
                    .semantics { contentDescription = cd }
                    .testTag("msg_status_seen")
            )
        }
    }
}

@Composable
fun TelefamTickingClockIcon(
    tint: Color,
    size: Dp = 15.dp,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "ticking_clock")
    val angleDeg by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "clock_hand"
    )
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val r = w * 0.40f
        drawCircle(
            color = tint,
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = w * 0.11f)
        )
        // Hour hand
        drawLine(
            color = tint,
            start = Offset(cx, cy),
            end = Offset(cx, cy - r * 0.55f),
            strokeWidth = w * 0.11f,
            cap = StrokeCap.Round
        )
        // Ticking minute hand
        val rad = (angleDeg - 90f) * PI / 180.0
        val hx = cx + (cos(rad) * r * 0.65f).toFloat()
        val hy = cy + (sin(rad) * r * 0.65f).toFloat()
        drawLine(
            color = tint,
            start = Offset(cx, cy),
            end = Offset(hx, hy),
            strokeWidth = w * 0.095f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun TelefamSingleTickIcon(
    tint: Color,
    size: Dp = 15.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.16f, h * 0.54f)
            lineTo(w * 0.40f, h * 0.76f)
            lineTo(w * 0.84f, h * 0.26f)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = w * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun TelefamRedDeliveryCheckIcon(
    size: Dp = 15.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawCircle(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFF2424), TelefamColors.CrimsonRed)
            ),
            radius = w * 0.46f,
            center = Offset(w * 0.50f, h * 0.50f)
        )
        val tick = Path().apply {
            moveTo(w * 0.27f, h * 0.52f)
            lineTo(w * 0.44f, h * 0.69f)
            lineTo(w * 0.74f, h * 0.34f)
        }
        drawPath(
            path = tick,
            color = Color.White,
            style = Stroke(width = w * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun TelefamMiniReceiverAvatar(
    initials: String,
    avatarBase64: String,
    size: Dp = 15.dp,
    modifier: Modifier = Modifier
) {
    val bmp = remember(avatarBase64) { decodeChatAvatarBitmap(avatarBase64) }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(TelefamColors.CrimsonRed.copy(alpha = 0.88f)),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = initials.take(1).ifEmpty { "T" },
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = (size.value * 0.54f).sp,
                    fontWeight = FontWeight.Bold
                ),
                color = Color.White
            )
        }
    }
}

@Composable
fun LucideStickerSmileyIcon(
    tint: Color,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawCircle(color = tint, radius = w * 0.40f, center = Offset(w * 0.50f, h * 0.50f), style = stroke)
        drawCircle(color = tint, radius = w * 0.055f, center = Offset(w * 0.37f, h * 0.41f))
        drawCircle(color = tint, radius = w * 0.055f, center = Offset(w * 0.63f, h * 0.41f))
        val smile = Path().apply {
            moveTo(w * 0.33f, h * 0.58f)
            quadraticTo(w * 0.50f, h * 0.74f, w * 0.67f, h * 0.58f)
        }
        drawPath(smile, color = tint, style = stroke)
    }
}

@Composable
fun LucideGiftBoxIcon(
    tint: Color,
    size: Dp = 21.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.16f, h * 0.34f),
            size = Size(w * 0.68f, h * 0.16f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
            style = stroke
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.22f, h * 0.50f),
            size = Size(w * 0.56f, h * 0.34f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
            style = stroke
        )
        drawLine(tint, Offset(w * 0.50f, h * 0.34f), Offset(w * 0.50f, h * 0.84f), strokeWidth = w * 0.085f)
        drawCircle(tint, radius = w * 0.085f, center = Offset(w * 0.40f, h * 0.24f), style = stroke)
        drawCircle(tint, radius = w * 0.085f, center = Offset(w * 0.60f, h * 0.24f), style = stroke)
    }
}

@Composable
fun LucidePaperclipIcon(
    tint: Color,
    size: Dp = 21.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.68f, h * 0.34f)
            lineTo(w * 0.36f, h * 0.66f)
            cubicTo(w * 0.28f, h * 0.74f, w * 0.40f, h * 0.86f, w * 0.48f, h * 0.78f)
            lineTo(w * 0.80f, h * 0.46f)
            cubicTo(w * 0.92f, h * 0.34f, w * 0.74f, h * 0.16f, w * 0.62f, h * 0.28f)
            lineTo(w * 0.28f, h * 0.62f)
            cubicTo(w * 0.14f, h * 0.76f, w * 0.32f, h * 0.94f, w * 0.46f, h * 0.80f)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun LucidePaperPlaneSendIcon(
    tint: Color,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val plane = Path().apply {
            moveTo(w * 0.12f, h * 0.48f)
            lineTo(w * 0.88f, h * 0.14f)
            lineTo(w * 0.64f, h * 0.86f)
            lineTo(w * 0.46f, h * 0.58f)
            close()
        }
        drawPath(plane, color = tint)
        drawLine(
            color = tint.copy(alpha = 0.55f),
            start = Offset(w * 0.46f, h * 0.58f),
            end = Offset(w * 0.88f, h * 0.14f),
            strokeWidth = w * 0.07f
        )
    }
}

@Composable
fun LucideViewOnceCircleIcon(
    tint: Color,
    active: Boolean,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            drawArc(
                color = tint,
                startAngle = 15f,
                sweepAngle = 160f,
                useCenter = false,
                topLeft = Offset(w * 0.10f, h * 0.10f),
                size = Size(w * 0.80f, h * 0.80f),
                style = Stroke(width = w * 0.10f, cap = StrokeCap.Round)
            )
            drawArc(
                color = tint,
                startAngle = 195f,
                sweepAngle = 160f,
                useCenter = false,
                topLeft = Offset(w * 0.10f, h * 0.10f),
                size = Size(w * 0.80f, h * 0.80f),
                style = Stroke(
                    width = w * 0.10f,
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(w * 0.16f, w * 0.12f), 0f)
                )
            )
        }
        Text(
            text = "1",
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = (size.value * 0.48f).sp,
                fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold
            ),
            color = tint
        )
    }
}

@Composable
fun VoiceWaveformBars(
    amplitudes: List<Float>,
    progress: Float,
    activeColor: Color,
    inactiveColor: Color,
    modifier: Modifier = Modifier
) {
    val bars = remember(amplitudes) {
        if (amplitudes.isNotEmpty()) amplitudes.takeLast(24)
        else listOf(0.28f, 0.55f, 0.82f, 0.42f, 0.68f, 0.90f, 0.36f, 0.72f, 0.50f, 0.85f, 0.60f, 0.32f, 0.74f, 0.44f, 0.62f, 0.38f)
    }
    Row(
        modifier = modifier.height(22.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        bars.forEachIndexed { idx, amp ->
            val frac = (idx + 1).toFloat() / bars.size.toFloat()
            val barColor = if (progress > 0f && frac <= progress) activeColor else inactiveColor
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height((6f + amp.coerceIn(0.1f, 1f) * 15f).dp)
                    .clip(CircleShape)
                    .background(barColor)
            )
        }
    }
}

fun formatMessageTime(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(epochMs))
}

fun formatChatListTimestamp(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    val nowCal = Calendar.getInstance()
    val msgCal = Calendar.getInstance().apply { timeInMillis = epochMs }
    return if (nowCal.get(Calendar.YEAR) == msgCal.get(Calendar.YEAR) &&
        nowCal.get(Calendar.DAY_OF_YEAR) == msgCal.get(Calendar.DAY_OF_YEAR)
    ) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(epochMs))
    } else {
        SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(epochMs))
    }
}

fun formatDateSeparator(epochMs: Long): String {
    val nowCal = Calendar.getInstance()
    val msgCal = Calendar.getInstance().apply { timeInMillis = epochMs }
    return if (nowCal.get(Calendar.YEAR) == msgCal.get(Calendar.YEAR) &&
        nowCal.get(Calendar.DAY_OF_YEAR) == msgCal.get(Calendar.DAY_OF_YEAR)
    ) {
        "Today"
    } else if (nowCal.get(Calendar.YEAR) == msgCal.get(Calendar.YEAR)) {
        SimpleDateFormat("MMMM d", Locale.getDefault()).format(Date(epochMs))
    } else {
        SimpleDateFormat("MMMM d, yyyy", Locale.getDefault()).format(Date(epochMs))
    }
}

fun formatAudioDuration(durationMs: Int): String {
    val totalSec = (durationMs / 1000).coerceAtLeast(0)
    val mins = totalSec / 60
    val secs = totalSec % 60
    return "%d:%02d".format(mins, secs)
}
