package com.auralis.app.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralis.app.data.db.PlaylistEntity
import com.auralis.app.data.db.PlaylistEntryEntity
import com.auralis.app.data.db.PlaylistYtEntryEntity
import com.auralis.app.data.youtube.YtPlaylist
import com.auralis.app.domain.model.MusicSource
import com.auralis.app.domain.model.Track
import com.auralis.app.ui.components.LiveDot
import com.auralis.app.ui.components.LocalDockBottomInset
import com.auralis.app.ui.home.LocalHomeFeed
import com.auralis.app.data.youtube.LiveSyncState
import com.auralis.app.ui.screens.LibraryFilter
import com.auralis.app.ui.screens.LibraryPlaylistKind
import com.auralis.app.ui.screens.LibraryPlaylistRow
import com.auralis.app.ui.screens.LibrarySortOption
import com.auralis.app.ui.screens.buildLibraryPlaylists
import com.auralis.app.ui.screens.isLibraryEmpty
import com.auralis.app.ui.motion.CreamyAnimatedVisibility
import com.auralis.app.ui.motion.CreamyCrossfade
import com.auralis.app.ui.motion.creamyItemReveal
import com.auralis.app.ui.motion.pressClickable
import com.auralis.app.ui.theme.GlassTokens

private val GlassAlbumTrackOrder = compareBy<Track> { it.discNumber ?: 0 }
    .thenBy { it.trackNumber ?: Int.MAX_VALUE }
    .thenBy { it.title }

