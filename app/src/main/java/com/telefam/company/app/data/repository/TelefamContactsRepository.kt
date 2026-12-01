package com.telefam.company.app.data.repository

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.telefam.company.app.data.remote.BlockUserRequestDto
import com.telefam.company.app.data.remote.FollowActionRequestDto
import com.telefam.company.app.data.remote.ReportUserRequestDto
import com.telefam.company.app.data.remote.SetNicknameRequestDto
import com.telefam.company.app.data.remote.SyncContactsRequestDto
import com.telefam.company.app.data.remote.TelefamAuthApi
import com.telefam.company.app.engine.TelefamNativeBridge
import com.telefam.company.app.security.TelefamCountryDirectory
import com.telefam.company.app.security.TelefamEncryptedVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

enum class RelationshipState {
    NONE,
    FOLLOWING,
    FOLLOW_BACK,
    FRIENDS;

    companion object {
        fun fromWire(raw: String): RelationshipState = when (raw.uppercase()) {
            "FOLLOWING" -> FOLLOWING
            "FOLLOW_BACK" -> FOLLOW_BACK
            "FRIENDS" -> FRIENDS
            else -> NONE
        }
    }
}

enum class ContactsTab(val wire: String) {
    ALL("all"),
    SUGGESTIONS("suggestions"),
    FOLLOWERS("followers"),
    FOLLOWING("following")
}

data class DiscoverUser(
    val userId: String,
    val displayName: String,
    val username: String,
    val country: String,
    val relationshipState: RelationshipState,
    val suggestionScore: Int = 0,
    val avatarBase64: String = ""
) {
    val initials: String
        get() {
            val parts = displayName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return when {
                parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
                parts.isNotEmpty() -> parts[0].take(2).uppercase()
                else -> username.take(2).uppercase().ifEmpty { "TF" }
            }
        }
}

data class FollowToggleOutcome(
    val resolvedState: RelationshipState,
    val rateLimited: Boolean = false
)

data class OtherUserProfile(
    val userId: String,
    val fullName: String,
    val username: String,
    val bio: String = "",
    val country: String = "",
    val followersCount: Int = 0,
    val followingCount: Int = 0,
    val subscribersCount: Int = 0,
    val relationshipState: RelationshipState = RelationshipState.NONE,
    val avatarBase64: String = "",
    val backgroundImagesBase64: List<String> = emptyList(),
    val privateNickname: String = "",
    val isBlocked: Boolean = false,
    val cachedAtMs: Long = 0L
) {
    val visibleDisplayName: String
        get() = privateNickname.trim().ifBlank { fullName.ifBlank { username } }

    val initials: String
        get() {
            val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return when {
                parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
                parts.isNotEmpty() -> parts[0].take(2).uppercase()
                else -> username.take(2).uppercase().ifEmpty { "TF" }
            }
        }

    fun decodeAvatarBitmap(): Bitmap? = decodeSafeBitmap(avatarBase64, 512)

    fun decodeBackgroundBitmaps(): List<Bitmap> = backgroundImagesBase64
        .take(5)
        .mapNotNull { decodeSafeBitmap(it, 1080) }

    companion object {
        fun fromDiscoverUser(user: DiscoverUser): OtherUserProfile = OtherUserProfile(
            userId = user.userId,
            fullName = user.displayName,
            username = user.username,
            country = user.country,
            relationshipState = user.relationshipState
        )

        private fun decodeSafeBitmap(base64: String, maxDim: Int): Bitmap? {
            if (base64.isBlank()) return null
            return runCatching {
                val raw = Base64.getDecoder().decode(base64)
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(raw, 0, raw.size, opts)
                var sample = 1
                while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeByteArray(raw, 0, raw.size, decodeOpts)
            }.getOrNull()
        }
    }
}

private data class QueuedFollowMutation(
    val targetUserId: String,
    val follow: Boolean,
    val createdAtMs: Long
)

