package com.speedetec.app.audio

enum class VadState {
    IDLE,
    SPEECH_DETECTED,
    RECORDING,
    PROCESSING
}

/**
 * 基于连续语音检测窗口的录音状态机：
 * - 连续检测到说话 → 开始录音（首段用 1s 检测窗口）
 * - 录音过程中只追加每步新增的 hop 样本，避免重叠导致回声
 * - 静音超过阈值 → 停止录音并回调
 */
class VadRecorder(
    private val onStateChanged: (VadState) -> Unit,
    private val onRecordingFinished: (ShortArray) -> Unit
) {
    private var state = VadState.IDLE
    private var speechStreak = 0
    private var silenceStreak = 0
    private val recordingBuffer = mutableListOf<ShortArray>()

    /**
     * @param vadWindow 供 VAD 使用的 1s 滑动窗口
     * @param newSamples 自上次检测以来新采集的样本（约 0.5s），录音时只追加这部分
     */
    fun onVadResult(isSpeech: Boolean, vadWindow: ShortArray, newSamples: ShortArray) {
        when (state) {
            VadState.IDLE, VadState.SPEECH_DETECTED -> {
                if (isSpeech) {
                    speechStreak++
                    silenceStreak = 0
                    if (speechStreak >= SPEECH_START_WINDOWS) {
                        startRecording(vadWindow)
                    } else {
                        setState(VadState.SPEECH_DETECTED)
                    }
                } else {
                    speechStreak = 0
                    setState(VadState.IDLE)
                }
            }

            VadState.RECORDING -> {
                append(newSamples)
                if (isSpeech) {
                    silenceStreak = 0
                } else {
                    silenceStreak++
                    if (silenceStreak >= SILENCE_STOP_WINDOWS) {
                        finishRecording()
                    }
                }
            }

            VadState.PROCESSING -> Unit
        }
    }

    private fun startRecording(firstWindow: ShortArray) {
        recordingBuffer.clear()
        recordingBuffer.add(firstWindow.copyOf())
        speechStreak = SPEECH_START_WINDOWS
        silenceStreak = 0
        setState(VadState.RECORDING)
    }

    private fun append(samples: ShortArray) {
        if (samples.isNotEmpty()) {
            recordingBuffer.add(samples.copyOf())
        }
    }

    private fun finishRecording() {
        if (recordingBuffer.isEmpty()) {
            reset()
            return
        }

        setState(VadState.PROCESSING)
        val total = recordingBuffer.sumOf { it.size }
        val merged = ShortArray(total)
        var offset = 0
        for (chunk in recordingBuffer) {
            chunk.copyInto(merged, offset)
            offset += chunk.size
        }

        if (merged.size >= MIN_RECORDING_SAMPLES) {
            onRecordingFinished(merged)
        }

        reset()
    }

    private fun reset() {
        recordingBuffer.clear()
        speechStreak = 0
        silenceStreak = 0
        setState(VadState.IDLE)
    }

    private fun setState(newState: VadState) {
        if (state != newState) {
            state = newState
            onStateChanged(newState)
        }
    }

    fun currentState(): VadState = state

    /** 应用关闭或服务停止时放弃未完成的录音，避免回调崩溃 */
    fun abortRecording() {
        recordingBuffer.clear()
        speechStreak = 0
        silenceStreak = 0
        if (state != VadState.IDLE) {
            state = VadState.IDLE
            onStateChanged(VadState.IDLE)
        }
    }

    companion object {
        /** 约 2 个检测窗口（每窗 ~1s，步进 ~0.5s）确认开始说话 */
        const val SPEECH_START_WINDOWS = 2
        /** 约 3 秒静音后停止 */
        const val SILENCE_STOP_WINDOWS = 6
        const val MIN_RECORDING_SAMPLES = MelSpectrogram.SAMPLE_RATE / 2
    }
}
