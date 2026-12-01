package com.telefam.company.app.security

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import com.telefam.company.app.engine.TelefamNativeBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.max
import kotlin.math.min

enum class MediaUploadKind(
    val wireName: String,
    val maxOutputDim: Int,
    val maxOutputBytes: Int
) {
    AVATAR("avatar", 512, 2 * 1024 * 1024),
    BACKGROUND("background", 1440, 2 * 1024 * 1024),
    POST("post", 1440, 2 * 1024 * 1024)
}

data class MediaCropTransform(
    val scale: Float = 1f,
    val offsetXFraction: Float = 0f,
    val offsetYFraction: Float = 0f
)

data class SanitizedMediaUpload(
    val cleanBytes: ByteArray,
    val mimeType: String,
    val fingerprint: String,
    val width: Int,
    val height: Int,
    val kind: MediaUploadKind
)

data class SanitizedAvatar(
    val cleanBytes: ByteArray,
    val mimeType: String,
    val fingerprint: String
)

/**
 * Reusable isolated upload sanitizer for avatars, profile background photos, and future posts:
 * enforces timeout, byte-size bounds, magic-byte MIME verification, dimension bounds
 * (anti-decompression bomb), optional crop/resize, metadata-stripping re-encoding,
 * SHA-256 upload fingerprinting, and gzip + AES-256-GCM at-rest persistence.
 */
