package com.speedetec.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val SpeedetecColors = lightColorScheme(
    primary = Color(0xFF1565C0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E4FF),
    onPrimaryContainer = Color(0xFF0B2F5B)
)

@Composable
fun SpeedetecTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SpeedetecColors,
        content = content
    )
}
