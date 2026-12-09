package com.auralis.app.data.provider

interface MusicProvider<T> {
    val name: String
    suspend fun search(query: String, limit: Int = 20): List<T>
    suspend fun resolveStream(track: T): String?
}
