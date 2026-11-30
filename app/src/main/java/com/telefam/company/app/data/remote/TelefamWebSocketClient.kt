package com.telefam.company.app.data.remote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

sealed interface TelefamWsEvent {
    data class NewMessage(val message: ChatMessageDto) : TelefamWsEvent
    data class MessageStatus(
        val conversationId: String,
        val messageId: String,
        val status: String
    ) : TelefamWsEvent

    data class Typing(
        val conversationId: String,
        val userId: String,
        val typing: Boolean
    ) : TelefamWsEvent

    data class Presence(
        val userId: String,
        val online: Boolean
    ) : TelefamWsEvent

    data class ViewOnceConsumed(
        val conversationId: String,
        val messageId: String
    ) : TelefamWsEvent

    data class DisappearingChanged(
        val conversationId: String,
        val ttlSeconds: Long
    ) : TelefamWsEvent

    data class MessageReaction(
        val conversationId: String,
        val messageId: String,
        val reactions: List<MessageReactionDto>
    ) : TelefamWsEvent

    data class MessageEdited(
        val conversationId: String,
        val messageId: String,
        val senderId: String,
        val e2eeProtocol: String,
        val ciphertextB64: String,
        val editedAtMs: Long
    ) : TelefamWsEvent

    data class ConversationPinned(
        val conversationId: String,
        val pinnedMessageId: String
    ) : TelefamWsEvent

    data class MessageDeleted(
        val conversationId: String,
        val messageId: String,
        val scope: String
    ) : TelefamWsEvent

    data class PeerPrivacyUpdated(
        val peerUserId: String,
        val allowCopy: Boolean,
        val allowForward: Boolean,
        val allowScreenshot: Boolean,
        val allowSaveMedia: Boolean
    ) : TelefamWsEvent

    data class SecurityLockout(val reason: String) : TelefamWsEvent
}

/**
 * Silent real-time WebSocket client connecting to Go's sharded RFC 6455 WSHub.
 * Reconnects silently with exponential backoff; never surfaces noisy connection states to UI.
 */
