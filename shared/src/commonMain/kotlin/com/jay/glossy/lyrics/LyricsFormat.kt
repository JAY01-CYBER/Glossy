/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.lyrics

import com.jay.glossy.shared.lyrics.MlxParser

/**
 * Whether raw lyrics text can actually be followed, that is, whether parsing
 * finds at least one timed line in it.
 *
 * This used to be a pair of looser hints (`\[\d{1,2}:\d{2` and `<mm:ss.xx>`)
 * sitting next to the parser's much stricter line pattern. Text the hint called
 * synced — `[0:12.34]`, `[00:12]`, or a whole song glued into one physical line
 * — parsed to zero timed entries, so the player announced "Lyrics aren't
 * time-synced" for a file it had itself just classified as timed, and the lines
 * never followed the song. Asking the parser is the only answer that cannot
 * drift from parsing again.
 *
 * The parser it asks is the shared pure-Kotlin one ([LrcLyricsParser]) plus
 * [MlxParser] for MLX files, matching the paths the app uses, so this check
 * needs no Android APIs or native library.
 */
fun lyricsTextLooksSynced(lyrics: String?): Boolean {
    if (lyrics.isNullOrBlank()) return false
    if (MlxParser.isMlxFormat(lyrics)) {
        val mlxLines = runCatching { MlxParser.parse(lyrics).lines }.getOrNull().orEmpty()
        if (mlxLines.isNotEmpty()) return true
    }
    return LrcLyricsParser.parse(lyrics).isNotEmpty()
}
