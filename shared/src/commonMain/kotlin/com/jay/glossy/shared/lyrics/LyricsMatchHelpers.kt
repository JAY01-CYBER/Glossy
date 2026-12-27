package com.jay.glossy.shared.lyrics

import kotlinx.coroutines.CancellationException

internal val WHITESPACE_REGEX = Regex("\\s+")

internal inline fun <R> runCatchingCancellable(block: () -> R): Result<R> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }

internal object MusicVideoMatcher {
    private val TITLE_SUFFIX_PATTERN = Regex("""^(?:19|20)\d{2}|pt\s*\d+|part\s*\d+|vol\s*\d+$""", RegexOption.IGNORE_CASE)
    private val ARTIST_SEPARATOR_PATTERN = Regex("""^(?:\s*:\s*|\s+[-–—~|/•]\s*|\s*[/|•]\s*)""")


    private val BRACKETED_DECORATOR_PATTERN =
        Regex(
            """[\(\[\{]\s*(?:official\s+music\s+video|official\s+video|official\s+lyric\s+video|official\s+audio|official\s+4k\s+video|official\s+hd\s+video|official\s+visualizer|official\s+visualiser|music\s+video|lyric\s+video|lyrics\s+video|full\s+video|clip\s+officiel|video\s+oficial|video\s+clip|videoclip|visualizer|visualiser|sing[- ]?along|singalong|audio\s+only|official|audio|video|mv|m/v|hd|hq|4k|1080p)\s*[\)\]\}]""",
            RegexOption.IGNORE_CASE,
        )
    private val DECORATOR_PATTERN =
        Regex(
            """\b(official\s+music\s+video|official\s+video|official\s+lyric\s+video|official\s+audio|official\s+4k\s+video|official\s+hd\s+video|official\s+visualizer|official\s+visualiser|music\s+video|lyric\s+video|lyrics\s+video|full\s+video|clip\s+officiel|video\s+oficial|video\s+clip|videoclip|visualizer|visualiser|sing[- ]?along|singalong|audio\s+only|official|mv|m/v|hd|hq|4k|1080p)\b""",
            RegexOption.IGNORE_CASE,
        )
    private val DELIMITER_REGEX = Regex("""\s+[-–—~]\s+|\s*[:|/•]\s*|\s*//\s*""")

    internal fun cleanCoreTitle(title: String): String {
        val withoutBracketDecorators = title.replace(BRACKETED_DECORATOR_PATTERN, " ").trim()
        val withoutDecorators = withoutBracketDecorators.replace(DECORATOR_PATTERN, " ").trim()
        val cleaned = withoutDecorators.ifBlank { withoutBracketDecorators.ifBlank { title } }
        return normalizeTitle(cleaned)
    }

    internal fun stripArtistPrefix(
        title: String,
        artistNames: Set<String>,
    ): String {
        for (artist in artistNames) {
            if (artist.isBlank()) continue
            val artistPattern = Regex("""^${Regex.escape(artist)}(?:\s*:\s*|\s+[-–—~|/•]\s*|\s*[/|•]\s*)""", RegexOption.IGNORE_CASE)
            val match = artistPattern.find(title)
            if (match != null) {
                return title.substring(match.range.last + 1).trim()
            }
            val normTitle = normalizeTitle(title)
            val normArtist = normalizeName(artist)
            if (normTitle.startsWith(normArtist)) {
                val after = title.drop(artist.length).trimStart()
                val sepPattern = ARTIST_SEPARATOR_PATTERN
                val sepMatch = sepPattern.find(after)
                if (sepMatch != null) {
                    return after.substring(sepMatch.range.last + 1).trim()
                }
            }
        }
        return title
    }

    internal fun titleMatches(
        videoTitle: String,
        trackTitle: String,
        artistNames: Set<String> = emptySet(),
    ): Boolean {
        val normVideo = normalizeTitle(videoTitle)
        val normTrack = normalizeTitle(trackTitle)
        if (normVideo.isBlank() || normTrack.length < MIN_TITLE_COMPARE_LENGTH) return false
        if (normVideo == normTrack) return true

        val strippedVideo = if (artistNames.isNotEmpty()) stripArtistPrefix(videoTitle, artistNames) else videoTitle
        val coreTrack = cleanCoreTitle(trackTitle)
        val coreVideo = cleanCoreTitle(strippedVideo)

        if (coreTrack.isNotBlank() && coreVideo.isNotBlank()) {
            if (coreTrack == coreVideo) return true
            if (normVideo == coreTrack || normalizeTitle(strippedVideo) == coreTrack) return true

            if (coreVideo.startsWith(coreTrack)) {
                val remainder = coreVideo.removePrefix(coreTrack).trim()
                if (remainder.isBlank() ||
                    remainder.all { it.isDigit() || it.isWhitespace() } ||
                    remainder.matches(TITLE_SUFFIX_PATTERN)
                ) {
                    return true
                }
            }

            val sim = levenshteinSimilarity(coreTrack, coreVideo)
            if (sim >= LEVENSHTEIN_TITLE_THRESHOLD) {
                return true
            }

            val segments = splitTitleSegments(videoTitle)
            for (segment in segments) {
                val coreSegment = cleanCoreTitle(segment)
                if (coreSegment.isNotBlank()) {
                    if (coreSegment == coreTrack) return true
                    if (coreSegment.startsWith(coreTrack)) {
                        val remainder = coreSegment.removePrefix(coreTrack).trim()
                        if (remainder.isBlank() ||
                            remainder.all { it.isDigit() || it.isWhitespace() } ||
                            remainder.matches(TITLE_SUFFIX_PATTERN)
                        ) {
                            return true
                        }
                    }
                    if (levenshteinSimilarity(coreSegment, coreTrack) >= LEVENSHTEIN_TITLE_THRESHOLD) {
                        return true
                    }
                }
            }

            if (coreTrack.startsWith(coreVideo) &&
                coreVideo.length >= 6 &&
                coreVideo.length.toDouble() / coreTrack.length >= 0.6
            ) {
                return true
            }
        }

        return false
    }

