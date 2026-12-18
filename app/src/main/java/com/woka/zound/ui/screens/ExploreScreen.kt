package com.woka.zound.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.woka.zound.data.model.AccountInfo
import com.woka.zound.data.model.MoodChip
import com.woka.zound.data.model.Shelf
import com.woka.zound.data.model.ShelfItem
import com.woka.zound.data.model.Track
import com.woka.zound.ui.ExploreUiState
import com.woka.zound.ui.components.*
import com.woka.zound.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun ExploreScreen(
    state: ExploreUiState,
    account: AccountInfo,
    currentVideoId: String?,
    isPlaying: Boolean,
    bottomPadding: PaddingValues,
    onRetry: () -> Unit,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onShelfItemClick: (ShelfItem, Shelf) -> Unit,
    onTrackMoreClick: (Track) -> Unit,
    onPlayAllShelf: (List<Track>, String) -> Unit,
    onMoodClick: (MoodChip) -> Unit
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZoundBlack)
    ) {
        ZoundTopBar(
            title = "Explore",
            account = account,
            onSearchClick = onSearchClick,
            onSettingsClick = onSettingsClick
        )

        when {
            state.isLoading && state.feed.shelves.isEmpty() -> {
                ShimmerFeedPlaceholder()
            }

            state.error != null && state.feed.shelves.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ErrorStateCard(message = state.error, onRetry = onRetry)
                }
            }

            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = 6.dp,
                        bottom = bottomPadding.calculateBottomPadding() + 24.dp
                    )
                ) {
                    // Iconic YouTube Music Explore top 3 category tiles
                    item(key = "explore_tiles") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ExploreQuickTile(
                                icon = Icons.Rounded.NewReleases,
                                label = "New\nreleases",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    val idx = state.feed.shelves.indexOfFirst {
                                        it.title.contains("New", ignoreCase = true)
                                    }
                                    scope.launch { listState.animateScrollToItem((idx + 1).coerceAtLeast(1)) }
                                }
                            )
                            ExploreQuickTile(
                                icon = Icons.Rounded.AutoGraph,
                                label = "Charts\n(${state.feed.country})",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    val idx = state.feed.shelves.indexOfFirst {
                                        it.title.contains("Top", ignoreCase = true) ||
                                            it.title.contains("Trending", ignoreCase = true)
                                    }
                                    scope.launch { listState.animateScrollToItem((idx + 1).coerceAtLeast(1)) }
                                }
                            )
                            ExploreQuickTile(
                                icon = Icons.Rounded.Mood,
                                label = "Moods &\ngenres",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    scope.launch {
                                        listState.animateScrollToItem(state.feed.shelves.size + 1)
                                    }
                                }
                            )
                        }
                    }

                    // Shelves (New releases, Top songs, Top music videos, Top artists, Trending)
                    items(
                        items = state.feed.shelves,
                        key = { "exp_${it.title}_${it.items.size}" }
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

                    // Authentic YouTube Music Moods & Genres 2-column colored-bar grid
                    if (state.feed.moodsAndGenres.isNotEmpty()) {
                        item(key = "moods_header") {
                            Text(
                                text = "Moods & genres",
                                style = MaterialTheme.typography.headlineSmall,
                                color = ZoundTextPrimary,
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 26.dp, bottom = 12.dp)
                            )
                        }
                        val rows = state.feed.moodsAndGenres.take(24).chunked(2)
                        items(rows.size, key = { "mg_row_$it" }) { rowIdx ->
                            val rowChips = rows[rowIdx]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowChips.forEachIndexed { colIdx, chip ->
                                    val accent = ZoundMoodAccentColors[(rowIdx * 2 + colIdx) % ZoundMoodAccentColors.size]
                                    MoodGenreCard(
                                        title = chip.title,
                                        accentColor = accent,
                                        modifier = Modifier.weight(1f),
                                        onClick = { onMoodClick(chip) }
                                    )
                                }
                                if (rowChips.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreQuickTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .height(92.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(ZoundSurfaceElevated)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ZoundTextPrimary,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = ZoundTextPrimary,
            maxLines = 2
        )
    }
}

@Composable
private fun MoodGenreCard(
    title: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(ZoundSurfaceVariant)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(6.dp)
                .fillMaxHeight()
                .background(accentColor)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = ZoundTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
    }
}