@Composable
fun GlassHomeScreen(
    sources: List<MusicSource>, tracks: List<Track>, favorites: Set<String>, currentId: String?,
    onAddMusic: () -> Unit, onScan: () -> Unit, onPlay: (Track) -> Unit, onFavorite: (Track) -> Unit,
    playlists: List<PlaylistEntity>, onAddToPlaylist: (Long, Track) -> Unit,
    modifier: Modifier, scanning: Boolean, onPlayNext: (Track) -> Unit,
    onOpenSettings: () -> Unit = {},
    avatarUrl: String? = null, accountName: String? = null,
    libraryPlaylists: List<LibraryPlaylistRow> = emptyList(),
    onOpenPlaylist: (Long) -> Unit = {},
    onOpenYouTubePlaylist: (YtPlaylist) -> Unit = {},
    onOpenLibrary: () -> Unit = {},
    onOpenExplore: () -> Unit = {},
) {
    LocalHomeFeed(
        sources = sources,
        tracks = tracks,
        favorites = favorites,
        currentId = currentId,
        libraryPlaylists = libraryPlaylists,
        scanning = scanning,
        avatarUrl = avatarUrl,
        accountName = accountName,
        playlists = playlists,
        onAddMusic = onAddMusic,
        onScan = onScan,
        onPlay = onPlay,
        onFavorite = onFavorite,
        onPlayNext = onPlayNext,
        onAddToPlaylist = onAddToPlaylist,
        onOpenSettings = onOpenSettings,
        onOpenPlaylist = onOpenPlaylist,
        onOpenYouTubePlaylist = onOpenYouTubePlaylist,
        onOpenLibrary = onOpenLibrary,
        onOpenExplore = onOpenExplore,
        modifier = modifier,
    )
}
@Composable
fun GlassLibraryScreen(
    tracks: List<Track>, favorites: Set<String>, sources: List<MusicSource>, playlists: List<PlaylistEntity>, currentId: String?,
    onAddMusic: () -> Unit, onScan: () -> Unit, onPlay: (Track) -> Unit, onFavorite: (Track) -> Unit,
    onCreatePlaylist: (String) -> Unit, onAddToPlaylist: (Long, Track) -> Unit, modifier: Modifier,
    onQueue: (Track) -> Unit, onPlayAlbum: (List<Track>) -> Unit, onQueueAlbum: (List<Track>) -> Unit,
    onQueuePlaylist: (Long) -> Unit, scanning: Boolean, onPlayNext: (Track) -> Unit,
    onOpenSettings: () -> Unit = {},
    youtubeEnabled: Boolean = false,
    youtubeLiked: List<Track> = emptyList(),
    youtubePlaylists: List<com.auralis.app.data.youtube.YtPlaylist> = emptyList(),
    onPlayYouTubeTrack: (Track) -> Unit = onPlay,
    onOpenYouTubePlaylist: (com.auralis.app.data.youtube.YtPlaylist) -> Unit = {},
    onRefreshYouTubeLibrary: () -> Unit = {},
    downloads: List<Track> = emptyList(),
    onOpenHistory: () -> Unit = {},
    onOpenPlaylist: (Long) -> Unit = {},
    onImportSpotify: () -> Unit = {},
    spotifyImports: List<com.auralis.app.data.db.SpotifyImportEntity> = emptyList(),
    onOpenImport: (Long) -> Unit = {},
    onAutoFixTags: () -> Unit = {},
    playlistEntries: List<PlaylistEntryEntity> = emptyList(),
    playlistYtEntries: List<PlaylistYtEntryEntity> = emptyList(),
    profileImageUrl: String? = null,
    accountName: String? = null,
    librarySort: String = LibrarySortOption.CUSTOM.id,
    libraryGridView: Boolean = false,
    onLibrarySortChange: (String) -> Unit = {},
    onLibraryGridChange: (Boolean) -> Unit = {},
    onRenamePlaylist: (Long, String) -> Unit = { _, _ -> },
    onDeletePlaylist: (Long) -> Unit = {},
    onPlayPlaylist: (Long) -> Unit = {},
    onShufflePlaylist: (Long) -> Unit = {},
    /** Non-null when the account playlist fetch failed; the list shows a retry row instead of "none". */
    youtubeLibraryError: String? = null,
    onRetryYouTubeLibrary: () -> Unit = {},
    /** True when YouTube Music is connected *and* a session is usable. Suppresses the empty state. */
    youtubeSignedIn: Boolean = false,
    /** First-load / background refresh indicator; keeps the empty state from flashing. */
    youtubeLibraryLoading: Boolean = false,
    /** False until persisted settings have been read once. */
    libraryReady: Boolean = true,
    /** False when local audio access was denied: the Local Files tile offers the permission instead. */
    hasAudioPermission: Boolean = true,
    onRequestAudioPermission: () -> Unit = {},
    /** Starts a YouTube song *and* queues the rest of the list it was tapped in. */
    onPlayYouTubeTrackFrom: (Track, List<Track>) -> Unit = { track, _ -> onPlayYouTubeTrack(track) },
    /** Plays a YouTube playlist without opening its detail page. */
    onPlayYouTubePlaylist: (com.auralis.app.data.youtube.YtPlaylist) -> Unit = onOpenYouTubePlaylist,
    /** The YouTube song currently resolving a stream; its row shows a spinner instead of Play. */
    youtubeResolvingId: String? = null,
    /** Live-sync state shown as a tiny marker on the Liked Songs tile (both themes). */
    liveSyncState: LiveSyncState = LiveSyncState.Disabled,
    liveSyncPulse: Long = 0L,
    /** Whole-list tap handlers: each section queues its own list, never the whole library. */
    onPlayLiked: (Track) -> Unit = onPlay,
    onPlayLocal: (Track) -> Unit = onPlay,
    onPlayDownloaded: (Track) -> Unit = onPlay,
    /** Artists the signed-in account follows; the section stays hidden while this is empty. */
    followedArtists: List<LibraryArtist> = emptyList(),
) {
    val sort = LibrarySortOption.fromId(librarySort)
    var filter by remember { mutableStateOf<LibraryFilter?>(null) }
    var section by remember { mutableStateOf<GlassLibrarySection?>(null) }
    var query by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var plusOpen by remember { mutableStateOf(false) }
    var sortSheetOpen by remember { mutableStateOf(false) }
    var itemSheet by remember { mutableStateOf<LibraryPlaylistRow?>(null) }
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<LibraryPlaylistRow?>(null) }
    var deleteTarget by remember { mutableStateOf<LibraryPlaylistRow?>(null) }

    LaunchedEffect(youtubeEnabled) { if (youtubeEnabled) onRefreshYouTubeLibrary() }

    val playlistRows = remember(playlists, tracks, playlistEntries, playlistYtEntries, youtubePlaylists, spotifyImports, accountName, sort, query, filter) {
        val all = buildLibraryPlaylists(playlists, tracks, playlistEntries, playlistYtEntries, youtubePlaylists, spotifyImports, accountName, sort)
        val scoped = when (filter) {
            LibraryFilter.BY_ME -> all.filter { it.kind == LibraryPlaylistKind.LOCAL }
            else -> all
        }
        if (query.isBlank()) scoped else scoped.filter { it.name.contains(query, ignoreCase = true) }
    }
    val localSongs = remember(tracks, query) {
        if (query.isBlank()) tracks else tracks.filter {
            it.title.contains(query, ignoreCase = true) || it.artist.contains(query, ignoreCase = true) || it.album.contains(query, ignoreCase = true)
        }
    }
    val likedMerged = remember(tracks, favorites, youtubeLiked) { (youtubeLiked + tracks.filter { it.id in favorites }).distinctBy { it.id } }
    // Connected + signed in means the Library always has content; never replace it with the
    // "choose a folder / scan" state, even if local audio access was denied.
    val youtubeActive = youtubeEnabled && youtubeSignedIn
    val libraryEmpty = isLibraryEmpty(
        youtubeEnabled = youtubeEnabled,
        youtubeSignedIn = youtubeSignedIn,
        localTracks = tracks.size,
        playlists = playlists.size,
        youtubePlaylists = youtubePlaylists.size,
        downloads = downloads.size,
        youtubeLiked = youtubeLiked.size,
        spotifyImports = spotifyImports.size,
        youtubeError = youtubeLibraryError,
    )
    // Liked Songs mixes YouTube streams and local favourites: playLiked queues the exact merged list.
    val likedOnPlay: (Track) -> Unit = onPlayLiked

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val chromeHeight = statusTop + LibraryChromeBodyHeight
    val showingEmptyState = filter == null && section == null && libraryEmpty && libraryReady
    val showingList = section == null && !showingEmptyState
    // The large title is a list item; once it has scrolled under the top chrome, the chrome's glass
    // bar takes over and carries the title.
    val collapsed by remember(showingList, chromeHeight) {
        derivedStateOf {
            showingList && (
                listState.firstVisibleItemIndex > 0 ||
                    listState.firstVisibleItemScrollOffset > with(density) { (chromeHeight + 24.dp).toPx() }
                )
        }
    }
    val followedShown = remember(followedArtists, query) {
        if (query.isBlank()) followedArtists else followedArtists.filter { it.name.contains(query, ignoreCase = true) }
    }
    val artistFilterRows = remember(tracks, followedShown, filter) {
        when {
            filter != LibraryFilter.ARTISTS -> emptyList<LibraryArtist>()
            followedShown.isNotEmpty() -> followedShown.distinctBy { it.name.lowercase() }
            else -> tracks.map { it.artist }.filter { it.isNotBlank() }.distinct().sorted().map { LibraryArtist(it) }
        }
    }
    val albumGroups = remember(tracks, filter) {
        if (filter != LibraryFilter.ALBUMS) emptyList<Pair<String, List<Track>>>()
        else tracks.groupBy { it.album.ifBlank { "Unknown album" } }
            .mapValues { (_, albumTracks) -> albumTracks.sortedWith(GlassAlbumTrackOrder) }
            .toSortedMap(String.CASE_INSENSITIVE_ORDER)
            .map { (album, albumTracks) -> album to albumTracks }
    }
    LaunchedEffect(searchOpen) { if (searchOpen && showingList) listState.animateScrollToItem(1) }

    Box(modifier.fillMaxSize()) {
        when {
            showingEmptyState -> Column(Modifier.fillMaxSize().padding(top = chromeHeight)) {
                GlassLibraryTitle()
                if (sources.isEmpty()) {
                    GlassEmptyState("Choose a music folder to start", "AURALIS only scans the folders you choose.", Modifier.weight(1f)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            GlassPrimaryButton("Choose a music folder", onOpenSettings, icon = Icons.Rounded.FolderOpen)
                            GlassGhostButton("Add folder", onAddMusic, icon = Icons.Rounded.FolderOpen, enabled = !scanning)
                        }
                    }
                } else GlassEmptyState("Your music, offline", "Scan songs on this device or add a folder.", Modifier.weight(1f)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        GlassPrimaryButton(if (scanning) "Scanning..." else "Scan device", onScan, enabled = !scanning)
                        GlassGhostButton("Add folder", onAddMusic, icon = Icons.Rounded.FolderOpen, enabled = !scanning)
                    }
                }
            }
            section != null -> Column(Modifier.fillMaxSize().padding(top = chromeHeight)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlassIconAction(Icons.Rounded.ArrowBack, "Back to library", { section = null })
                    Text(glassSectionTitle(requireNotNull(section) { "No active library section" }), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    CreamyAnimatedVisibility(visible = section == GlassLibrarySection.LIKED, label = "glassSectionLive") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.size(8.dp))
                            LiveDot(liveSyncState, liveSyncPulse)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    CreamyAnimatedVisibility(visible = section == GlassLibrarySection.LIKED && youtubeEnabled, label = "glassSectionRefresh") {
                        GlassGhostButton("Refresh", onRefreshYouTubeLibrary)
                    }
                }
                when (section) {
                    GlassLibrarySection.LIKED -> CreamyCrossfade(
                        targetState = likedMerged.isEmpty(),
                        modifier = Modifier.weight(1f),
                        label = "glassLikedState",
                    ) { empty ->
                        if (empty) GlassEmptyState("No liked songs yet", "Heart a song to see it here.", Modifier.fillMaxSize())
                        else GlassTrackRows(likedMerged, favorites, currentId, likedOnPlay, onFavorite, playlists, onAddToPlaylist, Modifier.fillMaxSize(), onQueue, onPlayNext, youtubeResolvingId)
                    }
                    GlassLibrarySection.LOCAL -> CreamyCrossfade(
                        targetState = localSongs.isEmpty(),
                        modifier = Modifier.weight(1f),
                        label = "glassLocalState",
                    ) { empty ->
                        if (empty) GlassEmptyState(
                            if (hasAudioPermission) "No local songs" else "Local files need access",
                            if (hasAudioPermission) "Add a folder or scan this device." else "Allow access to show songs stored on this device.",
                            Modifier.fillMaxSize(),
                        ) {
                            if (!hasAudioPermission) GlassPrimaryButton("Allow access", onRequestAudioPermission, icon = Icons.Rounded.FolderOpen)
                        }
                        else GlassTrackRows(localSongs, favorites, currentId, onPlayLocal, onFavorite, playlists, onAddToPlaylist, Modifier.fillMaxSize(), onQueue, onPlayNext)
                    }
                    GlassLibrarySection.DOWNLOADED -> CreamyCrossfade(
                        targetState = downloads.isEmpty(),
                        modifier = Modifier.weight(1f),
                        label = "glassDownloadedState",
                    ) { empty ->
                        if (empty) GlassEmptyState("No downloads yet", "Use \"Download\" on a YouTube song.", Modifier.fillMaxSize())
                        else GlassTrackRows(downloads, favorites, currentId, onPlayDownloaded, onFavorite, playlists, onAddToPlaylist, Modifier.fillMaxSize(), onQueue, onPlayNext)
                    }
                    else -> Unit
                }
            }
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = chromeHeight, bottom = 24.dp + LocalDockBottomInset.current),
            ) {
                item(key = "title") { GlassLibraryTitle() }
                if (searchOpen) {
                    item(key = "search") {
                        Box(Modifier.creamyItemReveal()) {
                            GlassSearchField(query, { query = it }, "Search your library", Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
                        }
                    }
                }
                item(key = "sort") {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            Modifier.clip(CircleShape).pressClickable { sortSheetOpen = true }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.SwapVert, null, tint = LibraryPalette.TextPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(sort.label, style = MaterialTheme.typography.labelLarge, color = LibraryPalette.TextPrimary)
                        }
                        Spacer(Modifier.weight(1f))
                        GlassIconAction(
                            if (libraryGridView) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                            if (libraryGridView) "Switch to list" else "Switch to grid",
                            { onLibraryGridChange(!libraryGridView) },
                            tint = LibraryPalette.TextPrimary,
                        )
                    }
                }
                item(key = "chips") {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val filters = LibraryFilter.entries
                        items(filters.size) { i ->
                            val option = filters[i]
                            LibraryChip(option.label, filter == option, { filter = if (filter == option) null else option; section = null })
                        }
                    }
                }
                item(key = "gap") { Spacer(Modifier.height(8.dp)) }
                when (filter) {
                    LibraryFilter.ARTISTS ->
                        items(artistFilterRows, key = { "artist-filter:" + (it.browseId ?: it.name) }) { artist -> LibraryArtistRow(artist) }
                    LibraryFilter.ALBUMS ->
                        items(albumGroups, key = { "album:" + it.first }) { (albumName, ordered) ->
                            Box(Modifier.animateItem()) {
                                LibraryFlatRow(
                                    title = albumName,
                                    subtitle = "${ordered.first().albumArtist} · ${ordered.size} songs",
                                    onClick = { onPlayAlbum(ordered) },
                                    trailing = { GlassIconAction(Icons.Rounded.QueueMusic, "Add album to queue", { onQueueAlbum(ordered) }, tint = LibraryPalette.TextSecondary) },
                                ) { GlassArtwork(ordered.first(), Modifier.fillMaxSize(), 10.dp) }
                            }
                        }
                    else -> {
                        val showTiles = filter == null
                        // Until the persisted settings and the cached playlists have been read, show a
                        // thin bar instead of an empty list (or letting the tiles flash).
                        val glassFirstLoad = !libraryReady ||
                            (youtubeActive && youtubeLibraryLoading && youtubePlaylists.isEmpty())
                        if (glassFirstLoad) {
                            item(key = "loading") {
                                Box(Modifier.creamyItemReveal()) {
                                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp))
                                }
                            }
                        }
                        if (showTiles) {
                            val tiles = listOf(
                                GlassLibraryTile(GlassTileKind.LIKED, "Liked Songs", "${likedMerged.size} songs"),
                                GlassLibraryTile(
                                    GlassTileKind.LOCAL,
                                    "Local Files",
                                    if (hasAudioPermission) "${localSongs.size} songs" else "Allow access",
                                ),
                                GlassLibraryTile(GlassTileKind.DOWNLOADED, "Downloaded", "${downloads.size} songs"),
                            )
                            // A denied audio permission only affects this tile; the rest of the Library
                            // stays usable.
                            val openTile: (GlassLibraryTile) -> Unit = { tile ->
                                if (tile.kind == GlassTileKind.LOCAL && !hasAudioPermission) onRequestAudioPermission()
                                else section = tile.kind.toSection()
                            }
                            if (libraryGridView) {
                                item(key = "tiles") {
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        tiles.forEach { tile ->
                                            LibraryGridCell(
                                                title = tile.title,
                                                subtitle = tile.subtitle,
                                                onClick = { openTile(tile) },
                                                modifier = Modifier.weight(1f),
                                                subtitleTrailing = tile.liveDot(liveSyncState, liveSyncPulse),
                                            ) { GlassTileArt(tile.kind, Modifier.fillMaxSize()) }
                                        }
                                    }
                                }
                            } else {
                                items(tiles, key = { it.kind.name }) { tile ->
                                    LibraryFlatRow(
                                        title = tile.title,
                                        subtitle = tile.subtitle,
                                        onClick = { openTile(tile) },
                                        subtitleTrailing = tile.liveDot(liveSyncState, liveSyncPulse),
                                    ) { GlassTileArt(tile.kind, Modifier.fillMaxSize()) }
                                }
                            }
                        }
                        if (youtubeLibraryError != null) {
                            item(key = "error") {
                                Box(Modifier.creamyItemReveal()) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            youtubeLibraryError,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(onClick = onRetryYouTubeLibrary) { Text("Retry") }
                                    }
                                }
                            }
                        }
                        if (playlistRows.isEmpty() && !showTiles && youtubeLibraryError == null) {
                            item(key = "none") {
                                Box(Modifier.creamyItemReveal()) {
                                    Box(Modifier.fillMaxWidth().padding(36.dp), contentAlignment = Alignment.Center) {
                                        Text("No playlists yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        if (libraryGridView) {
                            items(playlistRows.chunked(3), key = { it.first().key }) { group ->
                                Box(Modifier.animateItem()) {
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        group.forEach { row ->
                                            LibraryGridCell(
                                                title = row.name,
                                                subtitle = "Playlist • ${row.owner}",
                                                onClick = { glassOpenPlaylist(row, onOpenPlaylist, onOpenYouTubePlaylist) },
                                                modifier = Modifier.weight(1f),
                                                onLongClick = { itemSheet = row },
                                            ) { GlassPlaylistMosaic(row, Modifier.fillMaxSize()) }
                                        }
                                        repeat(3 - group.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        } else {
                            items(playlistRows, key = { it.key }) { row ->
                                Box(Modifier.animateItem()) {
                                    LibraryFlatRow(
                                        title = row.name,
                                        subtitle = "Playlist • ${row.owner}",
                                        onClick = { glassOpenPlaylist(row, onOpenPlaylist, onOpenYouTubePlaylist) },
                                        onLongClick = { itemSheet = row },
                                        trailing = { GlassIconAction(Icons.Rounded.MoreVert, "More actions for ${row.name}", { itemSheet = row }) },
                                    ) { GlassPlaylistMosaic(row, Modifier.fillMaxSize()) }
                                }
                            }
                        }
                        if (showTiles && followedShown.isNotEmpty()) {
                            item(key = "followed-heading") {
                                Box(Modifier.creamyItemReveal()) { LibrarySectionHeading("Followed artists") }
                            }
                            items(followedShown, key = { "artist:" + (it.browseId ?: it.name) }) { artist -> LibraryArtistRow(artist) }
                        }
                    }
                }
            }
        }
        LibraryTopChrome(
            collapsed = collapsed,
            statusTop = statusTop,
            searchActive = searchOpen,
            profileImageUrl = profileImageUrl,
            onSearch = { searchOpen = !searchOpen; if (!searchOpen) query = "" },
            onOpenSettings = onOpenSettings,
            onPlus = { plusOpen = true },
            plusOpen = plusOpen,
            onPlusDismiss = { plusOpen = false },
        ) {
            DropdownMenuItem(text = { Text("New playlist") }, leadingIcon = { Icon(Icons.Rounded.Add, null) }, onClick = { plusOpen = false; name = ""; creating = true })
            DropdownMenuItem(text = { Text("Import Spotify CSV") }, leadingIcon = { Icon(Icons.Rounded.Download, null) }, onClick = { plusOpen = false; onImportSpotify() })
            DropdownMenuItem(text = { Text("History") }, leadingIcon = { Icon(Icons.Rounded.MusicNote, null) }, onClick = { plusOpen = false; onOpenHistory() })
            DropdownMenuItem(text = { Text("Auto-fix tags") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { plusOpen = false; onAutoFixTags() })
        }
    }
    if (sortSheetOpen) {
        LibrarySortSheet(
            selected = sort,
            onSelect = { sortSheetOpen = false; onLibrarySortChange(it.id) },
            onDefaultOrder = { sortSheetOpen = false; onLibrarySortChange(LibrarySortOption.CUSTOM.id) },
            onDismiss = { sortSheetOpen = false },
        )
    }
    itemSheet?.let { row ->
        LibraryItemSheet(
            title = row.name,
            actions = buildList {
                add(LibrarySheetAction("Play", Icons.Rounded.QueueMusic) {
                    itemSheet = null
                    row.localPlaylistId?.let(onPlayPlaylist) ?: row.ytPlaylist?.let(onPlayYouTubePlaylist)
                })
                if (row.localPlaylistId != null) {
                    add(LibrarySheetAction("Shuffle", Icons.Rounded.Shuffle) { itemSheet = null; onShufflePlaylist(row.localPlaylistId) })
                    add(LibrarySheetAction("Rename", Icons.Rounded.Edit) { itemSheet = null; renameTarget = row })
                    add(LibrarySheetAction("Delete", Icons.Rounded.Delete) { itemSheet = null; deleteTarget = row })
                }
            },
            onDismiss = { itemSheet = null },
        )
    }
    if (creating) GlassMaterialAlertDialog(
        onDismissRequest = { creating = false },
        title = { Text("New playlist") },
        text = { GlassSearchField(name, { name = it }, "Name") },
        confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onCreatePlaylist(name); name = ""; creating = false }) { Text("Create") } },
        dismissButton = { TextButton(onClick = { creating = false }) { Text("Cancel") } },
    )
    renameTarget?.let { row ->
        var updated by remember(row.key) { mutableStateOf(row.name) }
        GlassMaterialAlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename playlist") },
            text = { GlassSearchField(updated, { updated = it }, "Name") },
            confirmButton = {
                TextButton(onClick = {
                    row.localPlaylistId?.let { if (updated.isNotBlank()) onRenamePlaylist(it, updated) }
                    renameTarget = null
                }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } },
        )
    }
    deleteTarget?.let { row ->
        GlassMaterialAlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete playlist") },
            text = { Text("Delete “${row.name}”? This cannot be undone.") },
            confirmButton = { TextButton(onClick = { row.localPlaylistId?.let(onDeletePlaylist); deleteTarget = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } },
        )
    }
}

