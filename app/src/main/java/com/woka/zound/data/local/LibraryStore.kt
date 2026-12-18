package com.woka.zound.data.local

import android.content.Context
import android.util.Log
import com.woka.zound.data.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

data class LibraryState(
    val likedTracks: List<Track> = emptyList(),
    val dislikedVideoIds: Set<String> = emptySet(),
    val historyTracks: List<Track> = emptyList(),
    val playlists: List<LocalPlaylist> = emptyList(),
    val cloudPlaylists: List<CloudPlaylist> = emptyList(),
    val savedCollections: List<SavedCollection> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val audioQuality: AudioQuality = AudioQuality.HIGH,
    val countryCode: String = Locale.getDefault().country.ifBlank { "ID" },
    val autoplayRadio: Boolean = true,
    val localServerEnabled: Boolean = true,
    val lastSyncedAt: Long = 0L
) {
    fun isLiked(videoId: String): Boolean = likedTracks.any { it.videoId == videoId }
    fun isDisliked(videoId: String): Boolean = videoId in dislikedVideoIds
    fun isSaved(id: String): Boolean = savedCollections.any { it.id == id }
}

class LibraryStore(context: Context) {

    private val file = File(context.applicationContext.filesDir, "zound_library_v1.json")
    private val ioLock = Any()

    private val _state = MutableStateFlow(loadFromDisk())
    val state: StateFlow<LibraryState> = _state.asStateFlow()

    private fun updateAndPersist(transform: (LibraryState) -> LibraryState) {
        _state.update(transform)
        saveToDisk(_state.value)
    }

    fun toggleLike(track: Track) {
        updateAndPersist { cur ->
            val exists = cur.likedTracks.any { it.videoId == track.videoId }
            val nextLiked = if (exists) {
                cur.likedTracks.filterNot { it.videoId == track.videoId }
            } else {
                listOf(track) + cur.likedTracks.filterNot { it.videoId == track.videoId }
            }
            cur.copy(
                likedTracks = nextLiked,
                dislikedVideoIds = if (!exists) cur.dislikedVideoIds - track.videoId else cur.dislikedVideoIds
            )
        }
    }

    fun toggleDislike(videoId: String) {
        updateAndPersist { cur ->
            val exists = videoId in cur.dislikedVideoIds
            cur.copy(
                dislikedVideoIds = if (exists) cur.dislikedVideoIds - videoId else cur.dislikedVideoIds + videoId,
                likedTracks = if (!exists) cur.likedTracks.filterNot { it.videoId == videoId } else cur.likedTracks
            )
        }
    }

    fun recordHistory(track: Track) {
        if (track.videoId.isBlank()) return
        updateAndPersist { cur ->
            val next = (listOf(track) + cur.historyTracks.filterNot { it.videoId == track.videoId })
                .take(100)
            cur.copy(historyTracks = next)
        }
    }

    fun clearHistory() {
        updateAndPersist { it.copy(historyTracks = emptyList()) }
    }

    fun createPlaylist(name: String, initialTrack: Track? = null): LocalPlaylist {
        val cleanName = name.trim().ifBlank { "My Playlist" }
        val created = LocalPlaylist(
            id = "local_${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            createdAt = System.currentTimeMillis(),
            tracks = listOfNotNull(initialTrack)
        )
        updateAndPersist { cur ->
            cur.copy(playlists = listOf(created) + cur.playlists)
        }
        return created
    }

    fun deletePlaylist(playlistId: String) {
        updateAndPersist { cur ->
            cur.copy(playlists = cur.playlists.filterNot { it.id == playlistId })
        }
    }

