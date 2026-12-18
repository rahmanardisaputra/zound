package com.woka.zound.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.woka.zound.data.model.*
import com.woka.zound.ui.DetailUiState
import com.woka.zound.ui.components.*
import com.woka.zound.ui.theme.*

@Composable
fun CollectionDetailScreen(
    title: String,
    subtitle: String,
    metaLine: String,
    thumbnail: String,
    tracks: List<Track>,
    isSaved: Boolean,
    showSaveButton: Boolean,
    showTrackNumbers: Boolean,
    currentVideoId: String?,
    isPlaying: Boolean,
    bottomPadding: PaddingValues,
    onBack: () -> Unit,
    onPlayAll: (Boolean) -> Unit,
    onToggleSave: () -> Unit,
    onTrackClick: (Track, Int) -> Unit,
    onTrackMoreClick: (Track) -> Unit,
    onDeletePlaylist: (() -> Unit)? = null
) {
    val accent = rememberArtworkAccentColor(thumbnail)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ZoundBlack)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomPadding.calculateBottomPadding() + 32.dp)
        ) {
            item(key = "header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(accent, ZoundBlack)
                            )
                        )
                        .statusBarsPadding()
                        .padding(bottom = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Top bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        if (onDeletePlaylist != null) {
                            IconButton(onClick = onDeletePlaylist) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete playlist",
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    ZoundArtwork(
                        url = thumbnail,
                        contentDescription = title,
                        modifier = Modifier.size(220.dp),
                        shape = RoundedCornerShape(10.dp)
                    )

                    Spacer(Modifier.height(18.dp))

                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = ZoundTextPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                    if (subtitle.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyLarge,
                            color = ZoundTextSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                    }
                    if (metaLine.isNotBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = ZoundTextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    // Authentic YouTube Music circular action cluster (Save - PLAY - Shuffle)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (showSaveButton) {
                            IconButton(
                                onClick = onToggleSave,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                            ) {
                                Icon(
                                    imageVector = if (isSaved) Icons.Rounded.LibraryAddCheck else Icons.Rounded.LibraryAdd,
                                    contentDescription = "Save to library",
                                    tint = Color.White
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .clickable(enabled = tracks.isNotEmpty()) { onPlayAll(false) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play all",
                                tint = ZoundBlack,
                                modifier = Modifier.size(34.dp)
                            )
                        }

                        IconButton(
                            onClick = { onPlayAll(true) },
                            enabled = tracks.isNotEmpty(),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = "Shuffle",
                                tint = Color.White
                            )
                        }
                    }
                }
            }

            if (tracks.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No songs in this list yet.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = ZoundTextSecondary
                        )
                    }
                }
            } else {
                items(tracks.size, key = { "${tracks[it].videoId}_$it" }) { idx ->
                    val track = tracks[idx]
                    TrackRow(
                        track = track,
                        isPlayingCurrent = isPlaying && currentVideoId == track.videoId,
                        isActiveTrack = currentVideoId == track.videoId,
                        indexNumber = if (showTrackNumbers) idx + 1 else null,
                        onClick = { onTrackClick(track, idx) },
                        onMoreClick = { onTrackMoreClick(track) }
                    )
                }
            }
        }
    }
}

@Composable
fun AlbumDetailRoute(
    state: DetailUiState<AlbumDetail>,
    isSaved: (String) -> Boolean,
    currentVideoId: String?,
    isPlaying: Boolean,
    bottomPadding: PaddingValues,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onToggleSave: (SavedCollection, String) -> Unit,
    onPlayTracks: (List<Track>, Int, String, Boolean) -> Unit,
    onTrackMoreClick: (Track) -> Unit
) {
    when (state) {
        is DetailUiState.Loading -> DetailLoadingScaffold(onBack)
        is DetailUiState.Error -> DetailErrorScaffold(state.message, onBack, onRetry)
        is DetailUiState.Success -> {
            val album = state.data
            val meta = listOfNotNull(
                album.type.takeIf { it.isNotBlank() },
                album.year.takeIf { it.isNotBlank() },
                "${album.tracks.size} songs",
                album.duration.takeIf { it.isNotBlank() }
            ).joinToString(" • ")

            CollectionDetailScreen(
                title = album.title,
                subtitle = album.artistText,
                metaLine = meta,
                thumbnail = album.thumbnail,
                tracks = album.tracks,
                isSaved = isSaved(album.browseId),
                showSaveButton = true,
                showTrackNumbers = true,
                currentVideoId = currentVideoId,
                isPlaying = isPlaying,
                bottomPadding = bottomPadding,
                onBack = onBack,
                onPlayAll = { shuffle ->
                    val list = if (shuffle) album.tracks.shuffled() else album.tracks
                    if (list.isNotEmpty()) onPlayTracks(list, 0, album.title, shuffle)
                },
                onToggleSave = {
                    onToggleSave(
                        SavedCollection(
                            id = album.browseId,
                            kind = "album",
                            title = album.title,
                            subtitle = "Album • ${album.artistText}",
                            thumbnail = album.thumbnail
                        ),
                        album.audioPlaylistId
                    )
                },
                onTrackClick = { _, idx ->
                    onPlayTracks(album.tracks, idx, album.title, false)
                },
                onTrackMoreClick = onTrackMoreClick
            )
        }
    }
}

