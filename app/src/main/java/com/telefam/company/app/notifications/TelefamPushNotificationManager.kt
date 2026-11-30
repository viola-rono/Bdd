package com.telefam.company.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.telefam.company.app.MainActivity
import com.telefam.company.app.R
import com.telefam.company.app.data.remote.RegisterFcmRequestDto
import com.telefam.company.app.data.remote.TelefamAuthApi
import com.telefam.company.app.data.repository.TelefamAuthRepository
import com.telefam.company.app.security.TelefamEncryptedVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TelefamPushNotificationManager(
    private val context: Context,
    private val api: TelefamAuthApi,
    private val authRepository: TelefamAuthRepository,
    private val vault: TelefamEncryptedVault
) {
    companion object {
        const val CHANNEL_MESSAGES = "telefam_messages"
        const val CHANNEL_SECURITY = "telefam_security"
        const val KEY_REMOTE_REPLY = "telefam_remote_reply"

        const val ACTION_REPLY = "com.telefam.company.app.ACTION_NOTIF_REPLY"
        const val ACTION_MARK_READ = "com.telefam.company.app.ACTION_NOTIF_MARK_READ"

        const val EXTRA_CONVERSATION_ID = "extra_open_conversation_id"
        const val EXTRA_PEER_USER_ID = "extra_open_peer_user_id"
        const val EXTRA_PEER_NAME = "extra_open_peer_name"
        const val EXTRA_PEER_USERNAME = "extra_open_peer_username"
        const val EXTRA_MESSAGE_ID = "extra_message_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val fcmTokenFile = "telefam_fcm_token.enc"

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val msgChannel = NotificationChannel(
                CHANNEL_MESSAGES,
                context.getString(R.string.notif_channel_messages_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_messages_desc)
                enableVibration(true)
            }
            val secChannel = NotificationChannel(
                CHANNEL_SECURITY,
                context.getString(R.string.notif_channel_security_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_security_desc)
            }
            nm.createNotificationChannel(msgChannel)
            nm.createNotificationChannel(secChannel)
        }
    }

    fun syncFcmRegistrationIfConfigured() {
        val pending = vault.readEncryptedString(fcmTokenFile)
        if (!pending.isNullOrBlank()) {
            uploadTokenToServer(pending)
        }
        val firebaseAvailable = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)
        if (!firebaseAvailable) return

        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                if (!token.isNullOrBlank()) {
                    onNewFcmToken(token)
                }
            }
        }
    }

    fun onNewFcmToken(token: String) {
        val clean = token.trim()
        if (clean.length < 20) return
        vault.writeEncryptedString(fcmTokenFile, clean)
        uploadTokenToServer(clean)
    }

    private fun uploadTokenToServer(token: String) {
        scope.launch {
            val session = authRepository.restoreSession() ?: return@launch
            val res = runCatching {
                api.registerFcmToken("Bearer ${session.accessToken}", RegisterFcmRequestDto(token))
            }.getOrNull()
            if (res != null && res.isSuccessful && res.body()?.securityLocked == true) {
                authRepository.clearSession()
                showSecurityLockoutNotification()
            }
        }
    }

    fun showIncomingMessageNotification(
        conversationId: String,
        peerUserId: String,
        peerDisplayName: String,
        peerUsername: String,
        messageId: String,
        previewText: String
    ) {
        ensureChannels()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val notifId = conversationId.hashCode()
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CONVERSATION_ID, conversationId)
            putExtra(EXTRA_PEER_USER_ID, peerUserId)
            putExtra(EXTRA_PEER_NAME, peerDisplayName)
            putExtra(EXTRA_PEER_USERNAME, peerUsername)
        }
        val contentPi = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val remoteInput = RemoteInput.Builder(KEY_REMOTE_REPLY)
            .setLabel(context.getString(R.string.notif_reply_hint))
            .build()

        val replyIntent = Intent(context, TelefamNotificationActionReceiver::class.java).apply {
            action = ACTION_REPLY
            putExtra(EXTRA_CONVERSATION_ID, conversationId)
            putExtra(EXTRA_PEER_USER_ID, peerUserId)
            putExtra(EXTRA_MESSAGE_ID, messageId)
            putExtra(EXTRA_NOTIFICATION_ID, notifId)
        }
        val replyPiFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyPi = PendingIntent.getBroadcast(context, notifId + 1, replyIntent, replyPiFlags)
        val replyAction = NotificationCompat.Action.Builder(
            R.drawable.ic_launcher_foreground,
            context.getString(R.string.notif_action_reply),
            replyPi
        ).addRemoteInput(remoteInput).build()

        val readIntent = Intent(context, TelefamNotificationActionReceiver::class.java).apply {
            action = ACTION_MARK_READ
            putExtra(EXTRA_CONVERSATION_ID, conversationId)
            putExtra(EXTRA_PEER_USER_ID, peerUserId)
            putExtra(EXTRA_MESSAGE_ID, messageId)
            putExtra(EXTRA_NOTIFICATION_ID, notifId)
        }
        val readPi = PendingIntent.getBroadcast(
            context,
            notifId + 2,
            readIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val readAction = NotificationCompat.Action.Builder(
            R.drawable.ic_launcher_foreground,
            context.getString(R.string.notif_action_mark_read),
            readPi
        ).build()

        val safeTitle = peerDisplayName.ifBlank { context.getString(R.string.app_name) }
        val safeBody = previewText.ifBlank { context.getString(R.string.notif_new_encrypted_message) }

        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(safeTitle)
            .setContentText(safeBody)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .addAction(replyAction)
            .addAction(readAction)
            .build()

        vault.writeEncryptedString("notif_last_msg_$notifId.enc", messageId)
        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }

    fun cancelMessageNotificationIfMatches(conversationId: String, messageId: String) {
        if (conversationId.isBlank()) return
        val notifId = conversationId.hashCode()
        val keyFile = "notif_last_msg_$notifId.enc"
        val trackedMsgId = vault.readEncryptedString(keyFile)
        if (messageId.isBlank() || trackedMsgId.isNullOrBlank() || trackedMsgId == messageId) {
            runCatching {
                NotificationManagerCompat.from(context).cancel(notifId)
            }
            vault.deleteEncryptedFile(keyFile)
        }
    }

    fun showSecurityLockoutNotification() {
        ensureChannels()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            9901,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_SECURITY)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(context.getString(R.string.notif_security_lockout_title))
            .setContentText(context.getString(R.string.notif_security_lockout_body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(9901, notif)
        }
    }
}
