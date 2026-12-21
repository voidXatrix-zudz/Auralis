package com.auralis.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.auralis.app.R
import com.auralis.app.data.db.PlaylistEntity
import com.auralis.app.data.youtube.YtCard
import com.auralis.app.data.youtube.YtPlaylist
import com.auralis.app.domain.model.MusicSource
import com.auralis.app.domain.model.Track
import com.auralis.app.ui.components.LocalDockBottomInset
import com.auralis.app.ui.glass.rememberReduceMotion
import com.auralis.app.ui.motion.creamyItemReveal
import com.auralis.app.ui.screens.LibraryPlaylistRow
import com.auralis.app.ui.theme.AuralisMotion

/** Draws one mapped Home section with the shared row components. */
@Composable
fun HomeRowBlock(
    row: HomeRowUi,
    style: HomeStyle,
    favorites: Set<String>,
    currentId: String?,
    playlists: List<PlaylistEntity>,
    onPlay: (Track) -> Unit,
    onFavorite: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToPlaylist: (Long, Track) -> Unit,
    onOpenCard: (YtCard) -> Unit,
    onShowAll: () -> Unit,
    onLoadMore: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        HomeSectionTitle(row.title, style, onShowAll = if (row.showAll) onShowAll else null)
        when (row) {
            is HomeRowUi.TopPicks -> CardRow {
                items(row.picks, key = { it.key }) { pick ->
                    Box(Modifier.creamyItemReveal()) {
                        TopPickCard(pick, style, onClick = pick.onClick)
                    }
                }
                if (row.hasMore) {
                    item(key = "more") {
                        Box(Modifier.creamyItemReveal()) { HomeMoreCard(style, onClick = onLoadMore) }
                    }
                }
            }

            is HomeRowUi.PagedSongs -> PagedSongColumns(
                row = row,
                style = style,
                favorites = favorites,
                currentId = currentId,
                playlists = playlists,
                onPlay = onPlay,
                onFavorite = onFavorite,
                onPlayNext = onPlayNext,
                onAddToPlaylist = onAddToPlaylist,
                onLoadMore = if (row.hasMore) onLoadMore else null,
            )

            is HomeRowUi.LibraryTiles -> CardRow {
                items(row.tiles, key = { it.key }) { tile -> LibraryTile(tile, style) }
            }

            is HomeRowUi.Videos -> CardRow {
                items(row.cards, key = { cardKey(it) }) { card ->
                    Box(Modifier.creamyItemReveal()) {
                        VideoCard(card, style, onClick = { onOpenCard(card) })
                    }
                }
                if (row.hasMore) {
                    item(key = "more") {
                        Box(Modifier.creamyItemReveal()) { HomeMoreCard(style, onClick = onLoadMore) }
                    }
                }
            }

            is HomeRowUi.SquareCards -> CardRow {
                items(row.cards, key = { cardKey(it) }) { card ->
                    Box(Modifier.creamyItemReveal()) {
                        SquareArtCard(card, style, onClick = { onOpenCard(card) })
                    }
                }
                if (row.hasMore) {
                    item(key = "more") {
                        Box(Modifier.creamyItemReveal()) { HomeMoreCard(style, onClick = onLoadMore) }
                    }
                }
            }

            is HomeRowUi.Artists -> CardRow {
                items(row.cards, key = { cardKey(it) }) { card ->
                    Box(Modifier.creamyItemReveal()) {
                        HomeArtistCard(card, style, onClick = { onOpenCard(card) })
                    }
                }
                if (row.hasMore) {
                    item(key = "more") {
                        Box(Modifier.creamyItemReveal()) { HomeMoreCard(style, onClick = onLoadMore) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CardRow(content: LazyListScope.() -> Unit) {
    val state = rememberLazyListState()
    LazyRow(
        state = state,
        flingBehavior = rememberSnapFlingBehavior(lazyListState = state),
        contentPadding = PaddingValues(horizontal = HomeDimens.ScreenPadding),
        horizontalArrangement = Arrangement.spacedBy(HomeDimens.CardGap),
        content = content,
    )
}

private fun cardKey(card: YtCard): String = card.videoId ?: card.browseId ?: card.title

/**
 * One-shot entrance for a Home section: the row rises a few dp and fades in, staggered by its
 * position in the feed so the page assembles itself top-to-bottom. Because each section is a keyed
 * LazyColumn item, it plays again whenever that row is scrolled back into view — cheap (a single
 * float) and it makes the feed feel alive as you move through it. Snaps when reduced motion is on.
 */
@Composable
private fun HomeReveal(index: Int, content: @Composable () -> Unit) {
    val reduceMotion = rememberReduceMotion()
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = if (reduceMotion) {
            snap()
        } else {
            AuralisMotion.tweenCreamy(
                durationMillis = AuralisMotion.Slow,
                delayMillis = index.coerceAtMost(6) * 60,
            )
        },
        label = "homeReveal",
    )
    Box(
        Modifier.graphicsLayer {
            alpha = progress
            translationY = (1f - progress) * 28f
        },
    ) {
        content()
    }
}

/**
 * Home for the local library (YouTube integration off). Shared by the Normal branch in
 * `HomeScreen` and the thin `GlassHomeScreen` wrapper; only [rememberHomeStyle] differs.
 */
@Composable
fun LocalHomeFeed(
    sources: List<MusicSource>,
    tracks: List<Track>,
    favorites: Set<String>,
    currentId: String?,
    libraryPlaylists: List<LibraryPlaylistRow>,
    scanning: Boolean,
    avatarUrl: String?,
    accountName: String?,
    playlists: List<PlaylistEntity>,
    onAddMusic: () -> Unit,
    onScan: () -> Unit,
    onPlay: (Track) -> Unit,
    onFavorite: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToPlaylist: (Long, Track) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenYouTubePlaylist: (YtPlaylist) -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenExplore: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val style = rememberHomeStyle()
    val context = LocalContext.current
    val you = stringResource(R.string.home_caption_you)
    val labels = LocalHomeLabels(
        topPicks = stringResource(R.string.home_top_picks_for_you),
        recents = stringResource(R.string.home_recents),
        fromLibrary = stringResource(R.string.home_from_library),
        quickPicks = stringResource(R.string.home_quick_picks),
    )

    val tiles = remember(tracks, favorites, libraryPlaylists, context, you) {
        buildList {
            val liked = tracks.filter { it.id in favorites }
            if (liked.isNotEmpty()) {
                add(
                    LibraryTileData(
                        key = "liked",
                        title = context.getString(R.string.home_liked_songs),
                        caption = context.getString(R.string.home_track_count, you, liked.size),
                        covers = liked.take(4),
                        coverUrl = null,
                        onClick = onOpenLibrary,
                    ),
                )
            }
            libraryPlaylists.forEach { row ->
                add(
                    LibraryTileData(
                        key = row.key,
                        title = row.name,
                        caption = context.getString(
                            R.string.home_track_count,
                            row.owner.ifBlank { you },
                            row.trackCount,
                        ),
                        covers = row.covers,
                        coverUrl = row.coverUrl,
                        onClick = {
                            val localId = row.localPlaylistId
                            val remote = row.ytPlaylist
                            when {
                                localId != null -> onOpenPlaylist(localId)
                                remote != null -> onOpenYouTubePlaylist(remote)
                            }
                        },
                    ),
                )
            }
        }
    }
    val rows = remember(tracks, tiles, labels) {
        buildLocalHomeRows(tracks, tiles, labels, onPlay)
    }

    val dockInset = LocalDockBottomInset.current
    val bottomPadding = if (style.glass) HomeDimens.ListBottomPadding + dockInset else HomeDimens.ListBottomPadding

    // The root paints the one black canvas in Glass; Normal Home keeps its own black field.
    val backdrop = if (style.glass) Modifier else Modifier.background(HomeCardPalette.Canvas)
    Box(modifier.fillMaxSize().then(backdrop)) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomPadding),
        ) {
            item(key = "topbar") {
                HomeTopBar(
                    avatarUrl = avatarUrl,
                    accountName = accountName,
                    style = style,
                    onAvatarClick = onOpenSettings,
                )
            }
            if (tracks.isEmpty() || rows.isEmpty()) {
                item(key = "empty") {
                    Box(Modifier.creamyItemReveal()) {
                        HomeEmptyLibrary(
                            noFolder = sources.isEmpty(),
                            scanning = scanning,
                            style = style,
                            onAddMusic = onAddMusic,
                            onScan = onScan,
                            onOpenSettings = onOpenSettings,
                        )
                    }
                }
            } else {
                rows.forEachIndexed { index, row ->
                    item(key = "row:${row.key}") {
                        HomeReveal(index) {
                            HomeRowBlock(
                                row = row,
                                style = style,
                                favorites = favorites,
                                currentId = currentId,
                                playlists = playlists,
                                onPlay = onPlay,
                                onFavorite = onFavorite,
                                onPlayNext = onPlayNext,
                                onAddToPlaylist = onAddToPlaylist,
                                onOpenCard = {},
                                onShowAll = onOpenExplore,
                                onLoadMore = {},
                            )
                        }
                    }
                }
            }
        }
    }
}