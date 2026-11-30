package com.telefam.company.app.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import com.telefam.company.app.data.remote.ChatThemeDto
import com.telefam.company.app.data.remote.PrivacySettingsDto
import com.telefam.company.app.data.remote.TelefamAuthApi
import com.telefam.company.app.security.TelefamEncryptedVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

enum class PrivacyOptionScope(val wire: String, val label: String) {
    ANYONE("anyone", "Anyone"),
    NO_ONE("no_one", "No one");

    companion object {
        fun fromWire(raw: String): PrivacyOptionScope =
            if (raw.trim().equals("no_one", ignoreCase = true)) NO_ONE else ANYONE
    }
}

data class TelefamPrivacySettings(
    val whoCanScreenshot: PrivacyOptionScope = PrivacyOptionScope.ANYONE,
    val onlineIndicators: PrivacyOptionScope = PrivacyOptionScope.ANYONE,
    val typingIndicators: PrivacyOptionScope = PrivacyOptionScope.ANYONE,
    val readReceipt: Boolean = true,
    val forwardMessage: PrivacyOptionScope = PrivacyOptionScope.ANYONE,
    val copyMessage: PrivacyOptionScope = PrivacyOptionScope.ANYONE,
    val saveMedia: PrivacyOptionScope = PrivacyOptionScope.ANYONE,
    val messageRequest: Boolean = true,
    val allowCalls: PrivacyOptionScope = PrivacyOptionScope.ANYONE
) {
    fun toDto(): PrivacySettingsDto = PrivacySettingsDto(
        whoCanScreenshot = whoCanScreenshot.wire,
        onlineIndicators = onlineIndicators.wire,
        typingIndicators = typingIndicators.wire,
        readReceipt = readReceipt,
        forwardMessage = forwardMessage.wire,
        copyMessage = copyMessage.wire,
        saveMedia = saveMedia.wire,
        messageRequest = messageRequest,
        allowCalls = allowCalls.wire
    )

    companion object {
        fun fromDto(dto: PrivacySettingsDto): TelefamPrivacySettings = TelefamPrivacySettings(
            whoCanScreenshot = PrivacyOptionScope.fromWire(dto.whoCanScreenshot),
            onlineIndicators = PrivacyOptionScope.fromWire(dto.onlineIndicators),
            typingIndicators = PrivacyOptionScope.fromWire(dto.typingIndicators),
            readReceipt = dto.readReceipt,
            forwardMessage = PrivacyOptionScope.fromWire(dto.forwardMessage),
            copyMessage = PrivacyOptionScope.fromWire(dto.copyMessage),
            saveMedia = PrivacyOptionScope.fromWire(dto.saveMedia),
            messageRequest = dto.messageRequest,
            allowCalls = PrivacyOptionScope.fromWire(dto.allowCalls)
        )
    }
}

enum class TelefamChatThemeId(val wire: String, val displayTitle: String) {
    CLASSIC_HOME("classic_home", "Cozy Home"),
    SPRING_MEADOW("spring_meadow", "Meadow"),
    WINTER_FROST("winter_frost", "Winter Frost"),
    OCEAN_REEF("ocean_reef", "Ocean Gem"),
    SCHOLAR_CHALK("scholar_chalk", "Scholar"),
    DUSK_BLOSSOM("dusk_blossom", "Blossom"),
    VELVET_NEON("velvet_neon", "Velvet"),
    FESTIVE_HEARTH("festive_hearth", "Hearth"),
    RETRO_ARCADE("retro_arcade", "Arcade");

    companion object {
        fun fromWire(raw: String): TelefamChatThemeId =
            entries.firstOrNull { it.wire.equals(raw.trim(), ignoreCase = true) } ?: CLASSIC_HOME
    }
}

data class TelefamChatThemePreference(
    val themeId: TelefamChatThemeId = TelefamChatThemeId.CLASSIC_HOME,
    val colorMode: AppThemeMode = AppThemeMode.SYSTEM
) {
    fun toDto(): ChatThemeDto = ChatThemeDto(
        themeId = themeId.wire,
        colorMode = colorMode.name.lowercase()
    )

    companion object {
        fun fromDto(dto: ChatThemeDto): TelefamChatThemePreference = TelefamChatThemePreference(
            themeId = TelefamChatThemeId.fromWire(dto.themeId),
            colorMode = when (dto.colorMode.trim().lowercase()) {
                "dark" -> AppThemeMode.DARK
                "light" -> AppThemeMode.LIGHT
                else -> AppThemeMode.SYSTEM
            }
        )
    }
}

data class PreferenceSyncOutcome<T>(
    val data: T,
    val queuedOffline: Boolean = false,
    val errorMessage: String? = null
)

