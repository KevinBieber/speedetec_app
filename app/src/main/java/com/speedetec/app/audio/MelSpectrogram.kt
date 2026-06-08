package com.speedetec.app.audio

import kotlin.math.*

/**
 * 与训练脚本 librosa 默认参数对齐的梅尔频谱计算。
 * 输出形状: [nMels, timeFrames]，后续会 pad/crop 到模型需要的宽度。
 */
class MelSpectrogram(
    private val sampleRate: Int = 16000,
    private val nFft: Int = 2048,
    private val hopLength: Int = 512,
    private val nMels: Int = 64,
    private val fMin: Float = 0f,
    private val fMax: Float = sampleRate / 2f
) {
    private val window = FloatArray(nFft) { i ->
        (0.54 - 0.46 * cos(2.0 * PI * i / (nFft - 1))).toFloat()
    }
    private val melFilters = buildMelFilterBank()

    fun compute(normalizedPcm: FloatArray): Array<FloatArray> {
        val frames = stftFrames(normalizedPcm)
        val powerSpec = frames.map { frame -> fftPower(frame) }

        val melFrames = Array(powerSpec.size) { t ->
            FloatArray(nMels) { m ->
                var sum = 0f
                val filter = melFilters[m]
                for (k in filter.indices) {
                    sum += filter[k] * powerSpec[t][k]
                }
                sum
            }
        }

        return powerToDb(melFrames)
    }

    /** 将梅尔频谱调整为 [nMels, targetWidth]，与 ONNX 导出时的固定宽度一致。 */
    fun toModelInput(mel: Array<FloatArray>, targetWidth: Int = MODEL_TIME_FRAMES): FloatArray {
        val result = FloatArray(nMels * targetWidth) { -80f }
        val time = mel.size
        val copyWidth = min(time, targetWidth)
        for (t in 0 until copyWidth) {
            for (m in 0 until nMels) {
                result[m * targetWidth + t] = mel[t][m]
            }
        }
        return result
    }

    private fun stftFrames(pcm: FloatArray): List<FloatArray> {
        if (pcm.size < nFft) {
            val padded = pcm + FloatArray(nFft - pcm.size)
            return listOf(applyWindow(padded))
        }

        val frames = mutableListOf<FloatArray>()
        var start = 0
        while (start + nFft <= pcm.size) {
            frames.add(applyWindow(pcm.copyOfRange(start, start + nFft)))
            start += hopLength
        }
        return frames
    }

    private fun applyWindow(frame: FloatArray): FloatArray {
        return FloatArray(nFft) { i -> frame[i] * window[i] }
    }

    private fun fftPower(frame: FloatArray): FloatArray {
        val real = frame.copyOf()
        val imag = FloatArray(nFft)
        fftInPlace(real, imag)

        // 与 librosa 一致：保留 DC ~ Nyquist，共 nFft/2+1 个频点
        return FloatArray(nFft / 2 + 1) { k ->
            real[k] * real[k] + imag[k] * imag[k]
        }
    }

    private fun powerToDb(melFrames: Array<FloatArray>): Array<FloatArray> {
        var maxVal = 1e-10f
        for (frame in melFrames) {
            for (v in frame) {
                if (v > maxVal) maxVal = v
            }
        }
        val ref = maxVal
        return Array(melFrames.size) { t ->
            FloatArray(nMels) { m ->
                val v = max(melFrames[t][m], 1e-10f)
                (10f * log10(v / ref)).coerceAtLeast(-80f)
            }
        }
    }

    private fun buildMelFilterBank(): Array<FloatArray> {
        val nFreqs = nFft / 2 + 1
        val fftFreqs = FloatArray(nFreqs) { k -> k * sampleRate.toFloat() / nFft }
        val melMin = hzToMel(fMin)
        val melMax = hzToMel(fMax)
        val melPoints = FloatArray(nMels + 2) { i ->
            melMin + i * (melMax - melMin) / (nMels + 1)
        }
        val hzPoints = melPoints.map { melToHz(it) }

        return Array(nMels) { m ->
            val left = hzPoints[m]
            val center = hzPoints[m + 1]
            val right = hzPoints[m + 2]
            FloatArray(nFreqs) { k ->
                val freq = fftFreqs[k]
                when {
                    freq < left || freq > right -> 0f
                    freq <= center -> (freq - left) / (center - left)
                    else -> (right - freq) / (right - center)
                }
            }
        }
    }

    private fun hzToMel(hz: Float): Float =
        2595f * log10(1f + hz / 700f)

    private fun melToHz(mel: Float): Float =
        700f * (10f.pow(mel / 2595f) - 1f)

    private fun fftInPlace(real: FloatArray, imag: FloatArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val ang = (-2.0 * PI / len).toFloat()
            val wLenReal = cos(ang)
            val wLenImag = sin(ang)
            var i = 0
            while (i < n) {
                var wReal = 1f
                var wImag = 0f
                for (k in 0 until len / 2) {
                    val uReal = real[i + k]
                    val uImag = imag[i + k]
                    val vReal = real[i + k + len / 2] * wReal - imag[i + k + len / 2] * wImag
                    val vImag = real[i + k + len / 2] * wImag + imag[i + k + len / 2] * wReal
                    real[i + k] = uReal + vReal
                    imag[i + k] = uImag + vImag
                    real[i + k + len / 2] = uReal - vReal
                    imag[i + k + len / 2] = uImag - vImag
                    val nextWReal = wReal * wLenReal - wImag * wLenImag
                    wImag = wReal * wLenImag + wImag * wLenReal
                    wReal = nextWReal
                }
                i += len
            }
            len = len shl 1
        }
    }

    companion object {
        const val MODEL_TIME_FRAMES = 32
        const val SAMPLE_RATE = 16000
        const val WINDOW_SAMPLES = SAMPLE_RATE

        fun normalizePcm(pcm: ShortArray): FloatArray {
            var maxAbs = 1f
            for (s in pcm) {
                val v = abs(s.toInt())
                if (v > maxAbs) maxAbs = v.toFloat()
            }
            return FloatArray(pcm.size) { i -> pcm[i] / maxAbs }
        }
    }
}
