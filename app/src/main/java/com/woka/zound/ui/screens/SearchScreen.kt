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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.woka.zound.data.model.ShelfItem
import com.woka.zound.data.model.Track
import com.woka.zound.ui.SearchUiState
import com.woka.zound.ui.components.*
import com.woka.zound.ui.theme.*

private val SearchFilterChips = listOf(
    "" to "All",
    "songs" to "Songs",
    "videos" to "Videos",
    "albums" to "Albums",
    "artists" to "Artists",
    "playlists" to "Playlists"
)

@Composable
fun SearchScreen(
    state: SearchUiState,
    recentSearches: List<String>,
    currentVideoId: String?,
    isPlaying: Boolean,
    bottomPadding: PaddingValues,
    onQueryChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onFilterSelect: (String) -> Unit,
    onClear: () -> Unit,
    onRemoveRecent: (String) -> Unit,
    onItemClick: (ShelfItem, List<ShelfItem>) -> Unit,
    onStartRadio: (Track) -> Unit,
    onTrackMoreClick: (Track) -> Unit
) {
    val keyboard = LocalSoftwareKeyboardController.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZoundBlack)
            .statusBarsPadding()
    ) {
        // Authentic YouTube Music pill Search bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .height(46.dp)
                .clip(CircleShape)
                .background(ZoundSurfaceVariant)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = ZoundTextSecondary,
                modifier = Modifier.size(21.dp)
            )
            Spacer(Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (state.query.isEmpty()) {
                    Text(
                        text = "Search songs, albums, artists...",
                        style = MaterialTheme.typography.bodyLarge,
                        color = ZoundTextSecondary
                    )
                }
                BasicTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = ZoundTextPrimary),
                    cursorBrush = SolidColor(ZoundCrimson),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            keyboard?.hide()
                            onSubmit(state.query)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (state.query.isNotEmpty()) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear",
                        tint = ZoundTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Filter Chips when results are active
        if (state.hasSubmitted) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SearchFilterChips) { (key, label) ->
                    val selected = state.selectedFilter == key
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) Color.White else ZoundChipBackground)
                            .border(
                                0.8.dp,
                                if (selected) Color.White else ZoundChipBorder,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { onFilterSelect(key) }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) ZoundBlack else ZoundTextPrimary
                        )
                    }
                }
            }
        }

        when {
            state.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                }
            }

            state.error != null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ErrorStateCard(message = state.error, onRetry = { onSubmit(state.query) })
                }
            }

            state.hasSubmitted && state.response != null -> {
                val res = state.response
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = 6.dp,
                        bottom = bottomPadding.calculateBottomPadding() + 24.dp
                    )
                ) {
                    // Highlighted "Top result" card (signature YouTube Music feature!)
                    if (res.topResult != null) {
                        item(key = "top_result") {
                            val top = res.topResult
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                Text(
                                    text = "Top result",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = ZoundTextPrimary,
                                    modifier = Modifier.padding(bottom = 10.dp)
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ZoundSurfaceElevated)
                                        .clickable { onItemClick(top, listOf(top)) }
                                        .padding(14.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ZoundArtwork(
                                            url = top.thumbnail,
                                            contentDescription = top.title,
                                            modifier = Modifier.size(64.dp),
                                            shape = if (top.kind == "artist") CircleShape else RoundedCornerShape(6.dp)
                                        )
                                        Spacer(Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = top.title,
                                                style = MaterialTheme.typography.titleLarge,
                                                color = ZoundTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.height(3.dp))
                                            Text(
                                                text = top.subtitle.ifBlank { top.kind.replaceFirstChar { it.uppercase() } },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = ZoundTextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (top.videoId.isNotBlank()) {
                                            IconButton(onClick = { onTrackMoreClick(top.toTrack()) }) {
                                                Icon(
                                                    Icons.Rounded.MoreVert,
                                                    contentDescription = "More",
                                                    tint = ZoundTextSecondary
                                                )
                                            }
                                        }
                                    }
                                    if (top.videoId.isNotBlank()) {
                                        Spacer(Modifier.height(12.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Button(
                                                onClick = { onItemClick(top, listOf(top)) },
                                                shape = CircleShape,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = Color.White,
                                                    contentColor = ZoundBlack
                                                ),
                                                modifier = Modifier.weight(1f).height(38.dp),
                                                contentPadding = PaddingValues(0.dp)
                                            ) {
                                                Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(20.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Play", fontWeight = FontWeight.Bold)
                                            }
                                            OutlinedButton(
                                                onClick = { onStartRadio(top.toTrack()) },
                                                shape = CircleShape,
                                                border = androidx.compose.foundation.BorderStroke(1.dp, ZoundChipBorder),
                                                modifier = Modifier.weight(1f).height(38.dp),
                                                contentPadding = PaddingValues(0.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Radio,
                                                    null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text("Radio", color = Color.White, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Categorized result sections
                    res.sections.forEach { section ->
                        item(key = "sec_hdr_${section.title}") {
                            Text(
                                text = section.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = ZoundTextPrimary,
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp)
                            )
                        }
                        items(
                            items = section.items,
                            key = { "${section.title}_${it.videoId}_${it.browseId}_${it.playlistId}_${it.title}" }
                        ) { item ->
                            if (item.videoId.isNotBlank()) {
                                val track = item.toTrack()
                                TrackRow(
                                    track = track,
                                    isPlayingCurrent = isPlaying && currentVideoId == track.videoId,
                                    isActiveTrack = currentVideoId == track.videoId,
                                    onClick = { onItemClick(item, section.items) },
                                    onMoreClick = { onTrackMoreClick(track) }
                                )
                            } else {
                                SearchCollectionRow(
                                    item = item,
                                    onClick = { onItemClick(item, section.items) }
                                )
                            }
                        }
                    }

                    if (res.topResult == null && res.sections.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No results found for \"${res.query}\"",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = ZoundTextSecondary
                                )
                            }
                        }
                    }
                }
            }

            else -> {
                // Live Suggestions + Recent Searches
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomPadding.calculateBottomPadding() + 24.dp)
                ) {
                    if (state.suggestions.isNotEmpty()) {
                        items(state.suggestions, key = { "sug_$it" }) { suggestion ->
                            SuggestionRow(
                                text = suggestion,
                                isHistory = false,
                                onSelect = {
                                    keyboard?.hide()
                                    onSubmit(suggestion)
                                },
                                onFill = { onQueryChange(suggestion) },
                                onDelete = null
                            )
                        }
                    } else if (recentSearches.isNotEmpty()) {
                        item(key = "recent_hdr") {
                            Text(
                                text = "Recent searches",
                                style = MaterialTheme.typography.titleMedium,
                                color = ZoundTextSecondary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                        items(recentSearches, key = { "rec_$it" }) { recent ->
                            SuggestionRow(
                                text = recent,
                                isHistory = true,
                                onSelect = {
                                    keyboard?.hide()
                                    onSubmit(recent)
                                },
                                onFill = { onQueryChange(recent) },
                                onDelete = { onRemoveRecent(recent) }
                            )
                        }
                    } else {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 80.dp, start = 32.dp, end = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = ZoundCrimson,
                                    modifier = Modifier.size(48.dp)
                                )
                                Text(
                                    text = "Search YouTube Music",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = ZoundTextPrimary
                                )
                                Text(
                                    text = "Find songs, official music videos, albums, artists, and playlists.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ZoundTextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionRow(
    text: String,
    isHistory: Boolean,
    onSelect: () -> Unit,
    onFill: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isHistory) Icons.Rounded.History else Icons.Rounded.Search,
            contentDescription = null,
            tint = ZoundTextSecondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = ZoundTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (onDelete != null) {
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove",
                    tint = ZoundTextTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        IconButton(onClick = onFill, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.Rounded.NorthWest,
                contentDescription = "Fill query",
                tint = ZoundTextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SearchCollectionRow(
    item: ShelfItem,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ZoundArtwork(
            url = item.thumbnail,
            contentDescription = item.title,
            modifier = Modifier.size(52.dp),
            shape = if (item.kind == "artist") CircleShape else RoundedCornerShape(6.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = ZoundTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = item.subtitle.ifBlank { item.kind.replaceFirstChar { it.uppercase() } },
                style = MaterialTheme.typography.bodyMedium,
                color = ZoundTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = ZoundTextTertiary
        )
    }
}
