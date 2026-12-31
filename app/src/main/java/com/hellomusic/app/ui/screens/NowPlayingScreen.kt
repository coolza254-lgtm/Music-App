package com.hellomusic.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.hellomusic.app.audio.OutputMonitorUiState
import com.hellomusic.app.data.model.Song
import com.hellomusic.app.playback.PlaybackUiState
import com.hellomusic.app.playback.RepeatModeUi
import com.hellomusic.app.ui.components.AlbumArtwork
import com.hellomusic.app.ui.components.HiResBadge
import com.hellomusic.app.ui.components.formatDuration
import com.hellomusic.app.ui.theme.DynamicArtworkColors
import com.hellomusic.app.ui.theme.EditorialColors

@Composable
fun NowPlayingScreen(
    playbackState: PlaybackUiState,
    dynamicColors: DynamicArtworkColors,
    isFavorite: Boolean,
    showAudioQuality: Boolean,
    showOutputMonitor: Boolean,
    outputMonitor: OutputMonitorUiState,
    eqEnabled: Boolean,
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
    onOpenEqualizer: () -> Unit,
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, dragOffsetY.roundToInt().coerceAtLeast(0)) }
            .background(EditorialColors.Paper)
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
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Subtle pull-down indicator pill
            Box(
                modifier = Modifier
                    .padding(bottom = 8.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .background(EditorialColors.Hairline, RoundedCornerShape(2.dp))
            )

            // Minimal Editorial Top Bar (no left collapse button — swipe down to return)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Spacer(modifier = Modifier.size(48.dp))

                Text(
                    text = "NOW PLAYING",
                    style = MaterialTheme.typography.labelMedium.copy(
                        letterSpacing = 2.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = EditorialColors.Charcoal
                )

                Box {
                    IconButton(onClick = { overflowExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = "ตัวเลือก",
                            tint = EditorialColors.Charcoal
                        )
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

            Spacer(modifier = Modifier.weight(0.55f))

            // Ambient soft halo + white-framed square album artwork
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.98f)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    dynamicColors.haloColor.copy(alpha = 0.85f),
                                    dynamicColors.haloColor.copy(alpha = 0.25f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color.White,
                    border = BorderStroke(3.dp, Color.White),
                    modifier = Modifier
                        .fillMaxWidth(0.97f)
                        .aspectRatio(1f)
                        .shadow(
                            elevation = 20.dp,
                            shape = RoundedCornerShape(22.dp),
                            ambientColor = dynamicColors.haloColor,
                            spotColor = EditorialColors.Charcoal.copy(alpha = 0.16f)
                        )
                ) {
                    AlbumArtwork(
                        model = song.effectiveArtModel,
                        contentDescription = song.title,
                        refreshKey = song.customArtUpdatedAt,
                        modifier = Modifier.fillMaxSize(),
                        cornerRadius = 15.dp,
                        iconSize = 68.dp
                    )
                }
            }

            Spacer(modifier = Modifier.weight(0.45f))

            // Centered Editorial Serif Title (auto-shrinks to a single line) & Artist
            var titleSize by remember(song.id) { mutableStateOf(26f) }
            Text(
                text = song.title,
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontFamily = FontFamily.Serif,
                    fontSize = titleSize.sp,
                    lineHeight = (titleSize + 6f).sp
                ),
                color = EditorialColors.Charcoal,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { r ->
                    if (r.hasVisualOverflow && titleSize > 17f) titleSize -= 1f
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = song.artist,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Normal,
                    fontSize = 15.5.sp
                ),
                color = EditorialColors.MutedGray,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )

            if (showAudioQuality) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (song.isHiRes) {
                        HiResBadge()
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = EditorialColors.Stone
                    ) {
                        Text(
                            text = song.detailedQualityLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = EditorialColors.MutedGray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (showOutputMonitor && outputMonitor.compactOutputLabel.isNotBlank()) {
                Spacer(modifier = Modifier.height(if (showAudioQuality) 6.dp else 10.dp))
                Surface(
                    onClick = onOpenEqualizer,
                    shape = RoundedCornerShape(10.dp),
                    color = if (outputMonitor.isDirectLossless || playbackState.isPlaying) {
                        EditorialColors.TerracottaSoft.copy(alpha = 0.72f)
                    } else {
                        EditorialColors.Stone
                    },
                    border = BorderStroke(
                        0.6.dp,
                        if (outputMonitor.isDirectLossless) {
                            EditorialColors.Terracotta.copy(alpha = 0.45f)
                        } else {
                            EditorialColors.Hairline
                        }
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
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

            Spacer(modifier = Modifier.height(22.dp))

            // Delicate Thin Terracotta Scrubber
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
                colors = SliderDefaults.colors(
                    thumbColor = EditorialColors.Terracotta,
                    activeTrackColor = EditorialColors.Terracotta,
                    inactiveTrackColor = EditorialColors.Hairline
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val shownPos = if (isScrubbing) (scrubPosition * duration).toLong() else playbackState.positionMs
                Text(
                    text = formatDuration(shownPos),
                    style = MaterialTheme.typography.labelMedium,
                    color = EditorialColors.SoftGray
                )
                Text(
                    text = formatDuration(playbackState.durationMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = EditorialColors.SoftGray
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Crisp Charcoal Transport Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(onClick = onToggleShuffle) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "สุ่มเพลง",
                        tint = if (playbackState.shuffleEnabled) EditorialColors.Terracotta else EditorialColors.SoftGray,
                        modifier = Modifier.size(28.dp)
                    )
                }

                IconButton(
                    onClick = onSkipPrevious,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "ก่อนหน้า",
                        tint = EditorialColors.Charcoal,
                        modifier = Modifier.size(42.dp)
                    )
                }

                Surface(
                    onClick = onTogglePlayPause,
                    shape = CircleShape,
                    color = EditorialColors.Charcoal,
                    modifier = Modifier.size(80.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playbackState.isPlaying) "หยุดชั่วคราว" else "เล่น",
                            tint = Color.White,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onSkipNext,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "ถัดไป",
                        tint = EditorialColors.Charcoal,
                        modifier = Modifier.size(42.dp)
                    )
                }

                IconButton(onClick = onCycleRepeat) {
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
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(26.dp))

            // Utility dock: rounded pill with labeled actions
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = EditorialColors.Stone,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    DockAction(Icons.Rounded.Bedtime, "นอน", playbackState.sleepTimer.isActive, onOpenSleepTimer)
                    DockAction(Icons.Rounded.Headphones, "หูฟัง", false, onOpenEqualizer)
                    DockAction(Icons.AutoMirrored.Rounded.QueueMusic, "คิว", false, onOpenQueue)
                    DockAction(Icons.Rounded.Edit, "แก้ไข", false) { onOpenTagEditor(song) }
                    DockAction(
                        if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        "ถูกใจ", isFavorite
                    ) { onToggleFavorite(song) }
                }
            }
        }
    }
}

@Composable
private fun DockAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val tint = if (active) EditorialColors.Terracotta else EditorialColors.Charcoal
    androidx.compose.foundation.layout.Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(30.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, color = tint, fontSize = 11.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
    }
}