class TelefamPreferencesRepository(
    private val appContext: Context,
    private val api: TelefamAuthApi,
    private val vault: TelefamEncryptedVault,
    private val authRepository: TelefamAuthRepository
) {
    private val privacyCacheFile = "telefam_privacy_settings.enc"
    private val privacyPendingFile = "telefam_privacy_pending.enc"
    private val chatThemeCacheFile = "telefam_chat_theme.enc"
    private val chatThemePendingFile = "telefam_chat_theme_pending.enc"

    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _privacySettingsFlow = MutableStateFlow(loadCachedPrivacySettings())
    val privacySettingsFlow: StateFlow<TelefamPrivacySettings> = _privacySettingsFlow.asStateFlow()

    @Volatile
    private var retryRunning = false

    init {
        registerConnectivityRetry()
    }

    fun loadCachedPrivacySettings(): TelefamPrivacySettings {
        val pending = readPrivacyJson(privacyPendingFile)
        if (pending != null) return pending
        return readPrivacyJson(privacyCacheFile) ?: TelefamPrivacySettings()
    }

    fun hasPendingPrivacySync(): Boolean = vault.readEncryptedString(privacyPendingFile) != null

    fun loadCachedChatTheme(): TelefamChatThemePreference {
        val pending = readThemeJson(chatThemePendingFile)
        if (pending != null) return pending
        return readThemeJson(chatThemeCacheFile) ?: TelefamChatThemePreference(
            themeId = TelefamChatThemeId.CLASSIC_HOME,
            colorMode = authRepository.readThemeMode()
        )
    }

    fun hasPendingThemeSync(): Boolean = vault.readEncryptedString(chatThemePendingFile) != null

    suspend fun fetchPrivacySettings(): TelefamAuthResult<TelefamPrivacySettings> = withContext(Dispatchers.IO) {
        if (hasPendingPrivacySync()) {
            scheduleBackgroundRetry()
            return@withContext TelefamAuthResult.Success(loadCachedPrivacySettings())
        }
        val session = authRepository.restoreSession()
            ?: return@withContext TelefamAuthResult.Success(loadCachedPrivacySettings())

        var bearer = "Bearer ${session.accessToken}"
        val initial = runCatching { api.getPrivacySettings(bearer) }
        val response = if (initial.getOrNull()?.code() == 401) {
            when (val refreshed = authRepository.refreshSession()) {
                is TelefamAuthResult.Success -> {
                    bearer = "Bearer ${refreshed.data.accessToken}"
                    runCatching { api.getPrivacySettings(bearer) }
                }
                is TelefamAuthResult.Failure -> initial
            }
        } else {
            initial
        }

        response.fold(
            onSuccess = { res ->
                val body = res.body()
                if (res.isSuccessful && body != null) {
                    val settings = TelefamPrivacySettings.fromDto(body)
                    savePrivacyCompressed(privacyCacheFile, settings)
                    _privacySettingsFlow.value = settings
                    TelefamAuthResult.Success(settings)
                } else {
                    TelefamAuthResult.Failure("Unable to refresh right now. Check your internet connection.")
                }
            },
            onFailure = {
                TelefamAuthResult.Failure("Unable to refresh right now. Check your internet connection.")
            }
        )
    }

    suspend fun savePrivacySettingsOfflineFirst(
        settings: TelefamPrivacySettings
    ): PreferenceSyncOutcome<TelefamPrivacySettings> = withContext(Dispatchers.IO) {
        savePrivacyCompressed(privacyCacheFile, settings)
        _privacySettingsFlow.value = settings

        val session = authRepository.restoreSession()
        if (session == null) {
            savePrivacyCompressed(privacyPendingFile, settings)
            return@withContext PreferenceSyncOutcome(
                data = settings,
                queuedOffline = true,
                errorMessage = "Saved offline. Changes will sync when connected."
            )
        }

        var bearer = "Bearer ${session.accessToken}"
        val dto = settings.toDto()
        val initial = runCatching { api.updatePrivacySettings(bearer, dto) }
        val response = if (initial.getOrNull()?.code() == 401) {
            when (val refreshed = authRepository.refreshSession()) {
                is TelefamAuthResult.Success -> {
                    bearer = "Bearer ${refreshed.data.accessToken}"
                    runCatching { api.updatePrivacySettings(bearer, dto) }
                }
                is TelefamAuthResult.Failure -> initial
            }
        } else {
            initial
        }

        val res = response.getOrNull()
        if (res != null && res.isSuccessful && res.body() != null) {
            val serverSettings = TelefamPrivacySettings.fromDto(res.body()!!)
            savePrivacyCompressed(privacyCacheFile, serverSettings)
            _privacySettingsFlow.value = serverSettings
            vault.deleteEncryptedFile(privacyPendingFile)
            return@withContext PreferenceSyncOutcome(data = serverSettings)
        }

        if (res?.code() == 429) {
            savePrivacyCompressed(privacyPendingFile, settings)
            scheduleBackgroundRetry()
            return@withContext PreferenceSyncOutcome(
                data = settings,
                queuedOffline = true,
                errorMessage = "Too many requests. Changes saved locally and queued to sync."
            )
        }

        savePrivacyCompressed(privacyPendingFile, settings)
        scheduleBackgroundRetry()
        PreferenceSyncOutcome(
            data = settings,
            queuedOffline = true,
            errorMessage = "Saved offline. Will retry sync automatically."
        )
    }

    suspend fun fetchChatTheme(): TelefamAuthResult<TelefamChatThemePreference> = withContext(Dispatchers.IO) {
        if (hasPendingThemeSync()) {
            scheduleBackgroundRetry()
            return@withContext TelefamAuthResult.Success(loadCachedChatTheme())
        }
        val session = authRepository.restoreSession()
            ?: return@withContext TelefamAuthResult.Success(loadCachedChatTheme())

        var bearer = "Bearer ${session.accessToken}"
        val initial = runCatching { api.getChatTheme(bearer) }
        val response = if (initial.getOrNull()?.code() == 401) {
            when (val refreshed = authRepository.refreshSession()) {
                is TelefamAuthResult.Success -> {
                    bearer = "Bearer ${refreshed.data.accessToken}"
                    runCatching { api.getChatTheme(bearer) }
                }
                is TelefamAuthResult.Failure -> initial
            }
        } else {
            initial
        }

        response.fold(
            onSuccess = { res ->
                val body = res.body()
                if (res.isSuccessful && body != null) {
                    val pref = TelefamChatThemePreference.fromDto(body)
                    saveThemeCompressed(chatThemeCacheFile, pref)
                    TelefamAuthResult.Success(pref)
                } else {
                    TelefamAuthResult.Failure("Unable to refresh right now. Check your internet connection.")
                }
            },
            onFailure = {
                TelefamAuthResult.Failure("Unable to refresh right now. Check your internet connection.")
            }
        )
    }

    suspend fun saveChatThemeOfflineFirst(
        preference: TelefamChatThemePreference
    ): PreferenceSyncOutcome<TelefamChatThemePreference> = withContext(Dispatchers.IO) {
        saveThemeCompressed(chatThemeCacheFile, preference)
        authRepository.saveThemeMode(preference.colorMode)

        val session = authRepository.restoreSession()
        if (session == null) {
            saveThemeCompressed(chatThemePendingFile, preference)
            return@withContext PreferenceSyncOutcome(
                data = preference,
                queuedOffline = true,
                errorMessage = "Saved offline. Theme will sync when connected."
            )
        }

        var bearer = "Bearer ${session.accessToken}"
        val dto = preference.toDto()
        val initial = runCatching { api.updateChatTheme(bearer, dto) }
        val response = if (initial.getOrNull()?.code() == 401) {
            when (val refreshed = authRepository.refreshSession()) {
                is TelefamAuthResult.Success -> {
                    bearer = "Bearer ${refreshed.data.accessToken}"
                    runCatching { api.updateChatTheme(bearer, dto) }
                }
                is TelefamAuthResult.Failure -> initial
            }
        } else {
            initial
        }

        val res = response.getOrNull()
        if (res != null && res.isSuccessful && res.body() != null) {
            val synced = TelefamChatThemePreference.fromDto(res.body()!!)
            saveThemeCompressed(chatThemeCacheFile, synced)
            vault.deleteEncryptedFile(chatThemePendingFile)
            return@withContext PreferenceSyncOutcome(data = synced)
        }

        if (res?.code() == 429) {
            saveThemeCompressed(chatThemePendingFile, preference)
            scheduleBackgroundRetry()
            return@withContext PreferenceSyncOutcome(
                data = preference,
                queuedOffline = true,
                errorMessage = "Too many requests. Theme applied locally and queued to sync."
            )
        }

        saveThemeCompressed(chatThemePendingFile, preference)
        scheduleBackgroundRetry()
        PreferenceSyncOutcome(
            data = preference,
            queuedOffline = true,
            errorMessage = "Saved offline. Will retry sync automatically."
        )
    }

    fun scheduleBackgroundRetry() {
        if (retryRunning) return
        retryRunning = true
        bgScope.launch {
            var backoffMs = 2000L
            try {
                for (attempt in 0 until 4) {
                    val session = authRepository.restoreSession() ?: break
                    val bearer = "Bearer ${session.accessToken}"

                    val pendingPrivacy = readPrivacyJson(privacyPendingFile)
                    if (pendingPrivacy != null) {
                        val res = runCatching {
                            api.updatePrivacySettings(bearer, pendingPrivacy.toDto())
                        }.getOrNull()
                        if (res != null && res.isSuccessful) {
                            vault.deleteEncryptedFile(privacyPendingFile)
                        }
                    }

                    val pendingTheme = readThemeJson(chatThemePendingFile)
                    if (pendingTheme != null) {
                        val res = runCatching {
                            api.updateChatTheme(bearer, pendingTheme.toDto())
                        }.getOrNull()
                        if (res != null && res.isSuccessful) {
                            vault.deleteEncryptedFile(chatThemePendingFile)
                        }
                    }

                    if (!hasPendingPrivacySync() && !hasPendingThemeSync()) break
                    delay(backoffMs)
                    backoffMs *= 2
                }
            } finally {
                retryRunning = false
            }
        }
    }

    private fun registerConnectivityRetry() {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (hasPendingPrivacySync() || hasPendingThemeSync()) {
                        scheduleBackgroundRetry()
                    }
                }
            })
        }
    }

    private fun savePrivacyCompressed(fileName: String, s: TelefamPrivacySettings) {
        val json = JSONObject().apply {
            put("screenshot", s.whoCanScreenshot.wire)
            put("online", s.onlineIndicators.wire)
            put("typing", s.typingIndicators.wire)
            put("read_receipt", s.readReceipt)
            put("forward", s.forwardMessage.wire)
            put("copy", s.copyMessage.wire)
            put("save_media", s.saveMedia.wire)
            put("msg_req", s.messageRequest)
            put("calls", s.allowCalls.wire)
        }.toString()
        val gzOut = ByteArrayOutputStream()
        GZIPOutputStream(gzOut).use { it.write(json.toByteArray(StandardCharsets.UTF_8)) }
        vault.writeEncryptedString(fileName, Base64.getEncoder().encodeToString(gzOut.toByteArray()))
    }

    private fun readPrivacyJson(fileName: String): TelefamPrivacySettings? {
        val encoded = vault.readEncryptedString(fileName) ?: return null
        return runCatching {
            val gz = Base64.getDecoder().decode(encoded)
            val jsonStr = String(GZIPInputStream(gz.inputStream()).use { it.readBytes() }, StandardCharsets.UTF_8)
            val obj = JSONObject(jsonStr)
            TelefamPrivacySettings(
                whoCanScreenshot = PrivacyOptionScope.fromWire(obj.optString("screenshot", "anyone")),
                onlineIndicators = PrivacyOptionScope.fromWire(obj.optString("online", "anyone")),
                typingIndicators = PrivacyOptionScope.fromWire(obj.optString("typing", "anyone")),
                readReceipt = obj.optBoolean("read_receipt", true),
                forwardMessage = PrivacyOptionScope.fromWire(obj.optString("forward", "anyone")),
                copyMessage = PrivacyOptionScope.fromWire(obj.optString("copy", "anyone")),
                saveMedia = PrivacyOptionScope.fromWire(obj.optString("save_media", "anyone")),
                messageRequest = obj.optBoolean("msg_req", true),
                allowCalls = PrivacyOptionScope.fromWire(obj.optString("calls", "anyone"))
            )
        }.getOrNull()
    }

    private fun saveThemeCompressed(fileName: String, pref: TelefamChatThemePreference) {
        val json = JSONObject().apply {
            put("theme_id", pref.themeId.wire)
            put("color_mode", pref.colorMode.name)
        }.toString()
        val gzOut = ByteArrayOutputStream()
        GZIPOutputStream(gzOut).use { it.write(json.toByteArray(StandardCharsets.UTF_8)) }
        vault.writeEncryptedString(fileName, Base64.getEncoder().encodeToString(gzOut.toByteArray()))
    }

    private fun readThemeJson(fileName: String): TelefamChatThemePreference? {
        val encoded = vault.readEncryptedString(fileName) ?: return null
        return runCatching {
            val gz = Base64.getDecoder().decode(encoded)
            val jsonStr = String(GZIPInputStream(gz.inputStream()).use { it.readBytes() }, StandardCharsets.UTF_8)
            val obj = JSONObject(jsonStr)
            val mode = runCatching {
                AppThemeMode.valueOf(obj.optString("color_mode", AppThemeMode.SYSTEM.name))
            }.getOrDefault(AppThemeMode.SYSTEM)
            TelefamChatThemePreference(
                themeId = TelefamChatThemeId.fromWire(obj.optString("theme_id", "classic_home")),
                colorMode = mode
            )
        }.getOrNull()
    }
}
