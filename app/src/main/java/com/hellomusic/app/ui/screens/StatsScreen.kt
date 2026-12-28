package com.hellomusic.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hellomusic.app.data.model.ListeningStatsSummary
import com.hellomusic.app.data.model.Song
import com.hellomusic.app.ui.components.AlbumArtwork
import com.hellomusic.app.ui.components.formatHoursMinutes
import com.hellomusic.app.ui.theme.EditorialColors

@Composable
fun StatsScreen(
    stats: ListeningStatsSummary,
    onPlaySong: (Song) -> Unit,
    onClearStats: () -> Unit
) {
    var confirmClear by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EditorialColors.Paper)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "สถิติการฟัง",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontFamily = FontFamily.Serif,
                        fontSize = 28.sp
                    ),
                    color = EditorialColors.Charcoal
                )
                Text(
                    text = "ข้อมูลการฟังส่วนตัวในเครื่องของคุณ",
                    style = MaterialTheme.typography.bodySmall,
                    color = EditorialColors.SoftGray
                )
            }
            if (stats.totalPlayCount > 0) {
                IconButton(onClick = { confirmClear = true }) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = "ล้างสถิติ",
                        tint = EditorialColors.Charcoal
                    )
                }
            }
        }

        if (stats.totalPlayCount == 0) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.BarChart,
                    contentDescription = null,
                    tint = EditorialColors.Terracotta,
                    modifier = Modifier.size(56.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "ยังไม่มีสถิติการฟัง",
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif),
                    color = EditorialColors.Charcoal
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "เริ่มเปิดฟังเพลงใน Hello Music แล้วสถิติเพลงโปรด ศิลปินยอดนิยม และเวลาฟังจะแสดงที่นี่อัตโนมัติ",
                    style = MaterialTheme.typography.bodyMedium,
                    color = EditorialColors.MutedGray
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatSummaryCard(
                            title = "เวลาฟังรวม",
                            value = formatHoursMinutes(stats.totalListeningMs),
                            modifier = Modifier.weight(1.3f)
                        )
                        StatSummaryCard(
                            title = "จำนวนครั้ง",
                            value = "${stats.totalPlayCount}",
                            modifier = Modifier.weight(0.85f)
                        )
                        StatSummaryCard(
                            title = "เพลงที่ฟัง",
                            value = "${stats.uniqueSongsPlayed}",
                            modifier = Modifier.weight(0.85f)
                        )
                    }
                }

                if (stats.topSongs.isNotEmpty()) {
                    item {
                        Text(
                            text = "เพลงที่ฟังบ่อยที่สุด",
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif),
                            color = EditorialColors.Charcoal,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    itemsIndexed(stats.topSongs, key = { _, item -> item.songId }) { index, item ->
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = item.song != null) {
                                        item.song?.let(onPlaySong)
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = EditorialColors.Terracotta,
                                    modifier = Modifier.width(26.dp)
                                )
                                AlbumArtwork(
                                    model = item.song?.effectiveArtModel,
                                    contentDescription = item.title,
                                    modifier = Modifier.size(46.dp),
                                    cornerRadius = 8.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = EditorialColors.Charcoal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.artist} • ฟัง ${item.playCount} ครั้ง",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EditorialColors.MutedGray,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = formatHoursMinutes(item.totalListeningMs),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EditorialColors.SoftGray
                                )
                            }
                            if (index < stats.topSongs.lastIndex) {
                                HorizontalDivider(thickness = 0.8.dp, color = EditorialColors.Hairline)
                            }
                        }
                    }
                }

                if (stats.topArtists.isNotEmpty()) {
                    item {
                        Text(
                            text = "ศิลปินยอดนิยม",
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif),
                            color = EditorialColors.Charcoal,
                            modifier = Modifier.padding(top = 10.dp)
                        )
                    }
                    itemsIndexed(stats.topArtists, key = { _, a -> a.artist }) { index, artist ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = EditorialColors.CardWhite,
                            border = BorderStroke(0.8.dp, EditorialColors.Hairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "#${index + 1}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Serif),
                                    color = EditorialColors.Terracotta,
                                    modifier = Modifier.width(34.dp)
                                )
                                AlbumArtwork(
                                    model = artist.artModel,
                                    contentDescription = artist.artist,
                                    modifier = Modifier.size(42.dp),
                                    cornerRadius = 21.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = artist.artist,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = EditorialColors.Charcoal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "ฟัง ${artist.playCount} ครั้ง • ${formatHoursMinutes(artist.totalListeningMs)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EditorialColors.MutedGray
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(140.dp)) }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = EditorialColors.CardWhite,
            title = { Text("ล้างสถิติการฟังทั้งหมด?") },
            text = { Text("ประวัติการฟังเพลงและตัวเลขสถิติจะถูกรีเซ็ตเป็น 0") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        onClearStats()
                    }
                ) {
                    Text("ล้างสถิติ", color = EditorialColors.ErrorRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text("ยกเลิก", color = EditorialColors.Charcoal)
                }
            }
        )
    }
}

@Composable
private fun StatSummaryCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = EditorialColors.CardWhite,
        border = BorderStroke(0.8.dp, EditorialColors.Hairline),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = EditorialColors.MutedGray
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif),
                fontWeight = FontWeight.Bold,
                color = EditorialColors.Terracotta,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
