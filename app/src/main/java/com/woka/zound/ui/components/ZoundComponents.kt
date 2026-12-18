package com.woka.zound.ui.components

import android.content.Intent
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.woka.zound.R
import com.woka.zound.data.model.*
import com.woka.zound.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ZoundTopBar(
    title: String? = null,
    account: AccountInfo = AccountInfo(),
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (title == null) {
            // Iconic YouTube Music-style Zound brand header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_zound_logo),
                    contentDescription = "Zound Logo",
                    modifier = Modifier.size(30.dp)
                )
                Text(
                    text = "Zound",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.6).sp
                    ),
                    color = ZoundTextPrimary
                )
            }
        } else {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = ZoundTextPrimary
            )
        }

        Spacer(Modifier.weight(1f))

        IconButton(onClick = onSearchClick) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = "Search",
                tint = ZoundTextPrimary,
                modifier = Modifier.size(25.dp)
            )
        }

        Spacer(Modifier.width(2.dp))

        Box(
            modifier = Modifier
                .size(33.dp)
                .clip(CircleShape)
                .then(
                    if (account.loggedIn) {
                        Modifier.border(1.5.dp, Color(0xFF00E676), CircleShape)
                    } else Modifier
                )
                .background(
                    Brush.linearGradient(
                        listOf(ZoundCrimson, Color(0xFF7B1FA2))
                    )
                )
                .clickable(onClick = onSettingsClick),
            contentAlignment = Alignment.Center
        ) {
            if (account.loggedIn && account.accountPhotoUrl.isNotBlank()) {
                AsyncImage(
                    model = account.accountPhotoUrl,
                    contentDescription = account.accountName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                )
            } else {
                val initial = account.accountName.firstOrNull()?.uppercase() ?: "Z"
                Text(
                    text = initial,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = Color.White
                )
            }
        }
    }
}

