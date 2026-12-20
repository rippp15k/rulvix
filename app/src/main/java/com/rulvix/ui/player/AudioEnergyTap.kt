package com.rulvix.ui.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Audio sink wrapper that copies the decoded audio while it plays, converted to 16 kHz mono frames of
 * 512 samples, each tagged with the exact presentation time of its first sample. [SileroVad] reads them
 * through [poll]. It only works between [start] and [stop]; the audio output itself is never touched.
 */
class AudioEnergyTap(sink: AudioSink) : ForwardingAudioSink(sink) {

    /** [startMs] is in renderer time (see calibration in the view model). */
    class Frame(val startMs: Double, val samples: FloatArray)

    @Volatile private var collecting = false
    @Volatile private var analyzable = false
    @Volatile private var sampleRate = 0
    @Volatile private var channels = 0
    @Volatile private var encoding = C.ENCODING_INVALID
    private var bufferInProgress = false

    private val frames = ConcurrentLinkedQueue<Frame>()
    private val frameBuf = FloatArray(SileroVad.FRAME)
    private var frameFill = 0
    private var frameStartIdx = 0L
    private var emitted = 0L
    private var runStartUs = 0L
    private var expectedPtsUs = Long.MIN_VALUE
    private var decimAcc = 0.0
    private var antiAlias: Biquad? = null

    fun start() {
        frames.clear()
        resetRun()
        collecting = true
    }

    fun stop() {
        collecting = false
    }

    fun poll(): Frame? = frames.poll()

    fun hasAnalyzableAudio(): Boolean = analyzable

    /** Position of the audio currently being heard, in renderer time (same base as the frames). */
    fun heardPositionUs(): Long = getCurrentPositionUs(false)

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        sampleRate = inputFormat.sampleRate
        channels = inputFormat.channelCount
        encoding = inputFormat.pcmEncoding
        analyzable = inputFormat.sampleMimeType == MimeTypes.AUDIO_RAW &&
            (encoding == C.ENCODING_PCM_16BIT || encoding == C.ENCODING_PCM_FLOAT) &&
            sampleRate > 0 && channels > 0
        bufferInProgress = false
        antiAlias = if (sampleRate > SileroVad.SAMPLE_RATE) {
            Biquad.lowPass(minOf(7000.0, sampleRate * 0.45), sampleRate.toDouble())
        } else null
        resetRun()
        super.configure(inputFormat, specifiedBufferSize, outputChannels)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        if (collecting && analyzable && !bufferInProgress) {
            try {
                analyze(buffer, presentationTimeUs)
            } catch (_: Throwable) {
            }
            bufferInProgress = true
        }
        val consumed = super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        if (consumed) bufferInProgress = false
        return consumed
    }

    override fun flush() {
        bufferInProgress = false
        resetRun()
        super.flush()
    }

    override fun reset() {
        bufferInProgress = false
        super.reset()
    }

    private fun resetRun() {
        frameFill = 0
        emitted = 0L
        decimAcc = 0.0
        expectedPtsUs = Long.MIN_VALUE
    }

    private fun analyze(source: ByteBuffer, presentationTimeUs: Long) {
        val rate = sampleRate
        val ch = channels
        val isFloat = encoding == C.ENCODING_PCM_FLOAT
        val bytesPerSample = if (isFloat) 4 else 2
        val bytesPerFrame = ch * bytesPerSample
        val buf = source.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val startPos = buf.position()
        val totalFrames = buf.remaining() / bytesPerFrame
        if (totalFrames <= 0) return

        // A jump in presentation time (seek) starts a new contiguous run.
        if (expectedPtsUs == Long.MIN_VALUE || abs(presentationTimeUs - expectedPtsUs) > 100_000L) {
            resetRun()
            runStartUs = presentationTimeUs
        }
        val step = rate.toDouble() / SileroVad.SAMPLE_RATE
        val aa = antiAlias
        for (f in 0 until totalFrames) {
            var mono = 0.0
            val frameBase = startPos + f * bytesPerFrame
            for (c in 0 until ch) {
                val idx = frameBase + c * bytesPerSample
                mono += if (isFloat) buf.getFloat(idx).toDouble() else buf.getShort(idx) / 32768.0
            }
            mono /= ch
            val y = if (aa != null) aa.process(mono) else mono
            decimAcc += 1.0
            while (decimAcc >= step) {
                decimAcc -= step
                push(y.toFloat())
            }
        }
        expectedPtsUs = presentationTimeUs + totalFrames * 1_000_000L / rate
    }

    private fun push(v: Float) {
        if (frameFill == 0) frameStartIdx = emitted
        frameBuf[frameFill++] = v
        emitted++
        if (frameFill == SileroVad.FRAME) {
            val startMs = runStartUs / 1000.0 + frameStartIdx * 1000.0 / SileroVad.SAMPLE_RATE
            frames.add(Frame(startMs, frameBuf.copyOf()))
            if (frames.size > 6000) frames.poll()
            frameFill = 0
        }
    }

    /** RBJ biquad low-pass, Butterworth response, transposed direct form II. */
    private class Biquad(
        private val b0: Double, private val b1: Double, private val b2: Double,
        private val a1: Double, private val a2: Double
    ) {
        private var z1 = 0.0
        private var z2 = 0.0

        fun process(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }

        companion object {
            fun lowPass(fc: Double, fs: Double): Biquad {
                val w0 = 2.0 * PI * fc / fs
                val c = cos(w0)
                val alpha = sin(w0) / (2.0 * 0.70710678)
                val a0 = 1.0 + alpha
                return Biquad(
                    (1.0 - c) / 2.0 / a0, (1.0 - c) / a0, (1.0 - c) / 2.0 / a0,
                    -2.0 * c / a0, (1.0 - alpha) / a0
                )
            }
        }
    }
}
