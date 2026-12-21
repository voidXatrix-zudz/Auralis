package com.auralis.app.ui.screens

import com.auralis.app.ui.PlaylistItem
import com.auralis.app.ui.newestFirst
import com.auralis.app.domain.model.ThemeStyle
import com.auralis.app.ui.theme.LocalThemeStyle
import com.auralis.app.ui.glass.GlassLibraryScreen
import com.auralis.app.ui.glass.GlassMenu

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralis.app.data.db.PlaylistEntity
import com.auralis.app.data.db.PlaylistEntryEntity
import com.auralis.app.data.db.PlaylistYtEntryEntity
import com.auralis.app.data.db.SpotifyImportEntity
import com.auralis.app.data.db.toDomain
import com.auralis.app.data.youtube.YtPlaylist
import com.auralis.app.data.youtube.LiveSyncState
import com.auralis.app.domain.model.MusicSource
import com.auralis.app.domain.model.Track
import com.auralis.app.ui.components.AccountAvatar
import com.auralis.app.ui.components.ArtworkImage
import com.auralis.app.ui.components.ArtistAvatar
import com.auralis.app.ui.components.LiveDot
import com.auralis.app.ui.motion.CreamyAnimatedContent
import com.auralis.app.ui.motion.CreamyAnimatedVisibility
import com.auralis.app.ui.motion.creamyItemReveal
import com.auralis.app.ui.motion.pressClickable
import androidx.compose.foundation.layout.Box

/** The three persisted library orderings. */
enum class LibrarySortOption(val id: String, val label: String) {
    CUSTOM("CUSTOM", "Custom order"),
    RECENTS("RECENTS", "Recents"),
    AZ("AZ", "A-Z");

    companion object {
        fun fromId(id: String?): LibrarySortOption = entries.firstOrNull { it.id == id } ?: CUSTOM
    }
}

/** Library filter chips; tapping the active chip again clears it. */
enum class LibraryFilter(val label: String) {
    PLAYLISTS("Playlists"),
    BY_ME("By me"),
    ARTISTS("Artists"),
    ALBUMS("Albums"),
}

/** Where a library playlist came from, used for the secondary label and the row menu. */
enum class LibraryPlaylistKind { LOCAL, SPOTIFY, YOUTUBE }

/** One unified library playlist row (local, imported Spotify, or a YouTube account playlist). */
data class LibraryPlaylistRow(
    val key: String,
    val name: String,
    val owner: String,
    val kind: LibraryPlaylistKind,
    /** Up to four representative songs for the mosaic; a single song when there are not four distinct covers. */
    val covers: List<Track>,
    /** A direct cover URL (YouTube account playlists), when there are no local songs to mosaic. */
    val coverUrl: String?,
    val localPlaylistId: Long?,
    val ytPlaylist: YtPlaylist?,
    val trackCount: Int,
    val updatedAt: Long,
)

/**
 * Merges local playlists (including the ones a Spotify CSV import filled), their on-device and
 * streamed entries, and the signed-in YouTube account's playlists into one ordered list. Playlists
 * without songs are hidden. [sort] reorders the result.
 */
