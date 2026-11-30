package com.telefam.company.app.notifications

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.telefam.company.app.TelefamApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TelefamFcmMessagingService : FirebaseMessagingService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val app = applicationContext as? TelefamApplication ?: return
        app.pushNotificationManager.onNewFcmToken(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val app = applicationContext as? TelefamApplication ?: return
        val data = message.data
        when (data["telefam_event"]) {
            "security_lockout" -> {
                app.authRepository.clearSession()
                app.pushNotificationManager.showSecurityLockoutNotification()
            }
            "message_new" -> {
                val convId = data["conversation_id"].orEmpty()
                val senderId = data["sender_id"].orEmpty()
                val msgId = data["message_id"].orEmpty()
                if (convId.isNotBlank()) {
                    scope.launch {
                        app.chatRepository.handleIncomingPushSync(convId, senderId, msgId)
                    }
                }
            }
            "message_unsent" -> {
                val convId = data["conversation_id"].orEmpty()
                val msgId = data["message_id"].orEmpty()
                if (convId.isNotBlank() && msgId.isNotBlank()) {
                    scope.launch {
                        app.chatRepository.handleRemoteMessageDeleted(convId, msgId)
                    }
                }
            }
        }
    }
}
