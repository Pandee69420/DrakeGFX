package com.example.drakegfx

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.drakegfx.ui.theme.DrakeGFXTheme

class MainActivity : ComponentActivity() {
    private val model by viewModels<LibraryModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            DrakeGFXTheme { LibraryScreen(model) }
        }
    }

    override fun onResume() {
        super.onResume()
        model.connection.refresh()
    }
}
