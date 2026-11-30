package com.telefam.company.app.security

import com.telefam.company.app.engine.TelefamNativeBridge
import org.json.JSONObject

data class CooldownStatus(
    val allowed: Boolean,
    val remainingSeconds: Long,
    val nextCooldownSeconds: Int,
    val sendCount: Int
)

/**
 * Client-side encrypted at-rest OTP resend cooldown & rate-limit state machine.
 * Enforces: 1 minute (60s) x 3 -> 15 minutes (900s) -> 1 hour (3600s) -> 1 day (86400s)
 * per account and per device, persisted in AES-256-GCM encrypted storage.
 */
class TelefamRateLimitEngine(private val vault: TelefamEncryptedVault) {

    private val cooldownFile = "telefam_cooldown.enc"

    private data class PersistedCooldown(
        val sendCount: Int,
        val nextAllowedEpochSec: Long,
        val windowResetEpochSec: Long
    )

    @Synchronized
    fun inspectCooldown(email: String, deviceFingerprint: String, nowEpochSec: Long = System.currentTimeMillis() / 1000L): CooldownStatus {
        val key = bucketKey(email, deviceFingerprint)
        val root = loadMap()
        val state = readEntry(root, key)
        if (state == null || (state.windowResetEpochSec != 0L && nowEpochSec >= state.windowResetEpochSec)) {
            return CooldownStatus(
                allowed = true,
                remainingSeconds = 0L,
                nextCooldownSeconds = 60,
                sendCount = 0
            )
        }
        val remaining = (state.nextAllowedEpochSec - nowEpochSec).coerceAtLeast(0L)
        return CooldownStatus(
            allowed = remaining == 0L,
            remainingSeconds = remaining,
            nextCooldownSeconds = TelefamNativeBridge.cooldownSecondsForSendCount(state.sendCount),
            sendCount = state.sendCount
        )
    }

    @Synchronized
    fun recordSend(
        email: String,
        deviceFingerprint: String,
        serverCooldownSeconds: Int? = null,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L
    ): CooldownStatus {
        val key = bucketKey(email, deviceFingerprint)
        val root = loadMap()
        val prev = readEntry(root, key)

        val currentCount = if (prev == null || (prev.windowResetEpochSec != 0L && nowEpochSec >= prev.windowResetEpochSec)) {
            0
        } else {
            prev.sendCount
        }

        val newCount = currentCount + 1
        val clientCooldown = TelefamNativeBridge.cooldownSecondsForSendCount(newCount)
        val effectiveCooldown = maxOf(clientCooldown, serverCooldownSeconds ?: 0)
        val nextAllowed = nowEpochSec + effectiveCooldown
        val windowReset = nowEpochSec + 86400L

        val entryObj = JSONObject().apply {
            put("c", newCount)
            put("n", nextAllowed)
            put("r", windowReset)
        }
        root.put(key, entryObj)
        saveMap(root)

        return CooldownStatus(
            allowed = false,
            remainingSeconds = effectiveCooldown.toLong(),
            nextCooldownSeconds = effectiveCooldown,
            sendCount = newCount
        )
    }

    private fun bucketKey(email: String, deviceFp: String): String {
        val norm = email.trim().lowercase()
        return TelefamNativeBridge.sha256Hex("rl:$norm:$deviceFp")
    }

    private fun readEntry(root: JSONObject, key: String): PersistedCooldown? {
        val obj = root.optJSONObject(key) ?: return null
        return PersistedCooldown(
            sendCount = obj.optInt("c", 0),
            nextAllowedEpochSec = obj.optLong("n", 0L),
            windowResetEpochSec = obj.optLong("r", 0L)
        )
    }

    private fun loadMap(): JSONObject {
        val raw = vault.readEncryptedString(cooldownFile) ?: return JSONObject()
        return runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
    }

    private fun saveMap(root: JSONObject) {
        vault.writeEncryptedString(cooldownFile, root.toString())
    }
}
