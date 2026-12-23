package com.neosparkx.socialblock.ui.components

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.annotation.RawRes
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.neosparkx.socialblock.i18n.AppI18n
import com.neosparkx.socialblock.ui.glass.LiquidButton
import com.neosparkx.socialblock.ui.glass.LiquidButtonStyle
import com.neosparkx.socialblock.ui.glass.LiquidGlassSubCard
import com.neosparkx.socialblock.ui.theme.SocialBlockColors
import kotlinx.coroutines.delay

/**
 * Lifecycle-aware TextureView + MediaPlayer wrapper for raw bundled MP4 clips.
 * Uses FIT_CENTER matrix scaling so portrait screen-recording text is never stretched or cropped,
 * and TextureView so rounded corners clip cleanly inside ModalBottomSheet and Compose cards.
 */
@Composable
fun GuidedVideoTexturePlayer(
    @RawRes rawResId: Int,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    isLooping: Boolean = true,
    seekRequestMs: Long? = null,
    onSeekConsumed: () -> Unit = {},
    onProgress: (positionMs: Long, durationMs: Long) -> Unit = { _, _ -> },
    onCompleted: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentIsPlaying by rememberUpdatedState(isPlaying)
    val currentIsLooping by rememberUpdatedState(isLooping)
    val currentOnProgress by rememberUpdatedState(onProgress)
    val currentOnCompleted by rememberUpdatedState(onCompleted)

    key(rawResId) {
        var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
        var isPrepared by remember { mutableStateOf(false) }
        var durationMs by remember { mutableLongStateOf(0L) }
        var isResumed by remember {
            mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        }

        val effectivePlaying = isPlaying && isResumed

        fun applyFitCenterMatrix(view: TextureView, videoWidth: Int, videoHeight: Int) {
            val viewWidth = view.width
            val viewHeight = view.height
            if (viewWidth <= 0 || viewHeight <= 0 || videoWidth <= 0 || videoHeight <= 0) return

            val viewRatio = viewWidth.toFloat() / viewHeight.toFloat()
            val videoRatio = videoWidth.toFloat() / videoHeight.toFloat()

            val scaleX: Float
            val scaleY: Float
            if (videoRatio > viewRatio) {
                scaleX = 1f
                scaleY = viewRatio / videoRatio
            } else {
                scaleX = videoRatio / viewRatio
                scaleY = 1f
            }

            val matrix = Matrix()
            matrix.setScale(scaleX, scaleY, viewWidth / 2f, viewHeight / 2f)
            view.setTransform(matrix)
        }

        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> isResumed = true
                    Lifecycle.Event.ON_PAUSE -> isResumed = false
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }

        LaunchedEffect(effectivePlaying, isPrepared, mediaPlayerRef) {
            val mp = mediaPlayerRef ?: return@LaunchedEffect
            if (!isPrepared) return@LaunchedEffect
            runCatching {
                if (effectivePlaying) {
                    if (!mp.isPlaying) mp.start()
                } else {
                    if (mp.isPlaying) mp.pause()
                }
            }
        }

        LaunchedEffect(seekRequestMs, isPrepared, mediaPlayerRef) {
            val target = seekRequestMs ?: return@LaunchedEffect
            val mp = mediaPlayerRef ?: return@LaunchedEffect
            if (!isPrepared) return@LaunchedEffect
            runCatching {
                val safeTarget = target.coerceIn(0L, durationMs.coerceAtLeast(0L)).toInt()
                mp.seekTo(safeTarget)
                currentOnProgress(safeTarget.toLong(), durationMs)
            }
            onSeekConsumed()
        }

        LaunchedEffect(effectivePlaying, isPrepared, mediaPlayerRef) {
            while (effectivePlaying && isPrepared) {
                val mp = mediaPlayerRef ?: break
                runCatching {
                    val pos = mp.currentPosition.toLong().coerceAtLeast(0L)
                    val dur = durationMs.coerceAtLeast(mp.duration.toLong().coerceAtLeast(0L))
                    currentOnProgress(pos, dur)
                }
                delay(150L)
            }
        }

        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    var videoW = 0
                    var videoH = 0
                    var activeSurface: Surface? = null
                    var activePlayer: MediaPlayer? = null

                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(
                            surfaceTexture: SurfaceTexture,
                            width: Int,
                            height: Int
                        ) {
                            val surface = Surface(surfaceTexture)
                            activeSurface = surface
                            val mp = MediaPlayer()
                            activePlayer = mp
                            mediaPlayerRef = mp
                            isPrepared = false

                            runCatching {
                                val afd = context.resources.openRawResourceFd(rawResId)
                                afd.use {
                                    mp.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                                }
                                mp.setSurface(surface)
                                mp.isLooping = currentIsLooping
                                mp.setVolume(0f, 0f)
                                mp.setOnVideoSizeChangedListener { _, w, h ->
                                    videoW = w
                                    videoH = h
                                    post { applyFitCenterMatrix(this@apply, w, h) }
                                }
                                mp.setOnPreparedListener { player ->
                                    isPrepared = true
                                    val dur = player.duration.toLong().coerceAtLeast(0L)
                                    durationMs = dur
                                    currentOnProgress(0L, dur)
                                    if (videoW > 0 && videoH > 0) {
                                        post { applyFitCenterMatrix(this@apply, videoW, videoH) }
                                    }
                                    runCatching {
                                        if (currentIsPlaying && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                                            player.start()
                                        } else {
                                            player.seekTo(1)
                                        }
                                    }
                                }
                                mp.setOnCompletionListener {
                                    currentOnCompleted()
                                }
                                mp.setOnErrorListener { _, _, _ ->
                                    true
                                }
                                mp.prepareAsync()
                            }.onFailure {
                                runCatching { mp.release() }
                                runCatching { surface.release() }
                                activePlayer = null
                                activeSurface = null
                                mediaPlayerRef = null
                            }
                        }

                        override fun onSurfaceTextureSizeChanged(
                            surface: SurfaceTexture,
                            width: Int,
                            height: Int
                        ) {
                            if (videoW > 0 && videoH > 0) {
                                applyFitCenterMatrix(this@apply, videoW, videoH)
                            }
                        }

                        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                            isPrepared = false
                            val mp = activePlayer
                            activePlayer = null
                            mediaPlayerRef = null
                            runCatching { mp?.stop() }
                            runCatching { mp?.reset() }
                            runCatching { mp?.release() }
                            val s = activeSurface
                            activeSurface = null
                            runCatching { s?.release() }
                            return true
                        }

                        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                    }
                }
            }
        )
    }
}

