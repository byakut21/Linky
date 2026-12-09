package app.kurgu.chat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import app.kurgu.chat.ui.KurguApp
import app.kurgu.chat.ui.theme.KurguTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as KurguApplication
        setContent {
            KurguTheme {
                KurguApp(app.appContainer)
            }
        }
    }
}
