package com.jay.glossy.playback.audio

import com.jay.glossy.R

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import timber.log.Timber
import java.lang.ref.Cleaner
import java.nio.ByteBuffer
import java.nio.ByteOrder

@UnstableApi
@Suppress("DEPRECATION")
class VolumeNormalizationAudioProcessor : AudioProcessor {

    private var sampleRate = 0
    private var channelCount = 0
    private var encoding = C.ENCODING_INVALID
    private var bytesPerSample = 0
    private var isActive = false

    @Volatile
    var enabled = false
        set(value) {
            if (field != value) {
                field = value
                Timber.tag(TAG).d("Normalization processor enabled: $value")
                if (nativePtr != 0L) {
                    nativeSetEnabled(nativePtr, value)
                }
            }
        }

    private var outputBuffer: ByteBuffer = EMPTY_BUFFER
    private var inputEnded = false
    @Volatile
    private var nativePtr: Long = 0

    companion object {
        private const val TAG = "VolumeNormalizationProcessor"
        private val EMPTY_BUFFER: ByteBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
        
        // Load native library
        init {
            try {
                System.loadLibrary("glossy_audio")
            } catch (e: UnsatisfiedLinkError) {
                Timber.tag(TAG).w("Failed to load glossy_audio library: ${e.message}")
            }
        }
    }

    // Instance members so JNI resolves Java_com_jay_glossy_playback_audio_VolumeNormalizationAudioProcessor_native*.
    @Suppress("UNUSED_PARAMETER")
    external fun nativeCreate(): Long
    @Suppress("UNUSED_PARAMETER")
    external fun nativeConfigure(ptr: Long, sampleRate: Int, channelCount: Int, encoding: Int): Boolean
    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetEnabled(ptr: Long, enabled: Boolean)
    @Suppress("UNUSED_PARAMETER")
    external fun nativeSetTargetGain(ptr: Long, gainMb: Int)
    @Suppress("UNUSED_PARAMETER")
    external fun nativeQueueInput(ptr: Long, inputBuffer: ByteArray)
    @Suppress("UNUSED_PARAMETER")
    external fun nativeGetOutput(ptr: Long): ByteArray
    @Suppress("UNUSED_PARAMETER")
    external fun nativeQueueEndOfStream(ptr: Long)
    @Suppress("UNUSED_PARAMETER")
    external fun nativeIsEnded(ptr: Long): Boolean
    @Suppress("UNUSED_PARAMETER")
    external fun nativeFlush(ptr: Long)
    @Suppress("UNUSED_PARAMETER")
    external fun nativeReset(ptr: Long)
    @Suppress("UNUSED_PARAMETER")
    external fun nativeIsActive(ptr: Long): Boolean
    @Suppress("UNUSED_PARAMETER")
    external fun nativeDestroy(ptr: Long)

    init {
        nativePtr = try {
            nativeCreate()
        } catch (e: UnsatisfiedLinkError) {
            0L
        }
    }

    @Synchronized
    fun setTargetGain(gainMb: Int) {
        if (nativePtr != 0L) {
            nativeSetTargetGain(nativePtr, gainMb)
        }
    }

    override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (nativePtr == 0L) {
            isActive = false
            return inputAudioFormat
        }

        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        encoding = inputAudioFormat.encoding

        bytesPerSample = when (encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT -> 4
            C.ENCODING_PCM_FLOAT -> 4
            else -> throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }

        Timber.tag(TAG).d("Configured: sampleRate=$sampleRate, channels=$channelCount, encoding=$encoding")

        val success = nativeConfigure(nativePtr, sampleRate, channelCount, encoding)
        if (!success) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }

        isActive = true
        return AudioProcessor.AudioFormat(sampleRate, channelCount, encoding)
    }

    override fun isActive(): Boolean = isActive && nativePtr != 0L

    override fun queueInput(inputBuffer: ByteBuffer) {
        val inputSize = inputBuffer.remaining()
        if (inputSize == 0 || nativePtr == 0L) return

        // Copy to byte array for JNI
        val inputArray = ByteArray(inputSize)
        inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN).get(inputArray)
        
        nativeQueueInput(nativePtr, inputArray)
        
        // Get processed output
        val outputArray = nativeGetOutput(nativePtr)
        if (outputArray.isNotEmpty()) {
            val out = replaceOutputBuffer(outputArray.size)
            out.order(ByteOrder.LITTLE_ENDIAN).put(outputArray)
            out.flip()
        }
    }

    override fun queueEndOfStream() {
        if (nativePtr != 0L) {
            nativeQueueEndOfStream(nativePtr)
        }
        inputEnded = true
    }

    override fun getOutput(): ByteBuffer {
        val buffer = outputBuffer
        outputBuffer = EMPTY_BUFFER
        return buffer
    }

    override fun isEnded(): Boolean {
        return nativePtr != 0L && inputEnded && nativeIsEnded(nativePtr)
    }

    @Deprecated("Deprecated in AudioProcessor")
    override fun flush() {
        if (nativePtr != 0L) {
            nativeFlush(nativePtr)
        }
        outputBuffer = EMPTY_BUFFER
        inputEnded = false
    }

    @Deprecated("Deprecated in AudioProcessor")
    override fun reset() {
        flush()
        if (nativePtr != 0L) {
            nativeReset(nativePtr)
        }
        sampleRate = 0
        channelCount = 0
        encoding = C.ENCODING_INVALID
        bytesPerSample = 0
        isActive = false
        // DO NOT reset enabled or currentGain, as they are controlled by the service
    }

    private fun replaceOutputBuffer(size: Int): ByteBuffer {
        if (outputBuffer.capacity() < size) {
            outputBuffer = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder())
        } else {
            outputBuffer.clear()
        }
        return outputBuffer
    }

    /** Releases the native processor state. Idempotent; call after the owning player is released. */
    @Synchronized
    fun release() {
        if (nativePtr != 0L) {
            nativeDestroy(nativePtr)
            nativePtr = 0L
        }
    }
}
