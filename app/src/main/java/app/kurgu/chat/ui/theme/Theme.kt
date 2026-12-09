package app.kurgu.chat.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val KurguColors = darkColorScheme()

@Composable
fun KurguTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KurguColors,
        typography = Typography,
        content = content
    )
}