@Composable
fun ZoundArtwork(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(6.dp),
    contentScale: ContentScale = ContentScale.Crop
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(ZoundSurfaceElevated),
        contentAlignment = Alignment.Center
    ) {
        if (url.isBlank()) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = ZoundTextTertiary,
                modifier = Modifier.size(24.dp)
            )
        } else {
            AsyncImage(
                model = url,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun PlayingEqualizerBars(
    modifier: Modifier = Modifier,
    barColor: Color = Color.White
) {
    val infiniteTransition = rememberInfiniteTransition(label = "eq")
    val h1 by infiniteTransition.animateFloat(
        initialValue = 0.25f, targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b1"
    )
    val h2 by infiniteTransition.animateFloat(
        initialValue = 0.9f, targetValue = 0.2f,
        animationSpec = infiniteRepeatable(tween(340, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b2"
    )
    val h3 by infiniteTransition.animateFloat(
        initialValue = 0.4f, targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b3"
    )
    Row(
        modifier = modifier.height(16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        listOf(h1, h2, h3).forEach { frac ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight(frac)
                    .clip(RoundedCornerShape(2.dp))
                    .background(barColor)
            )
        }
    }
}

@Composable
fun TrackRow(
    track: Track,
    isPlayingCurrent: Boolean,
    isActiveTrack: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    indexNumber: Int? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (indexNumber != null) {
            Box(
                modifier = Modifier.width(28.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (isActiveTrack && isPlayingCurrent) {
                    PlayingEqualizerBars(barColor = ZoundCrimson)
                } else {
                    Text(
                        text = indexNumber.toString(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isActiveTrack) ZoundCrimson else ZoundTextSecondary
                    )
                }
            }
        } else {
            Box(modifier = Modifier.size(50.dp)) {
                ZoundArtwork(
                    url = track.thumbnail,
                    contentDescription = track.title,
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(5.dp)
                )
                if (isActiveTrack) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isPlayingCurrent) {
                            PlayingEqualizerBars(barColor = Color.White)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isActiveTrack) ZoundCrimsonSoft else ZoundTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (track.isExplicit) {
                    Box(
                        modifier = Modifier
                            .padding(end = 5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(ZoundTextSecondary.copy(alpha = 0.25f))
                            .padding(horizontal = 4.dp, vertical = 0.5.dp)
                    ) {
                        Text(
                            text = "E",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = ZoundTextSecondary
                        )
                    }
                }
                val subtitle = buildString {
                    append(track.displayArtist)
                    if (track.duration.isNotBlank()) {
                        append(" • ")
                        append(track.duration)
                    } else if (track.views.isNotBlank()) {
                        append(" • ")
                        append(track.views)
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ZoundTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        IconButton(onClick = onMoreClick, modifier = Modifier.size(38.dp)) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "More options",
                tint = ZoundTextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun ShelfSection(
    shelf: Shelf,
    currentVideoId: String?,
    isPlaying: Boolean,
    onItemClick: (ShelfItem, Shelf) -> Unit,
    onTrackMoreClick: (Track) -> Unit,
    onPlayAllShelf: ((List<Track>, String) -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 20.dp)) {
        // Section header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = shelf.title,
                style = MaterialTheme.typography.headlineSmall,
                color = ZoundTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (shelf.layout == "quick_picks" && onPlayAllShelf != null) {
                val tracks = remember(shelf.items) {
                    shelf.items.filter { it.videoId.isNotBlank() }.map { it.toTrack() }
                }
                if (tracks.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { onPlayAllShelf(tracks, shelf.title) },
                        shape = CircleShape,
                        border = androidx.compose.foundation.BorderStroke(1.dp, ZoundChipBorder),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text(
                            text = "Play all",
                            style = MaterialTheme.typography.labelMedium,
                            color = ZoundTextPrimary
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        when (shelf.layout) {
            "quick_picks" -> {
                // Iconic YouTube Music 4-row horizontally scrollable song grid!
                val columns = remember(shelf.items) { shelf.items.chunked(4) }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(columns) { colItems ->
                        Column(
                            modifier = Modifier.width(316.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            colItems.forEach { item ->
                                val track = item.toTrack()
                                QuickPickCompactRow(
                                    item = item,
                                    isActive = currentVideoId != null && item.videoId == currentVideoId,
                                    isPlaying = isPlaying,
                                    onClick = { onItemClick(item, shelf) },
                                    onMoreClick = {
                                        if (item.videoId.isNotBlank()) onTrackMoreClick(track)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            "carousel_wide" -> {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(shelf.items) { item ->
                        WideMediaCard(
                            item = item,
                            onClick = { onItemClick(item, shelf) },
                            onMoreClick = {
                                if (item.videoId.isNotBlank()) onTrackMoreClick(item.toTrack())
                            }
                        )
                    }
                }
            }

            "carousel_artist" -> {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(shelf.items) { item ->
                        ArtistCircleCard(
                            item = item,
                            onClick = { onItemClick(item, shelf) }
                        )
                    }
                }
            }

            else -> {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(shelf.items) { item ->
                        SquareMediaCard(
                            item = item,
                            onClick = { onItemClick(item, shelf) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPickCompactRow(
    item: ShelfItem,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(50.dp)) {
            ZoundArtwork(
                url = item.thumbnail,
                contentDescription = item.title,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(5.dp)
            )
            if (isActive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isPlaying) {
                        PlayingEqualizerBars(barColor = Color.White)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isActive) ZoundCrimsonSoft else ZoundTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = item.subtitle.ifBlank { item.artistText },
                style = MaterialTheme.typography.bodyMedium,
                color = ZoundTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onMoreClick, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "More",
                tint = ZoundTextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun SquareMediaCard(
    item: ShelfItem,
    onClick: () -> Unit,
    width: Dp = 152.dp
) {
    Column(
        modifier = Modifier
            .width(width)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.size(width)) {
            ZoundArtwork(
                url = item.thumbnail,
                contentDescription = item.title,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(6.dp)
            )
            if (item.kind == "song" || item.kind == "video") {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = ZoundTextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (item.subtitle.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = ZoundTextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun WideMediaCard(
    item: ShelfItem,
    onClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(236.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .width(236.dp)
                .height(132.dp)
        ) {
            ZoundArtwork(
                url = item.thumbnail,
                contentDescription = item.title,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(6.dp)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
            if (item.duration.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.78f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = item.duration,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = ZoundTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.subtitle.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = ZoundTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onMoreClick, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More",
                    tint = ZoundTextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun ArtistCircleCard(
    item: ShelfItem,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(136.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ZoundArtwork(
            url = item.thumbnail,
            contentDescription = item.title,
            modifier = Modifier.size(132.dp),
            shape = CircleShape
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = ZoundTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (item.subtitle.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = ZoundTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ShimmerFeedPlaceholder() {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shift"
    )
    val brush = Brush.linearGradient(
        colors = listOf(ZoundShimmerBase, ZoundShimmerHighlight, ZoundShimmerBase),
        start = Offset(shift - 350f, 0f),
        end = Offset(shift, 220f)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Mood chip row
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(5) {
                Box(
                    Modifier
                        .width(74.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(brush)
                )
            }
        }
        // Quick picks shimmer
        Box(Modifier.width(140.dp).height(22.dp).clip(RoundedCornerShape(4.dp)).background(brush))
        repeat(4) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(50.dp).clip(RoundedCornerShape(5.dp)).background(brush))
                Spacer(Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.width(180.dp).height(14.dp).clip(RoundedCornerShape(4.dp)).background(brush))
                    Box(Modifier.width(120.dp).height(12.dp).clip(RoundedCornerShape(4.dp)).background(brush))
                }
            }
        }
        // Square cards shimmer
        Box(Modifier.width(170.dp).height(22.dp).clip(RoundedCornerShape(4.dp)).background(brush))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(3) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(148.dp).clip(RoundedCornerShape(6.dp)).background(brush))
                    Box(Modifier.width(120.dp).height(13.dp).clip(RoundedCornerShape(4.dp)).background(brush))
                }
            }
        }
    }
}

@Composable
fun ErrorStateCard(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.CloudOff,
            contentDescription = null,
            tint = ZoundTextSecondary,
            modifier = Modifier.size(46.dp)
        )
        Text(
            text = "Couldn't load music",
            style = MaterialTheme.typography.titleLarge,
            color = ZoundTextPrimary
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = ZoundTextSecondary
        )
        Button(
            onClick = onRetry,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = ZoundBlack
            )
        ) {
            Text("Retry", fontWeight = FontWeight.Bold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackActionSheet(
    track: Track,
    isLiked: Boolean,
    onDismiss: () -> Unit,
    onStartRadio: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleLike: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onGoToArtist: ((String) -> Unit)? = null,
    onGoToAlbum: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ZoundSurfaceVariant,
        contentColor = ZoundTextPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = ZoundTextTertiary) }
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ZoundArtwork(
                    url = track.thumbnail,
                    contentDescription = track.title,
                    modifier = Modifier.size(52.dp),
                    shape = RoundedCornerShape(6.dp)
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = ZoundTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.displayArtist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ZoundTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(color = ZoundDivider, modifier = Modifier.padding(vertical = 8.dp))

            SheetActionRow(Icons.Rounded.Radio, "Start radio") {
                onDismiss(); onStartRadio()
            }
            SheetActionRow(Icons.Rounded.QueuePlayNext, "Play next") {
                onDismiss(); onPlayNext()
            }
            SheetActionRow(Icons.AutoMirrored.Rounded.QueueMusic, "Add to queue") {
                onDismiss(); onAddToQueue()
            }
            SheetActionRow(
                icon = if (isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                label = if (isLiked) "Remove from Liked Music" else "Add to Liked Music",
                tint = if (isLiked) ZoundCrimson else ZoundTextPrimary
            ) {
                onDismiss(); onToggleLike()
            }
            SheetActionRow(Icons.AutoMirrored.Rounded.PlaylistAdd, "Save to playlist") {
                onDismiss(); onAddToPlaylist()
            }
            if (track.primaryArtistId.isNotBlank() && onGoToArtist != null) {
                SheetActionRow(Icons.Rounded.Person, "Go to artist") {
                    onDismiss(); onGoToArtist(track.primaryArtistId)
                }
            }
            if (track.album.id.isNotBlank() && onGoToAlbum != null) {
                SheetActionRow(Icons.Rounded.Album, "Go to album") {
                    onDismiss(); onGoToAlbum(track.album.id)
                }
            }
            SheetActionRow(Icons.Rounded.Share, "Share") {
                onDismiss()
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(
                        Intent.EXTRA_TEXT,
                        "${track.title} - ${track.displayArtist}\nhttps://music.youtube.com/watch?v=${track.videoId}"
                    )
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share via"))
            }
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    label: String,
    tint: Color = ZoundTextPrimary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(18.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = ZoundTextPrimary)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(
    track: Track,
    playlists: List<LocalPlaylist>,
    cloudPlaylists: List<CloudPlaylist> = emptyList(),
    isLoggedIn: Boolean = false,
    onDismiss: () -> Unit,
    onSelectPlaylist: (LocalPlaylist) -> Unit,
    onSelectCloudPlaylist: (CloudPlaylist) -> Unit = {},
    onCreatePlaylist: (String) -> Unit
) {
    var showNewDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ZoundSurfaceVariant,
        contentColor = ZoundTextPrimary
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 20.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Save to playlist",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { showNewDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (isLoggedIn) "New YTM playlist" else "New playlist",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            HorizontalDivider(color = ZoundDivider, modifier = Modifier.padding(vertical = 6.dp))

            val editableCloud = remember(cloudPlaylists) { cloudPlaylists.filter { it.owned } }
            if (editableCloud.isEmpty() && playlists.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No playlists yet. Tap '+ New playlist' to create one.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ZoundTextSecondary
                    )
                }
            } else {
                editableCloud.forEach { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectCloudPlaylist(pl)
                                onDismiss()
                            }
                            .padding(horizontal = 20.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ZoundArtwork(
                            url = pl.thumbnail,
                            contentDescription = pl.title,
                            modifier = Modifier.size(46.dp),
                            shape = RoundedCornerShape(6.dp)
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pl.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = buildString {
                                    append("YouTube Music")
                                    if (pl.count.isNotBlank()) append(" • ${pl.count} songs")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = ZoundTextSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.CloudDone,
                            contentDescription = "Synced",
                            tint = Color(0xFF69F0AE),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                playlists.forEach { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectPlaylist(pl)
                                onDismiss()
                            }
                            .padding(horizontal = 20.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ZoundArtwork(
                            url = pl.tracks.firstOrNull()?.thumbnail.orEmpty(),
                            contentDescription = pl.name,
                            modifier = Modifier.size(46.dp),
                            shape = RoundedCornerShape(6.dp)
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pl.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "Local • ${pl.tracks.size} songs",
                                style = MaterialTheme.typography.bodySmall,
                                color = ZoundTextSecondary
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewDialog) {
        CreatePlaylistDialog(
            onDismiss = { showNewDialog = false },
            onCreate = { name ->
                onCreatePlaylist(name)
                showNewDialog = false
                onDismiss()
            }
        )
    }
}

@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ZoundSurfaceHigh,
        title = { Text("New playlist", color = ZoundTextPrimary) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("Playlist title", color = ZoundTextSecondary) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.White,
                    unfocusedBorderColor = ZoundChipBorder,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = ZoundCrimson
                )
            )
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onCreate(name.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = ZoundBlack),
                shape = CircleShape
            ) {
                Text("Create", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = ZoundTextSecondary)
            }
        }
    )
}

@Composable
fun rememberArtworkAccentColor(imageUrl: String?, fallback: Color = Color(0xFF3A121C)): Color {
    val context = LocalContext.current
    var accent by remember { mutableStateOf(fallback) }

    LaunchedEffect(imageUrl) {
        if (imageUrl.isNullOrBlank()) {
            accent = fallback
            return@LaunchedEffect
        }
        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val loader = ImageLoader(context)
                val req = ImageRequest.Builder(context)
                    .data(imageUrl)
                    .allowHardware(false)
                    .size(128)
                    .build()
                val res = loader.execute(req)
                if (res is SuccessResult) {
                    val bmp = res.image.toBitmap()
                    val palette = Palette.from(bmp).generate()
                    val rgb = palette.darkVibrantSwatch?.rgb
                        ?: palette.vibrantSwatch?.rgb
                        ?: palette.darkMutedSwatch?.rgb
                        ?: palette.dominantSwatch?.rgb
                    rgb?.let { darkenForPlayer(Color(it)) }
                } else null
            }.getOrNull()
        }
        if (extracted != null) accent = extracted
    }
    return accent
}

private fun darkenForPlayer(color: Color): Color {
    // Keep rich chromatic hue while clamping brightness so white text stays crisp
    val factor = 0.58f
    return Color(
        red = (color.red * factor).coerceIn(0.06f, 0.45f),
        green = (color.green * factor).coerceIn(0.06f, 0.40f),
        blue = (color.blue * factor).coerceIn(0.08f, 0.48f),
        alpha = 1f
    )
}

fun formatTimeMs(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%d:%02d", minutes, seconds)
    }
}
