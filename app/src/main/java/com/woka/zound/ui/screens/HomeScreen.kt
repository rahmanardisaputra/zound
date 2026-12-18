package com.woka.zound.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.woka.zound.data.model.*
import com.woka.zound.ui.HomeUiState
import com.woka.zound.ui.components.*
import com.woka.zound.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    account: AccountInfo,
    historyTracks: List<Track>,
    currentVideoId: String?,
    isPlaying: Boolean,
    bottomPadding: PaddingValues,
    onRefresh: () -> Unit,
    onMoodChipClick: (MoodChip) -> Unit,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onShelfItemClick: (ShelfItem, Shelf) -> Unit,
    onTrackClick: (Track, List<Track>, Int, String) -> Unit,
    onTrackMoreClick: (Track) -> Unit,
    onPlayAllShelf: (List<Track>, String) -> Unit
) {
    // Dynamic ambient YouTube Music header glow that shifts subtly with selected mood
    val targetGlowColor = remember(state.selectedMood) {
        val moodName = state.selectedMood?.title?.lowercase().orEmpty()
        when {
            "relax" in moodName || "sleep" in moodName -> Color(0xFF1A2847)
            "energize" in moodName || "workout" in moodName || "party" in moodName -> Color(0xFF47121E)
            "focus" in moodName -> Color(0xFF153830)
            "romance" in moodName || "feel good" in moodName -> Color(0xFF3E1838)
            "sad" in moodName -> Color(0xFF1C2338)
            else -> Color(0xFF330C15)
        }
    }
    val glowColor by animateColorAsState(
        targetValue = targetGlowColor,
        animationSpec = tween(600),
        label = "homeGlow"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ZoundBlack)
    ) {
        // Top ambient gradient backdrop (iconic YTM dark home atmosphere)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(290.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(glowColor, ZoundBlack)
                    )
                )
        )

        Column(modifier = Modifier.fillMaxSize()) {
            ZoundTopBar(
                title = null,
                account = account,
                onSearchClick = onSearchClick,
                onSettingsClick = onSettingsClick
            )

            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                when {
                    state.isLoading && state.feed.shelves.isEmpty() -> {
                        ShimmerFeedPlaceholder()
                    }

                    state.error != null && state.feed.shelves.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            ErrorStateCard(message = state.error, onRetry = onRefresh)
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                top = 4.dp,
                                bottom = bottomPadding.calculateBottomPadding() + 24.dp
                            )
                        ) {
                            // Horizontal Mood Filter Chips (just like YouTube Music Home!)
                            if (state.feed.moodChips.isNotEmpty()) {
                                item(key = "mood_chips") {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(state.feed.moodChips, key = { it.params }) { chip ->
                                            val selected = state.selectedMood?.params == chip.params
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(
                                                        if (selected) ZoundChipSelectedBackground
                                                        else ZoundChipBackground
                                                    )
                                                    .border(
                                                        width = 0.8.dp,
                                                        color = if (selected) Color.White else ZoundChipBorder,
                                                        shape = RoundedCornerShape(8.dp)
                                                    )
                                                    .clickable { onMoodChipClick(chip) }
                                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = chip.title,
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                    ),
                                                    color = if (selected) ZoundChipSelectedText else ZoundTextPrimary
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Listen Again local quick-access strip when on default Home
                            if (state.selectedMood == null && historyTracks.isNotEmpty()) {
                                item(key = "listen_again") {
                                    Column(modifier = Modifier.padding(top = 14.dp)) {
                                        Text(
                                            text = "Listen again",
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = ZoundTextPrimary,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                        )
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            items(historyTracks.take(12), key = { "hist_${it.videoId}" }) { track ->
                                                val item = ShelfItem(
                                                    kind = if (track.isVideo) "video" else "song",
                                                    title = track.title,
                                                    subtitle = track.displayArtist,
                                                    thumbnail = track.thumbnail,
                                                    videoId = track.videoId,
                                                    artists = track.artists,
                                                    artistText = track.displayArtist,
                                                    album = track.album,
                                                    duration = track.duration,
                                                    durationSeconds = track.durationSeconds
                                                )
                                                SquareMediaCard(
                                                    item = item,
                                                    width = 114.dp,
                                                    onClick = {
                                                        val idx = historyTracks.indexOfFirst { it.videoId == track.videoId }
                                                            .coerceAtLeast(0)
                                                        onTrackClick(track, historyTracks.take(20), idx, "Listen again")
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (state.selectedMood != null && state.moodLoading) {
                                item(key = "mood_loading") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 48.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                }
                            } else {
                                val displayShelves = if (state.selectedMood != null) {
                                    state.moodShelves
                                } else {
                                    state.feed.shelves
                                }

                                items(
                                    items = displayShelves,
                                    key = { "shelf_${it.title}_${it.items.size}" }
                                ) { shelf ->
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
        }
    }
}
