package com.telefam.company.app.engine

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Bridge to the Telefam C++20 Core Engine (libtelefam_core.so).
 * Uses the compiled C++ JNI library when bundled, with a deterministic
 * cryptographic mirror when running in environments without NDK packaging.
 */
object TelefamNativeBridge {

    private val nativeLoaded: Boolean = try {
        System.loadLibrary("telefam_core")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    }

    private external fun nativeComputeDeviceFingerprint(
        masterKey: ByteArray,
        deviceName: String,
        model: String,
        manufacturer: String,
        hardware: String,
        board: String,
        imei: String,
        androidId: String
    ): String

    private external fun nativeCooldownSecondsForSendCount(sendCount: Int): Int

    private external fun nativeSealAtRest(
        keyBytes: ByteArray,
        plaintext: ByteArray,
        aad: ByteArray
    ): ByteArray?

    private external fun nativeOpenAtRest(
        keyBytes: ByteArray,
        sealed: ByteArray,
        aad: ByteArray
    ): ByteArray?

    private external fun nativeValidateAge13Plus(
        birthYear: Int,
        birthMonth: Int,
        birthDay: Int,
        currentYear: Int,
        currentMonth: Int,
        currentDay: Int
    ): Boolean

    private external fun nativeFingerprintUpload(
        imageBytes: ByteArray,
        mimeType: String
    ): String

    private external fun nativeHashContactIdentifier(
        rawContact: String
    ): String

    private external fun nativeCompressPayload(input: ByteArray): ByteArray?

    private external fun nativeDecompressPayload(input: ByteArray, maxOutLen: Int): ByteArray?

    private external fun nativeSecureZeroBytes(target: ByteArray)

    fun compressPayload(input: ByteArray): ByteArray {
        if (input.size > 16 * 1024 * 1024) return input
        if (nativeLoaded) {
            nativeCompressPayload(input)?.let { return it }
        }
        return compressTfz1Kotlin(input)
    }

    fun decompressPayload(input: ByteArray, maxOutLen: Int = 8 * 1024 * 1024): ByteArray? {
        if (input.size < 9 || maxOutLen <= 0) return null
        if (nativeLoaded) {
            nativeDecompressPayload(input, maxOutLen)?.let { return it }
        }
        return decompressTfz1Kotlin(input, maxOutLen)
    }

    fun secureZeroBytes(target: ByteArray?) {
        if (target == null || target.isEmpty()) return
        if (nativeLoaded) {
            nativeSecureZeroBytes(target)
        }
        target.fill(0)
    }

    fun hashContactIdentifier(rawContact: String): String {
        val trimmed = rawContact.trim().lowercase()
        val isEmail = trimmed.contains('@')
        val canonical = trimmed.filter { c ->
            c.isDigit() || (isEmail && (c in 'a'..'z' || c == '@' || c == '.' || c == '_' || c == '-'))
        }
        if (canonical.length < 5) return ""
        if (nativeLoaded) {
            return nativeHashContactIdentifier(canonical)
        }
        return sha256Hex("telefam:contact:v1|$canonical")
    }

    fun validateAge13Plus(
        birthYear: Int,
        birthMonth: Int,
        birthDay: Int,
        currentYear: Int,
        currentMonth: Int,
        currentDay: Int
    ): Boolean {
        if (nativeLoaded) {
            return nativeValidateAge13Plus(
                birthYear, birthMonth, birthDay, currentYear, currentMonth, currentDay
            )
        }
        if (birthYear < 1900 || birthMonth !in 1..12 || birthDay !in 1..31) return false
        var age = currentYear - birthYear
        if (currentMonth < birthMonth || (currentMonth == birthMonth && currentDay < birthDay)) {
            age -= 1
        }
        return age >= 13
    }

    fun fingerprintUpload(imageBytes: ByteArray, mimeType: String): String {
        if (imageBytes.isEmpty()) return ""
        if (nativeLoaded) {
            return nativeFingerprintUpload(imageBytes, mimeType)
        }
        val contentHex = toHex(MessageDigest.getInstance("SHA-256").digest(imageBytes))
        return sha256Hex("telefam:upload:v1|$mimeType|$contentHex")
    }

