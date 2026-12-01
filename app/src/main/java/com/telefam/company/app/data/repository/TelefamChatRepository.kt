package com.telefam.company.app.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import com.telefam.company.app.audio.TelefamChatAudioEngine
import com.telefam.company.app.data.local.ChatDao
import com.telefam.company.app.data.local.ConversationEntity
import com.telefam.company.app.data.local.MessageEntity
import com.telefam.company.app.data.local.OutboxMutationEntity
import com.telefam.company.app.data.remote.BlockUserRequestDto
import com.telefam.company.app.data.remote.ChatMessageDto
import com.telefam.company.app.data.remote.ConsumeViewOnceRequestDto
import com.telefam.company.app.data.remote.DeleteMessageRequestDto
import com.telefam.company.app.data.remote.DisappearingRequestDto
import com.telefam.company.app.data.remote.EditMessageRequestDto
import com.telefam.company.app.data.remote.KlipdropMediaItem
import com.telefam.company.app.data.remote.KlipdropMediaType
import com.telefam.company.app.data.remote.MessageReactionDto
import com.telefam.company.app.data.remote.MuteConversationRequestDto
import com.telefam.company.app.data.remote.OpenConversationRequestDto
import com.telefam.company.app.data.remote.PinMessageRequestDto
import com.telefam.company.app.data.remote.ReactMessageRequestDto
import com.telefam.company.app.data.remote.ReceiptRequestDto
import com.telefam.company.app.data.remote.ReportUserRequestDto
import com.telefam.company.app.data.remote.SendMessageRequestDto
import com.telefam.company.app.data.remote.TelefamAuthApi
import com.telefam.company.app.data.remote.TelefamWebSocketClient
import com.telefam.company.app.data.remote.TelefamWsEvent
import com.telefam.company.app.data.sync.TelefamOutboxSyncScheduler
import com.telefam.company.app.notifications.TelefamPushNotificationManager
import com.telefam.company.app.security.TelefamEncryptedVault
import com.telefam.company.app.security.TelefamSignalProtocolManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.UUID

enum class MessageDeliveryStatus(val wire: String) {
    SENDING("sending"),
    FAILED("failed"),
    SENT("sent"),
    DELIVERED("delivered"),
    SEEN("seen");

    companion object {
        fun fromWire(raw: String): MessageDeliveryStatus = when (raw.lowercase()) {
            "failed" -> FAILED
            "sent" -> SENT
            "delivered" -> DELIVERED
            "seen" -> SEEN
            else -> SENDING
        }
    }
}

enum class ChatMsgType(val wire: String) {
    TEXT("text"),
    STICKER("sticker"),
    GIF("gif"),
    CLIP("clip"),
    VOICE("voice"),
    VOICE_ONCE("voice_once"),
    SYSTEM("system");

    companion object {
        fun fromWire(raw: String): ChatMsgType = entries.firstOrNull {
            it.wire.equals(raw, ignoreCase = true)
        } ?: TEXT
    }
}

data class ReactionBadge(
    val reactionKey: String,
    val count: Int,
    val reactedByMe: Boolean
)

data class ChatConversationSummary(
    val conversationId: String,
    val peerUserId: String,
    val peerDisplayName: String,
    val peerUsername: String,
    val peerAvatarBase64: String,
    val peerOnline: Boolean,
    val disappearingTtlSec: Long,
    val pinnedMessageId: String = "",
    val mutedUntilMs: Long,
    val unreadCount: Int,
    val lastMessageId: String,
    val lastMessageSeq: Long,
    val lastMessagePreview: String,
    val lastMessageType: ChatMsgType,
    val lastMessageStatus: MessageDeliveryStatus,
    val lastMessageOutgoing: Boolean,
    val lastMessageAtMs: Long,
    val isBlocked: Boolean,
    val peerAllowCopy: Boolean = true,
    val peerAllowForward: Boolean = true,
    val peerAllowScreenshot: Boolean = true,
    val peerAllowSaveMedia: Boolean = true,
    val draftText: String = "",
    val draftReplyToId: String = "",
    val draftUpdatedAtMs: Long = 0L
) {
    val isMuted: Boolean
        get() = mutedUntilMs > System.currentTimeMillis() || mutedUntilMs == Long.MAX_VALUE

    val initials: String
        get() {
            val parts = peerDisplayName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return when {
                parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
                parts.isNotEmpty() -> parts[0].take(2).uppercase()
                else -> peerUsername.take(2).uppercase().ifEmpty { "TF" }
            }
        }
}

data class ChatMessageItem(
    val messageId: String,
    val conversationId: String,
    val seqId: Long,
    val senderId: String,
    val recipientId: String,
    val msgType: ChatMsgType,
    val text: String,
    val replyToMessageId: String,
    val replySenderName: String,
    val replySnippet: String,
    val isForwarded: Boolean = false,
    val mediaUrl: String,
    val mediaPreviewUrl: String,
    val mediaExt: String,
    val mediaWidth: Int,
    val mediaHeight: Int,
    val mediaDurationMs: Int,
    val voiceBase64: String,
    val localFilePath: String,
    val status: MessageDeliveryStatus,
    val isOutgoing: Boolean,
    val viewOnceConsumed: Boolean,
    val editedAtMs: Long = 0L,
    val reactions: List<ReactionBadge> = emptyList(),
    val expiresAtMs: Long,
    val createdAtMs: Long
)

