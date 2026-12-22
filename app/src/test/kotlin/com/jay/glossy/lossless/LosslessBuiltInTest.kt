/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.lossless

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LosslessBuiltInTest {

    // ── FLAC STREAMINFO ──────────────────────────────────────────────────────

    @Test
    fun `flac streaminfo is parsed from the first 42 bytes`() {
        val totalSamples = 213L * 44_100L
        val info = FlacStreamInfo.parse(flacHeader(44_100, 2, 16, totalSamples))!!
        assertEquals(44_100, info.sampleRateHz)
        assertEquals(2, info.channels)
        assertEquals(16, info.bitDepth)
        assertEquals(totalSamples, info.totalSamples)
        assertEquals(213.0, info.durationSeconds, 0.0001)
        assertTrue(info.durationMatches(213))
    }

    @Test
    fun `flac streaminfo reads hi-res fields and rejects malformed headers`() {
        val hiRes = FlacStreamInfo.parse(flacHeader(96_000, 2, 24, 200L * 96_000L))!!
        assertEquals(96_000, hiRes.sampleRateHz)
        assertEquals(24, hiRes.bitDepth)
        assertEquals(200.0, hiRes.durationSeconds, 0.0001)

        assertNull("short header", FlacStreamInfo.parse(ByteArray(41)))
        assertNull("wrong magic", FlacStreamInfo.parse(flacHeader(44_100, 2, 16, 44_100).also { it[0] = 0x58 }))
        assertNull(
            "first block is not STREAMINFO",
            FlacStreamInfo.parse(flacHeader(44_100, 2, 16, 44_100, blockType = 2)),
        )
        assertNull(
            "STREAMINFO length must be 34",
            FlacStreamInfo.parse(flacHeader(44_100, 2, 16, 44_100).also { it[7] = 33 }),
        )
        assertNull(
            "zero sample rate",
            FlacStreamInfo.parse(
                flacHeader(44_100, 2, 16, 44_100).also {
                    it[18] = 0
                    it[19] = 0
                    it[20] = (it[20].toInt() and 0x0F).toByte()
                },
            ),
        )
        assertNull("three bits per sample", FlacStreamInfo.parse(flacHeader(44_100, 2, 3, 44_100)))
    }

    @Test
    fun `flac duration tolerance is five seconds or three percent`() {
        val short = FlacStreamInfo.parse(flacHeader(44_100, 2, 16, 100L * 44_100L))!!
        assertTrue(short.durationMatches(105))
        assertTrue(short.durationMatches(95))
        assertFalse(short.durationMatches(106))

        val long = FlacStreamInfo.parse(flacHeader(44_100, 2, 16, 300L * 44_100L))!!
        assertTrue(long.durationMatches(308))
        assertFalse(long.durationMatches(310))

        assertTrue("unknown total samples cannot disagree", short.copy(totalSamples = 0).durationMatches(200))
        assertTrue("missing duration cannot disagree", short.durationMatches(0))
    }

    // ── Arcod ────────────────────────────────────────────────────────────────

    @Test
    fun `arcod search unwraps item rows and skips unusable tracks`() {
        val body =
            """
            {
              "success": true,
              "data": {
                "tracks": {
                  "items": [
                    {
                      "item": {
                        "id": 9140031,
                        "title": "Get Lucky",
                        "version": "Remastered",
                        "duration": 369,
                        "performer": { "name": "Daft Punk" },
                        "artists": [{ "name": "Daft Punk" }, { "name": "Pharrell Williams" }]
                      }
                    },
                    {
                      "id": "194620004",
                      "title": "Fluffing a Duck",
                      "version": null,
                      "duration": 67,
                      "artists": [{ "name": "Kevin MacLeod" }, { "name": "Someone Else" }]
                    },
                    { "item": { "id": "not-numeric", "title": "Bad id", "duration": 10, "performer": { "name": "X" } } },
                    { "item": { "id": 12, "title": "No duration", "performer": { "name": "X" } } }
                  ]
                }
              }
            }
            """.trimIndent()

        val rows = LosslessMatch.parseArcodSearch(body)
        assertNotNull(rows)
        val parsed = rows!!
        assertEquals(2, parsed.size)

        val first = parsed[0]
        assertEquals(BuiltInProvider.ARCOD, first.provider)
        assertEquals("9140031", first.id)
        assertEquals("Get Lucky", first.title)
        assertEquals("Daft Punk", first.artist)
        assertEquals(369, first.durationSeconds)
        assertEquals("Remastered", first.version)

        val second = parsed[1]
        assertEquals("194620004", second.id)
        assertEquals("", second.version)
        assertEquals("Kevin MacLeod, Someone Else", second.artist)
    }

    @Test
    fun `arcod search reads quality fields and skips rows that are not streamable`() {
        val body =
            """
            {
              "success": true,
              "data": {
                "tracks": {
                  "items": [
                    {
                      "item": {
                        "id": 1,
                        "title": "Hi-res Track",
                        "duration": 200,
                        "streamable": true,
                        "hires": true,
                        "hires_streamable": true,
                        "maximum_bit_depth": 24,
                        "maximum_sampling_rate": 96,
                        "performer": { "name": "Artist" }
                      }
                    },
                    {
                      "id": "2",
                      "title": "CD Track",
                      "duration": 200,
                      "streamable": true,
                      "hires": false,
                      "maximum_bit_depth": 16,
                      "maximum_sampling_rate": 44.1,
                      "artists": [{ "name": "Artist" }]
                    },
                    {
                      "id": 3,
                      "title": "24-bit flagged as lossless",
                      "duration": 180,
                      "streamable": true,
                      "hires": false,
                      "maximum_bit_depth": "24",
                      "maximum_sampling_rate": "48",
                      "performer": { "name": "Artist" }
                    },
                    {
                      "id": 4,
                      "title": "Unavailable master",
                      "duration": 200,
                      "streamable": false,
                      "hires": true,
                      "maximum_bit_depth": 24,
                      "maximum_sampling_rate": 96,
                      "performer": { "name": "Artist" }
                    }
                  ]
                }
              }
            }
            """.trimIndent()

        val rows = LosslessMatch.parseArcodSearch(body)
        assertNotNull(rows)
        val parsed = rows!!
        assertEquals(3, parsed.size)

        assertEquals("1", parsed[0].id)
        assertTrue(parsed[0].hiRes)
        assertEquals(96_000, parsed[0].sampleRateHz)

        assertEquals("2", parsed[1].id)
        assertFalse(parsed[1].hiRes)
        assertEquals(44_100, parsed[1].sampleRateHz)

        assertEquals("3", parsed[2].id)
        assertTrue("24-bit is hi-res even when the flag is false", parsed[2].hiRes)
        assertEquals(48_000, parsed[2].sampleRateHz)
    }

    @Test
    fun `arcod search skips multichannel masters the player cannot render`() {
        val body =
            """
            {
              "success": true,
              "data": {
                "tracks": {
                  "items": [
                    {
                      "item": {
                        "id": 1,
                        "title": "Surround Mix",
                        "duration": 200,
                        "streamable": true,
                        "maximum_channel_count": 6,
                        "maximum_bit_depth": 24,
                        "maximum_sampling_rate": 96,
                        "performer": { "name": "Artist" }
                      }
                    },
                    {
                      "item": {
                        "id": 2,
                        "title": "Stereo Mix",
                        "duration": 200,
                        "streamable": true,
                        "maximum_channel_count": 2,
                        "maximum_bit_depth": 24,
                        "maximum_sampling_rate": 96,
                        "performer": { "name": "Artist" }
                      }
                    },
                    {
                      "id": 3,
                      "title": "String channel count",
                      "duration": 180,
                      "streamable": true,
                      "maximum_channel_count": "6",
                      "performer": { "name": "Artist" }
                    }
                  ]
                }
              }
            }
            """.trimIndent()

        val parsed = LosslessMatch.parseArcodSearch(body)!!
        assertEquals(listOf("2"), parsed.map { it.id })
    }

    @Test
    fun `arcod search rejects failed or malformed payloads`() {
        assertNull(LosslessMatch.parseArcodSearch("not json"))
        assertNull(LosslessMatch.parseArcodSearch("""{"success":false}"""))
        assertNull(LosslessMatch.parseArcodSearch("""{"success":true,"data":{}}"""))
        assertEquals(
            emptyList<LosslessCandidate>(),
            LosslessMatch.parseArcodSearch("""{"success":true,"data":{"tracks":{"items":[]}}}"""),
        )
    }

    @Test
    fun `arcod stream url only accepts relay hosts and stream paths`() {
        assertEquals(
            "https://relay.arcod.xyz/stream?t=abc%2Bdef",
            LosslessMatch.parseArcodStreamUrl(
                """{"url":"https://relay.arcod.xyz/stream?t=abc%2Bdef","mimeType":"audio/flac"}""",
            ),
        )
        assertEquals(
            "https://api.arcod.xyz/v2/stream/play?t=x",
            LosslessMatch.parseArcodStreamUrl("""{"url":"https://api.arcod.xyz/v2/stream/play?t=x"}"""),
        )
        assertNull(LosslessMatch.parseArcodStreamUrl("""{"url":"https://evil.example/stream?t=x"}"""))
        assertNull(LosslessMatch.parseArcodStreamUrl("""{"mimeType":"audio/flac"}"""))

        assertFalse(LosslessMatch.isAllowedArcodStreamUrl("http://relay.arcod.xyz/stream?t=x"))
        assertFalse(LosslessMatch.isAllowedArcodStreamUrl("https://relay.arcod.xyz/other?t=x"))
        assertFalse(LosslessMatch.isAllowedArcodStreamUrl("https://relay.arcod.xyz/stream"))
        assertFalse(LosslessMatch.isAllowedArcodStreamUrl("https://relay.arcod.xyz.evil.test/stream?t=x"))
        assertFalse(LosslessMatch.isAllowedArcodStreamUrl("https://user@relay.arcod.xyz/stream?t=x"))
        assertFalse(LosslessMatch.isAllowedArcodStreamUrl("https://relay.arcod.xyz:444/stream?t=x"))
        assertFalse(LosslessMatch.isAllowedArcodStreamUrl("https://relay.arcod.xyz/stream?t=x#frag"))
    }

    // ── Kuwo ─────────────────────────────────────────────────────────────────

    @Test
    fun `kuwo search reads stringified minfo and keeps the best flac bitrate`() {
        val body =
            """
            {
              "code": 0,
              "data": {
                "list": [
                  {
                    "id": "123456",
                    "name": "Blinding Lights",
                    "artist": "The Weeknd",
                    "duration": "200",
                    "minfo": "[{\"format\":\"mp3\",\"bitrate\":320},{\"format\":\"flac\",\"bitrate\":1000},{\"format\":\"flac\",\"bitrate\":2000}]",
                    "time": "1700000000",
                    "sign": "0123456789abcdef0123456789abcdef",
                    "album_name": "Blinding Lights (Explicit)"
                  },
                  {
                    "id": 789,
                    "name": "Song",
                    "artist": "Alice &amp; Bob",
                    "duration": "210",
                    "minfo": [{"format": "FLAC", "bitrate": "2000"}],
                    "time": 99,
                    "sign": "FEDCBA9876543210fedcba9876543210",
                    "album_name": "Song (Live) (Explicit)"
                  },
                  {
                    "id": "555",
                    "name": "No signature",
                    "artist": "X",
                    "duration": "100",
                    "minfo": [{"format": "flac", "bitrate": 2000}],
                    "time": "1"
                  },
                  {
                    "id": "556",
                    "name": "Lossy only",
                    "artist": "X",
                    "duration": "100",
                    "minfo": [{"format": "mp3", "bitrate": 320}],
                    "time": "1",
                    "sign": "0123456789abcdef0123456789abcdef"
                  }
                ]
              }
            }
            """.trimIndent()

        val rows = LosslessMatch.parseKuwoSearch(body)
        assertNotNull(rows)
        val parsed = rows!!
        assertEquals(2, parsed.size)

        val first = parsed[0]
        assertEquals(BuiltInProvider.KUWO, first.provider)
        assertEquals("123456", first.id)
        assertEquals("Blinding Lights", first.title)
        assertEquals("The Weeknd", first.artist)
        assertEquals(200, first.durationSeconds)
        assertEquals("2000", first.kuwoBitrate)
        assertEquals("1700000000", first.kuwoTime)
        assertEquals("0123456789abcdef0123456789abcdef", first.kuwoSign)
        assertEquals("", first.version)

        val second = parsed[1]
        assertEquals("Alice, Bob", second.artist)
        assertEquals("2000", second.kuwoBitrate)
        assertEquals("(Live)", second.version)
    }

    @Test
    fun `kuwo search rejects error codes and rows without flac`() {
        assertNull(LosslessMatch.parseKuwoSearch("""{"code":-1,"msg":"rate limited"}"""))
        assertNull(LosslessMatch.parseKuwoSearch("not json"))
        assertEquals(
            emptyList<LosslessCandidate>(),
            LosslessMatch.parseKuwoSearch("""{"code":0,"data":{"list":[]}}"""),
        )
    }

    @Test
    fun `kuwo stream url must answer for the requested song on a kuwo host`() {
        val body =
            """{"code":0,"data":{"format":"flac","songid":"123456","url":"https://other-er.kuwo.cn/abc?sig=1"}}"""
        assertEquals("https://other-er.kuwo.cn/abc?sig=1", LosslessMatch.parseKuwoStreamUrl(body, "123456"))
        assertNull("different song", LosslessMatch.parseKuwoStreamUrl(body, "1234567"))
        assertNull(
            "not flac",
            LosslessMatch.parseKuwoStreamUrl(body.replace("\"flac\"", "\"mp3\""), "123456"),
        )
        assertNull("error code", LosslessMatch.parseKuwoStreamUrl("""{"code":-1}""", "123456"))
        assertNull(
            "foreign host",
            LosslessMatch.parseKuwoStreamUrl(
                """{"code":0,"data":{"format":"flac","songid":"1","url":"https://evil.example/a"}}""",
                "1",
            ),
        )

        assertTrue(LosslessMatch.isAllowedKuwoStreamUrl("https://other-lv.kuwo.cn/abc.flac"))
        assertTrue(LosslessMatch.isAllowedKuwoStreamUrl("https://kuwo.cn/abc.flac"))
        assertFalse(LosslessMatch.isAllowedKuwoStreamUrl("http://other-er.kuwo.cn/abc"))
        assertFalse(LosslessMatch.isAllowedKuwoStreamUrl("https://evilkuwo.cn/abc"))
        assertFalse(LosslessMatch.isAllowedKuwoStreamUrl("https://kuwo.cn.evil.example/abc"))
        assertFalse(LosslessMatch.isAllowedKuwoStreamUrl("https://user@kuwo.cn/abc"))
        assertFalse(LosslessMatch.isAllowedKuwoStreamUrl("https://kuwo.cn"))
        assertFalse(LosslessMatch.isAllowedKuwoStreamUrl("https://other-er.kuwo.cn/abc#frag"))
        assertFalse(LosslessMatch.isAllowedKuwoStreamUrl("https://other-er.kuwo.cn:444/abc"))
    }

    // ── Matching ─────────────────────────────────────────────────────────────

    @Test
    fun `ranking prefers the studio recording and rejects live, cover and wrong artist`() {
        val candidates =
            listOf(
                candidate("1", "Blinding Lights (Live)", "The Weeknd", 200),
                candidate("2", "Blinding Lights", "The Weeknd", 240),
                candidate("3", "Blinding Lights", "Cover Band", 200),
                candidate("4", "Blinding Lights (Remastered 2020)", "The Weeknd", 203),
                candidate("5", "Blinding Lights", "The Weeknd", 200),
                candidate("6", "Blinding Lights (Radio Edit)", "The Weeknd", 200),
                candidate("7", "Blinding Lights", "", 200),
            )
        val ranked = LosslessMatch.rank(candidates, "Blinding Lights", "The Weeknd", 200)
        assertEquals(listOf("5", "4"), ranked.map { it.id })
    }

    @Test
    fun `ranking prefers a hi-res master and the highest sample rate`() {
        val ranked =
            LosslessMatch.rank(
                listOf(
                    candidate("cd", "Blinding Lights", "The Weeknd", 200, sampleRateHz = 44_100),
                    candidate(
                        "hi-res 44",
                        "Blinding Lights",
                        "The Weeknd",
                        200,
                        hiRes = true,
                        sampleRateHz = 44_100,
                    ),
                    candidate(
                        "hi-res 96",
                        "Blinding Lights",
                        "The Weeknd",
                        200,
                        hiRes = true,
                        sampleRateHz = 96_000,
                    ),
                    candidate(
                        "hi-res 48",
                        "Blinding Lights",
                        "The Weeknd",
                        200,
                        hiRes = true,
                        sampleRateHz = 48_000,
                    ),
                ),
                "Blinding Lights",
                "The Weeknd",
                200,
            )
        assertEquals(listOf("hi-res 96", "hi-res 48", "hi-res 44", "cd"), ranked.map { it.id })
    }

    @Test
    fun `ranking keeps a requested live version and matches feature credits`() {
        val live =
            LosslessMatch.rank(
                listOf(
                    candidate("1", "Song", "Artist", 200),
                    candidate("2", "Song (Live)", "Artist", 200),
                ),
                "Song (Live)",
                "Artist",
                200,
            )
        assertEquals(listOf("2"), live.map { it.id })

        val featured =
            LosslessMatch.rank(
                listOf(candidate("1", "Get Lucky", "Daft Punk", 248)),
                "Get Lucky (feat. Pharrell Williams)",
                "Daft Punk feat. Pharrell Williams",
                248,
            )
        assertEquals(listOf("1"), featured.map { it.id })

        val remastered =
            LosslessMatch.rank(
                listOf(candidate("1", "Song", "Band", 200)),
                "Song (Remastered 2011)",
                "Band",
                200,
            )
        assertEquals(listOf("1"), remastered.map { it.id })
    }

    @Test
    fun `ranking rejects a weak partial match outside the score threshold`() {
        val candidates = listOf(candidate("1", "Lights", "", 212))
        assertTrue(
            "partial title + weak duration without an artist must not qualify",
            LosslessMatch.rank(candidates, "Blinding Lights", "", 200).isEmpty(),
        )
        assertTrue(
            "a duration outside tolerance must not qualify",
            LosslessMatch.rank(
                listOf(candidate("2", "Blinding Lights", "The Weeknd", 230)),
                "Blinding Lights",
                "The Weeknd",
                200,
            ).isEmpty(),
        )
    }

    @Test
    fun `search title strips edition brackets and noise suffixes`() {
        assertEquals("Never Gonna Give You Up", LosslessMatch.searchTitle("Never Gonna Give You Up (Official Video)"))
        assertEquals("Get Lucky", LosslessMatch.searchTitle("Get Lucky (feat. Pharrell Williams)"))
        assertEquals("Blinding Lights", LosslessMatch.searchTitle("Blinding Lights - Radio Edit"))
        assertEquals("Rock & Roll", LosslessMatch.searchTitle("Rock &amp; Roll"))
        assertEquals("", LosslessMatch.searchTitle("   "))
        assertEquals("", LosslessMatch.searchTitle(null))
    }

    @Test
    fun `primary artist keeps the lead credit`() {
        assertEquals("Main Artist", LosslessMatch.primaryArtist("Main Artist feat. Guest & Other"))
        assertEquals("The Weeknd", LosslessMatch.primaryArtist("The Weeknd"))
        assertEquals("A", LosslessMatch.primaryArtist("A & B"))
        assertEquals("", LosslessMatch.primaryArtist(null))
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private fun candidate(
        id: String,
        title: String,
        artist: String,
        durationSeconds: Int,
        version: String = "",
        hiRes: Boolean = false,
        sampleRateHz: Int = 0,
    ): LosslessCandidate =
        LosslessCandidate(
            provider = BuiltInProvider.ARCOD,
            id = id,
            title = title,
            artist = artist,
            durationSeconds = durationSeconds,
            version = version,
            kuwoBitrate = "2000",
            kuwoTime = "1",
            kuwoSign = "0123456789abcdef0123456789abcdef",
            hiRes = hiRes,
            sampleRateHz = sampleRateHz,
        )

    private fun flacHeader(
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int,
        totalSamples: Long,
        blockType: Int = 0,
    ): ByteArray {
        val bytes = ByteArray(42)
        "fLaC".toByteArray(Charsets.US_ASCII).copyInto(bytes)
        bytes[4] = (0x80 or (blockType and 0x7F)).toByte()
        bytes[7] = 34
        bytes[18] = (sampleRate shr 12).toByte()
        bytes[19] = (sampleRate shr 4).toByte()
        bytes[20] =
            (
                ((sampleRate and 0x0F) shl 4) or
                    (((channels - 1) and 0x07) shl 1) or
                    (((bitsPerSample - 1) shr 4) and 0x01)
                ).toByte()
        bytes[21] =
            (
                (((bitsPerSample - 1) and 0x0F) shl 4) or
                    ((totalSamples shr 32).toInt() and 0x0F)
                ).toByte()
        bytes[22] = (totalSamples shr 24).toByte()
        bytes[23] = (totalSamples shr 16).toByte()
        bytes[24] = (totalSamples shr 8).toByte()
        bytes[25] = totalSamples.toByte()
        return bytes
    }
}
