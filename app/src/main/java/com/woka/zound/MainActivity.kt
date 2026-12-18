package com.woka.zound

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.woka.zound.data.model.SavedCollection
import com.woka.zound.data.model.Shelf
import com.woka.zound.data.model.ShelfItem
import com.woka.zound.data.model.Track
import com.woka.zound.player.ZoundPlaybackService
import com.woka.zound.ui.ZoundViewModel
import com.woka.zound.ui.components.AddToPlaylistSheet
import com.woka.zound.ui.components.TrackActionSheet
import com.woka.zound.ui.player.ZoundFullScreenPlayer
import com.woka.zound.ui.player.ZoundMiniPlayer
import com.woka.zound.ui.screens.*
import com.woka.zound.ui.theme.*

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        requestNotificationPermissionIfNeeded()

        val container = (application as ZoundApplication).container
        if (intent?.getBooleanExtra(ZoundPlaybackService.EXTRA_OPEN_PLAYER, false) == true) {
            container.playerController.setPlayerExpanded(true)
        }

        setContent {
            ZoundTheme {
                val vm: ZoundViewModel = viewModel(factory = ZoundViewModel.factory(container))
                ZoundRootApp(vm = vm)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(ZoundPlaybackService.EXTRA_OPEN_PLAYER, false)) {
            (application as ZoundApplication).container.playerController.setPlayerExpanded(true)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

private enum class BottomTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    EXPLORE("explore", "Explore", Icons.Rounded.Explore, Icons.Outlined.Explore),
    SEARCH("search", "Search", Icons.Rounded.Search, Icons.Outlined.Search),
    LIBRARY("library", "Library", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic)
}

@Composable
private fun ZoundRootApp(vm: ZoundViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val homeState by vm.homeState.collectAsStateWithLifecycle()
    val exploreState by vm.exploreState.collectAsStateWithLifecycle()
    val searchState by vm.searchState.collectAsStateWithLifecycle()
    val libraryState by vm.libraryState.collectAsStateWithLifecycle()
    val playerState by vm.playerState.collectAsStateWithLifecycle()
    val engineStatus by vm.engineStatus.collectAsStateWithLifecycle()
    val accountState by vm.accountState.collectAsStateWithLifecycle()
    val isSyncingLibrary by vm.isSyncingLibrary.collectAsStateWithLifecycle()
    val isLoggingIn by vm.isLoggingIn.collectAsStateWithLifecycle()
    val loginError by vm.loginError.collectAsStateWithLifecycle()
    val albumState by vm.albumState.collectAsStateWithLifecycle()
    val playlistState by vm.playlistState.collectAsStateWithLifecycle()
    val artistState by vm.artistState.collectAsStateWithLifecycle()
    val moodDetailState by vm.moodDetailState.collectAsStateWithLifecycle()

    var menuTrack by remember { mutableStateOf<Track?>(null) }
    var playlistTargetTrack by remember { mutableStateOf<Track?>(null) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showLoginScreen by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        vm.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }

    fun navigateTopTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openAlbum(browseId: String) {
        if (browseId.isBlank()) return
        vm.loadAlbum(browseId)
        navController.navigate("album/${Uri.encode(browseId)}")
    }

    fun openPlaylist(playlistId: String) {
        if (playlistId.isBlank()) return
        vm.loadPlaylist(playlistId)
        navController.navigate("playlist/${Uri.encode(playlistId)}")
    }

    fun openArtist(channelId: String) {
        if (channelId.isBlank()) return
        vm.loadArtist(channelId)
        navController.navigate("artist/${Uri.encode(channelId)}")
    }

    fun openMood(params: String, title: String) {
        if (params.isBlank()) return
        vm.loadMoodDetail(params, title)
        navController.navigate("mood/${Uri.encode(params)}/${Uri.encode(title)}")
    }

    fun handleShelfItemClick(item: ShelfItem, shelfItems: List<ShelfItem>, shelfTitle: String) {
        when (item.kind) {
            "song", "video" -> {
                if (item.videoId.isNotBlank()) {
                    val track = item.toTrack()
                    val playableList = shelfItems
                        .filter { it.videoId.isNotBlank() }
                        .map { it.toTrack() }
                    val idx = playableList.indexOfFirst { it.videoId == track.videoId }
                    if (playableList.size > 1 && idx >= 0) {
                        vm.playerController.playTrack(
                            track = track,
                            queue = playableList,
                            startIndex = idx,
                            queueTitle = shelfTitle,
                            startRadioIfSingle = false
                        )
                    } else {
                        vm.playerController.playTrack(
                            track = track,
                            queue = listOf(track),
                            startIndex = 0,
                            queueTitle = shelfTitle,
                            startRadioIfSingle = true
                        )
                    }
                }
            }
            "album" -> openAlbum(item.browseId)
            "artist" -> openArtist(item.browseId)
            "playlist" -> openPlaylist(item.playlistId.ifBlank { item.browseId })
        }
    }

    val hasMiniPlayer = playerState.currentTrack != null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ZoundBlack)
    ) {
        Scaffold(
            containerColor = ZoundBlack,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = ZoundSurfaceHigh,
                        contentColor = Color.White
                    )
                }
            },
            bottomBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Persistent Mini-Player docked directly above the bottom navigation bar
                    AnimatedVisibility(
                        visible = hasMiniPlayer && !playerState.isPlayerExpanded,
                        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                    ) {
                        val cur = playerState.currentTrack
                        ZoundMiniPlayer(
                            playerState = playerState,
                            isLiked = cur != null && libraryState.isLiked(cur.videoId),
                            onExpand = { vm.playerController.setPlayerExpanded(true) },
                            onTogglePlayPause = { vm.playerController.togglePlayPause() },
                            onSkipNext = { vm.playerController.skipNext() },
                            onSkipPrevious = { vm.playerController.skipPrevious() },
                            onToggleLike = {
                                cur?.let { vm.toggleLikeSynced(it) }
                            }
                        )
                    }

                    // Authentic YouTube Music Dark Bottom Navigation Bar
                    ZoundBottomBar(
                        currentRoute = currentRoute,
                        onSelectTab = { tab -> navigateTopTab(tab.route) }
                    )
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = BottomTab.HOME.route,
                modifier = Modifier.fillMaxSize()
            ) {
                composable(BottomTab.HOME.route) {
                    HomeScreen(
                        state = homeState,
                        account = accountState,
                        historyTracks = libraryState.historyTracks,
                        currentVideoId = playerState.currentTrack?.videoId,
                        isPlaying = playerState.isPlaying,
                        bottomPadding = innerPadding,
                        onRefresh = { vm.loadHome(isRefresh = true) },
                        onMoodChipClick = { vm.selectMoodChip(it) },
                        onSearchClick = { navigateTopTab(BottomTab.SEARCH.route) },
                        onSettingsClick = {
                            vm.refreshEngineStatus()
                            showSettingsSheet = true
                        },
                        onShelfItemClick = { item, shelf ->
                            handleShelfItemClick(item, shelf.items, shelf.title)
                        },
                        onTrackClick = { track, queue, idx, title ->
                            vm.playerController.playTrack(track, queue, idx, title, startRadioIfSingle = false)
                        },
                        onTrackMoreClick = { menuTrack = it },
                        onPlayAllShelf = { tracks, title ->
                            if (tracks.isNotEmpty()) {
                                vm.playerController.playTrack(
                                    track = tracks.first(),
                                    queue = tracks,
                                    startIndex = 0,
                                    queueTitle = title,
                                    startRadioIfSingle = false
                                )
                            }
                        }
                    )
                }

                composable(BottomTab.EXPLORE.route) {
                    ExploreScreen(
                        state = exploreState,
                        account = accountState,
                        currentVideoId = playerState.currentTrack?.videoId,
                        isPlaying = playerState.isPlaying,
                        bottomPadding = innerPadding,
                        onRetry = { vm.loadExplore() },
                        onSearchClick = { navigateTopTab(BottomTab.SEARCH.route) },
                        onSettingsClick = {
                            vm.refreshEngineStatus()
                            showSettingsSheet = true
                        },
                        onShelfItemClick = { item, shelf ->
                            handleShelfItemClick(item, shelf.items, shelf.title)
                        },
                        onTrackMoreClick = { menuTrack = it },
                        onPlayAllShelf = { tracks, title ->
                            if (tracks.isNotEmpty()) {
                                vm.playerController.playTrack(tracks.first(), tracks, 0, title, false)
                            }
                        },
                        onMoodClick = { chip -> openMood(chip.params, chip.title) }
                    )
                }

                composable(BottomTab.SEARCH.route) {
                    SearchScreen(
                        state = searchState,
                        recentSearches = libraryState.recentSearches,
                        currentVideoId = playerState.currentTrack?.videoId,
                        isPlaying = playerState.isPlaying,
                        bottomPadding = innerPadding,
                        onQueryChange = { vm.onSearchQueryChange(it) },
                        onSubmit = { vm.submitSearch(it) },
                        onFilterSelect = { vm.setSearchFilter(it) },
                        onClear = { vm.clearSearch() },
                        onRemoveRecent = { vm.libraryStore.removeRecentSearch(it) },
                        onItemClick = { item, sectionItems ->
                            handleShelfItemClick(item, sectionItems, searchState.query.ifBlank { "Search" })
                        },
                        onStartRadio = { vm.playerController.startRadio(it) },
                        onTrackMoreClick = { menuTrack = it }
                    )
                }

                composable(BottomTab.LIBRARY.route) {
                    LibraryScreen(
                        library = libraryState,
                        account = accountState,
                        isSyncing = isSyncingLibrary,
                        currentVideoId = playerState.currentTrack?.videoId,
                        isPlaying = playerState.isPlaying,
                        bottomPadding = innerPadding,
                        onSearchClick = { navigateTopTab(BottomTab.SEARCH.route) },
                        onSettingsClick = {
                            vm.refreshEngineStatus()
                            showSettingsSheet = true
                        },
                        onSignInClick = {
                            vm.clearLoginError()
                            showLoginScreen = true
                        },
                        onSyncNowClick = { vm.syncYouTubeMusicLibrary(silent = false) },
                        onOpenLikedMusic = { navController.navigate("liked") },
                        onPlayLikedMusic = {
                            val liked = libraryState.likedTracks
                            if (liked.isNotEmpty()) {
                                vm.playerController.playTrack(liked.first(), liked, 0, "Liked Music", false)
                            }
                        },
                        onOpenCloudPlaylist = { pl -> openPlaylist(pl.playlistId) },
                        onOpenLocalPlaylist = { pl ->
                            navController.navigate("local_playlist/${Uri.encode(pl.id)}")
                        },
                        onCreatePlaylist = { name -> vm.createPlaylistSynced(name) },
                        onOpenSavedCollection = { col ->
                            when (col.kind) {
                                "album" -> openAlbum(col.id)
                                "artist" -> openArtist(col.id)
                                else -> openPlaylist(col.id)
                            }
                        },
                        onTrackClick = { track, queue, idx, title ->
                            vm.playerController.playTrack(track, queue, idx, title, false)
                        },
                        onTrackMoreClick = { menuTrack = it },
                        onClearHistory = {
                            vm.libraryStore.clearHistory()
                            vm.showMessage("Cleared listening history")
                        }
                    )
                }

                composable(
                    route = "album/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.StringType })
                ) { entry ->
                    val id = Uri.decode(entry.arguments?.getString("id").orEmpty())
                    AlbumDetailRoute(
                        state = albumState,
                        isSaved = { libraryState.isSaved(it) },
                        currentVideoId = playerState.currentTrack?.videoId,
                        isPlaying = playerState.isPlaying,
                        bottomPadding = innerPadding,
                        onBack = { navController.popBackStack() },
                        onRetry = { vm.loadAlbum(id) },
                        onToggleSave = { col, audioPlId ->
                            vm.toggleSaveCollectionSynced(col, audioPlId)
                        },
                        onPlayTracks = { tracks, idx, title, _ ->
                            vm.playerController.playTrack(tracks[idx], tracks, idx, title, false)
                        },
                        onTrackMoreClick = { menuTrack = it }
                    )
                }

                composable(
                    route = "playlist/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.StringType })
                ) { entry ->
                    val id = Uri.decode(entry.arguments?.getString("id").orEmpty())
                    PlaylistDetailRoute(
                        state = playlistState,
                        isSaved = { libraryState.isSaved(it) },
                        currentVideoId = playerState.currentTrack?.videoId,
                        isPlaying = playerState.isPlaying,
                        bottomPadding = innerPadding,
                        onBack = { navController.popBackStack() },
                        onRetry = { vm.loadPlaylist(id) },
                        onToggleSave = { col -> vm.toggleSaveCollectionSynced(col) },
                        onPlayTracks = { tracks, idx, title, _ ->
                            vm.playerController.playTrack(tracks[idx], tracks, idx, title, false)
                        },
                        onTrackMoreClick = { menuTrack = it }
                    )
                }

                composable(
                    route = "artist/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.StringType })
                ) { entry ->
                    val id = Uri.decode(entry.arguments?.getString("id").orEmpty())
                    ArtistDetailRoute(
                        state = artistState,
                        isSaved = { libraryState.isSaved(it) },
                        currentVideoId = playerState.currentTrack?.videoId,
                        isPlaying = playerState.isPlaying,
                        bottomPadding = innerPadding,
                        onBack = { navController.popBackStack() },
                        onRetry = { vm.loadArtist(id) },
                        onToggleSave = { col -> vm.toggleSaveCollectionSynced(col) },
                        onPlayTracks = { tracks, idx, title, _ ->
                            vm.playerController.playTrack(tracks[idx], tracks, idx, title, false)
                        },
                        onStartRadio = { vm.playerController.startRadio(it) },
                        onShelfItemClick = { item, shelf ->
                            handleShelfItemClick(item, shelf.items, shelf.title)
                        },
                        onTrackMoreClick = { menuTrack = it }
                    )
                }

                composable(
                    route = "mood/{params}/{title}",
                    arguments = listOf(
                        navArgument("params") { type = NavType.StringType },
                        navArgument("title") { type = NavType.StringType }
                    )
                ) { entry ->
                    val params = Uri.decode(entry.arguments?.getString("params").orEmpty())
                    val title = Uri.decode(entry.arguments?.getString("title").orEmpty())
                    MoodDetailRoute(
                        state = moodDetailState,
                        fallbackTitle = title,
                        currentVideoId = playerState.currentTrack?.videoId,
                        isPlaying = playerState.isPlaying,
                        bottomPadding = innerPadding,
                        onBack = { navController.popBackStack() },
                        onRetry = { vm.loadMoodDetail(params, title) },
                        onShelfItemClick = { item, shelf ->
                            handleShelfItemClick(item, shelf.items, shelf.title)
                        },
                        onTrackMoreClick = { menuTrack = it },
                        onPlayAllShelf = { tracks, shelfTitle ->
                            if (tracks.isNotEmpty()) {
                                vm.playerController.playTrack(tracks.first(), tracks, 0, shelfTitle, false)
                            }
                        }
                    )
                }

                composable("liked") {
                    val liked = libraryState.likedTracks
                    CollectionDetailScreen(
                        title = "Liked Music",
                        subtitle = "Your liked songs on Zound",
                        metaLine = "Auto playlist • ${liked.size} songs",
                        thumbnail = liked.firstOrNull()?.thumbnail.orEmpty(),
                        tracks = liked,
                        isSaved = false,
                        showSaveButton = false,
                        showTrackNumbers = false,
                        currentVideoId = playerState.currentTrack?.videoId,
                        isPlaying = playerState.isPlaying,
                        bottomPadding = innerPadding,
                        onBack = { navController.popBackStack() },
                        onPlayAll = { shuffle ->
                            val list = if (shuffle) liked.shuffled() else liked
                            if (list.isNotEmpty()) {
                                vm.playerController.playTrack(list.first(), list, 0, "Liked Music", false)
                            }
                        },
                        onToggleSave = {},
                        onTrackClick = { track, idx ->
                            vm.playerController.playTrack(track, liked, idx, "Liked Music", false)
                        },
                        onTrackMoreClick = { menuTrack = it }
                    )
                }

                composable(
                    route = "local_playlist/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.StringType })
                ) { entry ->
                    val plId = Uri.decode(entry.arguments?.getString("id").orEmpty())
                    val pl = libraryState.playlists.firstOrNull { it.id == plId }
                    if (pl != null) {
                        CollectionDetailScreen(
                            title = pl.name,
                            subtitle = "Local Zound playlist",
                            metaLine = "${pl.tracks.size} songs",
                            thumbnail = pl.tracks.firstOrNull()?.thumbnail.orEmpty(),
                            tracks = pl.tracks,
                            isSaved = false,
                            showSaveButton = false,
                            showTrackNumbers = false,
                            currentVideoId = playerState.currentTrack?.videoId,
                            isPlaying = playerState.isPlaying,
                            bottomPadding = innerPadding,
                            onBack = { navController.popBackStack() },
                            onPlayAll = { shuffle ->
                                val list = if (shuffle) pl.tracks.shuffled() else pl.tracks
                                if (list.isNotEmpty()) {
                                    vm.playerController.playTrack(list.first(), list, 0, pl.name, false)
                                }
                            },
                            onToggleSave = {},
                            onTrackClick = { track, idx ->
                                vm.playerController.playTrack(track, pl.tracks, idx, pl.name, false)
                            },
                            onTrackMoreClick = { menuTrack = it },
                            onDeletePlaylist = {
                                vm.libraryStore.deletePlaylist(pl.id)
                                vm.showMessage("Deleted \"${pl.name}\"")
                                navController.popBackStack()
                            }
                        )
                    }
                }
            }
        }

        // Full-Screen Now Playing Overlay
        AnimatedVisibility(
            visible = playerState.isPlayerExpanded && playerState.currentTrack != null,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(320)
            ) + fadeIn(tween(220)),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(260)
            ) + fadeOut(tween(180))
        ) {
            val cur = playerState.currentTrack
            if (cur != null) {
                ZoundFullScreenPlayer(
                    playerState = playerState,
                    isLiked = libraryState.isLiked(cur.videoId),
                    isDisliked = libraryState.isDisliked(cur.videoId),
                    autoplayRadio = libraryState.autoplayRadio,
                    onCollapse = { vm.playerController.setPlayerExpanded(false) },
                    onTogglePlayPause = { vm.playerController.togglePlayPause() },
                    onSkipNext = { vm.playerController.skipNext() },
                    onSkipPrevious = { vm.playerController.skipPrevious() },
                    onSeekTo = { vm.playerController.seekTo(it) },
                    onToggleShuffle = { vm.playerController.toggleShuffle() },
                    onCycleRepeat = { vm.playerController.cycleRepeatMode() },
                    onToggleLike = { vm.toggleLikeSynced(cur) },
                    onToggleDislike = { vm.toggleDislikeSynced(cur.videoId) },
                    onStartRadio = {
                        vm.playerController.startRadio(it)
                        vm.showMessage("Starting radio for ${it.title}")
                    },
                    onAddToPlaylist = { playlistTargetTrack = it },
                    onOpenTrackMenu = { menuTrack = it },
                    onJumpQueueIndex = { vm.playerController.jumpToQueueIndex(it) },
                    onRemoveQueueIndex = { vm.playerController.removeFromQueue(it) },
                    onToggleAutoplay = { vm.setAutoplayRadio(it) },
                    onSetSleepTimer = { mins ->
                        vm.playerController.setSleepTimer(mins)
                        vm.showMessage(if (mins != null) "Sleep timer set for $mins min" else "Sleep timer turned off")
                    },
                    onRetryPlayback = { vm.playerController.retryCurrent() },
                    onArtistClick = { artistId -> openArtist(artistId) },
                    onRelatedItemClick = { item, shelf ->
                        handleShelfItemClick(item, shelf.items, shelf.title)
                    }
                )
            }
        }
        // Full-Screen In-App YouTube Music Google Login Overlay
        AnimatedVisibility(
            visible = showLoginScreen,
            enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(280)) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(240)) + fadeOut()
        ) {
            YouTubeMusicLoginScreen(
                isLoggingIn = isLoggingIn,
                loginError = loginError,
                onClearError = { vm.clearLoginError() },
                onDismiss = { showLoginScreen = false },
                onLoginWithCookie = { cookie, ua, authUser, visitorId, brandUser ->
                    vm.loginWithCookie(
                        cookie = cookie,
                        userAgent = ua,
                        authUser = authUser,
                        visitorId = visitorId,
                        brandUser = brandUser,
                        onSuccess = { showLoginScreen = false }
                    )
                },
                onLoginWithRawHeaders = { raw, brandUser ->
                    vm.loginWithRawHeaders(
                        headersRaw = raw,
                        brandUser = brandUser,
                        onSuccess = { showLoginScreen = false }
                    )
                }
            )
        }
    }

    // Track Context Action Bottom Sheet
    menuTrack?.let { track ->
        TrackActionSheet(
            track = track,
            isLiked = libraryState.isLiked(track.videoId),
            onDismiss = { menuTrack = null },
            onStartRadio = {
                vm.playerController.startRadio(track)
                vm.showMessage("Starting radio for ${track.title}")
            },
            onPlayNext = {
                vm.playerController.playNext(track)
                vm.showMessage("Will play next")
            },
            onAddToQueue = {
                vm.playerController.addToQueue(track)
                vm.showMessage("Added to queue")
            },
            onToggleLike = { vm.toggleLikeSynced(track) },
            onAddToPlaylist = { playlistTargetTrack = track },
            onGoToArtist = { id ->
                vm.playerController.setPlayerExpanded(false)
                openArtist(id)
            },
            onGoToAlbum = { id ->
                vm.playerController.setPlayerExpanded(false)
                openAlbum(id)
            }
        )
    }

    // Save to Playlist Sheet (supports both YouTube Music Cloud Playlists & Local Playlists!)
    playlistTargetTrack?.let { track ->
        AddToPlaylistSheet(
            track = track,
            playlists = libraryState.playlists,
            cloudPlaylists = libraryState.cloudPlaylists,
            isLoggedIn = accountState.loggedIn,
            onDismiss = { playlistTargetTrack = null },
            onSelectPlaylist = { pl ->
                vm.libraryStore.addTrackToPlaylist(pl.id, track)
                vm.showMessage("Added to \"${pl.name}\"")
            },
            onSelectCloudPlaylist = { pl ->
                vm.addTrackToCloudPlaylist(pl, track)
            },
            onCreatePlaylist = { name ->
                vm.createPlaylistSynced(name, initialTrack = track)
            }
        )
    }

    // Settings & Account Sync Sheet
    if (showSettingsSheet) {
        SettingsSheet(
            library = libraryState,
            account = accountState,
            isSyncing = isSyncingLibrary,
            cachedStreamCount = engineStatus.cachedStreams,
            onDismiss = { showSettingsSheet = false },
            onSignInClick = {
                vm.clearLoginError()
                showLoginScreen = true
            },
            onSyncNowClick = { vm.syncYouTubeMusicLibrary(silent = false) },
            onLogoutClick = {
                vm.logout(onWebViewCookiesCleared = { clearYouTubeMusicWebViewCookies() })
            },
            onQualitySelect = { vm.setAudioQuality(it) },
            onCountrySelect = { vm.setCountry(it) },
            onToggleAutoplay = { vm.setAutoplayRadio(it) },
            onClearStreamCache = { vm.clearStreamCache() }
        )
    }
}

@Composable
private fun ZoundBottomBar(
    currentRoute: String?,
    onSelectTab: (BottomTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ZoundNavBar)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(color = ZoundDivider, thickness = 0.5.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomTab.entries.forEach { tab ->
                val selected = currentRoute == tab.route
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelectTab(tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = tab.label,
                        tint = if (selected) Color.White else ZoundTextSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (selected) Color.White else ZoundTextSecondary
                    )
                }
            }
        }
    }
}
