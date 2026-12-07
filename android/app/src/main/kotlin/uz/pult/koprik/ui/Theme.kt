package uz.pult.koprik.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF1B6E3C),
    secondary = Color(0xFF34506B),
    tertiary = Color(0xFF7A5900),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF7BDA9A),
    secondary = Color(0xFFA9C8E8),
    tertiary = Color(0xFFF2C14E),
)

@Composable
fun KoprikTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
