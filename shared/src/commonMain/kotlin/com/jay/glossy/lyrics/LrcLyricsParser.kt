/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.lyrics

/**
 * Pure-Kotlin parser for timed LRC, rich-sync and word-timed lyrics.
 *
 * This is the Kotlin fallback that used to live inside the Android `LyricsUtils`.
 * It is shared so that the Android app and shared code agree on whether lyrics
 * are timed, without depending on Android APIs or the native Rust parser.
 */
object LrcLyricsParser {
    /**
     * One LRC stamp: one or two minute digits and an optional fraction of one to
     * three digits, after `.` (or `:`, which a few community files use).
     *
     * The old pattern demanded two minute digits *and* a two-or-three digit
     * fraction, so `[0:12.34]`, `[00:12]` and `[00:12.3]` matched no line at all:
     * text was then classified as timed by the looser hint regex, parsed to zero
     * timed entries, and the player showed "Lyrics aren't time-synced" for lyrics
     * that were timed all along.
     */
    private const val LRC_STAMP_PATTERN = "\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?\\]"

    /** The same stamp without capture groups, so it can be embedded in a regex. */
    private const val LRC_STAMP_INLINE = "\\[\\d{1,2}:\\d{2}(?:[.:]\\d{1,3})?\\]"

    // Group 1 is the run of timestamps, group 2 the lyric text.
    private val LINE_REGEX = "((?:$LRC_STAMP_INLINE ?)+)(.*)".toRegex()
    private val TIME_REGEX = LRC_STAMP_PATTERN.toRegex()

    // Regex for rich sync format: [MM:SS.mm]<MM:SS.mm> word <MM:SS.mm> word ...
    private val RICH_SYNC_LINE_REGEX = "\\[(\\d{1,2}):(\\d{2})\\.(\\d{2,3})\\](.*)".toRegex()
    private val RICH_SYNC_WORD_REGEX = "<(\\d{1,2}):(\\d{2})\\.(\\d{2,3})>([^<]+)".toRegex()

    // Regex for Paxsenix v1/v2/bg format
    // [00:00.000]v1: <00:00.000>I <00:00.154>promise...
    // [bg: <02:18.078>Yeah<02:19.341>]
    private val PAXSENIX_AGENT_LINE_REGEX = "\\[(\\d{1,2}):(\\d{2})\\.(\\d{2,3})\\](v\\d+):\\s*(.*)".toRegex()
    private val PAXSENIX_BG_LINE_REGEX = "^\\[bg:\\s*(.*)\\]$".toRegex()

    // Regex for agent and background markers (existing format)
    private val AGENT_REGEX = "\\{agent:([^}]+)\\}".toRegex()
    private val BACKGROUND_REGEX = "^\\{bg\\}".toRegex()

