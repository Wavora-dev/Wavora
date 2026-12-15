package com.wavora.app.playlistimport

import com.wavora.domain.model.entities.LocalPlaylistEntity
import com.wavora.domain.model.model.browse.album.Track
import com.wavora.domain.repository.LocalPlaylistRepository
import com.wavora.domain.utils.toSongEntity
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first

/** Crea una playlist local con estas canciones, en orden y sin repetidas. */
suspend fun saveTracksAsPlaylist(
    name: String,
    tracks: List<Track>,
    playlists: LocalPlaylistRepository,
) {
    val before = playlists.getAllLocalPlaylists().first().map { it.id }.toSet()
    playlists.insertLocalPlaylist(LocalPlaylistEntity(title = name), "").collect()
    val id = playlists.getAllLocalPlaylists().first().firstOrNull { it.id !in before }?.id ?: return
    tracks.distinctBy { it.videoId }.forEach {
        playlists.addTrackToLocalPlaylist(id, it.toSongEntity(), "", "", "").collect()
    }
}
