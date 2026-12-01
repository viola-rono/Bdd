package com.telefam.company.app.data.repository

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.telefam.company.app.R
import com.telefam.company.app.data.remote.AuthSessionResponseDto
import com.telefam.company.app.data.remote.GoogleAuthRequestDto
import com.telefam.company.app.data.remote.HardwarePayloadDto
import com.telefam.company.app.data.remote.ProfileSetupRequestDto
import com.telefam.company.app.data.remote.RefreshTokenRequestDto
import com.telefam.company.app.data.remote.SaveBackgroundsRequestDto
import com.telefam.company.app.data.remote.SendOtpRequestDto
import com.telefam.company.app.data.remote.TelefamAuthApi
import com.telefam.company.app.data.remote.VerifyOtpRequestDto
import com.telefam.company.app.security.CooldownStatus
import com.telefam.company.app.security.CountryPhoneSpec
import com.telefam.company.app.security.SanitizedAvatar
import com.telefam.company.app.security.SanitizedMediaUpload
import com.telefam.company.app.security.TelefamCountryDirectory
import com.telefam.company.app.security.TelefamDeviceProfiler
import com.telefam.company.app.security.TelefamDeviceSnapshot
import com.telefam.company.app.security.TelefamEncryptedVault
import com.telefam.company.app.security.TelefamMediaSanitizer
import com.telefam.company.app.security.TelefamRateLimitEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

sealed interface TelefamAuthResult<out T> {
    data class Success<T>(val data: T) : TelefamAuthResult<T>
    data class Failure(val userMessage: String, val rateLimited: Boolean = false) : TelefamAuthResult<Nothing>
}

data class ActiveSession(
    val email: String,
    val accessToken: String,
    val refreshToken: String,
    val profileCompleted: Boolean = false,
    val userId: String = "",
    val deviceFingerprint: String = ""
)

data class LinkVerificationOutcome(
    val profileCompleted: Boolean,
    val session: ActiveSession? = null
)

data class TelefamProfile(
    val fullName: String,
    val username: String,
    val countryCode: String,
    val phoneNumber: String,
    val gender: String,
    val dateOfBirth: String,
    val location: String,
    val bio: String,
    val avatarFingerprint: String? = null,
    val followersCount: Int = 0,
    val followingCount: Int = 0
)

enum class AppThemeMode {
    SYSTEM,
    DARK,
    LIGHT
}

