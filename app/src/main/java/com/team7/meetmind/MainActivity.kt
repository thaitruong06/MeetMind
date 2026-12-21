package com.team7.meetmind

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.team7.meetmind.presentation.navigation.MeetMindRoot
import com.team7.meetmind.presentation.theme.MeetMindTheme
import com.team7.meetmind.presentation.theme.ThemeMode
import com.team7.meetmind.presentation.theme.ThemePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val preferences: ThemePreferences = get()
        val themeMode = MutableStateFlow(ThemeMode.SYSTEM)
        lifecycleScope.launch { preferences.mode.collect { themeMode.value = it } }
        setContent {
            val mode by themeMode.collectAsState()
            MeetMindTheme(mode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MeetMindRoot()
                }
            }
        }
    }
}