fun buildLibraryPlaylists(
    playlists: List<PlaylistEntity>,
    tracks: List<Track>,
    playlistEntries: List<PlaylistEntryEntity>,
    playlistYtEntries: List<PlaylistYtEntryEntity>,
    youtubePlaylists: List<YtPlaylist>,
    spotifyImports: List<SpotifyImportEntity>,
    accountName: String?,
    sort: LibrarySortOption,
): List<LibraryPlaylistRow> {
    val trackById = tracks.associateBy { it.id }
    val spotifyPlaylistIds = spotifyImports.mapNotNull { it.playlistId }.toSet()
    val ownerName = accountName?.takeIf { it.isNotBlank() } ?: "You"

    val locals = playlists.mapNotNull { playlist ->
        val ordered = ArrayList<PlaylistItem>()
        playlistEntries.asSequence().filter { it.playlistId == playlist.id }.forEach { entry ->
            trackById[entry.trackId]?.let { ordered += PlaylistItem(entry.entryId, false, it, entry.position) }
        }
        playlistYtEntries.asSequence().filter { it.playlistId == playlist.id }.forEach { entry ->
            ordered += PlaylistItem(entry.entryId, true, entry.toDomain(), entry.position)
        }
        val songs = ordered.newestFirst().map { it.track }
        if (songs.isEmpty()) return@mapNotNull null
        val kind = if (playlist.id in spotifyPlaylistIds) LibraryPlaylistKind.SPOTIFY else LibraryPlaylistKind.LOCAL
        LibraryPlaylistRow(
            key = "local-${playlist.id}",
            name = playlist.name,
            owner = if (kind == LibraryPlaylistKind.SPOTIFY) "Spotify import" else ownerName,
            kind = kind,
            covers = mosaicCovers(songs),
            coverUrl = null,
            localPlaylistId = playlist.id,
            ytPlaylist = null,
            trackCount = songs.size,
            updatedAt = playlist.updatedAt,
        )
    }

    val remote = youtubePlaylists.map { yt ->
        LibraryPlaylistRow(
            key = "yt-${yt.id}",
            name = yt.title,
            owner = accountName?.takeIf { it.isNotBlank() } ?: "YouTube Music",
            kind = LibraryPlaylistKind.YOUTUBE,
            covers = emptyList(),
            coverUrl = yt.thumbnailUrl,
            localPlaylistId = null,
            ytPlaylist = yt,
            trackCount = yt.trackCount,
            updatedAt = 0L,
        )
    }

    // Account refreshes can return the same remote playlist more than once. LazyColumn uses these
    // keys below, so collapse duplicate ids before they reach the list or Compose throws at layout.
    val merged = (locals + remote).distinctBy { it.key }
    return when (sort) {
        LibrarySortOption.CUSTOM -> merged
        LibrarySortOption.RECENTS -> merged.sortedByDescending { it.updatedAt }
        LibrarySortOption.AZ -> merged.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }
}

/** Up to four distinct covers, or a single cover when fewer than four distinct arts exist. */
private fun mosaicCovers(songs: List<Track>): List<Track> {
    val distinct = LinkedHashMap<String, Track>()
    for (song in songs) {
        val key = song.artKey ?: song.artworkUrl ?: song.id
        if (!distinct.containsKey(key)) distinct[key] = song
        if (distinct.size == 4) break
    }
    return if (distinct.size >= 4) distinct.values.toList() else listOfNotNull(songs.firstOrNull())
}

private enum class LibraryTileType { LIKED, LOCAL, DOWNLOADED }

private data class LibraryTile(val type: LibraryTileType, val title: String, val subtitle: String)

private enum class LibrarySection { LIKED, LOCAL, DOWNLOADED }

