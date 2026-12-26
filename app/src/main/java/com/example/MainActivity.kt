package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.ApexObdApp
import com.example.ui.theme.ApexObdTheme
import com.example.ui.viewmodel.ObdViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: ObdViewModel = viewModel()
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()
            ApexObdTheme(themeMode = preferences.themeMode) {
                ApexObdApp(viewModel = viewModel)
            }
        }
    }
}
