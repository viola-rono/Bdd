package com.telefam.company.app.data.local

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey
    @ColumnInfo(name = "conversation_id")
    val conversationId: String,
    @ColumnInfo(name = "peer_user_id")
    val peerUserId: String,
    @ColumnInfo(name = "peer_display_name")
    val peerDisplayName: String,
    @ColumnInfo(name = "peer_username")
    val peerUsername: String,
    @ColumnInfo(name = "peer_avatar_base64")
    val peerAvatarBase64: String,
    @ColumnInfo(name = "peer_online")
    val peerOnline: Boolean = false,
    @ColumnInfo(name = "disappearing_ttl_sec")
    val disappearingTtlSec: Long = 0L,
    @ColumnInfo(name = "pinned_message_id")
    val pinnedMessageId: String = "",
    @ColumnInfo(name = "muted_until_ms")
    val mutedUntilMs: Long = 0L,
    @ColumnInfo(name = "unread_count")
    val unreadCount: Int = 0,
    @ColumnInfo(name = "last_message_id")
    val lastMessageId: String = "",
    @ColumnInfo(name = "last_message_seq")
    val lastMessageSeq: Long = 0L,
    @ColumnInfo(name = "encrypted_last_preview", typeAffinity = ColumnInfo.BLOB)
    val encryptedLastPreview: ByteArray = ByteArray(0),
    @ColumnInfo(name = "last_message_type")
    val lastMessageType: String = "",
    @ColumnInfo(name = "last_message_status")
    val lastMessageStatus: String = "sent",
    @ColumnInfo(name = "last_message_outgoing")
    val lastMessageOutgoing: Boolean = false,
    @ColumnInfo(name = "last_message_at_ms")
    val lastMessageAtMs: Long = 0L,
    @ColumnInfo(name = "is_blocked")
    val isBlocked: Boolean = false,
    @ColumnInfo(name = "peer_allow_copy")
    val peerAllowCopy: Boolean = true,
    @ColumnInfo(name = "peer_allow_forward")
    val peerAllowForward: Boolean = true,
    @ColumnInfo(name = "peer_allow_screenshot")
    val peerAllowScreenshot: Boolean = true,
    @ColumnInfo(name = "peer_allow_save_media")
    val peerAllowSaveMedia: Boolean = true,
    @ColumnInfo(name = "encrypted_draft", typeAffinity = ColumnInfo.BLOB)
    val encryptedDraft: ByteArray = ByteArray(0),
    @ColumnInfo(name = "draft_reply_to_id")
    val draftReplyToId: String = "",
    @ColumnInfo(name = "draft_updated_at_ms")
    val draftUpdatedAtMs: Long = 0L,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long = 0L
)

@Entity(
    tableName = "messages",
    indices = [
        Index(value = ["conversation_id", "created_at_ms", "seq_id"]),
        Index(value = ["expires_at_ms"])
    ]
)
data class MessageEntity(
    @PrimaryKey
    @ColumnInfo(name = "message_id")
    val messageId: String,
    @ColumnInfo(name = "conversation_id")
    val conversationId: String,
    @ColumnInfo(name = "seq_id")
    val seqId: Long = 0L,
    @ColumnInfo(name = "sender_id")
    val senderId: String,
    @ColumnInfo(name = "recipient_id")
    val recipientId: String,
    @ColumnInfo(name = "msg_type")
    val msgType: String,
    @ColumnInfo(name = "encrypted_body", typeAffinity = ColumnInfo.BLOB)
    val encryptedBody: ByteArray,
    @ColumnInfo(name = "reply_to_message_id")
    val replyToMessageId: String = "",
    @ColumnInfo(name = "is_forwarded")
    val isForwarded: Boolean = false,
    @ColumnInfo(name = "media_url")
    val mediaUrl: String = "",
    @ColumnInfo(name = "media_duration_ms")
    val mediaDurationMs: Int = 0,
    @ColumnInfo(name = "local_file_path")
    val localFilePath: String = "",
    @ColumnInfo(name = "status")
    val status: String = "sending",
    @ColumnInfo(name = "is_outgoing")
    val isOutgoing: Boolean = false,
    @ColumnInfo(name = "view_once_consumed")
    val viewOnceConsumed: Boolean = false,
    @ColumnInfo(name = "edited_at_ms")
    val editedAtMs: Long = 0L,
    @ColumnInfo(name = "reactions_json")
    val reactionsJson: String = "[]",
    @ColumnInfo(name = "expires_at_ms")
    val expiresAtMs: Long = 0L,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long = 0L
)