class TelefamAuthRepository(
    private val appContext: Context,
    private val api: TelefamAuthApi,
    private val profiler: TelefamDeviceProfiler,
    private val rateLimiter: TelefamRateLimitEngine,
    private val vault: TelefamEncryptedVault,
    val mediaSanitizer: TelefamMediaSanitizer,
    private val refreshApi: TelefamAuthApi = api
) {
    private val sessionFile = "telefam_vault.enc"
    private val profileFile = "telefam_profile.enc"
    private val prefsFile = "telefam_prefs.enc"
    @Volatile
    var onSessionCleared: (() -> Unit)? = null

    fun suggestCountry(): CountryPhoneSpec = TelefamCountryDirectory.detectSuggestedCountry(appContext)

    fun deriveNameAndUsernameFromEmail(email: String): Pair<String, String> {
        val prefix = email.substringBefore('@').trim()
        if (prefix.isEmpty()) return "" to ""
        val nameParts = prefix
            .split('.', '_', '-', '+')
            .filter { it.isNotBlank() }
            .map { part ->
                val clean = part.filter { it.isLetter() }
                if (clean.isNotEmpty()) {
                    clean.lowercase().replaceFirstChar { it.uppercase() }
                } else {
                    ""
                }
            }
            .filter { it.isNotEmpty() }
        val fullName = nameParts.joinToString(" ")
        val username = prefix.lowercase()
            .filter { it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '.' }
            .take(30)
        return fullName to username
    }

    fun readThemeMode(): AppThemeMode {
        val raw = vault.readEncryptedString(prefsFile) ?: return AppThemeMode.SYSTEM
        return runCatching {
            val obj = JSONObject(raw)
            AppThemeMode.valueOf(obj.optString("theme", AppThemeMode.SYSTEM.name))
        }.getOrDefault(AppThemeMode.SYSTEM)
    }

    fun saveThemeMode(mode: AppThemeMode) {
        val obj = JSONObject().put("theme", mode.name)
        vault.writeEncryptedString(prefsFile, obj.toString())
    }

    fun inspectCooldown(email: String): CooldownStatus {
        val snap = profiler.collectSnapshot()
        return rateLimiter.inspectCooldown(email, snap.deviceFingerprint)
    }

    suspend fun sendOtp(email: String): TelefamAuthResult<CooldownStatus> = withContext(Dispatchers.IO) {
        val normalized = email.trim().lowercase()
        val snap = profiler.collectSnapshot()

        val localCooldown = rateLimiter.inspectCooldown(normalized, snap.deviceFingerprint)
        if (!localCooldown.allowed) {
            return@withContext TelefamAuthResult.Failure(
                userMessage = "Too many requests. Please wait before trying again.",
                rateLimited = true
            )
        }

        val req = SendOtpRequestDto(
            email = normalized,
            clientFingerprint = snap.deviceFingerprint,
            hardware = snap.toDto()
        )

        runCatching { api.sendOtp(req) }.fold(
            onSuccess = { response ->
                if (response.isSuccessful && response.body() != null) {
                    val body = response.body()!!
                    val updated = rateLimiter.recordSend(
                        email = normalized,
                        deviceFingerprint = snap.deviceFingerprint,
                        serverCooldownSeconds = body.cooldownSeconds
                    )
                    TelefamAuthResult.Success(updated)
                } else if (response.code() == 429) {
                    rateLimiter.recordSend(normalized, snap.deviceFingerprint)
                    TelefamAuthResult.Failure(
                        userMessage = "Too many requests. Please wait before trying again.",
                        rateLimited = true
                    )
                } else {
                    TelefamAuthResult.Failure("An error has occurred. Please try again.")
                }
            },
            onFailure = {
                TelefamAuthResult.Failure("An error has occurred. Please try again.")
            }
        )
    }

    suspend fun verifyOtp(email: String, otp: String): TelefamAuthResult<ActiveSession> = withContext(Dispatchers.IO) {
        val normalized = email.trim().lowercase()
        val snap = profiler.collectSnapshot()
        val req = VerifyOtpRequestDto(
            email = normalized,
            otp = otp.trim(),
            clientFingerprint = snap.deviceFingerprint,
            hardware = snap.toDto()
        )

        runCatching { api.verifyOtp(req) }.fold(
            onSuccess = { response ->
                val body = response.body()
                if (response.isSuccessful && body != null) {
                    val session = persistVerifiedSession(normalized, body)
                    TelefamAuthResult.Success(session)
                } else if (response.code() == 429) {
                    TelefamAuthResult.Failure("Too many requests. Please wait before trying again.", rateLimited = true)
                } else {
                    TelefamAuthResult.Failure("An error has occurred. Please try again.")
                }
            },
            onFailure = {
                TelefamAuthResult.Failure("An error has occurred. Please try again.")
            }
        )
    }

    suspend fun verifyEmailLink(token: String, email: String): TelefamAuthResult<LinkVerificationOutcome> = withContext(Dispatchers.IO) {
        val normEmail = email.trim().lowercase()
        runCatching { api.verifyLink(token.trim(), normEmail) }.fold(
            onSuccess = { response ->
                val body = response.body()
                if (response.isSuccessful && body != null) {
                    val session = if (!body.accessToken.isNullOrBlank() && !body.refreshToken.isNullOrBlank()) {
                        persistVerifiedSession(
                            normEmail,
                            AuthSessionResponseDto(
                                status = body.status,
                                accessToken = body.accessToken,
                                refreshToken = body.refreshToken,
                                expiresInSec = body.expiresInSec ?: 900L,
                                profileCompleted = body.profileCompleted,
                                deviceFingerprint = body.deviceFingerprint.orEmpty()
                            )
                        )
                    } else {
                        null
                    }
                    TelefamAuthResult.Success(LinkVerificationOutcome(body.profileCompleted, session))
                } else {
                    TelefamAuthResult.Failure("An error has occurred. Please try again.")
                }
            },
            onFailure = {
                TelefamAuthResult.Failure("An error has occurred. Please try again.")
            }
        )
    }

    suspend fun refreshSession(): TelefamAuthResult<ActiveSession> = withContext(Dispatchers.IO) {
        val current = restoreSession()
            ?: return@withContext TelefamAuthResult.Failure("An error has occurred. Please try again.")
        if (current.refreshToken.isBlank()) {
            return@withContext TelefamAuthResult.Failure("An error has occurred. Please try again.")
        }
        runCatching { refreshApi.refreshSession(RefreshTokenRequestDto(current.refreshToken)) }.fold(
            onSuccess = { response ->
                val body = response.body()
                if (response.isSuccessful && body != null) {
                    TelefamAuthResult.Success(persistVerifiedSession(current.email, body))
                } else {
                    TelefamAuthResult.Failure("An error has occurred. Please try again.")
                }
            },
            onFailure = {
                TelefamAuthResult.Failure("An error has occurred. Please try again.")
            }
        )
    }

    suspend fun logoutAndClearSession() = withContext(Dispatchers.IO) {
        val session = restoreSession()
        if (session != null && session.accessToken.isNotBlank()) {
            runCatching { api.logout("Bearer ${session.accessToken}") }
        }
        clearSession()
    }

    suspend fun signInWithGoogle(activityContext: Context): TelefamAuthResult<ActiveSession> {
        val webClientId = activityContext.getString(R.string.default_web_client_id).trim()
        if (webClientId.isEmpty() || webClientId.startsWith("YOUR_")) {
            return TelefamAuthResult.Failure("An error has occurred. Please try again.")
        }

        return try {
            val credentialManager = CredentialManager.create(activityContext)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(false)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val result = credentialManager.getCredential(
                request = request,
                context = activityContext
            )

            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                verifyGoogleIdTokenWithServer(googleCred.id, googleCred.idToken)
            } else {
                TelefamAuthResult.Failure("An error has occurred. Please try again.")
            }
        } catch (_: Exception) {
            TelefamAuthResult.Failure("An error has occurred. Please try again.")
        }
    }

    suspend fun submitProfileSetup(
        profile: TelefamProfile,
        sanitizedAvatar: SanitizedAvatar?
    ): TelefamAuthResult<TelefamProfile> = withContext(Dispatchers.IO) {
        val session = restoreSession()
            ?: return@withContext TelefamAuthResult.Failure("An error has occurred. Please try again.")

        val bearer = "Bearer ${session.accessToken}"
        var uploadId: String? = null

        if (sanitizedAvatar != null) {
            val mediaType = sanitizedAvatar.mimeType.toMediaType()
            val body = sanitizedAvatar.cleanBytes.toRequestBody(mediaType)
            val uploadRes = runCatching { api.uploadAvatar(bearer, body) }
            uploadId = uploadRes.getOrNull()?.body()?.uploadId?.takeIf { it.isNotBlank() }
            if (uploadRes.isFailure || uploadRes.getOrNull()?.isSuccessful != true || uploadId == null) {
                return@withContext TelefamAuthResult.Failure("An error has occurred. Please try again.")
            }
        }

        val req = ProfileSetupRequestDto(
            fullName = profile.fullName,
            username = profile.username,
            countryCode = profile.countryCode,
            phoneNumber = profile.phoneNumber,
            gender = profile.gender,
            dateOfBirth = profile.dateOfBirth,
            location = profile.location,
            bio = profile.bio,
            avatarUploadId = uploadId
        )

        runCatching { api.setupProfile(bearer, req) }.fold(
            onSuccess = { response ->
                if (response.isSuccessful && response.body()?.profileCompleted == true) {
                    val savedProfile = profile.copy(avatarFingerprint = sanitizedAvatar?.fingerprint ?: profile.avatarFingerprint)
                    sanitizedAvatar?.let { mediaSanitizer.saveCompressedEncryptedAvatar(it.cleanBytes) }
                    persistCompressedEncryptedProfile(savedProfile)
                    markSessionProfileCompleted(session)
                    TelefamAuthResult.Success(savedProfile)
                } else {
                    TelefamAuthResult.Failure("An error has occurred. Please try again.")
                }
            },
            onFailure = {
                TelefamAuthResult.Failure("An error has occurred. Please try again.")
            }
        )
    }

    suspend fun refreshOwnerProfile(): TelefamProfile? = withContext(Dispatchers.IO) {
        val cached = restoreProfile()
        val session = restoreSession() ?: return@withContext cached
        val bearer = "Bearer ${session.accessToken}"
        val remote = runCatching { api.getOwnerProfile(bearer) }.getOrNull()
        val body = remote?.body()
        if (remote != null && remote.isSuccessful && body != null && body.fullName.isNotBlank()) {
            if (body.userId.isNotBlank()) {
                saveSessionUserId(body.userId)
            }
            val merged = TelefamProfile(
                fullName = body.fullName,
                username = body.username,
                countryCode = cached?.countryCode.orEmpty().ifBlank { "+254" },
                phoneNumber = cached?.phoneNumber.orEmpty().ifBlank { body.phoneNumber },
                gender = body.gender.ifBlank { cached?.gender.orEmpty() },
                dateOfBirth = body.dateOfBirth.ifBlank { cached?.dateOfBirth.orEmpty() },
                location = body.location.ifBlank { cached?.location.orEmpty() },
                bio = body.bio,
                avatarFingerprint = cached?.avatarFingerprint,
                followersCount = body.followersCount,
                followingCount = body.followingCount
            )
            mediaSanitizer.restoreServerAvatar(body.avatarBase64)
            mediaSanitizer.restoreServerBackgrounds(body.backgroundImagesBase64)
            persistCompressedEncryptedProfile(merged)
            return@withContext merged
        }
        cached
    }

    suspend fun editOwnerProfile(
        updated: TelefamProfile,
        sanitizedAvatar: SanitizedAvatar? = null
    ): TelefamAuthResult<TelefamProfile> = withContext(Dispatchers.IO) {
        val savedLocally = updated.copy(
            avatarFingerprint = sanitizedAvatar?.fingerprint ?: updated.avatarFingerprint
        )
        val session = restoreSession() ?: run {
            if (sanitizedAvatar != null) {
                return@withContext TelefamAuthResult.Failure("Sign in and try uploading your photo again.")
            }
            persistCompressedEncryptedProfile(savedLocally)
            return@withContext TelefamAuthResult.Success(savedLocally)
        }
        val bearer = "Bearer ${session.accessToken}"
        var uploadId: String? = null
        if (sanitizedAvatar != null) {
            val body = sanitizedAvatar.cleanBytes.toRequestBody(sanitizedAvatar.mimeType.toMediaType())
            val upRes = runCatching { api.uploadMedia(bearer, "avatar", body) }.getOrNull()
                ?: return@withContext TelefamAuthResult.Failure("Unable to upload your profile photo. Check your connection and try again.")
            uploadId = upRes.body()?.uploadId?.takeIf { it.isNotBlank() }
            if (!upRes.isSuccessful || uploadId == null) {
                return@withContext TelefamAuthResult.Failure("Unable to upload your profile photo. Please try again.")
            }
        }

        val req = ProfileSetupRequestDto(
            fullName = savedLocally.fullName,
            username = savedLocally.username,
            countryCode = savedLocally.countryCode,
            phoneNumber = savedLocally.phoneNumber,
            gender = savedLocally.gender,
            dateOfBirth = savedLocally.dateOfBirth,
            location = savedLocally.location,
            bio = savedLocally.bio,
            avatarUploadId = uploadId
        )
        val response = runCatching { api.editProfile(bearer, req) }.getOrNull()
            ?: return@withContext TelefamAuthResult.Failure("Unable to save your profile. Check your connection and try again.")
        if (!response.isSuccessful || response.body()?.profileCompleted != true) {
            return@withContext TelefamAuthResult.Failure("Unable to save your profile. Please check your details and try again.")
        }
        sanitizedAvatar?.let { mediaSanitizer.saveCompressedEncryptedAvatar(it.cleanBytes) }
        persistCompressedEncryptedProfile(savedLocally)
        TelefamAuthResult.Success(savedLocally)
    }

    suspend fun saveBackgroundPhotos(uploads: List<SanitizedMediaUpload>): TelefamAuthResult<Int> = withContext(Dispatchers.IO) {
        val capped = uploads.take(5)
        val session = restoreSession()
            ?: return@withContext TelefamAuthResult.Failure("Sign in and try saving your background photos again.")
        val bearer = "Bearer ${session.accessToken}"
        val uploadIds = mutableListOf<String>()
        for (item in capped) {
            val body = item.cleanBytes.toRequestBody(item.mimeType.toMediaType())
            val res = runCatching { api.uploadMedia(bearer, "background", body) }.getOrNull()
                ?: return@withContext TelefamAuthResult.Failure("Unable to upload a background photo. Check your connection and try again.")
            val id = res.body()?.uploadId
            if (!res.isSuccessful || id.isNullOrBlank()) {
                return@withContext TelefamAuthResult.Failure("Unable to upload a background photo. Please try again.")
            }
            uploadIds.add(id)
        }
        val saveResponse = runCatching {
            api.saveProfileBackgrounds(bearer, SaveBackgroundsRequestDto(uploadIds))
        }.getOrNull() ?: return@withContext TelefamAuthResult.Failure("Unable to save background photos. Check your connection and try again.")
        if (!saveResponse.isSuccessful || saveResponse.body()?.count != uploadIds.size) {
            return@withContext TelefamAuthResult.Failure("Unable to save background photos. Please try again.")
        }
        mediaSanitizer.saveCompressedEncryptedBackgrounds(capped.map { it.cleanBytes })
        TelefamAuthResult.Success(capped.size)
    }

    private suspend fun verifyGoogleIdTokenWithServer(
        email: String,
        idToken: String
    ): TelefamAuthResult<ActiveSession> = withContext(Dispatchers.IO) {
        val snap = profiler.collectSnapshot()
        val req = GoogleAuthRequestDto(
            idToken = idToken,
            clientFingerprint = snap.deviceFingerprint,
            hardware = snap.toDto()
        )
        val response = try {
            api.verifyGoogle(req)
        } catch (error: Exception) {
            return@withContext TelefamAuthResult.Failure(
                "Google response processing failed (${error.javaClass.simpleName})."
            )
        }
        if (!response.isSuccessful) {
            return@withContext TelefamAuthResult.Failure(
                "Google sign-in server returned HTTP ${response.code()}."
            )
        }
        val body = response.body()
            ?: return@withContext TelefamAuthResult.Failure("Google sign-in returned an empty session response.")
        try {
            TelefamAuthResult.Success(persistVerifiedSession(email.lowercase(), body))
        } catch (error: Exception) {
            TelefamAuthResult.Failure(
                "Google sign-in succeeded, but session storage failed (${error.javaClass.simpleName})."
            )
        }
    }

    fun restoreSession(): ActiveSession? {
        val raw = vault.readEncryptedString(sessionFile) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val email = obj.optString("email")
            val access = obj.optString("access")
            val refresh = obj.optString("refresh")
            val completed = obj.optBoolean("profile_completed", false)
            val userId = obj.optString("user_id", "")
            val deviceFingerprint = obj.optString("device_fingerprint", "")
            if (email.isNotBlank() && access.isNotBlank() && isValidDeviceFingerprint(deviceFingerprint)) {
                ActiveSession(
                    email = email,
                    accessToken = access,
                    refreshToken = refresh,
                    profileCompleted = completed,
                    userId = userId,
                    deviceFingerprint = deviceFingerprint
                )
            } else {
                null
            }
        }.getOrNull()
    }

    private fun isValidDeviceFingerprint(value: String): Boolean =
        value.length == 64 && value.all { it in '0'..'9' || it.lowercaseChar() in 'a'..'f' }

    fun saveSessionUserId(userId: String) {
        val clean = userId.trim()
        if (clean.isBlank()) return
        val raw = vault.readEncryptedString(sessionFile) ?: return
        runCatching {
            val obj = JSONObject(raw)
            if (obj.optString("user_id", "") != clean) {
                obj.put("user_id", clean)
                vault.writeEncryptedString(sessionFile, obj.toString())
            }
        }
    }

    fun restoreProfile(): TelefamProfile? {
        val encoded = vault.readEncryptedString(profileFile) ?: return null
        return runCatching {
            val gzBytes = Base64.getDecoder().decode(encoded)
            val jsonStr = String(GZIPInputStream(gzBytes.inputStream()).use { it.readBytes() }, StandardCharsets.UTF_8)
            val obj = JSONObject(jsonStr)
            TelefamProfile(
                fullName = obj.optString("full_name"),
                username = obj.optString("username"),
                countryCode = obj.optString("country_code"),
                phoneNumber = obj.optString("phone_number"),
                gender = obj.optString("gender"),
                dateOfBirth = obj.optString("dob"),
                location = obj.optString("location"),
                bio = obj.optString("bio"),
                avatarFingerprint = obj.optString("avatar_fp").takeIf { it.isNotBlank() },
                followersCount = obj.optInt("followers_count", 0),
                followingCount = obj.optInt("following_count", 0)
            )
        }.getOrNull()
    }

    fun clearSession() {
        vault.deleteEncryptedFile(sessionFile)
        vault.deleteEncryptedFile(profileFile)
        vault.deleteEncryptedFile("telefam_contacts.enc")
        vault.deleteEncryptedFile("telefam_follow_queue.enc")
        vault.deleteEncryptedFile("telefam_pending_hashes.enc")
        vault.deleteEncryptedFile("telefam_contacts_prefs.enc")
        vault.deleteEncryptedFile("telefam_other_profiles.enc")
        vault.deleteEncryptedFile("telefam_user_nicknames.enc")
        vault.deleteEncryptedFile("telefam_blocked_users.enc")
        vault.deleteEncryptedFile("telefam_privacy_settings.enc")
        vault.deleteEncryptedFile("telefam_privacy_pending.enc")
        vault.deleteEncryptedFile("telefam_chat_theme.enc")
        vault.deleteEncryptedFile("telefam_chat_theme_pending.enc")
        vault.deleteEncryptedFile("telefam_fcm_token.enc")
        mediaSanitizer.clearCachedAvatar()
        mediaSanitizer.clearCachedBackgrounds()
        runCatching { onSessionCleared?.invoke() }
    }

    private fun markSessionProfileCompleted(session: ActiveSession) {
        val latest = restoreSession()
            ?.takeIf { it.email.equals(session.email, ignoreCase = true) }
            ?: session
        val json = JSONObject().apply {
            put("email", latest.email)
            put("access", latest.accessToken)
            put("refresh", latest.refreshToken)
            put("profile_completed", true)
            put("device_fingerprint", latest.deviceFingerprint)
            if (latest.userId.isNotBlank()) put("user_id", latest.userId)
        }
        vault.writeEncryptedString(sessionFile, json.toString())
    }

    private fun persistCompressedEncryptedProfile(profile: TelefamProfile) {
        val json = JSONObject().apply {
            put("full_name", profile.fullName)
            put("username", profile.username)
            put("country_code", profile.countryCode)
            put("phone_number", profile.phoneNumber)
            put("gender", profile.gender)
            put("dob", profile.dateOfBirth)
            put("location", profile.location)
            put("bio", profile.bio)
            put("avatar_fp", profile.avatarFingerprint.orEmpty())
            put("followers_count", profile.followersCount)
            put("following_count", profile.followingCount)
        }.toString()
        val gzOut = ByteArrayOutputStream()
        GZIPOutputStream(gzOut).use { it.write(json.toByteArray(StandardCharsets.UTF_8)) }
        vault.writeEncryptedString(profileFile, Base64.getEncoder().encodeToString(gzOut.toByteArray()))
    }

    private fun persistVerifiedSession(email: String, dto: AuthSessionResponseDto): ActiveSession {
        val existingUserId = restoreSession()
            ?.takeIf { it.email.equals(email, ignoreCase = true) }
            ?.userId
            .orEmpty()
        val json = JSONObject().apply {
            put("email", email)
            put("access", dto.accessToken)
            put("refresh", dto.refreshToken)
            put("exp", System.currentTimeMillis() / 1000L + dto.expiresInSec)
            put("profile_completed", dto.profileCompleted)
            put("device_fingerprint", dto.deviceFingerprint)
            if (existingUserId.isNotBlank()) put("user_id", existingUserId)
        }
        vault.writeEncryptedString(sessionFile, json.toString())
        return ActiveSession(
            email = email,
            accessToken = dto.accessToken,
            refreshToken = dto.refreshToken,
            profileCompleted = dto.profileCompleted,
            userId = existingUserId,
            deviceFingerprint = dto.deviceFingerprint
        )
    }

    private fun TelefamDeviceSnapshot.toDto(): HardwarePayloadDto = HardwarePayloadDto(
        deviceName = deviceName,
        model = model,
        manufacturer = manufacturer,
        hardware = hardware,
        board = board,
        imeiDigest = imeiDigest,
        androidId = androidIdDigest
    )
}