    private fun decodeHtmlEntities(text: String): String {
        if (!text.contains('&')) return text
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '&') {
                val end = text.indexOf(';', i + 1)
                if (end != -1 && end - i < 12) {
                    val entity = text.substring(i, end + 1)
                    val decoded = when {
                        entity == "&apos;" -> "'"
                        entity == "&quot;" -> "\""
                        entity == "&lt;" -> "<"
                        entity == "&gt;" -> ">"
                        entity == "&nbsp;" -> " "
                        entity == "&amp;" -> "&"
                        entity.startsWith("&#x") -> {
                            entity.substring(3, entity.length - 1).toIntOrNull(16)?.let(::codePointToString)
                        }
                        entity.startsWith("&#") -> {
                            entity.substring(2, entity.length - 1).toIntOrNull()?.let(::codePointToString)
                        }
                        else -> null
                    }
                    if (decoded != null) {
                        sb.append(decoded)
                        i = end + 1
                        continue
                    }
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    /**
     * Drops a line that repeats the one before it word for word.
     *
     * Providers do sometimes stamp the same sentence two or three times in a
     * row, and the listener reads that stack as the app being broken rather
     * than as a lyric. The repeat is dropped rather than merged, because it
     * carries its own timestamps: merging would leave the player highlighting
     * the same words a second time.
     *
     * A backing vocal echoing the main line is a different line on screen, so
     * the background flag has to match as well — it is the same layer repeating
     * itself that gets collapsed.
     */
    fun collapseConsecutiveDuplicates(entries: List<LyricsEntry>): List<LyricsEntry> {
        if (entries.size < 2) return entries
        val collapsed = ArrayList<LyricsEntry>(entries.size)
        var previousText: String? = null
        var previousWasBackground = false
        entries.forEach { entry ->
            val text = entry.text.trim()
            val repeatsPreviousLine =
                text.isNotEmpty() &&
                    previousText != null &&
                    text.equals(previousText, ignoreCase = true) &&
                    entry.isBackground == previousWasBackground
            if (!repeatsPreviousLine) {
                collapsed.add(entry)
                previousText = text
                previousWasBackground = entry.isBackground
            }
        }
        return collapsed
    }


    fun parse(lyrics: String): List<LyricsEntry> {
        if (lyrics.isBlank()) return emptyList()

        // Fast unescape
        val unescapedLyrics = if (lyrics.contains('\\') || lyrics.startsWith("\"")) {
            val s = lyrics.trim().removePrefix("\"").removeSuffix("\"")
            val sb = StringBuilder(s.length)
            var j = 0
            while (j < s.length) {
                val c = s[j]
                if (c == '\\' && j + 1 < s.length) {
                    when (val next = s[j + 1]) {
                        '\\' -> sb.append('\\')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        else -> sb.append(c).append(next)
                    }
                    j += 2
                } else {
                    sb.append(c)
                    j++
                }
            }
            sb.toString()
        } else lyrics

        val decodedLyrics = decodeHtmlEntities(unescapedLyrics)

        val lines = normalizeLrcLineBreaks(decodedLyrics).lines()
            .filter { 
                it.isNotBlank() || it.trim().startsWith("[") || it.trim().startsWith("<")
            }
            .filter { !it.trim().startsWith("[offset:") }

        // Check if this is rich sync format (contains <MM:SS.mm> patterns)
        val isRichSync = lines.any { line ->
            RICH_SYNC_LINE_REGEX.matches(line.trim()) &&
            RICH_SYNC_WORD_REGEX.containsMatchIn(line)
        }

        // Files whose only timing tags sit on individual words (`<mm:ss.xx>`)
        // carry no line-level stamp at all, so the standard LRC parser produced
        // no timed entries for them and the lyrics fell back to plain text that
        // never followed the song. Treat them as timed, taking each line's time
        // from its first word tag.
        val isWordTimed = !isRichSync && lines.any { WORD_TIMED_LINE_REGEX.containsMatchIn(it) }

        return stripSpeakerPrefixes(
            when {
                isRichSync -> parseRichSyncLyrics(lines)
                isWordTimed -> parseWordTimedLyrics(lines)
                else -> parseStandardLyrics(lines)
            },
        )
    }


    // A stamp only starts a new line when what precedes it is neither a line
    // break nor another stamp: `][00:15.00]` is one line carrying two stamps
    // (standard LRC), while `text[00:15.00]` and `text [00:15.00]` are a missing
    // line break.
    private val STAMP_SPLIT_REGEX =
        Regex("""(?<=[^\n\]])\s*(\[\d{1,2}:\d{2}(?:[.:]\d{1,3})?\])""")

    private val ANY_STAMP_REGEX = Regex("""\[\d{1,2}:\d{2}(?:[.:]\d{1,3})?\]""")

    /**
     * Repairs lyrics whose line breaks are missing. A provider that returns one
     * lyric line per run without a line break between them delivers the whole
     * song as a single physical line (`[00:12.34]foo[00:15.00]bar`), which every
     * timestamp parser — all of which work line by line — sees as no timing at
     * all. Only text carrying more timestamps than lines is touched, so
     * well-formed files pass through untouched.
     */
    fun normalizeLrcLineBreaks(lyrics: String): String {
        val stamps = ANY_STAMP_REGEX.findAll(lyrics).count()
        if (stamps < 2) return lyrics
        val newlines = lyrics.count { it == '\n' }
        if (stamps <= newlines + 1) return lyrics
        return STAMP_SPLIT_REGEX
            .replace(lyrics) { match -> "\n" + match.groupValues[1] }
            .trimStart('\n')
    }

    /** `<mm:ss.xx>` word tag, the only timing marker in word-level-only files. */
    private val WORD_TIMED_LINE_REGEX = Regex("""<\d{1,2}:\d{2}\.\d{2,3}>""")

    private val WORD_TAG_STRIP_REGEX = Regex("""<\d{1,2}:\d{2}\.\d{2,3}>\s*""")

    private val LINE_STAMP_STRIP_REGEX = Regex("""\[\d{1,2}:\d{2}\.\d{2,3}\]\s*""")

    /**
     * Parses lyrics that only carry word-level timing. Each line's time is its
     * first word's time and the word timings are kept so karaoke highlighting
     * still works. Lines with neither word tags nor an LRC stamp are skipped
     * rather than pinned to zero, and mixed files keep their LRC-timed lines.
     */
    private fun parseWordTimedLyrics(lines: List<String>): List<LyricsEntry> {
        val result = mutableListOf<LyricsEntry>()

        lines.forEachIndexed { index, line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEachIndexed

            val words = parseRichSyncWords(trimmed, index, lines)
            if (words != null) {
                val first = words.minByOrNull { it.startTime } ?: return@forEachIndexed
                val text =
                    trimmed
                        .replace(WORD_TAG_STRIP_REGEX, "")
                        .replace(LINE_STAMP_STRIP_REGEX, "")
                        .trim()
                if (text.isEmpty()) return@forEachIndexed
                result.add(
                    LyricsEntry(
                        time = (first.startTime * 1000.0).toLong(),
                        text = text,
                        words = words,
                        agent = null,
                        isBackground = false,
                    ),
                )
                return@forEachIndexed
            }

            // Mixed files: keep whatever line-level stamps exist alongside.
            parseLine(trimmed)?.let { result.addAll(it) }
        }

        return collapseConsecutiveDuplicates(result.sortedBy { it.time })
    }

    /**
     * Some providers prefix duet lines with a bare "v1: " marker after the
     * timestamp (sometimes with a space before it), which the structured
     * parsers only recognise in their exact format — the marker then leaks
     * into the rendered lyric text. Strip it from the text and keep it as the
     * agent so speaker-based alignment still works.
     */
    private val LEADING_SPEAKER_PREFIX = Regex("""^\s*(v\d+):\s*""")

    private fun stripSpeakerPrefixes(entries: List<LyricsEntry>): List<LyricsEntry> =
        entries.map { entry ->
            val match = LEADING_SPEAKER_PREFIX.find(entry.text) ?: return@map entry
            entry.copy(
                text = entry.text.substring(match.range.last + 1),
                agent = entry.agent ?: match.groupValues[1],
            )
        }

    /**
     * Parse rich sync lyrics format: [MM:SS.mm]<MM:SS.mm> word <MM:SS.mm> word ...
     * This format provides word-by-word timing for karaoke-style highlighting
     */
    private fun parseRichSyncLyrics(lines: List<String>): List<LyricsEntry> {
        val result = mutableListOf<LyricsEntry>()
        var lastNonBgAgent: String? = null

        lines.forEachIndexed { index, line ->
            val trimmedLine = line.trim()
            
            // Try Paxsenix bg format first: [bg: <02:18.078>Yeah<02:19.341>]
            val bgMatch = PAXSENIX_BG_LINE_REGEX.find(trimmedLine)
            if (bgMatch != null) {
                val content = bgMatch.groupValues[1]
                
                // Parse word-level timestamps from content
                val wordTimings = parseRichSyncWords(content, index, lines)
                    ?: run {
                        val nextLine = lines.getOrNull(index + 1)?.trim() ?: ""
                        if (nextLine.startsWith("<") && nextLine.endsWith(">")) {
                            parseWordTimestamps(nextLine.removeSurrounding("<", ">"))
                        } else null
                    }
                
                // Extract plain text (remove all <MM:SS.mm> tags)
                val plainText = content.replace(Regex("<\\d{1,2}:\\d{2}\\.\\d{2,3}>\\s*"), "").trim()
                
                val lineTimeMs = wordTimings?.firstOrNull()?.startTime?.let { (it * 1000).toLong() } ?: 0L
                result.add(LyricsEntry(lineTimeMs, plainText, wordTimings, agent = lastNonBgAgent ?: "bg", isBackground = true))
                return@forEachIndexed
            }
            
            // Try Paxsenix agent format: [00:00.000]v1: <00:00.000>I <00:00.154>promise...
            val agentMatch = PAXSENIX_AGENT_LINE_REGEX.find(trimmedLine)
            if (agentMatch != null) {
                val minutes = agentMatch.groupValues[1].toLongOrNull() ?: 0L
                val seconds = agentMatch.groupValues[2].toLongOrNull() ?: 0L
                val centiseconds = agentMatch.groupValues[3].toLongOrNull() ?: 0L
                val agent = agentMatch.groupValues[4] // v1, v2, etc.
                val content = agentMatch.groupValues[5]
                
                val millisPart = if (agentMatch.groupValues[3].length == 3) centiseconds else centiseconds * 10
                val lineTimeMs = minutes * 60_000L + seconds * 1_000L + millisPart
                
                // Parse word-level timestamps from content
                val wordTimings = parseRichSyncWords(content, index, lines)
                    ?: run {
                        val nextLine = lines.getOrNull(index + 1)?.trim() ?: ""
                        if (nextLine.startsWith("<") && nextLine.endsWith(">")) {
                            parseWordTimestamps(nextLine.removeSurrounding("<", ">"))
                        } else null
                    }
                
                // Extract plain text (remove all <MM:SS.mm> tags)
                val plainText = content.replace(Regex("<\\d{1,2}:\\d{2}\\.\\d{2,3}>\\s*"), "").trim()
                
                if (!agent.isNullOrBlank()) {
                    lastNonBgAgent = agent
                }
                result.add(LyricsEntry(lineTimeMs, plainText, wordTimings, agent = agent, isBackground = false))
                return@forEachIndexed
            }
            
            // Try existing format: [MM:SS.mm]{agent:v1}... or [MM:SS.mm]{bg}...
            val matchResult = RICH_SYNC_LINE_REGEX.matchEntire(trimmedLine)
            if (matchResult != null) {
                val minutes = matchResult.groupValues[1].toLongOrNull() ?: 0L
                val seconds = matchResult.groupValues[2].toLongOrNull() ?: 0L
                val centiseconds = matchResult.groupValues[3].toLongOrNull() ?: 0L

                // Convert to milliseconds
                val millisPart = if (matchResult.groupValues[3].length == 3) centiseconds else centiseconds * 10
                val lineTimeMs = minutes * 60_000L + seconds * 1_000L + millisPart

                var content = matchResult.groupValues[4].trimStart()

                // Parse agent marker {agent:v1}
                val oldAgentMatch = AGENT_REGEX.find(content)
                val agent = oldAgentMatch?.groupValues?.get(1)
                if (oldAgentMatch != null) {
                    content = content.replaceFirst(AGENT_REGEX, "")
                }

                // Parse background marker {bg}
                val isBackground = BACKGROUND_REGEX.containsMatchIn(content)
                if (isBackground) {
                    content = content.replaceFirst(BACKGROUND_REGEX, "")
                }

                // Parse word-level timestamps from content
                val wordTimings = parseRichSyncWords(content, index, lines)
                    ?: run {
                        val nextLine = lines.getOrNull(index + 1)?.trim() ?: ""
                        if (nextLine.startsWith("<") && nextLine.endsWith(">")) {
                            parseWordTimestamps(nextLine.removeSurrounding("<", ">"))
                        } else null
                    }

                // Extract plain text (remove all <MM:SS.mm> tags)
                val plainText = content.replace(Regex("<\\d{1,2}:\\d{2}\\.\\d{2,3}>\\s*"), "").trim()

                if (!isBackground && !agent.isNullOrBlank()) {
                    lastNonBgAgent = agent
                }
                result.add(LyricsEntry(lineTimeMs, plainText, wordTimings, agent = if (isBackground) lastNonBgAgent ?: "bg" else agent, isBackground = isBackground))
            }
        }

        return result.sorted()
    }

    /**
     * Parse word timestamps from rich sync content
     * Format: <MM:SS.mm> word <MM:SS.mm> word ...
     */
    private fun parseRichSyncWords(content: String, currentIndex: Int, allLines: List<String>): List<WordTimestamp>? {
        val wordMatches = RICH_SYNC_WORD_REGEX.findAll(content).toList()

        if (wordMatches.isEmpty()) return null

        // Check for a trailing end timestamp after the last word.
        // The provider uses two formats:
        //   - Angle brackets: <MM:SS.mmm> (used in v1:/v2: prefixed lines)
        //   - Square brackets: [MM:SS.xx] (used in non-prefixed lines)
        val lastMatchEnd = wordMatches.last().range.last
        val trailingContent = content.substring(lastMatchEnd + 1).trim()
        val angleTrailingMatch = "<(\\d{1,2}):(\\d{2})\\.(\\d{2,3})>".toRegex().find(trailingContent)
        val squareTrailingMatch = "\\[(\\d{1,2}):(\\d{2})\\.(\\d{2,3})\\]".toRegex().find(trailingContent)
        val trailingTimeMatch = angleTrailingMatch ?: squareTrailingMatch
        val trailingEndTime: Double? = if (trailingTimeMatch != null && trailingContent.substring(trailingTimeMatch.range.last + 1).removeSuffix("]").isBlank()) {
            val tMin = trailingTimeMatch.groupValues[1].toLongOrNull() ?: 0L
            val tSec = trailingTimeMatch.groupValues[2].toLongOrNull() ?: 0L
            val tFrac = trailingTimeMatch.groupValues[3].toLongOrNull() ?: 0L
            val tFracPart = if (trailingTimeMatch.groupValues[3].length == 3) tFrac / 1000.0 else tFrac / 100.0
            tMin * 60.0 + tSec + tFracPart
        } else null

        val wordTimings = mutableListOf<WordTimestamp>()

        wordMatches.forEachIndexed { index, match ->
            val minutes = match.groupValues[1].toLongOrNull() ?: 0L
            val seconds = match.groupValues[2].toLongOrNull() ?: 0L
            val fraction = match.groupValues[3].toLongOrNull() ?: 0L

            val fractionPart = if (match.groupValues[3].length == 3) fraction / 1000.0 else fraction / 100.0
            val startTimeSeconds = minutes * 60.0 + seconds + fractionPart

            val rawText = match.groupValues[4]
            val hasTrailingSpace = rawText.endsWith(" ")
            val words = rawText.trim().split(Regex("\\s+")).filter { it.isNotBlank() }

            // Get the next timestamp for end time calculation
            val nextTimestamp: Double
            val nextLineTime: Double?

            if (index < wordMatches.size - 1) {
                val nextMatch = wordMatches[index + 1]
                val nextMin = nextMatch.groupValues[1].toLongOrNull() ?: 0L
                val nextSec = nextMatch.groupValues[2].toLongOrNull() ?: 0L
                val nextFrac = nextMatch.groupValues[3].toLongOrNull() ?: 0L
                val nextFracPart = if (nextMatch.groupValues[3].length == 3) nextFrac / 1000.0 else nextFrac / 100.0
                nextTimestamp = nextMin * 60.0 + nextSec + nextFracPart
                nextLineTime = null
            } else {
                nextLineTime = getNextLineStartTime(currentIndex, allLines)
                nextTimestamp = trailingEndTime ?: nextLineTime ?: (startTimeSeconds + 0.5)
            }

            words.forEachIndexed { wordIndex, word ->
                val isLastWordInGroup = wordIndex == words.lastIndex
                val isLastWordOverall = index == wordMatches.lastIndex && isLastWordInGroup

                val wordStartTime = startTimeSeconds + (nextTimestamp - startTimeSeconds) * wordIndex / words.size
                val wordEndTime = if (!isLastWordInGroup) {
                    startTimeSeconds + (nextTimestamp - startTimeSeconds) * (wordIndex + 1) / words.size
                } else if (!isLastWordOverall) {
                    nextTimestamp
                } else {
                    trailingEndTime ?: nextLineTime ?: (startTimeSeconds + 0.5)
                }

                val wordHasTrailingSpace = if (!isLastWordInGroup) {
                    true
                } else if (!isLastWordOverall) {
                    hasTrailingSpace
                } else {
                    // Last word of last match - check if there's text after it (excluding our optional trailing timestamp)
                    val textAfterMatch = if (trailingTimeMatch != null) {
                        trailingContent.substring(0, trailingTimeMatch.range.first)
                    } else {
                        trailingContent
                    }
                    textAfterMatch.isNotBlank()
                }

                if (word.isNotBlank()) {
                    wordTimings.add(WordTimestamp(word, wordStartTime, wordEndTime, wordHasTrailingSpace))
                }
            }
        }

        return if (wordTimings.isNotEmpty()) wordTimings else null
    }

    /**
     * Get the start time of the next line for calculating the last word's end time
     */
    private fun getNextLineStartTime(currentIndex: Int, allLines: List<String>): Double? {
        if (currentIndex + 1 >= allLines.size) return null

        val nextLine = allLines[currentIndex + 1].trim()
        
        // Try standard rich sync line
        val matchResult = RICH_SYNC_LINE_REGEX.matchEntire(nextLine)
        if (matchResult != null) {
            val minutes = matchResult.groupValues[1].toLongOrNull() ?: return null
            val seconds = matchResult.groupValues[2].toLongOrNull() ?: return null
            val fraction = matchResult.groupValues[3].toLongOrNull() ?: 0L

            val fractionPart = if (matchResult.groupValues[3].length == 3) fraction / 1000.0 else fraction / 100.0
            return minutes * 60.0 + seconds + fractionPart
        }
        
        // Try background line
        val bgMatch = PAXSENIX_BG_LINE_REGEX.matchEntire(nextLine)
        if (bgMatch != null) {
            val content = bgMatch.groupValues[1]
            val wordMatch = RICH_SYNC_WORD_REGEX.find(content) ?: return null
            val minutes = wordMatch.groupValues[1].toLongOrNull() ?: return null
            val seconds = wordMatch.groupValues[2].toLongOrNull() ?: return null
            val fraction = wordMatch.groupValues[3].toLongOrNull() ?: 0L
            val fractionPart = if (wordMatch.groupValues[3].length == 3) fraction / 1000.0 else fraction / 100.0
            return minutes * 60.0 + seconds + fractionPart
        }

        return null
    }

    /**
     * Parse standard synced lyrics format: [MM:SS.mm] text
     */
    private fun parseStandardLyrics(lines: List<String>): List<LyricsEntry> {
        val result = mutableListOf<LyricsEntry>()

        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (!line.trim().startsWith("<") || !line.trim().endsWith(">")) {
                val entries = parseLine(line, null)
                if (entries != null) {
                    val wordTimestamps = if (i + 1 < lines.size) {
                        val nextLine = lines[i + 1]
                        if (nextLine.trim().startsWith("<") && nextLine.trim().endsWith(">")) {
                            parseWordTimestamps(nextLine.trim().removeSurrounding("<", ">"))
                        } else null
                    } else null

                    if (wordTimestamps != null) {
                        result.addAll(entries.map { entry ->
                            LyricsEntry(entry.time, entry.text, wordTimestamps, agent = entry.agent, isBackground = entry.isBackground)
                        })
                    } else {
                        result.addAll(entries)
                    }
                }
            }
            i++
        }
        return result.sorted()
    }

    private fun parseWordTimestamps(data: String): List<WordTimestamp>? {
        if (data.isBlank()) return null
        return try {
            data.split("|").mapNotNull { wordData ->
                val parts = wordData.split(":")
                if (parts.size >= 3) {
                    val text = parts.dropLast(2).joinToString(":")
                    val startTime = parts[parts.size - 2].toDoubleOrNull() ?: 0.0
                    val endTime = parts[parts.size - 1].toDoubleOrNull() ?: 0.0
                    val isLast = wordData == data.split("|").last()
                    WordTimestamp(
                        text = text,
                        startTime = startTime,
                        endTime = endTime,
                        hasTrailingSpace = !isLast
                    )
                } else null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun parseLine(line: String, words: List<WordTimestamp>? = null): List<LyricsEntry>? {
        val matchResult = LINE_REGEX.matchEntire(line.trim()) ?: return null
        val times = matchResult.groupValues[1]
        var text = matchResult.groupValues[2]
        val timeMatchResults = TIME_REGEX.findAll(times)

        // Parse agent marker {agent:v1}
        val agentMatch = AGENT_REGEX.find(text)
        val agent = agentMatch?.groupValues?.get(1)
        if (agentMatch != null) {
            text = text.replaceFirst(AGENT_REGEX, "")
        }

        // Parse background marker {bg}
        val isBackground = BACKGROUND_REGEX.containsMatchIn(text)
        if (isBackground) {
            text = text.replaceFirst(BACKGROUND_REGEX, "")
        }

        return timeMatchResults
            .map { timeMatchResult ->
                val min = timeMatchResult.groupValues[1].toLong()
                val sec = timeMatchResult.groupValues[2].toLong()
                val milString = timeMatchResult.groupValues[3]
                // The fraction is milliseconds scaled to its own width, so one
                // digit means tenths and two mean hundredths — reading a
                // one-digit fraction as plain milliseconds put the line 270ms
                // early.
                val mil = when (milString.length) {
                    0 -> 0L
                    1 -> milString.toLong() * 100
                    2 -> milString.toLong() * 10
                    else -> milString.toLong()
                }
                val time = min * 60_000L + sec * 1_000L + mil
                LyricsEntry(time, text, words, agent = agent, isBackground = isBackground)
            }.toList()
    }

    private fun codePointToString(codePoint: Int): String =
        when {
            codePoint !in 0..0x10FFFF -> "\uFFFD"
            codePoint < 0x10000 -> codePoint.toChar().toString()
            else -> {
                val offset = codePoint - 0x10000
                buildString(2) {
                    append((0xD800 + (offset shr 10)).toChar())
                    append((0xDC00 + (offset and 0x3FF)).toChar())
                }
            }
        }

    fun isWordSynced(lyrics: String): Boolean =
        (lyrics.contains("<") && lyrics.contains(">") && (lyrics.contains("|") || lyrics.contains(":"))) ||
            lyrics.contains(RICH_SYNC_WORD_REGEX)

    fun isLineSynced(lyrics: String): Boolean =
        lyrics.contains(TIME_REGEX) ||
            lyrics.contains(PAXSENIX_AGENT_LINE_REGEX) ||
            lyrics.contains(PAXSENIX_BG_LINE_REGEX)

    fun getLyricsQuality(lyrics: String): Int {
        if (lyrics.isBlank() || lyrics == "Lyrics not found") return 0
        if (isWordSynced(lyrics)) return 3
        if (isLineSynced(lyrics)) return 2
        return 1
    }
}
