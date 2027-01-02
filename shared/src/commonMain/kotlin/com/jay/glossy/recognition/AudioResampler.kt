package com.jay.glossy.recognition

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Data class representing decoded audio data with its properties.
 */
data class DecodedAudio(
    val data: ByteArray,
    val channelCount: Int,
    val sampleRate: Int,
    val pcmEncoding: Int,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DecodedAudio) return false
        return data.contentEquals(other.data) &&
                channelCount == other.channelCount &&
                sampleRate == other.sampleRate &&
                pcmEncoding == other.pcmEncoding
    }

    override fun hashCode(): Int {
        var result = data.contentHashCode()
        result = 31 * result + channelCount
        result = 31 * result + sampleRate
        result = 31 * result + pcmEncoding
        return result
    }
}

/**
 * Audio resampler using linear interpolation.
 * Resamples mono 16-bit PCM audio to the required sample rate for fingerprinting.
 */
object AudioResampler {

    suspend fun resample(
        decodedAudio: DecodedAudio,
        outputSampleRate: Int
    ): Result<DecodedAudio> = withContext(Dispatchers.Default) {
        if (decodedAudio.sampleRate == outputSampleRate) {
            return@withContext Result.success(decodedAudio)
        }

        try {
            val inputSamples = shortArrayFromByteArray(decodedAudio.data)
            val ratio = outputSampleRate.toDouble() / decodedAudio.sampleRate
            val outputLength = (inputSamples.size * ratio).toInt()
            val outputSamples = ShortArray(outputLength)

            for (i in 0 until outputLength) {
                ensureActive()
                val srcPos = i / ratio
                val srcIndex = srcPos.toInt()
                val fraction = srcPos - srcIndex
                val sample = if (srcIndex + 1 < inputSamples.size) {
                    (inputSamples[srcIndex] * (1.0 - fraction) + inputSamples[srcIndex + 1] * fraction).toInt().toShort()
                } else {
                    inputSamples[srcIndex]
                }
                outputSamples[i] = sample
            }

            val resampledData = byteArrayFromShortArray(outputSamples)

            Result.success(DecodedAudio(
                data = resampledData,
                channelCount = decodedAudio.channelCount,
                sampleRate = outputSampleRate,
                pcmEncoding = decodedAudio.pcmEncoding,
            ))
        } catch (e: Exception) {
            ensureActive()
            Result.failure(e)
        }
    }

    private fun shortArrayFromByteArray(data: ByteArray): ShortArray {
        val shorts = ShortArray(data.size / 2)
        for (i in shorts.indices) {
            val lo = data[i * 2].toInt() and 0xFF
            val hi = (data[i * 2 + 1].toInt() and 0xFF) shl 8
            shorts[i] = (hi or lo).toShort()
        }
        return shorts
    }

    private fun byteArrayFromShortArray(shorts: ShortArray): ByteArray {
        val bytes = ByteArray(shorts.size * 2)
        for (i in shorts.indices) {
            val value = shorts[i].toInt()
            bytes[i * 2] = (value and 0xFF).toByte()
            bytes[i * 2 + 1] = ((value ushr 8) and 0xFF).toByte()
        }
        return bytes
    }
}
