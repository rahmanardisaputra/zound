package com.woka.zound.ui.player

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.woka.zound.data.model.*
import com.woka.zound.player.PlayerUiState
import com.woka.zound.ui.components.*
import com.woka.zound.ui.theme.*

@Composable
fun ZoundMiniPlayer(
    playerState: PlayerUiState,
    isLiked: Boolean,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleLike: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = playerState.currentTrack ?: return
    val rawAccent = rememberArtworkAccentColor(track.thumbnail, fallback = ZoundSurfaceVariant)
    val surfaceTint by animateColorAsState(
        targetValue = lerp(ZoundSurfaceVariant, rawAccent, 0.55f),
        animationSpec = tween(500),
        label = "miniTint"
    )
    val progress = if (playerState.durationMs > 0L) {
        (playerState.positionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    var dragAccum by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(surfaceTint)
            .clickable(onClick = onExpand)
            .pointerInput(track.videoId) {
                detectHorizontalDragGestures(
                    onDragStart = { dragAccum = 0f },
                    onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                    onDragEnd = {
                        if (dragAccum < -90f) onSkipNext()
                        else if (dragAccum > 90f) onSkipPrevious()
                        dragAccum = 0f
                    }
                )
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ZoundArtwork(
                url = track.thumbnail,
                contentDescription = track.title,
                modifier = Modifier.size(44.dp),
                shape = RoundedCornerShape(5.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = track.displayArtist,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onToggleLike, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
                    contentDescription = "Like",
                    tint = if (isLiked) ZoundCrimsonSoft else Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(42.dp)) {
                if (playerState.isBuffering) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
        // Iconic hairline bottom progress bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(Color.White.copy(alpha = 0.16f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .fillMaxHeight()
                    .background(Color.White)
            )
        }
    }
}

private enum class PlayerSheetTab(val label: String) {
    UP_NEXT("UP NEXT"),
    LYRICS("LYRICS"),
    RELATED("RELATED")
}

@Composable
fun ZoundFullScreenPlayer(
    playerState: PlayerUiState,
    isLiked: Boolean,
    isDisliked: Boolean,
    autoplayRadio: Boolean,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleDislike: () -> Unit,
    onStartRadio: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onOpenTrackMenu: (Track) -> Unit,
    onJumpQueueIndex: (Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit,
    onToggleAutoplay: (Boolean) -> Unit,
    onSetSleepTimer: (Int?) -> Unit,
    onRetryPlayback: () -> Unit,
    onArtistClick: (String) -> Unit,
    onRelatedItemClick: (ShelfItem, Shelf) -> Unit
) {
    val track = playerState.currentTrack ?: return
    val context = LocalContext.current

    var expandedTab by remember { mutableStateOf<PlayerSheetTab?>(null) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }

    BackHandler {
        if (expandedTab != null) {
            expandedTab = null
        } else {
            onCollapse()
        }
    }

    val rawAccent = rememberArtworkAccentColor(track.thumbnail, fallback = Color(0xFF2B1018))
    val bgTop by animateColorAsState(targetValue = rawAccent, animationSpec = tween(700), label = "pTop")
    val bgMid by animateColorAsState(
        targetValue = lerp(rawAccent, ZoundBlack, 0.55f),
        animationSpec = tween(700),
        label = "pMid"
    )

    val artScale by animateFloatAsState(
        targetValue = if (playerState.isPlaying) 1.0f else 0.93f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "artScale"
    )

    // Smooth scrubbing state
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubValueMs by remember { mutableFloatStateOf(0f) }
    val durationMs = playerState.durationMs.coerceAtLeast(1L)
    val displayedPositionMs = if (isScrubbing) scrubValueMs.toLong() else playerState.positionMs

    var artDragAccum by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.0f to bgTop,
                    0.52f to bgMid,
                    1.0f to ZoundBlack
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // 1. Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onCollapse) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Collapse",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Spacer(Modifier.weight(1f))

                // Active audio quality / engine pill (subtle YTM Song/Stream indicator)
                val streamBadge = playerState.activeStream?.takeIf { it.videoId == track.videoId }?.let {
                    "${it.bitrate}k ${it.ext.uppercase()}"
                } ?: "ZOUND AUDIO"
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.34f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = streamBadge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.6.sp
                        ),
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }

                Spacer(Modifier.weight(1f))

                IconButton(onClick = { showSleepTimerSheet = true }) {
                    Icon(
                        imageVector = Icons.Rounded.Bedtime,
                        contentDescription = "Sleep timer",
                        tint = if (playerState.sleepTimerRemainingMs != null) ZoundCrimsonSoft else Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                IconButton(onClick = { onOpenTrackMenu(track) }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More",
                        tint = Color.White,
                        modifier = Modifier.size(23.dp)
                    )
                }
            }

            // 2. Centered Album Artwork (swipe left/right to change track!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 28.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .scale(artScale)
                        .shadow(24.dp, RoundedCornerShape(12.dp), ambientColor = Color.Black, spotColor = Color.Black)
                        .clip(RoundedCornerShape(12.dp))
                        .pointerInput(track.videoId) {
                            detectHorizontalDragGestures(
                                onDragStart = { artDragAccum = 0f },
                                onHorizontalDrag = { _, amt -> artDragAccum += amt },
                                onDragEnd = {
                                    if (artDragAccum < -110f) onSkipNext()
                                    else if (artDragAccum > 110f) onSkipPrevious()
                                    artDragAccum = 0f
                                }
                            )
                        }
                ) {
                    ZoundArtwork(
                        url = track.thumbnail,
                        contentDescription = track.title,
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }

            // 3. Playback error banner (if any)
            if (playerState.playbackError != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ZoundCrimsonDark.copy(alpha = 0.7f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.ErrorOutline, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = playerState.playbackError,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onRetryPlayback) {
                        Text("Retry", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // 4. Track Title & Artist
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = track.displayArtist,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(enabled = track.primaryArtistId.isNotBlank()) {
                        onCollapse()
                        onArtistClick(track.primaryArtistId)
                    }
                )
            }

            Spacer(Modifier.height(14.dp))

            // 5. Authentic YouTube Music Action Pills Row
            LazyRow(
                contentPadding = PaddingValues(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    // Combined Like | Dislike pill
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .clickable(onClick = onToggleLike)
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (isLiked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
                                contentDescription = "Like",
                                tint = if (isLiked) ZoundCrimsonSoft else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isLiked) "Liked" else "Like",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(18.dp)
                                .background(Color.White.copy(alpha = 0.22f))
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .clickable(onClick = onToggleDislike)
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isDisliked) Icons.Rounded.ThumbDown else Icons.Outlined.ThumbDown,
                                contentDescription = "Dislike",
                                tint = if (isDisliked) ZoundCrimsonSoft else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                item {
                    PlayerActionPill(Icons.AutoMirrored.Rounded.PlaylistAdd, "Save") {
                        onAddToPlaylist(track)
                    }
                }
                item {
                    PlayerActionPill(Icons.Rounded.Radio, "Radio") {
                        onStartRadio(track)
                    }
                }
                item {
                    PlayerActionPill(Icons.Rounded.Share, "Share") {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "${track.title} - ${track.displayArtist}\nhttps://music.youtube.com/watch?v=${track.videoId}"
                            )
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share song"))
                    }
                }
                if (playerState.sleepTimerRemainingMs != null) {
                    item {
                        PlayerActionPill(
                            Icons.Rounded.Bedtime,
                            formatTimeMs(playerState.sleepTimerRemainingMs)
                        ) {
                            showSleepTimerSheet = true
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // 6. Seek Bar & Timestamps
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Slider(
                    value = displayedPositionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                    onValueChange = {
                        isScrubbing = true
                        scrubValueMs = it
                    },
                    onValueChangeFinished = {
                        onSeekTo(scrubValueMs.toLong())
                        isScrubbing = false
                    },
                    valueRange = 0f..durationMs.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                    ),
                    modifier = Modifier.fillMaxWidth().height(28.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatTimeMs(displayedPositionMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Text(
                        text = formatTimeMs(playerState.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // 7. Authentic YouTube Music Transport Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleShuffle) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (playerState.shuffleEnabled) Color.White else Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(onClick = onSkipPrevious, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    if (playerState.isBuffering) {
                        CircularProgressIndicator(
                            color = ZoundBlack,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(28.dp)
                        )
                    } else {
                        Icon(
                            imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                            tint = ZoundBlack,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                IconButton(onClick = onSkipNext, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }

                IconButton(onClick = onCycleRepeat) {
                    val (repeatIcon, repeatTint) = when (playerState.repeatMode) {
                        Player.REPEAT_MODE_ONE -> Icons.Rounded.RepeatOne to Color.White
                        Player.REPEAT_MODE_ALL -> Icons.Rounded.Repeat to Color.White
                        else -> Icons.Rounded.Repeat to Color.White.copy(alpha = 0.5f)
                    }
                    Icon(
                        imageVector = repeatIcon,
                        contentDescription = "Repeat",
                        tint = repeatTint,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // 8. Signature YouTube Music Bottom 3-Tab Bar (UP NEXT | LYRICS | RELATED)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                    .background(Color.Black.copy(alpha = 0.34f))
                    .padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                PlayerSheetTab.entries.forEach { tab ->
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        ),
                        color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { expandedTab = tab }
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Expandable 3-Tab Sheet Overlay (UP NEXT | LYRICS | RELATED)
        AnimatedVisibility(
            visible = expandedTab != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(tween(220)),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(tween(180))
        ) {
            val activeTab = expandedTab ?: PlayerSheetTab.UP_NEXT
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(lerp(bgTop, ZoundBlack, 0.72f))
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Compact playing header (exact YouTube Music sheet behavior!)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expandedTab = null }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ZoundArtwork(
                        url = track.thumbnail,
                        contentDescription = track.title,
                        modifier = Modifier.size(46.dp),
                        shape = RoundedCornerShape(5.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = track.displayArtist,
                            style = MaterialTheme.typography.bodySmall,
                            color = ZoundTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onTogglePlayPause) {
                        Icon(
                            imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(onClick = { expandedTab = null }) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Close drawer",
                            tint = Color.White
                        )
                    }
                }

                // 3-Tab selector with white underline indicator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    PlayerSheetTab.entries.forEach { tab ->
                        val selected = tab == activeTab
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { expandedTab = tab }
                                .padding(top = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.7.sp
                                ),
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.52f)
                            )
                            Spacer(Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .background(if (selected) Color.White else ZoundDivider)
                            )
                        }
                    }
                }

                // Tab Body
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    when (activeTab) {
                        PlayerSheetTab.UP_NEXT -> UpNextTabContent(
                            playerState = playerState,
                            autoplayRadio = autoplayRadio,
                            onToggleAutoplay = onToggleAutoplay,
                            onJumpToIndex = onJumpQueueIndex,
                            onRemoveIndex = onRemoveQueueIndex
                        )

                        PlayerSheetTab.LYRICS -> LyricsTabContent(
                            lyrics = playerState.lyrics,
                            loading = playerState.lyricsLoading,
                            positionMs = playerState.positionMs,
                            onSeekTo = onSeekTo
                        )

                        PlayerSheetTab.RELATED -> RelatedTabContent(
                            related = playerState.related,
                            loading = playerState.relatedLoading,
                            currentVideoId = track.videoId,
                            isPlaying = playerState.isPlaying,
                            onItemClick = { item, shelf ->
                                if (item.kind != "song" && item.kind != "video") {
                                    expandedTab = null
                                    onCollapse()
                                }
                                onRelatedItemClick(item, shelf)
                            },
                            onTrackMoreClick = onOpenTrackMenu
                        )
                    }
                }
            }
        }
    }

    if (showSleepTimerSheet) {
        SleepTimerDialog(
            remainingMs = playerState.sleepTimerRemainingMs,
            onDismiss = { showSleepTimerSheet = false },
            onSelectMinutes = { mins ->
                onSetSleepTimer(mins)
                showSleepTimerSheet = false
            }
        )
    }
}

@Composable
private fun PlayerActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White)
    }
}

