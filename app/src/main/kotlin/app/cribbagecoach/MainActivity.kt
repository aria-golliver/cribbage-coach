package app.cribbagecoach

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import app.cribbagecoach.ui.CribbageApp
import app.cribbagecoach.ui.theme.CribbageTheme
import app.cribbagecoach.ui.theme.palette

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val model = viewModel<AppViewModel>(factory = AppViewModel.Factory)
            val look = model.settings.look
            LaunchedEffect(look) { useSystemBars(isLight = look.palette.isLight) }
            CribbageTheme(look) { CribbageApp(model) }
        }
    }

    /** The table is as light or dark as its look, whatever the system theme, so the icons follow it. */
    private fun useSystemBars(isLight: Boolean) {
        val none = Color.TRANSPARENT
        val style = if (isLight) SystemBarStyle.light(none, none) else SystemBarStyle.dark(none)
        enableEdgeToEdge(style, style)
    }
}
