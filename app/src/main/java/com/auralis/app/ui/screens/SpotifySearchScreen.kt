package com.auralis.app.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralis.app.data.db.PlaylistEntity
import com.auralis.app.domain.model.MusicSource
import com.auralis.app.data.youtube.YtSong
import com.auralis.app.data.youtube.isYouTubeTrack
import com.auralis.app.data.youtube.toTrack
import com.auralis.app.domain.model.Track
import com.auralis.app.ui.components.ArtworkImage
import com.auralis.app.ui.components.LocalDockBottomInset
import com.auralis.app.ui.components.LocalDownloadActions
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import com.auralis.app.ui.motion.CreamyAnimatedVisibility
import com.auralis.app.ui.motion.creamyItemReveal
import com.auralis.app.ui.motion.pressClickable

// Flat, plain surfaces on purpose: no glass, blur or tint anywhere on this screen.
private val SpField = Color(0xFF2A2A2A)
private val SpMenu = Color(0xFF282828)
private val SpGreen = Color(0xFF1ED760)
private val SpTitle = Color(0xFFFFFFFF)
private val SpSub = Color(0xFFB3B3B3)

/** A tapped search result remembered for the empty-state "Recents" list. */
private data class RecentPick(
    val query: String,
    val title: String,
    val artist: String,
    val artUrl: String?,
    /** Set for streamed songs: enough to rebuild the playable track without searching again. */
    val videoId: String? = null,
    val album: String = "",
    val durationMs: Long = 0L,
    val artistId: String? = null,
    /** Set for library songs. */
    val localId: String? = null,
) {
    val identity: String get() = videoId ?: localId ?: "${title.lowercase()}|${artist.lowercase()}"
}

private const val DOT = "\u2022"

private object RecentPickStore {
    private const val PREFS = "auralis_search_recents"
    private const val KEY = "picks"
    private const val LIMIT = 20

    fun load(context: Context): List<RecentPick> = runCatching {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?: return@runCatching emptyList()
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val title = o.optString("t")
            if (title.isBlank()) null else RecentPick(
                query = o.optString("q").ifBlank { title },
                title = title,
                artist = o.optString("a"),
                artUrl = o.optString("u").ifBlank { null },
                videoId = o.optString("v").ifBlank { null },
                album = o.optString("al"),
                durationMs = o.optLong("d"),
                artistId = o.optString("ai").ifBlank { null },
                localId = o.optString("l").ifBlank { null },
            )
        }
    }.getOrDefault(emptyList())

    fun save(context: Context, picks: List<RecentPick>) {
        runCatching {
            val array = JSONArray()
            picks.take(LIMIT).forEach {
                array.put(
                    JSONObject()
                        .put("q", it.query).put("t", it.title).put("a", it.artist).put("u", it.artUrl ?: "")
                        .put("v", it.videoId ?: "").put("al", it.album).put("d", it.durationMs)
                        .put("ai", it.artistId ?: "").put("l", it.localId ?: ""),
                )
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, array.toString()).apply()
        }
    }
}

/**
 * Spotify-style Search: field with a back arrow, "Recents" while empty, live query suggestions and
 * song rows while typing. Same data and callbacks as the older search screens; only the look and
 * the typing flow change. Local-library search keeps the same matching rules.
 */
