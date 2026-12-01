package com.telefam.company.app

import android.app.Application
import com.telefam.company.app.audio.TelefamChatAudioEngine
import com.telefam.company.app.data.local.TelefamChatDatabase
import com.telefam.company.app.data.remote.TelefamAuthAuthenticator
import com.telefam.company.app.data.remote.KlipdropStickerClient
import com.telefam.company.app.data.remote.TelefamNetworkClient
import com.telefam.company.app.data.remote.TelefamWebSocketClient
import com.telefam.company.app.data.repository.TelefamAuthRepository
import com.telefam.company.app.data.repository.TelefamChatRepository
import com.telefam.company.app.data.repository.TelefamContactsRepository
import com.telefam.company.app.data.repository.TelefamPreferencesRepository
import com.telefam.company.app.data.repository.TelefamStickerRepository
import com.telefam.company.app.notifications.TelefamPushNotificationManager
import com.telefam.company.app.security.TelefamDeviceProfiler
import com.telefam.company.app.security.TelefamEncryptedVault
import com.telefam.company.app.security.TelefamMediaSanitizer
import com.telefam.company.app.security.TelefamRateLimitEngine
import com.telefam.company.app.security.TelefamSignalProtocolManager

class TelefamApplication : Application() {

    lateinit var authRepository: TelefamAuthRepository
        private set

    lateinit var contactsRepository: TelefamContactsRepository
        private set

    lateinit var preferencesRepository: TelefamPreferencesRepository
        private set

    lateinit var stickerRepository: TelefamStickerRepository
        private set

    lateinit var pushNotificationManager: TelefamPushNotificationManager
        private set

    lateinit var chatRepository: TelefamChatRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val vault = TelefamEncryptedVault(this)
        val profiler = TelefamDeviceProfiler(this, vault)
        val rateLimiter = TelefamRateLimitEngine(vault)
        val mediaSanitizer = TelefamMediaSanitizer(this, vault)
        val deviceFingerprintProvider: () -> String = {
            authRepository.restoreSession()?.deviceFingerprint
                ?: profiler.collectSnapshot().deviceFingerprint
        }
        // Keep refresh calls on an independent dispatcher: OkHttp authenticators run on a
        // request thread, and a burst of expired-token calls must not starve the refresh itself.
        val refreshApi = TelefamNetworkClient.createAuthApi(
            deviceFingerprintProvider = deviceFingerprintProvider,
            sharedClient = TelefamNetworkClient.createOkHttpClient(deviceFingerprintProvider)
        )
        val sessionAuthenticator = TelefamAuthAuthenticator { authRepository }
        val sharedHttpClient = TelefamNetworkClient.createOkHttpClient(
            deviceFingerprintProvider = deviceFingerprintProvider,
            authenticator = sessionAuthenticator
        )
        val api = TelefamNetworkClient.createAuthApi(
            deviceFingerprintProvider = deviceFingerprintProvider,
            sharedClient = sharedHttpClient
        )
        authRepository = TelefamAuthRepository(
            appContext = this,
            api = api,
            profiler = profiler,
            rateLimiter = rateLimiter,
            vault = vault,
            mediaSanitizer = mediaSanitizer,
            refreshApi = refreshApi
        )
        contactsRepository = TelefamContactsRepository(
            appContext = this,
            api = api,
            vault = vault,
            authRepository = authRepository
        )
        preferencesRepository = TelefamPreferencesRepository(
            appContext = this,
            api = api,
            vault = vault,
            authRepository = authRepository
        )

        val chatDb = TelefamChatDatabase.getInstance(this)
        val chatDao = chatDb.chatDao()
        val signalManager = TelefamSignalProtocolManager(chatDao, vault)
        val klipdropClient = KlipdropStickerClient(sharedHttpClient)
        stickerRepository = TelefamStickerRepository(this, klipdropClient, chatDao)
        val audioEngine = TelefamChatAudioEngine(this)
        val wsClient = TelefamWebSocketClient(sharedHttpClient) {
            authRepository.restoreSession()?.accessToken
        }
        pushNotificationManager = TelefamPushNotificationManager(
            context = this,
            api = api,
            authRepository = authRepository,
            vault = vault
        ).apply {
            ensureChannels()
        }
        chatRepository = TelefamChatRepository(
            appContext = this,
            api = api,
            chatDao = chatDao,
            signalManager = signalManager,
            vault = vault,
            authRepository = authRepository,
            preferencesRepository = preferencesRepository,
            audioEngine = audioEngine,
            webSocketClient = wsClient,
            pushManager = pushNotificationManager
        )
        authRepository.onSessionCleared = {
            chatRepository.stopRealtimeAndClear()
        }
        chatRepository.startRealtimeIfAuthenticated()
    }
}
