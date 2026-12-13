package com.wavora.app.playlistimport

data class ImportTrack(
    val title: String,
    val artist: String,
    val durationSeconds: Int? = null,
)

/** Lee el CSV de Exportify (u otro con columnas de título y artista) o líneas "Artista - Título". */
object PlaylistFileParser {
    fun parse(text: String): List<ImportTrack> {
        val rows = csvRows(text.removePrefix("\uFEFF"))
        if (rows.isEmpty()) return emptyList()
        val header = rows.first().map { it.trim().lowercase() }

        fun column(vararg names: String) = header.indexOfFirst { it in names }
        val title = column("track name", "title", "name", "song", "título", "nombre de la canción")
        val artist = column("artist name(s)", "artist name", "artist", "artists", "artista", "nombre del artista")
        if (title >= 0 && artist >= 0) {
            val duration = column("duration (ms)", "duration_ms", "duración (ms)")
            return rows.drop(1).mapNotNull { row ->
                val name = row.getOrNull(title)?.trim().orEmpty()
                if (name.isEmpty()) return@mapNotNull null
                ImportTrack(
                    title = name,
                    artist = row.getOrNull(artist)?.substringBefore(';')?.trim().orEmpty(),
                    durationSeconds = row.getOrNull(duration)?.trim()?.toLongOrNull()?.let { (it / 1000).toInt() },
                )
            }
        }
        return text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
            val parts = line.split(" - ", limit = 2)
            if (parts.size == 2) ImportTrack(parts[1].trim(), parts[0].trim()) else ImportTrack(line, "")
        }.toList()
    }

    private fun csvRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0

        fun endRow() {
            row.add(cell.toString())
            cell.clear()
            if (row.any { it.isNotBlank() }) rows.add(row)
            row = mutableListOf()
        }
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> {
                    cell.append('"')
                    i++
                }
                c == '"' && (quoted || cell.isEmpty()) -> quoted = !quoted
                !quoted && c == ',' -> {
                    row.add(cell.toString())
                    cell.clear()
                }
                !quoted && c == '\n' -> endRow()
                c != '\r' -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }
}
