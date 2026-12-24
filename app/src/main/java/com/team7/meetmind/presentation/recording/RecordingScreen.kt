package com.team7.meetmind.presentation.recording

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.team7.meetmind.domain.model.RecordingResult
import com.team7.meetmind.presentation.theme.MeetMindMotion
import com.team7.meetmind.presentation.theme.MeetMindSpacing
import org.koin.compose.viewmodel.koinViewModel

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
    LaunchedEffect(uiState.result) {
        uiState.result?.let { result ->
            viewModel.onResultHandled()
            onStop(result)
        }
    }

    val isLive = uiState.isRecording && !uiState.isPaused
    val pulseTransition = rememberInfiniteTransition(label = "recPulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(animation = tween(750), repeatMode = RepeatMode.Reverse),
        label = "recDotAlpha"
    )

    val statusBg by animateColorAsState(
        targetValue = when {
            isLive -> MaterialTheme.colorScheme.tertiaryContainer
            uiState.isPaused -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = MeetMindMotion.effectsColorSpring(),
        label = "statusBg"
    )
    val statusFg by animateColorAsState(
        targetValue = when {
            isLive -> MaterialTheme.colorScheme.onTertiaryContainer
            uiState.isPaused -> MaterialTheme.colorScheme.onSecondaryContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = MeetMindMotion.effectsColorSpring(),
        label = "statusFg"
    )
    val statusText = when {
        uiState.isPaused -> "Đã tạm dừng"
        uiState.isRecording -> "Đang ghi âm"
        else -> "Chưa ghi âm"
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = MeetMindSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(MeetMindSpacing.md))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = { if (uiState.isRecording) viewModel.onStop() else onExit() },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Đóng",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Surface(shape = CircleShape, color = statusBg) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .alpha(if (isLive) pulseAlpha else 1f)
                                .clip(CircleShape)
                                .background(
                                    if (isLive) MaterialTheme.colorScheme.tertiary
                                    else statusFg.copy(alpha = 0.6f)
                                )
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = statusText,
                            color = statusFg,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                Spacer(Modifier.width(42.dp))
            }

            Spacer(Modifier.weight(0.6f))

            Text(
                text = formatDuration(uiState.elapsedSeconds),
                style = MaterialTheme.typography.displayMedium.copy(
                    fontSize = 56.sp,
                    lineHeight = 64.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(Modifier.height(MeetMindSpacing.xl))

            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp)) {
                    MicrophoneWaveform(uiState.amplitudes, Modifier.height(132.dp))
                }
            }

            Spacer(Modifier.height(MeetMindSpacing.lg))

            Text(
                text = uiState.errorMessage
                    ?: if (uiState.isRecording) "Bản ghi đang được lưu trên thiết bị"
                    else "Cấp quyền microphone để bắt đầu ghi âm",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium
            )

            Spacer(Modifier.weight(1f))

            Row(
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val pauseCorner by animateDpAsState(
                    targetValue = if (uiState.isPaused) 20.dp else 34.dp,
                    animationSpec = MeetMindMotion.spatialDpSpring(),
                    label = "pauseCorner"
                )
                val pauseBg by animateColorAsState(
                    targetValue = if (uiState.isPaused) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    animationSpec = MeetMindMotion.effectsColorSpring(),
                    label = "pauseBg"
                )
                val pauseFg by animateColorAsState(
                    targetValue = if (uiState.isPaused) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    },
                    animationSpec = MeetMindMotion.effectsColorSpring(),
                    label = "pauseFg"
                )

                ExpressiveControlButton(
                    icon = if (uiState.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    label = if (uiState.isPaused) "Tiếp tục" else "Tạm dừng",
                    size = 68.dp,
                    cornerRadius = pauseCorner,
                    containerColor = pauseBg,
                    contentColor = pauseFg,
                    onClick = viewModel::onTogglePause
                )

                ExpressiveControlButton(
                    icon = Icons.Filled.Stop,
                    label = "Dừng",
                    size = 76.dp,
                    cornerRadius = 24.dp,
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary,
                    onClick = viewModel::onStop
                )
            }

            Spacer(Modifier.height(MeetMindSpacing.xxl))
        }
    }
}

@Composable
private fun MicrophoneWaveform(amplitudes: List<Float>, modifier: Modifier = Modifier) {
    val startColor = MaterialTheme.colorScheme.primary
    val endColor = MaterialTheme.colorScheme.tertiary

    Canvas(modifier = modifier.fillMaxWidth()) {
        val count = 34
        val barWidth = size.width / (count * 1.7f)
        val gap = barWidth * 0.7f
        val total = count * (barWidth + gap) - gap
        val startX = (size.width - total) / 2f
        val brush = Brush.horizontalGradient(listOf(startColor, endColor))
        repeat(count) { index ->
            val level = amplitudes.getOrNull(index)?.coerceIn(0f, 1f) ?: 0f
            val barHeight = (size.height * (0.06f + level * 0.9f)).coerceAtLeast(barWidth)
            drawRoundRect(
                brush = brush,
                topLeft = Offset(startX + index * (barWidth + gap), (size.height - barHeight) / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
private fun ExpressiveControlButton(
    icon: ImageVector,
    label: String,
    size: Dp,
    cornerRadius: Dp,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = MeetMindMotion.spatialFloatSpring(),
        label = "recBtnScale"
    )

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            shape = RoundedCornerShape(cornerRadius),
            color = containerColor,
            contentColor = contentColor,
            shadowElevation = 2.dp,
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, modifier = Modifier.size(30.dp))
            }
        }
        Spacer(Modifier.height(MeetMindSpacing.xs))
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

private fun formatDuration(totalSeconds: Int): String {
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return "%02d:%02d".format(m, s)
}