    fun addTrackToPlaylist(playlistId: String, track: Track) {
        updateAndPersist { cur ->
            cur.copy(
                playlists = cur.playlists.map { pl ->
                    if (pl.id == playlistId) {
                        val updated = pl.tracks.filterNot { it.videoId == track.videoId } + track
                        pl.copy(tracks = updated)
                    } else pl
                }
            )
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, videoId: String) {
        updateAndPersist { cur ->
            cur.copy(
                playlists = cur.playlists.map { pl ->
                    if (pl.id == playlistId) {
                        pl.copy(tracks = pl.tracks.filterNot { it.videoId == videoId })
                    } else pl
                }
            )
        }
    }

    fun toggleSavedCollection(collection: SavedCollection) {
        updateAndPersist { cur ->
            val exists = cur.savedCollections.any { it.id == collection.id }
            val next = if (exists) {
                cur.savedCollections.filterNot { it.id == collection.id }
            } else {
                listOf(collection) + cur.savedCollections
            }
            cur.copy(savedCollections = next)
        }
    }

    fun addRecentSearch(query: String) {
        val q = query.trim()
        if (q.isBlank()) return
        updateAndPersist { cur ->
            val next = (listOf(q) + cur.recentSearches.filterNot { it.equals(q, ignoreCase = true) })
                .take(15)
            cur.copy(recentSearches = next)
        }
    }

    fun removeRecentSearch(query: String) {
        updateAndPersist { cur ->
            cur.copy(recentSearches = cur.recentSearches.filterNot { it == query })
        }
    }

    fun setAudioQuality(quality: AudioQuality) {
        updateAndPersist { it.copy(audioQuality = quality) }
    }

    fun setCountryCode(code: String) {
        updateAndPersist { it.copy(countryCode = code.uppercase()) }
    }

    fun setAutoplayRadio(enabled: Boolean) {
        updateAndPersist { it.copy(autoplayRadio = enabled) }
    }

    fun setLocalServerEnabled(enabled: Boolean) {
        updateAndPersist { it.copy(localServerEnabled = enabled) }
    }

    fun applySyncedLibrary(synced: SyncedLibrary) {
        updateAndPersist { cur ->
            val mergedLiked = if (synced.likedTracks.isNotEmpty()) synced.likedTracks else cur.likedTracks
            val mergedHistory = (synced.history + cur.historyTracks)
                .distinctBy { it.videoId }
                .take(100)
            val cloudSaved = synced.albums + synced.artists
            val mergedSaved = (cloudSaved + cur.savedCollections)
                .distinctBy { "${it.kind}:${it.id}" }
            cur.copy(
                likedTracks = mergedLiked,
                cloudPlaylists = synced.playlists,
                savedCollections = mergedSaved,
                historyTracks = mergedHistory,
                lastSyncedAt = System.currentTimeMillis()
            )
        }
    }

    fun clearCloudData() {
        updateAndPersist { cur ->
            cur.copy(cloudPlaylists = emptyList(), lastSyncedAt = 0L)
        }
    }

    // ---- Disk serialization ----

    private fun saveToDisk(state: LibraryState) {
        synchronized(ioLock) {
            try {
                val root = JSONObject().apply {
                    put("likedTracks", tracksToJson(state.likedTracks))
                    put("dislikedVideoIds", JSONArray(state.dislikedVideoIds.toList()))
                    put("historyTracks", tracksToJson(state.historyTracks))
                    put("playlists", JSONArray().apply {
                        state.playlists.forEach { pl ->
                            put(JSONObject().apply {
                                put("id", pl.id)
                                put("name", pl.name)
                                put("createdAt", pl.createdAt)
                                put("tracks", tracksToJson(pl.tracks))
                            })
                        }
                    })
                    put("cloudPlaylists", JSONArray().apply {
                        state.cloudPlaylists.forEach { pl ->
                            put(JSONObject().apply {
                                put("playlistId", pl.playlistId)
                                put("title", pl.title)
                                put("thumbnail", pl.thumbnail)
                                put("count", pl.count)
                                put("description", pl.description)
                                put("owned", pl.owned)
                            })
                        }
                    })
                    put("lastSyncedAt", state.lastSyncedAt)
                    put("savedCollections", JSONArray().apply {
                        state.savedCollections.forEach { c ->
                            put(JSONObject().apply {
                                put("id", c.id)
                                put("kind", c.kind)
                                put("title", c.title)
                                put("subtitle", c.subtitle)
                                put("thumbnail", c.thumbnail)
                            })
                        }
                    })
                    put("recentSearches", JSONArray(state.recentSearches))
                    put("audioQuality", state.audioQuality.name)
                    put("countryCode", state.countryCode)
                    put("autoplayRadio", state.autoplayRadio)
                    put("localServerEnabled", state.localServerEnabled)
                }
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(root.toString())
                tmp.renameTo(file)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to persist library", e)
            }
        }
    }

    private fun loadFromDisk(): LibraryState {
        synchronized(ioLock) {
            if (!file.exists()) return LibraryState()
            return try {
                val root = JSONObject(file.readText())
                val disliked = mutableSetOf<String>()
                val dArr = root.optJSONArray("dislikedVideoIds")
                if (dArr != null) {
                    for (i in 0 until dArr.length()) disliked.add(dArr.optString(i))
                }
                val playlists = buildList {
                    val arr = root.optJSONArray("playlists") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        add(
                            LocalPlaylist(
                                id = o.optString("id"),
                                name = o.optString("name"),
                                createdAt = o.optLong("createdAt"),
                                tracks = jsonToTracks(o.optJSONArray("tracks"))
                            )
                        )
                    }
                }
                val cloudPlaylists = buildList {
                    val arr = root.optJSONArray("cloudPlaylists") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val pid = o.optString("playlistId")
                        if (pid.isBlank()) continue
                        add(
                            CloudPlaylist(
                                playlistId = pid,
                                title = o.optString("title"),
                                thumbnail = o.optString("thumbnail"),
                                count = o.optString("count"),
                                description = o.optString("description"),
                                owned = o.optBoolean("owned", true)
                            )
                        )
                    }
                }
                val saved = buildList {
                    val arr = root.optJSONArray("savedCollections") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        add(
                            SavedCollection(
                                id = o.optString("id"),
                                kind = o.optString("kind"),
                                title = o.optString("title"),
                                subtitle = o.optString("subtitle"),
                                thumbnail = o.optString("thumbnail")
                            )
                        )
                    }
                }
                val searches = buildList {
                    val arr = root.optJSONArray("recentSearches") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i)
                        if (s.isNotBlank()) add(s)
                    }
                }
                val qualityName = root.optString("audioQuality", AudioQuality.HIGH.name)
                val quality = runCatching { AudioQuality.valueOf(qualityName) }
                    .getOrDefault(AudioQuality.HIGH)

                LibraryState(
                    likedTracks = jsonToTracks(root.optJSONArray("likedTracks")),
                    dislikedVideoIds = disliked,
                    historyTracks = jsonToTracks(root.optJSONArray("historyTracks")),
                    playlists = playlists,
                    cloudPlaylists = cloudPlaylists,
                    savedCollections = saved,
                    recentSearches = searches,
                    audioQuality = quality,
                    countryCode = root.optString(
                        "countryCode",
                        Locale.getDefault().country.ifBlank { "ID" }
                    ),
                    autoplayRadio = root.optBoolean("autoplayRadio", true),
                    localServerEnabled = root.optBoolean("localServerEnabled", true),
                    lastSyncedAt = root.optLong("lastSyncedAt", 0L)
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed to load library, starting fresh", e)
                LibraryState()
            }
        }
    }

    private fun tracksToJson(tracks: List<Track>): JSONArray = JSONArray().apply {
        tracks.forEach { t ->
            put(JSONObject().apply {
                put("videoId", t.videoId)
                put("title", t.title)
                put("artistText", t.artistText)
                put("artists", JSONArray().apply {
                    t.artists.forEach { a ->
                        put(JSONObject().apply {
                            put("name", a.name)
                            put("id", a.id)
                        })
                    }
                })
                put("albumName", t.album.name)
                put("albumId", t.album.id)
                put("thumbnail", t.thumbnail)
                put("duration", t.duration)
                put("durationSeconds", t.durationSeconds)
                put("isExplicit", t.isExplicit)
                put("isVideo", t.isVideo)
                put("views", t.views)
                put("playlistId", t.playlistId)
            })
        }
    }

    private fun jsonToTracks(arr: JSONArray?): List<Track> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val vid = o.optString("videoId")
                if (vid.isBlank()) continue
                val artistsArr = o.optJSONArray("artists") ?: JSONArray()
                val artists = buildList {
                    for (j in 0 until artistsArr.length()) {
                        val a = artistsArr.optJSONObject(j) ?: continue
                        add(ArtistRef(a.optString("name"), a.optString("id")))
                    }
                }
                add(
                    Track(
                        videoId = vid,
                        title = o.optString("title", "Unknown"),
                        artists = artists,
                        artistText = o.optString("artistText", ""),
                        album = AlbumRef(
                            name = o.optString("albumName", ""),
                            id = o.optString("albumId", "")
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

    companion object {
        private const val TAG = "ZoundLibraryStore"
    }
}
