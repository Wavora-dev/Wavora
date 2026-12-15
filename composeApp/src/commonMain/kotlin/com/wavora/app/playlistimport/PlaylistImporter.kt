package com.wavora.app.playlistimport

import com.wavora.domain.repository.StreamRepository
import com.wavora.domain.repository.SongRepository
import com.wavora.domain.model.entities.LocalPlaylistEntity
import com.wavora.domain.repository.LocalPlaylistRepository
import com.wavora.domain.repository.SearchRepository
import com.wavora.domain.utils.Resource
import com.wavora.domain.utils.toSongEntity
import com.wavora.domain.utils.toTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlin.math.abs

sealed interface ImportState {
    data object Idle : ImportState

    data class Running(val done: Int, val total: Int) : ImportState

    data class Done(val imported: Int, val missing: Int) : ImportState

    data object Failed : ImportState
}

/** Vive fuera de la pantalla: cerrar el diálogo no corta la importación. */
object PlaylistImporter {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutableState = MutableStateFlow<ImportState>(ImportState.Idle)
    val state: StateFlow<ImportState> = mutableState

    fun reset() {
        if (mutableState.value !is ImportState.Running) mutableState.value = ImportState.Idle
    }

    fun start(
        name: String,
        tracks: List<ImportTrack>,
        search: SearchRepository,
        playlists: LocalPlaylistRepository,
    ) {
        if (tracks.isEmpty() || mutableState.value is ImportState.Running) return
        mutableState.value = ImportState.Running(0, tracks.size)
        scope.launch {
            mutableState.value =
                runCatching { import(name, tracks, search, playlists) }.getOrElse { ImportState.Failed }
        }
    }

    /** Importa una playlist compartida: primero busca cada canción en la base local y, si no está, en YouTube. */
    fun startFromIds(
        name: String,
        videoIds: List<String>,
        streams: StreamRepository,
        songs: SongRepository,
        playlists: LocalPlaylistRepository,
    ) {
        if (videoIds.isEmpty() || mutableState.value is ImportState.Running) return
        mutableState.value = ImportState.Running(0, videoIds.size)
        scope.launch {
            mutableState.value =
                runCatching { importIds(name, videoIds, streams, songs, playlists) }.getOrElse { ImportState.Failed }
        }
    }

    private suspend fun importIds(
        name: String,
        videoIds: List<String>,
        streams: StreamRepository,
        songs: SongRepository,
        playlists: LocalPlaylistRepository,
    ): ImportState {
        val before = playlists.getAllLocalPlaylists().first().map { it.id }.toSet()
        playlists.insertLocalPlaylist(LocalPlaylistEntity(title = name), "").collect()
        val id =
            playlists.getAllLocalPlaylists().first().firstOrNull { it.id !in before && it.title == name }?.id
                ?: return ImportState.Failed
        var imported = 0
        videoIds.forEachIndexed { index, videoId ->
            val entity =
                runCatching {
                    songs.getSongById(videoId).firstOrNull()
                        ?: (streams.getFullMetadata(videoId).firstOrNull { it is Resource.Success<*> }?.data)?.toSongEntity()
                }.getOrNull()
            if (entity != null) {
                playlists.addTrackToLocalPlaylist(id, entity, "", "", "").collect()
                imported++
            }
            mutableState.value = ImportState.Running(index + 1, videoIds.size)
        }
        return ImportState.Done(imported, videoIds.size - imported)
    }

    private suspend fun import(
        name: String,
        tracks: List<ImportTrack>,
        search: SearchRepository,
        playlists: LocalPlaylistRepository,
    ): ImportState {
        val before = playlists.getAllLocalPlaylists().first().map { it.id }.toSet()
        playlists.insertLocalPlaylist(LocalPlaylistEntity(title = name), "").collect()
        val id =
            playlists.getAllLocalPlaylists().first().firstOrNull { it.id !in before && it.title == name }?.id
                ?: return ImportState.Failed
        var imported = 0
        val added = mutableSetOf<String>()
        tracks.forEachIndexed { index, track ->
            val match =
                runCatching {
                    val results =
                        search
                            .getSearchDataSong("${track.title} ${track.artist}".trim())
                            .firstOrNull { it is Resource.Success<*> }
                    val songs = (results as? Resource.Success<*>)?.data as? List<*>
                    val candidates =
                        songs.orEmpty().filterIsInstance<com.wavora.domain.model.model.searchResult.songs.SongsResult>()
                    // Con duración conocida se prefiere la versión que dura lo mismo.
                    track.durationSeconds?.let { seconds ->
                        candidates.take(5).firstOrNull { abs((it.durationSeconds ?: -100) - seconds) <= 7 }
                    } ?: candidates.firstOrNull()
                }.getOrNull()
            if (match != null && added.add(match.videoId)) {
                playlists.addTrackToLocalPlaylist(id, match.toTrack().toSongEntity(), "", "", "").collect()
                imported++
            }
            mutableState.value = ImportState.Running(index + 1, tracks.size)
        }
        return ImportState.Done(imported, tracks.size - imported)
    }
}
