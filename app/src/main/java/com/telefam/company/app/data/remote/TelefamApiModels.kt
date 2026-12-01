package com.telefam.company.app.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class HardwarePayloadDto(
    @Json(name = "device_name") val deviceName: String,
    @Json(name = "model") val model: String,
    @Json(name = "manufacturer") val manufacturer: String,
    @Json(name = "hardware") val hardware: String,
    @Json(name = "board") val board: String,
    @Json(name = "imei_digest") val imeiDigest: String,
    @Json(name = "android_id") val androidId: String
)

@JsonClass(generateAdapter = true)
data class SendOtpRequestDto(
    @Json(name = "email") val email: String,
    @Json(name = "client_fingerprint") val clientFingerprint: String,
    @Json(name = "hardware") val hardware: HardwarePayloadDto
)

@JsonClass(generateAdapter = true)
data class SendOtpResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "cooldown_seconds") val cooldownSeconds: Int,
    @Json(name = "stage") val stage: Int
)

@JsonClass(generateAdapter = true)
data class VerifyOtpRequestDto(
    @Json(name = "email") val email: String,
    @Json(name = "otp") val otp: String,
    @Json(name = "client_fingerprint") val clientFingerprint: String,
    @Json(name = "hardware") val hardware: HardwarePayloadDto
)

@JsonClass(generateAdapter = true)
data class GoogleAuthRequestDto(
    @Json(name = "id_token") val idToken: String,
    @Json(name = "client_fingerprint") val clientFingerprint: String,
    @Json(name = "hardware") val hardware: HardwarePayloadDto
)

@JsonClass(generateAdapter = true)
data class AuthSessionResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "access_token") val accessToken: String,
    @Json(name = "refresh_token") val refreshToken: String,
    @Json(name = "expires_in_sec") val expiresInSec: Long,
    @Json(name = "profile_completed") val profileCompleted: Boolean = false,
    @Json(name = "device_fingerprint") val deviceFingerprint: String = ""
)

@JsonClass(generateAdapter = true)
data class RefreshTokenRequestDto(
    @Json(name = "refresh_token") val refreshToken: String
)

@JsonClass(generateAdapter = true)
data class LogoutResponseDto(
    @Json(name = "status") val status: String
)

@JsonClass(generateAdapter = true)
data class LinkVerifyResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "profile_completed") val profileCompleted: Boolean = false,
    @Json(name = "access_token") val accessToken: String? = null,
    @Json(name = "refresh_token") val refreshToken: String? = null,
    @Json(name = "expires_in_sec") val expiresInSec: Long? = null,
    @Json(name = "device_fingerprint") val deviceFingerprint: String? = null
)

@JsonClass(generateAdapter = true)
data class ProfileSetupRequestDto(
    @Json(name = "full_name") val fullName: String,
    @Json(name = "username") val username: String,
    @Json(name = "country_code") val countryCode: String,
    @Json(name = "phone_number") val phoneNumber: String,
    @Json(name = "gender") val gender: String,
    @Json(name = "date_of_birth") val dateOfBirth: String,
    @Json(name = "location") val location: String,
    @Json(name = "bio") val bio: String,
    @Json(name = "avatar_upload_id") val avatarUploadId: String? = null
)

@JsonClass(generateAdapter = true)
data class ProfileSetupResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "profile_completed") val profileCompleted: Boolean
)

@JsonClass(generateAdapter = true)
data class AvatarUploadResponseDto(
    @Json(name = "upload_id") val uploadId: String,
    @Json(name = "fingerprint") val fingerprint: String,
    @Json(name = "mime_type") val mimeType: String,
    @Json(name = "byte_size") val byteSize: Int
)

@JsonClass(generateAdapter = true)
data class ContactUserDto(
    @Json(name = "user_id") val userId: String,
    @Json(name = "display_name") val displayName: String,
    @Json(name = "username") val username: String,
    @Json(name = "country") val country: String,
    @Json(name = "relationship_state") val relationshipState: String,
    @Json(name = "suggestion_score") val suggestionScore: Int = 0,
    @Json(name = "avatar_base64") val avatarBase64: String = ""
)