class TelefamWebSocketClient(
    private val okHttpClient: OkHttpClient,
    private val tokenProvider: () -> String?
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _events = MutableSharedFlow<TelefamWsEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<TelefamWsEvent> = _events.asSharedFlow()

    private val running = AtomicBoolean(false)
    private val attemptCounter = AtomicInteger(0)

    @Volatile
    private var activeSocket: WebSocket? = null

    @Volatile
    var onConnected: (() -> Unit)? = null

    private var reconnectJob: Job? = null

    fun start() {
        if (!running.compareAndSet(false, true)) {
            if (activeSocket == null) {
                connectInternal()
            }
            return
        }
        connectInternal()
    }

    fun stop() {
        running.set(false)
        reconnectJob?.cancel()
        activeSocket?.close(1000, "closed")
        activeSocket = null
    }

    fun ensureConnected() {
        if (!running.get()) {
            start()
        } else if (activeSocket == null) {
            connectInternal()
        }
    }

    fun sendTyping(conversationId: String, peerUserId: String, typing: Boolean) {
        val payload = JSONObject().apply {
            put("type", "typing")
            put("conversation_id", conversationId)
            put("peer_user_id", peerUserId)
            put("typing", typing)
        }.toString()
        activeSocket?.send(payload)
    }

    fun sendAckDelivered(conversationId: String, peerUserId: String, messageId: String) {
        val payload = JSONObject().apply {
            put("type", "ack_delivered")
            put("conversation_id", conversationId)
            put("peer_user_id", peerUserId)
            put("message_id", messageId)
        }.toString()
        activeSocket?.send(payload)
    }

    @Synchronized
    private fun connectInternal() {
        if (!running.get()) return
        val token = tokenProvider()?.trim().orEmpty()
        if (token.isEmpty()) return

        activeSocket?.cancel()
        val req = Request.Builder()
            .url(TelefamNetworkClient.webSocketUrl())
            .header("Authorization", "Bearer $token")
            .build()

        activeSocket = okHttpClient.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                attemptCounter.set(0)
                onConnected?.invoke()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                parseAndEmit(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                if (activeSocket == webSocket) {
                    activeSocket = null
                }
                scheduleSilentReconnect()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (activeSocket == webSocket) {
                    activeSocket = null
                }
                scheduleSilentReconnect()
            }
        })
    }

    private fun scheduleSilentReconnect() {
        if (!running.get()) return
        if (reconnectJob?.isActive == true) return
        val attempt = attemptCounter.getAndIncrement().coerceAtMost(5)
        val delayMs = (1000L shl attempt).coerceAtMost(30_000L)
        reconnectJob = scope.launch {
            delay(delayMs)
            if (running.get() && activeSocket == null) {
                connectInternal()
            }
        }
    }

    internal fun parseAndEmit(raw: String) {
        runCatching {
            val root = JSONObject(raw)
            when (root.optString("type")) {
                "message.new" -> {
                    val m = root.optJSONObject("message") ?: return
                    val reactionsArr = m.optJSONArray("reactions")
                    val reactionsList = if (reactionsArr != null) {
                        buildList(reactionsArr.length()) {
                            for (i in 0 until reactionsArr.length()) {
                                val r = reactionsArr.optJSONObject(i) ?: continue
                                add(
                                    MessageReactionDto(
                                        userId = r.optString("user_id"),
                                        reactionKey = r.optString("reaction_key"),
                                        updatedAtMs = r.optLong("updated_at_ms", 0L)
                                    )
                                )
                            }
                        }
                    } else {
                        emptyList()
                    }
                    _events.tryEmit(
                        TelefamWsEvent.NewMessage(
                            ChatMessageDto(
                                messageId = m.optString("message_id"),
                                conversationId = m.optString("conversation_id"),
                                seqId = m.optLong("seq_id", 0L),
                                senderId = m.optString("sender_id"),
                                recipientId = m.optString("recipient_id"),
                                msgType = m.optString("msg_type", "text"),
                                e2eeProtocol = m.optString("e2ee_protocol", "signal_whisper"),
                                ciphertextB64 = m.optString("ciphertext_b64"),
                                replyToMessageId = m.optString("reply_to_message_id"),
                                isForwarded = m.optBoolean("is_forwarded", false),
                                mediaUrl = m.optString("media_url"),
                                mediaDurationMs = m.optInt("media_duration_ms", 0),
                                status = m.optString("status", "delivered"),
                                viewOnceConsumed = m.optBoolean("view_once_consumed", false),
                                editedAtMs = m.optLong("edited_at_ms", 0L),
                                reactions = reactionsList,
                                expiresAtMs = m.optLong("expires_at_ms", 0L),
                                createdAtMs = m.optLong("created_at_ms", System.currentTimeMillis())
                            )
                        )
                    )
                }
                "message.status" -> {
                    _events.tryEmit(
                        TelefamWsEvent.MessageStatus(
                            conversationId = root.optString("conversation_id"),
                            messageId = root.optString("message_id"),
                            status = root.optString("status", "delivered")
                        )
                    )
                }
                "typing", "typing.update" -> {
                    val senderOrUser = root.optString("sender_id").ifBlank { root.optString("user_id") }
                    _events.tryEmit(
                        TelefamWsEvent.Typing(
                            conversationId = root.optString("conversation_id"),
                            userId = senderOrUser,
                            typing = root.optBoolean("typing", false)
                        )
                    )
                }
                "presence", "presence.update" -> {
                    _events.tryEmit(
                        TelefamWsEvent.Presence(
                            userId = root.optString("user_id"),
                            online = root.optBoolean("online", false)
                        )
                    )
                }
                "voice_once.consumed" -> {
                    _events.tryEmit(
                        TelefamWsEvent.ViewOnceConsumed(
                            conversationId = root.optString("conversation_id"),
                            messageId = root.optString("message_id")
                        )
                    )
                }
                "conversation.disappearing" -> {
                    _events.tryEmit(
                        TelefamWsEvent.DisappearingChanged(
                            conversationId = root.optString("conversation_id"),
                            ttlSeconds = root.optLong("ttl_seconds", 0L)
                        )
                    )
                }
                "message.reaction" -> {
                    val arr = root.optJSONArray("reactions")
                    val list = if (arr != null) {
                        buildList(arr.length()) {
                            for (i in 0 until arr.length()) {
                                val o = arr.optJSONObject(i) ?: continue
                                add(
                                    MessageReactionDto(
                                        userId = o.optString("user_id"),
                                        reactionKey = o.optString("reaction_key"),
                                        updatedAtMs = o.optLong("updated_at_ms", 0L)
                                    )
                                )
                            }
                        }
                    } else {
                        emptyList()
                    }
                    _events.tryEmit(
                        TelefamWsEvent.MessageReaction(
                            conversationId = root.optString("conversation_id"),
                            messageId = root.optString("message_id"),
                            reactions = list
                        )
                    )
                }
                "message.edited" -> {
                    _events.tryEmit(
                        TelefamWsEvent.MessageEdited(
                            conversationId = root.optString("conversation_id"),
                            messageId = root.optString("message_id"),
                            senderId = root.optString("sender_id"),
                            e2eeProtocol = root.optString("e2ee_protocol", "signal_whisper"),
                            ciphertextB64 = root.optString("ciphertext_b64"),
                            editedAtMs = root.optLong("edited_at_ms", System.currentTimeMillis())
                        )
                    )
                }
                "conversation.pinned" -> {
                    _events.tryEmit(
                        TelefamWsEvent.ConversationPinned(
                            conversationId = root.optString("conversation_id"),
                            pinnedMessageId = root.optString("pinned_message_id")
                        )
                    )
                }
                "message.deleted" -> {
                    _events.tryEmit(
                        TelefamWsEvent.MessageDeleted(
                            conversationId = root.optString("conversation_id"),
                            messageId = root.optString("message_id"),
                            scope = root.optString("scope", "everyone")
                        )
                    )
                }
                "privacy.updated" -> {
                    _events.tryEmit(
                        TelefamWsEvent.PeerPrivacyUpdated(
                            peerUserId = root.optString("peer_user_id"),
                            allowCopy = root.optBoolean("allow_copy", true),
                            allowForward = root.optBoolean("allow_forward", true),
                            allowScreenshot = root.optBoolean("allow_screenshot", true),
                            allowSaveMedia = root.optBoolean("allow_save_media", true)
                        )
                    )
                }
                "security.lockout" -> {
                    _events.tryEmit(
                        TelefamWsEvent.SecurityLockout(
                            reason = root.optString("reason", "security_risk")
                        )
                    )
                }
            }
        }
    }
}
