package app.ganymedetv.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import androidx.compose.material3.MaterialTheme as M3Theme
import androidx.compose.material3.darkColorScheme as m3Dark

val Accent = Color(0xFFA970FF)
val Background = Color(0xFF0E0E10)
val Surface = Color(0xFF1F1F23)
val TextMuted = Color(0xFFADADB8)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    M3Theme(colorScheme = m3Dark(primary = Accent, background = Background, surface = Surface)) {
        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = Accent,
                background = Background,
                surface = Surface,
                onSurface = Color(0xFFEFEFF1),
                onBackground = Color(0xFFEFEFF1),
            ),
            content = content,
        )
    }
}
