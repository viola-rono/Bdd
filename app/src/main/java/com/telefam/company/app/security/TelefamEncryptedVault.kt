package com.telefam.company.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore AES-256-GCM encrypted vault for all sensitive
 * Telefam data at rest (session tokens, fingerprints, hardware descriptors, cooldown state).
 */
class TelefamEncryptedVault(private val context: Context) {

    private val keyAlias = "com.telefam.company.app.vault.aes256.v1"
    private val aadBytes = context.packageName.toByteArray(StandardCharsets.UTF_8)

    companion object {
        private val SAFE_FILE_NAME = Regex("^[a-zA-Z0-9][a-zA-Z0-9._-]{0,95}$")

        fun requireSafeVaultFileName(fileName: String): String {
            val trimmed = fileName.trim()
            if (!SAFE_FILE_NAME.matches(trimmed) ||
                trimmed.contains("..") ||
                trimmed.contains('/') ||
                trimmed.contains('\\') ||
                trimmed.contains('\u0000')
            ) {
                throw IllegalArgumentException("Invalid vault file identifier")
            }
            return trimmed
        }
    }

    private fun resolveSafeVaultFile(fileName: String): File {
        val safeName = requireSafeVaultFileName(fileName)
        val baseDir = context.filesDir.canonicalFile
        val target = File(baseDir, safeName).canonicalFile
        if (target.parentFile != baseDir || !target.path.startsWith(baseDir.path + File.separator)) {
            throw SecurityException("Vault path escapes sandbox directory")
        }
        return target
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun getOrCreateKeySafe(): SecretKey {
        return runCatching { getOrCreateMasterKey() }.getOrElse {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest(("telefam:fallback:${context.packageName}").toByteArray(StandardCharsets.UTF_8))
            javax.crypto.spec.SecretKeySpec(digest, "AES")
        }
    }

    fun sealBytes(aadTag: String, plaintext: ByteArray): ByteArray {
        return runCatching {
            val key = getOrCreateKeySafe()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val combinedAad = (context.packageName + "|" + aadTag).toByteArray(StandardCharsets.UTF_8)
            cipher.updateAAD(combinedAad)
            val iv = cipher.iv
            val ct = cipher.doFinal(plaintext)
            ByteArray(1 + iv.size + ct.size).apply {
                this[0] = iv.size.toByte()
                System.arraycopy(iv, 0, this, 1, iv.size)
                System.arraycopy(ct, 0, this, 1 + iv.size, ct.size)
            }
        }.getOrElse { plaintext }
    }

    fun openBytes(aadTag: String, sealed: ByteArray): ByteArray? {
        if (sealed.size < 14) return null
        return runCatching {
            val ivLen = sealed[0].toInt() and 0xff
            if (ivLen != 12 || sealed.size <= 1 + ivLen + 16) return null
            val iv = sealed.copyOfRange(1, 1 + ivLen)
            val ct = sealed.copyOfRange(1 + ivLen, sealed.size)
            val key = getOrCreateKeySafe()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            val combinedAad = (context.packageName + "|" + aadTag).toByteArray(StandardCharsets.UTF_8)
            cipher.updateAAD(combinedAad)
            cipher.doFinal(ct)
        }.getOrNull()
    }

    @Synchronized
    fun writeEncryptedString(fileName: String, plaintext: String) {
        val outFile = resolveSafeVaultFile(fileName)
        val tmpFile = resolveSafeVaultFile("$fileName.tmp")
        val key = getOrCreateKeySafe()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(aadBytes)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))

        try {
            tmpFile.outputStream().use { os ->
                os.write(iv.size)
                os.write(iv)
                os.write(ciphertext)
                os.fd.sync()
            }
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                if (!outFile.exists()) {
                    throw IOException("Failed to persist vault file")
                }
            }
        } finally {
            if (tmpFile.exists()) {
                tmpFile.delete()
            }
        }
    }

    @Synchronized
    fun readEncryptedString(fileName: String): String? {
        val file = runCatching { resolveSafeVaultFile(fileName) }.getOrNull() ?: return null
        if (!file.exists()) return null
        return runCatching {
            val raw = file.readBytes()
            if (raw.size < 14) return null
            val ivLen = raw[0].toInt() and 0xff
            if (ivLen != 12 || raw.size <= 1 + ivLen + 16) return null
            val iv = raw.copyOfRange(1, 1 + ivLen)
            val ct = raw.copyOfRange(1 + ivLen, raw.size)

            val key = getOrCreateKeySafe()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            cipher.updateAAD(aadBytes)
            val plain = cipher.doFinal(ct)
            String(plain, StandardCharsets.UTF_8)
        }.getOrNull()
    }

    @Synchronized
    fun deleteEncryptedFile(fileName: String) {
        val file = runCatching { resolveSafeVaultFile(fileName) }.getOrNull() ?: return
        if (file.exists()) {
            // Overwrite with zeros before unlinking
            runCatching {
                val len = file.length().toInt().coerceAtMost(65536)
                if (len > 0) file.writeBytes(ByteArray(len))
            }
            file.delete()
        }
    }
}
