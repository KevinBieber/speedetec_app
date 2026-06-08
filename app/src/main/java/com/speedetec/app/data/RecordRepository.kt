package com.speedetec.app.data

import android.content.Context
import com.speedetec.app.audio.MelSpectrogram
import com.speedetec.app.classification.SceneClassifier
import com.speedetec.app.speech.OnDeviceAsr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RecordRepository(
    private val context: Context,
    private val dao: SpeechRecordDao,
    private val asr: OnDeviceAsr
) {

    suspend fun processRecording(pcm: ShortArray) = withContext(Dispatchers.IO) {
        val audioPath = saveWav(pcm)
        val text = if (asr.isReady()) {
            asr.transcribe(pcm)
        } else {
            "（语音识别模型未就绪，请按 README 放置 Vosk 模型）"
        }
        val scene = SceneClassifier.classify(text)
        val durationMs = pcm.size * 1000L / MelSpectrogram.SAMPLE_RATE

        dao.insert(
            SpeechRecordEntity(
                text = text.ifBlank { "（未识别到文字）" },
                scene = scene.label,
                audioPath = audioPath,
                durationMs = durationMs
            )
        )
    }

    suspend fun deleteRecord(record: SpeechRecordEntity) = withContext(Dispatchers.IO) {
        File(record.audioPath).delete()
        dao.deleteById(record.id)
    }

    private fun saveWav(pcm: ShortArray): String {
        val dir = File(context.filesDir, "recordings").apply { mkdirs() }
        val name = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val file = File(dir, "rec_$name.wav")

        val byteRate = MelSpectrogram.SAMPLE_RATE * 2
        val dataSize = pcm.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1)
            putShort(1)
            putInt(MelSpectrogram.SAMPLE_RATE)
            putInt(byteRate)
            putShort(2)
            putShort(16)
            put("data".toByteArray())
            putInt(dataSize)
        }

        FileOutputStream(file).use { out ->
            out.write(header.array())
            val buffer = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
            for (sample in pcm) {
                buffer.putShort(sample)
            }
            out.write(buffer.array())
        }

        return file.absolutePath
    }
}
