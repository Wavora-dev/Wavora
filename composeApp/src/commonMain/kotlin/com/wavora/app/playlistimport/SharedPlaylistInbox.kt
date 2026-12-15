package com.wavora.app.playlistimport

import kotlinx.coroutines.flow.MutableStateFlow

/** Playlist recibida por enlace, a la espera de que el usuario confirme la importación. */
object SharedPlaylistInbox {
    val pending = MutableStateFlow<SharedPlaylist?>(null)
}
