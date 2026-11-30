package com.telefam.company.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.telefam.company.app.TelefamApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TelefamNotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? TelefamApplication ?: return
        val convId = intent.getStringExtra(TelefamPushNotificationManager.EXTRA_CONVERSATION_ID).orEmpty()
        val peerUserId = intent.getStringExtra(TelefamPushNotificationManager.EXTRA_PEER_USER_ID).orEmpty()
        val msgId = intent.getStringExtra(TelefamPushNotificationManager.EXTRA_MESSAGE_ID).orEmpty()
        val notifId = intent.getIntExtra(TelefamPushNotificationManager.EXTRA_NOTIFICATION_ID, 0)

        if (convId.isBlank()) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    TelefamPushNotificationManager.ACTION_REPLY -> {
                        val results = RemoteInput.getResultsFromIntent(intent)
                        val replyText = results?.getCharSequence(TelefamPushNotificationManager.KEY_REMOTE_REPLY)
                            ?.toString()?.trim().orEmpty()
                        if (replyText.isNotBlank() && peerUserId.isNotBlank()) {
                            app.chatRepository.sendTextMessage(
                                conversationId = convId,
                                peerUserId = peerUserId,
                                text = replyText,
                                replyToMessageId = msgId.ifBlank { null }
                            )
                        }
                        if (msgId.isNotBlank()) {
                            app.chatRepository.markConversationRead(convId, msgId)
                        }
                    }
                    TelefamPushNotificationManager.ACTION_MARK_READ -> {
                        if (msgId.isNotBlank()) {
                            app.chatRepository.markConversationRead(convId, msgId)
                        }
                    }
                }
                if (notifId != 0) {
                    NotificationManagerCompat.from(context).cancel(notifId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