@Composable
private fun UpNextTabContent(
    playerState: PlayerUiState,
    autoplayRadio: Boolean,
    onToggleAutoplay: (Boolean) -> Unit,
    onJumpToIndex: (Int) -> Unit,
    onRemoveIndex: (Int) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        item(key = "queue_hdr") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Playing from",
                        style = MaterialTheme.typography.labelSmall,
                        color = ZoundTextSecondary
                    )
                    Text(
                        text = playerState.queueTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Autoplay", style = MaterialTheme.typography.labelMedium, color = ZoundTextSecondary)
                    Spacer(Modifier.width(6.dp))
                    Switch(
                        checked = autoplayRadio,
                        onCheckedChange = onToggleAutoplay,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = ZoundCrimson
                        )
                    )
                }
            }
        }

        items(playerState.queue.size, key = { "q_${playerState.queue[it].videoId}_$it" }) { idx ->
            val item = playerState.queue[idx]
            val isCurrent = idx == playerState.currentIndex
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isCurrent) Color.White.copy(alpha = 0.09f) else Color.Transparent)
                    .clickable { onJumpToIndex(idx) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(48.dp)) {
                    ZoundArtwork(
                        url = item.thumbnail,
                        contentDescription = item.title,
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(5.dp)
                    )
                    if (isCurrent) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (playerState.isPlaying) {
                                PlayingEqualizerBars(barColor = Color.White)
                            } else {
                                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White)
                            }
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.9f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.displayArtist}${if (item.duration.isNotBlank()) " • ${item.duration}" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = ZoundTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!isCurrent) {
                    IconButton(onClick = { onRemoveIndex(idx) }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Remove",
                            tint = ZoundTextTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsTabContent(
    lyrics: LyricsData,
    loading: Boolean,
    positionMs: Long,
    onSeekTo: (Long) -> Unit
) {
    when {
        loading -> {
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
            }
        }

        lyrics.isEmpty -> {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.Lyrics, null, tint = ZoundTextTertiary, modifier = Modifier.size(44.dp))
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Lyrics aren't available for this track",
                    style = MaterialTheme.typography.titleMedium,
                    color = ZoundTextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }

        lyrics.hasTimestamps && lyrics.lines.isNotEmpty() -> {
            val activeIndex = remember(positionMs, lyrics.lines) {
                lyrics.lines.indexOfLast { positionMs >= it.startMs }.coerceAtLeast(0)
            }
            val listState = rememberLazyListState()
            LaunchedEffect(activeIndex) {
                if (activeIndex >= 0) {
                    runCatching { listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0)) }
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(lyrics.lines.size, key = { "ly_$it" }) { idx ->
                    val line = lyrics.lines[idx]
                    val isActive = idx == activeIndex
                    Text(
                        text = line.text.ifBlank { "♪" },
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = if (isActive) 22.sp else 19.sp,
                            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                            lineHeight = 30.sp
                        ),
                        color = if (isActive) Color.White else Color.White.copy(alpha = 0.42f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSeekTo(line.startMs) }
                            .padding(vertical = 2.dp)
                    )
                }
                if (lyrics.source.isNotBlank()) {
                    item {
                        Text(
                            text = lyrics.source,
                            style = MaterialTheme.typography.bodySmall,
                            color = ZoundTextSecondary,
                            modifier = Modifier.padding(top = 16.dp)
                        )
                    }
                }
            }
        }

        else -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 22.dp)
            ) {
                Text(
                    text = lyrics.plainText,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Medium,
                        lineHeight = 32.sp
                    ),
                    color = Color.White.copy(alpha = 0.92f)
                )
                if (lyrics.source.isNotBlank()) {
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = lyrics.source,
                        style = MaterialTheme.typography.bodySmall,
                        color = ZoundTextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun RelatedTabContent(
    related: RelatedData,
    loading: Boolean,
    currentVideoId: String?,
    isPlaying: Boolean,
    onItemClick: (ShelfItem, Shelf) -> Unit,
    onTrackMoreClick: (Track) -> Unit
) {
    when {
        loading -> {
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
            }
        }

        related.shelves.isEmpty() && related.about.isBlank() -> {
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                Text("No related recommendations found", color = ZoundTextSecondary)
            }
        }

        else -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(related.shelves, key = { "rel_${it.title}_${it.items.size}" }) { shelf ->
                    ShelfSection(
                        shelf = shelf,
                        currentVideoId = currentVideoId,
                        isPlaying = isPlaying,
                        onItemClick = onItemClick,
                        onTrackMoreClick = onTrackMoreClick
                    )
                }
                if (related.about.isNotBlank()) {
                    item(key = "rel_about") {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp)) {
                            Text("About the artist", style = MaterialTheme.typography.titleLarge, color = Color.White)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = related.about,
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

@Composable
private fun SleepTimerDialog(
    remainingMs: Long?,
    onDismiss: () -> Unit,
    onSelectMinutes: (Int?) -> Unit
) {
    val presets = listOf(5, 15, 30, 45, 60)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ZoundSurfaceHigh,
        title = { Text("Sleep timer", color = Color.White) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (remainingMs != null) {
                    Text(
                        text = "Active: ${formatTimeMs(remainingMs)} remaining",
                        style = MaterialTheme.typography.bodySmall,
                        color = ZoundCrimsonSoft,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                presets.forEach { mins ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectMinutes(mins) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Timer, null, tint = ZoundTextSecondary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("$mins minutes", style = MaterialTheme.typography.bodyLarge, color = Color.White)
                    }
                }
                if (remainingMs != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectMinutes(null) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.TimerOff, null, tint = ZoundCrimsonSoft, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("Turn off timer", style = MaterialTheme.typography.bodyLarge, color = ZoundCrimsonSoft)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = ZoundTextSecondary)
            }
        }
    )
}