class TelefamMediaSanitizer(
    private val context: Context,
    private val vault: TelefamEncryptedVault
) {
    private val avatarVaultFile = "telefam_avatar.enc"
    private val bgIndexVaultFile = "telefam_bg_index.enc"

    private fun bgSlotFile(index: Int): String = "telefam_bg_${index.coerceIn(0, 4)}.enc"

    suspend fun loadPreviewBitmap(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        withTimeout(5000L) {
            val raw = readBoundedBytes(uri) ?: return@withTimeout null
            if (!isAllowedImageMagic(raw)) return@withTimeout null
            decodeBoundedBitmap(raw, maxDimension = 1440)
        }
    }

    suspend fun sanitizeUri(
        uri: Uri,
        kind: MediaUploadKind,
        crop: MediaCropTransform? = null
    ): SanitizedMediaUpload? = withContext(Dispatchers.IO) {
        withTimeout(5000L) {
            val raw = readBoundedBytes(uri) ?: return@withTimeout null
            sanitizeRawBytesInternal(raw, kind, crop)
        }
    }

    suspend fun sanitizeRawBytes(
        rawBytes: ByteArray,
        kind: MediaUploadKind,
        crop: MediaCropTransform? = null
    ): SanitizedMediaUpload? = withContext(Dispatchers.IO) {
        withTimeout(5000L) {
            sanitizeRawBytesInternal(rawBytes, kind, crop)
        }
    }

    suspend fun sanitizeBitmap(
        source: Bitmap,
        kind: MediaUploadKind,
        crop: MediaCropTransform? = null
    ): SanitizedMediaUpload? = withContext(Dispatchers.IO) {
        withTimeout(5000L) {
            sanitizeBitmapInternal(source, kind, crop)
        }
    }

    suspend fun cropAndSanitize(
        source: Bitmap,
        scale: Float,
        offsetXFraction: Float,
        offsetYFraction: Float
    ): SanitizedAvatar? {
        val sanitized = sanitizeBitmap(
            source = source,
            kind = MediaUploadKind.AVATAR,
            crop = MediaCropTransform(scale, offsetXFraction, offsetYFraction)
        ) ?: return null
        return SanitizedAvatar(
            cleanBytes = sanitized.cleanBytes,
            mimeType = sanitized.mimeType,
            fingerprint = sanitized.fingerprint
        )
    }

    private fun sanitizeRawBytesInternal(
        rawBytes: ByteArray,
        kind: MediaUploadKind,
        crop: MediaCropTransform?
    ): SanitizedMediaUpload? {
        if (rawBytes.isEmpty() || rawBytes.size > 10 * 1024 * 1024) return null
        if (!isAllowedImageMagic(rawBytes)) return null
        val decoded = decodeBoundedBitmap(rawBytes, maxDimension = kind.maxOutputDim) ?: return null
        return try {
            sanitizeBitmapInternal(decoded, kind, crop)
        } finally {
            decoded.recycle()
        }
    }

    private fun sanitizeBitmapInternal(
        source: Bitmap,
        kind: MediaUploadKind,
        crop: MediaCropTransform?
    ): SanitizedMediaUpload? {
        if (source.width <= 0 || source.height <= 0 || source.width > 6000 || source.height > 6000) {
            return null
        }

        val output: Bitmap
        if (crop != null && kind == MediaUploadKind.AVATAR) {
            val outSize = kind.maxOutputDim
            output = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            val minDim = min(source.width, source.height).toFloat().coerceAtLeast(1f)
            val baseScale = outSize.toFloat() / minDim
            val effectiveScale = baseScale * crop.scale.coerceIn(1f, 4f)

            val matrix = Matrix().apply {
                postTranslate(-source.width / 2f, -source.height / 2f)
                postScale(effectiveScale, effectiveScale)
                postTranslate(
                    outSize / 2f + crop.offsetXFraction * outSize * 0.5f,
                    outSize / 2f + crop.offsetYFraction * outSize * 0.5f
                )
            }
            canvas.drawBitmap(source, matrix, paint)
        } else {
            val maxDim = max(source.width, source.height)
            val ratio = if (maxDim > kind.maxOutputDim) {
                kind.maxOutputDim.toFloat() / maxDim.toFloat()
            } else {
                1f
            }
            val targetW = max(1, (source.width * ratio).toInt())
            val targetH = max(1, (source.height * ratio).toInt())
            output = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val matrix = Matrix().apply {
                postScale(targetW.toFloat() / source.width.toFloat(), targetH.toFloat() / source.height.toFloat())
            }
            canvas.drawBitmap(source, matrix, paint)
        }

        val outW = output.width
        val outH = output.height
        val baos = ByteArrayOutputStream()
        try {
            var quality = 86
            do {
                baos.reset()
                output.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                quality -= 10
            } while (baos.size() > kind.maxOutputBytes && quality >= 45)
        } finally {
            output.recycle()
        }

        val uploadBytes = baos.toByteArray()
        if (uploadBytes.isEmpty() || uploadBytes.size > kind.maxOutputBytes) {
            return null
        }

        // Verify re-encoded output carries genuine JPEG magic bytes
        if (!isAllowedImageMagic(uploadBytes)) return null

        val uploadMime = "image/jpeg"
        val fingerprint = TelefamNativeBridge.fingerprintUpload(uploadBytes, uploadMime)
        if (fingerprint.length != 64) return null

        return SanitizedMediaUpload(
            cleanBytes = uploadBytes,
            mimeType = uploadMime,
            fingerprint = fingerprint,
            width = outW,
            height = outH,
            kind = kind
        )
    }

    fun saveCompressedEncryptedAvatar(bytes: ByteArray) {
        val gzOut = ByteArrayOutputStream()
        GZIPOutputStream(gzOut).use { it.write(bytes) }
        vault.writeEncryptedString(avatarVaultFile, Base64.getEncoder().encodeToString(gzOut.toByteArray()))
    }

    fun restoreServerAvatar(base64: String?) {
        if (base64 == null) return
        if (base64.isBlank()) {
            clearCachedAvatar()
            return
        }
        val bytes = decodeRemoteImage(base64) ?: return
        saveCompressedEncryptedAvatar(bytes)
    }

    fun restoreServerBackgrounds(base64Images: List<String>?) {
        if (base64Images == null) return
        val selected = base64Images.take(5)
        if (selected.isEmpty()) {
            saveCompressedEncryptedBackgrounds(emptyList())
            return
        }
        val decoded = selected.map { decodeRemoteImage(it) ?: return }
        saveCompressedEncryptedBackgrounds(decoded)
    }

    private fun decodeRemoteImage(base64: String): ByteArray? {
        if (base64.isBlank() || base64.length > 3_000_000) return null
        return runCatching {
            val bytes = Base64.getDecoder().decode(base64)
            if (bytes.isEmpty() || bytes.size > 2 * 1024 * 1024) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || bounds.outWidth > 4096 || bounds.outHeight > 4096) {
                return null
            }
            bytes
        }.getOrNull()
    }

    fun loadCachedAvatarBitmap(): Bitmap? {
        val encoded = vault.readEncryptedString(avatarVaultFile) ?: return null
        return runCatching {
            val gzBytes = Base64.getDecoder().decode(encoded)
            val plainBytes = GZIPInputStream(gzBytes.inputStream()).use { it.readBytes() }
            BitmapFactory.decodeByteArray(plainBytes, 0, plainBytes.size)
        }.getOrNull()
    }

    fun clearCachedAvatar() {
        vault.deleteEncryptedFile(avatarVaultFile)
    }

    fun saveCompressedEncryptedBackgrounds(photoBytesList: List<ByteArray>) {
        val capped = photoBytesList.take(5)
        for (i in 0 until 5) {
            vault.deleteEncryptedFile(bgSlotFile(i))
        }
        val fingerprints = JSONArray()
        capped.forEachIndexed { index, bytes ->
            val gzOut = ByteArrayOutputStream()
            GZIPOutputStream(gzOut).use { it.write(bytes) }
            vault.writeEncryptedString(bgSlotFile(index), Base64.getEncoder().encodeToString(gzOut.toByteArray()))
            fingerprints.put(TelefamNativeBridge.fingerprintUpload(bytes, "image/jpeg"))
        }
        vault.writeEncryptedString(bgIndexVaultFile, fingerprints.toString())
    }

    fun loadCachedBackgroundBitmaps(): List<Bitmap> {
        val rawIndex = vault.readEncryptedString(bgIndexVaultFile) ?: return emptyList()
        val count = runCatching { JSONArray(rawIndex).length().coerceIn(0, 5) }.getOrDefault(0)
        if (count == 0) return emptyList()
        return buildList(count) {
            for (i in 0 until count) {
                val encoded = vault.readEncryptedString(bgSlotFile(i)) ?: continue
                val bmp = runCatching {
                    val gz = Base64.getDecoder().decode(encoded)
                    val plain = GZIPInputStream(gz.inputStream()).use { it.readBytes() }
                    BitmapFactory.decodeByteArray(plain, 0, plain.size)
                }.getOrNull()
                if (bmp != null) add(bmp)
            }
        }
    }

    fun clearCachedBackgrounds() {
        for (i in 0 until 5) {
            vault.deleteEncryptedFile(bgSlotFile(i))
        }
        vault.deleteEncryptedFile(bgIndexVaultFile)
    }

    private fun readBoundedBytes(uri: Uri): ByteArray? {
        val maxRaw = 10 * 1024 * 1024
        val stream = context.contentResolver.openInputStream(uri) ?: return null
        return stream.use { input ->
            val buf = ByteArray(8192)
            val out = ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxRaw) return null
                out.write(buf, 0, read)
            }
            out.toByteArray()
        }
    }

    fun isAllowedImageMagic(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val isJpeg = bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
        val isPng = bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        val isWebp = bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        return isJpeg || isPng || isWebp
    }

    private fun decodeBoundedBitmap(bytes: ByteArray, maxDimension: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0 ||
            opts.outWidth > 6000 || opts.outHeight > 6000
        ) {
            return null
        }
        var sample = 1
        while (opts.outWidth / sample > maxDimension * 2 || opts.outHeight / sample > maxDimension * 2) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = max(1, sample)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }
}
