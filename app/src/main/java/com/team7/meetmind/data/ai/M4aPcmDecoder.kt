package com.team7.meetmind.data.ai

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.max

/**
 * Giải mã file ghi âm (.m4a/AAC) trên thiết bị sang mảng âm thanh thô PCM Float32 mono 16kHz
 * để đưa vào Sherpa-ONNX (Silero VAD + Zipformer OfflineRecognizer).
 */
class M4aPcmDecoder(context: Context) {
    private val appContext = context.applicationContext

    suspend fun decodeMeetingRecording(meetingId: String): FloatArray {
        val file = File(File(appContext.filesDir, RECORDINGS_DIR), "$meetingId.m4a")
        return decodeFile(file)
    }

    suspend fun decodeFile(file: File): FloatArray = withContext(Dispatchers.Default) {
        require(file.isFile && file.length() > 0L) {
            "Không tìm thấy file ghi âm hợp lệ trên thiết bị"
        }

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            val audioTrackIndex = findAudioTrackIndex(extractor)
                ?: error("File ghi âm không chứa luồng âm thanh")
            extractor.selectTrack(audioTrackIndex)

            val inputFormat = extractor.getTrackFormat(audioTrackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: error("Không xác định được định dạng âm thanh")

            var sampleRate = inputFormat.getIntOrDefault(MediaFormat.KEY_SAMPLE_RATE, TARGET_SAMPLE_RATE)
            var channelCount = inputFormat.getIntOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 1).coerceAtLeast(1)
            val durationUs = inputFormat.getLongOrDefault(MediaFormat.KEY_DURATION, 0L)
            val initialCapacity = if (durationUs > 0L) {
                ((durationUs / 1_000_000.0) * sampleRate).toInt().coerceIn(INITIAL_BUFFER_CAPACITY, MAX_INITIAL_CAPACITY)
            } else {
                INITIAL_BUFFER_CAPACITY
            }

            var pcm = FloatArray(initialCapacity)
            var sampleCount = 0

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(inputFormat, null, null, 0)
                start()
            }

            val bufferInfo = MediaCodec.BufferInfo()
            var inputEos = false
            var outputEos = false

            while (!outputEos) {
                coroutineContext.ensureActive()

                if (!inputEos) {
                    val inputIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                        if (inputBuffer != null) {
                            inputBuffer.clear()
                            val sampleSize = extractor.readSampleData(inputBuffer, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(
                                    inputIndex,
                                    0,
                                    0,
                                    0L,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputEos = true
                            } else {
                                codec.queueInputBuffer(
                                    inputIndex,
                                    0,
                                    sampleSize,
                                    extractor.sampleTime,
                                    0
                                )
                                extractor.advance()
                            }
                        }
                    }
                }

                when (val outputIndex = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFormat = codec.outputFormat
                        sampleRate = outFormat.getIntOrDefault(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
                        channelCount = outFormat.getIntOrDefault(MediaFormat.KEY_CHANNEL_COUNT, channelCount)
                            .coerceAtLeast(1)
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    else -> if (outputIndex >= 0) {
                        if (bufferInfo.size > 0) {
                            val outputBuffer = codec.getOutputBuffer(outputIndex)
                            if (outputBuffer != null) {
                                outputBuffer.position(bufferInfo.offset)
                                outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                                val shortBuffer = outputBuffer.slice()
                                    .order(ByteOrder.LITTLE_ENDIAN)
                                    .asShortBuffer()
                                val totalShorts = shortBuffer.remaining()
                                val frames = totalShorts / channelCount
                                if (frames > 0) {
                                    if (sampleCount + frames > pcm.size) {
                                        val nextCapacity = max(pcm.size * 2, sampleCount + frames)
                                        pcm = pcm.copyOf(nextCapacity)
                                    }
                                    if (channelCount == 1) {
                                        for (i in 0 until frames) {
                                            pcm[sampleCount + i] = (shortBuffer.get() / PCM_16_DIVISOR)
                                                .coerceIn(-1f, 1f)
                                        }
                                    } else {
                                        for (i in 0 until frames) {
                                            var sum = 0f
                                            for (ch in 0 until channelCount) {
                                                sum += shortBuffer.get() / PCM_16_DIVISOR
                                            }
                                            pcm[sampleCount + i] = (sum / channelCount).coerceIn(-1f, 1f)
                                        }
                                    }
                                    sampleCount += frames
                                }
                            }
                        }
                        codec.releaseOutputBuffer(outputIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputEos = true
                        }
                    }
                }
            }

            val mono = if (sampleCount == pcm.size) pcm else pcm.copyOf(sampleCount)
            if (sampleRate == TARGET_SAMPLE_RATE || mono.isEmpty()) {
                mono
            } else {
                resampleLinear(mono, sampleRate, TARGET_SAMPLE_RATE)
            }
        } finally {
            codec?.let { activeCodec ->
                runCatching { activeCodec.stop() }
                runCatching { activeCodec.release() }
            }
            runCatching { extractor.release() }
        }
    }

    private fun findAudioTrackIndex(extractor: MediaExtractor): Int? {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)
            if (mime != null && mime.startsWith("audio/")) return i
        }
        return null
    }

    private fun resampleLinear(input: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
        if (srcRate <= 0 || dstRate <= 0 || srcRate == dstRate || input.isEmpty()) return input
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outputLength = ((input.size.toDouble() * dstRate) / srcRate).toInt().coerceAtLeast(1)
        val output = FloatArray(outputLength)
        val lastIndex = input.size - 1
        for (i in 0 until outputLength) {
            val srcPos = i * ratio
            val idx = srcPos.toInt().coerceIn(0, lastIndex)
            val nextIdx = (idx + 1).coerceAtMost(lastIndex)
            val frac = (srcPos - idx).toFloat()
            output[i] = input[idx] + (input[nextIdx] - input[idx]) * frac
        }
        return output
    }

    private fun MediaFormat.getIntOrDefault(key: String, defaultValue: Int): Int =
        if (containsKey(key)) getInteger(key) else defaultValue

    private fun MediaFormat.getLongOrDefault(key: String, defaultValue: Long): Long =
        if (containsKey(key)) getLong(key) else defaultValue

    companion object {
        const val TARGET_SAMPLE_RATE = 16_000
        private const val RECORDINGS_DIR = "recordings"
        private const val TIMEOUT_US = 10_000L
        private const val PCM_16_DIVISOR = 32_768f
        private const val INITIAL_BUFFER_CAPACITY = TARGET_SAMPLE_RATE * 30
        private const val MAX_INITIAL_CAPACITY = TARGET_SAMPLE_RATE * 60 * 60
    }
}
