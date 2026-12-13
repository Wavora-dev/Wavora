package com.wavora.media3.datasource

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.SimpleCache

/**
 * true solo si desde [position] hasta el final está en caché. Antes alcanzaba con 1 byte:
 * una descarga a medias se trataba como completa y fallaba al llegar al corte.
 */
@OptIn(UnstableApi::class)
internal fun SimpleCache.isDownloadedFrom(
    key: String,
    position: Long,
    requestedLength: Long,
): Boolean {
    val total = ContentMetadata.getContentLength(getContentMetadata(key))
    val length =
        when {
            total != C.LENGTH_UNSET.toLong() -> total - position
            requestedLength >= 0 -> requestedLength
            else -> 1L // sin tamaño conocido no se puede saber: comportamiento anterior
        }
    return length > 0 && isCached(key, position, length)
}
