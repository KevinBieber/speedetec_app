package com.speedetec.app.speech

import android.content.Context
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.FileOutputStream

/**
 * 离线中文语音识别（Vosk）。
 * 首次运行需将模型解压到 filesDir/vosk-model-small-cn
 */
class OnDeviceAsr(private val context: Context) : AutoCloseable {

    private var model: Model? = null
    private var recognizer: Recognizer? = null

    fun isReady(): Boolean = model != null

    fun prepare(): Boolean {
        if (model != null) return true

        val modelDir = File(context.filesDir, MODEL_DIR_NAME)
        if (!modelDir.exists()) {
            if (!extractBundledModel(modelDir)) {
                return false
            }
        }

        return try {
            model = Model(modelDir.absolutePath)
            recognizer = Recognizer(model, SAMPLE_RATE.toFloat())
            true
        } catch (_: Exception) {
            false
        }
    }

    fun transcribe(pcm16: ShortArray): String {
        val rec = recognizer ?: return ""
        rec.reset()

        val bytes = pcm16ToBytes(pcm16)
        rec.acceptWaveForm(bytes, bytes.size)
        val finalJson = rec.finalResult
        return parseVoskText(finalJson)
    }

    private fun parseVoskText(json: String): String {
        return try {
            JSONObject(json).optString("text", "").trim()
        } catch (_: Exception) {
            ""
        }
    }

    private fun pcm16ToBytes(pcm: ShortArray): ByteArray {
        val bytes = ByteArray(pcm.size * 2)
        for (i in pcm.indices) {
            bytes[i * 2] = (pcm[i].toInt() and 0xFF).toByte()
            bytes[i * 2 + 1] = (pcm[i].toInt() shr 8 and 0xFF).toByte()
        }
        return bytes
    }

    private fun extractBundledModel(targetDir: File): Boolean {
        return try {
            val assetManager = context.assets
            val entries = assetManager.list(MODEL_ASSET_DIR) ?: return false
            if (entries.isEmpty()) return false

            targetDir.mkdirs()
            for (name in entries) {
                copyAssetTree("$MODEL_ASSET_DIR/$name", File(targetDir, name))
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun copyAssetTree(assetPath: String, target: File) {
        val children = context.assets.list(assetPath)
        if (children.isNullOrEmpty()) {
            target.parentFile?.mkdirs()
            context.assets.open(assetPath).use { input ->
                FileOutputStream(target).use { output ->
                    input.copyTo(output)
                }
            }
        } else {
            target.mkdirs()
            for (child in children) {
                copyAssetTree("$assetPath/$child", File(target, child))
            }
        }
    }

    override fun close() {
        recognizer?.close()
        model?.close()
        recognizer = null
        model = null
    }

    companion object {
        const val SAMPLE_RATE = 16000
        private const val MODEL_ASSET_DIR = "vosk-model-small-cn"
        private const val MODEL_DIR_NAME = "vosk-model-small-cn"
    }
}
