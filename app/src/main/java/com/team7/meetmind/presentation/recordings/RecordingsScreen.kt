package com.team7.meetmind.presentation.recordings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.team7.meetmind.domain.model.SavedRecording
import com.team7.meetmind.presentation.common.EmptyView
import com.team7.meetmind.presentation.common.LoadingView
import com.team7.meetmind.presentation.common.MeetMindBottomBar
import com.team7.meetmind.presentation.common.MeetMindTopBar
import com.team7.meetmind.presentation.navigation.Routes
import com.team7.meetmind.presentation.theme.MeetMindMotion
import com.team7.meetmind.presentation.theme.MeetMindSpacing
import org.koin.compose.viewmodel.koinViewModel
import java.text.DateFormat
import java.util.Date

@Composable
fun RecordingsScreen(
    onNavigate: (String) -> Unit,
    onRecordClick: () -> Unit,
    onMeetingClick: (String) -> Unit = {},
    viewModel: RecordingsViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf<SavedRecording?>(null) }
    var deleting by remember { mutableStateOf<SavedRecording?>(null) }
    var editTitle by remember { mutableStateOf("") }
    LaunchedEffect(state.errorMessage) { state.errorMessage?.let { snackbar.showSnackbar(it); viewModel.onErrorShown() } }
    LaunchedEffect(state.analyzedMeetingId) {
        state.analyzedMeetingId?.let { id ->
            onMeetingClick(id)
            viewModel.onAnalyzedNavigationHandled()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { MeetMindTopBar(title = "File ghi âm") },
        bottomBar = { MeetMindBottomBar(Routes.RECORDINGS, onNavigate, onRecordClick) },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when {
                state.isLoading -> LoadingView()
                state.recordings.isEmpty() -> EmptyView("Chưa có file ghi âm nào.")
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = MeetMindSpacing.screenHorizontal,
                        end = MeetMindSpacing.screenHorizontal,
                        top = MeetMindSpacing.sm,
                        bottom = MeetMindSpacing.bottomBarClearance
                    ),
                    verticalArrangement = Arrangement.spacedBy(MeetMindSpacing.itemGap)
                ) {
                    items(state.recordings, key = { it.meetingId }) { recording ->
                        val isPlaying = state.playingMeetingId == recording.meetingId
                        val isAnalyzing = state.analyzingMeetingId == recording.meetingId
                        RecordingCard(
                            recording = recording,
                            isPlaying = isPlaying,
                            isAnalyzing = isAnalyzing,
                            isAnyAnalyzing = state.analyzingMeetingId != null,
                            stageMessage = state.analysisStageMessage,
                            onTogglePlay = { viewModel.togglePlayback(recording.meetingId) },
                            onAnalyze = { viewModel.analyze(recording) },
                            onOpenDetail = { onMeetingClick(recording.meetingId) },
                            onEdit = { editTitle = recording.title; editing = recording },
                            onDelete = { deleting = recording }
                        )
                    }
                }
            }
        }
    }

    editing?.let { recording ->
        AlertDialog(
            onDismissRequest = { editing = null },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Đổi tên bản ghi", style = MaterialTheme.typography.titleLarge) },
            text = {
                OutlinedTextField(
                    value = editTitle,
                    onValueChange = { editTitle = it },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    label = { Text("Tên") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.rename(recording, editTitle); editing = null },
                    shape = CircleShape
                ) { Text("Lưu") }
            },
            dismissButton = {
                TextButton(onClick = { editing = null }) { Text("Hủy") }
            }
        )
    }

    deleting?.let { recording ->
        if (recording.isAnalyzed) {
            AlertDialog(
                onDismissRequest = { deleting = null },
                shape = RoundedCornerShape(28.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = { Text("Xóa bản ghi?", style = MaterialTheme.typography.titleLarge) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (recording.hasLocalAudio) {
                                "Bản ghi này đã có biên bản AI. Bạn muốn chỉ xóa file âm thanh (giữ lại biên bản ở Trang chủ) hay xóa toàn bộ cuộc họp?"
                            } else {
                                "Bản ghi này đã có biên bản AI (audio nằm ở thiết bị khác). Bạn muốn chỉ gỡ khỏi danh sách file ghi âm (giữ biên bản ở Trang chủ) hay xóa toàn bộ cuộc họp?"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(
                            onClick = { viewModel.deleteAudioOnly(recording); deleting = null },
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (recording.hasLocalAudio) "Chỉ xóa file âm thanh" else "Chỉ gỡ khỏi danh sách"
                            )
                        }
                        Button(
                            onClick = { viewModel.deleteEntireMeeting(recording); deleting = null },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Xóa toàn bộ cuộc họp")
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { deleting = null }) { Text("Hủy") }
                }
            )
        } else {
            AlertDialog(
                onDismissRequest = { deleting = null },
                shape = RoundedCornerShape(28.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = { Text("Xóa bản ghi?", style = MaterialTheme.typography.titleLarge) },
                text = {
                    Text(
                        "Bản ghi \"${recording.title}\" chưa có biên bản AI và sẽ bị xóa hoàn toàn khỏi thiết bị và Firestore.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.deleteEntireMeeting(recording); deleting = null },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    ) { Text("Xóa") }
                },
                dismissButton = {
                    TextButton(onClick = { deleting = null }) { Text("Hủy") }
                }
            )
        }
    }
}

@Composable
private fun RecordingCard(
    recording: SavedRecording,
    isPlaying: Boolean,
    isAnalyzing: Boolean,
    isAnyAnalyzing: Boolean,
    stageMessage: String?,
    onTogglePlay: () -> Unit,
    onAnalyze: () -> Unit,
    onOpenDetail: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val cardColor by animateColorAsState(
        targetValue = if (isPlaying) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = MeetMindMotion.effectsColorSpring(),
        label = "recordingCardBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isPlaying) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        },
        animationSpec = MeetMindMotion.effectsColorSpring(),
        label = "recordingCardBorder"
    )
    val playBtnCorner by animateDpAsState(
        targetValue = if (isPlaying) 14.dp else 24.dp,
        animationSpec = MeetMindMotion.spatialDpSpring(),
        label = "playBtnCorner"
    )
    val playBtnColor by animateColorAsState(
        targetValue = if (isPlaying) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        },
        animationSpec = MeetMindMotion.effectsColorSpring(),
        label = "playBtnBg"
    )
    val playIconColor by animateColorAsState(
        targetValue = if (isPlaying) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSecondaryContainer
        },
        animationSpec = MeetMindMotion.effectsColorSpring(),
        label = "playBtnFg"
    )

    Surface(
        color = cardColor,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (recording.hasLocalAudio) {
                    Surface(
                        onClick = onTogglePlay,
                        shape = RoundedCornerShape(playBtnCorner),
                        color = playBtnColor,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = "Nghe bản ghi",
                                tint = playIconColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Devices,
                                contentDescription = "Audio ở thiết bị khác",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.width(MeetMindSpacing.sm))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = recording.title,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${formatDuration(recording.durationSeconds)} · ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(recording.startedAtMillis))}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (recording.hasLocalAudio) {
                        Text(
                            text = "${formatSize(recording.fileSizeBytes)} · ${recording.audioFileName}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = "Audio lưu ở thiết bị khác",
                            color = MaterialTheme.colorScheme.tertiary,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = onEdit, enabled = !isAnalyzing, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Đổi tên",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onDelete, enabled = !isAnalyzing, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "Xóa",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(Modifier.height(MeetMindSpacing.sm))

            if (isAnalyzing) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stageMessage ?: "Đang xử lý...",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            } else if (recording.hasLocalAudio) {
                if (recording.isAnalyzed) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(MeetMindSpacing.xs),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = onOpenDetail,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Xem biên bản", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = onAnalyze,
                            enabled = !isAnyAnalyzing,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Phân tích lại", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }
                    }
                } else {
                    FilledTonalButton(
                        onClick = onAnalyze,
                        enabled = !isAnyAnalyzing,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(MeetMindSpacing.xs))
                        Text("Phân tích AI", style = MaterialTheme.typography.labelLarge)
                    }
                }
            } else {
                if (recording.isAnalyzed) {
                    FilledTonalButton(
                        onClick = onOpenDetail,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Description,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(MeetMindSpacing.xs))
                        Text("Mở biên bản cuộc họp", style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    Text(
                        text = "Chỉ nghe và phân tích AI được trên thiết bị đã thu âm",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun formatDuration(seconds: Int): String = "%02d:%02d".format(seconds / 60, seconds % 60)
private fun formatSize(bytes: Long): String = if (bytes < 1024 * 1024) "${bytes / 1024} KB" else "%.1f MB".format(bytes / (1024f * 1024f))