    fun computeDeviceFingerprint(
        masterKey: ByteArray,
        deviceName: String,
        model: String,
        manufacturer: String,
        hardware: String,
        board: String,
        imei: String,
        androidId: String
    ): String {
        if (nativeLoaded) {
            return nativeComputeDeviceFingerprint(
                masterKey, deviceName, model, manufacturer, hardware, board, imei, androidId
            )
        }
        val fpKey = hkdfSha256(masterKey, "telefam:hkdf:fingerprint:v1".toByteArray(StandardCharsets.UTF_8))
        val canonical = buildString(256) {
            append("telefam:dfp:v1|")
            append(canon(deviceName)).append('|')
            append(canon(model)).append('|')
            append(canon(manufacturer)).append('|')
            append(canon(hardware)).append('|')
            append(canon(board)).append('|')
            append(canon(imei)).append('|')
            append(canon(androidId))
        }
        val mac = hmacSha256(fpKey, canonical.toByteArray(StandardCharsets.UTF_8))
        fpKey.fill(0)
        return toHex(mac)
    }

    fun computeNetworkFingerprint(masterKey: ByteArray, transportSignature: String): String {
        val fpKey = hkdfSha256(masterKey, "telefam:hkdf:ipfp:v1".toByteArray(StandardCharsets.UTF_8))
        val payload = "telefam:netfp:v1|${canon(transportSignature)}".toByteArray(StandardCharsets.UTF_8)
        val mac = hmacSha256(fpKey, payload)
        fpKey.fill(0)
        return toHex(mac)
    }

    fun cooldownSecondsForSendCount(sendCount: Int): Int {
        if (nativeLoaded) {
            return nativeCooldownSecondsForSendCount(sendCount)
        }
        // 1m (60s) x 3 -> 15m (900s) -> 1h (3600s) -> 1d (86400s)
        return when {
            sendCount <= 3 -> 60
            sendCount == 4 -> 900
            sendCount == 5 -> 3600
            else -> 86400
        }
    }

    fun sealAtRest(keyBytes: ByteArray, plaintext: ByteArray, aad: ByteArray): ByteArray? {
        if (nativeLoaded) {
            return nativeSealAtRest(keyBytes, plaintext, aad)
        }
        return runCatching {
            val iv = ByteArray(12).apply { SecureRandom().nextBytes(this) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val secret = SecretKeySpec(keyBytes, "AES")
            cipher.init(Cipher.ENCRYPT_MODE, secret, GCMParameterSpec(128, iv))
            if (aad.isNotEmpty()) cipher.updateAAD(aad)
            val ct = cipher.doFinal(plaintext)
            ByteArray(iv.size + ct.size).apply {
                System.arraycopy(iv, 0, this, 0, iv.size)
                System.arraycopy(ct, 0, this, iv.size, ct.size)
            }
        }.getOrNull()
    }

    fun openAtRest(keyBytes: ByteArray, sealed: ByteArray, aad: ByteArray): ByteArray? {
        if (nativeLoaded) {
            return nativeOpenAtRest(keyBytes, sealed, aad)
        }
        if (sealed.size < 28) return null
        return runCatching {
            val iv = sealed.copyOfRange(0, 12)
            val ct = sealed.copyOfRange(12, sealed.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val secret = SecretKeySpec(keyBytes, "AES")
            cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(128, iv))
            if (aad.isNotEmpty()) cipher.updateAAD(aad)
            cipher.doFinal(ct)
        }.getOrNull()
    }

    fun sha256Hex(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(StandardCharsets.UTF_8))
        return toHex(digest)
    }

