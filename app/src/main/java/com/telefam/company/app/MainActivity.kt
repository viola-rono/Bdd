package com.telefam.company.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.telefam.company.app.data.repository.AppThemeMode
import com.telefam.company.app.notifications.TelefamPushNotificationManager
import com.telefam.company.app.ui.auth.AuthStage
import com.telefam.company.app.ui.auth.TelefamAuthViewModel
import com.telefam.company.app.ui.auth.TelefamContactsViewModel
import com.telefam.company.app.ui.auth.TelefamOtherProfileViewModel
import com.telefam.company.app.ui.auth.TelefamOwnerProfileViewModel
import com.telefam.company.app.ui.auth.TelefamPreferencesViewModel
import com.telefam.company.app.ui.auth.TelefamRootScreen
import com.telefam.company.app.ui.chat.TelefamChatViewModel
import com.telefam.company.app.ui.theme.TelefamTheme

class MainActivity : ComponentActivity() {

    private val authViewModel: TelefamAuthViewModel by viewModels {
        TelefamAuthViewModel.Factory((application as TelefamApplication).authRepository)
    }

    private val contactsViewModel: TelefamContactsViewModel by viewModels {
        TelefamContactsViewModel.Factory((application as TelefamApplication).contactsRepository)
    }

    private val profileViewModel: TelefamOwnerProfileViewModel by viewModels {
        val app = application as TelefamApplication
        TelefamOwnerProfileViewModel.Factory(app.authRepository, app.contactsRepository)
    }

    private val otherProfileViewModel: TelefamOtherProfileViewModel by viewModels {
        TelefamOtherProfileViewModel.Factory((application as TelefamApplication).contactsRepository)
    }

    private val preferencesViewModel: TelefamPreferencesViewModel by viewModels {
        val app = application as TelefamApplication
        TelefamPreferencesViewModel.Factory(app.preferencesRepository, app.authRepository)
    }

    private val chatViewModel: TelefamChatViewModel by viewModels {
        val app = application as TelefamApplication
        TelefamChatViewModel.Factory(
            chatRepository = app.chatRepository,
            stickerRepository = app.stickerRepository,
            preferencesRepository = app.preferencesRepository,
            authRepository = app.authRepository,
            contactsRepository = app.contactsRepository
        )
    }

    private val legacyPhoneStateLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Gracefully continue regardless of grant/deny */ }

    private val postNotificationsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Gracefully continue regardless of grant/deny */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        requestLegacyPhoneStateIfEligible()
        handleDeepLink(intent)

        setContent {
            val state by authViewModel.uiState.collectAsStateWithLifecycle()
            LaunchedEffect(state.stage) {
                if (state.stage == AuthStage.HOME) {
                    requestPostNotificationsIfEligible()
                }
            }
            val systemDark = isSystemInDarkTheme()
            val useDark = when (state.themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
            }
            TelefamTheme(darkTheme = useDark) {
                TelefamRootScreen(
                    viewModel = authViewModel,
                    contactsViewModel = contactsViewModel,
                    profileViewModel = profileViewModel,
                    otherProfileViewModel = otherProfileViewModel,
                    preferencesViewModel = preferencesViewModel,
                    chatViewModel = chatViewModel
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLink(intent)
    }

    private fun handleDeepLink(intent: Intent?) {
        val peerUserId = intent?.getStringExtra(TelefamPushNotificationManager.EXTRA_PEER_USER_ID).orEmpty()
        if (peerUserId.isNotBlank()) {
            val peerName = intent?.getStringExtra(TelefamPushNotificationManager.EXTRA_PEER_NAME).orEmpty()
            val peerUsername = intent?.getStringExtra(TelefamPushNotificationManager.EXTRA_PEER_USERNAME).orEmpty()
            chatViewModel.openChatWithPeer(
                peerUserId = peerUserId,
                peerDisplayName = peerName,
                peerUsername = peerUsername
            )
            return
        }

        val uri = intent?.data ?: return
        if (uri.scheme == "telefam" && uri.host == "verify" ||
            uri.scheme == "https" && uri.host == "telefam.company" && uri.path?.startsWith("/verify") == true
        ) {
            val token = uri.getQueryParameter("token")
            val email = uri.getQueryParameter("email")
            authViewModel.handleVerificationDeepLink(token, email)
        }
    }

    private fun requestLegacyPhoneStateIfEligible() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.READ_PHONE_STATE
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                legacyPhoneStateLauncher.launch(Manifest.permission.READ_PHONE_STATE)
            }
        }
    }

    private fun requestPostNotificationsIfEligible() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                postNotificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
