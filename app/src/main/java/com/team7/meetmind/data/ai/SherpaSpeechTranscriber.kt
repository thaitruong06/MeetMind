package com.team7.meetmind.data.ai

import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.Vad
import com.team7.meetmind.core.suspendRunCatching
import com.team7.meetmind.domain.model.RawTranscriptSegment
import com.team7.meetmind.domain.repository.SpeechTranscriber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * Chuyển file ghi âm `.m4a` trên thiết bị sang các đoạn văn bản tiếng Việt thô (kèm mốc giây)
 * hoàn toàn offline bằng `sherpa-onnx-2.0.4` (Silero VAD + Zipformer transducer).
 */
class SherpaSpeechTranscriber(
    context: Context,
    private val pcmDecoder: M4aPcmDecoder
) : SpeechTranscriber {
    private val appContext = context.applicationContext
    private val mutex = Mutex()

    @Volatile
    private var cachedRecognizer: OfflineRecognizer? = null

    override suspend fun transcribeRecording(meetingId: String): Result<List<RawTranscriptSegment>> =
        suspendRunCatching {
            withContext(Dispatchers.Default) {
                mutex.withLock {
                    val pcm = pcmDecoder.decodeMeetingRecording(meetingId)
                    if (pcm.isEmpty()) {
                        error("File ghi âm không có dữ liệu âm thanh")
                    }

                    val recognizer = getOrCreateRecognizer()
                    val segments = transcribeWithVad(recognizer, pcm)
                    if (segments.isNotEmpty() || pcm.size < MIN_FALLBACK_SAMPLES) {
                        segments
                    } else {
                        transcribeByFixedChunks(recognizer, pcm)
                    }
                }
            }
        }

    fun release() {
        cachedRecognizer?.let { runCatching { it.release() } }
        cachedRecognizer = null
    }

    private fun getOrCreateRecognizer(): OfflineRecognizer {
        cachedRecognizer?.let { return it }
        return OfflineRecognizer(
            assetManager = appContext.assets,
            config = SherpaConfigFactory.createOfflineRecognizerConfig()
        ).also { cachedRecognizer = it }
    }

    private suspend fun transcribeWithVad(
        recognizer: OfflineRecognizer,
        pcm: FloatArray
    ): List<RawTranscriptSegment> {
        val windowSize = SherpaConfigFactory.SILERO_VAD_WINDOW_SIZE
        val sampleRate = SherpaConfigFactory.SAMPLE_RATE
        val results = mutableListOf<RawTranscriptSegment>()

        val vad = Vad(
            assetManager = appContext.assets,
            config = SherpaConfigFactory.createVadConfig()
        )
        try {
            var offset = 0
            while (offset < pcm.size) {
                coroutineContext.ensureActive()
                val end = (offset + windowSize).coerceAtMost(pcm.size)
                val chunk = if (end - offset == windowSize) {
                    pcm.copyOfRange(offset, end)
                } else {
                    FloatArray(windowSize).also { padded ->
                        pcm.copyInto(padded, startIndex = offset, endIndex = end)
                    }
                }
                vad.acceptWaveform(chunk)
                drainVadSegments(vad, recognizer, sampleRate, results)
                offset = end
            }

            vad.flush()
            drainVadSegments(vad, recognizer, sampleRate, results)
        } finally {
            runCatching { vad.release() }
        }

        return results
    }

    private suspend fun drainVadSegments(
        vad: Vad,
        recognizer: OfflineRecognizer,
        sampleRate: Int,
        out: MutableList<RawTranscriptSegment>
    ) {
        while (!vad.empty()) {
            coroutineContext.ensureActive()
            val segment = vad.front()
            vad.pop()
            val samples = segment.samples
            if (samples.isEmpty()) continue
            val text = decodeChunk(recognizer, samples)
            if (text.isNotBlank()) {
                val startSeconds = (segment.start / sampleRate).toInt().coerceAtLeast(0)
                val endSeconds = ((segment.start + samples.size) / sampleRate)
                    .toInt()
                    .coerceAtLeast(startSeconds)
                out += RawTranscriptSegment(
                    startSeconds = startSeconds,
                    endSeconds = endSeconds,
                    text = text
                )
            }
        }
    }

    private suspend fun transcribeByFixedChunks(
        recognizer: OfflineRecognizer,
        pcm: FloatArray
    ): List<RawTranscriptSegment> {
        val sampleRate = SherpaConfigFactory.SAMPLE_RATE
        val chunkSize = sampleRate * FALLBACK_CHUNK_SECONDS
        val results = mutableListOf<RawTranscriptSegment>()

        var offset = 0
        while (offset < pcm.size) {
            coroutineContext.ensureActive()
            val end = (offset + chunkSize).coerceAtMost(pcm.size)
            val samples = pcm.copyOfRange(offset, end)
            val text = decodeChunk(recognizer, samples)
            if (text.isNotBlank()) {
                val startSeconds = offset / sampleRate
                val endSeconds = (end / sampleRate).coerceAtLeast(startSeconds)
                results += RawTranscriptSegment(
                    startSeconds = startSeconds,
                    endSeconds = endSeconds,
                    text = text
                )
            }
            offset = end
        }

        return results
    }

    private fun decodeChunk(recognizer: OfflineRecognizer, samples: FloatArray): String {
        val stream = recognizer.createStream()
        return try {
            stream.acceptWaveform(samples, SherpaConfigFactory.SAMPLE_RATE)
            recognizer.decode(stream)
            recognizer.getResult(stream).text.trim()
        } finally {
            runCatching { stream.release() }
        }
    }

    private companion object {
        const val MIN_FALLBACK_SAMPLES = SherpaConfigFactory.SAMPLE_RATE / 4
        const val FALLBACK_CHUNK_SECONDS = 20
    }
}
