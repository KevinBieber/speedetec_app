package com.speedetec.app

import android.app.Application
import com.speedetec.app.data.AppDatabase
import com.speedetec.app.data.RecordRepository
import com.speedetec.app.speech.OnDeviceAsr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SpeedetecApplication : Application() {

    internal val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var recordRepository: RecordRepository
        private set

    val asrReady = kotlinx.coroutines.flow.MutableStateFlow(false)

    override fun onCreate() {
        super.onCreate()
        val dao = AppDatabase.get(this).speechRecordDao()
        val asr = OnDeviceAsr(this)
        recordRepository = RecordRepository(this, dao, asr)

        appScope.launch {
            asrReady.value = asr.prepare()
        }
    }
}
