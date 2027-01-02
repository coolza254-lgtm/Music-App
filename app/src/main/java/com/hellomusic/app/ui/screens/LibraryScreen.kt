package com.hellomusic.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hellomusic.app.data.model.Album
import com.hellomusic.app.data.model.Artist
import com.hellomusic.app.data.model.MusicFolder
import com.hellomusic.app.data.model.Song
import com.hellomusic.app.ui.components.AlbumArtwork
import com.hellomusic.app.ui.components.SongListItem
import com.hellomusic.app.ui.theme.EditorialColors

enum class LibraryTab(val label: String) {
    SONGS("เพลง"),
    FOLDERS("โฟลเดอร์"),
    ALBUMS("อัลบั้ม"),
    ARTISTS("ศิลปิน")
}

data class SongCollectionDetail(
    val title: String,
    val subtitle: String,
    val artModel: Any?,
    val songs: List<Song>,
    val playlistId: Long? = null
)

@Composable
fun LibraryScreen(
    hasPermission: Boolean,
    isScanning: Boolean,
    currentVersionName: String,
    showAudioQuality: Boolean,
    songs: List<Song>,
    folders: List<MusicFolder>,
    albums: List<Album>,
    artists: List<Artist>,
    favoriteIds: Set<Long>,
    currentSongId: Long?,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onPickFolder: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlayQueue: (List<Song>, Int) -> Unit,
    onPlayShuffled: (List<Song>) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onEditTags: (Song) -> Unit,
    onDeleteFile: (Song) -> Unit,
    onDeleteFiles: (List<Song>) -> Unit,
    onOpenDetail: (SongCollectionDetail) -> Unit
) {
    var selectedTab by remember { mutableStateOf(LibraryTab.SONGS) }
    var searchExpanded by remember { mutableStateOf(searchQuery.isNotBlank()) }
    var selectedSongIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    val isSelectionMode = selectedSongIds.isNotEmpty()
    val validSelectedIds = remember(selectedSongIds, songs) {
        val visibleIds = songs.map { it.id }.toSet()
        selectedSongIds.intersect(visibleIds)
    }

    BackHandler(enabled = isSelectionMode) {
        selectedSongIds = emptySet()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EditorialColors.Paper)
    ) {
        if (isSelectionMode && selectedTab == LibraryTab.SONGS) {
            SelectionActionBar(
                selectedCount = validSelectedIds.size,
                allSelected = songs.isNotEmpty() && validSelectedIds.size == songs.size,
                onCancel = { selectedSongIds = emptySet() },
                onToggleSelectAll = {
                    selectedSongIds = if (validSelectedIds.size == songs.size) {
                        emptySet()
                    } else {
                        songs.map { it.id }.toSet()
                    }
                },
                onDeleteSelected = { showBatchDeleteConfirm = true }
            )
        } else {
        // Apple Music Large Title Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 10.dp, top = 12.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Hello Music",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 30.sp
                    ),
                    color = EditorialColors.Charcoal
                )
                Text(
                    text = "${songs.size} เพลง • v$currentVersionName",
                    style = MaterialTheme.typography.bodySmall,
                    color = EditorialColors.SoftGray
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (hasPermission) {
                    IconButton(onClick = {
                        searchExpanded = !searchExpanded
                        if (!searchExpanded && searchQuery.isNotEmpty()) {
                            onSearchQueryChange("")
                        }
                    }) {
                        Icon(
                            imageVector = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "ค้นหาเพลง",
                            tint = EditorialColors.Terracotta,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
                IconButton(onClick = onRefresh) {
                    if (isScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = EditorialColors.Terracotta
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "สแกนเพลงใหม่",
                            tint = EditorialColors.Terracotta,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "การแสดงผลและตั้งค่า",
                        tint = EditorialColors.Terracotta,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
        }

        if (!hasPermission) {
            PermissionEmptyState(
                onRequestPermission = onRequestPermission,
                onPickFolder = onPickFolder
            )
            return
        }

        // Collapsible Clean Search Bar
        AnimatedVisibility(visible = searchExpanded) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        "ค้นหาเพลง, ศิลปิน, อัลบั้ม, โฟลเดอร์...",
                        color = EditorialColors.SoftGray
                    )
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, null, tint = EditorialColors.MutedGray)
                },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Rounded.Close, "ล้างคำค้นหา", tint = EditorialColors.MutedGray)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = EditorialColors.Stone,
                    unfocusedContainerColor = EditorialColors.Stone,
                    focusedBorderColor = EditorialColors.Terracotta.copy(alpha = 0.5f),
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = EditorialColors.Charcoal,
                    unfocusedTextColor = EditorialColors.Charcoal
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
            )
        }

        // iOS-style Segmented Control Tabs
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = EditorialColors.Stone,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                LibraryTab.entries.forEach { tab ->
                    val selected = selectedTab == tab
                    Surface(
                        onClick = { selectedTab = tab },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) EditorialColors.CardWhite else Color.Transparent,
                        shadowElevation = if (selected) 2.dp else 0.dp,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 7.dp)
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    fontSize = 13.5.sp
                                ),
                                color = if (selected) EditorialColors.Charcoal else EditorialColors.MutedGray,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        when (selectedTab) {
            LibraryTab.SONGS -> {
                if (songs.isEmpty()) {
                    EmptyLibraryHint(
                        onRefresh = onRefresh,
                        onPickFolder = onPickFolder
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 148.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item {
                            // Apple Music iconic twin Play & Shuffle buttons
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Button(
                                    onClick = { onPlayQueue(songs, 0) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EditorialColors.Stone,
                                        contentColor = EditorialColors.Terracotta
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(vertical = 12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("เล่นทั้งหมด", fontWeight = FontWeight.SemiBold)
                                }
                                Button(
                                    onClick = { onPlayShuffled(songs) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EditorialColors.Stone,
                                        contentColor = EditorialColors.Terracotta
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(vertical = 12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("สุ่มเล่น", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        itemsIndexed(songs, key = { _, s -> s.id }) { idx, song ->
                            val isSelected = song.id in selectedSongIds
                            SongListItem(
                                song = song,
                                isCurrent = song.id == currentSongId,
                                isFavorite = song.id in favoriteIds,
                                showAudioQuality = showAudioQuality,
                                isSelectionMode = isSelectionMode,
                                isSelected = isSelected,
                                showDivider = idx < songs.lastIndex,
                                onLongClick = {
                                    selectedSongIds = if (isSelected) {
                                        selectedSongIds - song.id
                                    } else {
                                        selectedSongIds + song.id
                                    }
                                },
                                onClick = {
                                    if (isSelectionMode) {
                                        selectedSongIds = if (isSelected) {
                                            selectedSongIds - song.id
                                        } else {
                                            selectedSongIds + song.id
                                        }
                                    } else {
                                        onPlayQueue(songs, idx)
                                    }
                                },
                                onPlayNext = { onPlayNext(song) },
                                onAddToQueue = { onAddToQueue(song) },
                                onAddToPlaylist = { onAddToPlaylist(song) },
                                onToggleFavorite = { onToggleFavorite(song.id) },
                                onEditTags = { onEditTags(song) },
                                onDeleteFile = { onDeleteFile(song) }
                            )
                        }
                    }
                }
            }

            LibraryTab.FOLDERS -> {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EditorialColors.TerracottaSoft,
                            border = BorderStroke(0.8.dp, EditorialColors.Terracotta.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onPickFolder)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CreateNewFolder,
                                    contentDescription = null,
                                    tint = EditorialColors.Terracotta
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "เลือกโฟลเดอร์เพลงเอง",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = EditorialColors.Charcoal
                                    )
                                    Text(
                                        text = "เช่น Download, โฟลเดอร์ Gemini หรือ SD Card",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EditorialColors.MutedGray
                                    )
                                }
                            }
                        }
                    }

                    if (folders.isEmpty()) {
                        item {
                            EmptyLibraryHint(
                                onRefresh = onRefresh,
                                onPickFolder = onPickFolder
                            )
                        }
                    } else {
                        items(folders, key = { it.path }) { folder ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = EditorialColors.CardWhite,
                                border = BorderStroke(0.7.dp, EditorialColors.Hairline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onOpenDetail(
                                            SongCollectionDetail(
                                                title = folder.name,
                                                subtitle = "${folder.songCount} เพลง • ${folder.path}",
                                                artModel = folder.songs.firstNotNullOfOrNull { it.effectiveArtModel },
                                                songs = folder.songs
                                            )
                                        )
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = EditorialColors.Stone,
                                        modifier = Modifier.size(46.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Folder,
                                                contentDescription = null,
                                                tint = EditorialColors.Terracotta
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = folder.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = EditorialColors.Charcoal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${folder.songCount} เพลง • ${folder.path}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = EditorialColors.MutedGray,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(140.dp)) }
                }
            }

            LibraryTab.ALBUMS -> {
                if (albums.isEmpty()) {
                    EmptyLibraryHint(onRefresh = onRefresh, onPickFolder = onPickFolder)
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            top = 14.dp,
                            bottom = 148.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(albums, key = { "${it.id}_${it.name}" }) { album ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onOpenDetail(
                                            SongCollectionDetail(
                                                title = album.name,
                                                subtitle = "${album.artist} • ${album.songCount} เพลง",
                                                artModel = album.artModel,
                                                songs = album.songs
                                            )
                                        )
                                    }
                            ) {
                                AlbumArtwork(
                                    model = album.artModel,
                                    contentDescription = album.name,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(160.dp),
                                    cornerRadius = 12.dp,
                                    iconSize = 40.dp
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = album.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = EditorialColors.Charcoal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${album.artist} • ${album.songCount} เพลง",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EditorialColors.MutedGray,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            LibraryTab.ARTISTS -> {
                if (artists.isEmpty()) {
                    EmptyLibraryHint(onRefresh = onRefresh, onPickFolder = onPickFolder)
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 6.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(artists, key = { _, a -> a.name }) { idx, artist ->
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onOpenDetail(
                                                SongCollectionDetail(
                                                    title = artist.name,
                                                    subtitle = "${artist.songCount} เพลง • ${artist.albumCount} อัลบั้ม",
                                                    artModel = artist.artModel,
                                                    songs = artist.songs
                                                )
                                            )
                                        }
                                        .padding(horizontal = 20.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = EditorialColors.Stone,
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (artist.artModel != null) {
                                                AlbumArtwork(
                                                    model = artist.artModel,
                                                    contentDescription = artist.name,
                                                    modifier = Modifier.fillMaxSize(),
                                                    cornerRadius = 24.dp
                                                )
                                            } else {
                                                Icon(
                                                    Icons.Rounded.Person,
                                                    null,
                                                    tint = EditorialColors.MutedGray
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = artist.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = EditorialColors.Charcoal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${artist.songCount} เพลง • ${artist.albumCount} อัลบั้ม",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = EditorialColors.MutedGray
                                        )
                                    }
                                }
                                if (idx < artists.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 20.dp),
                                        thickness = 0.8.dp,
                                        color = EditorialColors.Hairline
                                    )
                                }
                            }
                        }
                        item { Spacer(Modifier.height(140.dp)) }
                    }
                }
            }
        }
    }

    if (showBatchDeleteConfirm && validSelectedIds.isNotEmpty()) {
        val targets = songs.filter { it.id in validSelectedIds }
        BatchDeleteConfirmDialog(
            count = targets.size,
            onConfirm = {
                showBatchDeleteConfirm = false
                selectedSongIds = emptySet()
                onDeleteFiles(targets)
            },
            onDismiss = { showBatchDeleteConfirm = false }
        )
    }
}