    private fun compressTfz1Kotlin(input: ByteArray): ByteArray {
        val n = input.size
        val compressed = java.io.ByteArrayOutputStream(n)
        var i = 0
        while (i < n) {
            var flags = 0
            val block = java.io.ByteArrayOutputStream(16)
            var bit = 0
            while (bit < 8 && i < n) {
                var bestLen = 0
                var bestDist = 0
                if (i + 3 <= n) {
                    val winStart = maxOf(0, i - 4095)
                    val maxLen = minOf(18, n - i)
                    var j = i
                    while (j > winStart) {
                        val pos = j - 1
                        if (input[pos] == input[i]) {
                            var mlen = 1
                            while (mlen < maxLen && input[pos + mlen] == input[i + mlen]) {
                                mlen++
                            }
                            if (mlen >= 3 && mlen > bestLen) {
                                bestLen = mlen
                                bestDist = i - pos
                                if (bestLen == maxLen) break
                            }
                        }
                        j--
                    }
                }
                if (bestLen >= 3 && bestDist in 1..4095) {
                    flags = flags or (1 shl bit)
                    val token = ((bestDist and 0x0FFF) shl 4) or ((bestLen - 3) and 0x0F)
                    block.write((token ushr 8) and 0xFF)
                    block.write(token and 0xFF)
                    i += bestLen
                } else {
                    block.write(input[i].toInt() and 0xFF)
                    i++
                }
                bit++
            }
            compressed.write(flags)
            compressed.write(block.toByteArray())
        }
        val lzBytes = compressed.toByteArray()
        val useLz = lzBytes.size < n
        val body = if (useLz) lzBytes else input
        val out = ByteArray(9 + body.size)
        out[0] = 'T'.code.toByte()
        out[1] = 'F'.code.toByte()
        out[2] = 'Z'.code.toByte()
        out[3] = '1'.code.toByte()
        out[4] = (n and 0xFF).toByte()
        out[5] = ((n ushr 8) and 0xFF).toByte()
        out[6] = ((n ushr 16) and 0xFF).toByte()
        out[7] = ((n ushr 24) and 0xFF).toByte()
        out[8] = if (useLz) 1 else 0
        System.arraycopy(body, 0, out, 9, body.size)
        return out
    }

    private fun decompressTfz1Kotlin(input: ByteArray, maxOutLen: Int): ByteArray? {
        if (input.size < 9) return null
        if (input[0] != 'T'.code.toByte() || input[1] != 'F'.code.toByte() ||
            input[2] != 'Z'.code.toByte() || input[3] != '1'.code.toByte()
        ) return null
        val origLen = (input[4].toInt() and 0xFF) or
            ((input[5].toInt() and 0xFF) shl 8) or
            ((input[6].toInt() and 0xFF) shl 16) or
            ((input[7].toInt() and 0xFF) shl 24)
        if (origLen < 0 || origLen > maxOutLen) return null
        val mode = input[8].toInt() and 0xFF
        if (mode == 0) {
            if (input.size - 9 != origLen) return null
            return input.copyOfRange(9, input.size)
        }
        if (mode != 1) return null
        val out = ByteArray(origLen)
        var outPos = 0
        var pos = 9
        while (pos < input.size && outPos < origLen) {
            val flags = input[pos++].toInt() and 0xFF
            var bit = 0
            while (bit < 8 && outPos < origLen) {
                if ((flags and (1 shl bit)) != 0) {
                    if (pos + 1 >= input.size) return null
                    val token = ((input[pos].toInt() and 0xFF) shl 8) or (input[pos + 1].toInt() and 0xFF)
                    pos += 2
                    val dist = (token ushr 4) and 0x0FFF
                    val len = (token and 0x0F) + 3
                    if (dist <= 0 || dist > outPos || outPos + len > origLen) return null
                    for (k in 0 until len) {
                        out[outPos] = out[outPos - dist]
                        outPos++
                    }
                } else {
                    if (pos >= input.size) return null
                    out[outPos++] = input[pos++]
                }
                bit++
            }
        }
        return if (outPos == origLen) out else null
    }

    private fun canon(input: String): String =
        input.trim().lowercase().filter { it.code in 0x20..0x7e && it != '|' }

    private fun hkdfSha256(ikm: ByteArray, info: ByteArray): ByteArray {
        val prk = hmacSha256(ByteArray(32), ikm)
        val okm = hmacSha256(prk, info + byteArrayOf(0x01))
        prk.fill(0)
        return okm
    }

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    private fun toHex(bytes: ByteArray): String {
        val chars = "0123456789abcdef"
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xff
            sb.append(chars[v ushr 4])
            sb.append(chars[v and 0x0f])
        }
        return sb.toString()
    }
}
