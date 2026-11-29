package org.miryolove.radio.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val light = lightColorScheme(
    primary = Color(0xFF3E5F83),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD2E4FF),
    onPrimaryContainer = Color(0xFF153453),
    surface = Color(0xFFFAF9FC),
    onSurface = Color(0xFF1B1C20),
    surfaceContainer = Color(0xFFEDEDF3),
    surfaceContainerLow = Color(0xFFF3F3F8),
)
private val dark = darkColorScheme(
    primary = Color(0xFFA7C9F1),
    onPrimary = Color(0xFF083252),
    primaryContainer = Color(0xFF29496A),
    onPrimaryContainer = Color(0xFFD2E4FF),
    surface = Color(0xFF141519),
    onSurface = Color(0xFFE4E2E8),
    surfaceContainer = Color(0xFF202126),
    surfaceContainerLow = Color(0xFF1B1C21),
)

@Composable
fun MiryoTheme(content: @Composable () -> Unit) {
    val isDark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= 31 && isDark -> dynamicDarkColorScheme(context)
        Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(context)
        isDark -> dark
        else -> light
    }
    MaterialTheme(colorScheme = colors, content = content)
}