@Composable
fun SpotifySearchScreen(
    tracks: List<Track>,
    favorites: Set<String>,
    currentId: String?,
    onPlay: (Track) -> Unit,
    onFavorite: (Track) -> Unit,
    playlists: List<PlaylistEntity>,
    onAddToPlaylist: (Long, Track) -> Unit,
    modifier: Modifier,
    onQueue: (Track) -> Unit,
    sources: List<MusicSource>,
    onPlayNext: (Track) -> Unit,
    youtubeResults: List<Track>,
    youtubeLoading: Boolean,
    youtubeError: String?,
    youtubeResolvingId: String?,
    onSearchYouTube: (String) -> Unit,
    onPlayYouTube: (Track) -> Unit,
    youtubeEnabled: Boolean,
    recentSearches: List<String>,
    onSubmitSearch: (String) -> Unit,
    onDeleteRecent: (String) -> Unit,
    onClearRecent: () -> Unit,
    youtubeSignedIn: Boolean,
    onConnectYouTube: () -> Unit,
    suggestions: List<String>,
    onQueryChange: (String) -> Unit,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    var query by rememberSaveable { mutableStateOf("") }
    var youtube by remember { mutableStateOf(false) }
    // Online search is the default source every time Search opens, when it is available.
    LaunchedEffect(youtubeEnabled) { youtube = youtubeEnabled }
    val q = query.trim()

    val picks = remember { mutableStateListOf<RecentPick>().also { it.addAll(RecentPickStore.load(context)) } }
    var settled by remember { mutableStateOf(false) }

    val sourceNames = remember(sources) { sources.associate { it.id to it.name } }
    val found = remember(tracks, q, sourceNames) {
        if (q.isBlank()) emptyList() else tracks.filter { track ->
            track.title.contains(q, ignoreCase = true) ||
                track.displayName.contains(q, ignoreCase = true) ||
                track.artist.contains(q, ignoreCase = true) ||
                track.albumArtist.contains(q, ignoreCase = true) ||
                track.album.contains(q, ignoreCase = true) ||
                track.genres.any { it.contains(q, ignoreCase = true) } ||
                track.relativePath.contains(q, ignoreCase = true) ||
                sourceNames[track.sourceId]?.contains(q, ignoreCase = true) == true
        }
    }

    // Start searching on the first keystroke; the ViewModel owns debounce and cancellation.
    LaunchedEffect(youtube, q) {
        if (youtube && q.isNotBlank()) onSearchYouTube(q)
    }
    LaunchedEffect(q) { onQueryChange(q) }
    LaunchedEffect(q) {
        settled = false
        delay(1200)
        settled = true
    }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    // Scrolling the list puts the keyboard away, like Spotify.
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (scrolling) {
                keyboard?.hide()
                focusManager.clearFocus()
            }
        }
    }

    fun runQuery(text: String) {
        query = text
        if (youtube) onSubmitSearch(text.trim())
        keyboard?.hide()
        focusManager.clearFocus()
    }

    fun rememberPick(track: Track) {
        val streamed = track.isYouTubeTrack() && track.remoteId != null
        val entry = RecentPick(
            query = q.ifBlank { track.title },
            title = track.title.ifBlank { track.displayName },
            artist = track.artist,
            artUrl = track.artworkUrl,
            videoId = if (streamed) track.remoteId else null,
            album = track.album,
            durationMs = track.durationMs,
            artistId = if (streamed) track.artistBrowseId else null,
            localId = if (!track.isRemote) track.id else null,
        )
        picks.removeAll { it.identity == entry.identity }
        picks.add(0, entry)
        while (picks.size > 20) picks.removeAt(picks.lastIndex)
        RecentPickStore.save(context, picks.toList())
    }

    /** A recent song plays straight away; only entries saved without an id fall back to searching. */
    fun playPick(pick: RecentPick) {
        val videoId = pick.videoId
        val track = when {
            videoId != null -> YtSong(
                videoId = videoId,
                title = pick.title,
                artist = pick.artist,
                album = pick.album,
                durationMs = pick.durationMs,
                thumbnailUrl = pick.artUrl,
                artistId = pick.artistId,
            ).toTrack()
            pick.localId != null -> tracks.firstOrNull { it.id == pick.localId }
            else -> null
        }
        if (track == null) {
            runQuery(pick.query)
            return
        }
        picks.remove(pick)
        picks.add(0, pick)
        RecentPickStore.save(context, picks.toList())
        keyboard?.hide()
        focusManager.clearFocus()
        if (track.isRemote) onPlayYouTube(track) else onPlay(track)
    }

    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = {
                query = ""
                onQueryChange("")
                if (youtube) onSearchYouTube("")
                keyboard?.hide()
                focusManager.clearFocus()
            }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Clear search", tint = SpTitle)
            }
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(color = SpTitle, fontSize = 16.sp),
                cursorBrush = SolidColor(SpGreen),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { if (q.isNotBlank()) runQuery(q) }),
                modifier = Modifier.weight(1f).height(48.dp).focusRequester(focusRequester),
                decorationBox = { inner ->
                    Row(
                        Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)).background(SpField).padding(start = 16.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            CreamyAnimatedVisibility(visible = query.isEmpty(), label = "searchPlaceholder") {
                                Text("What do you want to listen to?", color = SpSub, fontSize = 16.sp, maxLines = 1)
                            }
                            inner()
                        }
                        CreamyAnimatedVisibility(visible = query.isNotEmpty(), label = "searchClear") {
                            IconButton(onClick = { query = "" }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.Close, "Clear", tint = SpSub, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                },
            )
        }

        CreamyAnimatedVisibility(
            visible = q.isNotBlank() && youtubeEnabled,
            label = "searchSourceChips",
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SpChip("Online", youtube) { youtube = true }
                SpChip("Local", !youtube) { youtube = false; onSearchYouTube("") }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 24.dp + LocalDockBottomInset.current),
        ) {
            if (q.isBlank()) {
                if (youtube && !youtubeSignedIn) {
                    item(key = "signin") {
                        Box(Modifier.creamyItemReveal()) {
                            Row(
                                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Sign in to sync recent searches with YouTube Music",
                                    Modifier.weight(1f),
                                    color = SpSub,
                                    fontSize = 12.sp,
                                )
                                TextButton(onClick = onConnectYouTube) { Text("Connect", color = SpTitle) }
                            }
                        }
                    }
                }
                val pickedQueries = picks.filter { it.videoId == null && it.localId == null }.map { it.query.lowercase() }.toSet()
                val plain = recentSearches.filter { it.lowercase() !in pickedQueries }
                if (picks.isNotEmpty() || plain.isNotEmpty()) {
                    item(key = "recents-title") {
                        Box(Modifier.creamyItemReveal()) {
                            Text(
                                "Recents",
                                Modifier.padding(start = 20.dp, top = 12.dp, bottom = 8.dp),
                                color = SpTitle,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    items(picks.toList(), key = { "pick:" + it.identity }) { pick ->
                        Box(Modifier.animateItem()) {
                            SpRow(
                                art = { ArtworkImage(null, Modifier.size(56.dp), RoundedCornerShape(4.dp), artUri = pick.artUrl) },
                                title = pick.title,
                                subtitle = if (pick.artist.isBlank()) "Song" else "Song $DOT ${pick.artist}",
                                onClick = { playPick(pick) },
                                titleColor = if (pick.videoId != null && currentId == "yt:${pick.videoId}" || pick.localId != null && currentId == pick.localId) SpGreen else SpTitle,
                            ) {
                                IconButton(onClick = {
                                    picks.remove(pick)
                                    RecentPickStore.save(context, picks.toList())
                                }) { Icon(Icons.Rounded.Close, "Remove ${pick.title}", tint = SpSub) }
                            }
                        }
                    }
                    items(plain, key = { "q:" + it.lowercase() }) { item ->
                        Box(Modifier.animateItem()) {
                            SpRow(
                                art = {
                                    Box(Modifier.size(56.dp).clip(RoundedCornerShape(4.dp)).background(SpField), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Search, null, tint = SpSub)
                                    }
                                },
                                title = item,
                                subtitle = "Search",
                                onClick = { runQuery(item) },
                            ) {
                                IconButton(onClick = { onDeleteRecent(item) }) {
                                    Icon(Icons.Rounded.Close, "Remove $item", tint = SpSub)
                                }
                            }
                        }
                    }
                    item(key = "recents-clear") {
                        Box(Modifier.fillMaxWidth().creamyItemReveal().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                            Box(
                                Modifier
                                    .clip(CircleShape)
                                    .border(1.dp, SpSub, CircleShape)
                                    .pressClickable {
                                        picks.clear()
                                        RecentPickStore.save(context, emptyList())
                                        onClearRecent()
                                    }
                                    .padding(horizontal = 18.dp, vertical = 8.dp),
                            ) { Text("Clear recent searches", color = SpTitle, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            } else if (youtube) {
                items(suggestions.take(5), key = { "s:$it" }) { suggestion ->
                    Box(Modifier.animateItem()) {
                        SpSuggestion(
                            text = suggestion,
                            typed = q,
                            onClick = { runQuery(suggestion) },
                            onFill = { query = suggestion },
                        )
                    }
                }
                when {
                    youtubeResults.isNotEmpty() -> items(youtubeResults, key = { it.id }) { track ->
                        Box(Modifier.animateItem()) {
                            SpTrackRow(
                                track = track,
                                current = track.id == currentId,
                                favorite = track.id in favorites,
                                resolving = track.id == youtubeResolvingId,
                                onClick = { rememberPick(track); onPlayYouTube(track) },
                                onFavorite = onFavorite,
                                onQueue = onQueue,
                                onPlayNext = onPlayNext,
                                playlists = playlists,
                                onAddToPlaylist = onAddToPlaylist,
                            )
                        }
                    }
                    youtubeLoading -> if (suggestions.isEmpty()) item(key = "loading") {
                        Box(Modifier.fillMaxWidth().creamyItemReveal().padding(48.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(28.dp), color = SpGreen, strokeWidth = 3.dp)
                        }
                    }
                    youtubeError != null -> item(key = "error") {
                        Box(Modifier.creamyItemReveal()) {
                            Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(youtubeError, color = SpSub, textAlign = TextAlign.Center)
                                TextButton(onClick = { onSearchYouTube(q) }) { Text("Try again", color = SpTitle) }
                            }
                        }
                    }
                    settled && suggestions.isEmpty() -> item(key = "none") {
                        Box(Modifier.creamyItemReveal()) { SpMessage("No results found for “$q”", "Check the spelling or try a different keyword.") }
                    }
                }
            } else {
                if (found.isEmpty()) {
                    item(key = "none-local") {
                        Box(Modifier.creamyItemReveal()) { SpMessage("No results found for “$q”", "Nothing in your library matches.") }
                    }
                } else {
                    items(found, key = { it.id }) { track ->
                        Box(Modifier.animateItem()) {
                            SpTrackRow(
                                track = track,
                                current = track.id == currentId,
                                favorite = track.id in favorites,
                                resolving = false,
                                onClick = { rememberPick(track); onPlay(track) },
                                onFavorite = onFavorite,
                                onQueue = onQueue,
                                onPlayNext = onPlayNext,
                                playlists = playlists,
                                onAddToPlaylist = onAddToPlaylist,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(if (selected) SpGreen else SpField)
            .pressClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(label, color = if (selected) Color.Black else SpTitle, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SpMessage(title: String, body: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = SpTitle, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(body, Modifier.padding(top = 6.dp), color = SpSub, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}

/** One completion: what was typed stays dim, the completed part is bright; the arrow fills the field. */
@Composable
private fun SpSuggestion(text: String, typed: String, onClick: () -> Unit, onFill: () -> Unit) {
    val label = buildAnnotatedString {
        if (typed.isNotEmpty() && text.startsWith(typed, ignoreCase = true)) {
            withStyle(SpanStyle(color = SpSub)) { append(text.substring(0, typed.length)) }
            withStyle(SpanStyle(color = SpTitle, fontWeight = FontWeight.Medium)) { append(text.substring(typed.length)) }
        } else {
            withStyle(SpanStyle(color = SpTitle)) { append(text) }
        }
    }
    Row(
        Modifier.fillMaxWidth().pressClickable(onClick = onClick).padding(start = 20.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = SpTitle, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(22.dp))
        Text(label, Modifier.weight(1f).padding(vertical = 15.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 16.sp)
        IconButton(onClick = onFill) { Icon(Icons.Rounded.NorthWest, "Use “$text”", tint = SpSub) }
    }
}

@Composable
private fun SpRow(
    art: @Composable () -> Unit,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    titleColor: Color = SpTitle,
    trailing: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().pressClickable(onClick = onClick).padding(start = 20.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        art()
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 4.dp)) {
            Text(title, color = titleColor, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = SpSub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

@Composable
private fun SpTrackRow(
    track: Track,
    current: Boolean,
    favorite: Boolean,
    resolving: Boolean,
    onClick: () -> Unit,
    onFavorite: (Track) -> Unit,
    onQueue: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    playlists: List<PlaylistEntity>,
    onAddToPlaylist: (Long, Track) -> Unit,
) {
    var menu by remember(track.id) { mutableStateOf(false) }
    val downloads = LocalDownloadActions.current
    val downloaded = (track.remoteId ?: track.id.removePrefix("yt:")) in downloads.downloadedIds
    val artist = track.artist.ifBlank { "Unknown artist" }
    SpRow(
        art = { ArtworkImage(track, Modifier.size(56.dp), RoundedCornerShape(4.dp)) },
        title = track.title.ifBlank { track.displayName },
        subtitle = "Song $DOT $artist",
        onClick = onClick,
        titleColor = if (current) SpGreen else SpTitle,
    ) {
        if (track.isRemote && resolving) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(20.dp), color = SpGreen, strokeWidth = 2.dp)
            }
        } else {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More actions for ${track.title}", tint = SpSub) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(SpMenu)) {
                    DropdownMenuItem(text = { Text("Play next", color = SpTitle) }, onClick = { onPlayNext(track); menu = false })
                    DropdownMenuItem(text = { Text("Add to queue", color = SpTitle) }, onClick = { onQueue(track); menu = false })
                    DropdownMenuItem(text = { Text(if (favorite) "Unlike" else "Like", color = SpTitle) }, onClick = { onFavorite(track); menu = false })
                    if (track.isRemote) {
                        if (downloaded) {
                            DropdownMenuItem(text = { Text("Delete download", color = SpTitle) }, onClick = { downloads.onDeleteDownload(track); menu = false })
                        } else {
                            DropdownMenuItem(text = { Text("Download", color = SpTitle) }, onClick = { downloads.onDownload(track); menu = false })
                        }
                    }
                    playlists.forEach { list ->
                        DropdownMenuItem(text = { Text("Add to ${list.name}", color = SpTitle) }, onClick = { onAddToPlaylist(list.id, track); menu = false })
                    }
                }
            }
            IconButton(onClick = { onFavorite(track) }) {
                if (favorite) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(SpGreen), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, "Remove from liked", tint = Color.Black, modifier = Modifier.size(16.dp))
                    }
                } else {
                    Box(Modifier.size(24.dp).border(1.5.dp, SpSub, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Add, "Add to liked", tint = SpSub, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