@JsonClass(generateAdapter = true)
data class DiscoverContactsResponseDto(
    @Json(name = "users") val users: List<ContactUserDto>
)

@JsonClass(generateAdapter = true)
data class SyncContactsRequestDto(
    @Json(name = "contact_hashes") val contactHashes: List<String>,
    @Json(name = "location") val location: String
)

@JsonClass(generateAdapter = true)
data class SyncContactsResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "count") val count: Int
)

@JsonClass(generateAdapter = true)
data class FollowActionRequestDto(
    @Json(name = "target_user_id") val targetUserId: String
)

@JsonClass(generateAdapter = true)
data class FollowActionResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "target_user_id") val targetUserId: String,
    @Json(name = "relationship_state") val relationshipState: String
)

@JsonClass(generateAdapter = true)
data class OwnerProfileResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "user_id") val userId: String = "",
    @Json(name = "full_name") val fullName: String = "",
    @Json(name = "username") val username: String = "",
    @Json(name = "phone_number") val phoneNumber: String = "",
    @Json(name = "gender") val gender: String = "",
    @Json(name = "date_of_birth") val dateOfBirth: String = "",
    @Json(name = "location") val location: String = "",
    @Json(name = "bio") val bio: String = "",
    @Json(name = "followers_count") val followersCount: Int = 0,
    @Json(name = "following_count") val followingCount: Int = 0,
    @Json(name = "background_upload_ids") val backgroundUploadIds: List<String> = emptyList(),
    @Json(name = "avatar_base64") val avatarBase64: String? = null,
    @Json(name = "background_images_base64") val backgroundImagesBase64: List<String>? = null
)

@JsonClass(generateAdapter = true)
data class SaveBackgroundsRequestDto(
    @Json(name = "upload_ids") val uploadIds: List<String>
)

@JsonClass(generateAdapter = true)
data class SaveBackgroundsResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "count") val count: Int
)

@JsonClass(generateAdapter = true)
data class OtherUserProfileResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "user_id") val userId: String,
    @Json(name = "full_name") val fullName: String = "",
    @Json(name = "username") val username: String = "",
    @Json(name = "bio") val bio: String = "",
    @Json(name = "country") val country: String = "",
    @Json(name = "followers_count") val followersCount: Int = 0,
    @Json(name = "following_count") val followingCount: Int = 0,
    @Json(name = "subscribers_count") val subscribersCount: Int = 0,
    @Json(name = "relationship_state") val relationshipState: String = "NONE",
    @Json(name = "avatar_base64") val avatarBase64: String = "",
    @Json(name = "background_images_base64") val backgroundImagesBase64: List<String> = emptyList(),
    @Json(name = "private_nickname") val privateNickname: String = "",
    @Json(name = "is_blocked") val isBlocked: Boolean = false
)

@JsonClass(generateAdapter = true)
data class SetNicknameRequestDto(
    @Json(name = "target_user_id") val targetUserId: String,
    @Json(name = "nickname") val nickname: String
)

@JsonClass(generateAdapter = true)
data class SetNicknameResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "nickname") val nickname: String = ""
)

@JsonClass(generateAdapter = true)
data class BlockUserRequestDto(
    @Json(name = "target_user_id") val targetUserId: String,
    @Json(name = "block") val block: Boolean
)

@JsonClass(generateAdapter = true)
data class BlockUserResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "blocked") val blocked: Boolean
)

@JsonClass(generateAdapter = true)
data class ReportUserRequestDto(
    @Json(name = "target_user_id") val targetUserId: String,
    @Json(name = "reason_code") val reasonCode: String,
    @Json(name = "details") val details: String
)