/**
 * Compact auto-playing looping preview card embedded inside PermissionGuideSheet.
 * Tap video to pause/resume; tap the Fullscreen pill to expand to GuidedVideoFullscreenDialog.
 */
@Composable
fun GuidedVideoInlinePreview(
    @RawRes rawResId: Int,
    title: String,
    isPausedExternally: Boolean = false,
    onExpandFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    var userPaused by remember(rawResId) { mutableStateOf(false) }
    var positionMs by remember(rawResId) { mutableLongStateOf(0L) }
    var durationMs by remember(rawResId) { mutableLongStateOf(0L) }

    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    LiquidGlassSubCard(
        cornerRadius = 18.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(SocialBlockColors.Accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = SocialBlockColors.Accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = AppI18n.tr("Visual Walkthrough"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                        .clickable(onClick = onExpandFullscreen)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fullscreen,
                        contentDescription = AppI18n.tr("Fullscreen"),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = AppI18n.tr("Fullscreen"),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0A0A0E))
                    .clickable { userPaused = !userPaused }
            ) {
                GuidedVideoTexturePlayer(
                    rawResId = rawResId,
                    isPlaying = !userPaused && !isPausedExternally,
                    isLooping = true,
                    onProgress = { pos, dur ->
                        positionMs = pos
                        durationMs = dur
                    },
                    modifier = Modifier.fillMaxSize()
                )

                if (userPaused) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.58f))
                            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = AppI18n.tr("Play"),
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                // Bottom accent progress bar
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.16f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(3.dp)
                            .background(SocialBlockColors.Accent)
                    )
                }
            }
        }
    }
}

/**
 * Full-screen dark Liquid Glass guided setup video modal with tappable chips for all 7
 * permission clips, interactive scrubber, Previous/Play-Pause/Next controls, and quick Settings CTA.
 */