@Composable
fun LibraryScreen(
    tracks: List<Track>, favorites: Set<String>, sources: List<MusicSource>, playlists: List<PlaylistEntity>, currentId: String?,
    onAddMusic: () -> Unit, onScan: () -> Unit, onPlay: (Track) -> Unit, onFavorite: (Track) -> Unit,
    onCreatePlaylist: (String) -> Unit, onAddToPlaylist: (Long, Track) -> Unit, modifier: Modifier = Modifier,
    onQueue: (Track) -> Unit = {}, onPlayAlbum: (List<Track>) -> Unit = {}, onQueueAlbum: (List<Track>) -> Unit = {}, onQueuePlaylist: (Long) -> Unit = {}, scanning: Boolean = false, onPlayNext: (Track) -> Unit = onQueue,
    onOpenSettings: () -> Unit = {},
    youtubeEnabled: Boolean = false,
    youtubeLiked: List<Track> = emptyList(),
    youtubePlaylists: List<YtPlaylist> = emptyList(),
    onPlayYouTubeTrack: (Track) -> Unit = onPlay,
    onOpenYouTubePlaylist: (YtPlaylist) -> Unit = {},
    /** The card's small play button: streams the playlist without opening the detail page. */
    onPlayYouTubePlaylist: (YtPlaylist) -> Unit = onOpenYouTubePlaylist,
    /** The YouTube song currently resolving a stream; its row shows a spinner instead of Play. */
    youtubeResolvingId: String? = null,
    onRefreshYouTubeLibrary: () -> Unit = {},
    downloads: List<Track> = emptyList(),
    onOpenHistory: () -> Unit = {},
    onOpenPlaylist: (Long) -> Unit = {},
    onImportSpotify: () -> Unit = {},
    spotifyImports: List<SpotifyImportEntity> = emptyList(),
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
    /** True when YouTube Music is connected *and* a session is usable. Suppresses the empty hero. */
    youtubeSignedIn: Boolean = false,
    /** First-load / background refresh indicator; keeps the hero from flashing before data lands. */
    youtubeLibraryLoading: Boolean = false,
    /** False until persisted settings have been read once. */
    libraryReady: Boolean = true,
    /** False when local audio access was denied: the Local Files tile offers the permission instead. */
    hasAudioPermission: Boolean = true,
    onRequestAudioPermission: () -> Unit = {},
    /** Starts a YouTube song *and* queues the rest of the list it was tapped in. */
    onPlayYouTubeTrackFrom: (Track, List<Track>) -> Unit = { track, _ -> onPlayYouTubeTrack(track) },
    /** Live-sync state shown as a tiny marker on the Liked Songs tile (both themes). */
    liveSyncState: LiveSyncState = LiveSyncState.Disabled,
    liveSyncPulse: Long = 0L,
    /** Whole-list tap handlers: each section queues its own list, never the whole library. */
    onPlayLiked: (Track) -> Unit = onPlay,
    onPlayLocal: (Track) -> Unit = onPlay,
    onPlayDownloaded: (Track) -> Unit = onPlay,
    followedArtists: List<com.auralis.app.ui.glass.LibraryArtist> = emptyList(),
) {
    if (LocalThemeStyle.current == ThemeStyle.GLASSMORPHIC) {
        GlassLibraryScreen(
            tracks, favorites, sources, playlists, currentId, onAddMusic, onScan, onPlay, onFavorite,
            onCreatePlaylist, onAddToPlaylist, modifier, onQueue, onPlayAlbum, onQueueAlbum, onQueuePlaylist,
            scanning, onPlayNext, onOpenSettings, youtubeEnabled, youtubeLiked, youtubePlaylists,
            onPlayYouTubeTrack, onOpenYouTubePlaylist, onRefreshYouTubeLibrary, downloads, onOpenHistory,
            onOpenPlaylist, onImportSpotify, spotifyImports, onOpenImport, onAutoFixTags,
            playlistEntries, playlistYtEntries, profileImageUrl, accountName, librarySort, libraryGridView,
            onLibrarySortChange, onLibraryGridChange, onRenamePlaylist, onDeletePlaylist, onPlayPlaylist, onShufflePlaylist,
            youtubeLibraryError, onRetryYouTubeLibrary,
            youtubeSignedIn, youtubeLibraryLoading, libraryReady, hasAudioPermission, onRequestAudioPermission,
            onPlayYouTubeTrackFrom,
            onPlayYouTubePlaylist = onPlayYouTubePlaylist,
            youtubeResolvingId = youtubeResolvingId,
            liveSyncState = liveSyncState,
            liveSyncPulse = liveSyncPulse,
            onPlayLiked = onPlayLiked,
            onPlayLocal = onPlayLocal,
            onPlayDownloaded = onPlayDownloaded,
            followedArtists = followedArtists,
        )
        return
    }

    val sort = LibrarySortOption.fromId(librarySort)
    var filter by remember { mutableStateOf<LibraryFilter?>(null) }
    var section by remember { mutableStateOf<LibrarySection?>(null) }
    var query by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var plusOpen by remember { mutableStateOf(false) }
    var sortOpen by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<LibraryPlaylistRow?>(null) }
    var deleteTarget by remember { mutableStateOf<LibraryPlaylistRow?>(null) }

    LaunchedEffect(youtubeEnabled) { if (youtubeEnabled) onRefreshYouTubeLibrary() }

    val playlistRows = remember(playlists, tracks, playlistEntries, playlistYtEntries, youtubePlaylists, spotifyImports, accountName, sort, query, filter) {
        val all = buildLibraryPlaylists(playlists, tracks, playlistEntries, playlistYtEntries, youtubePlaylists, spotifyImports, accountName, sort)
        val scoped = when (filter) {
            LibraryFilter.BY_ME -> all.filter { it.kind == LibraryPlaylistKind.LOCAL }
            else -> all
        }
        if (query.isBlank()) scoped
        else scoped.filter { it.name.contains(query, ignoreCase = true) }
    }

    val localSongs = remember(tracks, query) {
        if (query.isBlank()) tracks else tracks.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.artist.contains(query, ignoreCase = true) ||
                it.album.contains(query, ignoreCase = true)
        }
    }

    val likedMerged = remember(tracks, favorites, youtubeLiked) {
        (youtubeLiked + tracks.filter { it.id in favorites }).distinctBy { it.id }
    }

    // With YouTube Music connected and signed in the Library always has something to show, so the
    // "add music / scan" hero must never replace it — including when local access was denied.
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

    Column(modifier.fillMaxSize()) {
        // Large title + "+" pill, library search, and the profile avatar (opens Settings).
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Your Library",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 18.sp,
                    maxFontSize = MaterialTheme.typography.headlineMedium.fontSize,
                ),
            )
            Box {
                Row(
                    Modifier
                        .heightIn(min = 40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), CircleShape)
                        .pressClickable { plusOpen = true }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Add, "Add", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
                GlassMenu(plusOpen, { plusOpen = false }) {
                    DropdownMenuItem(text = { Text("New playlist") }, leadingIcon = { Icon(Icons.Rounded.Add, null) }, onClick = { plusOpen = false; newName = ""; creating = true })
                    DropdownMenuItem(text = { Text("Import Spotify CSV") }, leadingIcon = { Icon(Icons.Rounded.Download, null) }, onClick = { plusOpen = false; onImportSpotify() })
                    DropdownMenuItem(text = { Text("History") }, leadingIcon = { Icon(Icons.Rounded.MusicNote, null) }, onClick = { plusOpen = false; onOpenHistory() })
                    DropdownMenuItem(text = { Text("Auto-fix tags") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { plusOpen = false; onAutoFixTags() })
                }
            }
            IconButton(onClick = { searchOpen = !searchOpen; if (!searchOpen) query = "" }) { Icon(Icons.Rounded.Search, "Search library") }
            Box(
                Modifier.size(36.dp).clip(CircleShape).pressClickable { onOpenSettings() },
                contentAlignment = Alignment.Center,
            ) {
                AccountAvatar(imageUrl = profileImageUrl, contentDescription = "Open settings", modifier = Modifier.fillMaxSize())
            }
        }

        CreamyAnimatedVisibility(visible = searchOpen, label = "librarySearch") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                placeholder = { Text("Search your library") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                singleLine = true,
            )
        }

        // Sort selector (left) and list/grid toggle (right); both persisted.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                TextButton(onClick = { sortOpen = true }) {
                    Text(sort.label)
                    Icon(Icons.Rounded.ArrowDropDown, null, modifier = Modifier.size(20.dp))
                }
                GlassMenu(sortOpen, { sortOpen = false }) {
                    LibrarySortOption.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label) },
                            onClick = { sortOpen = false; onLibrarySortChange(option.id) },
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { onLibraryGridChange(!libraryGridView) }) {
                Icon(
                    if (libraryGridView) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                    if (libraryGridView) "Switch to list" else "Switch to grid",
                )
            }
        }

        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(LibraryFilter.entries.toList()) { option ->
                FilterChip(
                    selected = filter == option,
                    onClick = { filter = if (filter == option) null else option; section = null },
                    label = { Text(option.label, maxLines = 1) },
                    shape = CircleShape,
                )
            }
        }

        when {
            filter == null && section == null && libraryEmpty && libraryReady ->
                EmptyLibraryHero(onAddMusic, onScan, Modifier.weight(1f), scanning, onOpenSettings, sources.isEmpty())
            section != null -> {
                val activeSection = requireNotNull(section) { "Library section is selected" }
                SectionHeader(activeSection, onBack = { section = null }, liveState = liveSyncState, livePulse = liveSyncPulse)
                when (activeSection) {
                    LibrarySection.LIKED -> TrackRows(likedMerged, favorites, currentId, onPlayLiked, onFavorite, playlists, onAddToPlaylist, Modifier.weight(1f), onQueue, onPlayNext, resolvingId = youtubeResolvingId)
                    LibrarySection.LOCAL -> TrackRows(localSongs, favorites, currentId, onPlayLocal, onFavorite, playlists, onAddToPlaylist, Modifier.weight(1f), onQueue, onPlayNext)
                    LibrarySection.DOWNLOADED -> TrackRows(downloads, favorites, currentId, onPlayDownloaded, onFavorite, playlists, onAddToPlaylist, Modifier.weight(1f), onQueue, onPlayNext)
                    else -> Unit
                }
            }
            filter == LibraryFilter.ARTISTS -> ArtistsList(tracks, Modifier.weight(1f))
            filter == LibraryFilter.ALBUMS -> AlbumsList(tracks, onPlayAlbum, onQueueAlbum, Modifier.weight(1f))
            else -> {
                val showTiles = filter == null
                // First frame, or a signed-in library whose playlists are still arriving: show a
                // thin bar so the hero cannot flash before cached data is read.
                val firstLoad = !libraryReady ||
                    (youtubeActive && youtubeLibraryLoading && youtubePlaylists.isEmpty())
                LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (firstLoad) {
                        item {
                            Box(Modifier.creamyItemReveal()) {
                                LinearProgressIndicator(
                                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    if (showTiles) {
                        val tiles = listOf(
                            LibraryTile(LibraryTileType.LIKED, "Liked Songs", "${likedMerged.size} songs"),
                            LibraryTile(
                                LibraryTileType.LOCAL,
                                "Local Files",
                                if (hasAudioPermission) "${localSongs.size} songs" else "Allow access",
                            ),
                            LibraryTile(LibraryTileType.DOWNLOADED, "Downloaded", "${downloads.size} songs"),
                        )
                        val openTile: (LibraryTile) -> Unit = { tile ->
                            if (tile.type == LibraryTileType.LOCAL && !hasAudioPermission) onRequestAudioPermission()
                            else section = tile.type.toSection()
                        }
                        if (libraryGridView) {
                            items(tiles.chunked(2)) { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    pair.forEach { tile -> LibraryTileCard(tile, Modifier.weight(1f), liveSyncState, liveSyncPulse) { openTile(tile) } }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        } else {
                            items(tiles) { tile -> LibraryTileRow(tile, liveSyncState, liveSyncPulse) { openTile(tile) } }
                        }
                    }

                    // A failed account fetch is not an empty library: say so and offer a retry,
                    // otherwise the user sees "No playlists yet" and believes their data is gone.
                    if (youtubeLibraryError != null) {
                        item {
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
                        item {
                            Box(Modifier.fillMaxWidth().creamyItemReveal().padding(36.dp), contentAlignment = Alignment.Center) {
                                Text("No playlists yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    if (libraryGridView) {
                        items(playlistRows.chunked(2), key = { it.first().key }) { pair ->
                            Box(Modifier.animateItem()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    pair.forEach { row ->
                                        LibraryPlaylistCard(
                                            row = row,
                                            modifier = Modifier.weight(1f),
                                            onOpen = { openPlaylist(row, onOpenPlaylist, onOpenYouTubePlaylist) },
                                            onPlay = { row.localPlaylistId?.let(onPlayPlaylist) ?: row.ytPlaylist?.let(onPlayYouTubePlaylist) },
                                            onShuffle = { row.localPlaylistId?.let(onShufflePlaylist) },
                                            onRename = { renameTarget = row },
                                            onDelete = { deleteTarget = row },
                                        )
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        items(playlistRows, key = { it.key }) { row ->
                            Box(Modifier.animateItem()) {
                                LibraryPlaylistRowItem(
                                    row = row,
                                    onOpen = { openPlaylist(row, onOpenPlaylist, onOpenYouTubePlaylist) },
                                    onPlay = { row.localPlaylistId?.let(onPlayPlaylist) ?: row.ytPlaylist?.let(onPlayYouTubePlaylist) },
                                    onShuffle = { row.localPlaylistId?.let(onShufflePlaylist) },
                                    onRename = { renameTarget = row },
                                    onDelete = { deleteTarget = row },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (creating) {
        AlertDialog(
            onDismissRequest = { creating = false },
            title = { Text("New playlist") },
            text = { OutlinedTextField(newName, { newName = it }, label = { Text("Name") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { if (newName.isNotBlank()) onCreatePlaylist(newName); newName = ""; creating = false }) { Text("Create") } },
            dismissButton = { TextButton(onClick = { creating = false }) { Text("Cancel") } },
        )
    }

    renameTarget?.let { row ->
        var updated by remember(row.key) { mutableStateOf(row.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename playlist") },
            text = { OutlinedTextField(updated, { updated = it }, label = { Text("Name") }, singleLine = true) },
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
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete playlist") },
            text = { Text("Delete “${row.name}”? This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = { row.localPlaylistId?.let(onDeletePlaylist); deleteTarget = null }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } },
        )
    }
}

private fun openPlaylist(row: LibraryPlaylistRow, onOpenPlaylist: (Long) -> Unit, onOpenYouTubePlaylist: (YtPlaylist) -> Unit) {
    row.localPlaylistId?.let(onOpenPlaylist) ?: row.ytPlaylist?.let(onOpenYouTubePlaylist)
}

private fun LibraryTileType.toSection(): LibrarySection = when (this) {
    LibraryTileType.LIKED -> LibrarySection.LIKED
    LibraryTileType.LOCAL -> LibrarySection.LOCAL
    LibraryTileType.DOWNLOADED -> LibrarySection.DOWNLOADED
}

@Composable
private fun SectionHeader(
    section: LibrarySection,
    onBack: () -> Unit,
    liveState: LiveSyncState = LiveSyncState.Disabled,
    livePulse: Long = 0L,
) {
    val title = when (section) {
        LibrarySection.LIKED -> "Liked Songs"
        LibrarySection.LOCAL -> "Local Files"
        LibrarySection.DOWNLOADED -> "Downloaded"
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Back to library") }
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (section == LibrarySection.LIKED) {
            Spacer(Modifier.size(8.dp))
            LiveDot(liveState, livePulse)
        }
    }
}

@Composable
private fun LibraryTileRow(
    tile: LibraryTile,
    liveState: LiveSyncState = LiveSyncState.Disabled,
    livePulse: Long = 0L,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).pressClickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LibraryTileArt(tile.type, Modifier.size(64.dp))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(tile.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                CreamyAnimatedContent(targetState = tile.subtitle, label = "libraryTileSubtitle") { subtitle ->
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (tile.type == LibraryTileType.LIKED) {
                    Spacer(Modifier.size(6.dp))
                    LiveDot(liveState, livePulse)
                }
            }
        }
    }
}

@Composable
private fun LibraryTileCard(
    tile: LibraryTile,
    modifier: Modifier = Modifier,
    liveState: LiveSyncState = LiveSyncState.Disabled,
    livePulse: Long = 0L,
    onClick: () -> Unit,
) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).pressClickable(onClick = onClick).padding(8.dp)) {
        LibraryTileArt(tile.type, Modifier.fillMaxWidth().aspectRatio(1f))
        Text(tile.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CreamyAnimatedContent(targetState = tile.subtitle, label = "libraryTileSubtitle") { subtitle ->
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (tile.type == LibraryTileType.LIKED) {
                Spacer(Modifier.size(6.dp))
                LiveDot(liveState, livePulse)
            }
        }
    }
}

@Composable
private fun LibraryTileArt(type: LibraryTileType, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    val brush = when (type) {
        LibraryTileType.LIKED -> Brush.linearGradient(listOf(Color(0xFFE23E7A), Color(0xFF9B4DFF)))
        LibraryTileType.LOCAL -> Brush.linearGradient(listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surface))
        LibraryTileType.DOWNLOADED -> Brush.linearGradient(listOf(Color(0xFF3E7BE2), Color(0xFF42C6D6)))
    }
    val icon = when (type) {
        LibraryTileType.LIKED -> Icons.Rounded.Favorite
        LibraryTileType.LOCAL -> Icons.Rounded.Folder
        LibraryTileType.DOWNLOADED -> Icons.Rounded.Download
    }
    val tint = if (type == LibraryTileType.LOCAL) MaterialTheme.colorScheme.primary else Color.White
    Box(modifier.clip(shape).background(brush), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.fillMaxSize(0.42f))
    }
}

@Composable
private fun LibraryPlaylistRowItem(
    row: LibraryPlaylistRow,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).pressClickable(onClick = onOpen).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlaylistMosaic(row, Modifier.size(64.dp))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(row.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Playlist • ${row.owner}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        PlaylistMenu(row, onPlay, onShuffle, onRename, onDelete)
    }
}

@Composable
private fun LibraryPlaylistCard(
    row: LibraryPlaylistRow,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).pressClickable(onClick = onOpen).padding(8.dp)) {
        PlaylistMosaic(row, Modifier.fillMaxWidth().aspectRatio(1f))
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(row.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Playlist • ${row.owner}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            PlaylistMenu(row, onPlay, onShuffle, onRename, onDelete)
        }
    }
}

@Composable
private fun PlaylistMenu(
    row: LibraryPlaylistRow,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember(row.key) { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) { Icon(Icons.Rounded.MoreVert, "More actions for ${row.name}") }
        GlassMenu(expanded, { expanded = false }) {
            DropdownMenuItem(text = { Text("Play") }, leadingIcon = { Icon(Icons.Rounded.QueueMusic, null) }, onClick = { expanded = false; onPlay() })
            if (row.localPlaylistId != null) {
                DropdownMenuItem(text = { Text("Shuffle") }, leadingIcon = { Icon(Icons.Rounded.Shuffle, null) }, onClick = { expanded = false; onShuffle() })
                DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { expanded = false; onRename() })
                DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { expanded = false; onDelete() })
            }
        }
    }
}

@Composable
private fun PlaylistMosaic(row: LibraryPlaylistRow, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Box(modifier.clip(shape)) {
        when {
            row.covers.isEmpty() && !row.coverUrl.isNullOrBlank() ->
                ArtworkImage(track = null, modifier = Modifier.fillMaxSize(), shape = shape, artUri = row.coverUrl)
            row.covers.size >= 4 -> Column(Modifier.fillMaxSize()) {
                Row(Modifier.weight(1f)) {
                    ArtworkImage(row.covers[0], Modifier.weight(1f).fillMaxHeight(), shape = RoundedCornerShape(0.dp))
                    ArtworkImage(row.covers[1], Modifier.weight(1f).fillMaxHeight(), shape = RoundedCornerShape(0.dp))
                }
                Row(Modifier.weight(1f)) {
                    ArtworkImage(row.covers[2], Modifier.weight(1f).fillMaxHeight(), shape = RoundedCornerShape(0.dp))
                    ArtworkImage(row.covers[3], Modifier.weight(1f).fillMaxHeight(), shape = RoundedCornerShape(0.dp))
                }
            }
            row.covers.isNotEmpty() -> ArtworkImage(row.covers[0], Modifier.fillMaxSize(), shape = shape)
            else -> Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surface))), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxSize(0.4f))
            }
        }
    }
}

@Composable
private fun ArtistsList(tracks: List<Track>, modifier: Modifier = Modifier) {
    val values = remember(tracks) { tracks.map { it.artist }.filter { it.isNotBlank() }.distinct().sorted() }
    LazyColumn(modifier, contentPadding = PaddingValues(16.dp)) {
        items(values) { artist ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ArtistAvatar(name = artist, size = 44.dp)
                Text(artist, Modifier.weight(1f).padding(start = 12.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun AlbumsList(tracks: List<Track>, onPlayAlbum: (List<Track>) -> Unit, onQueueAlbum: (List<Track>) -> Unit, modifier: Modifier = Modifier) {
    val albumOrder = remember { compareBy<Track> { it.discNumber ?: 0 }.thenBy { it.trackNumber ?: Int.MAX_VALUE }.thenBy { it.title } }
    val albums = remember(tracks, albumOrder) {
        tracks.groupBy { it.album.ifBlank { "Unknown album" } }
            .mapValues { (_, albumTracks) -> albumTracks.sortedWith(albumOrder) }
            .toSortedMap(String.CASE_INSENSITIVE_ORDER)
    }
    LazyColumn(modifier, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        items(albums.entries.toList(), key = { it.key }) { entry ->
            Box(Modifier.animateItem()) {
                val ordered = entry.value
                Row(Modifier.fillMaxWidth().pressClickable { onPlayAlbum(ordered) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ArtworkImage(ordered.first(), Modifier.size(56.dp))
                    Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp)) {
                        Text(entry.key, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                        Text("${ordered.first().albumArtist} · ${ordered.size} songs", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onQueueAlbum(ordered) }) { Icon(Icons.Rounded.QueueMusic, "Add album to queue", tint = MaterialTheme.colorScheme.primary) }
                }
            }
        }
    }
}