@JsonClass(generateAdapter = true)
data class ReportUserResponseDto(
    @Json(name = "status") val status: String
)

@JsonClass(generateAdapter = true)
data class PrivacySettingsDto(
    @Json(name = "status") val status: String? = null,
    @Json(name = "who_can_screenshot") val whoCanScreenshot: String = "anyone",
    @Json(name = "online_indicators") val onlineIndicators: String = "anyone",
    @Json(name = "typing_indicators") val typingIndicators: String = "anyone",
    @Json(name = "read_receipt") val readReceipt: Boolean = true,
    @Json(name = "forward_message") val forwardMessage: String = "anyone",
    @Json(name = "copy_message") val copyMessage: String = "anyone",
    @Json(name = "save_media") val saveMedia: String = "anyone",
    @Json(name = "message_request") val messageRequest: Boolean = true,
    @Json(name = "allow_calls") val allowCalls: String = "anyone"
)

@JsonClass(generateAdapter = true)
data class ChatThemeDto(
    @Json(name = "status") val status: String? = null,
    @Json(name = "theme_id") val themeId: String = "classic_home",
    @Json(name = "color_mode") val colorMode: String = "system"
)

@JsonClass(generateAdapter = true)
data class SignalPreKeyItemDto(
    @Json(name = "prekey_id") val preKeyId: Int,
    @Json(name = "public_key_b64") val publicKeyB64: String
)

@JsonClass(generateAdapter = true)
data class PublishSignalKeysRequestDto(
    @Json(name = "device_id") val deviceId: Int,
    @Json(name = "registration_id") val registrationId: Int,
    @Json(name = "identity_key_b64") val identityKeyB64: String,
    @Json(name = "signed_prekey_id") val signedPreKeyId: Int,
    @Json(name = "signed_prekey_b64") val signedPreKeyB64: String,
    @Json(name = "signed_prekey_sig_b64") val signedPreKeySigB64: String,
    @Json(name = "one_time_prekeys") val oneTimePreKeys: List<SignalPreKeyItemDto>
)

@JsonClass(generateAdapter = true)
data class SimpleStatusResponseDto(
    @Json(name = "status") val status: String
)

@JsonClass(generateAdapter = true)
data class PreKeyCountResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "count") val count: Int = 0
)

@JsonClass(generateAdapter = true)
data class SignalBundleResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "user_id") val userId: String,
    @Json(name = "device_id") val deviceId: Int,
    @Json(name = "registration_id") val registrationId: Int,
    @Json(name = "identity_key_b64") val identityKeyB64: String,
    @Json(name = "signed_prekey_id") val signedPreKeyId: Int,
    @Json(name = "signed_prekey_b64") val signedPreKeyB64: String,
    @Json(name = "signed_prekey_sig_b64") val signedPreKeySigB64: String,
    @Json(name = "one_time_prekey_id") val oneTimePreKeyId: Int? = null,
    @Json(name = "one_time_prekey_b64") val oneTimePreKeyB64: String? = null
)

@JsonClass(generateAdapter = true)
data class OpenConversationRequestDto(
    @Json(name = "peer_user_id") val peerUserId: String
)

@JsonClass(generateAdapter = true)
data class MessageReactionDto(
    @Json(name = "user_id") val userId: String,
    @Json(name = "reaction_key") val reactionKey: String,
    @Json(name = "updated_at_ms") val updatedAtMs: Long = 0L
)

@JsonClass(generateAdapter = true)
data class OpenConversationResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "conversation_id") val conversationId: String,
    @Json(name = "disappearing_ttl_sec") val disappearingTtlSec: Long = 0L,
    @Json(name = "pinned_message_id") val pinnedMessageId: String = "",
    @Json(name = "peer_allow_copy") val peerAllowCopy: Boolean = true,
    @Json(name = "peer_allow_forward") val peerAllowForward: Boolean = true,
    @Json(name = "peer_allow_screenshot") val peerAllowScreenshot: Boolean = true,
    @Json(name = "peer_allow_save_media") val peerAllowSaveMedia: Boolean = true
)