@Composable
fun CollectionDetailScreen(
    detail: SongCollectionDetail,
    favoriteIds: Set<Long>,
    currentSongId: Long?,
    showAudioQuality: Boolean,
    onBack: () -> Unit,
    onPlayQueue: (List<Song>, Int) -> Unit,
    onPlayShuffled: (List<Song>) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onEditTags: (Song) -> Unit,
    onDeleteFile: (Song) -> Unit,
    onDeleteFiles: (List<Song>) -> Unit,
    onRemoveFromPlaylist: ((Long, Long) -> Unit)? = null
) {
    var selectedSongIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    val isSelectionMode = selectedSongIds.isNotEmpty()
    val validSelectedIds = remember(selectedSongIds, detail.songs) {
        val visibleIds = detail.songs.map { it.id }.toSet()
        selectedSongIds.intersect(visibleIds)
    }

    BackHandler(enabled = isSelectionMode) {
        selectedSongIds = emptySet()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EditorialColors.Paper)
    ) {
        if (isSelectionMode) {
            SelectionActionBar(
                selectedCount = validSelectedIds.size,
                allSelected = detail.songs.isNotEmpty() && validSelectedIds.size == detail.songs.size,
                onCancel = { selectedSongIds = emptySet() },
                onToggleSelectAll = {
                    selectedSongIds = if (validSelectedIds.size == detail.songs.size) {
                        emptySet()
                    } else {
                        detail.songs.map { it.id }.toSet()
                    }
                },
                onDeleteSelected = { showBatchDeleteConfirm = true }
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "กลับ",
                        tint = EditorialColors.Terracotta
                    )
                }
                Spacer(Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = detail.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = EditorialColors.Charcoal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = detail.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = EditorialColors.MutedGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = { onPlayQueue(detail.songs, 0) },
                enabled = detail.songs.isNotEmpty() && !isSelectionMode,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EditorialColors.Stone,
                    contentColor = EditorialColors.Terracotta
                ),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("เล่นทั้งหมด", fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = { onPlayShuffled(detail.songs) },
                enabled = detail.songs.isNotEmpty() && !isSelectionMode,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EditorialColors.Stone,
                    contentColor = EditorialColors.Terracotta
                ),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("สุ่มเล่น", fontWeight = FontWeight.SemiBold)
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = EditorialColors.Hairline)

        LazyColumn(
            contentPadding = PaddingValues(bottom = 148.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(detail.songs, key = { _, s -> s.id }) { idx, song ->
                val isSelected = song.id in selectedSongIds
                val removeAction = if (detail.playlistId != null && onRemoveFromPlaylist != null) {
                    "ลบออกจากเพลย์ลิสต์นี้" to { onRemoveFromPlaylist(detail.playlistId, song.id) }
                } else null

                SongListItem(
                    song = song,
                    isCurrent = song.id == currentSongId,
                    isFavorite = song.id in favoriteIds,
                    showAudioQuality = showAudioQuality,
                    isSelectionMode = isSelectionMode,
                    isSelected = isSelected,
                    showDivider = idx < detail.songs.lastIndex,
                    onLongClick = {
                        selectedSongIds = if (isSelected) {
                            selectedSongIds - song.id
                        } else {
                            selectedSongIds + song.id
                        }
                    },
                    onClick = {
                        if (isSelectionMode) {
                            selectedSongIds = if (isSelected) {
                                selectedSongIds - song.id
                            } else {
                                selectedSongIds + song.id
                            }
                        } else {
                            onPlayQueue(detail.songs, idx)
                        }
                    },
                    onPlayNext = { onPlayNext(song) },
                    onAddToQueue = { onAddToQueue(song) },
                    onAddToPlaylist = { onAddToPlaylist(song) },
                    onToggleFavorite = { onToggleFavorite(song.id) },
                    onEditTags = { onEditTags(song) },
                    onDeleteFile = { onDeleteFile(song) },
                    extraRemoveAction = removeAction
                )
            }
        }
    }

    if (showBatchDeleteConfirm && validSelectedIds.isNotEmpty()) {
        val targets = detail.songs.filter { it.id in validSelectedIds }
        BatchDeleteConfirmDialog(
            count = targets.size,
            onConfirm = {
                showBatchDeleteConfirm = false
                selectedSongIds = emptySet()
                onDeleteFiles(targets)
            },
            onDismiss = { showBatchDeleteConfirm = false }
        )
    }
}

