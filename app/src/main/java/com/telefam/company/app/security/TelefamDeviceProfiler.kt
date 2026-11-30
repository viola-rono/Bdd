package com.telefam.company.app.security

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.telefam.company.app.engine.TelefamNativeBridge
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom
import java.util.Base64

data class TelefamDeviceSnapshot(
    val deviceName: String,
    val model: String,
    val manufacturer: String,
    val hardware: String,
    val board: String,
    val imeiDigest: String,
    val androidIdDigest: String,
    val deviceFingerprint: String,
    val networkFingerprint: String
)

/**
 * Collects device hardware profile, device name, scoped identifiers, and optional
 * legacy IMEI (API <= 28 with READ_PHONE_STATE) safely without violating Play policies
 * or throwing SecurityException on Android 10+. All raw identifiers are hashed via the
 * Telefam C++ core engine before transmission and persisted encrypted at rest.
 */
class TelefamDeviceProfiler(
    private val context: Context,
    private val vault: TelefamEncryptedVault
) {
    private val keyFile = "telefam_fp_seed.enc"

    private fun getOrCreateClientSeed(): ByteArray {
        val existing = vault.readEncryptedString(keyFile)
        if (!existing.isNullOrBlank()) {
            return runCatching { Base64.getDecoder().decode(existing) }.getOrNull()
                ?: generateAndStoreSeed()
        }
        return generateAndStoreSeed()
    }

    private fun generateAndStoreSeed(): ByteArray {
        val seed = ByteArray(32).apply { SecureRandom().nextBytes(this) }
        vault.writeEncryptedString(keyFile, Base64.getEncoder().encodeToString(seed))
        return seed
    }

    @SuppressLint("HardwareIds")
    fun collectSnapshot(): TelefamDeviceSnapshot {
        val seed = getOrCreateClientSeed()
        val deviceName = resolveDeviceName()
        val model = Build.MODEL.orEmpty()
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val hardware = "${Build.HARDWARE}|${Build.SUPPORTED_ABIS.joinToString(",")}"
        val board = Build.BOARD.orEmpty()

        val rawAndroidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty()
        val androidIdDigest = TelefamNativeBridge.sha256Hex("aid:$rawAndroidId")

        val rawImei = resolveImeiSafely()
        val imeiDigest = if (rawImei.isNotEmpty()) {
            TelefamNativeBridge.sha256Hex("imei:$rawImei")
        } else {
            TelefamNativeBridge.sha256Hex("hw-attest:$androidIdDigest:$hardware:$board")
        }

        val deviceFingerprint = TelefamNativeBridge.computeDeviceFingerprint(
            masterKey = seed,
            deviceName = deviceName,
            model = model,
            manufacturer = manufacturer,
            hardware = hardware,
            board = board,
            imei = imeiDigest,
            androidId = androidIdDigest
        )

        val netSignature = resolveNetworkSignature()
        val networkFingerprint = TelefamNativeBridge.computeNetworkFingerprint(seed, netSignature)
        seed.fill(0)

        return TelefamDeviceSnapshot(
            deviceName = deviceName,
            model = model,
            manufacturer = manufacturer,
            hardware = hardware,
            board = board,
            imeiDigest = imeiDigest,
            androidIdDigest = androidIdDigest,
            deviceFingerprint = deviceFingerprint,
            networkFingerprint = networkFingerprint
        )
    }

    private fun resolveDeviceName(): String {
        val globalName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            runCatching {
                Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
            }.getOrNull()
        } else {
            null
        }
        return globalName?.takeIf { it.isNotBlank() }
            ?: "${Build.MANUFACTURER} ${Build.MODEL}".trim()
    }

    @Suppress("DEPRECATION")
    @SuppressLint("HardwareIds", "MissingPermission")
    private fun resolveImeiSafely(): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Android 10+ restricts IMEI exclusively to privileged system apps.
            return ""
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return ""

        return runCatching {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                tm?.imei.orEmpty()
            } else {
                tm?.deviceId.orEmpty()
            }
        }.getOrDefault("")
    }

    private fun resolveNetworkSignature(): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val active = cm?.activeNetwork
        val caps = active?.let { cm.getNetworkCapabilities(it) }
        val transport = when {
            caps == null -> "none"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "vpn"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            else -> "other"
        }

        val localIp = runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { !it.isLoopbackAddress && it is Inet4Address }
                ?.hostAddress
                .orEmpty()
        }.getOrDefault("")

        return "$transport|$localIp"
    }
}
