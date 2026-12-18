package com.woka.zound.data.model

data class ArtistRef(
    val name: String,
    val id: String = ""
)

data class AlbumRef(
    val name: String,
    val id: String = ""
)

data class Track(
    val videoId: String,
    val title: String,
    val artists: List<ArtistRef> = emptyList(),
    val artistText: String = "",
    val album: AlbumRef = AlbumRef(""),
    val thumbnail: String = "",
    val duration: String = "",
    val durationSeconds: Int = 0,
    val isExplicit: Boolean = false,
    val isVideo: Boolean = false,
    val views: String = "",
    val playlistId: String = ""
) {
    val displayArtist: String
        get() = artistText.ifBlank { artists.joinToString(", ") { it.name }.ifBlank { "Unknown Artist" } }

    val primaryArtistId: String
        get() = artists.firstOrNull { it.id.isNotBlank() }?.id.orEmpty()
}

data class ShelfItem(
    val kind: String, // song, video, album, playlist, artist
    val title: String,
    val subtitle: String = "",
    val thumbnail: String = "",
    val videoId: String = "",
    val browseId: String = "",
    val playlistId: String = "",
    val artists: List<ArtistRef> = emptyList(),
    val artistText: String = "",
    val album: AlbumRef = AlbumRef(""),
    val duration: String = "",
    val durationSeconds: Int = 0,
    val isExplicit: Boolean = false,
    val views: String = ""
) {
    fun toTrack(): Track = Track(
        videoId = videoId,
        title = title,
        artists = artists,
        artistText = artistText.ifBlank { subtitle.substringBefore(" • ") },
        album = album,
        thumbnail = thumbnail,
        duration = duration,
        durationSeconds = durationSeconds,
        isExplicit = isExplicit,
        isVideo = kind == "video",
        views = views,
        playlistId = playlistId
    )
}

data class Shelf(
    val title: String,
    val layout: String, // quick_picks, carousel_square, carousel_wide, carousel_artist
    val items: List<ShelfItem>
)

data class MoodChip(
    val title: String,
    val params: String,
    val category: String = ""
)

data class HomeFeed(
    val moodChips: List<MoodChip> = emptyList(),
    val shelves: List<Shelf> = emptyList()
)

data class ExploreFeed(
    val country: String = "ID",
    val shelves: List<Shelf> = emptyList(),
    val moodsAndGenres: List<MoodChip> = emptyList()
)

data class SearchSection(
    val title: String,
    val items: List<ShelfItem>
)

data class SearchResponse(
    val query: String = "",
    val filter: String = "all",
    val topResult: ShelfItem? = null,
    val sections: List<SearchSection> = emptyList()
)

data class WatchPlaylist(
    val playlistId: String = "",
    val lyricsBrowseId: String = "",
    val relatedBrowseId: String = "",
    val tracks: List<Track> = emptyList()
)

data class LyricLine(
    val text: String,
    val startMs: Long,
    val endMs: Long
)

data class LyricsData(
    val hasTimestamps: Boolean = false,
    val lines: List<LyricLine> = emptyList(),
    val plainText: String = "",
    val source: String = ""
) {
    val isEmpty: Boolean
        get() = lines.isEmpty() && plainText.isBlank()
}

data class RelatedData(
    val shelves: List<Shelf> = emptyList(),
    val about: String = ""
)

data class AlbumDetail(
    val browseId: String,
    val audioPlaylistId: String = "",
    val title: String,
    val type: String = "Album",
    val artists: List<ArtistRef> = emptyList(),
    val artistText: String = "",
    val year: String = "",
    val trackCount: Int = 0,
    val duration: String = "",
    val description: String = "",
    val thumbnail: String = "",
    val tracks: List<Track> = emptyList()
)

data class PlaylistDetail(
    val playlistId: String,
    val title: String,
    val author: String = "",
    val year: String = "",
    val trackCount: Int = 0,
    val duration: String = "",
    val description: String = "",
    val thumbnail: String = "",
    val tracks: List<Track> = emptyList()
)

data class ArtistDetail(
    val channelId: String,
    val name: String,
    val description: String = "",
    val subscribers: String = "",
    val views: String = "",
    val shuffleId: String = "",
    val radioId: String = "",
    val thumbnail: String = "",
    val songsBrowseId: String = "",
    val topSongs: List<Track> = emptyList(),
    val shelves: List<Shelf> = emptyList()
)

data class StreamInfo(
    val videoId: String,
    val url: String,
    val mimeType: String = "audio/mp4",
    val ext: String = "m4a",
    val bitrate: Int = 128,
    val durationSeconds: Int = 0,
    val headers: Map<String, String> = emptyMap(),
    val source: String = "",
    val cached: Boolean = false
)

data class EngineStatus(
    val pythonVersion: String = "",
    val ytmusicapiVersion: String = "",
    val ytdlpVersion: String = "",
    val ytdlpEjsVersion: String = "",
    val androidV8JscStatus: String = "",
    val cachedStreams: Int = 0,
    val location: String = "ID",
    val language: String = "en",
    val localServerRunning: Boolean = false,
    val localServerUrl: String = "",
    val loggedIn: Boolean = false,
    val accountName: String = ""
)

data class AccountInfo(
    val loggedIn: Boolean = false,
    val accountName: String = "",
    val channelHandle: String = "",
    val accountPhotoUrl: String = ""
)

data class CloudPlaylist(
    val playlistId: String,
    val title: String,
    val thumbnail: String = "",
    val count: String = "",
    val description: String = "",
    val owned: Boolean = true
)

data class SyncedLibrary(
    val likedTracks: List<Track> = emptyList(),
    val playlists: List<CloudPlaylist> = emptyList(),
    val albums: List<SavedCollection> = emptyList(),
    val artists: List<SavedCollection> = emptyList(),
    val history: List<Track> = emptyList()
)

data class LocalPlaylist(
    val id: String,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val tracks: List<Track> = emptyList()
)

data class SavedCollection(
    val id: String,
    val kind: String, // album, playlist, artist
    val title: String,
    val subtitle: String = "",
    val thumbnail: String = ""
)

enum class AudioQuality(val apiValue: String, val label: String, val description: String) {
    HIGH("high", "High", "Best available audio (~160-256 kbps)"),
    MEDIUM("medium", "Normal", "Balanced quality (~128 kbps)"),
    LOW("low", "Low (Data saver)", "Lower bandwidth (~64 kbps)")
}
