package com.woka.zound.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.woka.zound.data.local.LibraryStore
import com.woka.zound.data.model.*
import com.woka.zound.data.python.ZoundPythonClient
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await

data class PlayerUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val queueTitle: String = "Queue",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val playbackError: String? = null,
    val activeStream: StreamInfo? = null,
    val lyrics: LyricsData = LyricsData(),
    val lyricsLoading: Boolean = false,
    val related: RelatedData = RelatedData(),
    val relatedLoading: Boolean = false,
    val sleepTimerRemainingMs: Long? = null,
    val isPlayerExpanded: Boolean = false
)

class ZoundPlayerController(
    private val context: Context,
    private val pythonClient: ZoundPythonClient,
    private val libraryStore: LibraryStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controller: MediaController? = null
    private val trackMap = LinkedHashMap<String, Track>()
    private var watchJob: Job? = null
    private var preResolveJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var lastLoadedMetadataVideoId: String? = null

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    init {
        connectController()
        startPositionTicker()
        observeActiveStream()
    }

    private fun observeActiveStream() {
        scope.launch {
            ActiveStreamTracker.activeStream.collect { stream ->
                _state.update { it.copy(activeStream = stream) }
            }
        }
        scope.launch {
            ActiveStreamTracker.lastResolveError.collect { err ->
                if (!err.isNullOrBlank()) {
                    _state.update { it.copy(playbackError = err) }
                }
            }
        }
        scope.launch {
            ActiveStreamTracker.hlsUpgradeRequest.collect { stream ->
                if (stream != null) {
                    ActiveStreamTracker.clearHlsUpgradeRequest()
                    upgradeCurrentItemToHls(stream)
                }
            }
        }
    }

    private fun upgradeCurrentItemToHls(stream: StreamInfo) {
        val mc = controller ?: return
        val idx = mc.currentMediaItemIndex
        if (idx < 0 || idx >= mc.mediaItemCount) return
        val current = mc.getMediaItemAt(idx)
        if (current.mediaId != stream.videoId) return

        val hlsItem = current.buildUpon()
            .setUri(Uri.parse(stream.url))
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .build()
        _state.update { it.copy(playbackError = null, isBuffering = true) }
        mc.replaceMediaItem(idx, hlsItem)
        mc.prepare()
        mc.play()
    }

    private fun connectController() {
        scope.launch {
            try {
                val token = SessionToken(
                    context.applicationContext,
                    ComponentName(context.applicationContext, ZoundPlaybackService::class.java)
                )
                val mc = MediaController.Builder(context.applicationContext, token)
                    .buildAsync()
                    .await()
                controller = mc
                mc.addListener(playerListener)
                syncFromPlayer(mc)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to connect MediaController", e)
            }
        }
    }

    private suspend fun awaitController(): MediaController? {
        controller?.let { return it }
        return try {
            val token = SessionToken(
                context.applicationContext,
                ComponentName(context.applicationContext, ZoundPlaybackService::class.java)
            )
            val mc = MediaController.Builder(context.applicationContext, token)
                .buildAsync()
                .await()
            controller = mc
            mc.addListener(playerListener)
            mc
        } catch (e: Exception) {
            Log.e(TAG, "Failed to await MediaController", e)
            null
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val mc = controller ?: return
            _state.update {
                it.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = mc.duration.coerceAtLeast(0L),
                    bufferedPositionMs = mc.bufferedPosition.coerceAtLeast(0L)
                )
            }
            if (playbackState == Player.STATE_READY) {
                _state.update { it.copy(playbackError = null) }
                preResolveNextTrack()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val mc = controller ?: return
            syncFromPlayer(mc)
            val current = _state.value.currentTrack
            if (current != null) {
                libraryStore.recordHistory(current)
                syncTrackHistoryToCloud(current.videoId)
                loadWatchMetaIfNeeded(current, appendRadioIfSingle = false)
                preResolveNextTrack()
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _state.update { it.copy(repeatMode = repeatMode) }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (ActiveStreamTracker.hlsUpgradeRequest.value != null ||
                error.cause is HlsUpgradeRequiredException ||
                error.cause?.cause is HlsUpgradeRequiredException
            ) {
                // Seamless HLS handoff in progress; do not flash an error banner
                return
            }
            Log.e(TAG, "ExoPlayer error", error)
            val detail = ActiveStreamTracker.lastResolveError.value
                ?: error.localizedMessage
                ?: "Playback failed"
            _state.update { it.copy(playbackError = detail, isBuffering = false) }
        }
    }

    private fun startPositionTicker() {
        scope.launch {
            while (isActive) {
                val mc = controller
                if (mc != null && (mc.isPlaying || mc.playbackState == Player.STATE_BUFFERING)) {
                    val dur = mc.duration.takeIf { it > 0 }
                        ?: ((_state.value.currentTrack?.durationSeconds ?: 0) * 1000L)
                    _state.update {
                        it.copy(
                            positionMs = mc.currentPosition.coerceAtLeast(0L),
                            durationMs = dur.coerceAtLeast(0L),
                            bufferedPositionMs = mc.bufferedPosition.coerceAtLeast(0L)
                        )
                    }
                }
                delay(300L)
            }
        }
    }

    private fun syncFromPlayer(mc: MediaController) {
        val count = mc.mediaItemCount
        val idx = mc.currentMediaItemIndex.takeIf { it in 0 until count } ?: -1
        val queue = buildList {
            for (i in 0 until count) {
                val item = mc.getMediaItemAt(i)
                add(mediaItemToTrack(item))
            }
        }
        val current = queue.getOrNull(idx)
        val dur = mc.duration.takeIf { it > 0 }
            ?: ((current?.durationSeconds ?: 0) * 1000L)
        _state.update {
            it.copy(
                queue = queue,
                currentIndex = idx,
                currentTrack = current,
                isPlaying = mc.isPlaying,
                isBuffering = mc.playbackState == Player.STATE_BUFFERING,
                positionMs = mc.currentPosition.coerceAtLeast(0L),
                durationMs = dur.coerceAtLeast(0L),
                bufferedPositionMs = mc.bufferedPosition.coerceAtLeast(0L),
                shuffleEnabled = mc.shuffleModeEnabled,
                repeatMode = mc.repeatMode
            )
        }
    }

    fun playTrack(
        track: Track,
        queue: List<Track> = listOf(track),
        startIndex: Int = 0,
        queueTitle: String = "Up Next",
        startRadioIfSingle: Boolean = true,
        expandPlayer: Boolean = false
    ) {
        scope.launch {
            val mc = awaitController() ?: return@launch
            val safeQueue = if (queue.isEmpty()) listOf(track) else queue
            val safeIndex = startIndex.coerceIn(0, safeQueue.lastIndex)

            safeQueue.forEach { trackMap[it.videoId] = it }
            val mediaItems = safeQueue.map { trackToMediaItem(it) }

            _state.update {
                it.copy(
                    currentTrack = safeQueue[safeIndex],
                    queue = safeQueue,
                    currentIndex = safeIndex,
                    queueTitle = queueTitle,
                    isBuffering = true,
                    playbackError = null,
                    positionMs = 0L,
                    durationMs = (safeQueue[safeIndex].durationSeconds * 1000L),
                    isPlayerExpanded = expandPlayer || it.isPlayerExpanded
                )
            }

            mc.setMediaItems(mediaItems, safeIndex, 0L)
            mc.prepare()
            mc.play()
            libraryStore.recordHistory(safeQueue[safeIndex])
            syncTrackHistoryToCloud(safeQueue[safeIndex].videoId)

            val shouldAutoRadio = startRadioIfSingle &&
                safeQueue.size == 1 &&
                libraryStore.state.value.autoplayRadio
            loadWatchMetaIfNeeded(safeQueue[safeIndex], appendRadioIfSingle = shouldAutoRadio)
        }
    }

    fun startRadio(track: Track) {
        scope.launch {
            playTrack(
                track = track,
                queue = listOf(track),
                startIndex = 0,
                queueTitle = "${track.title} Radio",
                startRadioIfSingle = true,
                expandPlayer = true
            )
        }
    }

    fun playNext(track: Track) {
        scope.launch {
            val mc = awaitController() ?: return@launch
            trackMap[track.videoId] = track
            if (mc.mediaItemCount == 0) {
                playTrack(track)
                return@launch
            }
            val insertAt = (mc.currentMediaItemIndex + 1).coerceAtMost(mc.mediaItemCount)
            mc.addMediaItem(insertAt, trackToMediaItem(track))
            syncFromPlayer(mc)
        }
    }

    fun addToQueue(track: Track) {
        scope.launch {
            val mc = awaitController() ?: return@launch
            trackMap[track.videoId] = track
            if (mc.mediaItemCount == 0) {
                playTrack(track)
                return@launch
            }
            mc.addMediaItem(trackToMediaItem(track))
            syncFromPlayer(mc)
        }
    }

    fun jumpToQueueIndex(index: Int) {
        val mc = controller ?: return
        if (index in 0 until mc.mediaItemCount) {
            mc.seekTo(index, 0L)
            mc.play()
        }
    }

    fun removeFromQueue(index: Int) {
        val mc = controller ?: return
        if (index in 0 until mc.mediaItemCount && index != mc.currentMediaItemIndex) {
            mc.removeMediaItem(index)
            syncFromPlayer(mc)
        }
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.isPlaying) {
            mc.pause()
        } else {
            if (mc.playbackState == Player.STATE_IDLE || mc.playbackState == Player.STATE_ENDED) {
                mc.prepare()
            }
            mc.play()
        }
    }

    fun skipNext() {
        val mc = controller ?: return
        if (mc.hasNextMediaItem()) {
            mc.seekToNextMediaItem()
            mc.play()
        }
    }

    fun skipPrevious() {
        val mc = controller ?: return
        if (mc.currentPosition > 3500L) {
            mc.seekTo(0L)
        } else if (mc.hasPreviousMediaItem()) {
            mc.seekToPreviousMediaItem()
            mc.play()
        } else {
            mc.seekTo(0L)
        }
    }

    fun seekTo(positionMs: Long) {
        val mc = controller ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        mc.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
    }

    fun toggleShuffle() {
        val mc = controller ?: return
        mc.shuffleModeEnabled = !mc.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val mc = controller ?: return
        mc.repeatMode = when (mc.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun retryCurrent() {
        val mc = controller ?: return
        _state.update { it.copy(playbackError = null, isBuffering = true) }
        mc.prepare()
        mc.play()
    }

    fun setPlayerExpanded(expanded: Boolean) {
        _state.update { it.copy(isPlayerExpanded = expanded) }
    }

    fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _state.update { it.copy(sleepTimerRemainingMs = null) }
            return
        }
        val endTime = System.currentTimeMillis() + minutes * 60_000L
        sleepTimerJob = scope.launch {
            while (isActive) {
                val rem = endTime - System.currentTimeMillis()
                if (rem <= 0L) {
                    controller?.pause()
                    _state.update { it.copy(sleepTimerRemainingMs = null) }
                    break
                }
                _state.update { it.copy(sleepTimerRemainingMs = rem) }
                delay(1000L)
            }
        }
    }

    private fun loadWatchMetaIfNeeded(track: Track, appendRadioIfSingle: Boolean) {
        if (lastLoadedMetadataVideoId == track.videoId && !appendRadioIfSingle) return
        lastLoadedMetadataVideoId = track.videoId
        watchJob?.cancel()
        watchJob = scope.launch {
            _state.update {
                it.copy(
                    lyrics = LyricsData(),
                    lyricsLoading = true,
                    related = RelatedData(),
                    relatedLoading = true
                )
            }
            try {
                val watch = pythonClient.getWatchPlaylist(
                    videoId = track.videoId,
                    playlistId = track.playlistId,
                    radio = true,
                    limit = 22
                )

                // Populate Up Next radio queue if started from a single track
                if (appendRadioIfSingle && watch.tracks.size > 1) {
                    val mc = controller
                    if (mc != null) {
                        val existingIds = buildSet {
                            for (i in 0 until mc.mediaItemCount) {
                                add(mc.getMediaItemAt(i).mediaId)
                            }
                        }
                        val extraTracks = watch.tracks.filter { it.videoId !in existingIds }
                        if (extraTracks.isNotEmpty()) {
                            extraTracks.forEach { trackMap[it.videoId] = it }
                            mc.addMediaItems(extraTracks.map { trackToMediaItem(it) })
                            syncFromPlayer(mc)
                            preResolveNextTrack()
                        }
                    }
                }

                // Fetch lyrics and related in parallel
                val lyricsDeferred = async {
                    if (watch.lyricsBrowseId.isNotBlank()) {
                        runCatching { pythonClient.getLyrics(watch.lyricsBrowseId) }
                            .getOrDefault(LyricsData())
                    } else LyricsData()
                }
                val relatedDeferred = async {
                    if (watch.relatedBrowseId.isNotBlank()) {
                        runCatching { pythonClient.getSongRelated(watch.relatedBrowseId) }
                            .getOrDefault(RelatedData())
                    } else RelatedData()
                }

                val lyrics = lyricsDeferred.await()
                _state.update { it.copy(lyrics = lyrics, lyricsLoading = false) }
                val related = relatedDeferred.await()
                _state.update { it.copy(related = related, relatedLoading = false) }
            } catch (e: Exception) {
                Log.w(TAG, "Watch metadata load failed for ${track.videoId}", e)
                _state.update { it.copy(lyricsLoading = false, relatedLoading = false) }
            }
        }
    }

    private fun syncTrackHistoryToCloud(videoId: String) {
        if (videoId.isBlank()) return
        scope.launch(Dispatchers.IO) {
            runCatching { pythonClient.syncPlayHistory(videoId) }
        }
    }

    private fun preResolveNextTrack() {
        val mc = controller ?: return
        val nextIndex = mc.nextMediaItemIndex
        if (nextIndex < 0 || nextIndex >= mc.mediaItemCount) return
        val nextId = mc.getMediaItemAt(nextIndex).mediaId
        if (nextId.isBlank()) return
        preResolveJob?.cancel()
        preResolveJob = scope.launch(Dispatchers.IO) {
            delay(1500L) // Let current track start streaming cleanly first
            runCatching {
                pythonClient.getStreamUrl(nextId, libraryStore.state.value.audioQuality)
            }
        }
    }

    private fun trackToMediaItem(track: Track): MediaItem {
        val extras = Bundle().apply {
            putString("artistId", track.primaryArtistId)
            putString("albumId", track.album.id)
            putString("duration", track.duration)
            putInt("durationSeconds", track.durationSeconds)
            putString("thumbnail", track.thumbnail)
            putBoolean("isExplicit", track.isExplicit)
            putBoolean("isVideo", track.isVideo)
            putString("playlistId", track.playlistId)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.displayArtist)
            .setAlbumTitle(track.album.name.ifBlank { null })
            .setArtworkUri(track.thumbnail.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
            .setExtras(extras)
            .build()

        return MediaItem.Builder()
            .setMediaId(track.videoId)
            .setUri(ZoundPlaybackService.trackUri(track.videoId))
            .setMediaMetadata(metadata)
            .build()
    }

    private fun mediaItemToTrack(item: MediaItem): Track {
        trackMap[item.mediaId]?.let { return it }
        val meta = item.mediaMetadata
        val extras = meta.extras
        val artistName = meta.artist?.toString().orEmpty()
        val artistId = extras?.getString("artistId").orEmpty()
        return Track(
            videoId = item.mediaId,
            title = meta.title?.toString().orEmpty().ifBlank { "Unknown" },
            artists = if (artistName.isNotBlank()) listOf(ArtistRef(artistName, artistId)) else emptyList(),
            artistText = artistName,
            album = AlbumRef(
                name = meta.albumTitle?.toString().orEmpty(),
                id = extras?.getString("albumId").orEmpty()
            ),
            thumbnail = extras?.getString("thumbnail") ?: meta.artworkUri?.toString().orEmpty(),
            duration = extras?.getString("duration").orEmpty(),
            durationSeconds = extras?.getInt("durationSeconds", 0) ?: 0,
            isExplicit = extras?.getBoolean("isExplicit", false) ?: false,
            isVideo = extras?.getBoolean("isVideo", false) ?: false,
            playlistId = extras?.getString("playlistId").orEmpty()
        )
    }

    companion object {
        private const val TAG = "ZoundPlayerController"
    }
}
