package com.speedetec.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.speedetec.app.SpeedetecApplication
import com.speedetec.app.audio.AudioPlaybackController
import com.speedetec.app.audio.VadState
import com.speedetec.app.data.AppDatabase
import com.speedetec.app.data.SpeechRecordEntity
import com.speedetec.app.service.ListeningService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SpeedetecApplication
    private val playback = AudioPlaybackController()

    val records: StateFlow<List<SpeechRecordEntity>> =
        AppDatabase.get(application).speechRecordDao()
            .observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isListening: StateFlow<Boolean> = ListeningService.isListening
    val vadState: StateFlow<VadState> = ListeningService.vadState
    val error: StateFlow<String?> = ListeningService.error
    val asrReady: StateFlow<Boolean> = app.asrReady

    private val _playingRecordId = MutableStateFlow<Long?>(null)
    val playingRecordId: StateFlow<Long?> = _playingRecordId.asStateFlow()

    init {
        playback.onPlaybackEnded = { _playingRecordId.value = null }
    }

    fun togglePlayback(record: SpeechRecordEntity) {
        if (!File(record.audioPath).exists()) return
        val started = playback.toggle(record.audioPath)
        _playingRecordId.value = if (started) record.id else null
    }

    fun deleteRecord(record: SpeechRecordEntity) {
        if (_playingRecordId.value == record.id) {
            playback.stop()
            _playingRecordId.value = null
        }
        viewModelScope.launch {
            app.recordRepository.deleteRecord(record)
        }
    }

    override fun onCleared() {
        playback.stop()
        super.onCleared()
    }
}