@Composable
fun GuidedVideoFullscreenDialog(
    initialItem: ShieldPermissionItem,
    onDismiss: () -> Unit,
    onOpenSettingsForItem: ((ShieldPermissionItem) -> Unit)? = null
) {
    val items = ShieldPermissionItem.videoGuideItems
    if (items.isEmpty()) {
        onDismiss()
        return
    }

    var currentIndex by remember(initialItem) {
        mutableIntStateOf(items.indexOf(initialItem).coerceAtLeast(0))
    }
    val activeItem = items[currentIndex]
    val activeVideoResId = activeItem.guideVideoResId ?: return

    var isPlaying by remember(currentIndex) { mutableStateOf(true) }
    var positionMs by remember(currentIndex) { mutableLongStateOf(0L) }
    var durationMs by remember(currentIndex) { mutableLongStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableStateOf(0f) }
    var seekRequestMs by remember { mutableStateOf<Long?>(null) }

    val chipListState = rememberLazyListState()
    LaunchedEffect(currentIndex) {
        chipListState.animateScrollToItem(currentIndex)
    }

    val displayedFraction = if (isScrubbing) {
        scrubFraction
    } else if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF0A0A0E)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(vertical = 10.dp)
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = AppI18n.tr("Guided Setup Video"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${currentIndex + 1} / ${items.size} • ${AppI18n.tr(activeItem.title)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = AppI18n.tr("Close"),
                            tint = Color.White
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // 7-Chapter Horizontal Chip Row
                LazyRow(
                    state = chipListState,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(items) { index, item ->
                        val selected = index == currentIndex
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (selected) SocialBlockColors.Accent
                                    else Color.White.copy(alpha = 0.10f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) SocialBlockColors.Accent else Color.White.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(999.dp)
                                )
                                .clickable {
                                    currentIndex = index
                                    isPlaying = true
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = "${index + 1}. ${AppI18n.tr(item.title)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.85f),
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Main Portrait Video Stage
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black)
                        .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(20.dp))
                        .clickable { isPlaying = !isPlaying }
                ) {
                    GuidedVideoTexturePlayer(
                        rawResId = activeVideoResId,
                        isPlaying = isPlaying && !isScrubbing,
                        isLooping = true,
                        seekRequestMs = seekRequestMs,
                        onSeekConsumed = { seekRequestMs = null },
                        onProgress = { pos, dur ->
                            if (!isScrubbing) {
                                positionMs = pos
                                durationMs = dur
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (!isPlaying) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.62f))
                                .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = AppI18n.tr("Play"),
                                tint = Color.White,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Bottom Scrubbing + Transport Controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val shownMs = if (isScrubbing && durationMs > 0L) {
                            (scrubFraction * durationMs).toLong()
                        } else {
                            positionMs
                        }
                        Text(
                            text = formatVideoTime(shownMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.width(38.dp)
                        )
                        Slider(
                            value = displayedFraction,
                            onValueChange = { fraction ->
                                isScrubbing = true
                                scrubFraction = fraction
                            },
                            onValueChangeFinished = {
                                if (durationMs > 0L) {
                                    seekRequestMs = (scrubFraction * durationMs).toLong()
                                }
                                isScrubbing = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = SocialBlockColors.Accent,
                                activeTrackColor = SocialBlockColors.Accent,
                                inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = formatVideoTime(durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.width(38.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val hasPrev = currentIndex > 0
                        val hasNext = currentIndex < items.lastIndex

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = if (hasPrev) 0.12f else 0.05f))
                                .clickable(enabled = hasPrev) {
                                    currentIndex--
                                    isPlaying = true
                                },
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = if (hasPrev) 1f else 0.35f),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = AppI18n.tr("Previous"),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White.copy(alpha = if (hasPrev) 1f else 0.35f),
                                maxLines = 1
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.18f))
                                .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(14.dp))
                                .clickable { isPlaying = !isPlaying },
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (isPlaying) AppI18n.tr("Pause") else AppI18n.tr("Play"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = if (hasNext) 0.12f else 0.05f))
                                .clickable(enabled = hasNext) {
                                    currentIndex++
                                    isPlaying = true
                                },
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = AppI18n.tr("Next"),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White.copy(alpha = if (hasNext) 1f else 0.35f),
                                maxLines = 1
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = if (hasNext) 1f else 0.35f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (onOpenSettingsForItem != null) {
                        LiquidButton(
                            onClick = {
                                onDismiss()
                                onOpenSettingsForItem(activeItem)
                            },
                            style = LiquidButtonStyle.Accent,
                            height = 48.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = AppI18n.tr(activeItem.primaryActionLabel),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Prominent Liquid Glass CTA banner used in Onboarding Step 5 and Profile -> Shield Permissions & Health.
 */
@Composable
fun GuidedVideoCtaBanner(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    LiquidGlassSubCard(
        cornerRadius = 18.dp,
        selected = true,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(SocialBlockColors.Accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = AppI18n.tr("Watch Guided Setup Video"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = AppI18n.tr("Step-by-step video walkthrough for all 7 permissions"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = SocialBlockColors.Accent,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

private fun formatVideoTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}
