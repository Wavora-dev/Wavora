package com.wavora.domain.mediaservice.handler

import kotlinx.coroutines.flow.MutableStateFlow

/** Último intento de agregar una canción que ya estaba en la playlist: (canción, playlist). */
object DuplicateTracks {
    val last = MutableStateFlow<Pair<String, String>?>(null)
}
