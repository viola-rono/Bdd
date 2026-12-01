package com.telefam.company.app.data.remote

import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Query

interface TelefamAuthApi {

    @POST("v1/auth/otp/send")
    suspend fun sendOtp(@Body body: SendOtpRequestDto): Response<SendOtpResponseDto>

    @POST("v1/auth/otp/verify")
    suspend fun verifyOtp(@Body body: VerifyOtpRequestDto): Response<AuthSessionResponseDto>

    @GET("v1/auth/link/verify")
    suspend fun verifyLink(
        @Query("token") token: String,
        @Query("email") email: String
    ): Response<LinkVerifyResponseDto>

    @Headers("Accept-Encoding: identity")
    @POST("v1/auth/google")
    suspend fun verifyGoogle(@Body body: GoogleAuthRequestDto): Response<AuthSessionResponseDto>

    @POST("v1/auth/refresh")
    suspend fun refreshSession(@Body body: RefreshTokenRequestDto): Response<AuthSessionResponseDto>

    @POST("v1/auth/logout")
    suspend fun logout(@Header("Authorization") bearerToken: String): Response<LogoutResponseDto>

    @POST("v1/profile/setup")
    suspend fun setupProfile(
        @Header("Authorization") bearerToken: String,
        @Body body: ProfileSetupRequestDto
    ): Response<ProfileSetupResponseDto>

    @POST("v1/profile/avatar")
    suspend fun uploadAvatar(
        @Header("Authorization") bearerToken: String,
        @Body imageBody: RequestBody
    ): Response<AvatarUploadResponseDto>

    @GET("v1/profile/me")
    suspend fun getOwnerProfile(
        @Header("Authorization") bearerToken: String
    ): Response<OwnerProfileResponseDto>

    @POST("v1/profile/edit")
    suspend fun editProfile(
        @Header("Authorization") bearerToken: String,
        @Body body: ProfileSetupRequestDto
    ): Response<ProfileSetupResponseDto>

    @POST("v1/profile/backgrounds")
    suspend fun saveProfileBackgrounds(
        @Header("Authorization") bearerToken: String,
        @Body body: SaveBackgroundsRequestDto
    ): Response<SaveBackgroundsResponseDto>

    @POST("v1/media/upload")
    suspend fun uploadMedia(
        @Header("Authorization") bearerToken: String,
        @Query("kind") kind: String,
        @Body imageBody: RequestBody
    ): Response<AvatarUploadResponseDto>

    @GET("v1/contacts/discover")
    suspend fun discoverContacts(
        @Header("Authorization") bearerToken: String,
        @Query("tab") tab: String,
        @Query("q") query: String
    ): Response<DiscoverContactsResponseDto>

    @POST("v1/contacts/sync")
    suspend fun syncContacts(
        @Header("Authorization") bearerToken: String,
        @Body body: SyncContactsRequestDto
    ): Response<SyncContactsResponseDto>

    @POST("v1/contacts/follow")
    suspend fun followUser(
        @Header("Authorization") bearerToken: String,
        @Body body: FollowActionRequestDto
    ): Response<FollowActionResponseDto>

    @POST("v1/contacts/unfollow")
    suspend fun unfollowUser(
        @Header("Authorization") bearerToken: String,
        @Body body: FollowActionRequestDto
    ): Response<FollowActionResponseDto>

    @GET("v1/users/profile")
    suspend fun getOtherUserProfile(
        @Header("Authorization") bearerToken: String,
        @Query("user_id") userId: String
    ): Response<OtherUserProfileResponseDto>

    @GET("v1/users/follows")
    suspend fun getUserFollows(
        @Header("Authorization") bearerToken: String,
        @Query("user_id") userId: String,
        @Query("kind") kind: String
    ): Response<DiscoverContactsResponseDto>

    @POST("v1/users/nickname")
    suspend fun setUserNickname(
        @Header("Authorization") bearerToken: String,
        @Body body: SetNicknameRequestDto
    ): Response<SetNicknameResponseDto>

    @POST("v1/users/block")
    suspend fun blockUser(
        @Header("Authorization") bearerToken: String,
        @Body body: BlockUserRequestDto
    ): Response<BlockUserResponseDto>

    @POST("v1/users/report")
    suspend fun reportUser(
        @Header("Authorization") bearerToken: String,
        @Body body: ReportUserRequestDto
    ): Response<ReportUserResponseDto>

    @GET("v1/privacy/settings")
    suspend fun getPrivacySettings(
        @Header("Authorization") bearerToken: String
    ): Response<PrivacySettingsDto>

