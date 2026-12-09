package app.tus

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The brand bar is dark in both themes, so the status bar always gets light icons.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(scrim = Color.TRANSPARENT))
        setContent {
            TusTheme {
                DiaryApp()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        ViewModelProvider(this)[DiaryViewModel::class.java].refreshDay()
    }
}