@Composable
fun PlaylistDetailRoute(
    state: DetailUiState<PlaylistDetail>,
    isSaved: (String) -> Boolean,
    currentVideoId: String?,
    isPlaying: Boolean,
    bottomPadding: PaddingValues,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onToggleSave: (SavedCollection) -> Unit,
    onPlayTracks: (List<Track>, Int, String, Boolean) -> Unit,
    onTrackMoreClick: (Track) -> Unit
) {
    when (state) {
        is DetailUiState.Loading -> DetailLoadingScaffold(onBack)
        is DetailUiState.Error -> DetailErrorScaffold(state.message, onBack, onRetry)
        is DetailUiState.Success -> {
            val pl = state.data
            val meta = listOfNotNull(
                pl.author.takeIf { it.isNotBlank() },
                "${pl.tracks.size} songs",
                pl.duration.takeIf { it.isNotBlank() }
            ).joinToString(" • ")

            CollectionDetailScreen(
                title = pl.title,
                subtitle = pl.description,
                metaLine = meta,
                thumbnail = pl.thumbnail,
                tracks = pl.tracks,
                isSaved = isSaved(pl.playlistId),
                showSaveButton = true,
                showTrackNumbers = false,
                currentVideoId = currentVideoId,
                isPlaying = isPlaying,
                bottomPadding = bottomPadding,
                onBack = onBack,
                onPlayAll = { shuffle ->
                    val list = if (shuffle) pl.tracks.shuffled() else pl.tracks
                    if (list.isNotEmpty()) onPlayTracks(list, 0, pl.title, shuffle)
                },
                onToggleSave = {
                    onToggleSave(
                        SavedCollection(
                            id = pl.playlistId,
                            kind = "playlist",
                            title = pl.title,
                            subtitle = "Playlist • ${pl.author}",
                            thumbnail = pl.thumbnail
                        )
                    )
                },
                onTrackClick = { _, idx ->
                    onPlayTracks(pl.tracks, idx, pl.title, false)
                },
                onTrackMoreClick = onTrackMoreClick
            )
        }
    }
}

