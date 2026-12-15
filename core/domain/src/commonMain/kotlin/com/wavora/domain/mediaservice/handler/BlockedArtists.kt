package com.wavora.domain.mediaservice.handler

import com.wavora.domain.manager.DataStoreManager
import com.wavora.domain.model.model.browse.album.Track
import kotlinx.coroutines.flow.first

/** Artistas que el usuario no quiere que la radio le vuelva a traer. Un nombre por línea. */
object BlockedArtists {
    const val KEY = "blocked_artists"

    fun parse(stored: String?): List<String> = stored.orEmpty().lines().filter { it.isNotBlank() }

    suspend fun filter(
        dataStore: DataStoreManager,
        tracks: List<Track>,
    ): ArrayList<Track> {
        val blocked = parse(dataStore.getString(KEY).first()).map { it.lowercase() }.toSet()
        return ArrayList(tracks.filterNot { t -> t.artists.orEmpty().any { it.name.lowercase() in blocked } })
    }
}
