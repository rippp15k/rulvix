package com.rulvix.ui.player

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.FloatBuffer
import java.nio.LongBuffer

/**
 * Silero VAD (neural voice activity detector) running on ONNX Runtime. Takes 16 kHz audio in frames of
 * 512 samples (32 ms) and returns the probability that a human voice is speaking, ignoring music and
 * sound effects. Handles both the v4 (h/c state) and v5+ (single state + context) model layouts.
 *
 * The model file is looked up in app assets (silero_vad.onnx), then in app storage, and is otherwise
 * downloaded once (about 2 MB) and cached.
 */
class SileroVad private constructor(
    private val env: OrtEnvironment,
    private val session: OrtSession,
    private val legacy: Boolean
) : AutoCloseable {

    private val state = FloatArray(2 * 128)
    private val h = FloatArray(2 * 64)
    private val c = FloatArray(2 * 64)
    private val ctx = FloatArray(CONTEXT)
    private val srShape: LongArray =
        if (((session.inputInfo["sr"]?.info as? TensorInfo)?.shape?.size ?: 0) == 0) longArrayOf() else longArrayOf(1L)

    fun reset() {
        state.fill(0f); h.fill(0f); c.fill(0f); ctx.fill(0f)
    }

    /** @param frame 512 samples, 16 kHz, range -1..1 */
    fun process(frame: FloatArray): Float = if (legacy) processLegacy(frame) else processModern(frame)

    @Suppress("UNCHECKED_CAST")
    private fun processModern(frame: FloatArray): Float {
        val input = FloatArray(CONTEXT + FRAME)
        System.arraycopy(ctx, 0, input, 0, CONTEXT)
        System.arraycopy(frame, 0, input, CONTEXT, FRAME)
        System.arraycopy(frame, FRAME - CONTEXT, ctx, 0, CONTEXT)
        val tIn = OnnxTensor.createTensor(env, FloatBuffer.wrap(input), longArrayOf(1L, input.size.toLong()))
        val tState = OnnxTensor.createTensor(env, FloatBuffer.wrap(state), longArrayOf(2L, 1L, 128L))
        val tSr = OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(SAMPLE_RATE.toLong())), srShape)
        try {
            session.run(mapOf("input" to tIn, "state" to tState, "sr" to tSr)).use { res ->
                val prob = (res[0].value as Array<FloatArray>)[0][0]
                val ns = res[1].value as Array<Array<FloatArray>>
                var k = 0
                for (a in ns) for (b in a) for (v in b) state[k++] = v
                return prob
            }
        } finally {
            tIn.close(); tState.close(); tSr.close()
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun processLegacy(frame: FloatArray): Float {
        val tIn = OnnxTensor.createTensor(env, FloatBuffer.wrap(frame), longArrayOf(1L, FRAME.toLong()))
        val tH = OnnxTensor.createTensor(env, FloatBuffer.wrap(h), longArrayOf(2L, 1L, 64L))
        val tC = OnnxTensor.createTensor(env, FloatBuffer.wrap(c), longArrayOf(2L, 1L, 64L))
        val tSr = OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(SAMPLE_RATE.toLong())), srShape)
        try {
            session.run(mapOf("input" to tIn, "h" to tH, "c" to tC, "sr" to tSr)).use { res ->
                val prob = (res[0].value as Array<FloatArray>)[0][0]
                var k = 0
                for (a in res[1].value as Array<Array<FloatArray>>) for (b in a) for (v in b) h[k++] = v
                k = 0
                for (a in res[2].value as Array<Array<FloatArray>>) for (b in a) for (v in b) c[k++] = v
                return prob
            }
        } finally {
            tIn.close(); tH.close(); tC.close(); tSr.close()
        }
    }

    override fun close() {
        try { session.close() } catch (_: Throwable) {}
    }

    companion object {
        const val FRAME = 512
        const val FRAME_MS = 32L
        const val SAMPLE_RATE = 16000
        private const val CONTEXT = 64
        private const val MODEL_FILE = "silero_vad.onnx"
        private const val MIN_MODEL_BYTES = 500_000

        private val URLS = listOf(
            "https://raw.githubusercontent.com/snakers4/silero-vad/master/src/silero_vad/data/silero_vad.onnx",
            "https://raw.githubusercontent.com/snakers4/silero-vad/v5.1.2/src/silero_vad/data/silero_vad.onnx",
            "https://huggingface.co/onnx-community/silero-vad/resolve/main/onnx/model.onnx",
            "https://raw.githubusercontent.com/snakers4/silero-vad/v5.0/files/silero_vad.onnx",
            "https://raw.githubusercontent.com/snakers4/silero-vad/v4.0/files/silero_vad.onnx"
        )

        /** Loads (downloading once if needed) the model and creates a detector. Throws with a readable message. */
        suspend fun load(context: Context, onStatus: (String) -> Unit): SileroVad = withContext(Dispatchers.IO) {
            val bytes = modelBytes(context, onStatus)
            onStatus("Starting voice detector…")
            val env = OrtEnvironment.getEnvironment()
            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(1)
                setInterOpNumThreads(1)
            }
            val session = try {
                env.createSession(bytes, opts)
            } catch (t: Throwable) {
                // A cached file may be corrupt: drop it so the next try downloads again.
                File(context.filesDir, MODEL_FILE).delete()
                throw IOException("Voice model could not be loaded: ${t.message}")
            }
            SileroVad(env, session, legacy = session.inputNames.contains("h"))
        }

        private fun modelBytes(context: Context, onStatus: (String) -> Unit): ByteArray {
            try {
                context.assets.open(MODEL_FILE).use { return it.readBytes() }
            } catch (_: Throwable) {
            }
            val cached = File(context.filesDir, MODEL_FILE)
            if (cached.exists() && cached.length() > MIN_MODEL_BYTES) return cached.readBytes()

            var lastError = "no connection"
            for ((i, url) in URLS.withIndex()) {
                onStatus("Downloading voice model… (${i + 1}/${URLS.size})")
                try {
                    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15_000
                        readTimeout = 40_000
                        instanceFollowRedirects = true
                    }
                    if (conn.responseCode != 200) {
                        lastError = "HTTP ${conn.responseCode}"
                        conn.disconnect()
                        continue
                    }
                    val out = ByteArrayOutputStream()
                    conn.inputStream.use { it.copyTo(out) }
                    conn.disconnect()
                    val data = out.toByteArray()
                    if (data.size < MIN_MODEL_BYTES || data[0].toInt() != 0x08) {
                        lastError = "bad file"
                        continue
                    }
                    val tmp = File(context.filesDir, "$MODEL_FILE.tmp")
                    tmp.writeBytes(data)
                    tmp.renameTo(cached)
                    return data
                } catch (t: Throwable) {
                    lastError = t.message ?: t.javaClass.simpleName
                }
            }
            throw IOException("Couldn't download the voice model ($lastError). Check your internet and try again")
        }
    }
}
