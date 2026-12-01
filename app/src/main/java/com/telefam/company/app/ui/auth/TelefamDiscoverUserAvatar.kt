package com.telefam.company.app.ui.auth

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.telefam.company.app.data.repository.DiscoverUser
import com.telefam.company.app.ui.theme.LocalTelefamColors
import com.telefam.company.app.ui.theme.TelefamColors
import java.util.Base64

@Composable
fun TelefamDiscoverUserAvatar(user: DiscoverUser, modifier: Modifier = Modifier) {
    val tc = LocalTelefamColors.current
    val avatarBg = if (tc.isDark) TelefamColors.ContactAvatarBgDark else TelefamColors.ContactAvatarBgLight
    val avatarText = if (tc.isDark) TelefamColors.ContactAvatarTextDark else TelefamColors.ContactAvatarTextLight
    val bitmap = remember(user.avatarBase64) { decodeAvatarThumbnail(user.avatarBase64) }

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(avatarBg),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "${user.displayName} profile photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = user.initials,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                color = avatarText
            )
        }
    }
}

private fun decodeAvatarThumbnail(base64: String): Bitmap? {
    if (base64.isBlank() || base64.length > 512 * 1024) return null
    return runCatching {
        val bytes = Base64.getDecoder().decode(base64)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || bounds.outWidth > 512 || bounds.outHeight > 512) {
            return null
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
        })
    }.getOrNull()
}
