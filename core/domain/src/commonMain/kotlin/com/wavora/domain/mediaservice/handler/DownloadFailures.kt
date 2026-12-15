package com.wavora.domain.mediaservice.handler

import kotlinx.coroutines.flow.MutableStateFlow

/** Última descarga que falló, para ofrecer reintentarla. */
object DownloadFailures {
    val lastFailedVideoId = MutableStateFlow<String?>(null)
}
