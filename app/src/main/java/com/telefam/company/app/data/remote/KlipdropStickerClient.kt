package com.telefam.company.app.data.remote

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

enum class KlipdropMediaType(val wire: String) {
    STICKERS("stickers"),
    GIFS("gifs"),
    CLIPS("clips");

    companion object {
        fun fromWire(raw: String): KlipdropMediaType = when (raw.lowercase()) {
            "gifs" -> GIFS
            "clips" -> CLIPS
            else -> STICKERS
        }
    }
}

data class KlipdropMediaItem(
    val id: String,
    val title: String,
    val mediaType: KlipdropMediaType,
    val previewUrl: String,
    val downloadUrl: String,
    val ext: String,
    val width: Int,
    val height: Int,
    val localCachePath: String = ""
) {
    val displayUrl: String
        get() = localCachePath.takeIf { it.isNotBlank() } ?: previewUrl.ifBlank { downloadUrl }

    val animatableUrl: String
        get() = localCachePath.takeIf { it.isNotBlank() } ?: downloadUrl.ifBlank { previewUrl }
}

data class KlipdropSearchPage(
    val items: List<KlipdropMediaItem>,
    val hasNext: Boolean,
    val page: Int
)

/**
 * Client for the public Klipdrop Stickers / GIFs / Clips catalog
 * (https://open-mood-sticker-atlas.lovable.app/).
 */
class KlipdropStickerClient(
    private val httpClient: OkHttpClient
) {
    companion object {
        private const val BASE_URL = "https://open-mood-sticker-atlas.lovable.app"
    }

    @Throws(IOException::class)
    fun searchMedia(
        mediaType: KlipdropMediaType,
        query: String,
        page: Int = 1,
        perPage: Int = 30
    ): KlipdropSearchPage {
        val url = "$BASE_URL/api/public/search".toHttpUrl().newBuilder()
            .addQueryParameter("type", mediaType.wire)
            .addQueryParameter("q", query.trim())
            .addQueryParameter("page", page.coerceAtLeast(1).toString())
            .addQueryParameter("per_page", perPage.coerceIn(1, 50).toString())
            .build()

        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .get()
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("HTTP ${resp.code}")
            }
            val body = resp.body?.string().orEmpty()
            return parseSearchResponse(body, mediaType, page)
        }
    }

    @Throws(IOException::class)
    fun fetchCategories(mediaType: KlipdropMediaType): List<String> {
        val url = "$BASE_URL/api/public/categories".toHttpUrl().newBuilder()
            .addQueryParameter("type", mediaType.wire)
            .build()

        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .get()
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("HTTP ${resp.code}")
            }
            val body = resp.body?.string().orEmpty()
            return parseCategoriesResponse(body)
        }
    }

    @Throws(IOException::class)
    fun downloadBytes(rawMediaUrl: String): ByteArray {
        val trimmed = rawMediaUrl.trim()
        if (!trimmed.startsWith("https://")) {
            throw IOException("Insecure media URL")
        }
        val req = Request.Builder().url(trimmed).get().build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("HTTP ${resp.code}")
            }
            val bytes = resp.body?.bytes() ?: throw IOException("Empty media body")
            if (bytes.size > 10 * 1024 * 1024) {
                throw IOException("Media exceeds size limit")
            }
            return bytes
        }
    }

    internal fun parseSearchResponse(
        jsonBody: String,
        mediaType: KlipdropMediaType,
        fallbackPage: Int
    ): KlipdropSearchPage {
        val root = JSONObject(jsonBody)
        val arr = root.optJSONArray("items")
        val items = ArrayList<KlipdropMediaItem>(arr?.length() ?: 0)
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val preview = obj.optString("preview").trim()
                val download = obj.optString("download").trim()
                if (id.isEmpty() || (preview.isEmpty() && download.isEmpty())) continue
                items.add(
                    KlipdropMediaItem(
                        id = id,
                        title = obj.optString("title").trim(),
                        mediaType = mediaType,
                        previewUrl = preview,
                        downloadUrl = download,
                        ext = obj.optString("ext").trim().lowercase(),
                        width = obj.optInt("width", 256).coerceAtLeast(1),
                        height = obj.optInt("height", 256).coerceAtLeast(1)
                    )
                )
            }
        }
        return KlipdropSearchPage(
            items = items,
            hasNext = root.optBoolean("has_next", false),
            page = root.optInt("page", fallbackPage)
        )
    }

    internal fun parseCategoriesResponse(jsonBody: String): List<String> {
        val root = JSONObject(jsonBody)
        val arr = root.optJSONArray("categories") ?: root.optJSONArray("items") ?: return emptyList()
        val list = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val s = arr.optString(i).trim()
            if (s.isNotEmpty()) list.add(s)
        }
        return list
    }
}
