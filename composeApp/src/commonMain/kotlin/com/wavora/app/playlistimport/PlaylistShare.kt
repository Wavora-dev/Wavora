package com.wavora.app.playlistimport

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

data class SharedPlaylist(
    val name: String,
    val videoIds: List<String>,
)

/**
 * Una playlist viaja entera dentro del enlace (nombre + ids de video), así que no hace falta
 * ningún servidor. Va después de "#", por lo que ni siquiera llega a GitHub Pages.
 */
@OptIn(ExperimentalEncodingApi::class)
object PlaylistShare {
    const val MAX_TRACKS = 200
    private const val PAGE = "https://wavora-dev.github.io/Wavora/playlist.html#"
    private val idRegex = Regex("[A-Za-z0-9_-]{11}")

    fun payload(playlist: SharedPlaylist): String {
        val text = (listOf(playlist.name.replace('\n', ' ')) + playlist.videoIds.take(MAX_TRACKS)).joinToString("\n")
        return Base64.UrlSafe.encode(text.encodeToByteArray()).trimEnd('=')
    }

    fun link(playlist: SharedPlaylist) = PAGE + payload(playlist)

    /** Acepta el enlace https, el wavora://playlist?d=... o solo el código. */
    fun decode(input: String): SharedPlaylist? {
        val raw = input.trim()
        val payload =
            when {
                "d=" in raw -> raw.substringAfter("d=").substringBefore('&')
                '#' in raw -> raw.substringAfterLast('#')
                else -> raw
            }.trim()
        if (payload.length < 12 || payload.any { it !in "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_" }) return null
        return runCatching {
            val lines =
                Base64.UrlSafe
                    .withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)
                    .decode(payload)
                    .decodeToString()
                    .lines()
            val ids = lines.drop(1).map { it.trim() }.filter { idRegex.matches(it) }.distinct()
            if (ids.isEmpty()) null else SharedPlaylist(lines.first().trim().ifEmpty { "Wavora" }, ids)
        }.getOrNull()
    }
}
