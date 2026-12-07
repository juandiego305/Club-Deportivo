package com.juandiego.tactica

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.juandiego.tactica.ui.navigation.JanuaNavHost
import com.juandiego.tactica.ui.theme.TacticaTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TacticaTheme {
                JanuaNavHost()
            }
        }
    }
}