class TelefamChatRepository(
    private val appContext: Context,
    private val api: TelefamAuthApi,
    private val chatDao: ChatDao,
    private val signalManager: TelefamSignalProtocolManager,
    private val vault: TelefamEncryptedVault,
    private val authRepository: TelefamAuthRepository,
    private val preferencesRepository: TelefamPreferencesRepository,
    val audioEngine: TelefamChatAudioEngine,
    val webSocketClient: TelefamWebSocketClient,
    private val pushManager: TelefamPushNotificationManager
) {
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val outboxMutex = Mutex()
    private val draftMutex = Mutex()
    private val typingClearJobs = mutableMapOf<String, kotlinx.coroutines.Job>()

    private val _typingByConversation = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val typingByConversation: StateFlow<Map<String, Boolean>> = _typingByConversation.asStateFlow()

    private val _securityLockoutEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val securityLockoutEvents: SharedFlow<Unit> = _securityLockoutEvents.asSharedFlow()

    @Volatile
    var activeConversationId: String? = null

    init {
        webSocketClient.onConnected = {
            bgScope.launch {
                drainOutboxSilently(forceReady = true)
                refreshConversations()
                activeConversationId?.let { syncLatestMessagesPage(it, beforeSeq = null, limit = 30) }
            }
        }
        observeWebSocketEvents()
        registerConnectivityCallback()
    }

    fun startRealtimeIfAuthenticated() {
        val session = authRepository.restoreSession() ?: return
        if (session.accessToken.isBlank()) return
        webSocketClient.start()
        pushManager.syncFcmRegistrationIfConfigured()
        bgScope.launch {
            signalManager.ensureKeysPublished(api, "Bearer ${session.accessToken}")
            drainOutboxSilently(forceReady = true)
            if (hasPendingOutboxMutations()) {
                TelefamOutboxSyncScheduler.enqueue(appContext)
            }
        }
    }

    fun stopRealtimeAndClear() {
        webSocketClient.stop()
        audioEngine.shredAllTempVoiceFiles()
        bgScope.launch {
            chatDao.clearAllChatData()
        }
    }

    fun observeConversations(query: String): Flow<List<ChatConversationSummary>> {
        return chatDao.observeConversations(query.trim()).map { list ->
            list.map { it.toDomain() }
        }
    }

    fun observeMessages(conversationId: String, pageLimit: Int): Flow<List<ChatMessageItem>> {
        return chatDao.observeRecentMessages(
            conversationId = conversationId,
            nowMs = System.currentTimeMillis(),
            limit = pageLimit.coerceIn(15, 500)
        ).map { rows ->
            rows.asReversed().map { it.toDomain() }
        }
    }

    suspend fun getCachedConversation(conversationId: String): ChatConversationSummary? = withContext(Dispatchers.IO) {
        chatDao.getConversation(conversationId)?.toDomain()
    }

    suspend fun getCachedMessage(messageId: String): ChatMessageItem? = withContext(Dispatchers.IO) {
        chatDao.getMessageById(messageId)?.toDomain()
    }

    fun saveDraftAsync(conversationId: String, draftText: String, replyToMessageId: String = "") {
        bgScope.launch {
            saveDraftNow(conversationId, draftText, replyToMessageId)
        }
    }

    suspend fun saveDraftNow(
        conversationId: String,
        draftText: String,
        replyToMessageId: String = ""
    ) = withContext(Dispatchers.IO) {
        if (conversationId.isBlank()) return@withContext
        draftMutex.withLock {
            val clean = draftText.take(4000)
            if (clean.isBlank()) {
                chatDao.updateConversationDraft(
                    conversationId = conversationId,
                    encryptedDraft = ByteArray(0),
                    replyToId = "",
                    updatedAtMs = 0L
                )
            } else {
                val sealed = vault.sealBytes(
                    "conv_draft:$conversationId",
                    clean.toByteArray(StandardCharsets.UTF_8)
                )
                chatDao.updateConversationDraft(
                    conversationId = conversationId,
                    encryptedDraft = sealed,
                    replyToId = replyToMessageId,
                    updatedAtMs = System.currentTimeMillis()
                )
            }
        }
    }

    suspend fun refreshConversations(): TelefamAuthResult<List<ChatConversationSummary>> = withContext(Dispatchers.IO) {
        chatDao.purgeExpiredMessages(System.currentTimeMillis())
        val session = authRepository.restoreSession()
            ?: return@withContext TelefamAuthResult.Failure("An error has occurred. Please try again.")
        val bearer = "Bearer ${session.accessToken}"
        signalManager.ensureKeysPublished(api, bearer)

        runCatching { api.listConversations(bearer, 50) }.fold(
            onSuccess = { res ->
                if (res.code() == 401 || res.code() == 403) {
                    return@fold TelefamAuthResult.Failure("An error has occurred. Please try again.")
                }
                val body = res.body()
                if (!res.isSuccessful || body == null) {
                    return@fold TelefamAuthResult.Failure("An error has occurred. Please try again.")
                }
                if (body.userId.isNotBlank()) {
                    authRepository.saveSessionUserId(body.userId)
                }
                val myId = body.userId.ifBlank { session.userId }
                val entities = body.conversations.map { dto ->
                    val old = chatDao.getConversation(dto.conversationId)
                    var previewText = if (old != null && old.lastMessageId == dto.lastMessageId && dto.lastMessageId.isNotBlank()) {
                        openSealedText("conv_preview:${dto.conversationId}", old.encryptedLastPreview).orEmpty()
                    } else {
                        ""
                    }

                    if (previewText.isBlank() && dto.lastCiphertextB64.isNotBlank()) {
                        val existingMsg = chatDao.getMessageById(dto.lastMessageId)
                        if (existingMsg != null) {
                            previewText = extractPreviewFromEntity(existingMsg)
                        } else if (!dto.lastMessageOutgoing) {
                            val dec = signalManager.decryptMessage(
                                senderUserId = dto.peerUserId,
                                protocol = dto.lastMessageProtocol,
                                ciphertextB64 = dto.lastCiphertextB64
                            )
                            if (dec != null) {
                                val parsed = parseDecryptedPayload(String(dec, StandardCharsets.UTF_8))
                                previewText = previewForPayload(dto.lastMessageType, parsed.text)
                            }
                        }
                    }
                    if (previewText.isBlank() && dto.lastMessageType.isNotBlank()) {
                        previewText = previewForPayload(dto.lastMessageType, "Encrypted message")
                    }

                    ConversationEntity(
                        conversationId = dto.conversationId,
                        peerUserId = dto.peerUserId,
                        peerDisplayName = dto.peerDisplayName,
                        peerUsername = dto.peerUsername,
                        peerAvatarBase64 = dto.peerAvatarBase64.ifBlank { old?.peerAvatarBase64.orEmpty() },
                        peerOnline = dto.peerOnline,
                        disappearingTtlSec = dto.disappearingTtlSec,
                        pinnedMessageId = dto.pinnedMessageId,
                        mutedUntilMs = dto.mutedUntilMs,
                        unreadCount = dto.unreadCount,
                        lastMessageId = dto.lastMessageId,
                        lastMessageSeq = dto.lastMessageSeq,
                        encryptedLastPreview = if (dto.lastMessageId.isBlank()) {
                            ByteArray(0)
                        } else {
                            vault.sealBytes(
                                "conv_preview:${dto.conversationId}",
                                previewText.toByteArray(StandardCharsets.UTF_8)
                            )
                        },
                        lastMessageType = dto.lastMessageType,
                        lastMessageStatus = dto.lastMessageStatus,
                        lastMessageOutgoing = dto.lastMessageOutgoing,
                        lastMessageAtMs = dto.lastMessageAtMs,
                        isBlocked = dto.isBlocked,
                        peerAllowCopy = dto.peerAllowCopy,
                        peerAllowForward = dto.peerAllowForward,
                        peerAllowScreenshot = dto.peerAllowScreenshot,
                        peerAllowSaveMedia = dto.peerAllowSaveMedia,
                        encryptedDraft = old?.encryptedDraft ?: ByteArray(0),
                        draftReplyToId = old?.draftReplyToId.orEmpty(),
                        draftUpdatedAtMs = old?.draftUpdatedAtMs ?: 0L,
                        updatedAtMs = System.currentTimeMillis()
                    )
                }
                chatDao.upsertConversations(entities)
                TelefamAuthResult.Success(entities.map { it.toDomain() })
            },
            onFailure = {
                TelefamAuthResult.Failure("An error has occurred. Please try again.")
            }
        )
    }

    suspend fun openOrCreateConversation(
        peerUserId: String,
        peerDisplayName: String,
        peerUsername: String,
        peerAvatarBase64: String = ""
    ): TelefamAuthResult<ChatConversationSummary> = withContext(Dispatchers.IO) {
        val existing = chatDao.getConversationByPeer(peerUserId)
        val session = authRepository.restoreSession()
            ?: return@withContext if (existing != null) {
                TelefamAuthResult.Success(existing.toDomain())
            } else {
                TelefamAuthResult.Failure("An error has occurred. Please try again.")
            }

        val bearer = "Bearer ${session.accessToken}"
        val res = runCatching { api.openConversation(bearer, OpenConversationRequestDto(peerUserId)) }.getOrNull()
        val body = res?.body()
        if (res != null && res.isSuccessful && body != null && body.conversationId.isNotBlank()) {
            if (existing != null && existing.conversationId != body.conversationId) {
                migrateOfflineConversationId(existing.conversationId, body.conversationId, body.disappearingTtlSec)
            }
            val currentExisting = chatDao.getConversation(body.conversationId) ?: existing
            val entity = ConversationEntity(
                conversationId = body.conversationId,
                peerUserId = peerUserId,
                peerDisplayName = peerDisplayName.ifBlank { currentExisting?.peerDisplayName.orEmpty() },
                peerUsername = peerUsername.ifBlank { currentExisting?.peerUsername.orEmpty() },
                peerAvatarBase64 = peerAvatarBase64.ifBlank { currentExisting?.peerAvatarBase64.orEmpty() },
                peerOnline = currentExisting?.peerOnline ?: false,
                disappearingTtlSec = body.disappearingTtlSec,
                pinnedMessageId = body.pinnedMessageId.ifBlank { currentExisting?.pinnedMessageId.orEmpty() },
                mutedUntilMs = currentExisting?.mutedUntilMs ?: 0L,
                unreadCount = currentExisting?.unreadCount ?: 0,
                lastMessageId = currentExisting?.lastMessageId.orEmpty(),
                lastMessageSeq = currentExisting?.lastMessageSeq ?: 0L,
                encryptedLastPreview = currentExisting?.encryptedLastPreview ?: ByteArray(0),
                lastMessageType = currentExisting?.lastMessageType.orEmpty(),
                lastMessageStatus = currentExisting?.lastMessageStatus ?: "sent",
                lastMessageOutgoing = currentExisting?.lastMessageOutgoing ?: false,
                lastMessageAtMs = currentExisting?.lastMessageAtMs ?: 0L,
                isBlocked = currentExisting?.isBlocked ?: false,
                peerAllowCopy = body.peerAllowCopy,
                peerAllowForward = body.peerAllowForward,
                peerAllowScreenshot = body.peerAllowScreenshot,
                peerAllowSaveMedia = body.peerAllowSaveMedia,
                encryptedDraft = currentExisting?.encryptedDraft ?: ByteArray(0),
                draftReplyToId = currentExisting?.draftReplyToId.orEmpty(),
                draftUpdatedAtMs = currentExisting?.draftUpdatedAtMs ?: 0L,
                updatedAtMs = System.currentTimeMillis()
            )
            chatDao.upsertConversation(entity)
            return@withContext TelefamAuthResult.Success(entity.toDomain())
        }

        if (res?.code() == 403) {
            return@withContext TelefamAuthResult.Failure("This user does not accept messages from non-contacts.")
        }
        if (existing != null) {
            return@withContext TelefamAuthResult.Success(existing.toDomain())
        }
        val localId = UUID.nameUUIDFromBytes("telefam:conv:$peerUserId".toByteArray(StandardCharsets.UTF_8)).toString()
        val offlineConv = ConversationEntity(
            conversationId = localId,
            peerUserId = peerUserId,
            peerDisplayName = peerDisplayName,
            peerUsername = peerUsername,
            peerAvatarBase64 = peerAvatarBase64,
            updatedAtMs = System.currentTimeMillis()
        )
        chatDao.upsertConversation(offlineConv)
        TelefamAuthResult.Success(offlineConv.toDomain())
    }

    suspend fun syncLatestMessagesPage(
        conversationId: String,
        beforeSeq: Long? = null,
        limit: Int = 30
    ): Boolean = withContext(Dispatchers.IO) {
        chatDao.purgeExpiredMessages(System.currentTimeMillis())
        val session = authRepository.restoreSession() ?: return@withContext false
        val bearer = "Bearer ${session.accessToken}"
        val res = runCatching {
            api.getMessagesPaged(bearer, conversationId, beforeSeq, limit)
        }.getOrNull() ?: return@withContext false
        val body = res.body()
        if (!res.isSuccessful || body == null) return@withContext false

        val myId = session.userId
        for (dto in body.messages) {
            persistServerMessage(dto, myId)
        }
        body.hasMore
    }

    suspend fun sendTextMessage(
        conversationId: String,
        peerUserId: String,
        text: String,
        replyToMessageId: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        val clean = text.trim()
        if (clean.isEmpty() || clean.length > 4000) return@withContext false
        val conv = chatDao.getConversation(conversationId) ?: return@withContext false
        if (conv.isBlocked) return@withContext false

        val reply = resolveReplyMeta(replyToMessageId, conv.peerDisplayName)
        val envelope = JSONObject().apply {
            put("t", "text")
            put("body", clean)
            if (reply.first.isNotBlank()) put("rs", reply.first)
            if (reply.second.isNotBlank()) put("rq", reply.second)
        }.toString()

        enqueueAndSendMessage(
            conversation = conv,
            msgType = ChatMsgType.TEXT,
            plaintextJson = envelope,
            previewText = clean,
            replyToMessageId = replyToMessageId.orEmpty(),
            mediaUrl = "",
            mediaDurationMs = 0,
            localFilePath = ""
        )
    }

    suspend fun sendKlipdropMedia(
        conversationId: String,
        item: KlipdropMediaItem,
        replyToMessageId: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        val conv = chatDao.getConversation(conversationId) ?: return@withContext false
        if (conv.isBlocked) return@withContext false
        val msgType = when (item.mediaType) {
            KlipdropMediaType.STICKERS -> ChatMsgType.STICKER
            KlipdropMediaType.GIFS -> ChatMsgType.GIF
            KlipdropMediaType.CLIPS -> ChatMsgType.CLIP
        }
        val reply = resolveReplyMeta(replyToMessageId, conv.peerDisplayName)
        val previewLabel = previewForPayload(msgType.wire, "")
        val url = item.animatableUrl.ifBlank { item.previewUrl }

        val envelope = JSONObject().apply {
            put("t", msgType.wire)
            put("id", item.id)
            put("title", item.title)
            put("url", item.downloadUrl.ifBlank { item.previewUrl })
            put("preview", item.previewUrl.ifBlank { item.downloadUrl })
            put("ext", item.ext)
            put("w", item.width)
            put("h", item.height)
            if (reply.first.isNotBlank()) put("rs", reply.first)
            if (reply.second.isNotBlank()) put("rq", reply.second)
        }.toString()

        enqueueAndSendMessage(
            conversation = conv,
            msgType = msgType,
            plaintextJson = envelope,
            previewText = previewLabel,
            replyToMessageId = replyToMessageId.orEmpty(),
            mediaUrl = url,
            mediaDurationMs = 0,
            localFilePath = item.localCachePath
        )
    }

    suspend fun sendVoiceMessage(
        conversationId: String,
        audioFile: File,
        durationMs: Int,
        viewOnce: Boolean,
        replyToMessageId: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        val conv = chatDao.getConversation(conversationId) ?: return@withContext false
        if (conv.isBlocked || !audioFile.exists() || audioFile.length() == 0L) return@withContext false
        val audioBytes = runCatching { audioFile.readBytes() }.getOrNull() ?: return@withContext false
        if (audioBytes.size > 750 * 1024) {
            return@withContext false
        }
        val audioB64 = Base64.getEncoder().encodeToString(audioBytes)
        val msgType = if (viewOnce) ChatMsgType.VOICE_ONCE else ChatMsgType.VOICE
        val reply = resolveReplyMeta(replyToMessageId, conv.peerDisplayName)
        val previewLabel = previewForPayload(msgType.wire, "")

        val envelope = JSONObject().apply {
            put("t", msgType.wire)
            put("audio_b64", audioB64)
            put("dur", durationMs.coerceAtLeast(300))
            if (reply.first.isNotBlank()) put("rs", reply.first)
            if (reply.second.isNotBlank()) put("rq", reply.second)
        }.toString()

        val sent = enqueueAndSendMessage(
            conversation = conv,
            msgType = msgType,
            plaintextJson = envelope,
            previewText = previewLabel,
            replyToMessageId = replyToMessageId.orEmpty(),
            mediaUrl = "",
            mediaDurationMs = durationMs.coerceAtLeast(300),
            localFilePath = if (viewOnce) "" else audioFile.absolutePath
        )
        if (viewOnce) {
            // Sender must never retain view-once trace locally
            audioEngine.shredFile(audioFile)
        }
        sent
    }

    private suspend fun enqueueAndSendMessage(
        conversation: ConversationEntity,
        msgType: ChatMsgType,
        plaintextJson: String,
        previewText: String,
        replyToMessageId: String,
        mediaUrl: String,
        mediaDurationMs: Int,
        localFilePath: String,
        isForwarded: Boolean = false,
        forwardedFromUserId: String = ""
    ): Boolean {
        val messageId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val myId = authRepository.restoreSession()?.userId.orEmpty()
        val expiresAt = if (conversation.disappearingTtlSec > 0L) {
            now + conversation.disappearingTtlSec * 1000L
        } else {
            0L
        }

        val entity = MessageEntity(
            messageId = messageId,
            conversationId = conversation.conversationId,
            seqId = 0L,
            senderId = myId,
            recipientId = conversation.peerUserId,
            msgType = msgType.wire,
            encryptedBody = vault.sealBytes("msg:$messageId", plaintextJson.toByteArray(StandardCharsets.UTF_8)),
            replyToMessageId = replyToMessageId,
            isForwarded = isForwarded,
            mediaUrl = mediaUrl,
            mediaDurationMs = mediaDurationMs,
            localFilePath = localFilePath,
            status = MessageDeliveryStatus.SENDING.wire,
            isOutgoing = true,
            viewOnceConsumed = false,
            expiresAtMs = expiresAt,
            createdAtMs = now
        )
        chatDao.upsertMessage(entity)

        chatDao.upsertConversation(
            conversation.copy(
                lastMessageId = messageId,
                encryptedLastPreview = vault.sealBytes(
                    "conv_preview:${conversation.conversationId}",
                    previewText.toByteArray(StandardCharsets.UTF_8)
                ),
                lastMessageType = msgType.wire,
                lastMessageStatus = MessageDeliveryStatus.SENDING.wire,
                lastMessageOutgoing = true,
                lastMessageAtMs = now,
                encryptedDraft = if (msgType == ChatMsgType.TEXT) ByteArray(0) else conversation.encryptedDraft,
                draftReplyToId = "",
                draftUpdatedAtMs = if (msgType == ChatMsgType.TEXT) 0L else conversation.draftUpdatedAtMs,
                updatedAtMs = now
            )
        )

        val mutationPayload = JSONObject().apply {
            put("message_id", messageId)
            put("conversation_id", conversation.conversationId)
            put("peer_user_id", conversation.peerUserId)
            put("msg_type", msgType.wire)
            put("plaintext_json", plaintextJson)
            put("reply_to_message_id", replyToMessageId)
            put("is_forwarded", isForwarded)
            put("forwarded_from_user_id", forwardedFromUserId)
            put("media_url", mediaUrl)
            put("media_duration_ms", mediaDurationMs)
        }.toString()

        chatDao.enqueueMutation(
            OutboxMutationEntity(
                mutationType = "send_message",
                encryptedPayload = vault.sealBytes("outbox", mutationPayload.toByteArray(StandardCharsets.UTF_8)),
                createdAtMs = now,
                attemptCount = 0,
                nextAttemptAtMs = 0L
            )
        )

        TelefamOutboxSyncScheduler.enqueue(appContext)
        bgScope.launch { drainOutboxSilently(forceReady = true) }
        return true
    }

    suspend fun refreshPeerPrivacy(peerUserId: String) = withContext(Dispatchers.IO) {
        if (peerUserId.isBlank()) return@withContext
        val session = authRepository.restoreSession() ?: return@withContext
        val res = runCatching {
            api.getPeerPrivacy("Bearer ${session.accessToken}", peerUserId)
        }.getOrNull() ?: return@withContext
        val body = res.body()
        if (res.isSuccessful && body != null) {
            chatDao.updateConversationPeerPrivacy(
                peerUserId = peerUserId,
                allowCopy = body.allowCopy,
                allowForward = body.allowForward,
                allowScreenshot = body.allowScreenshot,
                allowSaveMedia = body.allowSaveMedia
            )
        }
    }

    suspend fun reactToMessage(
        conversationId: String,
        messageId: String,
        reactionKey: String
    ) = withContext(Dispatchers.IO) {
        val msg = chatDao.getMessageById(messageId) ?: return@withContext
        val myId = authRepository.restoreSession()?.userId.orEmpty().ifBlank { "local_me" }
        val existing = parseReactionDtos(msg.reactionsJson).toMutableList()
        val mine = existing.firstOrNull { it.userId == myId }
        val resolvedKey = if (mine != null && mine.reactionKey == reactionKey) "" else reactionKey

        existing.removeAll { it.userId == myId }
        if (resolvedKey.isNotBlank()) {
            existing.add(MessageReactionDto(userId = myId, reactionKey = resolvedKey, updatedAtMs = System.currentTimeMillis()))
        }
        chatDao.updateMessageReactions(messageId, encodeReactionDtos(existing))

        val payload = JSONObject().apply {
            put("conversation_id", conversationId)
            put("message_id", messageId)
            put("reaction_key", resolvedKey)
        }.toString()
        chatDao.enqueueMutation(
            OutboxMutationEntity(
                mutationType = "react_message",
                encryptedPayload = vault.sealBytes("outbox", payload.toByteArray(StandardCharsets.UTF_8)),
                createdAtMs = System.currentTimeMillis()
            )
        )
        TelefamOutboxSyncScheduler.enqueue(appContext)
        bgScope.launch { drainOutboxSilently(forceReady = true) }
    }

    suspend fun editTextMessage(
        conversationId: String,
        messageId: String,
        newText: String
    ): Boolean = withContext(Dispatchers.IO) {
        val clean = newText.trim()
        if (clean.isEmpty() || clean.length > 4000) return@withContext false
        val msg = chatDao.getMessageById(messageId) ?: return@withContext false
        if (!msg.isOutgoing || !msg.msgType.equals(ChatMsgType.TEXT.wire, ignoreCase = true)) {
            return@withContext false
        }
        val conv = chatDao.getConversation(msg.conversationId) ?: return@withContext false
        val currentRaw = openSealedText("msg:$messageId", msg.encryptedBody).orEmpty()
        val envelopeObj = runCatching { JSONObject(currentRaw) }.getOrElse { JSONObject() }.apply {
            put("t", "text")
            put("body", clean)
        }
        val plaintextJson = envelopeObj.toString()
        val now = System.currentTimeMillis()
        val sealedBody = vault.sealBytes("msg:$messageId", plaintextJson.toByteArray(StandardCharsets.UTF_8))
        chatDao.updateMessageEdited(messageId, sealedBody, now)

        if (conv.lastMessageId == messageId) {
            chatDao.updateConversationLastMessageSnapshot(
                conversationId = conv.conversationId,
                lastMessageId = messageId,
                lastMessageSeq = conv.lastMessageSeq,
                encryptedLastPreview = vault.sealBytes(
                    "conv_preview:${conv.conversationId}",
                    clean.toByteArray(StandardCharsets.UTF_8)
                ),
                lastMessageType = ChatMsgType.TEXT.wire,
                lastMessageStatus = conv.lastMessageStatus,
                lastMessageOutgoing = conv.lastMessageOutgoing,
                lastMessageAtMs = conv.lastMessageAtMs,
                updatedAtMs = now
            )
        }

        val payload = JSONObject().apply {
            put("conversation_id", msg.conversationId)
            put("message_id", messageId)
            put("peer_user_id", conv.peerUserId)
            put("plaintext_json", plaintextJson)
        }.toString()
        chatDao.enqueueMutation(
            OutboxMutationEntity(
                mutationType = "edit_message",
                encryptedPayload = vault.sealBytes("outbox", payload.toByteArray(StandardCharsets.UTF_8)),
                createdAtMs = now
            )
        )
        TelefamOutboxSyncScheduler.enqueue(appContext)
        bgScope.launch { drainOutboxSilently(forceReady = true) }
        true
    }

    suspend fun pinMessage(conversationId: String, messageId: String) = withContext(Dispatchers.IO) {
        chatDao.updateConversationPinnedMessage(conversationId, messageId)
        val payload = JSONObject().apply {
            put("conversation_id", conversationId)
            put("message_id", messageId)
        }.toString()
        chatDao.enqueueMutation(
            OutboxMutationEntity(
                mutationType = "pin_message",
                encryptedPayload = vault.sealBytes("outbox", payload.toByteArray(StandardCharsets.UTF_8)),
                createdAtMs = System.currentTimeMillis()
            )
        )
        TelefamOutboxSyncScheduler.enqueue(appContext)
        bgScope.launch { drainOutboxSilently(forceReady = true) }
    }

    suspend fun deleteMessage(
        conversationId: String,
        messageId: String,
        deleteForEveryone: Boolean
    ) = withContext(Dispatchers.IO) {
        val msg = chatDao.getMessageById(messageId)
        val actualConvId = msg?.conversationId?.ifBlank { conversationId } ?: conversationId
        deleteLocalMessageAndRecomputeSummary(actualConvId, messageId)
        pushManager.cancelMessageNotificationIfMatches(actualConvId, messageId)

        val scope = if (deleteForEveryone && msg?.isOutgoing == true) "everyone" else "me"
        val payload = JSONObject().apply {
            put("conversation_id", actualConvId)
            put("message_id", messageId)
            put("scope", scope)
        }.toString()
        chatDao.enqueueMutation(
            OutboxMutationEntity(
                mutationType = "delete_message",
                encryptedPayload = vault.sealBytes("outbox", payload.toByteArray(StandardCharsets.UTF_8)),
                createdAtMs = System.currentTimeMillis()
            )
        )
        TelefamOutboxSyncScheduler.enqueue(appContext)
        bgScope.launch { drainOutboxSilently(forceReady = true) }
    }

    suspend fun forwardMessageToPeer(
        peerUserId: String,
        peerDisplayName: String,
        peerUsername: String,
        peerAvatarBase64: String,
        sourceMessage: ChatMessageItem
    ): Boolean = withContext(Dispatchers.IO) {
        if (sourceMessage.msgType == ChatMsgType.VOICE_ONCE || sourceMessage.msgType == ChatMsgType.SYSTEM) {
            return@withContext false
        }
        val convResult = openOrCreateConversation(
            peerUserId = peerUserId,
            peerDisplayName = peerDisplayName,
            peerUsername = peerUsername,
            peerAvatarBase64 = peerAvatarBase64
        )
        val convSummary = (convResult as? TelefamAuthResult.Success)?.data ?: return@withContext false
        val conv = chatDao.getConversation(convSummary.conversationId) ?: return@withContext false
        if (conv.isBlocked) return@withContext false

        val envelope = JSONObject().apply {
            put("t", sourceMessage.msgType.wire)
            when (sourceMessage.msgType) {
                ChatMsgType.TEXT -> put("body", sourceMessage.text)
                ChatMsgType.STICKER, ChatMsgType.GIF, ChatMsgType.CLIP -> {
                    put("url", sourceMessage.mediaUrl)
                    put("preview", sourceMessage.mediaPreviewUrl.ifBlank { sourceMessage.mediaUrl })
                    put("ext", sourceMessage.mediaExt)
                    put("w", sourceMessage.mediaWidth)
                    put("h", sourceMessage.mediaHeight)
                }
                ChatMsgType.VOICE -> {
                    val audioB64 = sourceMessage.voiceBase64.ifBlank {
                        val f = File(sourceMessage.localFilePath)
                        if (f.exists() && f.length() > 0L) Base64.getEncoder().encodeToString(f.readBytes()) else ""
                    }
                    if (audioB64.isBlank()) return@withContext false
                    put("audio_b64", audioB64)
                    put("dur", sourceMessage.mediaDurationMs.coerceAtLeast(300))
                }
                else -> return@withContext false
            }
        }.toString()

        val preview = previewForPayload(sourceMessage.msgType.wire, sourceMessage.text)
        enqueueAndSendMessage(
            conversation = conv,
            msgType = sourceMessage.msgType,
            plaintextJson = envelope,
            previewText = preview,
            replyToMessageId = "",
            mediaUrl = sourceMessage.mediaUrl,
            mediaDurationMs = sourceMessage.mediaDurationMs,
            localFilePath = sourceMessage.localFilePath,
            isForwarded = true,
            forwardedFromUserId = sourceMessage.senderId
        )
    }

    suspend fun handleRemoteMessageDeleted(conversationId: String, messageId: String) =
        withContext(Dispatchers.IO) {
            deleteLocalMessageAndRecomputeSummary(conversationId, messageId)
            pushManager.cancelMessageNotificationIfMatches(conversationId, messageId)
        }

    private suspend fun deleteLocalMessageAndRecomputeSummary(conversationId: String, messageId: String) {
        val msg = chatDao.getMessageById(messageId)
        if (msg != null && msg.localFilePath.isNotBlank() &&
            (msg.msgType == ChatMsgType.VOICE.wire || msg.msgType == ChatMsgType.VOICE_ONCE.wire)
        ) {
            audioEngine.shredFile(File(msg.localFilePath))
        }
        chatDao.deleteMessageById(messageId)
        chatDao.clearPinnedMessageIfMatches(conversationId, messageId)

        val conv = chatDao.getConversation(conversationId) ?: return
        if (conv.lastMessageId == messageId) {
            val prev = chatDao.getLatestVisibleMessage(conversationId, System.currentTimeMillis())
            if (prev != null) {
                val preview = extractPreviewFromEntity(prev)
                chatDao.updateConversationLastMessageSnapshot(
                    conversationId = conversationId,
                    lastMessageId = prev.messageId,
                    lastMessageSeq = prev.seqId,
                    encryptedLastPreview = vault.sealBytes(
                        "conv_preview:$conversationId",
                        preview.toByteArray(StandardCharsets.UTF_8)
                    ),
                    lastMessageType = prev.msgType,
                    lastMessageStatus = prev.status,
                    lastMessageOutgoing = prev.isOutgoing,
                    lastMessageAtMs = prev.createdAtMs,
                    updatedAtMs = System.currentTimeMillis()
                )
            } else {
                chatDao.updateConversationLastMessageSnapshot(
                    conversationId = conversationId,
                    lastMessageId = "",
                    lastMessageSeq = 0L,
                    encryptedLastPreview = ByteArray(0),
                    lastMessageType = "",
                    lastMessageStatus = "sent",
                    lastMessageOutgoing = false,
                    lastMessageAtMs = 0L,
                    updatedAtMs = System.currentTimeMillis()
                )
            }
        }
    }

    suspend fun markConversationRead(conversationId: String, latestMessageId: String) = withContext(Dispatchers.IO) {
        chatDao.resetUnreadCount(conversationId)
        if (latestMessageId.isBlank()) return@withContext
        val privacy = preferencesRepository.loadCachedPrivacySettings()
        if (!privacy.readReceipt) return@withContext

        chatDao.updateMessageStatus(latestMessageId, MessageDeliveryStatus.SEEN.wire)
        val payload = JSONObject().apply {
            put("conversation_id", conversationId)
            put("message_id", latestMessageId)
            put("status", "seen")
        }.toString()
        chatDao.enqueueMutation(
            OutboxMutationEntity(
                mutationType = "receipt",
                encryptedPayload = vault.sealBytes("outbox", payload.toByteArray(StandardCharsets.UTF_8)),
                createdAtMs = System.currentTimeMillis()
            )
        )
        TelefamOutboxSyncScheduler.enqueue(appContext)
        bgScope.launch { drainOutboxSilently() }
    }

    suspend fun consumeViewOnceVoice(messageId: String) = withContext(Dispatchers.IO) {
        val existing = chatDao.getMessageById(messageId)
        if (existing != null && existing.localFilePath.isNotBlank()) {
            audioEngine.shredFile(File(existing.localFilePath))
        }
        chatDao.shredViewOnceMessage(messageId)
        val payload = JSONObject().put("message_id", messageId).toString()
        chatDao.enqueueMutation(
            OutboxMutationEntity(
                mutationType = "consume_view_once",
                encryptedPayload = vault.sealBytes("outbox", payload.toByteArray(StandardCharsets.UTF_8)),
                createdAtMs = System.currentTimeMillis()
            )
        )
        TelefamOutboxSyncScheduler.enqueue(appContext)
        bgScope.launch { drainOutboxSilently() }
    }

    suspend fun setDisappearingMessages(conversationId: String, ttlSeconds: Long): Boolean = withContext(Dispatchers.IO) {
        val clamped = ttlSeconds.coerceIn(0L, 31_536_000L)
        chatDao.updateConversationDisappearing(conversationId, clamped)
        val payload = JSONObject().apply {
            put("conversation_id", conversationId)
            put("ttl_seconds", clamped)
        }.toString()
        chatDao.enqueueMutation(
            OutboxMutationEntity(
                mutationType = "disappearing",
                encryptedPayload = vault.sealBytes("outbox", payload.toByteArray(StandardCharsets.UTF_8)),
                createdAtMs = System.currentTimeMillis()
            )
        )
        TelefamOutboxSyncScheduler.enqueue(appContext)
        bgScope.launch { drainOutboxSilently() }
        true
    }

    suspend fun muteConversation(conversationId: String, mutedUntilMs: Long): Boolean = withContext(Dispatchers.IO) {
        chatDao.updateConversationMute(conversationId, mutedUntilMs)
        val payload = JSONObject().apply {
            put("conversation_id", conversationId)
            put("muted_until_ms", mutedUntilMs)
        }.toString()
        chatDao.enqueueMutation(
            OutboxMutationEntity(
                mutationType = "mute",
                encryptedPayload = vault.sealBytes("outbox", payload.toByteArray(StandardCharsets.UTF_8)),
                createdAtMs = System.currentTimeMillis()
            )
        )
        TelefamOutboxSyncScheduler.enqueue(appContext)
        bgScope.launch { drainOutboxSilently() }
        true
    }

    suspend fun toggleBlockPeer(peerUserId: String, block: Boolean): TelefamAuthResult<Boolean> = withContext(Dispatchers.IO) {
        val session = authRepository.restoreSession()
            ?: return@withContext TelefamAuthResult.Failure("An error has occurred. Please try again.")
        val res = runCatching {
            api.blockUser("Bearer ${session.accessToken}", BlockUserRequestDto(peerUserId, block))
        }.getOrNull()
        val body = res?.body()
        if (res != null && res.isSuccessful && body != null) {
            chatDao.updateConversationBlockedByPeer(peerUserId, body.blocked)
            TelefamAuthResult.Success(body.blocked)
        } else {
            TelefamAuthResult.Failure("An error has occurred. Please try again.")
        }
    }

    suspend fun reportPeer(peerUserId: String, reasonCode: String, details: String): TelefamAuthResult<Unit> =
        withContext(Dispatchers.IO) {
            val session = authRepository.restoreSession()
                ?: return@withContext TelefamAuthResult.Failure("An error has occurred. Please try again.")
            val res = runCatching {
                api.reportUser(
                    "Bearer ${session.accessToken}",
                    ReportUserRequestDto(peerUserId, reasonCode, details.trim().take(300))
                )
            }.getOrNull()
            if (res != null && res.isSuccessful) {
                TelefamAuthResult.Success(Unit)
            } else {
                TelefamAuthResult.Failure("An error has occurred. Please try again.")
            }
        }

    suspend fun loadSharedItems(conversationId: String, kind: String): List<ChatMessageItem> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val types = when (kind.lowercase()) {
            "media" -> listOf("sticker", "gif", "clip")
            "links" -> listOf("text")
            "docs" -> listOf("voice")
            else -> emptyList()
        }
        if (types.isEmpty()) return@withContext emptyList()
        val local = chatDao.getSharedMedia(conversationId, types, now).map { it.toDomain() }
        if (kind.equals("links", ignoreCase = true)) {
            local.filter { it.text.contains("https://", ignoreCase = true) || it.text.contains("http://", ignoreCase = true) }
        } else {
            local
        }
    }

    fun sendTypingIndicator(conversationId: String, peerUserId: String, typing: Boolean) {
        val privacy = preferencesRepository.loadCachedPrivacySettings()
        if (privacy.typingIndicators != PrivacyOptionScope.ANYONE) return
        webSocketClient.sendTyping(conversationId, peerUserId, typing)
    }

    suspend fun handleIncomingPushSync(conversationId: String, senderId: String, messageId: String) =
        withContext(Dispatchers.IO) {
            refreshConversations()
            syncLatestMessagesPage(conversationId, beforeSeq = null, limit = 20)
            if (activeConversationId != conversationId && messageId.isNotBlank()) {
                val conv = chatDao.getConversation(conversationId)?.toDomain() ?: return@withContext
                if (conv.isMuted) return@withContext
                val msg = chatDao.getMessageById(messageId)?.toDomain()
                val preview = msg?.text?.ifBlank { previewForPayload(msg.msgType.wire, "") }
                    ?: conv.lastMessagePreview
                pushManager.showIncomingMessageNotification(
                    conversationId = conversationId,
                    peerUserId = conv.peerUserId.ifBlank { senderId },
                    peerDisplayName = conv.peerDisplayName,
                    peerUsername = conv.peerUsername,
                    messageId = messageId,
                    previewText = preview
                )
            }
        }

    suspend fun hasPendingOutboxMutations(): Boolean = withContext(Dispatchers.IO) {
        chatDao.countAllPendingMutations() > 0
    }

    suspend fun drainOutboxSilently(forceReady: Boolean = false) = outboxMutex.withLock {
        val session = authRepository.restoreSession() ?: return@withLock
        val bearer = "Bearer ${session.accessToken}"
        signalManager.ensureKeysPublished(api, bearer)

        val now = System.currentTimeMillis()
        val pending = if (forceReady) {
            chatDao.getAllPendingMutations()
        } else {
            chatDao.getPendingMutations(now)
        }
        for (item in pending) {
            val raw = openSealedText("outbox", item.encryptedPayload)
            if (raw.isNullOrBlank()) {
                chatDao.deleteMutation(item.id)
                continue
            }
            val obj = runCatching { JSONObject(raw) }.getOrNull()
            if (obj == null) {
                chatDao.deleteMutation(item.id)
                continue
            }

            val handled = when (item.mutationType) {
                "send_message" -> processSendMutation(bearer, obj)
                "receipt" -> {
                    val res = runCatching {
                        api.updateReceipt(
                            bearer,
                            ReceiptRequestDto(
                                conversationId = obj.optString("conversation_id"),
                                messageId = obj.optString("message_id"),
                                status = obj.optString("status")
                            )
                        )
                    }.getOrNull()
                    res != null && (res.isSuccessful || res.code() in 400..404)
                }
                "consume_view_once" -> {
                    val res = runCatching {
                        api.consumeViewOnce(
                            bearer,
                            ConsumeViewOnceRequestDto(obj.optString("message_id"))
                        )
                    }.getOrNull()
                    res != null && (res.isSuccessful || res.code() == 404)
                }
                "disappearing" -> {
                    val res = runCatching {
                        api.setDisappearingMessages(
                            bearer,
                            DisappearingRequestDto(
                                obj.optString("conversation_id"),
                                obj.optLong("ttl_seconds", 0L)
                            )
                        )
                    }.getOrNull()
                    res != null && res.isSuccessful
                }
                "mute" -> {
                    val res = runCatching {
                        api.muteConversation(
                            bearer,
                            MuteConversationRequestDto(
                                obj.optString("conversation_id"),
                                obj.optLong("muted_until_ms", 0L)
                            )
                        )
                    }.getOrNull()
                    res != null && res.isSuccessful
                }
                "react_message" -> {
                    val msgId = obj.optString("message_id")
                    val convId = chatDao.getMessageById(msgId)?.conversationId?.ifBlank { null }
                        ?: obj.optString("conversation_id")
                    val res = runCatching {
                        api.reactToMessage(
                            bearer,
                            ReactMessageRequestDto(
                                conversationId = convId,
                                messageId = msgId,
                                reactionKey = obj.optString("reaction_key")
                            )
                        )
                    }.getOrNull()
                    if (res != null && res.isSuccessful) {
                        res.body()?.reactions?.let { serverReactions ->
                            chatDao.updateMessageReactions(msgId, encodeReactionDtos(serverReactions))
                        }
                        true
                    } else {
                        res != null && res.code() in 400..404
                    }
                }
                "edit_message" -> processEditMutation(bearer, obj)
                "pin_message" -> {
                    val targetMsgId = obj.optString("message_id")
                    val convId = if (targetMsgId.isNotBlank()) {
                        chatDao.getMessageById(targetMsgId)?.conversationId?.ifBlank { null }
                            ?: obj.optString("conversation_id")
                    } else {
                        obj.optString("conversation_id")
                    }
                    val res = runCatching {
                        api.pinMessage(
                            bearer,
                            PinMessageRequestDto(conversationId = convId, messageId = targetMsgId)
                        )
                    }.getOrNull()
                    res != null && (res.isSuccessful || res.code() in 400..404)
                }
                "delete_message" -> {
                    val msgId = obj.optString("message_id")
                    val convId = obj.optString("conversation_id")
                    val scope = obj.optString("scope", "me")
                    val res = runCatching {
                        api.deleteMessage(
                            bearer,
                            DeleteMessageRequestDto(
                                conversationId = convId,
                                messageId = msgId,
                                scope = scope
                            )
                        )
                    }.getOrNull()
                    res != null && (res.isSuccessful || res.code() in 400..404)
                }
                else -> true
            }

            if (handled) {
                chatDao.deleteMutation(item.id)
            } else {
                val backoffMs = (2000L shl item.attemptCount.coerceAtMost(5)).coerceAtMost(60_000L)
                chatDao.markMutationRetry(item.id, System.currentTimeMillis() + backoffMs)
                break
            }
        }
    }

    private suspend fun processEditMutation(bearer: String, obj: JSONObject): Boolean {
        val messageId = obj.optString("message_id")
        val msg = chatDao.getMessageById(messageId)
        val convId = msg?.conversationId?.ifBlank { null } ?: obj.optString("conversation_id")
        val peerUserId = obj.optString("peer_user_id")
        val plaintextJson = obj.optString("plaintext_json")
        if (plaintextJson.isBlank()) return true

        val envelope = signalManager.encryptMessage(
            peerUserId = peerUserId,
            plaintextBytes = plaintextJson.toByteArray(StandardCharsets.UTF_8),
            api = api,
            bearer = bearer
        ) ?: return false

        val res = runCatching {
            api.editMessage(
                bearer,
                EditMessageRequestDto(
                    conversationId = convId,
                    messageId = messageId,
                    e2eeProtocol = envelope.protocol,
                    ciphertextB64 = envelope.ciphertextB64
                )
            )
        }.getOrNull() ?: return false
        if (res.code() in 400..404) return true
        val body = res.body()
        if (res.isSuccessful && body != null) {
            if (msg != null && body.editedAtMs > 0L) {
                chatDao.updateMessageEdited(messageId, msg.encryptedBody, body.editedAtMs)
            }
            return true
        }
        return false
    }

    private suspend fun processSendMutation(bearer: String, obj: JSONObject): Boolean {
        val messageId = obj.optString("message_id")
        var convId = obj.optString("conversation_id")
        val peerUserId = obj.optString("peer_user_id")
        val msgType = obj.optString("msg_type", "text")
        val plaintextJson = obj.optString("plaintext_json")
        val replyToId = obj.optString("reply_to_message_id").takeIf { it.isNotBlank() }
        val isForwarded = obj.optBoolean("is_forwarded", false)
        val forwardedFromUserId = obj.optString("forwarded_from_user_id").takeIf { it.isNotBlank() }
        val mediaUrl = obj.optString("media_url").takeIf { it.isNotBlank() }
        val mediaDurationMs = obj.optInt("media_duration_ms", 0)

        // Ensure server conversation exists if created offline
        val openRes = runCatching {
            api.openConversation(bearer, OpenConversationRequestDto(peerUserId))
        }.getOrNull() ?: return false
        if (openRes.code() == 400 || openRes.code() == 403) {
            markMessageFailed(messageId)
            return true
        }
        val serverConvId = openRes.body()?.conversationId
        if (!openRes.isSuccessful || serverConvId.isNullOrBlank()) return false
        if (serverConvId != convId) {
            migrateOfflineConversationId(convId, serverConvId, openRes.body()?.disappearingTtlSec ?: 0L)
            convId = serverConvId
        }

        val envelope = signalManager.encryptMessage(
            peerUserId = peerUserId,
            plaintextBytes = plaintextJson.toByteArray(StandardCharsets.UTF_8),
            api = api,
            bearer = bearer
        ) ?: return false

        val res = runCatching {
            api.sendMessage(
                bearer,
                SendMessageRequestDto(
                    messageId = messageId,
                    conversationId = convId,
                    recipientId = peerUserId,
                    msgType = msgType,
                    e2eeProtocol = envelope.protocol,
                    ciphertextB64 = envelope.ciphertextB64,
                    replyToMessageId = replyToId,
                    forwardedFromUserId = forwardedFromUserId,
                    isForwarded = isForwarded,
                    mediaUrl = mediaUrl,
                    mediaDurationMs = mediaDurationMs
                )
            )
        }.getOrNull() ?: return false

        if (res.code() == 429) {
            // Security lockout or risk block
            return false
        }
        if (res.code() == 403 || res.code() == 400) {
            markMessageFailed(messageId)
            return true
        }
        val ack = res.body()?.message ?: return false
        chatDao.updateMessageAck(ack.messageId, ack.seqId, ack.status, ack.expiresAtMs)
        chatDao.updateConversationLastMessageStatus(ack.messageId, ack.status)
        if (msgType == ChatMsgType.VOICE_ONCE.wire) {
            chatDao.getMessageById(ack.messageId)?.let { entity ->
                // Clear local voice bytes from sender after successful transmission
                val scrubbed = JSONObject().put("t", "voice_once").put("dur", entity.mediaDurationMs).toString()
                chatDao.upsertMessage(
                    entity.copy(
                        seqId = ack.seqId,
                        status = ack.status,
                        expiresAtMs = ack.expiresAtMs,
                        encryptedBody = vault.sealBytes(
                            "msg:${entity.messageId}",
                            scrubbed.toByteArray(StandardCharsets.UTF_8)
                        )
                    )
                )
            }
        }
        audioEngine.playMessageSentSound()
        return true
    }

    private suspend fun markMessageFailed(messageId: String) {
        chatDao.updateMessageStatus(messageId, MessageDeliveryStatus.FAILED.wire)
        chatDao.updateConversationLastMessageStatus(messageId, MessageDeliveryStatus.FAILED.wire)
    }

    private suspend fun migrateOfflineConversationId(oldId: String, newId: String, ttlSec: Long) {
        if (oldId == newId) return
        val oldConv = chatDao.getConversation(oldId) ?: return
        val newConv = chatDao.getConversation(newId)
        val merged = if (newConv != null) {
            newConv.copy(
                disappearingTtlSec = ttlSec,
                lastMessageId = oldConv.lastMessageId.ifBlank { newConv.lastMessageId },
                lastMessageSeq = maxOf(oldConv.lastMessageSeq, newConv.lastMessageSeq),
                encryptedLastPreview = if (oldConv.encryptedLastPreview.isNotEmpty()) oldConv.encryptedLastPreview else newConv.encryptedLastPreview,
                lastMessageType = oldConv.lastMessageType.ifBlank { newConv.lastMessageType },
                lastMessageStatus = if (oldConv.lastMessageId.isNotBlank()) oldConv.lastMessageStatus else newConv.lastMessageStatus,
                lastMessageOutgoing = if (oldConv.lastMessageId.isNotBlank()) oldConv.lastMessageOutgoing else newConv.lastMessageOutgoing,
                lastMessageAtMs = maxOf(oldConv.lastMessageAtMs, newConv.lastMessageAtMs),
                encryptedDraft = if (oldConv.draftUpdatedAtMs >= newConv.draftUpdatedAtMs && oldConv.encryptedDraft.isNotEmpty()) oldConv.encryptedDraft else newConv.encryptedDraft,
                draftReplyToId = if (oldConv.draftUpdatedAtMs >= newConv.draftUpdatedAtMs) oldConv.draftReplyToId else newConv.draftReplyToId,
                draftUpdatedAtMs = maxOf(oldConv.draftUpdatedAtMs, newConv.draftUpdatedAtMs)
            )
        } else {
            oldConv.copy(
                conversationId = newId,
                disappearingTtlSec = ttlSec
            )
        }
        chatDao.upsertConversation(merged)
        chatDao.migrateMessagesConversation(oldId, newId)
        chatDao.deleteConversation(oldId)
        if (activeConversationId == oldId) {
            activeConversationId = newId
        }
    }

    private fun observeWebSocketEvents() {
        bgScope.launch {
            webSocketClient.events.collect { ev ->
                when (ev) {
                    is TelefamWsEvent.NewMessage -> {
                        val dto = ev.message
                        val myId = authRepository.restoreSession()?.userId.orEmpty()
                        val item = persistServerMessage(dto, myId)
                        if (dto.senderId != myId && dto.senderId.isNotBlank()) {
                            webSocketClient.sendAckDelivered(dto.conversationId, dto.senderId, dto.messageId)
                            if (activeConversationId == dto.conversationId) {
                                markConversationRead(dto.conversationId, dto.messageId)
                            } else {
                                val conv = chatDao.getConversation(dto.conversationId)?.toDomain()
                                if (conv != null && !conv.isMuted) {
                                    val preview = item?.text?.ifBlank {
                                        previewForPayload(dto.msgType, "")
                                    } ?: previewForPayload(dto.msgType, "")
                                    pushManager.showIncomingMessageNotification(
                                        conversationId = dto.conversationId,
                                        peerUserId = dto.senderId,
                                        peerDisplayName = conv.peerDisplayName,
                                        peerUsername = conv.peerUsername,
                                        messageId = dto.messageId,
                                        previewText = preview
                                    )
                                }
                            }
                        }
                    }
                    is TelefamWsEvent.MessageStatus -> {
                        chatDao.updateMessageStatus(ev.messageId, ev.status)
                        chatDao.updateConversationLastMessageStatus(ev.messageId, ev.status)
                    }
                    is TelefamWsEvent.Typing -> {
                        _typingByConversation.update { it + (ev.conversationId to ev.typing) }
                        if (ev.typing && activeConversationId == ev.conversationId) {
                            audioEngine.playTypingIndicatorSound()
                        }
                        typingClearJobs.remove(ev.conversationId)?.cancel()
                        if (ev.typing) {
                            typingClearJobs[ev.conversationId] = bgScope.launch {
                                delay(4500L)
                                _typingByConversation.update { it + (ev.conversationId to false) }
                            }
                        }
                    }
                    is TelefamWsEvent.Presence -> {
                        chatDao.updateConversationPeerOnline(ev.userId, ev.online)
                    }
                    is TelefamWsEvent.ViewOnceConsumed -> {
                        chatDao.shredViewOnceMessage(ev.messageId)
                    }
                    is TelefamWsEvent.DisappearingChanged -> {
                        chatDao.updateConversationDisappearing(ev.conversationId, ev.ttlSeconds)
                    }
                    is TelefamWsEvent.MessageReaction -> {
                        chatDao.updateMessageReactions(ev.messageId, encodeReactionDtos(ev.reactions))
                    }
                    is TelefamWsEvent.MessageEdited -> {
                        val myId = authRepository.restoreSession()?.userId.orEmpty()
                        val existing = chatDao.getMessageById(ev.messageId)
                        if (existing != null) {
                            if (ev.senderId == myId) {
                                chatDao.updateMessageEdited(ev.messageId, existing.encryptedBody, ev.editedAtMs)
                            } else {
                                val dec = signalManager.decryptMessage(ev.senderId, ev.e2eeProtocol, ev.ciphertextB64)
                                val plainJson = dec?.let { String(it, StandardCharsets.UTF_8) }.orEmpty()
                                if (plainJson.isNotBlank()) {
                                    val sealed = vault.sealBytes(
                                        "msg:${ev.messageId}",
                                        plainJson.toByteArray(StandardCharsets.UTF_8)
                                    )
                                    chatDao.updateMessageEdited(ev.messageId, sealed, ev.editedAtMs)
                                    val conv = chatDao.getConversation(ev.conversationId)
                                    if (conv != null && conv.lastMessageId == ev.messageId) {
                                        val parsed = parseDecryptedPayload(plainJson)
                                        val preview = previewForPayload(existing.msgType, parsed.text)
                                        chatDao.updateConversationLastMessageSnapshot(
                                            conversationId = conv.conversationId,
                                            lastMessageId = conv.lastMessageId,
                                            lastMessageSeq = conv.lastMessageSeq,
                                            encryptedLastPreview = vault.sealBytes(
                                                "conv_preview:${conv.conversationId}",
                                                preview.toByteArray(StandardCharsets.UTF_8)
                                            ),
                                            lastMessageType = conv.lastMessageType,
                                            lastMessageStatus = conv.lastMessageStatus,
                                            lastMessageOutgoing = conv.lastMessageOutgoing,
                                            lastMessageAtMs = conv.lastMessageAtMs,
                                            updatedAtMs = System.currentTimeMillis()
                                        )
                                    }
                                }
                            }
                        }
                    }
                    is TelefamWsEvent.ConversationPinned -> {
                        chatDao.updateConversationPinnedMessage(ev.conversationId, ev.pinnedMessageId)
                    }
                    is TelefamWsEvent.MessageDeleted -> {
                        handleRemoteMessageDeleted(ev.conversationId, ev.messageId)
                    }
                    is TelefamWsEvent.PeerPrivacyUpdated -> {
                        chatDao.updateConversationPeerPrivacy(
                            peerUserId = ev.peerUserId,
                            allowCopy = ev.allowCopy,
                            allowForward = ev.allowForward,
                            allowScreenshot = ev.allowScreenshot,
                            allowSaveMedia = ev.allowSaveMedia
                        )
                    }
                    is TelefamWsEvent.SecurityLockout -> {
                        authRepository.clearSession()
                        pushManager.showSecurityLockoutNotification()
                        _securityLockoutEvents.tryEmit(Unit)
                    }
                }
            }
        }
    }

    private suspend fun persistServerMessage(dto: ChatMessageDto, myId: String): ChatMessageItem? {
        val existing = chatDao.getMessageById(dto.messageId)
        val outgoing = myId.isNotBlank() && dto.senderId == myId
        val reactionsJson = if (dto.reactions.isNotEmpty()) {
            encodeReactionDtos(dto.reactions)
        } else {
            existing?.reactionsJson ?: "[]"
        }
        if (existing != null && existing.encryptedBody.isNotEmpty() && existing.isOutgoing) {
            chatDao.updateMessageAck(dto.messageId, dto.seqId, dto.status, dto.expiresAtMs)
            if (dto.reactions.isNotEmpty()) {
                chatDao.updateMessageReactions(dto.messageId, reactionsJson)
            }
            if (dto.editedAtMs > existing.editedAtMs) {
                chatDao.updateMessageEdited(dto.messageId, existing.encryptedBody, dto.editedAtMs)
            }
            chatDao.updateConversationLastMessageStatus(dto.messageId, dto.status)
            return chatDao.getMessageById(dto.messageId)?.toDomain() ?: existing.toDomain()
        }

        val plaintextJson = if (dto.viewOnceConsumed || dto.ciphertextB64.isBlank()) {
            ""
        } else if (!outgoing) {
            val dec = signalManager.decryptMessage(dto.senderId, dto.e2eeProtocol, dto.ciphertextB64)
            dec?.let { String(it, StandardCharsets.UTF_8) }.orEmpty()
        } else {
            existing?.let { openSealedText("msg:${dto.messageId}", it.encryptedBody) }.orEmpty()
        }

        val sealedBody = if (plaintextJson.isNotBlank()) {
            vault.sealBytes("msg:${dto.messageId}", plaintextJson.toByteArray(StandardCharsets.UTF_8))
        } else {
            existing?.encryptedBody ?: ByteArray(0)
        }

        val entity = MessageEntity(
            messageId = dto.messageId,
            conversationId = dto.conversationId,
            seqId = dto.seqId,
            senderId = dto.senderId,
            recipientId = dto.recipientId,
            msgType = dto.msgType,
            encryptedBody = sealedBody,
            replyToMessageId = dto.replyToMessageId,
            isForwarded = dto.isForwarded || (existing?.isForwarded ?: false),
            mediaUrl = dto.mediaUrl,
            mediaDurationMs = dto.mediaDurationMs,
            localFilePath = existing?.localFilePath.orEmpty(),
            status = dto.status,
            isOutgoing = outgoing,
            viewOnceConsumed = dto.viewOnceConsumed,
            editedAtMs = maxOf(dto.editedAtMs, existing?.editedAtMs ?: 0L),
            reactionsJson = reactionsJson,
            expiresAtMs = dto.expiresAtMs,
            createdAtMs = dto.createdAtMs
        )
        chatDao.upsertMessage(entity)

        val conv = chatDao.getConversation(dto.conversationId)
        val parsed = parseDecryptedPayload(plaintextJson)
        val preview = previewForPayload(dto.msgType, parsed.text)
        val isActive = activeConversationId == dto.conversationId

        if (conv == null) {
            val peerId = if (outgoing) dto.recipientId else dto.senderId
            chatDao.upsertConversation(
                ConversationEntity(
                    conversationId = dto.conversationId,
                    peerUserId = peerId,
                    peerDisplayName = "",
                    peerUsername = "",
                    peerAvatarBase64 = "",
                    peerOnline = !outgoing,
                    disappearingTtlSec = 0L,
                    mutedUntilMs = 0L,
                    unreadCount = if (!outgoing && !isActive) 1 else 0,
                    lastMessageId = dto.messageId,
                    lastMessageSeq = dto.seqId,
                    encryptedLastPreview = vault.sealBytes(
                        "conv_preview:${dto.conversationId}",
                        preview.toByteArray(StandardCharsets.UTF_8)
                    ),
                    lastMessageType = dto.msgType,
                    lastMessageStatus = dto.status,
                    lastMessageOutgoing = outgoing,
                    lastMessageAtMs = dto.createdAtMs,
                    isBlocked = false,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            bgScope.launch { refreshConversations() }
        } else if (dto.seqId >= conv.lastMessageSeq || dto.createdAtMs >= conv.lastMessageAtMs) {
            chatDao.upsertConversation(
                conv.copy(
                    lastMessageId = dto.messageId,
                    lastMessageSeq = maxOf(conv.lastMessageSeq, dto.seqId),
                    encryptedLastPreview = vault.sealBytes(
                        "conv_preview:${dto.conversationId}",
                        preview.toByteArray(StandardCharsets.UTF_8)
                    ),
                    lastMessageType = dto.msgType,
                    lastMessageStatus = dto.status,
                    lastMessageOutgoing = outgoing,
                    lastMessageAtMs = dto.createdAtMs,
                    unreadCount = if (!outgoing && !isActive) conv.unreadCount + 1 else conv.unreadCount,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }
        return entity.toDomain()
    }

    private suspend fun resolveReplyMeta(replyToMessageId: String?, peerName: String): Pair<String, String> {
        if (replyToMessageId.isNullOrBlank()) return "" to ""
        val target = chatDao.getMessageById(replyToMessageId)?.toDomain() ?: return "" to ""
        val sender = if (target.isOutgoing) "You" else peerName.ifBlank { "Contact" }
        val snippet = target.text.ifBlank { previewForPayload(target.msgType.wire, "") }.take(90)
        return sender to snippet
    }

    private fun registerConnectivityCallback() {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    webSocketClient.ensureConnected()
                    bgScope.launch { drainOutboxSilently(forceReady = true) }
                }
            })
        }
    }

    private data class ParsedPayload(
        val text: String = "",
        val replySenderName: String = "",
        val replySnippet: String = "",
        val mediaUrl: String = "",
        val mediaPreviewUrl: String = "",
        val mediaExt: String = "",
        val mediaWidth: Int = 256,
        val mediaHeight: Int = 256,
        val voiceBase64: String = "",
        val mediaDurationMs: Int = 0
    )

    private fun parseDecryptedPayload(rawJson: String): ParsedPayload {
        if (rawJson.isBlank()) return ParsedPayload()
        return runCatching {
            val obj = JSONObject(rawJson)
            ParsedPayload(
                text = obj.optString("body"),
                replySenderName = obj.optString("rs"),
                replySnippet = obj.optString("rq"),
                mediaUrl = obj.optString("url"),
                mediaPreviewUrl = obj.optString("preview"),
                mediaExt = obj.optString("ext"),
                mediaWidth = obj.optInt("w", 256).coerceAtLeast(1),
                mediaHeight = obj.optInt("h", 256).coerceAtLeast(1),
                voiceBase64 = obj.optString("audio_b64"),
                mediaDurationMs = obj.optInt("dur", 0)
            )
        }.getOrElse { ParsedPayload(text = rawJson) }
    }

    private fun openSealedText(aadTag: String, sealed: ByteArray): String? {
        if (sealed.isEmpty()) return null
        val plain = vault.openBytes(aadTag, sealed) ?: return null
        return String(plain, StandardCharsets.UTF_8)
    }

    private fun extractPreviewFromEntity(entity: MessageEntity): String {
        val raw = openSealedText("msg:${entity.messageId}", entity.encryptedBody).orEmpty()
        val parsed = parseDecryptedPayload(raw)
        return previewForPayload(entity.msgType, parsed.text)
    }

    private fun previewForPayload(msgType: String, bodyText: String): String = when (msgType.lowercase()) {
        "sticker" -> "Sticker"
        "gif" -> "GIF"
        "clip" -> "Clip"
        "voice" -> "Voice message"
        "voice_once" -> "View-once voice"
        else -> bodyText
    }

    private fun encodeReactionDtos(list: List<MessageReactionDto>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("user_id", item.userId)
                    put("reaction_key", item.reactionKey)
                    put("updated_at_ms", item.updatedAtMs)
                }
            )
        }
        return arr.toString()
    }

    private fun parseReactionDtos(raw: String): List<MessageReactionDto> {
        if (raw.isBlank() || raw == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val key = o.optString("reaction_key")
                    if (key.isNotBlank()) {
                        add(
                            MessageReactionDto(
                                userId = o.optString("user_id"),
                                reactionKey = key,
                                updatedAtMs = o.optLong("updated_at_ms", 0L)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun toReactionBadges(raw: String): List<ReactionBadge> {
        val dtos = parseReactionDtos(raw)
        if (dtos.isEmpty()) return emptyList()
        val myId = authRepository.restoreSession()?.userId.orEmpty().ifBlank { "local_me" }
        return dtos.groupBy { it.reactionKey }.map { (key, group) ->
            ReactionBadge(
                reactionKey = key,
                count = group.size,
                reactedByMe = group.any { it.userId == myId || it.userId == "local_me" }
            )
        }
    }

    private fun ConversationEntity.toDomain(): ChatConversationSummary {
        val preview = openSealedText("conv_preview:$conversationId", encryptedLastPreview)
            ?: if (lastMessageType.isNotBlank()) previewForPayload(lastMessageType, "") else ""
        val draft = openSealedText("conv_draft:$conversationId", encryptedDraft).orEmpty()
        return ChatConversationSummary(
            conversationId = conversationId,
            peerUserId = peerUserId,
            peerDisplayName = peerDisplayName,
            peerUsername = peerUsername,
            peerAvatarBase64 = peerAvatarBase64,
            peerOnline = peerOnline,
            disappearingTtlSec = disappearingTtlSec,
            pinnedMessageId = pinnedMessageId,
            mutedUntilMs = mutedUntilMs,
            unreadCount = unreadCount,
            lastMessageId = lastMessageId,
            lastMessageSeq = lastMessageSeq,
            lastMessagePreview = preview,
            lastMessageType = ChatMsgType.fromWire(lastMessageType),
            lastMessageStatus = MessageDeliveryStatus.fromWire(lastMessageStatus),
            lastMessageOutgoing = lastMessageOutgoing,
            lastMessageAtMs = lastMessageAtMs,
            isBlocked = isBlocked,
            peerAllowCopy = peerAllowCopy,
            peerAllowForward = peerAllowForward,
            peerAllowScreenshot = peerAllowScreenshot,
            peerAllowSaveMedia = peerAllowSaveMedia,
            draftText = draft,
            draftReplyToId = draftReplyToId,
            draftUpdatedAtMs = draftUpdatedAtMs
        )
    }

    private fun MessageEntity.toDomain(): ChatMessageItem {
        val raw = if (viewOnceConsumed) "" else openSealedText("msg:$messageId", encryptedBody).orEmpty()
        val parsed = parseDecryptedPayload(raw)
        return ChatMessageItem(
            messageId = messageId,
            conversationId = conversationId,
            seqId = seqId,
            senderId = senderId,
            recipientId = recipientId,
            msgType = ChatMsgType.fromWire(msgType),
            text = parsed.text,
            replyToMessageId = replyToMessageId,
            replySenderName = parsed.replySenderName,
            replySnippet = parsed.replySnippet,
            isForwarded = isForwarded,
            mediaUrl = parsed.mediaUrl.ifBlank { mediaUrl },
            mediaPreviewUrl = parsed.mediaPreviewUrl.ifBlank { mediaUrl },
            mediaExt = parsed.mediaExt,
            mediaWidth = parsed.mediaWidth,
            mediaHeight = parsed.mediaHeight,
            mediaDurationMs = if (parsed.mediaDurationMs > 0) parsed.mediaDurationMs else mediaDurationMs,
            voiceBase64 = if (viewOnceConsumed) "" else parsed.voiceBase64,
            localFilePath = if (viewOnceConsumed) "" else localFilePath,
            status = MessageDeliveryStatus.fromWire(status),
            isOutgoing = isOutgoing,
            viewOnceConsumed = viewOnceConsumed,
            editedAtMs = editedAtMs,
            reactions = toReactionBadges(reactionsJson),
            expiresAtMs = expiresAtMs,
            createdAtMs = createdAtMs
        )
    }
}
