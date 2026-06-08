package com.speedetec.app.audio

import android.media.MediaPlayer
import java.io.File

class AudioPlaybackController {

    private var mediaPlayer: MediaPlayer? = null
    private var currentPath: String? = null
    var onPlaybackEnded: (() -> Unit)? = null

    fun toggle(path: String): Boolean {
        if (currentPath == path && isPlaying()) {
            stop()
            return false
        }
        play(path)
        return true
    }

    fun play(path: String) {
        if (!File(path).exists()) return
        stop()
        mediaPlayer = MediaPlayer().apply {
            setDataSource(path)
            prepare()
            start()
            setOnCompletionListener {
                stop()
                onPlaybackEnded?.invoke()
            }
        }
        currentPath = path
    }

    fun stop() {
        mediaPlayer?.run {
            try {
                if (isPlaying) stop()
            } catch (_: IllegalStateException) {
            }
            try {
                release()
            } catch (_: Exception) {
            }
        }
        mediaPlayer = null
        currentPath = null
    }

    fun isPlaying(path: String): Boolean =
        currentPath == path && isPlaying()

    fun isPlaying(): Boolean = mediaPlayer?.isPlaying == true

    fun currentPath(): String? = currentPath
}
