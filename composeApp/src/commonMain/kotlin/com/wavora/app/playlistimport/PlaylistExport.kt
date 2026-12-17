package com.wavora.app.playlistimport

import com.wavora.domain.repository.SongRepository
import kotlinx.coroutines.flow.firstOrNull

/** CSV con las mismas columnas que Exportify, así Wavora (u otra app) puede volver a importarlo. */
suspend fun playlistToCsv(
    videoIds: List<String>,
    songs: SongRepository,
): String {
    fun cell(value: String) = "\"" + value.replace("\"", "\"\"") + "\""
    val out = StringBuilder("\"Track Name\",\"Artist Name(s)\",\"Duration (ms)\",\"Video ID\",\"URL\"\n")
    videoIds.forEach { id ->
        val song = songs.getSongById(id).firstOrNull()
        out.append(cell(song?.title.orEmpty())).append(',')
        out.append(cell(song?.artistName.orEmpty().joinToString(";"))).append(',')
        out.append(cell(((song?.durationSeconds ?: 0) * 1000L).toString())).append(',')
        out.append(cell(id)).append(',')
        out.append(cell("https://music.youtube.com/watch?v=$id")).append('\n')
    }
    return out.toString()
}
