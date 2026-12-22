package com.team7.meetmind.data.ai

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.VadModelConfig

/**
 * Tạo cấu hình khởi tạo cho Silero VAD (cắt đoạn theo khoảng lặng) và Zipformer tiếng Việt
 * offline từ thư mục `app/src/main/assets/` với thư viện `sherpa-onnx-2.0.4.aar`.
 */
object SherpaConfigFactory {
    const val SAMPLE_RATE = M4aPcmDecoder.TARGET_SAMPLE_RATE
    const val SILERO_VAD_WINDOW_SIZE = 512
    const val VAD_BUFFER_SIZE_SECONDS = 30.0f

    private const val SILERO_VAD_ASSET = "silero_vad.onnx"
    private const val VI_MODEL_DIR = "sherpa-vi"
    private const val ENCODER_ASSET = "$VI_MODEL_DIR/encoder.int8.onnx"
    private const val DECODER_ASSET = "$VI_MODEL_DIR/decoder.onnx"
    private const val JOINER_ASSET = "$VI_MODEL_DIR/joiner.int8.onnx"
    private const val TOKENS_ASSET = "$VI_MODEL_DIR/tokens.txt"

    fun createVadConfig(): VadModelConfig = VadModelConfig(
        sileroVadModelConfig = SileroVadModelConfig(
            model = SILERO_VAD_ASSET,
            threshold = 0.5f,
            minSilenceDuration = 0.5f,
            minSpeechDuration = 0.25f,
            windowSize = SILERO_VAD_WINDOW_SIZE,
            maxSpeechDuration = 15.0f
        ),
        sampleRate = SAMPLE_RATE,
        numThreads = 1,
        provider = "cpu",
        debug = false
    )

    fun createOfflineRecognizerConfig(
        numThreads: Int = defaultThreadCount()
    ): OfflineRecognizerConfig = OfflineRecognizerConfig(
        featConfig = FeatureConfig(
            sampleRate = SAMPLE_RATE,
            featureDim = 80
        ),
        modelConfig = OfflineModelConfig(
            transducer = OfflineTransducerModelConfig(
                encoder = ENCODER_ASSET,
                decoder = DECODER_ASSET,
                joiner = JOINER_ASSET
            ),
            tokens = TOKENS_ASSET,
            numThreads = numThreads,
            debug = false,
            provider = "cpu",
            modelType = "transducer"
        ),
        decodingMethod = "greedy_search",
        maxActivePaths = 4
    )

    private fun defaultThreadCount(): Int =
        Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
}
