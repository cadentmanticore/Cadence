package com.cadentelite.cadence.data

/** A song named in an imported file, still to be matched in the catalogue. */
data class Wanted(val title: String, val artist: String) {
    val query: String get() = "$title $artist".trim()
}

/** Reads M3U playlists and CSV exports (such as those made from other streaming services). */
object PlaylistImport {
    fun parse(text: String): List<Wanted> {
        val lines = text.removePrefix("\uFEFF").lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty()) return emptyList()
        return if (lines.first().startsWith("#EXTM3U") || lines.any { it.startsWith("#EXTINF") }) m3u(lines) else csv(lines)
    }

    private fun m3u(lines: List<String>) = lines.filter { it.startsWith("#EXTINF") }.mapNotNull { line ->
        val label = line.substringAfter(',', "").trim()
        if (label.isEmpty()) return@mapNotNull null
        if (" - " in label) Wanted(label.substringAfter(" - "), label.substringBefore(" - ")) else Wanted(label, "")
    }

    private fun csv(lines: List<String>): List<Wanted> {
        val header = row(lines.first()).map { it.lowercase() }
        fun column(vararg names: String) = names.firstNotNullOfOrNull { n -> header.indexOfFirst { it == n }.takeIf { it >= 0 } }
        val title = column("track name", "title", "name", "song", "track")
        val artist = column("artist name(s)", "artist name", "artist", "artists")
        // Without a header row, assume "title, artist".
        val body = if (title == null) lines else lines.drop(1)
        return body.mapNotNull { line ->
            val cells = row(line)
            val name = cells.getOrNull(title ?: 0).orEmpty()
            if (name.isBlank()) null else Wanted(name, cells.getOrNull(artist ?: 1).orEmpty().substringBefore(';'))
        }
    }

    /** One CSV row, honouring quotes and doubled quotes. */
    fun row(line: String): List<String> {
        val out = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && quoted && line.getOrNull(i + 1) == '"' -> {
                    cell.append('"')
                    i++
                }
                c == '"' -> quoted = !quoted
                c == ',' && !quoted -> {
                    out.add(cell.toString().trim())
                    cell.clear()
                }
                else -> cell.append(c)
            }
            i++
        }
        out.add(cell.toString().trim())
        return out
    }
}
