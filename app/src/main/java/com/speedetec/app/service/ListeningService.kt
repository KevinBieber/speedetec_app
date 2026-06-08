package com.speedetec.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.speedetec.app.MainActivity
import com.speedetec.app.R
import com.speedetec.app.SpeedetecApplication
import com.speedetec.app.audio.MelSpectrogram
import com.speedetec.app.audio.SpeechDetector
import com.speedetec.app.audio.VadRecorder
import com.speedetec.app.audio.VadState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ListeningService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var listenJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var speechDetector: SpeechDetector? = null
    private var vadRecorder: VadRecorder? = null
    private var isStopping = false
    private var isAudioReleased = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopListening()
                stopSelf()
            }
            else -> startListening()
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        stopListening()
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        stopListening()
        scope.cancel()
        super.onDestroy()
    }

    private fun startListening() {
        if (listenJob?.isActive == true) return

        isStopping = false
        isAudioReleased = false
        _error.value = null
        startForeground(NOTIFICATION_ID, buildNotification("正在初始化…"))

        listenJob = scope.launch {
            try {
                speechDetector = SpeechDetector(applicationContext)
                val app = application as SpeedetecApplication
                val repository = app.recordRepository

                vadRecorder = VadRecorder(
                    onStateChanged = { state ->
                        if (isStopping) return@VadRecorder
                        _vadState.value = state
                        val label = when (state) {
                            VadState.IDLE -> "等待说话"
                            VadState.SPEECH_DETECTED -> "检测到语音"
                            VadState.RECORDING -> "录音中"
                            VadState.PROCESSING -> "转写中"
                        }
                        updateNotification(label)
                    },
                    onRecordingFinished = { pcm ->
                        app.appScope.launch {
                            repository.processRecording(pcm)
                        }
                    }
                )

                val minBuffer = AudioRecord.getMinBufferSize(
                    MelSpectrogram.SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                val windowSamples = MelSpectrogram.WINDOW_SAMPLES
                val hopSamples = windowSamples / 2

                val record = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    MelSpectrogram.SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBuffer, windowSamples * 2)
                )
                audioRecord = record

                val ringBuffer = ShortArray(windowSamples)
                var writeIndex = 0
                var totalWritten = 0
                var samplesSinceLastVad = hopSamples

                record.startRecording()
                _isListening.value = true
                updateNotification("等待说话")

                val readBuffer = ShortArray(hopSamples)
                while (listenJob?.isActive == true && !isStopping) {
                    val read = try {
                        record.read(readBuffer, 0, readBuffer.size)
                    } catch (_: IllegalStateException) {
                        break
                    }
                    if (read <= 0) continue

                    for (i in 0 until read) {
                        ringBuffer[writeIndex] = readBuffer[i]
                        writeIndex = (writeIndex + 1) % windowSamples
                        totalWritten++
                    }
                    samplesSinceLastVad += read

                    if (totalWritten >= windowSamples && samplesSinceLastVad >= hopSamples) {
                        samplesSinceLastVad = 0
                        val window = ShortArray(windowSamples)
                        for (i in 0 until windowSamples) {
                            window[i] = ringBuffer[(writeIndex + i) % windowSamples]
                        }

                        val hopStart = (writeIndex - hopSamples + windowSamples) % windowSamples
                        val hop = ShortArray(hopSamples)
                        for (i in 0 until hopSamples) {
                            hop[i] = ringBuffer[(hopStart + i) % windowSamples]
                        }

                        val normalized = MelSpectrogram.normalizePcm(window)
                        val result = speechDetector?.detect(normalized)
                        if (result != null) {
                            vadRecorder?.onVadResult(result.isSpeech, window, hop)
                        }
                    }
                }
            } catch (e: Exception) {
                if (!isStopping) {
                    _error.value = e.message ?: "监听启动失败"
                }
                _isListening.value = false
            } finally {
                releaseResources()
            }
        }
    }

    private fun stopListening() {
        isStopping = true
        listenJob?.cancel()
        listenJob = null
        vadRecorder?.abortRecording()
        vadRecorder = null
        releaseResources()
        _isListening.value = false
        _vadState.value = VadState.IDLE
    }

    private fun releaseResources() {
        synchronized(this) {
            if (isAudioReleased) return
            isAudioReleased = true

            audioRecord?.let { record ->
                try {
                    if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        record.stop()
                    }
                } catch (_: IllegalStateException) {
                }
                try {
                    record.release()
                } catch (_: Exception) {
                }
            }
            audioRecord = null

            speechDetector?.let { detector ->
                try {
                    detector.close()
                } catch (_: Exception) {
                }
            }
            speechDetector = null
        }
    }

    private fun buildNotification(status: String): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.listening_notification_title))
            .setContentText(status)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(status: String) {
        if (isStopping) return
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(status))
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_name),
            NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        const val ACTION_STOP = "com.speedetec.app.action.STOP_LISTENING"
        private const val CHANNEL_ID = "listening"
        private const val NOTIFICATION_ID = 1001

        private val _isListening = MutableStateFlow(false)
        val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

        private val _vadState = MutableStateFlow(VadState.IDLE)
        val vadState: StateFlow<VadState> = _vadState.asStateFlow()

        private val _error = MutableStateFlow<String?>(null)
        val error: StateFlow<String?> = _error.asStateFlow()
    }
}
