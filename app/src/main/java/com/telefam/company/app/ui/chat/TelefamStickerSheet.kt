package com.telefam.company.app.ui.chat

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import coil.size.Size
import com.telefam.company.app.R
import com.telefam.company.app.data.remote.KlipdropMediaItem
import com.telefam.company.app.data.remote.KlipdropMediaType
import com.telefam.company.app.ui.theme.LocalTelefamColors
import com.telefam.company.app.ui.theme.TelefamColors
import java.io.File

@Composable
fun rememberTelefamAnimatedImageLoader(): ImageLoader {
    val context = LocalContext.current.applicationContext
    return remember(context) { createTelefamAnimatedImageLoader(context) }
}

private fun createTelefamAnimatedImageLoader(context: Context): ImageLoader {
    return ImageLoader.Builder(context)
        .components {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                add(ImageDecoderDecoder.Factory())
            } else {
                add(GifDecoder.Factory())
            }
        }
        .crossfade(true)
        .build()
}

@Composable
fun KlipdropAnimatedMediaView(
    source: String,
    fallbackPreviewUrl: String,
    ext: String,
    isClipVideo: Boolean,
    contentDescription: String,
    imageLoader: ImageLoader,
    modifier: Modifier = Modifier
) {
    val isMp4 = isClipVideo || ext.equals("mp4", ignoreCase = true) || source.endsWith(".mp4", ignoreCase = true)
    val modelData: Any = remember(source) {
        if (source.startsWith("/") && File(source).exists()) File(source) else source
    }
    val previewData: Any = remember(fallbackPreviewUrl, source) {
        val raw = fallbackPreviewUrl.ifBlank { source }
        if (raw.startsWith("/") && File(raw).exists()) File(raw) else raw
    }

    Box(
        modifier = modifier.background(Color.Transparent),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(if (isMp4) previewData else modelData)
                .size(Size.ORIGINAL)
                .crossfade(true)
                .build(),
            imageLoader = imageLoader,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )

        if (isMp4 && source.isNotBlank()) {
            ClipAutoplayVideoOverlay(
                source = source,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun ClipAutoplayVideoOverlay(
    source: String,
    modifier: Modifier = Modifier
) {
    var ready by remember(source) { mutableStateOf(false) }
    var playerRef by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(source) {
        onDispose {
            playerRef?.let { mp ->
                runCatching { if (mp.isPlaying) mp.stop() }
                runCatching { mp.release() }
            }
            playerRef = null
        }
    }

    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = false
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                        runCatching {
                            val surface = Surface(st)
                            val mp = MediaPlayer().apply {
                                setDataSource(source)
                                setSurface(surface)
                                isLooping = true
                                setVolume(0f, 0f)
                                setOnPreparedListener {
                                    ready = true
                                    start()
                                }
                                setOnErrorListener { _, _, _ ->
                                    ready = false
                                    true
                                }
                                prepareAsync()
                            }
                            playerRef = mp
                        }
                    }

                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) = Unit
                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                        playerRef?.let { mp ->
                            runCatching { if (mp.isPlaying) mp.stop() }
                            runCatching { mp.release() }
                        }
                        playerRef = null
                        return true
                    }

                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                }
            }
        },
        modifier = modifier
    )
    if (!ready) {
        // Underlying AsyncImage preview stays visible until prepared
        Spacer(modifier = Modifier.size(1.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelefamStickerSheet(
    activeTab: KlipdropMediaType,
    searchQuery: String,
    items: List<KlipdropMediaItem>,
    isLoading: Boolean,
    hasNext: Boolean,
    errorMessage: String?,
    previewItem: KlipdropMediaItem?,
    imageLoader: ImageLoader,
    onSelectTab: (KlipdropMediaType) -> Unit,
    onSearchChanged: (String) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onItemClick: (KlipdropMediaItem) -> Unit,
    onDismissPreview: () -> Unit,
    onConfirmSendPreview: () -> Unit,
    onDismiss: () -> Unit
) {
    val tc = LocalTelefamColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tc.cardSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(440.dp)
                .padding(horizontal = 14.dp)
                .testTag("sticker_sheet")
        ) {
            // Search Capsule
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(tc.inputSurface)
                    .border(1.dp, tc.border, RoundedCornerShape(22.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = tc.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = stringResource(R.string.chat_stickers_search_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = tc.textHint
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchChanged,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = tc.textPrimary),
                        cursorBrush = SolidColor(TelefamColors.CrimsonRed),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sticker_search_input")
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchChanged("") },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_close_viewer),
                            tint = tc.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Subtitle Tabs: Stickers | GIFs | Clips (strictly no emoji tab)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(tc.inputSurface)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    KlipdropMediaType.STICKERS to R.string.chat_stickers_tab,
                    KlipdropMediaType.GIFS to R.string.chat_gifs_tab,
                    KlipdropMediaType.CLIPS to R.string.chat_clips_tab
                ).forEach { (tab, labelRes) ->
                    val selected = activeTab == tab
                    Surface(
                        onClick = { onSelectTab(tab) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) TelefamColors.CrimsonRed else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .testTag("sticker_tab_${tab.wire}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (selected) TelefamColors.PureWhite else tc.textSecondary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    isLoading && items.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = TelefamColors.CrimsonRed)
                        }
                    }
                    errorMessage != null && items.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = stringResource(R.string.chat_stickers_error),
                                style = MaterialTheme.typography.bodyMedium,
                                color = tc.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = onRetry,
                                shape = RoundedCornerShape(20.dp),
                                border = BorderStroke(1.dp, tc.border),
                                modifier = Modifier.testTag("sticker_retry_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = null,
                                    tint = TelefamColors.CrimsonRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.chat_stickers_retry), color = tc.textPrimary)
                            }
                        }
                    }
                    items.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(R.string.chat_stickers_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = tc.textSecondary
                            )
                        }
                    }
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            contentPadding = PaddingValues(bottom = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(items, key = { _, it -> it.id }) { index, item ->
                                if (hasNext && index >= items.size - 6) {
                                    LaunchedEffect(items.size) { onLoadMore() }
                                }
                                Box(
                                    modifier = Modifier
                                        .height(96.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.Transparent)
                                        .clickable(role = Role.Button) { onItemClick(item) }
                                        .padding(4.dp)
                                        .testTag("sticker_item_${item.id}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    KlipdropAnimatedMediaView(
                                        source = item.animatableUrl,
                                        fallbackPreviewUrl = item.previewUrl,
                                        ext = item.ext,
                                        isClipVideo = item.mediaType == KlipdropMediaType.CLIPS,
                                        contentDescription = item.title.ifBlank { item.mediaType.wire },
                                        imageLoader = imageLoader,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (previewItem != null) {
        Dialog(onDismissRequest = onDismissPreview) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = tc.cardSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .testTag("sticker_preview_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(190.dp)
                            .background(Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        KlipdropAnimatedMediaView(
                            source = previewItem.animatableUrl,
                            fallbackPreviewUrl = previewItem.previewUrl,
                            ext = previewItem.ext,
                            isClipVideo = previewItem.mediaType == KlipdropMediaType.CLIPS,
                            contentDescription = previewItem.title.ifBlank { previewItem.mediaType.wire },
                            imageLoader = imageLoader,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (previewItem.title.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = previewItem.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = tc.textPrimary,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TextButton(
                            onClick = onDismissPreview,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Text(stringResource(R.string.chat_cancel), color = tc.textSecondary)
                        }
                        Button(
                            onClick = onConfirmSendPreview,
                            shape = RoundedCornerShape(22.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TelefamColors.CrimsonRed,
                                contentColor = TelefamColors.PureWhite
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("sticker_preview_send_button")
                        ) {
                            LucidePaperPlaneSendIcon(tint = TelefamColors.PureWhite, size = 16.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.chat_send), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
