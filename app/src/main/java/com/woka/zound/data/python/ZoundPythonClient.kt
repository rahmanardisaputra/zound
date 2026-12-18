package com.woka.zound.data.python

import android.content.Context
import android.util.Log
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import com.woka.zound.data.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class ZoundPythonClient(private val context: Context) {

    private val jsBridge = AndroidJsBridge(context.applicationContext)

    @Volatile
    private var initialized = false
    private val initLock = Any()

    private fun ensurePython(): Python {
        if (!Python.isStarted()) {
            synchronized(initLock) {
                if (!Python.isStarted()) {
                    Python.start(AndroidPlatform(context.applicationContext))
                }
            }
        }
        val py = Python.getInstance()
        if (!initialized) {
            synchronized(initLock) {
                if (!initialized) {
                    val country = Locale.getDefault().country.ifBlank { "ID" }
                    val authDir = "${context.applicationContext.filesDir.absolutePath}/ytm_auth"
                    try {
                        py.getModule("zound.zound_api").callAttr(
                            "init_engine",
                            jsBridge,
                            "en",
                            country,
                            authDir
                        )
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to initialize zound_api engine", e)
                    }
                    initialized = true
                }
            }
        }
        return py
    }

    private fun apiModule(): PyObject = ensurePython().getModule("zound.zound_api")
    private fun serverModule(): PyObject = ensurePython().getModule("zound.local_server")

    private fun callJson(method: String, vararg args: Any): JSONObject {
        val raw = apiModule().callAttr(method, *args).toString()
        val json = JSONObject(raw)
        if (!json.optBoolean("ok", true)) {
            throw RuntimeException(json.optString("error", "Unable to load content"))
        }
        return json
    }

    suspend fun initAndGetStatus(location: String = "ID"): EngineStatus = withContext(Dispatchers.IO) {
        ensurePython()
        if (location.isNotBlank()) {
            try {
                apiModule().callAttr("configure", "en", location)
            } catch (_: Exception) {
            }
        }
        parseEngineStatus(callJson("get_engine_status"))
    }

    suspend fun getEngineStatus(): EngineStatus = withContext(Dispatchers.IO) {
        parseEngineStatus(callJson("get_engine_status"))
    }

    suspend fun setLocation(location: String): EngineStatus = withContext(Dispatchers.IO) {
        apiModule().callAttr("configure", "en", location)
        parseEngineStatus(callJson("get_engine_status"))
    }

    suspend fun setLocalServerEnabled(enabled: Boolean, port: Int = 8765): EngineStatus =
        withContext(Dispatchers.IO) {
            if (enabled) {
                serverModule().callAttr("start_server", port)
            } else {
                serverModule().callAttr("stop_server")
            }
            parseEngineStatus(callJson("get_engine_status"))
        }

    suspend fun clearStreamCache(): Int = withContext(Dispatchers.IO) {
        callJson("clear_stream_cache").optInt("cleared", 0)
    }

    // ---- Account Authentication & 2-Way Sync ----

    suspend fun loginWithCookie(
        cookie: String,
        userAgent: String = "",
        authUser: String = "0",
        visitorId: String = "",
        brandUser: String = ""
    ): AccountInfo = withContext(Dispatchers.IO) {
        parseAccountInfo(
            callJson("login_with_cookie", cookie, userAgent, authUser, visitorId, brandUser)
        )
    }

    suspend fun loginWithRawHeaders(
        headersRaw: String,
        brandUser: String = ""
    ): AccountInfo = withContext(Dispatchers.IO) {
        parseAccountInfo(callJson("login_with_raw_headers", headersRaw, brandUser))
    }

    suspend fun logout(): AccountInfo = withContext(Dispatchers.IO) {
        parseAccountInfo(callJson("logout"))
    }

    suspend fun getAccountStatus(refresh: Boolean = false): AccountInfo = withContext(Dispatchers.IO) {
        parseAccountInfo(callJson("get_account_status", refresh))
    }

    suspend fun getSyncedLibrary(): SyncedLibrary = withContext(Dispatchers.IO) {
        val json = callJson("get_synced_library")
        val playlistsArr = json.optJSONArray("playlists") ?: JSONArray()
        val playlists = buildList {
            for (i in 0 until playlistsArr.length()) {
                val o = playlistsArr.optJSONObject(i) ?: continue
                val pid = o.optString("playlistId")
                if (pid.isBlank()) continue
                add(
                    CloudPlaylist(
                        playlistId = pid,
                        title = o.optString("title", "Playlist"),
                        thumbnail = o.optString("thumbnail", ""),
                        count = o.optString("count", ""),
                        description = o.optString("description", ""),
                        owned = o.optBoolean("owned", true)
                    )
                )
            }
        }
        SyncedLibrary(
            likedTracks = parseTracks(json.optJSONArray("likedTracks")),
            playlists = playlists,
            albums = parseSavedCollections(json.optJSONArray("albums")),
            artists = parseSavedCollections(json.optJSONArray("artists")),
            history = parseTracks(json.optJSONArray("history"))
        )
    }

    suspend fun rateSong(videoId: String, rating: String) = withContext(Dispatchers.IO) {
        callJson("rate_song", videoId, rating)
    }

    suspend fun syncPlayHistory(videoId: String) = withContext(Dispatchers.IO) {
        callJson("sync_play_history", videoId)
    }

    suspend fun createYtmPlaylist(
        title: String,
        description: String = "",
        privacy: String = "PRIVATE",
        videoId: String = ""
    ): String = withContext(Dispatchers.IO) {
        callJson("create_ytm_playlist", title, description, privacy, videoId)
            .optString("playlistId", "")
    }

    suspend fun addToYtmPlaylist(playlistId: String, videoId: String) = withContext(Dispatchers.IO) {
        callJson("add_to_ytm_playlist", playlistId, videoId)
    }

    suspend fun deleteYtmPlaylist(playlistId: String) = withContext(Dispatchers.IO) {
        callJson("delete_ytm_playlist", playlistId)
    }

    suspend fun ratePlaylist(playlistId: String, like: Boolean) = withContext(Dispatchers.IO) {
        callJson("rate_playlist", playlistId, like)
    }

    suspend fun subscribeArtist(channelId: String, subscribe: Boolean) = withContext(Dispatchers.IO) {
        callJson("subscribe_artist", channelId, subscribe)
    }

    suspend fun getHome(limit: Int = 7): HomeFeed = withContext(Dispatchers.IO) {
        val json = callJson("get_home", limit)
        HomeFeed(
            moodChips = parseMoodChips(json.optJSONArray("moodChips")),
            shelves = parseShelves(json.optJSONArray("shelves"))
        )
    }

    suspend fun getMoodFeed(params: String, title: String): List<Shelf> = withContext(Dispatchers.IO) {
        val json = callJson("get_mood_feed", params, title)
        parseShelves(json.optJSONArray("shelves"))
    }

    suspend fun getExplore(country: String = ""): ExploreFeed = withContext(Dispatchers.IO) {
        val json = callJson("get_explore", country)
        ExploreFeed(
            country = json.optString("country", country.ifBlank { "ID" }),
            shelves = parseShelves(json.optJSONArray("shelves")),
            moodsAndGenres = parseMoodChips(json.optJSONArray("moodsAndGenres"))
        )
    }

    suspend fun getSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val json = callJson("get_search_suggestions", query)
        val arr = json.optJSONArray("suggestions") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i)
                if (s.isNotBlank()) add(s)
            }
        }
    }

    suspend fun search(query: String, filter: String = "", limit: Int = 25): SearchResponse =
        withContext(Dispatchers.IO) {
            val json = callJson("search", query, filter, limit)
            val topObj = json.optJSONObject("topResult")
            val sectionsArr = json.optJSONArray("sections") ?: JSONArray()
            val sections = buildList {
                for (i in 0 until sectionsArr.length()) {
                    val sec = sectionsArr.optJSONObject(i) ?: continue
                    val items = parseShelfItems(sec.optJSONArray("items"))
                    if (items.isNotEmpty()) {
                        add(SearchSection(sec.optString("title", "Results"), items))
                    }
                }
            }
            SearchResponse(
                query = json.optString("query", query),
                filter = json.optString("filter", filter.ifBlank { "all" }),
                topResult = topObj?.let { parseShelfItem(it) },
                sections = sections
            )
        }

    suspend fun getWatchPlaylist(
        videoId: String = "",
        playlistId: String = "",
        radio: Boolean = true,
        limit: Int = 25
    ): WatchPlaylist = withContext(Dispatchers.IO) {
        val json = callJson("get_watch_playlist", videoId, playlistId, radio, limit)
        WatchPlaylist(
            playlistId = json.optString("playlistId", ""),
            lyricsBrowseId = json.optString("lyricsBrowseId", ""),
            relatedBrowseId = json.optString("relatedBrowseId", ""),
            tracks = parseTracks(json.optJSONArray("tracks"))
        )
    }

    suspend fun getLyrics(browseId: String): LyricsData = withContext(Dispatchers.IO) {
        val json = callJson("get_lyrics", browseId)
        val linesArr = json.optJSONArray("lines") ?: JSONArray()
        val lines = buildList {
            for (i in 0 until linesArr.length()) {
                val o = linesArr.optJSONObject(i) ?: continue
                add(
                    LyricLine(
                        text = o.optString("text", ""),
                        startMs = o.optLong("startMs", 0L),
                        endMs = o.optLong("endMs", 0L)
                    )
                )
            }
        }
        LyricsData(
            hasTimestamps = json.optBoolean("hasTimestamps", false),
            lines = lines,
            plainText = json.optString("plainText", ""),
            source = json.optString("source", "")
        )
    }

    suspend fun getSongRelated(browseId: String): RelatedData = withContext(Dispatchers.IO) {
        val json = callJson("get_song_related", browseId)
        RelatedData(
            shelves = parseShelves(json.optJSONArray("shelves")),
            about = json.optString("about", "")
        )
    }

    suspend fun getAlbum(browseId: String): AlbumDetail = withContext(Dispatchers.IO) {
        val json = callJson("get_album", browseId)
        AlbumDetail(
            browseId = json.optString("browseId", browseId),
            audioPlaylistId = json.optString("audioPlaylistId", ""),
            title = json.optString("title", "Album"),
            type = json.optString("type", "Album"),
            artists = parseArtists(json.optJSONArray("artists")),
            artistText = json.optString("artistText", ""),
            year = json.optString("year", ""),
            trackCount = json.optInt("trackCount", 0),
            duration = json.optString("duration", ""),
            description = json.optString("description", ""),
            thumbnail = json.optString("thumbnail", ""),
            tracks = parseTracks(json.optJSONArray("tracks"))
        )
    }

    suspend fun getPlaylist(playlistId: String, limit: Int = 100): PlaylistDetail =
        withContext(Dispatchers.IO) {
            val json = callJson("get_playlist", playlistId, limit)
            PlaylistDetail(
                playlistId = json.optString("playlistId", playlistId),
                title = json.optString("title", "Playlist"),
                author = json.optString("author", ""),
                year = json.optString("year", ""),
                trackCount = json.optInt("trackCount", 0),
                duration = json.optString("duration", ""),
                description = json.optString("description", ""),
                thumbnail = json.optString("thumbnail", ""),
                tracks = parseTracks(json.optJSONArray("tracks"))
            )
        }

    suspend fun getArtist(channelId: String): ArtistDetail = withContext(Dispatchers.IO) {
        val json = callJson("get_artist", channelId)
        ArtistDetail(
            channelId = json.optString("channelId", channelId),
            name = json.optString("name", "Artist"),
            description = json.optString("description", ""),
            subscribers = json.optString("subscribers", ""),
            views = json.optString("views", ""),
            shuffleId = json.optString("shuffleId", ""),
            radioId = json.optString("radioId", ""),
            thumbnail = json.optString("thumbnail", ""),
            songsBrowseId = json.optString("songsBrowseId", ""),
            topSongs = parseTracks(json.optJSONArray("topSongs")),
            shelves = parseShelves(json.optJSONArray("shelves"))
        )
    }

    suspend fun getStreamUrl(videoId: String, quality: AudioQuality = AudioQuality.HIGH): StreamInfo =
        withContext(Dispatchers.IO) {
            getStreamUrlBlocking(videoId, quality)
        }

    fun getStreamUrlBlocking(videoId: String, quality: AudioQuality = AudioQuality.HIGH): StreamInfo {
        val json = callJson("get_stream_url", videoId, quality.apiValue)
        val headersObj = json.optJSONObject("headers")
        val headers = mutableMapOf<String, String>()
        if (headersObj != null) {
            val keys = headersObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = headersObj.optString(key)
                if (value.isNotBlank()) headers[key] = value
            }
        }
        return StreamInfo(
            videoId = json.optString("videoId", videoId),
            url = json.optString("url", ""),
            mimeType = json.optString("mimeType", "audio/mp4"),
            ext = json.optString("ext", "m4a"),
            bitrate = json.optInt("bitrate", 128),
            durationSeconds = json.optInt("durationSeconds", 0),
            headers = headers,
            source = json.optString("source", ""),
            cached = json.optBoolean("cached", false)
        )
    }

    // ---- JSON parsers ----

    private fun parseEngineStatus(json: JSONObject) = EngineStatus(
        pythonVersion = json.optString("pythonVersion", ""),
        ytmusicapiVersion = json.optString("ytmusicapiVersion", ""),
        ytdlpVersion = json.optString("ytdlpVersion", ""),
        ytdlpEjsVersion = json.optString("ytdlpEjsVersion", ""),
        androidV8JscStatus = json.optString("androidV8JscStatus", ""),
        cachedStreams = json.optInt("cachedStreams", 0),
        location = json.optString("location", "ID"),
        language = json.optString("language", "en"),
        localServerRunning = json.optBoolean("localServerRunning", false),
        localServerUrl = json.optString("localServerUrl", ""),
        loggedIn = json.optBoolean("loggedIn", false),
        accountName = json.optString("accountName", "")
    )

    private fun parseAccountInfo(json: JSONObject) = AccountInfo(
        loggedIn = json.optBoolean("loggedIn", false),
        accountName = json.optString("accountName", ""),
        channelHandle = json.optString("channelHandle", ""),
        accountPhotoUrl = json.optString("accountPhotoUrl", "")
    )

    private fun parseSavedCollections(arr: JSONArray?): List<SavedCollection> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isBlank()) continue
                add(
                    SavedCollection(
                        id = id,
                        kind = o.optString("kind", "album"),
                        title = o.optString("title", ""),
                        subtitle = o.optString("subtitle", ""),
                        thumbnail = o.optString("thumbnail", "")
                    )
                )
            }
        }
    }

    private fun parseMoodChips(arr: JSONArray?): List<MoodChip> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val title = o.optString("title", "")
                val params = o.optString("params", "")
                if (title.isNotBlank() && params.isNotBlank()) {
                    add(MoodChip(title, params, o.optString("category", "")))
                }
            }
        }
    }

    private fun parseShelves(arr: JSONArray?): List<Shelf> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val items = parseShelfItems(o.optJSONArray("items"))
                if (items.isNotEmpty()) {
                    add(
                        Shelf(
                            title = o.optString("title", "Recommended"),
                            layout = o.optString("layout", "carousel_square"),
                            items = items
                        )
                    )
                }
            }
        }
    }

    private fun parseShelfItems(arr: JSONArray?): List<ShelfItem> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(parseShelfItem(o))
            }
        }
    }

    private fun parseShelfItem(o: JSONObject): ShelfItem {
        val albumObj = o.optJSONObject("album")
        return ShelfItem(
            kind = o.optString("kind", "song"),
            title = o.optString("title", ""),
            subtitle = o.optString("subtitle", ""),
            thumbnail = o.optString("thumbnail", ""),
            videoId = o.optString("videoId", ""),
            browseId = o.optString("browseId", ""),
            playlistId = o.optString("playlistId", ""),
            artists = parseArtists(o.optJSONArray("artists")),
            artistText = o.optString("artistText", ""),
            album = AlbumRef(
                name = albumObj?.optString("name", "").orEmpty(),
                id = albumObj?.optString("id", "").orEmpty()
            ),
            duration = o.optString("duration", ""),
            durationSeconds = o.optInt("durationSeconds", 0),
            isExplicit = o.optBoolean("isExplicit", false),
            views = o.optString("views", "")
        )
    }

    private fun parseTracks(arr: JSONArray?): List<Track> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val vid = o.optString("videoId", "")
                if (vid.isBlank()) continue
                val albumObj = o.optJSONObject("album")
                add(
                    Track(
                        videoId = vid,
                        title = o.optString("title", "Unknown"),
                        artists = parseArtists(o.optJSONArray("artists")),
                        artistText = o.optString("artistText", ""),
                        album = AlbumRef(
                            name = albumObj?.optString("name", "").orEmpty(),
                            id = albumObj?.optString("id", "").orEmpty()
                        ),
                        thumbnail = o.optString("thumbnail", ""),
                        duration = o.optString("duration", ""),
                        durationSeconds = o.optInt("durationSeconds", 0),
                        isExplicit = o.optBoolean("isExplicit", false),
                        isVideo = o.optBoolean("isVideo", false),
                        views = o.optString("views", ""),
                        playlistId = o.optString("playlistId", "")
                    )
                )
            }
        }
    }

    private fun parseArtists(arr: JSONArray?): List<ArtistRef> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name", "")
                if (name.isNotBlank()) {
                    add(ArtistRef(name = name, id = o.optString("id", "")))
                }
            }
        }
    }

    companion object {
        private const val TAG = "ZoundPythonClient"
    }
}
