package com.localstudy.assistant.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.localstudy.assistant.ui.navigation.AppRoot
import com.localstudy.assistant.ui.screen.setup.ModelSetupViewModel
import com.localstudy.assistant.ui.theme.MinutaAITheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val setupViewModel: ModelSetupViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MinutaAITheme {
                AppRoot(setupViewModel = setupViewModel)
            }
        }
    }
}