class TelefamContactsRepository(
    private val appContext: Context,
    private val api: TelefamAuthApi,
    private val vault: TelefamEncryptedVault,
    private val authRepository: TelefamAuthRepository
) {
    private val contactsCacheFile = "telefam_contacts.enc"
    private val followQueueFile = "telefam_follow_queue.enc"
    private val pendingHashesFile = "telefam_pending_hashes.enc"
    private val prefsFile = "telefam_contacts_prefs.enc"
    private val otherProfilesCacheFile = "telefam_other_profiles.enc"
    private val nicknamesFile = "telefam_user_nicknames.enc"
    private val blockedUsersFile = "telefam_blocked_users.enc"

    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var retryRunning = false

    init {
        registerConnectivityRetry()
    }

    fun hasContactsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isPermissionNoticeDismissed(): Boolean {
        val raw = vault.readEncryptedString(prefsFile) ?: return false
        return runCatching { JSONObject(raw).optBoolean("notice_dismissed", false) }.getOrDefault(false)
    }

    fun dismissPermissionNotice() {
        val obj = JSONObject().put("notice_dismissed", true)
        vault.writeEncryptedString(prefsFile, obj.toString())
    }

    fun loadCachedUsers(): List<DiscoverUser> {
        val encoded = vault.readEncryptedString(contactsCacheFile) ?: return emptyList()
        return runCatching {
            val gz = Base64.getDecoder().decode(encoded)
            val jsonStr = String(GZIPInputStream(gz.inputStream()).use { it.readBytes() }, StandardCharsets.UTF_8)
            val arr = JSONArray(jsonStr)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        DiscoverUser(
                            userId = o.optString("id"),
                            displayName = o.optString("name"),
                            username = o.optString("username"),
                            country = o.optString("country"),
                            relationshipState = RelationshipState.fromWire(o.optString("rel")),
                            suggestionScore = o.optInt("score", 0),
                            avatarBase64 = o.optString("avatar")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchDiscoverUsers(
        tab: ContactsTab,
        query: String
    ): TelefamAuthResult<List<DiscoverUser>> = withContext(Dispatchers.IO) {
        val session = authRepository.restoreSession()
            ?: return@withContext TelefamAuthResult.Success(filterLocally(loadCachedUsers(), tab, query))

        val bearer = "Bearer ${session.accessToken}"
        runCatching { api.discoverContacts(bearer, tab.wire, query.trim()) }.fold(
            onSuccess = { response ->
                val body = response.body()
                if (response.isSuccessful && body != null) {
                    val mapped = body.users.map { dto ->
                        DiscoverUser(
                            userId = dto.userId,
                            displayName = dto.displayName.ifBlank { dto.username },
                            username = dto.username,
                            country = dto.country,
                            relationshipState = RelationshipState.fromWire(dto.relationshipState),
                            suggestionScore = dto.suggestionScore,
                            avatarBase64 = dto.avatarBase64
                        )
                    }
                    if (tab == ContactsTab.ALL && query.isBlank()) {
                        saveCompressedEncryptedUsers(mapped)
                    }
                    TelefamAuthResult.Success(applyQueuedMutationsLocally(mapped))
                } else {
                    TelefamAuthResult.Success(filterLocally(loadCachedUsers(), tab, query))
                }
            },
            onFailure = {
                TelefamAuthResult.Success(filterLocally(loadCachedUsers(), tab, query))
            }
        )
    }

    suspend fun toggleFollowOfflineFirst(user: DiscoverUser): FollowToggleOutcome = withContext(Dispatchers.IO) {
        val shouldFollow = user.relationshipState == RelationshipState.NONE ||
            user.relationshipState == RelationshipState.FOLLOW_BACK

        val optimisticNext = when (user.relationshipState) {
            RelationshipState.NONE -> RelationshipState.FOLLOWING
            RelationshipState.FOLLOW_BACK -> RelationshipState.FRIENDS
            RelationshipState.FOLLOWING -> RelationshipState.NONE
            RelationshipState.FRIENDS -> RelationshipState.FOLLOW_BACK
        }

        // Update encrypted local cache immediately
        val updatedCache = loadCachedUsers().map {
            if (it.userId == user.userId) it.copy(relationshipState = optimisticNext) else it
        }
        if (updatedCache.isNotEmpty()) {
            saveCompressedEncryptedUsers(updatedCache)
        }

        // Try immediate API call; enqueue on offline/network failure
        val session = authRepository.restoreSession()
        if (session == null) {
            enqueueFollowMutation(QueuedFollowMutation(user.userId, shouldFollow, System.currentTimeMillis()))
            return@withContext FollowToggleOutcome(optimisticNext)
        }

        val bearer = "Bearer ${session.accessToken}"
        val req = FollowActionRequestDto(targetUserId = user.userId)
        val result = runCatching {
            if (shouldFollow) api.followUser(bearer, req) else api.unfollowUser(bearer, req)
        }

        val response = result.getOrNull()
        if (response != null && response.isSuccessful && response.body() != null) {
            val serverState = RelationshipState.fromWire(response.body()!!.relationshipState)
            val syncedCache = loadCachedUsers().map {
                if (it.userId == user.userId) it.copy(relationshipState = serverState) else it
            }
            if (syncedCache.isNotEmpty()) saveCompressedEncryptedUsers(syncedCache)
            return@withContext FollowToggleOutcome(serverState)
        }

        if (response?.code() == 429) {
            val revertedCache = loadCachedUsers().map {
                if (it.userId == user.userId) it.copy(relationshipState = user.relationshipState) else it
            }
            if (revertedCache.isNotEmpty()) saveCompressedEncryptedUsers(revertedCache)
            return@withContext FollowToggleOutcome(user.relationshipState, rateLimited = true)
        }

        // Offline or transient error: persist encrypted queue & trigger background retry
        enqueueFollowMutation(QueuedFollowMutation(user.userId, shouldFollow, System.currentTimeMillis()))
        scheduleBackgroundRetry()
        FollowToggleOutcome(optimisticNext)
    }

    fun syncHashedDeviceContactsInBackground() {
        if (!hasContactsPermission()) return
        bgScope.launch {
            val hashes = readAndHashDeviceContacts()
            if (hashes.isEmpty()) return@launch
            val locationSignal = authRepository.restoreProfile()?.location?.takeIf { it.isNotBlank() }
                ?: TelefamCountryDirectory.detectSuggestedCountry(appContext).name

            val session = authRepository.restoreSession()
            if (session == null) {
                savePendingHashes(hashes, locationSignal)
                return@launch
            }

            val bearer = "Bearer ${session.accessToken}"
            val ok = runCatching {
                api.syncContacts(bearer, SyncContactsRequestDto(hashes, locationSignal)).isSuccessful
            }.getOrDefault(false)

            if (!ok) {
                savePendingHashes(hashes, locationSignal)
                scheduleBackgroundRetry()
            } else {
                vault.deleteEncryptedFile(pendingHashesFile)
            }
        }
    }

    private fun readAndHashDeviceContacts(): List<String> {
        val out = LinkedHashSet<String>()
        val cr = appContext.contentResolver

        // Phone numbers
        runCatching {
            cr.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                null,
                null,
                null
            )?.use { cursor ->
                val idx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (idx >= 0 && cursor.moveToNext() && out.size < 1000) {
                    val raw = cursor.getString(idx).orEmpty()
                    val hash = TelefamNativeBridge.hashContactIdentifier(raw)
                    if (hash.length == 64) out.add(hash)
                }
            }
        }

        // Emails
        runCatching {
            cr.query(
                ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Email.ADDRESS),
                null,
                null,
                null
            )?.use { cursor ->
                val idx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)
                while (idx >= 0 && cursor.moveToNext() && out.size < 1000) {
                    val raw = cursor.getString(idx).orEmpty()
                    val hash = TelefamNativeBridge.hashContactIdentifier(raw)
                    if (hash.length == 64) out.add(hash)
                }
            }
        }

        return out.toList()
    }

    fun filterLocally(users: List<DiscoverUser>, tab: ContactsTab, query: String): List<DiscoverUser> {
        val queuedAdjusted = applyQueuedMutationsLocally(users)
        val tabFiltered = when (tab) {
            ContactsTab.ALL -> queuedAdjusted
            ContactsTab.SUGGESTIONS -> queuedAdjusted
                .filter { it.relationshipState == RelationshipState.NONE || it.relationshipState == RelationshipState.FOLLOW_BACK }
                .sortedByDescending { it.suggestionScore }
            ContactsTab.FOLLOWERS -> queuedAdjusted
                .filter { it.relationshipState == RelationshipState.FOLLOW_BACK || it.relationshipState == RelationshipState.FRIENDS }
            ContactsTab.FOLLOWING -> queuedAdjusted
                .filter { it.relationshipState == RelationshipState.FOLLOWING || it.relationshipState == RelationshipState.FRIENDS }
        }
        val q = query.trim().lowercase()
        if (q.isEmpty()) return tabFiltered
        return tabFiltered.filter {
            it.displayName.lowercase().contains(q) ||
                it.username.lowercase().contains(q) ||
                it.country.lowercase().contains(q)
        }
    }

    private fun applyQueuedMutationsLocally(users: List<DiscoverUser>): List<DiscoverUser> {
        val queue = readFollowQueue()
        if (queue.isEmpty()) return users
        val latestByTarget = queue.associateBy { it.targetUserId }
        return users.map { user ->
            val pending = latestByTarget[user.userId] ?: return@map user
            val next = if (pending.follow) {
                if (user.relationshipState == RelationshipState.FOLLOW_BACK || user.relationshipState == RelationshipState.FRIENDS) {
                    RelationshipState.FRIENDS
                } else {
                    RelationshipState.FOLLOWING
                }
            } else {
                if (user.relationshipState == RelationshipState.FRIENDS || user.relationshipState == RelationshipState.FOLLOW_BACK) {
                    RelationshipState.FOLLOW_BACK
                } else {
                    RelationshipState.NONE
                }
            }
            user.copy(relationshipState = next)
        }
    }

    @Synchronized
    private fun enqueueFollowMutation(item: QueuedFollowMutation) {
        val existing = readFollowQueue().filterNot { it.targetUserId == item.targetUserId }.toMutableList()
        existing.add(item)
        saveFollowQueue(existing)
    }

    private fun readFollowQueue(): List<QueuedFollowMutation> {
        val raw = vault.readEncryptedString(followQueueFile) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        QueuedFollowMutation(
                            targetUserId = o.getString("id"),
                            follow = o.getBoolean("f"),
                            createdAtMs = o.getLong("ts")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveFollowQueue(list: List<QueuedFollowMutation>) {
        if (list.isEmpty()) {
            vault.deleteEncryptedFile(followQueueFile)
            return
        }
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply {
                put("id", it.targetUserId)
                put("f", it.follow)
                put("ts", it.createdAtMs)
            })
        }
        vault.writeEncryptedString(followQueueFile, arr.toString())
    }

    private fun savePendingHashes(hashes: List<String>, location: String) {
        val obj = JSONObject().apply {
            put("loc", location)
            put("hashes", JSONArray(hashes))
        }
        vault.writeEncryptedString(pendingHashesFile, obj.toString())
    }

    private fun saveCompressedEncryptedUsers(users: List<DiscoverUser>) {
        val arr = JSONArray()
        users.forEach { u ->
            arr.put(JSONObject().apply {
                put("id", u.userId)
                put("name", u.displayName)
                put("username", u.username)
                put("country", u.country)
                put("rel", u.relationshipState.name)
                put("score", u.suggestionScore)
                put("avatar", u.avatarBase64)
            })
        }
        val gzOut = ByteArrayOutputStream()
        GZIPOutputStream(gzOut).use { it.write(arr.toString().toByteArray(StandardCharsets.UTF_8)) }
        vault.writeEncryptedString(contactsCacheFile, Base64.getEncoder().encodeToString(gzOut.toByteArray()))
    }

    private fun registerConnectivityRetry() {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    scheduleBackgroundRetry()
                }
            })
        }
    }

    fun scheduleBackgroundRetry() {
        if (retryRunning) return
        retryRunning = true
        bgScope.launch {
            var backoffMs = 2000L
            try {
                for (attempt in 0 until 4) {
                    val session = authRepository.restoreSession() ?: break
                    val bearer = "Bearer ${session.accessToken}"

                    // Flush pending hashed contacts
                    val pendingRaw = vault.readEncryptedString(pendingHashesFile)
                    if (pendingRaw != null) {
                        val obj = runCatching { JSONObject(pendingRaw) }.getOrNull()
                        val arr = obj?.optJSONArray("hashes")
                        val loc = obj?.optString("loc").orEmpty()
                        if (arr != null) {
                            val hashes = List(arr.length()) { idx -> arr.optString(idx) }.filter { it.length == 64 }
                            val ok = runCatching {
                                api.syncContacts(bearer, SyncContactsRequestDto(hashes, loc)).isSuccessful
                            }.getOrDefault(false)
                            if (ok) vault.deleteEncryptedFile(pendingHashesFile)
                        }
                    }

                    // Flush queued follow/unfollow mutations
                    val queue = readFollowQueue()
                    if (queue.isEmpty() && vault.readEncryptedString(pendingHashesFile) == null) break

                    val remaining = mutableListOf<QueuedFollowMutation>()
                    for (item in queue) {
                        val req = FollowActionRequestDto(item.targetUserId)
                        val res = runCatching {
                            if (item.follow) api.followUser(bearer, req) else api.unfollowUser(bearer, req)
                        }.getOrNull()
                        if (res == null || (!res.isSuccessful && res.code() != 400 && res.code() != 404)) {
                            remaining.add(item)
                        }
                    }
                    saveFollowQueue(remaining)
                    if (remaining.isEmpty() && vault.readEncryptedString(pendingHashesFile) == null) break
                    delay(backoffMs)
                    backoffMs *= 2
                }
            } finally {
                retryRunning = false
            }
        }
    }

    fun loadCachedOtherProfile(userId: String): OtherUserProfile? {
        val all = readOtherProfilesMap()
        val cached = all[userId] ?: return null
        val localNick = readNicknameMap()[userId] ?: cached.privateNickname
        val localBlocked = readBlockedSet().contains(userId) || cached.isBlocked
        return applyQueuedStateToProfile(
            cached.copy(privateNickname = localNick, isBlocked = localBlocked)
        )
    }

    suspend fun fetchOtherUserProfile(
        userId: String,
        seed: DiscoverUser? = null
    ): TelefamAuthResult<OtherUserProfile> = withContext(Dispatchers.IO) {
        val session = authRepository.restoreSession()
            ?: return@withContext TelefamAuthResult.Failure("Unable to refresh right now. Check your internet connection.")

        val bearer = "Bearer ${session.accessToken}"
        runCatching { api.getOtherUserProfile(bearer, userId) }.fold(
            onSuccess = { response ->
                val body = response.body()
                if (response.isSuccessful && body != null) {
                    val localNick = readNicknameMap()[userId].orEmpty()
                    val resolvedNick = body.privateNickname.ifBlank { localNick }
                    if (resolvedNick.isNotBlank()) saveLocalNickname(userId, resolvedNick)
                    val resolved = OtherUserProfile(
                        userId = body.userId.ifBlank { userId },
                        fullName = body.fullName.ifBlank { seed?.displayName ?: body.username },
                        username = body.username.ifBlank { seed?.username.orEmpty() },
                        bio = body.bio,
                        country = body.country.ifBlank { seed?.country.orEmpty() },
                        followersCount = body.followersCount,
                        followingCount = body.followingCount,
                        subscribersCount = body.subscribersCount,
                        relationshipState = RelationshipState.fromWire(body.relationshipState),
                        avatarBase64 = body.avatarBase64,
                        backgroundImagesBase64 = body.backgroundImagesBase64.take(5),
                        privateNickname = resolvedNick,
                        isBlocked = body.isBlocked,
                        cachedAtMs = System.currentTimeMillis()
                    )
                    val withQueued = applyQueuedStateToProfile(resolved)
                    saveOtherProfileToCache(withQueued)
                    TelefamAuthResult.Success(withQueued)
                } else {
                    TelefamAuthResult.Failure("An error has occurred. Please try again.")
                }
            },
            onFailure = {
                TelefamAuthResult.Failure("Unable to refresh right now. Check your internet connection.")
            }
        )
    }

    suspend fun fetchUserFollowList(
        userId: String,
        kind: String
    ): TelefamAuthResult<List<DiscoverUser>> = withContext(Dispatchers.IO) {
        val session = authRepository.restoreSession()
            ?: return@withContext TelefamAuthResult.Failure("Unable to refresh right now. Check your internet connection.")
        val bearer = "Bearer ${session.accessToken}"
        runCatching { api.getUserFollows(bearer, userId, kind) }.fold(
            onSuccess = { response ->
                val body = response.body()
                if (response.isSuccessful && body != null) {
                    val mapped = body.users.map { dto ->
                        DiscoverUser(
                            userId = dto.userId,
                            displayName = dto.displayName.ifBlank { dto.username },
                            username = dto.username,
                            country = dto.country,
                            relationshipState = RelationshipState.fromWire(dto.relationshipState),
                            suggestionScore = dto.suggestionScore,
                            avatarBase64 = dto.avatarBase64
                        )
                    }
                    TelefamAuthResult.Success(applyQueuedMutationsLocally(mapped))
                } else {
                    TelefamAuthResult.Failure("An error has occurred. Please try again.")
                }
            },
            onFailure = {
                TelefamAuthResult.Failure("Unable to refresh right now. Check your internet connection.")
            }
        )
    }

    suspend fun savePrivateNickname(
        targetUserId: String,
        nickname: String
    ): TelefamAuthResult<String> = withContext(Dispatchers.IO) {
        val clean = nickname.trim().take(40)
        saveLocalNickname(targetUserId, clean)
        loadCachedOtherProfile(targetUserId)?.let { cached ->
            saveOtherProfileToCache(cached.copy(privateNickname = clean))
        }

        val session = authRepository.restoreSession()
            ?: return@withContext TelefamAuthResult.Success(clean)
        val bearer = "Bearer ${session.accessToken}"
        val res = runCatching {
            api.setUserNickname(bearer, SetNicknameRequestDto(targetUserId, clean))
        }.getOrNull()
        if (res != null && !res.isSuccessful && res.code() in 400..429) {
            return@withContext TelefamAuthResult.Failure("An error has occurred. Please try again.")
        }
        TelefamAuthResult.Success(clean)
    }

    suspend fun setUserBlocked(
        targetUserId: String,
        block: Boolean
    ): TelefamAuthResult<Boolean> = withContext(Dispatchers.IO) {
        val session = authRepository.restoreSession()
            ?: return@withContext TelefamAuthResult.Failure("Unable to refresh right now. Check your internet connection.")

        val bearer = "Bearer ${session.accessToken}"
        runCatching {
            api.blockUser(bearer, BlockUserRequestDto(targetUserId, block))
        }.fold(
            onSuccess = { response ->
                if (response.isSuccessful) {
                    saveLocalBlocked(targetUserId, block)
                    loadCachedOtherProfile(targetUserId)?.let { cached ->
                        saveOtherProfileToCache(
                            cached.copy(
                                isBlocked = block,
                                relationshipState = if (block) RelationshipState.NONE else cached.relationshipState
                            )
                        )
                    }
                    if (block) {
                        val updatedContacts = loadCachedUsers().filterNot { it.userId == targetUserId }
                        saveCompressedEncryptedUsers(updatedContacts)
                    }
                    TelefamAuthResult.Success(block)
                } else {
                    TelefamAuthResult.Failure("An error has occurred. Please try again.")
                }
            },
            onFailure = {
                TelefamAuthResult.Failure("Unable to refresh right now. Check your internet connection.")
            }
        )
    }

    suspend fun submitUserReport(
        targetUserId: String,
        reasonCode: String,
        details: String
    ): TelefamAuthResult<Unit> = withContext(Dispatchers.IO) {
        val session = authRepository.restoreSession()
            ?: return@withContext TelefamAuthResult.Failure("Unable to refresh right now. Check your internet connection.")
        val bearer = "Bearer ${session.accessToken}"
        val cleanDetails = details.trim().take(300)
        runCatching {
            api.reportUser(bearer, ReportUserRequestDto(targetUserId, reasonCode, cleanDetails))
        }.fold(
            onSuccess = { response ->
                if (response.isSuccessful) {
                    TelefamAuthResult.Success(Unit)
                } else {
                    TelefamAuthResult.Failure("An error has occurred. Please try again.")
                }
            },
            onFailure = {
                TelefamAuthResult.Failure("Unable to refresh right now. Check your internet connection.")
            }
        )
    }

    fun updateCachedOtherProfileRelationship(
        targetUserId: String,
        newState: RelationshipState,
        followerDelta: Int
    ) {
        loadCachedOtherProfile(targetUserId)?.let { cached ->
            saveOtherProfileToCache(
                cached.copy(
                    relationshipState = newState,
                    followersCount = (cached.followersCount + followerDelta).coerceAtLeast(0)
                )
            )
        }
    }

    private fun applyQueuedStateToProfile(profile: OtherUserProfile): OtherUserProfile {
        val queue = readFollowQueue()
        val pending = queue.firstOrNull { it.targetUserId == profile.userId } ?: return profile
        val next = if (pending.follow) {
            if (profile.relationshipState == RelationshipState.FOLLOW_BACK ||
                profile.relationshipState == RelationshipState.FRIENDS
            ) {
                RelationshipState.FRIENDS
            } else {
                RelationshipState.FOLLOWING
            }
        } else {
            if (profile.relationshipState == RelationshipState.FRIENDS ||
                profile.relationshipState == RelationshipState.FOLLOW_BACK
            ) {
                RelationshipState.FOLLOW_BACK
            } else {
                RelationshipState.NONE
            }
        }
        return profile.copy(relationshipState = next)
    }

    private fun readOtherProfilesMap(): MutableMap<String, OtherUserProfile> {
        val encoded = vault.readEncryptedString(otherProfilesCacheFile) ?: return linkedMapOf()
        return runCatching {
            val gz = Base64.getDecoder().decode(encoded)
            val jsonStr = String(GZIPInputStream(gz.inputStream()).use { it.readBytes() }, StandardCharsets.UTF_8)
            val arr = JSONArray(jsonStr)
            val map = linkedMapOf<String, OtherUserProfile>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val bgsArr = o.optJSONArray("bgs")
                val bgs = if (bgsArr != null) {
                    List(bgsArr.length()) { idx -> bgsArr.optString(idx) }.filter { it.isNotBlank() }
                } else {
                    emptyList()
                }
                val profile = OtherUserProfile(
                    userId = o.optString("id"),
                    fullName = o.optString("name"),
                    username = o.optString("username"),
                    bio = o.optString("bio"),
                    country = o.optString("country"),
                    followersCount = o.optInt("followers", 0),
                    followingCount = o.optInt("following", 0),
                    subscribersCount = o.optInt("subs", 0),
                    relationshipState = RelationshipState.fromWire(o.optString("rel")),
                    avatarBase64 = o.optString("avatar"),
                    backgroundImagesBase64 = bgs,
                    privateNickname = o.optString("nick"),
                    isBlocked = o.optBoolean("blocked", false),
                    cachedAtMs = o.optLong("ts", 0L)
                )
                if (profile.userId.isNotBlank()) {
                    map[profile.userId] = profile
                }
            }
            map
        }.getOrDefault(linkedMapOf())
    }

    private fun saveOtherProfileToCache(profile: OtherUserProfile) {
        val map = readOtherProfilesMap()
        map.remove(profile.userId)
        map[profile.userId] = profile
        val trimmed = map.values.toList().takeLast(25)
        val arr = JSONArray()
        trimmed.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.userId)
                put("name", p.fullName)
                put("username", p.username)
                put("bio", p.bio)
                put("country", p.country)
                put("followers", p.followersCount)
                put("following", p.followingCount)
                put("subs", p.subscribersCount)
                put("rel", p.relationshipState.name)
                put("avatar", p.avatarBase64)
                put("bgs", JSONArray(p.backgroundImagesBase64))
                put("nick", p.privateNickname)
                put("blocked", p.isBlocked)
                put("ts", p.cachedAtMs)
            })
        }
        val gzOut = ByteArrayOutputStream()
        GZIPOutputStream(gzOut).use { it.write(arr.toString().toByteArray(StandardCharsets.UTF_8)) }
        vault.writeEncryptedString(otherProfilesCacheFile, Base64.getEncoder().encodeToString(gzOut.toByteArray()))
    }

    private fun readNicknameMap(): MutableMap<String, String> {
        val raw = vault.readEncryptedString(nicknamesFile) ?: return mutableMapOf()
        return runCatching {
            val obj = JSONObject(raw)
            val map = mutableMapOf<String, String>()
            obj.keys().forEach { key ->
                val value = obj.optString(key)
                if (value.isNotBlank()) map[key] = value
            }
            map
        }.getOrDefault(mutableMapOf())
    }

    private fun saveLocalNickname(userId: String, nickname: String) {
        val map = readNicknameMap()
        if (nickname.isBlank()) {
            map.remove(userId)
        } else {
            map[userId] = nickname
        }
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        vault.writeEncryptedString(nicknamesFile, obj.toString())
    }

    private fun readBlockedSet(): MutableSet<String> {
        val raw = vault.readEncryptedString(blockedUsersFile) ?: return mutableSetOf()
        return runCatching {
            val arr = JSONArray(raw)
            MutableList(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }.toMutableSet()
        }.getOrDefault(mutableSetOf())
    }

    private fun saveLocalBlocked(userId: String, blocked: Boolean) {
        val set = readBlockedSet()
        if (blocked) set.add(userId) else set.remove(userId)
        vault.writeEncryptedString(blockedUsersFile, JSONArray(set.toList()).toString())
    }
}