@Composable
fun ArtistDetailRoute(
    state: DetailUiState<ArtistDetail>,
    isSaved: (String) -> Boolean,
    currentVideoId: String?,
    isPlaying: Boolean,
    bottomPadding: PaddingValues,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onToggleSave: (SavedCollection) -> Unit,
    onPlayTracks: (List<Track>, Int, String, Boolean) -> Unit,
    onStartRadio: (Track) -> Unit,
    onShelfItemClick: (ShelfItem, Shelf) -> Unit,
    onTrackMoreClick: (Track) -> Unit
) {
    when (state) {
        is DetailUiState.Loading -> DetailLoadingScaffold(onBack)
        is DetailUiState.Error -> DetailErrorScaffold(state.message, onBack, onRetry)
        is DetailUiState.Success -> {
            val artist = state.data
            val saved = isSaved(artist.channelId)
            LazyColumn(
                modifier = Modifier.fillMaxSize().background(ZoundBlack),
                contentPadding = PaddingValues(bottom = bottomPadding.calculateBottomPadding() + 32.dp)
            ) {
                item(key = "artist_banner") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(330.dp)
                    ) {
                        if (artist.thumbnail.isNotBlank()) {
                            AsyncImage(
                                model = artist.thumbnail,
                                contentDescription = artist.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(Modifier.fillMaxSize().background(ZoundSurfaceElevated))
                        }

                        // Dark gradient scrim for crisp legibility (authentic YTM artist header!)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color.Black.copy(alpha = 0.45f),
                                        0.5f to Color.Black.copy(alpha = 0.25f),
                                        1.0f to ZoundBlack
                                    )
                                )
                        )

                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .statusBarsPadding()
                                .padding(8.dp)
                                .align(Alignment.TopStart)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
                        }

                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Text(
                                text = artist.name,
                                style = MaterialTheme.typography.displaySmall,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (artist.subscribers.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${artist.subscribers} subscribers",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ZoundTextSecondary
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        if (artist.topSongs.isNotEmpty()) {
                                            onPlayTracks(artist.topSongs.shuffled(), 0, "${artist.name} Mix", true)
                                        }
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White,
                                        contentColor = ZoundBlack
                                    )
                                ) {
                                    Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Shuffle", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        artist.topSongs.firstOrNull()?.let { onStartRadio(it) }
                                    },
                                    shape = CircleShape,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, ZoundChipBorder)
                                ) {
                                    Icon(Icons.Rounded.Radio, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Radio", color = Color.White)
                                }
                                OutlinedButton(
                                    onClick = {
                                        onToggleSave(
                                            SavedCollection(
                                                id = artist.channelId,
                                                kind = "artist",
                                                title = artist.name,
                                                subtitle = "Artist",
                                                thumbnail = artist.thumbnail
                                            )
                                        )
                                    },
                                    shape = CircleShape,
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        if (saved) ZoundCrimson else ZoundChipBorder
                                    )
                                ) {
                                    Text(
                                        text = if (saved) "Subscribed" else "Subscribe",
                                        color = if (saved) ZoundCrimsonSoft else Color.White
                                    )
                                }
                            }
                        }
                    }
                }

                // Top songs
                if (artist.topSongs.isNotEmpty()) {
                    item(key = "top_songs_hdr") {
                        Text(
                            text = "Top songs",
                            style = MaterialTheme.typography.headlineSmall,
                            color = ZoundTextPrimary,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
                        )
                    }
                    items(artist.topSongs.size, key = { "as_${artist.topSongs[it].videoId}_$it" }) { idx ->
                        val track = artist.topSongs[idx]
                        TrackRow(
                            track = track,
                            isPlayingCurrent = isPlaying && currentVideoId == track.videoId,
                            isActiveTrack = currentVideoId == track.videoId,
                            onClick = { onPlayTracks(artist.topSongs, idx, artist.name, false) },
                            onMoreClick = { onTrackMoreClick(track) }
                        )
                    }
                }

                // Discography & related shelves
                items(artist.shelves, key = { "art_sh_${it.title}" }) { shelf ->
                    ShelfSection(
                        shelf = shelf,
                        currentVideoId = currentVideoId,
                        isPlaying = isPlaying,
                        onItemClick = onShelfItemClick,
                        onTrackMoreClick = onTrackMoreClick
                    )
                }

                // About section
                if (artist.description.isNotBlank()) {
                    item(key = "artist_about") {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 22.dp)) {
                            Text(
                                text = "About",
                                style = MaterialTheme.typography.titleLarge,
                                color = ZoundTextPrimary
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = artist.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = ZoundTextSecondary,
                                maxLines = 8,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MoodDetailRoute(
    state: DetailUiState<Pair<String, List<Shelf>>>,
    fallbackTitle: String,
    currentVideoId: String?,
    isPlaying: Boolean,
    bottomPadding: PaddingValues,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onShelfItemClick: (ShelfItem, Shelf) -> Unit,
    onTrackMoreClick: (Track) -> Unit,
    onPlayAllShelf: (List<Track>, String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZoundBlack)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
            }
            Text(
                text = (state as? DetailUiState.Success)?.data?.first?.ifBlank { fallbackTitle } ?: fallbackTitle,
                style = MaterialTheme.typography.headlineSmall,
                color = ZoundTextPrimary
            )
        }
        when (state) {
            is DetailUiState.Loading -> ShimmerFeedPlaceholder()
            is DetailUiState.Error -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                ErrorStateCard(state.message, onRetry)
            }
            is DetailUiState.Success -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomPadding.calculateBottomPadding() + 28.dp)
                ) {
                    items(state.data.second, key = { "md_${it.title}_${it.items.size}" }) { shelf ->
                        ShelfSection(
                            shelf = shelf,
                            currentVideoId = currentVideoId,
                            isPlaying = isPlaying,
                            onItemClick = onShelfItemClick,
                            onTrackMoreClick = onTrackMoreClick,
                            onPlayAllShelf = onPlayAllShelf
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailLoadingScaffold(onBack: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ZoundBlack)
            .statusBarsPadding()
    ) {
        IconButton(onClick = onBack, modifier = Modifier.padding(8.dp)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
        }
        CircularProgressIndicator(
            color = Color.White,
            strokeWidth = 2.5.dp,
            modifier = Modifier.align(Alignment.Center)
        )
    }
}

@Composable
private fun DetailErrorScaffold(message: String, onBack: () -> Unit, onRetry: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ZoundBlack)
            .statusBarsPadding()
    ) {
        IconButton(onClick = onBack, modifier = Modifier.padding(8.dp)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
        }
        ErrorStateCard(
            message = message,
            onRetry = onRetry,
            modifier = Modifier.align(Alignment.Center)
        )
    }
}
