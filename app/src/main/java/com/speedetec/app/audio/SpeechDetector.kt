package com.speedetec.app.audio

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.nio.FloatBuffer
import java.util.Collections
import kotlin.math.exp

/**
 * 使用自训练 ONNX 模型做 speech / noise 二分类。
 * 模型文件需放在 assets/voice_model.onnx
 */
class SpeechDetector(context: Context) : AutoCloseable {

    private val env = OrtEnvironment.getEnvironment()
    private val session: OrtSession
    private val melSpectrogram = MelSpectrogram()
    private val inputName: String

    init {
        val modelBytes = context.assets.open(MODEL_ASSET).use { it.readBytes() }
        session = env.createSession(modelBytes, OrtSession.SessionOptions())
        inputName = session.inputNames.first()
    }

    data class Result(
        val isSpeech: Boolean,
        val speechProbability: Float,
        val noiseProbability: Float
    )

    fun detect(normalizedPcm: FloatArray): Result {
        val mel = melSpectrogram.compute(normalizedPcm)
        val flatInput = melSpectrogram.toModelInput(mel)

        val shape = longArrayOf(1, 1, 64, MelSpectrogram.MODEL_TIME_FRAMES.toLong())
        val tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(flatInput), shape)

        tensor.use {
            val output = session.run(Collections.singletonMap(inputName, it))
            output.use { result ->
                @Suppress("UNCHECKED_CAST")
                val logits = (result[0].value as Array<FloatArray>)[0]
                val probs = softmax(logits)
                val speechProb = probs[1]
                val noiseProb = probs[0]
                return Result(
                    isSpeech = speechProb >= SPEECH_THRESHOLD,
                    speechProbability = speechProb,
                    noiseProbability = noiseProb
                )
            }
        }
    }

    private fun softmax(logits: FloatArray): FloatArray {
        val max = logits.max()
        val exps = logits.map { exp((it - max).toDouble()).toFloat() }
        val sum = exps.sum()
        return exps.map { it / sum }.toFloatArray()
    }

    override fun close() {
        session.close()
    }

    companion object {
        const val MODEL_ASSET = "voice_model.onnx"
        const val SPEECH_THRESHOLD = 0.55f
    }
}
