package com.woka.zound.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.woka.zound.data.local.LibraryState
import com.woka.zound.data.model.*
import com.woka.zound.ui.components.*
import com.woka.zound.ui.theme.*

private val LibraryFilters = listOf("All", "Playlists", "Liked", "Saved", "History")

@Composable
fun LibraryScreen(
    library: LibraryState,
    account: AccountInfo,
    isSyncing: Boolean,
    currentVideoId: String?,
    isPlaying: Boolean,
    bottomPadding: PaddingValues,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onSignInClick: () -> Unit,
    onSyncNowClick: () -> Unit,
    onOpenLikedMusic: () -> Unit,
    onPlayLikedMusic: () -> Unit,
    onOpenCloudPlaylist: (CloudPlaylist) -> Unit,
    onOpenLocalPlaylist: (LocalPlaylist) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onOpenSavedCollection: (SavedCollection) -> Unit,
    onTrackClick: (Track, List<Track>, Int, String) -> Unit,
    onTrackMoreClick: (Track) -> Unit,
    onClearHistory: () -> Unit
) {
    var selectedFilter by remember { mutableStateOf("All") }
    var showCreateDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZoundBlack)
    ) {
        ZoundTopBar(
            title = "Library",
            account = account,
            onSearchClick = onSearchClick,
            onSettingsClick = onSettingsClick
        )

        // Filter chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(LibraryFilters) { filter ->
                val selected = selectedFilter == filter
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) Color.White else ZoundChipBackground)
                        .border(
                            0.8.dp,
                            if (selected) Color.White else ZoundChipBorder,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { selectedFilter = filter }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = filter,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) ZoundBlack else ZoundTextPrimary
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = bottomPadding.calculateBottomPadding() + 28.dp
            )
        ) {
            // YouTube Music Account Sync Banner / Status Pill
            item(key = "ytm_sync_card") {
                if (!account.loggedIn) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF2B0B14), ZoundSurfaceElevated)
                                )
                            )
                            .border(1.dp, ZoundCrimson.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .clickable(onClick = onSignInClick)
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(ZoundCrimson.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = null,
                                tint = ZoundCrimsonSoft,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sync with YouTube Music",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            Text(
                                text = "Sign in to sync Liked Songs, Playlists & History",
                                style = MaterialTheme.typography.bodySmall,
                                color = ZoundTextSecondary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onSignInClick,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = ZoundBlack
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text("Sign in", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ZoundSurfaceElevated)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (account.accountPhotoUrl.isNotBlank()) {
                            AsyncImage(
                                model = account.accountPhotoUrl,
                                contentDescription = account.accountName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(34.dp).clip(CircleShape)
                            )
                        } else {
                            Icon(Icons.Rounded.AccountCircle, null, tint = Color.White, modifier = Modifier.size(34.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = account.accountName,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    Icons.Rounded.CloudDone,
                                    contentDescription = "Synced",
                                    tint = Color(0xFF69F0AE),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                text = if (isSyncing) "Syncing with YouTube Music..." else "Synced with YouTube Music",
                                style = MaterialTheme.typography.bodySmall,
                                color = ZoundTextSecondary
                            )
                        }
                        IconButton(
                            onClick = onSyncNowClick,
                            enabled = !isSyncing,
                            modifier = Modifier.size(36.dp)
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(Icons.Rounded.Sync, "Sync now", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }

            // Liked Music Auto-Playlist
            if (selectedFilter == "All" || selectedFilter == "Playlists" || selectedFilter == "Liked") {
                item(key = "liked_music_card") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenLikedMusic)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF4A148C), ZoundCrimson)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ThumbUp,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Liked Music",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = ZoundTextPrimary
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = buildString {
                                    append(if (account.loggedIn) "Synced auto playlist" else "Auto playlist")
                                    append(" • ${library.likedTracks.size} songs")
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = ZoundTextSecondary
                            )
                        }
                        if (library.likedTracks.isNotEmpty()) {
                            IconButton(onClick = onPlayLikedMusic) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayCircleFilled,
                                    contentDescription = "Play liked music",
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Playlists (New playlist + YouTube Music Cloud Playlists + Local Playlists)
            if (selectedFilter == "All" || selectedFilter == "Playlists") {
                item(key = "new_playlist_row") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showCreateDialog = true }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(ZoundSurfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(
                                text = "New playlist",
                                style = MaterialTheme.typography.titleMedium,
                                color = ZoundTextPrimary
                            )
                            if (account.loggedIn) {
                                Text(
                                    text = "Creates directly on YouTube Music",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ZoundTextSecondary
                                )
                            }
                        }
                    }
                }

                // Synced YouTube Music Playlists
                items(library.cloudPlaylists, key = { "ytm_pl_${it.playlistId}" }) { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenCloudPlaylist(pl) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ZoundArtwork(
                            url = pl.thumbnail,
                            contentDescription = pl.title,
                            modifier = Modifier.size(56.dp),
                            shape = RoundedCornerShape(6.dp)
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pl.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = ZoundTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = buildString {
                                    append("YouTube Music")
                                    if (pl.count.isNotBlank()) append(" • ${pl.count} songs")
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = ZoundTextSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.CloudDone,
                            contentDescription = "Synced",
                            tint = Color(0xFF69F0AE).copy(alpha = 0.8f),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Rounded.ChevronRight, null, tint = ZoundTextTertiary)
                    }
                }

                // Local Playlists
                items(library.playlists, key = { it.id }) { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenLocalPlaylist(pl) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ZoundArtwork(
                            url = pl.tracks.firstOrNull()?.thumbnail.orEmpty(),
                            contentDescription = pl.name,
                            modifier = Modifier.size(56.dp),
                            shape = RoundedCornerShape(6.dp)
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pl.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = ZoundTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Local playlist • ${pl.tracks.size} songs",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ZoundTextSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = ZoundTextTertiary
                        )
                    }
                }
            }

            // Saved Albums & Subscribed Artists
            if ((selectedFilter == "All" || selectedFilter == "Saved") && library.savedCollections.isNotEmpty()) {
                item(key = "saved_hdr") {
                    Text(
                        text = "Albums & artists",
                        style = MaterialTheme.typography.titleLarge,
                        color = ZoundTextPrimary,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp)
                    )
                }
                items(library.savedCollections, key = { "saved_${it.kind}_${it.id}" }) { col ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenSavedCollection(col) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ZoundArtwork(
                            url = col.thumbnail,
                            contentDescription = col.title,
                            modifier = Modifier.size(54.dp),
                            shape = if (col.kind == "artist") CircleShape else RoundedCornerShape(6.dp)
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = col.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = ZoundTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = col.subtitle.ifBlank { col.kind.replaceFirstChar { it.uppercase() } },
                                style = MaterialTheme.typography.bodyMedium,
                                color = ZoundTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, null, tint = ZoundTextTertiary)
                    }
                }
            }

            // Liked songs list when "Liked" filter is selected
            if (selectedFilter == "Liked" && library.likedTracks.isNotEmpty()) {
                items(library.likedTracks.size, key = { "lk_${library.likedTracks[it].videoId}_$it" }) { idx ->
                    val track = library.likedTracks[idx]
                    TrackRow(
                        track = track,
                        isPlayingCurrent = isPlaying && currentVideoId == track.videoId,
                        isActiveTrack = currentVideoId == track.videoId,
                        onClick = { onTrackClick(track, library.likedTracks, idx, "Liked Music") },
                        onMoreClick = { onTrackMoreClick(track) }
                    )
                }
            }

            // Listening History
            if ((selectedFilter == "All" || selectedFilter == "History") && library.historyTracks.isNotEmpty()) {
                item(key = "history_hdr") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 12.dp, top = 20.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent activity",
                            style = MaterialTheme.typography.titleLarge,
                            color = ZoundTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onClearHistory) {
                            Text("Clear", color = ZoundTextSecondary)
                        }
                    }
                }
                val historySlice = if (selectedFilter == "History") library.historyTracks else library.historyTracks.take(15)
                items(historySlice.size, key = { "h_${historySlice[it].videoId}_$it" }) { idx ->
                    val track = historySlice[idx]
                    TrackRow(
                        track = track,
                        isPlayingCurrent = isPlaying && currentVideoId == track.videoId,
                        isActiveTrack = currentVideoId == track.videoId,
                        onClick = { onTrackClick(track, historySlice, idx, "Recent activity") },
                        onMoreClick = { onTrackMoreClick(track) }
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name ->
                onCreatePlaylist(name)
                showCreateDialog = false
            }
        )
    }
}
