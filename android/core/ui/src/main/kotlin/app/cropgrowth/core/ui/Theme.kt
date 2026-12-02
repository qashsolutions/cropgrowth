package app.cropgrowth.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object Palette {
    val Bg = Color(0xFFF4F6F1); val Ink = Color(0xFF14201A); val Mut = Color(0xFF3F4A41)
    val Green = Color(0xFF1F6B3A); val Warn = Color(0xFF9A3B00); val Line = Color(0xFFD9DED6); val Soft = Color(0xFFE7F0E6)
}

/** Same colours as the admin website, so the two feel like one product. */
@Composable
fun CropTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Palette.Green, onPrimary = Color.White, primaryContainer = Palette.Soft, onPrimaryContainer = Palette.Green,
            secondaryContainer = Palette.Soft, onSecondaryContainer = Palette.Green,
            background = Palette.Bg, onBackground = Palette.Ink, surface = Color.White, onSurface = Palette.Ink,
            surfaceVariant = Palette.Soft, onSurfaceVariant = Palette.Mut, outline = Color(0xFF8E998B), outlineVariant = Palette.Line,
            error = Palette.Warn, onError = Color.White,
        ),
        typography = Typography(),
        content = content,
    )
}