@JsonClass(generateAdapter = true)
data class ConversationSummaryDto(
    @Json(name = "conversation_id") val conversationId: String,
    @Json(name = "peer_user_id") val peerUserId: String,
    @Json(name = "peer_display_name") val peerDisplayName: String = "",
    @Json(name = "peer_username") val peerUsername: String = "",
    @Json(name = "peer_avatar_base64") val peerAvatarBase64: String = "",
    @Json(name = "peer_online") val peerOnline: Boolean = false,
    @Json(name = "disappearing_ttl_sec") val disappearingTtlSec: Long = 0L,
    @Json(name = "pinned_message_id") val pinnedMessageId: String = "",
    @Json(name = "muted_until_ms") val mutedUntilMs: Long = 0L,
    @Json(name = "unread_count") val unreadCount: Int = 0,
    @Json(name = "last_message_id") val lastMessageId: String = "",
    @Json(name = "last_message_seq") val lastMessageSeq: Long = 0L,
    @Json(name = "last_message_type") val lastMessageType: String = "",
    @Json(name = "last_message_protocol") val lastMessageProtocol: String = "",
    @Json(name = "last_ciphertext_b64") val lastCiphertextB64: String = "",
    @Json(name = "last_message_status") val lastMessageStatus: String = "sent",
    @Json(name = "last_message_outgoing") val lastMessageOutgoing: Boolean = false,
    @Json(name = "last_message_at_ms") val lastMessageAtMs: Long = 0L,
    @Json(name = "is_blocked") val isBlocked: Boolean = false,
    @Json(name = "peer_allow_copy") val peerAllowCopy: Boolean = true,
    @Json(name = "peer_allow_forward") val peerAllowForward: Boolean = true,
    @Json(name = "peer_allow_screenshot") val peerAllowScreenshot: Boolean = true,
    @Json(name = "peer_allow_save_media") val peerAllowSaveMedia: Boolean = true
)

@JsonClass(generateAdapter = true)
data class ListConversationsResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "user_id") val userId: String = "",
    @Json(name = "conversations") val conversations: List<ConversationSummaryDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ChatMessageDto(
    @Json(name = "message_id") val messageId: String,
    @Json(name = "conversation_id") val conversationId: String,
    @Json(name = "seq_id") val seqId: Long = 0L,
    @Json(name = "sender_id") val senderId: String,
    @Json(name = "recipient_id") val recipientId: String,
    @Json(name = "msg_type") val msgType: String,
    @Json(name = "e2ee_protocol") val e2eeProtocol: String,
    @Json(name = "ciphertext_b64") val ciphertextB64: String = "",
    @Json(name = "reply_to_message_id") val replyToMessageId: String = "",
    @Json(name = "is_forwarded") val isForwarded: Boolean = false,
    @Json(name = "media_url") val mediaUrl: String = "",
    @Json(name = "media_duration_ms") val mediaDurationMs: Int = 0,
    @Json(name = "status") val status: String = "sent",
    @Json(name = "view_once_consumed") val viewOnceConsumed: Boolean = false,
    @Json(name = "edited_at_ms") val editedAtMs: Long = 0L,
    @Json(name = "reactions") val reactions: List<MessageReactionDto> = emptyList(),
    @Json(name = "expires_at_ms") val expiresAtMs: Long = 0L,
    @Json(name = "created_at_ms") val createdAtMs: Long = 0L
)

@JsonClass(generateAdapter = true)
data class MessagesPagedResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "messages") val messages: List<ChatMessageDto> = emptyList(),
    @Json(name = "has_more") val hasMore: Boolean = false
)

