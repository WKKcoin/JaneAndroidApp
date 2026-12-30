package com.example.jane.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val JaneColors = darkColorScheme(
    primary = Color(0xFFD4A359),
    onPrimary = Color(0xFF1A150F),
    secondary = Color(0xFF7FA69B),
    background = Color(0xFF15120F),
    surface = Color(0xFF1F1A15),
    onBackground = Color(0xFFF3ECE1),
    onSurface = Color(0xFFF3ECE1),
    surfaceVariant = Color(0xFF2B241D),
    onSurfaceVariant = Color(0xFFCBBBA5)
)

@Composable
fun JaneTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JaneColors,
        content = content
    )
}