private enum class GlassLibrarySection { LIKED, LOCAL, DOWNLOADED }

private enum class GlassTileKind { LIKED, LOCAL, DOWNLOADED }

private data class GlassLibraryTile(val kind: GlassTileKind, val title: String, val subtitle: String)

private fun GlassTileKind.toSection(): GlassLibrarySection = when (this) {
    GlassTileKind.LIKED -> GlassLibrarySection.LIKED
    GlassTileKind.LOCAL -> GlassLibrarySection.LOCAL
    GlassTileKind.DOWNLOADED -> GlassLibrarySection.DOWNLOADED
}

private fun glassSectionTitle(section: GlassLibrarySection): String = when (section) {
    GlassLibrarySection.LIKED -> "Liked Songs"
    GlassLibrarySection.LOCAL -> "Local Files"
    GlassLibrarySection.DOWNLOADED -> "Downloaded"
}

private fun glassOpenPlaylist(row: LibraryPlaylistRow, onOpenPlaylist: (Long) -> Unit, onOpenYouTubePlaylist: (com.auralis.app.data.youtube.YtPlaylist) -> Unit) {
    row.localPlaylistId?.let(onOpenPlaylist) ?: row.ytPlaylist?.let(onOpenYouTubePlaylist)
}

@Composable
private fun GlassLibraryTitle() {
    Text(
        "Your Library",
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
        style = MaterialTheme.typography.headlineLarge,
        fontWeight = FontWeight.Bold,
        color = LibraryPalette.TextPrimary,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(
            minFontSize = 20.sp,
            maxFontSize = MaterialTheme.typography.headlineLarge.fontSize,
        ),
    )
}