@JsonClass(generateAdapter = true)
data class SendMessageRequestDto(
    @Json(name = "message_id") val messageId: String,
    @Json(name = "conversation_id") val conversationId: String,
    @Json(name = "recipient_id") val recipientId: String,
    @Json(name = "msg_type") val msgType: String,
    @Json(name = "e2ee_protocol") val e2eeProtocol: String,
    @Json(name = "ciphertext_b64") val ciphertextB64: String,
    @Json(name = "reply_to_message_id") val replyToMessageId: String? = null,
    @Json(name = "forwarded_from_user_id") val forwardedFromUserId: String? = null,
    @Json(name = "is_forwarded") val isForwarded: Boolean = false,
    @Json(name = "media_url") val mediaUrl: String? = null,
    @Json(name = "media_duration_ms") val mediaDurationMs: Int = 0
)

@JsonClass(generateAdapter = true)
data class SendMessageResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "message") val message: ChatMessageDto
)

@JsonClass(generateAdapter = true)
data class ReceiptRequestDto(
    @Json(name = "conversation_id") val conversationId: String,
    @Json(name = "message_id") val messageId: String,
    @Json(name = "status") val status: String
)

@JsonClass(generateAdapter = true)
data class ConsumeViewOnceRequestDto(
    @Json(name = "message_id") val messageId: String
)

@JsonClass(generateAdapter = true)
data class DisappearingRequestDto(
    @Json(name = "conversation_id") val conversationId: String,
    @Json(name = "ttl_seconds") val ttlSeconds: Long
)

@JsonClass(generateAdapter = true)
data class DisappearingResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "ttl_seconds") val ttlSeconds: Long
)

@JsonClass(generateAdapter = true)
data class MuteConversationRequestDto(
    @Json(name = "conversation_id") val conversationId: String,
    @Json(name = "muted_until_ms") val mutedUntilMs: Long
)

@JsonClass(generateAdapter = true)
data class MuteConversationResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "muted_until_ms") val mutedUntilMs: Long
)

@JsonClass(generateAdapter = true)
data class SharedMediaResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "items") val items: List<ChatMessageDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class RegisterFcmRequestDto(
    @Json(name = "token") val token: String
)

@JsonClass(generateAdapter = true)
data class FcmStatusResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "security_locked") val securityLocked: Boolean = false
)

@JsonClass(generateAdapter = true)
data class ReactMessageRequestDto(
    @Json(name = "conversation_id") val conversationId: String,
    @Json(name = "message_id") val messageId: String,
    @Json(name = "reaction_key") val reactionKey: String
)

@JsonClass(generateAdapter = true)
data class ReactMessageResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "reactions") val reactions: List<MessageReactionDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class EditMessageRequestDto(
    @Json(name = "conversation_id") val conversationId: String,
    @Json(name = "message_id") val messageId: String,
    @Json(name = "e2ee_protocol") val e2eeProtocol: String,
    @Json(name = "ciphertext_b64") val ciphertextB64: String
)

@JsonClass(generateAdapter = true)
data class EditMessageResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "edited_at_ms") val editedAtMs: Long = 0L
)

@JsonClass(generateAdapter = true)
data class PinMessageRequestDto(
    @Json(name = "conversation_id") val conversationId: String,
    @Json(name = "message_id") val messageId: String
)

@JsonClass(generateAdapter = true)
data class PinMessageResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "pinned_message_id") val pinnedMessageId: String = ""
)

@JsonClass(generateAdapter = true)
data class DeleteMessageRequestDto(
    @Json(name = "conversation_id") val conversationId: String,
    @Json(name = "message_id") val messageId: String,
    @Json(name = "scope") val scope: String
)

@JsonClass(generateAdapter = true)
data class PeerPrivacyResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "user_id") val userId: String = "",
    @Json(name = "allow_copy") val allowCopy: Boolean = true,
    @Json(name = "allow_forward") val allowForward: Boolean = true,
    @Json(name = "allow_screenshot") val allowScreenshot: Boolean = true,
    @Json(name = "allow_save_media") val allowSaveMedia: Boolean = true
)
