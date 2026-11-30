package com.team7.meetmind.presentation.recording

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.team7.meetmind.presentation.theme.InkSurfaceElevated
import com.team7.meetmind.presentation.theme.SignalAmber
import com.team7.meetmind.presentation.theme.SignalCoral
import com.team7.meetmind.presentation.theme.SignalViolet
import com.team7.meetmind.presentation.theme.TextMuted
import com.team7.meetmind.presentation.theme.TextPrimary
import org.koin.compose.viewmodel.koinViewModel
import com.team7.meetmind.domain.model.RecordingResult

@Composable
fun RecordingScreen(
    onStop: (RecordingResult) -> Unit,
    onExit: () -> Unit,
    viewModel: RecordingViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.startRecording() else viewModel.onPermissionDenied()
    }
    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) viewModel.startRecording()
        else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
    LaunchedEffect(uiState.result) { uiState.result?.let(onStop) }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { if (uiState.isRecording) viewModel.onStop() else onExit() }) {
                    Icon(Icons.Filled.Close, contentDescription = "Đóng", tint = TextMuted)
                }
                Text(
                    if (uiState.isPaused) "Đã tạm dừng" else if (uiState.isRecording) "Đang ghi âm" else "Chưa ghi âm",
                    color = if (uiState.isRecording && !uiState.isPaused) SignalAmber else TextMuted,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.width(48.dp))
            }
            Spacer(Modifier.height(36.dp))
            Text(
                formatDuration(uiState.elapsedSeconds),
                style = MaterialTheme.typography.displaySmall,
                color = TextPrimary
            )
            Spacer(Modifier.height(28.dp))
            MicrophoneWaveform(uiState.amplitudes, Modifier.height(130.dp))
            Spacer(Modifier.height(24.dp))
            Text(
                uiState.errorMessage ?: if (uiState.isRecording) "Bản ghi đang được lưu trên thiết bị" else "Cấp quyền microphone để bắt đầu ghi âm",
                color = TextMuted,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge
            )
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                CircleActionButton(
                    icon = if (uiState.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    label = if (uiState.isPaused) "Tiếp tục" else "Tạm dừng",
                    isPrimary = false,
                    onClick = viewModel::onTogglePause
                )
                CircleActionButton(icon = Icons.Filled.Stop, label = "Dừng", isPrimary = true, onClick = viewModel::onStop)
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun MicrophoneWaveform(amplitudes: List<Float>, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxWidth()) {
        val count = 34
        val barWidth = size.width / (count * 1.7f)
        val gap = barWidth * 0.7f
        val total = count * (barWidth + gap)
        val startX = (size.width - total) / 2f
        val brush = Brush.horizontalGradient(listOf(SignalAmber, SignalCoral, SignalViolet))
        repeat(count) { index ->
            val level = amplitudes.getOrNull(index)?.coerceIn(0f, 1f) ?: 0f
            val barHeight = (size.height * (0.06f + level * 0.9f)).coerceAtLeast(4.dp.toPx())
            drawRoundRect(brush, topLeft = Offset(startX + index * (barWidth + gap), (size.height - barHeight) / 2), size = androidx.compose.ui.geometry.Size(barWidth, barHeight), cornerRadius = CornerRadius(barWidth / 2))
        }
    }
}

@Composable
private fun CircleActionButton(icon: ImageVector, label: String, isPrimary: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(if (isPrimary) SignalCoral else InkSurfaceElevated)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = if (isPrimary) Color.White else TextPrimary)
        }
        Spacer(Modifier.height(8.dp))
        Text(label, color = TextMuted, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun formatDuration(totalSeconds: Int): String {
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return "%02d:%02d".format(m, s)
}
