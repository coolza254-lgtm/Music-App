package com.hellomusic.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hellomusic.app.data.model.PlaylistWithSongs
import com.hellomusic.app.data.model.Song
import com.hellomusic.app.ui.components.AlbumArtwork
import com.hellomusic.app.ui.theme.EditorialColors

@Composable
fun PlaylistsScreen(
    favoriteSongs: List<Song>,
    playlists: List<PlaylistWithSongs>,
    onCreatePlaylist: () -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onOpenDetail: (SongCollectionDetail) -> Unit
) {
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
            Text(
                text = "เพลย์ลิสต์",
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontFamily = FontFamily.Serif,
                    fontSize = 28.sp
                ),
                color = EditorialColors.Charcoal
            )
            Button(
                onClick = onCreatePlaylist,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EditorialColors.Charcoal,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(22.dp)
            ) {
                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("สร้างใหม่")
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Pinned Favorites Card
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = EditorialColors.TerracottaSoft,
                    border = BorderStroke(0.8.dp, EditorialColors.Terracotta.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onOpenDetail(
                                SongCollectionDetail(
                                    title = "เพลงที่ถูกใจ",
                                    subtitle = "${favoriteSongs.size} เพลง",
                                    artModel = favoriteSongs.firstOrNull()?.effectiveArtModel,
                                    songs = favoriteSongs
                                )
                            )
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EditorialColors.CardWhite,
                            modifier = Modifier.size(54.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Favorite,
                                    contentDescription = null,
                                    tint = EditorialColors.Terracotta,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "เพลงที่ถูกใจ",
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif),
                                fontWeight = FontWeight.Bold,
                                color = EditorialColors.Charcoal
                            )
                            Text(
                                text = "${favoriteSongs.size} เพลงโปรดของคุณ",
                                style = MaterialTheme.typography.bodyMedium,
                                color = EditorialColors.MutedGray
                            )
                        }
                    }
                }
            }

            if (playlists.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = EditorialColors.CardWhite,
                        border = BorderStroke(0.8.dp, EditorialColors.Hairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                contentDescription = null,
                                tint = EditorialColors.SoftGray,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "ยังไม่มีเพลย์ลิสต์ที่สร้างเอง",
                                style = MaterialTheme.typography.titleMedium,
                                color = EditorialColors.Charcoal
                            )
                            Text(
                                text = "กดปุ่ม \"สร้างใหม่\" เพื่อจัดรวมเพลงโปรดของคุณ",
                                style = MaterialTheme.typography.bodySmall,
                                color = EditorialColors.MutedGray
                            )
                        }
                    }
                }
            } else {
                items(playlists, key = { it.id }) { playlist ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = EditorialColors.CardWhite,
                        border = BorderStroke(0.8.dp, EditorialColors.Hairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onOpenDetail(
                                    SongCollectionDetail(
                                        title = playlist.name,
                                        subtitle = "${playlist.songCount} เพลง",
                                        artModel = playlist.coverArtModel,
                                        songs = playlist.songs,
                                        playlistId = playlist.id
                                    )
                                )
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AlbumArtwork(
                                model = playlist.coverArtModel,
                                contentDescription = playlist.name,
                                modifier = Modifier.size(52.dp),
                                cornerRadius = 10.dp
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = EditorialColors.Charcoal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${playlist.songCount} เพลง",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EditorialColors.MutedGray
                                )
                            }
                            IconButton(onClick = { onDeletePlaylist(playlist.id) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "ลบเพลย์ลิสต์",
                                    tint = EditorialColors.SoftGray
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
