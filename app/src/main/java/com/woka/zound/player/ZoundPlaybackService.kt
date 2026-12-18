package com.woka.zound.player

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.woka.zound.MainActivity
import com.woka.zound.ZoundApplication
import com.woka.zound.data.model.StreamInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import java.io.IOException
import java.util.concurrent.TimeUnit

object ActiveStreamTracker {
    private val _activeStream = MutableStateFlow<StreamInfo?>(null)
    val activeStream: StateFlow<StreamInfo?> = _activeStream.asStateFlow()

    private val _lastResolveError = MutableStateFlow<String?>(null)
    val lastResolveError: StateFlow<String?> = _lastResolveError.asStateFlow()

    private val _hlsUpgradeRequest = MutableStateFlow<StreamInfo?>(null)
    val hlsUpgradeRequest: StateFlow<StreamInfo?> = _hlsUpgradeRequest.asStateFlow()

    fun onResolved(info: StreamInfo) {
        _activeStream.value = info
        _lastResolveError.value = null
    }

    fun onHlsUpgradeNeeded(info: StreamInfo) {
        _activeStream.value = info
        _lastResolveError.value = null
        _hlsUpgradeRequest.value = info
    }

    fun clearHlsUpgradeRequest() {
        _hlsUpgradeRequest.value = null
    }

    fun onError(message: String) {
        _lastResolveError.value = message
    }
}

@OptIn(UnstableApi::class)
class ZoundPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as ZoundApplication
        val pythonClient = app.container.pythonClient
        val libraryStore = app.container.libraryStore

        val okHttpClient = OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        val upstreamFactory = OkHttpDataSource.Factory(okHttpClient)
            .setUserAgent(DEFAULT_UA)

        val resolvingFactory = ResolvingDataSource.Factory(upstreamFactory) { dataSpec: DataSpec ->
            val uri = dataSpec.uri
            if (uri.scheme == ZOUND_SCHEME && uri.host == "track") {
                val videoId = uri.lastPathSegment
                    ?: throw IOException("Missing videoId in URI: $uri")
                val quality = libraryStore.state.value.audioQuality
                try {
                    val stream = pythonClient.getStreamUrlBlocking(videoId, quality)
                    if (stream.url.isBlank()) {
                        val msg = "Empty stream URL returned for $videoId"
                        ActiveStreamTracker.onError(msg)
                        throw IOException(msg)
                    }
                    if (stream.mimeType == "application/x-mpegURL" || stream.url.contains(".m3u8")) {
                        ActiveStreamTracker.onHlsUpgradeNeeded(stream)
                        throw HlsUpgradeRequiredException(videoId)
                    }
                    ActiveStreamTracker.onResolved(stream)
                    val mergedHeaders = LinkedHashMap<String, String>(dataSpec.httpRequestHeaders)
                    stream.headers.forEach { (k, v) ->
                        if (k.isNotBlank() && v.isNotBlank()) {
                            mergedHeaders[k] = v
                        }
                    }
                    dataSpec.buildUpon()
                        .setUri(Uri.parse(stream.url))
                        .setHttpRequestHeaders(mergedHeaders)
                        .build()
                } catch (e: HlsUpgradeRequiredException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Stream resolution failed for $videoId", e)
                    ActiveStreamTracker.onError(e.message ?: "Stream extraction error")
                    throw IOException("Failed to resolve audio stream for $videoId: ${e.message}", e)
                }
            } else {
                dataSpec
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(resolvingFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_PLAYER, true)
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        const val ZOUND_SCHEME = "zound"
        const val EXTRA_OPEN_PLAYER = "open_player"
        private const val TAG = "ZoundPlaybackService"
        private const val DEFAULT_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        fun trackUri(videoId: String): Uri = Uri.parse("$ZOUND_SCHEME://track/$videoId")
    }
}

class HlsUpgradeRequiredException(val videoId: String) : IOException("Upgrading $videoId to HLS MediaSource")
