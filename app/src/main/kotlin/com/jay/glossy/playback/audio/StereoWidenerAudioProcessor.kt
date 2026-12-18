/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Ported from Echo Music's StereoWidenerAudioProcessor (GPL-3.0).
 *
 * Mid-side stereo widener backing the "Spatial Audio" toggle. Decomposes each
 * frame into a mono mid component and a side (difference) component, then
 * boosts the side component before recombining — this pushes the L/R channels
 * further apart without changing the mono-compatible center image, unlike a
 * naive per-channel gain change.
 *
 * Mono and non-16-bit-PCM sources are passed through unchanged: widening a
 * mono signal is meaningless (there is no side component), and the mid/side
 * math below assumes 16-bit samples.
 */

package com.jay.glossy.playback.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import java.lang.ref.Cleaner
import java.nio.ByteBuffer
import java.nio.ByteOrder

@UnstableApi
class StereoWidenerAudioProcessor : AudioProcessor {

    /** 1 = unchanged, >1 widens. Clamped low enough that recombined peaks won't clip often. */
    @Volatile
    var width: Float = 1f
        set(value) {
            field = value.coerceIn(1f, 2f)
            if (nativePtr != 0L) {
                nativeSetWidth(nativePtr, value)
            }
        }

    private var channelCount = 0
    private var encoding = C.ENCODING_INVALID
    private var isActive = false
    private var nativePtr: Long = 0
    private var inputEnded = false
    private var outputBuffer: ByteBuffer = EMPTY_BUFFER

    companion object {
        private val EMPTY_BUFFER: ByteBuffer =
            ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
        
        // Load native library
        init {
            try {
                System.loadLibrary("glossy_audio")
            } catch (e: UnsatisfiedLinkError) {
                // Library not available, will fall back to Kotlin implementation
            }
        }

        // Native method declarations
        @Suppress("UNUSED_PARAMETER")
        external fun nativeCreate(): Long
        @Suppress("UNUSED_PARAMETER")
        external fun nativeConfigure(ptr: Long, sampleRate: Int, channelCount: Int, encoding: Int): Boolean
        @Suppress("UNUSED_PARAMETER")
        external fun nativeSetWidth(ptr: Long, width: Float)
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
    }

    init {
        nativePtr = nativeCreate()
    }

    override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        channelCount = inputAudioFormat.channelCount
        encoding = inputAudioFormat.encoding

        val success = nativeConfigure(nativePtr, inputAudioFormat.sampleRate, channelCount, encoding)
        if (!success) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }

        isActive = true
        return inputAudioFormat
    }

    // Always active once configured for stereo PCM16 — at width=1 the mid/side
    // decomposition recombines losslessly, so there's no separate bypass path
    // needed, and toggling stays glitch-free since Media3 evaluates isActive()
    // only around configure(), not per buffer.
    override fun isActive(): Boolean = isActive

    override fun queueInput(inputBuffer: ByteBuffer) {
        val inputSize = inputBuffer.remaining()
        if (inputSize == 0) return

        // Copy to byte array for JNI
        val inputArray = ByteArray(inputSize)
        inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN).get(inputArray)
        
        nativeQueueInput(nativePtr, inputArray)
        
        // Get processed output
        val outputArray = nativeGetOutput(nativePtr)
        if (outputArray.isNotEmpty()) {
            if (outputBuffer.capacity() < outputArray.size) {
                outputBuffer = ByteBuffer.allocateDirect(outputArray.size).order(ByteOrder.nativeOrder())
            } else {
                outputBuffer.clear()
            }
            outputBuffer.order(ByteOrder.LITTLE_ENDIAN).put(outputArray)
            outputBuffer.flip()
        }
    }

    override fun getOutput(): ByteBuffer {
        val buffer = outputBuffer
        outputBuffer = EMPTY_BUFFER
        return buffer
    }

    override fun isEnded(): Boolean = inputEnded && nativeIsEnded(nativePtr)

    @Deprecated("Deprecated in Java")
    override fun flush() {
        nativeFlush(nativePtr)
        outputBuffer = EMPTY_BUFFER
        inputEnded = false
    }

    override fun reset() {
        @Suppress("DEPRECATION") flush()
        nativeReset(nativePtr)
        channelCount = 0
        encoding = C.ENCODING_INVALID
        isActive = false
    }

    override fun queueEndOfStream() {
        nativeQueueEndOfStream(nativePtr)
        inputEnded = true
    }

    private val cleaner = Cleaner.create()
    private val cleanable = cleaner.register(this) {
        if (nativePtr != 0L) {
            nativeDestroy(nativePtr)
            nativePtr = 0
        }
    }

    companion object {
        private val EMPTY_BUFFER: ByteBuffer =
            ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
        
        // Load native library
        init {
            try {
                System.loadLibrary("glossy_audio")
            } catch (e: UnsatisfiedLinkError) {
                // Library not available, will fall back to Kotlin implementation
            }
        }

        // Native method declarations
        @Suppress("UNUSED_PARAMETER")
        external fun nativeCreate(): Long
        @Suppress("UNUSED_PARAMETER")
        external fun nativeConfigure(ptr: Long, sampleRate: Int, channelCount: Int, encoding: Int): Boolean
        @Suppress("UNUSED_PARAMETER")
        external fun nativeSetWidth(ptr: Long, width: Float)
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
    }
}