/** The Liked Songs tile carries the live-sync dot beside its subtitle; the other tiles carry nothing. */
private fun GlassLibraryTile.liveDot(state: LiveSyncState, pulse: Long): (@Composable () -> Unit)? =
    if (kind == GlassTileKind.LIKED) ({ LiveDot(state, pulse) }) else null

@Composable
private fun GlassTileArt(kind: GlassTileKind, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    val brush = when (kind) {
        GlassTileKind.LIKED -> Brush.linearGradient(listOf(LibraryPalette.LikedStart, LibraryPalette.LikedEnd))
        GlassTileKind.LOCAL -> Brush.linearGradient(listOf(LibraryPalette.LocalTile, LibraryPalette.LocalTile))
        GlassTileKind.DOWNLOADED -> Brush.linearGradient(listOf(LibraryPalette.DownloadedTile, LibraryPalette.DownloadedTile))
    }
    val icon = when (kind) {
        GlassTileKind.LIKED -> Icons.Rounded.Favorite
        GlassTileKind.LOCAL -> Icons.Rounded.Folder
        GlassTileKind.DOWNLOADED -> Icons.Rounded.Download
    }
    Box(modifier.clip(shape).background(brush), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = LibraryPalette.TextPrimary, modifier = Modifier.fillMaxSize(0.42f))
    }
}