@Entity(
    tableName = "outbox_mutations",
    indices = [Index(value = ["next_attempt_at_ms"])]
)
data class OutboxMutationEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "mutation_type")
    val mutationType: String,
    @ColumnInfo(name = "encrypted_payload", typeAffinity = ColumnInfo.BLOB)
    val encryptedPayload: ByteArray,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long,
    @ColumnInfo(name = "attempt_count")
    val attemptCount: Int = 0,
    @ColumnInfo(name = "next_attempt_at_ms")
    val nextAttemptAtMs: Long = 0L
)

@Entity(
    tableName = "signal_store",
    indices = [Index(value = ["category"])]
)
data class SignalStoreEntity(
    @PrimaryKey
    @ColumnInfo(name = "store_key")
    val storeKey: String,
    @ColumnInfo(name = "category")
    val category: String,
    @ColumnInfo(name = "encrypted_record", typeAffinity = ColumnInfo.BLOB)
    val encryptedRecord: ByteArray,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long
)

@Entity(
    tableName = "cached_stickers",
    indices = [Index(value = ["media_type", "updated_at_ms"])]
)
data class CachedStickerEntity(
    @PrimaryKey
    @ColumnInfo(name = "sticker_id")
    val stickerId: String,
    @ColumnInfo(name = "media_type")
    val mediaType: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "preview_url")
    val previewUrl: String,
    @ColumnInfo(name = "download_url")
    val downloadUrl: String,
    @ColumnInfo(name = "ext")
    val ext: String,
    @ColumnInfo(name = "width")
    val width: Int,
    @ColumnInfo(name = "height")
    val height: Int,
    @ColumnInfo(name = "local_cache_path")
    val localCachePath: String = "",
    @ColumnInfo(name = "is_greeting")
    val isGreeting: Boolean = false,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long = 0L
)

@Dao
interface ChatDao {
    @Query(
        """
        SELECT * FROM conversations
        WHERE (last_message_id != '' OR draft_updated_at_ms > 0)
          AND (:query = '' OR peer_display_name LIKE '%' || :query || '%' OR peer_username LIKE '%' || :query || '%')
        ORDER BY CASE WHEN draft_updated_at_ms > last_message_at_ms THEN draft_updated_at_ms ELSE last_message_at_ms END DESC, updated_at_ms DESC
        """
    )
    fun observeConversations(query: String): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE conversation_id = :conversationId LIMIT 1")
    suspend fun getConversation(conversationId: String): ConversationEntity?

