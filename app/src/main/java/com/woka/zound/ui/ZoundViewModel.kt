package com.woka.zound.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.woka.zound.ZoundAppContainer
import com.woka.zound.data.local.LibraryState
import com.woka.zound.data.model.*
import com.woka.zound.player.PlayerUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class HomeUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val feed: HomeFeed = HomeFeed(),
    val selectedMood: MoodChip? = null,
    val moodShelves: List<Shelf> = emptyList(),
    val moodLoading: Boolean = false
)

data class ExploreUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val feed: ExploreFeed = ExploreFeed()
)

data class SearchUiState(
    val query: String = "",
    val selectedFilter: String = "",
    val suggestions: List<String> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val response: SearchResponse? = null,
    val hasSubmitted: Boolean = false
)

sealed interface DetailUiState<out T> {
    data object Loading : DetailUiState<Nothing>
    data class Success<T>(val data: T) : DetailUiState<T>
    data class Error(val message: String) : DetailUiState<Nothing>
}

class ZoundViewModel(
    private val container: ZoundAppContainer
) : ViewModel() {

    val pythonClient = container.pythonClient
    val libraryStore = container.libraryStore
    val playerController = container.playerController

    val libraryState: StateFlow<LibraryState> = libraryStore.state
    val playerState: StateFlow<PlayerUiState> = playerController.state

    private val _homeState = MutableStateFlow(HomeUiState())
    val homeState: StateFlow<HomeUiState> = _homeState.asStateFlow()

    private val _exploreState = MutableStateFlow(ExploreUiState())
    val exploreState: StateFlow<ExploreUiState> = _exploreState.asStateFlow()

    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _engineStatus = MutableStateFlow(EngineStatus())
    val engineStatus: StateFlow<EngineStatus> = _engineStatus.asStateFlow()

    private val _accountState = MutableStateFlow(AccountInfo())
    val accountState: StateFlow<AccountInfo> = _accountState.asStateFlow()

    private val _isSyncingLibrary = MutableStateFlow(false)
    val isSyncingLibrary: StateFlow<Boolean> = _isSyncingLibrary.asStateFlow()

    private val _isLoggingIn = MutableStateFlow(false)
    val isLoggingIn: StateFlow<Boolean> = _isLoggingIn.asStateFlow()

    private val _loginError = MutableStateFlow<String?>(null)
    val loginError: StateFlow<String?> = _loginError.asStateFlow()

    private val _albumState = MutableStateFlow<DetailUiState<AlbumDetail>>(DetailUiState.Loading)
    val albumState: StateFlow<DetailUiState<AlbumDetail>> = _albumState.asStateFlow()

    private val _playlistState = MutableStateFlow<DetailUiState<PlaylistDetail>>(DetailUiState.Loading)
    val playlistState: StateFlow<DetailUiState<PlaylistDetail>> = _playlistState.asStateFlow()

    private val _artistState = MutableStateFlow<DetailUiState<ArtistDetail>>(DetailUiState.Loading)
    val artistState: StateFlow<DetailUiState<ArtistDetail>> = _artistState.asStateFlow()

    private val _moodDetailState = MutableStateFlow<DetailUiState<Pair<String, List<Shelf>>>>(DetailUiState.Loading)
    val moodDetailState: StateFlow<DetailUiState<Pair<String, List<Shelf>>>> = _moodDetailState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private var suggestionJob: Job? = null
    private var searchJob: Job? = null
    private var moodJob: Job? = null

    init {
        viewModelScope.launch {
            // Check saved YouTube Music session first so Home loads personalized feed if signed in
            runCatching { pythonClient.getAccountStatus(refresh = false) }
                .onSuccess { acc ->
                    _accountState.value = acc
                    if (acc.loggedIn) {
                        syncYouTubeMusicLibrary(silent = true)
                    }
                }
            loadHome(isRefresh = false)
            loadExplore()
            refreshEngineStatus()
        }
    }

    fun showMessage(msg: String) {
        _snackbarEvents.tryEmit(msg)
    }

    fun refreshEngineStatus() {
        viewModelScope.launch {
            runCatching { pythonClient.getEngineStatus() }
                .onSuccess { _engineStatus.value = it }
        }
    }

    fun loadHome(isRefresh: Boolean = false) {
        viewModelScope.launch {
            _homeState.update {
                it.copy(
                    isLoading = !isRefresh && it.feed.shelves.isEmpty(),
                    isRefreshing = isRefresh,
                    error = null
                )
            }
            runCatching { pythonClient.getHome(limit = 7) }
                .onSuccess { feed ->
                    _homeState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = null,
                            feed = feed
                        )
                    }
                    refreshEngineStatus()
                }
                .onFailure { err ->
                    _homeState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = err.message ?: "Failed to load Home feed"
                        )
                    }
                }
        }
    }

    fun selectMoodChip(chip: MoodChip) {
        val current = _homeState.value.selectedMood
        if (current?.params == chip.params) {
            _homeState.update { it.copy(selectedMood = null, moodShelves = emptyList(), moodLoading = false) }
            return
        }
        moodJob?.cancel()
        moodJob = viewModelScope.launch {
            _homeState.update { it.copy(selectedMood = chip, moodLoading = true) }
            runCatching { pythonClient.getMoodFeed(chip.params, chip.title) }
                .onSuccess { shelves ->
                    _homeState.update { it.copy(moodShelves = shelves, moodLoading = false) }
                }
                .onFailure { err ->
                    _homeState.update { it.copy(moodLoading = false) }
                    showMessage(err.message ?: "Could not load ${chip.title}")
                }
        }
    }

    fun loadExplore(forceCountry: String? = null) {
        viewModelScope.launch {
            _exploreState.update { it.copy(isLoading = it.feed.shelves.isEmpty(), error = null) }
            val country = forceCountry ?: libraryStore.state.value.countryCode
            runCatching { pythonClient.getExplore(country) }
                .onSuccess { feed ->
                    _exploreState.update { it.copy(isLoading = false, error = null, feed = feed) }
                }
                .onFailure { err ->
                    _exploreState.update {
                        it.copy(isLoading = false, error = err.message ?: "Failed to load Explore")
                    }
                }
        }
    }

    fun onSearchQueryChange(newQuery: String) {
        _searchState.update {
            it.copy(
                query = newQuery,
                hasSubmitted = if (newQuery.isBlank()) false else it.hasSubmitted,
                response = if (newQuery.isBlank()) null else it.response
            )
        }
        suggestionJob?.cancel()
        if (newQuery.trim().length < 2) {
            _searchState.update { it.copy(suggestions = emptyList()) }
            return
        }
        suggestionJob = viewModelScope.launch {
            delay(260L)
            runCatching { pythonClient.getSearchSuggestions(newQuery.trim()) }
                .onSuccess { list ->
                    _searchState.update { it.copy(suggestions = list) }
                }
        }
    }

    fun submitSearch(query: String = _searchState.value.query, filter: String = _searchState.value.selectedFilter) {
        val q = query.trim()
        if (q.isBlank()) return
        libraryStore.addRecentSearch(q)
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _searchState.update {
                it.copy(
                    query = q,
                    selectedFilter = filter,
                    isLoading = true,
                    error = null,
                    hasSubmitted = true,
                    suggestions = emptyList()
                )
            }
            runCatching { pythonClient.search(q, filter) }
                .onSuccess { res ->
                    _searchState.update { it.copy(isLoading = false, response = res, error = null) }
                }
                .onFailure { err ->
                    _searchState.update {
                        it.copy(isLoading = false, error = err.message ?: "Search failed")
                    }
                }
        }
    }

    fun setSearchFilter(filter: String) {
        if (_searchState.value.selectedFilter == filter) return
        _searchState.update { it.copy(selectedFilter = filter) }
        if (_searchState.value.query.isNotBlank()) {
            submitSearch(_searchState.value.query, filter)
        }
    }

    fun clearSearch() {
        suggestionJob?.cancel()
        searchJob?.cancel()
        _searchState.value = SearchUiState()
    }

    fun loadAlbum(browseId: String) {
        viewModelScope.launch {
            _albumState.value = DetailUiState.Loading
            runCatching { pythonClient.getAlbum(browseId) }
                .onSuccess { _albumState.value = DetailUiState.Success(it) }
                .onFailure { _albumState.value = DetailUiState.Error(it.message ?: "Failed to load album") }
        }
    }

    fun loadPlaylist(playlistId: String) {
        viewModelScope.launch {
            _playlistState.value = DetailUiState.Loading
            runCatching { pythonClient.getPlaylist(playlistId) }
                .onSuccess { _playlistState.value = DetailUiState.Success(it) }
                .onFailure { _playlistState.value = DetailUiState.Error(it.message ?: "Failed to load playlist") }
        }
    }

    fun loadArtist(channelId: String) {
        viewModelScope.launch {
            _artistState.value = DetailUiState.Loading
            runCatching { pythonClient.getArtist(channelId) }
                .onSuccess { _artistState.value = DetailUiState.Success(it) }
                .onFailure { _artistState.value = DetailUiState.Error(it.message ?: "Failed to load artist") }
        }
    }

    fun loadMoodDetail(params: String, title: String) {
        viewModelScope.launch {
            _moodDetailState.value = DetailUiState.Loading
            runCatching { pythonClient.getMoodFeed(params, title) }
                .onSuccess { _moodDetailState.value = DetailUiState.Success(title to it) }
                .onFailure { _moodDetailState.value = DetailUiState.Error(it.message ?: "Failed to load mood") }
        }
    }

    // ---- Settings actions ----

    fun setAudioQuality(quality: AudioQuality) {
        libraryStore.setAudioQuality(quality)
        showMessage("Audio quality set to ${quality.label}")
    }

    fun setCountry(countryCode: String) {
        libraryStore.setCountryCode(countryCode)
        viewModelScope.launch {
            runCatching { pythonClient.setLocation(countryCode) }
                .onSuccess { _engineStatus.value = it }
            loadHome(isRefresh = true)
            loadExplore(forceCountry = countryCode)
        }
        showMessage("Region updated to $countryCode")
    }

    fun setAutoplayRadio(enabled: Boolean) {
        libraryStore.setAutoplayRadio(enabled)
    }

    fun toggleLocalServer(enabled: Boolean) {
        libraryStore.setLocalServerEnabled(enabled)
        viewModelScope.launch {
            runCatching { pythonClient.setLocalServerEnabled(enabled) }
                .onSuccess {
                    _engineStatus.value = it
                    showMessage(if (it.localServerRunning) "Local API active at ${it.localServerUrl}" else "Local API server stopped")
                }
        }
    }

    fun clearStreamCache() {
        viewModelScope.launch {
            runCatching { pythonClient.clearStreamCache() }
                .onSuccess { count ->
                    refreshEngineStatus()
                    showMessage("Cleared $count cached audio streams")
                }
        }
    }

    // ---- YouTube Music Account Login & 2-Way Sync ----

    fun clearLoginError() {
        _loginError.value = null
    }

    fun loginWithCookie(
        cookie: String,
        userAgent: String,
        authUser: String,
        visitorId: String,
        brandUser: String,
        onSuccess: () -> Unit
    ) {
        if (_isLoggingIn.value) return
        viewModelScope.launch {
            _isLoggingIn.value = true
            _loginError.value = null
            runCatching {
                pythonClient.loginWithCookie(
                    cookie = cookie,
                    userAgent = userAgent,
                    authUser = authUser,
                    visitorId = visitorId,
                    brandUser = brandUser
                )
            }.onSuccess { acc ->
                _accountState.value = acc
                _isLoggingIn.value = false
                refreshEngineStatus()
                showMessage("Signed in as ${acc.accountName} • Syncing YouTube Music...")
                onSuccess()
                syncYouTubeMusicLibrary(silent = false)
                loadHome(isRefresh = true)
            }.onFailure { err ->
                _isLoggingIn.value = false
                _loginError.value = err.message ?: "Login YouTube Music gagal"
            }
        }
    }

    fun loginWithRawHeaders(
        headersRaw: String,
        brandUser: String = "",
        onSuccess: () -> Unit
    ) {
        if (_isLoggingIn.value) return
        viewModelScope.launch {
            _isLoggingIn.value = true
            _loginError.value = null
            runCatching {
                pythonClient.loginWithRawHeaders(headersRaw = headersRaw, brandUser = brandUser)
            }.onSuccess { acc ->
                _accountState.value = acc
                _isLoggingIn.value = false
                refreshEngineStatus()
                showMessage("Signed in as ${acc.accountName} • Syncing YouTube Music...")
                onSuccess()
                syncYouTubeMusicLibrary(silent = false)
                loadHome(isRefresh = true)
            }.onFailure { err ->
                _isLoggingIn.value = false
                _loginError.value = err.message ?: "Header/Cookie tidak valid"
            }
        }
    }

    fun logout(onWebViewCookiesCleared: (() -> Unit)? = null) {
        viewModelScope.launch {
            runCatching { pythonClient.logout() }
                .onSuccess { acc ->
                    _accountState.value = acc
                    libraryStore.clearCloudData()
                    onWebViewCookiesCleared?.invoke()
                    refreshEngineStatus()
                    loadHome(isRefresh = true)
                    showMessage("Signed out from YouTube Music")
                }
        }
    }

    fun syncYouTubeMusicLibrary(silent: Boolean = false) {
        if (!_accountState.value.loggedIn || _isSyncingLibrary.value) return
        viewModelScope.launch {
            _isSyncingLibrary.value = true
            runCatching { pythonClient.getSyncedLibrary() }
                .onSuccess { synced ->
                    libraryStore.applySyncedLibrary(synced)
                    _isSyncingLibrary.value = false
                    if (!silent) {
                        showMessage(
                            "Synced ${synced.likedTracks.size} liked songs & ${synced.playlists.size} playlists"
                        )
                    }
                }
                .onFailure { err ->
                    _isSyncingLibrary.value = false
                    if (!silent) {
                        showMessage("Sync gagal: ${err.message ?: "coba lagi"}")
                    }
                }
        }
    }

    fun toggleLikeSynced(track: Track) {
        val willLike = !libraryStore.state.value.isLiked(track.videoId)
        libraryStore.toggleLike(track)
        showMessage(if (willLike) "Added to Liked Music" else "Removed from Liked Music")
        if (_accountState.value.loggedIn) {
            viewModelScope.launch {
                runCatching {
                    pythonClient.rateSong(track.videoId, if (willLike) "LIKE" else "INDIFFERENT")
                }
            }
        }
    }

    fun toggleDislikeSynced(videoId: String) {
        val willDislike = !libraryStore.state.value.isDisliked(videoId)
        libraryStore.toggleDislike(videoId)
        if (_accountState.value.loggedIn) {
            viewModelScope.launch {
                runCatching {
                    pythonClient.rateSong(videoId, if (willDislike) "DISLIKE" else "INDIFFERENT")
                }
            }
        }
    }

    fun toggleSaveCollectionSynced(collection: SavedCollection, audioPlaylistId: String = "") {
        val willSave = !libraryStore.state.value.isSaved(collection.id)
        libraryStore.toggleSavedCollection(collection)
        val msg = when {
            collection.kind == "artist" && willSave -> "Subscribed to ${collection.title}"
            collection.kind == "artist" -> "Unsubscribed from ${collection.title}"
            willSave -> "Saved to Library"
            else -> "Removed from Library"
        }
        showMessage(msg)

        if (_accountState.value.loggedIn) {
            viewModelScope.launch {
                runCatching {
                    when (collection.kind) {
                        "artist" -> pythonClient.subscribeArtist(collection.id, willSave)
                        "playlist" -> pythonClient.ratePlaylist(collection.id, willSave)
                        "album" -> {
                            val pid = audioPlaylistId.ifBlank { collection.id }
                            if (pid.isNotBlank()) pythonClient.ratePlaylist(pid, willSave)
                        }
                    }
                }
            }
        }
    }

    fun createPlaylistSynced(name: String, initialTrack: Track? = null) {
        if (_accountState.value.loggedIn) {
            viewModelScope.launch {
                runCatching {
                    pythonClient.createYtmPlaylist(
                        title = name,
                        description = "Created with Zound",
                        privacy = "PRIVATE",
                        videoId = initialTrack?.videoId.orEmpty()
                    )
                }.onSuccess {
                    showMessage("Created YouTube Music playlist \"$name\"")
                    syncYouTubeMusicLibrary(silent = true)
                }.onFailure {
                    // Fallback to local playlist if network fails
                    libraryStore.createPlaylist(name, initialTrack)
                    showMessage("Saved locally as \"$name\" (cloud sync unavailable)")
                }
            }
        } else {
            libraryStore.createPlaylist(name, initialTrack)
            showMessage("Created playlist \"$name\"")
        }
    }

    fun addTrackToCloudPlaylist(playlist: CloudPlaylist, track: Track) {
        viewModelScope.launch {
            runCatching {
                pythonClient.addToYtmPlaylist(playlist.playlistId, track.videoId)
            }.onSuccess {
                showMessage("Added to \"${playlist.title}\" on YouTube Music")
                syncYouTubeMusicLibrary(silent = true)
            }.onFailure { err ->
                showMessage("Gagal menambahkan ke playlist: ${err.message}")
            }
        }
    }

    fun deleteCloudPlaylist(playlistId: String, title: String, onDone: () -> Unit) {
        viewModelScope.launch {
            runCatching {
                pythonClient.deleteYtmPlaylist(playlistId)
            }.onSuccess {
                showMessage("Deleted \"$title\" from YouTube Music")
                syncYouTubeMusicLibrary(silent = true)
                onDone()
            }.onFailure { err ->
                showMessage("Gagal menghapus playlist: ${err.message}")
            }
        }
    }

    companion object {
        fun factory(container: ZoundAppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ZoundViewModel(container) as T
                }
            }
    }
}
