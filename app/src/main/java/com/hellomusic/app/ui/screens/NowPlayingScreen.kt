package com.hellomusic.app.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.MarqueeAnimationMode
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hellomusic.app.audio.OutputMonitorUiState
import com.hellomusic.app.data.model.Song
import com.hellomusic.app.playback.PlaybackUiState
import com.hellomusic.app.playback.RepeatModeUi
import com.hellomusic.app.ui.components.AlbumArtwork
import com.hellomusic.app.ui.components.formatDuration
import com.hellomusic.app.ui.theme.DynamicArtworkColors
import com.hellomusic.app.ui.theme.EditorialColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    playbackState: PlaybackUiState,
    dynamicColors: DynamicArtworkColors,
    isFavorite: Boolean,
    showAudioQuality: Boolean,
    showOutputMonitor: Boolean,
    outputMonitor: OutputMonitorUiState,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: (Song) -> Unit,
    onToggleShowAudioQuality: () -> Unit,
    onToggleShowOutputMonitor: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenAddToPlaylist: (Song) -> Unit,
    onOpenTagEditor: (Song) -> Unit,
    onShareSong: (Song) -> Unit
) {
    val song = playbackState.currentSong ?: return

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableFloatStateOf(0f) }
    var overflowExpanded by remember { mutableStateOf(false) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val sliderValue = if (isScrubbing) {
        scrubPosition
    } else {
        (playbackState.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    }

    val thumbSize by animateDpAsState(
        targetValue = if (isScrubbing) 16.dp else 12.dp,
        label = "scrubberThumbSize"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, dragOffsetY.roundToInt()) }
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFAFAFC),
                        EditorialColors.Paper
                    )
                )
            )
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragOffsetY > 180f) {
                            onCollapse()
                        }
                        dragOffsetY = 0f
                    },
                    onDragCancel = {
                        dragOffsetY = 0f
                    },
                    onVerticalDrag = { _, dragAmount ->
                        val next = (dragOffsetY + dragAmount).coerceAtLeast(0f)
                        dragOffsetY = next
                    }
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Subtle iOS-style swipe-down grabber handle (no top-left close button)
            Box(
                modifier = Modifier
                    .padding(top = 4.dp, bottom = 8.dp)
                    .width(40.dp)
                    .height(4.5.dp)
                    .background(Color(0xFFD1D1D6), RoundedCornerShape(3.dp))
            )

            // Huge crisp square album artwork with delicate ambient light halo
            BoxWithConstraints(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val artBoxSize = minOf(maxWidth, maxHeight).coerceAtLeast(190.dp)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(artBoxSize)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        dynamicColors.haloColor.copy(alpha = 0.65f),
                                        dynamicColors.haloColor.copy(alpha = 0.18f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        modifier = Modifier
                            .size(artBoxSize * 0.96f)
                            .shadow(
                                elevation = 22.dp,
                                shape = RoundedCornerShape(16.dp),
                                ambientColor = dynamicColors.haloColor,
                                spotColor = Color.Black.copy(alpha = 0.18f)
                            )
                    ) {
                        AlbumArtwork(
                            model = song.effectiveArtModel,
                            contentDescription = song.title,
                            refreshKey = song.customArtUpdatedAt,
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 16.dp,
                            iconSize = 68.dp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Apple Music signature left-aligned Title & Red Artist + inline Heart & More buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    MarqueeStartText(
                        text = song.title,
                        resetKey = song.id,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                            lineHeight = 28.sp,
                            letterSpacing = (-0.4).sp
                        ),
                        color = EditorialColors.Charcoal
                    )
                    Spacer(Modifier.height(2.dp))
                    MarqueeStartText(
                        text = song.artist,
                        resetKey = song.id,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Medium,
                            fontSize = 16.sp,
                            lineHeight = 21.sp
                        ),
                        color = EditorialColors.Terracotta
                    )
                }

                Spacer(Modifier.width(10.dp))

                // Circular Favorite button
                Surface(
                    onClick = { onToggleFavorite(song) },
                    shape = CircleShape,
                    color = EditorialColors.Stone,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "ถูกใจ",
                            tint = if (isFavorite) EditorialColors.Terracotta else EditorialColors.Charcoal,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                // Circular More (...) button
                Box {
                    Surface(
                        onClick = { overflowExpanded = true },
                        shape = CircleShape,
                        color = EditorialColors.Stone,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.MoreHoriz,
                                contentDescription = "ตัวเลือก",
                                tint = EditorialColors.Charcoal,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = overflowExpanded,
                        onDismissRequest = { overflowExpanded = false },
                        containerColor = EditorialColors.CardWhite
                    ) {
                        DropdownMenuItem(
                            text = { Text("แชร์ลง Instagram Story") },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Share,
                                    null,
                                    tint = EditorialColors.Terracotta
                                )
                            },
                            onClick = {
                                overflowExpanded = false
                                onShareSong(song)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("แก้ไขแท็ก / ปก / ชื่อไฟล์") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                            onClick = {
                                overflowExpanded = false
                                onOpenTagEditor(song)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("เพิ่มลงเพลย์ลิสต์") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                            onClick = {
                                overflowExpanded = false
                                onOpenAddToPlaylist(song)
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (showAudioQuality) "ซ่อนข้อมูลคุณภาพเสียง" else "แสดงคุณภาพเสียง (Bitrate / Hi-Res)"
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.GraphicEq,
                                    null,
                                    tint = if (showAudioQuality) EditorialColors.Terracotta else EditorialColors.Charcoal
                                )
                            },
                            onClick = {
                                overflowExpanded = false
                                onToggleShowAudioQuality()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (showOutputMonitor) "ซ่อน Bitrate ขาออกหูฟัง" else "แสดง Bitrate ขาออกหูฟัง (Real-time)"
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Headphones,
                                    null,
                                    tint = if (showOutputMonitor) EditorialColors.Terracotta else EditorialColors.Charcoal
                                )
                            },
                            onClick = {
                                overflowExpanded = false
                                onToggleShowOutputMonitor()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (playbackState.shuffleEnabled) "ปิดสุ่มเพลง" else "เปิดสุ่มเพลง"
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Shuffle,
                                    null,
                                    tint = if (playbackState.shuffleEnabled) EditorialColors.Terracotta else EditorialColors.Charcoal
                                )
                            },
                            onClick = {
                                overflowExpanded = false
                                onToggleShuffle()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    when (playbackState.repeatMode) {
                                        RepeatModeUi.OFF -> "เล่นซ้ำ: ปิด"
                                        RepeatModeUi.ALL -> "เล่นซ้ำ: ทั้งหมด"
                                        RepeatModeUi.ONE -> "เล่นซ้ำ: เพลงนี้"
                                    }
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    if (playbackState.repeatMode == RepeatModeUi.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                    null,
                                    tint = if (playbackState.repeatMode != RepeatModeUi.OFF) EditorialColors.Terracotta else EditorialColors.Charcoal
                                )
                            },
                            onClick = {
                                overflowExpanded = false
                                onCycleRepeat()
                            }
                        )
                    }
                }
            }

            // Left-aligned Lossless quality & real-time output badges (uncluttered Apple Music pills)
            if (showAudioQuality || (showOutputMonitor && outputMonitor.compactOutputLabel.isNotBlank())) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    if (showAudioQuality) {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = EditorialColors.Stone
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = if (song.isHiRes) EditorialColors.Terracotta else EditorialColors.MutedGray,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = buildString {
                                        if (song.isHiRes) append("Hi-Res · ")
                                        append(song.detailedQualityLabel)
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = if (song.isHiRes) EditorialColors.Terracotta else EditorialColors.MutedGray,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (showOutputMonitor && outputMonitor.compactOutputLabel.isNotBlank()) {
                        Surface(
                            onClick = onOpenAudioOutput,
                            shape = RoundedCornerShape(7.dp),
                            color = if (outputMonitor.isDirectLossless || playbackState.isPlaying) {
                                EditorialColors.TerracottaSoft.copy(alpha = 0.85f)
                            } else {
                                EditorialColors.Stone
                            },
                            border = BorderStroke(
                                0.5.dp,
                                if (outputMonitor.isDirectLossless) {
                                    EditorialColors.Terracotta.copy(alpha = 0.35f)
                                } else {
                                    EditorialColors.Hairline
                                }
                            )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(5.5.dp)
                                        .background(
                                            color = if (playbackState.isPlaying) {
                                                EditorialColors.Terracotta
                                            } else {
                                                EditorialColors.SoftGray
                                            },
                                            shape = CircleShape
                                        )
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Headphones,
                                    contentDescription = null,
                                    tint = if (playbackState.isPlaying) {
                                        EditorialColors.Terracotta
                                    } else {
                                        EditorialColors.MutedGray
                                    },
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = outputMonitor.compactOutputLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = EditorialColors.Charcoal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Sleek Apple Music Scrubber (thin horizontal bar + crisp dot thumb)
            Slider(
                value = sliderValue,
                onValueChange = { value ->
                    isScrubbing = true
                    scrubPosition = value
                },
                onValueChangeFinished = {
                    onSeekTo((scrubPosition * duration).toLong())
                    isScrubbing = false
                },
                thumb = {
                    Box(
                        modifier = Modifier
                            .size(thumbSize)
                            .shadow(2.dp, CircleShape)
                            .background(EditorialColors.Charcoal, CircleShape)
                    )
                },
                track = { sliderState ->
                    val fraction = ((sliderState.value - sliderState.valueRange.start) /
                        (sliderState.valueRange.endInclusive - sliderState.valueRange.start))
                        .coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(EditorialColors.Hairline)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .fillMaxHeight()
                                .background(EditorialColors.Charcoal, RoundedCornerShape(3.dp))
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val shownPos = if (isScrubbing) (scrubPosition * duration).toLong() else playbackState.positionMs
                val remaining = (playbackState.durationMs - shownPos).coerceAtLeast(0L)
                Text(
                    text = formatDuration(shownPos),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = EditorialColors.SoftGray
                )
                Text(
                    text = "-${formatDuration(remaining)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = EditorialColors.SoftGray
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Apple Music Transport Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                // Shuffle with Apple Red active indicator dot
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onToggleShuffle)
                        .padding(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "สุ่มเพลง",
                        tint = if (playbackState.shuffleEnabled) EditorialColors.Terracotta else EditorialColors.SoftGray,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .background(
                                if (playbackState.shuffleEnabled) EditorialColors.Terracotta else Color.Transparent,
                                CircleShape
                            )
                    )
                }

                IconButton(
                    onClick = onSkipPrevious,
                    modifier = Modifier.size(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FastRewind,
                        contentDescription = "ก่อนหน้า",
                        tint = EditorialColors.Charcoal,
                        modifier = Modifier.size(40.dp)
                    )
                }

                // Concept B signature soft light-gray circular Play/Pause button
                Surface(
                    onClick = onTogglePlayPause,
                    shape = CircleShape,
                    color = EditorialColors.Stone,
                    modifier = Modifier.size(74.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playbackState.isPlaying) "หยุดชั่วคราว" else "เล่น",
                            tint = EditorialColors.Charcoal,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onSkipNext,
                    modifier = Modifier.size(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FastForward,
                        contentDescription = "ถัดไป",
                        tint = EditorialColors.Charcoal,
                        modifier = Modifier.size(40.dp)
                    )
                }

                // Repeat with Apple Red active indicator dot
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onCycleRepeat)
                        .padding(10.dp)
                ) {
                    Icon(
                        imageVector = if (playbackState.repeatMode == RepeatModeUi.ONE) {
                            Icons.Rounded.RepeatOne
                        } else {
                            Icons.Rounded.Repeat
                        },
                        contentDescription = "เล่นซ้ำ",
                        tint = if (playbackState.repeatMode != RepeatModeUi.OFF) {
                            EditorialColors.Terracotta
                        } else {
                            EditorialColors.SoftGray
                        },
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .background(
                                if (playbackState.repeatMode != RepeatModeUi.OFF) EditorialColors.Terracotta else Color.Transparent,
                                CircleShape
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Clean Airy Apple Music Bottom Utility Bar (4 actions, zero EQ)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                AppleUtilityAction(
                    icon = Icons.Rounded.Bedtime,
                    label = "นอน",
                    active = playbackState.sleepTimer.isActive,
                    onClick = onOpenSleepTimer
                )
                AppleUtilityAction(
                    icon = Icons.Rounded.Headphones,
                    label = "หูฟัง",
                    active = false,
                    onClick = onOpenAudioOutput
                )
                AppleUtilityAction(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    label = "คิว",
                    active = false,
                    onClick = onOpenQueue
                )
                AppleUtilityAction(
                    icon = Icons.Rounded.Edit,
                    label = "แก้ไข",
                    active = false,
                    onClick = { onOpenTagEditor(song) }
                )
            }
        }
    }
}

@Composable
private fun MarqueeStartText(
    text: String,
    resetKey: Any,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    key(resetKey, text) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    val fadePx = 14.dp.toPx().coerceAtMost(size.width / 4f)
                    if (fadePx > 0f) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Black, Color.Transparent),
                                startX = size.width - fadePx,
                                endX = size.width
                            ),
                            topLeft = Offset(size.width - fadePx, 0f),
                            size = Size(fadePx, size.height),
                            blendMode = BlendMode.DstIn
                        )
                    }
                },
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = text,
                style = style,
                color = color,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .basicMarquee(
                        iterations = Int.MAX_VALUE,
                        animationMode = MarqueeAnimationMode.Immediately,
                        repeatDelayMillis = 2200,
                        initialDelayMillis = 1600,
                        spacing = MarqueeSpacing(48.dp),
                        velocity = 36.dp
                    )
                    .padding(end = 14.dp)
            )
        }
    }
}

@Composable
private fun AppleUtilityAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val tint = if (active) EditorialColors.Terracotta else EditorialColors.MutedGray
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
