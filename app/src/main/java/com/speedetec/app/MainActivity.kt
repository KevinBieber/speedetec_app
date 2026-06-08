package com.speedetec.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.speedetec.app.service.ListeningService
import com.speedetec.app.ui.MainScreen
import com.speedetec.app.ui.MainViewModel
import com.speedetec.app.ui.SpeedetecTheme

class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.all { it }) {
            startListeningService()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            SpeedetecTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainScreen(
                        viewModel = MainViewModel(application),
                        onToggleListening = { listening ->
                            if (listening) ensurePermissionsAndStart() else stopListeningService()
                        }
                    )
                }
            }
        }

        ensurePermissionsAndStart()
    }

    private fun ensurePermissionsAndStart() {
        val needed = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (needed.isEmpty()) {
            startListeningService()
        } else {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    private fun startListeningService() {
        ContextCompat.startForegroundService(
            this,
            Intent(this, ListeningService::class.java)
        )
    }

    private fun stopListeningService() {
        startService(
            Intent(this, ListeningService::class.java).apply {
                action = ListeningService.ACTION_STOP
            }
        )
    }
}
