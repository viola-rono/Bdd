package com.telefam.company.app.data.repository

import android.content.Context
import com.telefam.company.app.data.local.CachedStickerEntity
import com.telefam.company.app.data.local.ChatDao
import com.telefam.company.app.data.remote.KlipdropMediaItem
import com.telefam.company.app.data.remote.KlipdropMediaType
import com.telefam.company.app.data.remote.KlipdropSearchPage
import com.telefam.company.app.data.remote.KlipdropStickerClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class TelefamStickerRepository(
    private val appContext: Context,
    private val client: KlipdropStickerClient,
    private val chatDao: ChatDao
) {
    private val cacheDir: File by lazy {
        File(appContext.filesDir, "stickers").apply { mkdirs() }
    }
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun searchMedia(
        mediaType: KlipdropMediaType,
        query: String,
        page: Int = 1
    ): TelefamAuthResult<KlipdropSearchPage> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        val res = runCatching { client.searchMedia(mediaType, trimmed, page, 30) }
        res.fold(
            onSuccess = { fetched ->
                val enriched = fetched.items.map { item ->
                    val localFile = cacheFileFor(item)
                    if (localFile.exists() && localFile.length() > 0L) {
                        item.copy(localCachePath = localFile.absolutePath)
                    } else {
                        item
                    }
                }
                if (page == 1 && trimmed.isEmpty()) {
                    val now = System.currentTimeMillis()
                    chatDao.upsertStickers(
                        enriched.mapIndexed { idx, item ->
                            CachedStickerEntity(
                                stickerId = item.id,
                                mediaType = item.mediaType.wire,
                                title = item.title,
                                previewUrl = item.previewUrl,
                                downloadUrl = item.downloadUrl,
                                ext = item.ext,
                                width = item.width,
                                height = item.height,
                                localCachePath = item.localCachePath,
                                isGreeting = mediaType == KlipdropMediaType.STICKERS && idx == 0,
                                updatedAtMs = now
                            )
                        }
                    )
                    prefetchSilently(enriched.take(12))
                }
                TelefamAuthResult.Success(fetched.copy(items = enriched))
            },
            onFailure = {
                if (page == 1) {
                    val cached = chatDao.getCachedStickers(mediaType.wire, 30).filter {
                        trimmed.isEmpty() || it.title.contains(trimmed, ignoreCase = true)
                    }
                    if (cached.isNotEmpty()) {
                        return@withContext TelefamAuthResult.Success(
                            KlipdropSearchPage(
                                items = cached.map { it.toDomain() },
                                hasNext = false,
                                page = 1
                            )
                        )
                    }
                }
                TelefamAuthResult.Failure("An error has occurred. Please try again.")
            }
        )
    }

    suspend fun loadGreetingSticker(): KlipdropMediaItem? = withContext(Dispatchers.IO) {
        val cached = chatDao.getGreetingSticker()
        if (cached != null) {
            return@withContext cached.toDomain()
        }
        val res = runCatching { client.searchMedia(KlipdropMediaType.STICKERS, "hello wave", 1, 8) }.getOrNull()
        val first = res?.items?.firstOrNull() ?: return@withContext null
        val now = System.currentTimeMillis()
        chatDao.upsertStickers(
            listOf(
                CachedStickerEntity(
                    stickerId = first.id,
                    mediaType = first.mediaType.wire,
                    title = first.title,
                    previewUrl = first.previewUrl,
                    downloadUrl = first.downloadUrl,
                    ext = first.ext,
                    width = first.width,
                    height = first.height,
                    localCachePath = "",
                    isGreeting = true,
                    updatedAtMs = now
                )
            )
        )
        prefetchSilently(listOf(first))
        first
    }

    fun prefetchSilently(items: List<KlipdropMediaItem>) {
        bgScope.launch {
            for (item in items) {
                runCatching {
                    val target = cacheFileFor(item)
                    if (!target.exists() || target.length() == 0L) {
                        val url = item.animatableUrl
                        if (url.startsWith("https://")) {
                            val bytes = client.downloadBytes(url)
                            val tmp = File(cacheDir, "${target.name}.tmp")
                            tmp.writeBytes(bytes)
                            if (!tmp.renameTo(target)) {
                                tmp.copyTo(target, overwrite = true)
                                tmp.delete()
                            }
                        }
                    }
                }
            }
        }
    }

    private fun cacheFileFor(item: KlipdropMediaItem): File {
        val safeId = item.id.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(64).ifBlank { "media" }
        val ext = item.ext.filter { it.isLetterOrDigit() }.ifBlank {
            if (item.mediaType == KlipdropMediaType.CLIPS) "mp4" else "gif"
        }
        return File(cacheDir, "${item.mediaType.wire}_${safeId}.$ext")
    }

    private fun CachedStickerEntity.toDomain(): KlipdropMediaItem = KlipdropMediaItem(
        id = stickerId,
        title = title,
        mediaType = KlipdropMediaType.fromWire(mediaType),
        previewUrl = previewUrl,
        downloadUrl = downloadUrl,
        ext = ext,
        width = width,
        height = height,
        localCachePath = localCachePath
    )
}
