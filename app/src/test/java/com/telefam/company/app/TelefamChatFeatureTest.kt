package com.telefam.company.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.telefam.company.app.data.local.ChatDao
import com.telefam.company.app.data.local.ConversationEntity
import com.telefam.company.app.data.local.MessageEntity
import com.telefam.company.app.data.local.OutboxMutationEntity
import com.telefam.company.app.data.local.TelefamChatDatabase
import com.telefam.company.app.data.remote.KlipdropMediaType
import com.telefam.company.app.data.remote.KlipdropStickerClient
import com.telefam.company.app.data.remote.TelefamAuthApi
import com.telefam.company.app.data.remote.TelefamWebSocketClient
import com.telefam.company.app.data.remote.TelefamWsEvent
import com.telefam.company.app.data.repository.ChatMsgType
import com.telefam.company.app.data.repository.MessageDeliveryStatus
import com.telefam.company.app.data.repository.PrivacyOptionScope
import com.telefam.company.app.data.repository.TelefamAuthRepository
import com.telefam.company.app.data.repository.TelefamPreferencesRepository
import com.telefam.company.app.data.repository.TelefamPrivacySettings
import com.telefam.company.app.engine.TelefamNativeBridge
import com.telefam.company.app.security.TelefamDeviceProfiler
import com.telefam.company.app.security.TelefamEncryptedVault
import com.telefam.company.app.security.TelefamMediaSanitizer
import com.telefam.company.app.security.TelefamRateLimitEngine
import com.telefam.company.app.security.TelefamSignalProtocolManager
import com.telefam.company.app.ui.chat.formatAudioDuration
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.whispersystems.libsignal.SessionBuilder
import org.whispersystems.libsignal.SessionCipher
import org.whispersystems.libsignal.SignalProtocolAddress
import org.whispersystems.libsignal.protocol.CiphertextMessage
import org.whispersystems.libsignal.protocol.PreKeySignalMessage
import org.whispersystems.libsignal.protocol.SignalMessage
import org.whispersystems.libsignal.state.PreKeyBundle
import org.whispersystems.libsignal.state.PreKeyRecord
import org.whispersystems.libsignal.util.KeyHelper
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TelefamChatFeatureTest {

    private lateinit var context: Context
    private lateinit var dbAlice: TelefamChatDatabase
    private lateinit var dbBob: TelefamChatDatabase
    private lateinit var daoAlice: ChatDao
    private lateinit var daoBob: ChatDao
    private lateinit var vault: TelefamEncryptedVault

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dbAlice = Room.inMemoryDatabaseBuilder(context, TelefamChatDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dbBob = Room.inMemoryDatabaseBuilder(context, TelefamChatDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        daoAlice = dbAlice.chatDao()
        daoBob = dbBob.chatDao()
        vault = TelefamEncryptedVault(context)
    }

    @After
    fun tearDown() {
        dbAlice.close()
        dbBob.close()
    }

    @Test
    fun tfz1Codec_losslessRoundtripAndZipBombRejection() {
        val repetitive = "Telefam E2EE message compression test payload! ".repeat(24)
        val raw = repetitive.toByteArray(StandardCharsets.UTF_8)

        val compressed = TelefamNativeBridge.compressPayload(raw)
        assertTrue(compressed.size < raw.size)
        assertEquals('T'.code.toByte(), compressed[0])
        assertEquals('F'.code.toByte(), compressed[1])
        assertEquals('Z'.code.toByte(), compressed[2])
        assertEquals('1'.code.toByte(), compressed[3])

        val restored = TelefamNativeBridge.decompressPayload(compressed)
        assertNotNull(restored)
        assertArrayEquals(raw, restored)

        // Reject zip-bomb exceeding maxOutLen
        val rejected = TelefamNativeBridge.decompressPayload(compressed, maxOutLen = 32)
        assertNull(rejected)
    }

    @Test
    fun encryptedVaultBytes_sealsOpensAndRejectsWrongAad() {
        val secret = "signal-identity-key-bytes-123".toByteArray(StandardCharsets.UTF_8)
        val sealed = vault.sealBytes("msg:abc", secret)
        val opened = vault.openBytes("msg:abc", sealed)
        assertArrayEquals(secret, opened)

        val tampered = vault.openBytes("msg:wrong", sealed)
        assertNull(tampered)
    }

    @Test
    fun signalProtocol_twoPeerX3dhAndDoubleRatchetRoundtrip() {
        val alice = TelefamSignalProtocolManager(daoAlice, vault)
        val bob = TelefamSignalProtocolManager(daoBob, vault)

        // Bob generates identity, signed prekey, and one-time prekey
        val bobIdentity = aliceOrBobEnsureKeys(bob)
        val bobSignedPreKey = KeyHelper.generateSignedPreKey(bobIdentity, 2)
        bob.storeSignedPreKey(2, bobSignedPreKey)
        val bobOneTimePreKey: PreKeyRecord = KeyHelper.generatePreKeys(10, 1).first()
        bob.storePreKey(bobOneTimePreKey.id, bobOneTimePreKey)

        val bobBundle = PreKeyBundle(
            bob.localRegistrationId,
            1,
            bobOneTimePreKey.id,
            bobOneTimePreKey.keyPair.publicKey,
            bobSignedPreKey.id,
            bobSignedPreKey.keyPair.publicKey,
            bobSignedPreKey.signature,
            bobIdentity.publicKey
        )

        val bobAddress = SignalProtocolAddress("bob-user", 1)
        val aliceAddress = SignalProtocolAddress("alice-user", 1)

        // Alice establishes X3DH session & encrypts message 1
        SessionBuilder(alice, bobAddress).process(bobBundle)
        val aliceCipher = SessionCipher(alice, bobAddress)
        val plain1 = "{\"t\":\"text\",\"body\":\"Hello Bob, encrypted end-to-end\"}".toByteArray(StandardCharsets.UTF_8)
        val compressed1 = TelefamNativeBridge.compressPayload(plain1)
        val wire1 = aliceCipher.encrypt(compressed1)
        assertEquals(CiphertextMessage.PREKEY_TYPE, wire1.type)

        // Bob decrypts message 1 using PreKeySignalMessage
        val bobCipher = SessionCipher(bob, aliceAddress)
        val decrypted1Compressed = bobCipher.decrypt(PreKeySignalMessage(wire1.serialize()))
        val decrypted1 = TelefamNativeBridge.decompressPayload(decrypted1Compressed)
        assertNotNull(decrypted1)
        assertArrayEquals(plain1, decrypted1)

        // Bob replies using Double Ratchet SignalMessage
        val plain2 = "{\"t\":\"text\",\"body\":\"Hi Alice, ratchet verified\"}".toByteArray(StandardCharsets.UTF_8)
        val compressed2 = TelefamNativeBridge.compressPayload(plain2)
        val wire2 = bobCipher.encrypt(compressed2)
        assertEquals(CiphertextMessage.WHISPER_TYPE, wire2.type)

        val decrypted2Compressed = aliceCipher.decrypt(SignalMessage(wire2.serialize()))
        val decrypted2 = TelefamNativeBridge.decompressPayload(decrypted2Compressed)
        assertNotNull(decrypted2)
        assertArrayEquals(plain2, decrypted2)
    }

    private fun aliceOrBobEnsureKeys(mgr: TelefamSignalProtocolManager) = mgr.identityKeyPair

    @Test
    fun roomChatDao_paginationOutboxExpiryAndViewOnceShred() = runBlocking {
        val convId = "conv-1"
        daoAlice.upsertConversation(
            ConversationEntity(
                conversationId = convId,
                peerUserId = "peer-1",
                peerDisplayName = "Alison Benz",
                peerUsername = "alison",
                peerAvatarBase64 = "",
                disappearingTtlSec = 86_400L
            )
        )

        val now = System.currentTimeMillis()
        val batch = (1..45).map { idx ->
            MessageEntity(
                messageId = "m-$idx",
                conversationId = convId,
                seqId = idx.toLong(),
                senderId = "me",
                recipientId = "peer-1",
                msgType = "text",
                encryptedBody = vault.sealBytes("msg:m-$idx", "body $idx".toByteArray(StandardCharsets.UTF_8)),
                status = "sent",
                isOutgoing = true,
                createdAtMs = now + idx * 100L
            )
        }
        daoAlice.upsertMessages(batch)

        val page1 = daoAlice.observeRecentMessages(convId, now + 10_000L, 30).first()
        assertEquals(30, page1.size)
        assertEquals("m-45", page1.first().messageId)

        val older = daoAlice.getMessagesBefore(convId, page1.last().createdAtMs, now + 10_000L, 30)
        assertEquals(15, older.size)
        assertEquals("m-15", older.first().messageId)

        // Disappearing message purge
        daoAlice.upsertMessage(
            MessageEntity(
                messageId = "m-expired",
                conversationId = convId,
                seqId = 46L,
                senderId = "me",
                recipientId = "peer-1",
                msgType = "text",
                encryptedBody = byteArrayOf(1, 2, 3),
                expiresAtMs = now - 1000L,
                createdAtMs = now
            )
        )
        daoAlice.purgeExpiredMessages(now)
        assertNull(daoAlice.getMessageById("m-expired"))

        // View-once shred clears blob & paths permanently
        daoAlice.upsertMessage(
            MessageEntity(
                messageId = "m-vo",
                conversationId = convId,
                seqId = 47L,
                senderId = "peer-1",
                recipientId = "me",
                msgType = "voice_once",
                encryptedBody = byteArrayOf(9, 8, 7, 6),
                localFilePath = "/tmp/play_m-vo.m4a",
                mediaUrl = "https://telefam.company/vo",
                createdAtMs = now + 5000L
            )
        )
        daoAlice.shredViewOnceMessage("m-vo")
        val shredded = daoAlice.getMessageById("m-vo")
        assertNotNull(shredded)
        assertTrue(shredded!!.viewOnceConsumed)
        assertEquals(0, shredded.encryptedBody.size)
        assertEquals("", shredded.localFilePath)
        assertEquals("", shredded.mediaUrl)

        // Outbox mutation queue & retry
        val mutId = daoAlice.enqueueMutation(
            OutboxMutationEntity(
                mutationType = "send_message",
                encryptedPayload = byteArrayOf(1, 2, 3),
                createdAtMs = now,
                nextAttemptAtMs = 0L
            )
        )
        assertEquals(1, daoAlice.getPendingMutations(now).size)
        daoAlice.markMutationRetry(mutId, now + 60_000L)
        assertEquals(0, daoAlice.getPendingMutations(now).size)
        daoAlice.deleteMutation(mutId)
        assertEquals(0, daoAlice.getPendingMutations(now + 120_000L).size)
    }

    @Test
    fun klipdropParser_parsesStickersGifsClipsCleanly() {
        val client = KlipdropStickerClient(OkHttpClient())
        val json = """
            {
              "items": [
                {
                  "id": "wave-01",
                  "title": "Wave",
                  "preview": "https://cdn.example.com/wave_preview.webp",
                  "download": "https://cdn.example.com/wave.webp",
                  "ext": "webp",
                  "width": 512,
                  "height": 512
                }
              ],
              "has_next": true,
              "page": 1
            }
        """.trimIndent()
        val page = client.parseSearchResponse(json, KlipdropMediaType.STICKERS, 1)
        assertTrue(page.hasNext)
        assertEquals(1, page.items.size)
        assertEquals("wave-01", page.items[0].id)
        assertEquals(KlipdropMediaType.STICKERS, page.items[0].mediaType)
        assertEquals("https://cdn.example.com/wave.webp", page.items[0].animatableUrl)
    }

    @Test
    fun chatEnumsAndFormatters_mapAllStatusesAndTypes() {
        assertEquals(MessageDeliveryStatus.SENDING, MessageDeliveryStatus.fromWire("sending"))
        assertEquals(MessageDeliveryStatus.SENT, MessageDeliveryStatus.fromWire("sent"))
        assertEquals(MessageDeliveryStatus.DELIVERED, MessageDeliveryStatus.fromWire("delivered"))
        assertEquals(MessageDeliveryStatus.SEEN, MessageDeliveryStatus.fromWire("seen"))
        assertEquals(ChatMsgType.VOICE_ONCE, ChatMsgType.fromWire("voice_once"))
        assertFalse(ChatMsgType.fromWire("clip") == ChatMsgType.TEXT)
        assertEquals("0:05", formatAudioDuration(5200))
        assertEquals("1:05", formatAudioDuration(65000))
    }

    @Test
    fun roomChatDao_encryptedDraftsPersistSortAndClearCleanly() = runBlocking {
        val now = System.currentTimeMillis()
        // Conversation 1 has a message but no draft
        daoAlice.upsertConversation(
            ConversationEntity(
                conversationId = "conv-msg",
                peerUserId = "p1",
                peerDisplayName = "Alice",
                peerUsername = "alice",
                peerAvatarBase64 = "",
                lastMessageId = "m1",
                lastMessageAtMs = now + 1000L
            )
        )
        // Conversation 2 has NO sent messages yet, only an empty shell
        daoAlice.upsertConversation(
            ConversationEntity(
                conversationId = "conv-draft-only",
                peerUserId = "p2",
                peerDisplayName = "Bob",
                peerUsername = "bob",
                peerAvatarBase64 = "",
                lastMessageId = "",
                lastMessageAtMs = 0L
            )
        )
        // Empty conversation with no message and no draft must stay hidden from Home chats list
        val initialList = daoAlice.observeConversations("").first()
        assertEquals(1, initialList.size)
        assertEquals("conv-msg", initialList[0].conversationId)

        // Save an encrypted draft in conv-draft-only newer than conv-msg
        val sealedDraft = vault.sealBytes(
            "conv_draft:conv-draft-only",
            "Hey Bob, typing before closing app".toByteArray(StandardCharsets.UTF_8)
        )
        daoAlice.updateConversationDraft(
            conversationId = "conv-draft-only",
            encryptedDraft = sealedDraft,
            replyToId = "m-reply-99",
            updatedAtMs = now + 5000L
        )

        val updatedList = daoAlice.observeConversations("").first()
        assertEquals(2, updatedList.size)
        // Draft conversation is promoted to the top because draft_updated_at_ms > last_message_at_ms
        assertEquals("conv-draft-only", updatedList[0].conversationId)
        assertEquals("m-reply-99", updatedList[0].draftReplyToId)
        val decryptedDraft = vault.openBytes("conv_draft:conv-draft-only", updatedList[0].encryptedDraft)
        assertNotNull(decryptedDraft)
        assertEquals("Hey Bob, typing before closing app", String(decryptedDraft!!, StandardCharsets.UTF_8))

        // Clearing the draft hides conv-draft-only again because it has no sent/received messages
        daoAlice.updateConversationDraft(
            conversationId = "conv-draft-only",
            encryptedDraft = ByteArray(0),
            replyToId = "",
            updatedAtMs = 0L
        )
        val afterClear = daoAlice.observeConversations("").first()
        assertEquals(1, afterClear.size)
        assertEquals("conv-msg", afterClear[0].conversationId)
    }

    @Test
    fun roomChatDao_forceOutboxAndConversationMigration() = runBlocking {
        val now = System.currentTimeMillis()
        val mutId = daoAlice.enqueueMutation(
            OutboxMutationEntity(
                mutationType = "send_message",
                encryptedPayload = byteArrayOf(5, 6, 7),
                createdAtMs = now,
                nextAttemptAtMs = now + 60_000L
            )
        )
        // Regular polling respects backoff, while WorkManager / network restore forceReady drains all
        assertEquals(0, daoAlice.getPendingMutations(now).size)
        assertEquals(1, daoAlice.getAllPendingMutations().size)
        assertEquals(1, daoAlice.countAllPendingMutations())

        // Offline conversation migration moves all messages to the server conversation ID
        daoAlice.upsertConversation(
            ConversationEntity(
                conversationId = "offline-uuid",
                peerUserId = "p3",
                peerDisplayName = "Cara",
                peerUsername = "cara",
                peerAvatarBase64 = ""
            )
        )
        daoAlice.upsertMessage(
            MessageEntity(
                messageId = "m-off-1",
                conversationId = "offline-uuid",
                senderId = "me",
                recipientId = "p3",
                msgType = "text",
                encryptedBody = byteArrayOf(1),
                createdAtMs = now
            )
        )
        daoAlice.upsertMessage(
            MessageEntity(
                messageId = "m-off-2",
                conversationId = "offline-uuid",
                senderId = "me",
                recipientId = "p3",
                msgType = "text",
                encryptedBody = byteArrayOf(2),
                createdAtMs = now + 10L
            )
        )
        daoAlice.migrateMessagesConversation("offline-uuid", "server-uuid")
        daoAlice.deleteConversation("offline-uuid")

        assertNull(daoAlice.getConversation("offline-uuid"))
        assertEquals("server-uuid", daoAlice.getMessageById("m-off-1")?.conversationId)
        assertEquals("server-uuid", daoAlice.getMessageById("m-off-2")?.conversationId)

        daoAlice.deleteMutation(mutId)
        assertEquals(0, daoAlice.countAllPendingMutations())
    }

    @Test
    fun webSocketClient_parsesBackendTypingPresenceAndMessageFrames() = runBlocking {
        val ws = TelefamWebSocketClient(OkHttpClient()) { "tok" }
        val collected = async(start = CoroutineStart.UNDISPATCHED) {
            ws.events.take(3).toList()
        }

        ws.parseAndEmit("""{"type":"typing.update","conversation_id":"c1","sender_id":"u2","typing":true}""")
        ws.parseAndEmit("""{"type":"presence.update","user_id":"u2","online":true}""")
        ws.parseAndEmit("""{"type":"message.status","conversation_id":"c1","message_id":"m1","status":"delivered"}""")

        val list = collected.await()
        assertEquals(3, list.size)

        val typingEvent = list[0] as TelefamWsEvent.Typing
        assertEquals("c1", typingEvent.conversationId)
        assertEquals("u2", typingEvent.userId)
        assertTrue(typingEvent.typing)

        val presenceEvent = list[1] as TelefamWsEvent.Presence
        assertEquals("u2", presenceEvent.userId)
        assertTrue(presenceEvent.online)

        val statusEvent = list[2] as TelefamWsEvent.MessageStatus
        assertEquals("c1", statusEvent.conversationId)
        assertEquals("m1", statusEvent.messageId)
        assertEquals("delivered", statusEvent.status)
    }

    @Test
    fun roomChatDao_v3ReactionsEditPinAndWatermarkFreeDelete() = runBlocking {
        val now = System.currentTimeMillis()
        val convId = "conv-v3"
        daoAlice.upsertConversation(
            ConversationEntity(
                conversationId = convId,
                peerUserId = "peer-v3",
                peerDisplayName = "Devon",
                peerUsername = "devon",
                peerAvatarBase64 = "",
                pinnedMessageId = "m-v3-2",
                peerAllowCopy = false,
                peerAllowForward = false,
                peerAllowScreenshot = false,
                peerAllowSaveMedia = false
            )
        )
        val conv = daoAlice.getConversation(convId)!!
        assertEquals("m-v3-2", conv.pinnedMessageId)
        assertFalse(conv.peerAllowCopy)
        assertFalse(conv.peerAllowForward)
        assertFalse(conv.peerAllowScreenshot)
        assertFalse(conv.peerAllowSaveMedia)

        daoAlice.upsertMessage(
            MessageEntity(
                messageId = "m-v3-1",
                conversationId = convId,
                seqId = 1L,
                senderId = "me",
                recipientId = "peer-v3",
                msgType = "text",
                encryptedBody = byteArrayOf(1, 2),
                isForwarded = true,
                createdAtMs = now
            )
        )
        daoAlice.upsertMessage(
            MessageEntity(
                messageId = "m-v3-2",
                conversationId = convId,
                seqId = 2L,
                senderId = "me",
                recipientId = "peer-v3",
                msgType = "text",
                encryptedBody = byteArrayOf(3, 4),
                createdAtMs = now + 100L
            )
        )

        val reactionPayload = """[{"user_id":"me","reaction_key":"heart","updated_at_ms":1234}]"""
        daoAlice.updateMessageReactions("m-v3-1", reactionPayload)
        val reactedMsg = daoAlice.getMessageById("m-v3-1")!!
        assertEquals(reactionPayload, reactedMsg.reactionsJson)
        assertTrue(reactedMsg.isForwarded)

        daoAlice.updateMessageEdited("m-v3-1", byteArrayOf(9, 9), now + 200L)
        val editedMsg = daoAlice.getMessageById("m-v3-1")!!
        assertEquals(now + 200L, editedMsg.editedAtMs)

        // Delete m-v3-2 completely without leaving any deleted watermark and clear matching pin
        daoAlice.deleteMessageById("m-v3-2")
        daoAlice.clearPinnedMessageIfMatches(convId, "m-v3-2")
        assertNull(daoAlice.getMessageById("m-v3-2"))
        assertEquals("", daoAlice.getConversation(convId)!!.pinnedMessageId)

        val latestVisible = daoAlice.getLatestVisibleMessage(convId, now + 5000L)
        assertNotNull(latestVisible)
        assertEquals("m-v3-1", latestVisible!!.messageId)

        daoAlice.deleteMessageById("m-v3-1")
        assertNull(daoAlice.getLatestVisibleMessage(convId, now + 5000L))
    }

    @Test
    fun preferencesRepository_privacySettingsFlowEmitsImmediatelyOnSave() = runBlocking {
        val dummyApi = java.lang.reflect.Proxy.newProxyInstance(
            TelefamAuthApi::class.java.classLoader,
            arrayOf(TelefamAuthApi::class.java)
        ) { _, _, _ -> throw UnsupportedOperationException("offline test") } as TelefamAuthApi
        val authRepo = TelefamAuthRepository(
            appContext = context,
            api = dummyApi,
            profiler = TelefamDeviceProfiler(context, vault),
            rateLimiter = TelefamRateLimitEngine(vault),
            vault = vault,
            mediaSanitizer = TelefamMediaSanitizer(context, vault)
        )
        val prefsRepo = TelefamPreferencesRepository(context, dummyApi, vault, authRepo)

        val updated = TelefamPrivacySettings(
            whoCanScreenshot = PrivacyOptionScope.NO_ONE,
            forwardMessage = PrivacyOptionScope.NO_ONE,
            copyMessage = PrivacyOptionScope.NO_ONE
        )
        prefsRepo.savePrivacySettingsOfflineFirst(updated)

        val emitted = prefsRepo.privacySettingsFlow.value
        assertEquals(PrivacyOptionScope.NO_ONE, emitted.copyMessage)
        assertEquals(PrivacyOptionScope.NO_ONE, emitted.forwardMessage)
        assertEquals(PrivacyOptionScope.NO_ONE, emitted.whoCanScreenshot)
    }

    @Test
    fun webSocketClient_parsesReactionEditPinDeleteAndPrivacyFrames() = runBlocking {
        val ws = TelefamWebSocketClient(OkHttpClient()) { "tok" }
        val collected = async(start = CoroutineStart.UNDISPATCHED) {
            ws.events.take(5).toList()
        }

        ws.parseAndEmit(
            """{"type":"message.reaction","conversation_id":"c1","message_id":"m1","reactions":[{"user_id":"u2","reaction_key":"fire","updated_at_ms":100}]}"""
        )
        ws.parseAndEmit(
            """{"type":"message.edited","conversation_id":"c1","message_id":"m1","sender_id":"u2","e2ee_protocol":"signal_whisper","ciphertext_b64":"ZW52","edited_at_ms":200}"""
        )
        ws.parseAndEmit(
            """{"type":"conversation.pinned","conversation_id":"c1","pinned_message_id":"m1"}"""
        )
        ws.parseAndEmit(
            """{"type":"message.deleted","conversation_id":"c1","message_id":"m1","scope":"everyone"}"""
        )
        ws.parseAndEmit(
            """{"type":"privacy.updated","peer_user_id":"u2","allow_copy":false,"allow_forward":false,"allow_screenshot":false,"allow_save_media":true}"""
        )

        val list = collected.await()
        assertEquals(5, list.size)

        val reactionEvent = list[0] as TelefamWsEvent.MessageReaction
        assertEquals("m1", reactionEvent.messageId)
        assertEquals("fire", reactionEvent.reactions.single().reactionKey)

        val editEvent = list[1] as TelefamWsEvent.MessageEdited
        assertEquals("ZW52", editEvent.ciphertextB64)
        assertEquals(200L, editEvent.editedAtMs)

        val pinEvent = list[2] as TelefamWsEvent.ConversationPinned
        assertEquals("m1", pinEvent.pinnedMessageId)

        val delEvent = list[3] as TelefamWsEvent.MessageDeleted
        assertEquals("everyone", delEvent.scope)

        val privacyEvent = list[4] as TelefamWsEvent.PeerPrivacyUpdated
        assertEquals("u2", privacyEvent.peerUserId)
        assertFalse(privacyEvent.allowCopy)
        assertFalse(privacyEvent.allowForward)
        assertFalse(privacyEvent.allowScreenshot)
        assertTrue(privacyEvent.allowSaveMedia)
    }
}