@Composable
private fun GlassPlaylistMosaic(row: LibraryPlaylistRow, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Box(modifier.clip(shape)) {
        when {
            row.covers.isEmpty() && !row.coverUrl.isNullOrBlank() ->
                GlassArtwork(track = null, modifier = Modifier.fillMaxSize(), radius = 14.dp, artUri = row.coverUrl)
            row.covers.size >= 4 -> Column(Modifier.fillMaxSize()) {
                Row(Modifier.weight(1f)) {
                    GlassArtwork(row.covers[0], Modifier.weight(1f).fillMaxHeight(), 0.dp)
                    GlassArtwork(row.covers[1], Modifier.weight(1f).fillMaxHeight(), 0.dp)
                }
                Row(Modifier.weight(1f)) {
                    GlassArtwork(row.covers[2], Modifier.weight(1f).fillMaxHeight(), 0.dp)
                    GlassArtwork(row.covers[3], Modifier.weight(1f).fillMaxHeight(), 0.dp)
                }
            }
            row.covers.isNotEmpty() -> GlassArtwork(row.covers[0], Modifier.fillMaxSize(), 14.dp)
            else -> Box(Modifier.fillMaxSize().background(GlassTokens.Cream10), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.MusicNote, null, tint = GlassTokens.Cream, modifier = Modifier.fillMaxSize(0.4f))
            }
        }
    }
}
