package com.auralis.app.data.provider.youtube

import com.auralis.app.data.provider.MusicProvider
import com.auralis.app.data.youtube.YtSong
import com.auralis.app.data.youtube.YouTubeRepository

class YouTubeMusicProvider(private val repository: YouTubeRepository) : MusicProvider<YtSong> {
    override val name: String = "YouTube"

    override suspend fun search(query: String, limit: Int): List<YtSong> =
        repository.search(query).take(limit.coerceIn(1, 20))

    override suspend fun resolveStream(track: YtSong): String? =
        repository.resolveStream(track.videoId).url
}