    @POST("v1/privacy/settings")
    suspend fun updatePrivacySettings(
        @Header("Authorization") bearerToken: String,
        @Body body: PrivacySettingsDto
    ): Response<PrivacySettingsDto>

    @GET("v1/chats/theme")
    suspend fun getChatTheme(
        @Header("Authorization") bearerToken: String
    ): Response<ChatThemeDto>

    @POST("v1/chats/theme")
    suspend fun updateChatTheme(
        @Header("Authorization") bearerToken: String,
        @Body body: ChatThemeDto
    ): Response<ChatThemeDto>

    @POST("v1/e2ee/keys/publish")
    suspend fun publishSignalKeys(
        @Header("Authorization") bearerToken: String,
        @Body body: PublishSignalKeysRequestDto
    ): Response<SimpleStatusResponseDto>

    @GET("v1/e2ee/keys/bundle")
    suspend fun getSignalKeyBundle(
        @Header("Authorization") bearerToken: String,
        @Query("user_id") userId: String
    ): Response<SignalBundleResponseDto>

    @GET("v1/e2ee/keys/prekey-count")
    suspend fun getSignalPreKeyCount(
        @Header("Authorization") bearerToken: String
    ): Response<PreKeyCountResponseDto>

    @GET("v1/chats/conversations")
    suspend fun listConversations(
        @Header("Authorization") bearerToken: String,
        @Query("limit") limit: Int = 30
    ): Response<ListConversationsResponseDto>

    @POST("v1/chats/open")
    suspend fun openConversation(
        @Header("Authorization") bearerToken: String,
        @Body body: OpenConversationRequestDto
    ): Response<OpenConversationResponseDto>

    @GET("v1/chats/messages")
    suspend fun getMessagesPaged(
        @Header("Authorization") bearerToken: String,
        @Query("conversation_id") conversationId: String,
        @Query("before_seq") beforeSeq: Long? = null,
        @Query("limit") limit: Int = 30
    ): Response<MessagesPagedResponseDto>

    @POST("v1/chats/send")
    suspend fun sendMessage(
        @Header("Authorization") bearerToken: String,
        @Body body: SendMessageRequestDto
    ): Response<SendMessageResponseDto>

    @POST("v1/chats/receipt")
    suspend fun updateReceipt(
        @Header("Authorization") bearerToken: String,
        @Body body: ReceiptRequestDto
    ): Response<SimpleStatusResponseDto>

    @POST("v1/chats/voice-once/consume")
    suspend fun consumeViewOnce(
        @Header("Authorization") bearerToken: String,
        @Body body: ConsumeViewOnceRequestDto
    ): Response<SimpleStatusResponseDto>

    @POST("v1/chats/disappearing")
    suspend fun setDisappearingMessages(
        @Header("Authorization") bearerToken: String,
        @Body body: DisappearingRequestDto
    ): Response<DisappearingResponseDto>

    @POST("v1/chats/mute")
    suspend fun muteConversation(
        @Header("Authorization") bearerToken: String,
        @Body body: MuteConversationRequestDto
    ): Response<MuteConversationResponseDto>

    @GET("v1/chats/shared")
    suspend fun getSharedMedia(
        @Header("Authorization") bearerToken: String,
        @Query("conversation_id") conversationId: String,
        @Query("kind") kind: String
    ): Response<SharedMediaResponseDto>

    @POST("v1/chats/react")
    suspend fun reactToMessage(
        @Header("Authorization") bearerToken: String,
        @Body body: ReactMessageRequestDto
    ): Response<ReactMessageResponseDto>

    @POST("v1/chats/edit")
    suspend fun editMessage(
        @Header("Authorization") bearerToken: String,
        @Body body: EditMessageRequestDto
    ): Response<EditMessageResponseDto>

    @POST("v1/chats/pin")
    suspend fun pinMessage(
        @Header("Authorization") bearerToken: String,
        @Body body: PinMessageRequestDto
    ): Response<PinMessageResponseDto>

    @POST("v1/chats/delete")
    suspend fun deleteMessage(
        @Header("Authorization") bearerToken: String,
        @Body body: DeleteMessageRequestDto
    ): Response<SimpleStatusResponseDto>

    @GET("v1/chats/peer-privacy")
    suspend fun getPeerPrivacy(
        @Header("Authorization") bearerToken: String,
        @Query("user_id") userId: String
    ): Response<PeerPrivacyResponseDto>

    @POST("v1/push/register")
    suspend fun registerFcmToken(
        @Header("Authorization") bearerToken: String,
        @Body body: RegisterFcmRequestDto
    ): Response<FcmStatusResponseDto>
}
