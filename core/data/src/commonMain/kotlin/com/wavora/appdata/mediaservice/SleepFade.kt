package com.wavora.appdata.mediaservice

import com.wavora.domain.mediaservice.player.MediaPlayerInterface
import kotlinx.coroutines.delay

const val SLEEP_FADE_MS = 20_000L

/** Baja el volumen de a poco y pausa. Al terminar (o cancelar) deja el volumen como estaba. */
suspend fun MediaPlayerInterface.fadeOutAndPause() {
    val original = volume
    try {
        val steps = 40
        for (i in steps - 1 downTo 0) {
            delay(SLEEP_FADE_MS / steps)
            volume = original * i / steps
        }
        pause()
    } finally {
        volume = original
    }
}