    private fun splitTitleSegments(title: String): List<String> = title.split(DELIMITER_REGEX).map { it.trim() }.filter { it.isNotBlank() }

    internal fun isDisqualifiedVariant(
        trackTitle: String,
        candidateTitle: String,
    ): Boolean {
        val normTrack = normalizeTitle(trackTitle)
        val normCandidate = normalizeTitle(candidateTitle)
        for (pattern in DISQUALIFYING_VARIANT_PATTERNS) {
            if (!pattern.containsMatchIn(normTrack) && pattern.containsMatchIn(normCandidate)) return true
        }
        return false
    }

    internal fun hasSameAudioVariant(
        video: SongItem,
        track: SongItem,
    ): Boolean {
        val videoVariants = audioVariants(video.title, video.artists)
        val canonicalVideoVariants = video.canonicalAudioVariants()
        // The source can be labeled live without either title identifying the recording.
        if (isLiveType(video.musicVideoType) && "live" !in videoVariants && "live" !in canonicalVideoVariants) return false
        return videoVariants == audioVariants(track.title, track.artists) &&
            canonicalVideoVariants == track.canonicalAudioVariants()
    }

    // Editing a display title does not change the underlying recording.
    private fun SongItem.canonicalAudioVariants(): Set<String> = audioVariants(canonicalTitle ?: title, canonicalArtists ?: artists)

    private fun audioVariants(
        title: String,
        artists: List<ArtistTiny>,
    ): Set<String> {
        val artistNames = artists.map { normalizeName(it.name) }.toSet()
        val core = cleanCoreTitle(stripArtistPrefix(title, artistNames))
        return NON_OFFICIAL_VARIANT_PATTERN.findAll(core).map { it.value }.toSet()
    }

    internal fun candidateMatchesTrackArtist(
        candidateArtists: List<ArtistTiny>,
        trackArtistNames: Set<String>,
    ): Boolean {
        if (candidateArtists.isEmpty() || trackArtistNames.isEmpty()) return false
        return candidateArtists.any { artist ->
            val normalized = normalizeName(artist.name)
            if (normalized.isBlank()) return@any false
            trackArtistNames.any { trackName ->
                if (trackName.isBlank()) return@any false
                normalized == trackName ||
                    (
                        normalized.length >= MIN_ARTIST_NAME_LENGTH &&
                            trackName.length >= MIN_ARTIST_NAME_LENGTH &&
                            (
                                normalized.contains(trackName) ||
                                    trackName.contains(normalized) ||
                                    levenshteinSimilarity(normalized, trackName) >= LEVENSHTEIN_ARTIST_THRESHOLD
                            )
                    )
            }
        }
    }

    private fun SongItem.sharesArtistId(trackArtistIds: Set<String>): Boolean =
        artists.any { artist -> artist.id != null && artist.id in trackArtistIds }

    internal fun normalizeTitle(title: String): String = title.lowercase().replace(NON_WORD_PATTERN, " ").trim()

    internal fun normalizeName(name: String): String = normalizeTitle(name)

    internal fun levenshteinDistance(
        s1: String,

    private val NON_WORD_PATTERN = Regex("[^\\p{L}\\p{M}\\p{N}]+")

    private val DISQUALIFYING_VARIANTS =
        listOf(
            "cover",
            "remix",
            "mashup",
            "medley",
            "karaoke",
            "instrumental",
            "tribute",
            "parody",
            "reaction",
            "tutorial",
            "piano tutorial",
            "guitar tutorial",
            "how to play",
            "lesson",
            "ai cover",
            "fan made",
            "fan-made",
            "fanmade",
            "slowed",
            "sped up",
            "sped-up",
            "speed up",
            "nightcore",
            "8d audio",
            "8d",
            "gameplay",
            "walkthrough",
            "teaser",
            "trailer",
            "behind the scenes",
            "synthesia",
        )

    private val DISQUALIFYING_VARIANT_PATTERNS =
        DISQUALIFYING_VARIANTS.map { variant ->
            val word = normalizeTitle(variant)
            Regex("""(?:\b|\s|^)${Regex.escape(word)}(?:\b|\s|$)""", RegexOption.IGNORE_CASE)
        }

    private val NON_OFFICIAL_VARIANT_PATTERN =
        Regex(
            """\b(remix|remaster|cover|karaoke|instrumental|acapella|a cappella|reverb|slowed|sped[ -_]?up|bass[ -_]?boosted|nightcore|tutorial|lyrics?|lyric[ -]?video|lyrics[ -]?video|loop|8d|8d audio|extended|extended[ -]?version|new[ -]?version|alternate[ -]?version|re[ -]?recorded|rerecorded|remake|re[ -]?mastered|\d{4}[ -]?version|deluxe[ -]?version|ai|live|live[ -]?performance|live[ -]?session|acoustic|visuali[sz]er|audio[ -]?only|fan[ -]?made|reaction|behind[ -]?the[ -]?scenes|trailer|teaser|from[ -]?the[ -]?album|10[ -]?hours|1[ -]?hour|compilation|mashup|mega[ -]?mix|medley)\b""",
            RegexOption.IGNORE_CASE,
        )
}
