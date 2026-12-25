package com.team7.meetmind

import android.content.Intent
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
import com.team7.meetmind.domain.repository.MeetingReminderScheduler
import com.team7.meetmind.presentation.navigation.MeetMindRoot
import com.team7.meetmind.presentation.theme.MeetMindTheme
import com.team7.meetmind.presentation.theme.ThemeMode
import com.team7.meetmind.presentation.theme.ThemePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get

class MainActivity : ComponentActivity() {
    private val openRecordingSignal = MutableStateFlow(0L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            consumeReminderIntent(intent)
        }
        addOnNewIntentListener { newIntent ->
            consumeReminderIntent(newIntent)
        }
        val preferences: ThemePreferences = get()
        val themeMode = MutableStateFlow(ThemeMode.SYSTEM)
        lifecycleScope.launch { preferences.mode.collect { themeMode.value = it } }
        setContent {
            val mode by themeMode.collectAsState()
            val recordSignal by openRecordingSignal.collectAsState()
            MeetMindTheme(mode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MeetMindRoot(
                        openRecordingSignal = recordSignal,
                        onOpenRecordingConsumed = { openRecordingSignal.value = 0L }
                    )
                }
            }
        }
    }

    private fun consumeReminderIntent(incoming: Intent?) {
        if (incoming?.getBooleanExtra(MeetingReminderScheduler.EXTRA_OPEN_RECORDING, false) == true) {
            incoming.removeExtra(MeetingReminderScheduler.EXTRA_OPEN_RECORDING)
            openRecordingSignal.value = System.currentTimeMillis()
        }
    }
}