@Composable
private fun SelectionActionBar(
    selectedCount: Int,
    allSelected: Boolean,
    onCancel: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onDeleteSelected: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(EditorialColors.TerracottaSoft)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onCancel) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "ยกเลิกการเลือก",
                tint = EditorialColors.Charcoal
            )
        }
        Text(
            text = "เลือกแล้ว $selectedCount เพลง",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = EditorialColors.Charcoal,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onToggleSelectAll) {
            Icon(
                imageVector = Icons.Rounded.SelectAll,
                contentDescription = if (allSelected) "ยกเลิกเลือกทั้งหมด" else "เลือกทั้งหมด",
                tint = if (allSelected) EditorialColors.Terracotta else EditorialColors.Charcoal
            )
        }
        IconButton(
            onClick = onDeleteSelected,
            enabled = selectedCount > 0
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "ลบไฟล์ที่เลือก",
                tint = EditorialColors.ErrorRed
            )
        }
    }
}

@Composable
private fun BatchDeleteConfirmDialog(
    count: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EditorialColors.CardWhite,
        title = { Text("ลบไฟล์เพลง $count รายการ?") },
        text = { Text("ไฟล์ที่เลือกจะถูกลบออกจากเครื่องถาวร ไม่สามารถกู้คืนได้") },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("ลบ $count ไฟล์", color = EditorialColors.ErrorRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("ยกเลิก", color = EditorialColors.Charcoal)
            }
        }
    )
}