    @Query("SELECT * FROM conversations WHERE peer_user_id = :peerUserId LIMIT 1")
    suspend fun getConversationByPeer(peerUserId: String): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(entity: ConversationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversations(list: List<ConversationEntity>)

    @Query("UPDATE conversations SET peer_online = :online WHERE peer_user_id = :peerUserId")
    suspend fun updateConversationPeerOnline(peerUserId: String, online: Boolean)

    @Query("UPDATE conversations SET disappearing_ttl_sec = :ttlSec WHERE conversation_id = :conversationId")
    suspend fun updateConversationDisappearing(conversationId: String, ttlSec: Long)

    @Query("UPDATE conversations SET muted_until_ms = :mutedUntilMs WHERE conversation_id = :conversationId")
    suspend fun updateConversationMute(conversationId: String, mutedUntilMs: Long)

    @Query("UPDATE conversations SET is_blocked = :blocked WHERE peer_user_id = :peerUserId")
    suspend fun updateConversationBlockedByPeer(peerUserId: String, blocked: Boolean)

    @Query("UPDATE conversations SET unread_count = 0 WHERE conversation_id = :conversationId")
    suspend fun resetUnreadCount(conversationId: String)

    @Query("UPDATE conversations SET last_message_status = :status WHERE last_message_id = :messageId")
    suspend fun updateConversationLastMessageStatus(messageId: String, status: String)

    @Query("UPDATE conversations SET pinned_message_id = :pinnedMessageId WHERE conversation_id = :conversationId")
    suspend fun updateConversationPinnedMessage(conversationId: String, pinnedMessageId: String)

    @Query("UPDATE conversations SET pinned_message_id = '' WHERE conversation_id = :conversationId AND pinned_message_id = :messageId")
    suspend fun clearPinnedMessageIfMatches(conversationId: String, messageId: String)

    @Query(
        """
        UPDATE conversations
        SET peer_allow_copy = :allowCopy,
            peer_allow_forward = :allowForward,
            peer_allow_screenshot = :allowScreenshot,
            peer_allow_save_media = :allowSaveMedia
        WHERE peer_user_id = :peerUserId
        """
    )
    suspend fun updateConversationPeerPrivacy(
        peerUserId: String,
        allowCopy: Boolean,
        allowForward: Boolean,
        allowScreenshot: Boolean,
        allowSaveMedia: Boolean
    )

    @Query(
        """
        UPDATE conversations
        SET last_message_id = :lastMessageId,
            last_message_seq = :lastMessageSeq,
            encrypted_last_preview = :encryptedLastPreview,
            last_message_type = :lastMessageType,
            last_message_status = :lastMessageStatus,
            last_message_outgoing = :lastMessageOutgoing,
            last_message_at_ms = :lastMessageAtMs,
            updated_at_ms = :updatedAtMs
        WHERE conversation_id = :conversationId
        """
    )
    suspend fun updateConversationLastMessageSnapshot(
        conversationId: String,
        lastMessageId: String,
        lastMessageSeq: Long,
        encryptedLastPreview: ByteArray,
        lastMessageType: String,
        lastMessageStatus: String,
        lastMessageOutgoing: Boolean,
        lastMessageAtMs: Long,
        updatedAtMs: Long
    )

    @Query("DELETE FROM conversations WHERE conversation_id = :conversationId")
    suspend fun deleteConversation(conversationId: String)

    @Query("UPDATE messages SET conversation_id = :newConversationId WHERE conversation_id = :oldConversationId")
    suspend fun migrateMessagesConversation(oldConversationId: String, newConversationId: String)

    @Query(
        """
        UPDATE conversations
        SET encrypted_draft = :encryptedDraft,
            draft_reply_to_id = :replyToId,
            draft_updated_at_ms = :updatedAtMs,
            updated_at_ms = CASE WHEN :updatedAtMs > updated_at_ms THEN :updatedAtMs ELSE updated_at_ms END
        WHERE conversation_id = :conversationId
        """
    )
    suspend fun updateConversationDraft(
        conversationId: String,
        encryptedDraft: ByteArray,
        replyToId: String,
        updatedAtMs: Long
    )

    @Query(
        """
        SELECT * FROM messages
        WHERE conversation_id = :conversationId
          AND (expires_at_ms = 0 OR expires_at_ms > :nowMs)
        ORDER BY created_at_ms DESC, seq_id DESC
        LIMIT :limit
        """
    )
    fun observeRecentMessages(conversationId: String, nowMs: Long, limit: Int): Flow<List<MessageEntity>>

    @Query(
        """
        SELECT * FROM messages
        WHERE conversation_id = :conversationId
          AND created_at_ms < :beforeCreatedAtMs
          AND (expires_at_ms = 0 OR expires_at_ms > :nowMs)
        ORDER BY created_at_ms DESC, seq_id DESC
        LIMIT :limit
        """
    )
    suspend fun getMessagesBefore(
        conversationId: String,
        beforeCreatedAtMs: Long,
        nowMs: Long,
        limit: Int
    ): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE message_id = :messageId LIMIT 1")
    suspend fun getMessageById(messageId: String): MessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(entity: MessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(list: List<MessageEntity>)

    @Query(
        """
        UPDATE messages
        SET status = CASE WHEN status = 'seen' THEN 'seen' ELSE :status END
        WHERE message_id = :messageId
        """
    )
    suspend fun updateMessageStatus(messageId: String, status: String)

    @Query(
        """
        UPDATE messages
        SET seq_id = CASE WHEN :seqId > 0 THEN :seqId ELSE seq_id END,
            status = CASE WHEN status = 'seen' THEN 'seen' ELSE :status END,
            expires_at_ms = CASE WHEN :expiresAtMs > 0 THEN :expiresAtMs ELSE expires_at_ms END
        WHERE message_id = :messageId
        """
    )
    suspend fun updateMessageAck(messageId: String, seqId: Long, status: String, expiresAtMs: Long)

    @Query(
        """
        UPDATE messages
        SET view_once_consumed = 1,
            encrypted_body = X'',
            media_url = '',
            local_file_path = ''
        WHERE message_id = :messageId
        """
    )
    suspend fun shredViewOnceMessage(messageId: String)

    @Query("UPDATE messages SET reactions_json = :reactionsJson WHERE message_id = :messageId")
    suspend fun updateMessageReactions(messageId: String, reactionsJson: String)

    @Query("UPDATE messages SET encrypted_body = :encryptedBody, edited_at_ms = :editedAtMs WHERE message_id = :messageId")
    suspend fun updateMessageEdited(messageId: String, encryptedBody: ByteArray, editedAtMs: Long)

    @Query("DELETE FROM messages WHERE message_id = :messageId")
    suspend fun deleteMessageById(messageId: String)

    @Query(
        """
        SELECT * FROM messages
        WHERE conversation_id = :conversationId
          AND (expires_at_ms = 0 OR expires_at_ms > :nowMs)
        ORDER BY created_at_ms DESC, seq_id DESC
        LIMIT 1
        """
    )
    suspend fun getLatestVisibleMessage(conversationId: String, nowMs: Long): MessageEntity?

    @Query("DELETE FROM messages WHERE expires_at_ms > 0 AND expires_at_ms <= :nowMs")
    suspend fun purgeExpiredMessages(nowMs: Long)

    @Query(
        """
        SELECT * FROM messages
        WHERE conversation_id = :conversationId
          AND msg_type IN (:types)
          AND view_once_consumed = 0
          AND (expires_at_ms = 0 OR expires_at_ms > :nowMs)
        ORDER BY created_at_ms DESC, seq_id DESC
        LIMIT 80
        """
    )
    suspend fun getSharedMedia(conversationId: String, types: List<String>, nowMs: Long): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueMutation(entity: OutboxMutationEntity): Long

    @Query("SELECT * FROM outbox_mutations WHERE next_attempt_at_ms <= :nowMs ORDER BY id ASC LIMIT 40")
    suspend fun getPendingMutations(nowMs: Long): List<OutboxMutationEntity>

    @Query("SELECT * FROM outbox_mutations ORDER BY id ASC LIMIT 40")
    suspend fun getAllPendingMutations(): List<OutboxMutationEntity>

    @Query("SELECT COUNT(*) FROM outbox_mutations")
    suspend fun countAllPendingMutations(): Int

    @Query(
        """
        UPDATE outbox_mutations
        SET attempt_count = attempt_count + 1,
            next_attempt_at_ms = :nextAttemptAtMs
        WHERE id = :id
        """
    )
    suspend fun markMutationRetry(id: Long, nextAttemptAtMs: Long)

    @Query("DELETE FROM outbox_mutations WHERE id = :id")
    suspend fun deleteMutation(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSignalRecord(entity: SignalStoreEntity)

    @Query("SELECT * FROM signal_store WHERE store_key = :storeKey LIMIT 1")
    suspend fun getSignalRecord(storeKey: String): SignalStoreEntity?

    @Query("SELECT * FROM signal_store WHERE category = :category")
    suspend fun getSignalRecordsByCategory(category: String): List<SignalStoreEntity>

    @Query("DELETE FROM signal_store WHERE store_key = :storeKey")
    suspend fun deleteSignalRecord(storeKey: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStickers(items: List<CachedStickerEntity>)

    @Query("SELECT * FROM cached_stickers WHERE media_type = :mediaType ORDER BY is_greeting DESC, updated_at_ms DESC LIMIT :limit")
    suspend fun getCachedStickers(mediaType: String, limit: Int): List<CachedStickerEntity>

    @Query("SELECT * FROM cached_stickers WHERE is_greeting = 1 LIMIT 1")
    suspend fun getGreetingSticker(): CachedStickerEntity?

    @Query("DELETE FROM conversations")
    suspend fun clearConversations()

    @Query("DELETE FROM messages")
    suspend fun clearMessages()

    @Query("DELETE FROM outbox_mutations")
    suspend fun clearOutbox()

    @Query("DELETE FROM signal_store")
    suspend fun clearSignalStore()

    @Query("DELETE FROM cached_stickers")
    suspend fun clearStickers()

    @Transaction
    suspend fun clearAllChatData() {
        clearConversations()
        clearMessages()
        clearOutbox()
        clearSignalStore()
        clearStickers()
    }
}

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        OutboxMutationEntity::class,
        SignalStoreEntity::class,
        CachedStickerEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class TelefamChatDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao

    companion object {
        @Volatile
        private var instance: TelefamChatDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE conversations ADD COLUMN encrypted_draft BLOB NOT NULL DEFAULT X''")
                db.execSQL("ALTER TABLE conversations ADD COLUMN draft_reply_to_id TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE conversations ADD COLUMN draft_updated_at_ms INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE conversations ADD COLUMN pinned_message_id TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE conversations ADD COLUMN peer_allow_copy INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE conversations ADD COLUMN peer_allow_forward INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE conversations ADD COLUMN peer_allow_screenshot INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE conversations ADD COLUMN peer_allow_save_media INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE messages ADD COLUMN is_forwarded INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE messages ADD COLUMN edited_at_ms INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE messages ADD COLUMN reactions_json TEXT NOT NULL DEFAULT '[]'")
            }
        }

        fun getInstance(context: Context): TelefamChatDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    TelefamChatDatabase::class.java,
                    "telefam_chat_encrypted.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
