package com.metrolist.lastfm

import kotlin.math.abs
import kotlin.math.sin

private const val HEX = "0123456789abcdef"

private val SHIFTS = intArrayOf(
    7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22,
    5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20,
    4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23,
    6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21,
)

private val K = LongArray(64) { i ->
    (abs(sin((i + 1).toDouble())) * 4294967296.0).toLong() and 0xFFFFFFFFL
}

internal fun md5Hex(input: String): String {
    val bytes = input.encodeToByteArray()
    val bitLength = bytes.size.toLong() * 8
    val padding = ((56 - (bytes.size + 1) % 64) + 64) % 64
    val padded = ByteArray(bytes.size + 1 + padding + 8)
    bytes.copyInto(padded)
    padded[bytes.size] = 0x80.toByte()
    for (i in 0 until 8) {
        padded[padded.size - 8 + i] = ((bitLength ushr (8 * i)) and 0xFF).toByte()
    }

    var a0 = 0x67452301L
    var b0 = 0xEFCDAB89L
    var c0 = 0x98BADCFEL
    var d0 = 0x10325476L
    val m = LongArray(16)
    var offset = 0
    while (offset < padded.size) {
        for (i in 0 until 16) {
            val j = offset + i * 4
            m[i] =
                (padded[j].toLong() and 0xFF) or
                    ((padded[j + 1].toLong() and 0xFF) shl 8) or
                    ((padded[j + 2].toLong() and 0xFF) shl 16) or
                    ((padded[j + 3].toLong() and 0xFF) shl 24)
        }
        var a = a0
        var b = b0
        var c = c0
        var d = d0
        for (i in 0 until 64) {
            val f: Long
            val g: Int
            when {
                i < 16 -> {
                    f = (b and c) or (b.inv() and d)
                    g = i
                }
                i < 32 -> {
                    f = (d and b) or (d.inv() and c)
                    g = (5 * i + 1) % 16
                }
                i < 48 -> {
                    f = b xor c xor d
                    g = (3 * i + 5) % 16
                }
                else -> {
                    f = c xor (b or d.inv())
                    g = (7 * i) % 16
                }
            }
            val temp = d
            d = c
            c = b
            val sum = (a + f + K[i] + m[g]) and 0xFFFFFFFFL
            val rotate = SHIFTS[i]
            b = (b + ((sum shl rotate) or (sum ushr (32 - rotate)))) and 0xFFFFFFFFL
            a = temp
        }
        a0 = (a0 + a) and 0xFFFFFFFFL
        b0 = (b0 + b) and 0xFFFFFFFFL
        c0 = (c0 + c) and 0xFFFFFFFFL
        d0 = (d0 + d) and 0xFFFFFFFFL
        offset += 64
    }

    val words = longArrayOf(a0, b0, c0, d0)
    return buildString(32) {
        for (word in words) {
            for (shift in 0 until 32 step 8) {
                val v = ((word ushr shift) and 0xFF).toInt()
                append(HEX[v ushr 4])
                append(HEX[v and 0x0F])
            }
        }
    }
}