@Composable
private fun PermissionEmptyState(
    onRequestPermission: () -> Unit,
    onPickFolder: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = EditorialColors.TerracottaSoft,
            modifier = Modifier.size(76.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.LibraryMusic,
                    contentDescription = null,
                    tint = EditorialColors.Terracotta,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = "ขออนุญาตเข้าถึงไฟล์เพลงในเครื่อง",
            style = MaterialTheme.typography.titleLarge,
            color = EditorialColors.Charcoal,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Hello Music ต้องใช้สิทธิ์อ่านไฟล์เสียงเพื่อค้นหาเพลงที่โหลดไว้ รวมถึงไฟล์จาก Gemini ในโฟลเดอร์ Download",
            style = MaterialTheme.typography.bodyMedium,
            color = EditorialColors.MutedGray,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(22.dp))
        Button(
            onClick = onRequestPermission,
            colors = ButtonDefaults.buttonColors(
                containerColor = EditorialColors.Terracotta,
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("อนุญาตการเข้าถึงไฟล์เพลง", fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onPickFolder,
            border = BorderStroke(0.8.dp, EditorialColors.Hairline),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("หรือเลือกโฟลเดอร์เพลงเอง", color = EditorialColors.Charcoal)
        }
    }
}

@Composable
private fun EmptyLibraryHint(
    onRefresh: () -> Unit,
    onPickFolder: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.LibraryMusic,
            contentDescription = null,
            tint = EditorialColors.SoftGray,
            modifier = Modifier.size(52.dp)
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = "ยังไม่พบไฟล์เพลงในเครื่อง",
            style = MaterialTheme.typography.titleLarge,
            color = EditorialColors.Charcoal
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "หากโหลดเพลงจาก Gemini ไว้ในโฟลเดอร์ Download หรือโฟลเดอร์อื่น ลองกด \"สแกนใหม่\" หรือเลือกโฟลเดอร์นั้นโดยตรงได้เลย",
            style = MaterialTheme.typography.bodyMedium,
            color = EditorialColors.MutedGray,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onPickFolder,
            colors = ButtonDefaults.buttonColors(
                containerColor = EditorialColors.Charcoal,
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(22.dp)
        ) {
            Icon(Icons.Rounded.CreateNewFolder, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("เลือกโฟลเดอร์เพลงเอง")
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onRefresh,
            border = BorderStroke(1.dp, EditorialColors.Hairline),
            shape = RoundedCornerShape(22.dp)
        ) {
            Text("สแกนเพลงใหม่", color = EditorialColors.Charcoal)
        }
    }
}
