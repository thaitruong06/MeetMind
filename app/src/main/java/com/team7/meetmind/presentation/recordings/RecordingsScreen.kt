package com.team7.meetmind.presentation.recordings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.team7.meetmind.domain.model.SavedRecording
import com.team7.meetmind.presentation.common.MeetMindBottomBar
import com.team7.meetmind.presentation.common.MeetMindTopBar
import com.team7.meetmind.presentation.navigation.Routes
import com.team7.meetmind.presentation.theme.InkSurface
import com.team7.meetmind.presentation.theme.TextMuted
import com.team7.meetmind.presentation.theme.TextPrimary
import org.koin.compose.viewmodel.koinViewModel
import java.text.DateFormat
import java.util.Date

@Composable
fun RecordingsScreen(
    onNavigate: (String) -> Unit,
    onRecordClick: () -> Unit,
    viewModel: RecordingsViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf<SavedRecording?>(null) }
    var deleting by remember { mutableStateOf<SavedRecording?>(null) }
    var editTitle by remember { mutableStateOf("") }
    LaunchedEffect(state.errorMessage) { state.errorMessage?.let { snackbar.showSnackbar(it); viewModel.onErrorShown() } }

    Scaffold(
        topBar = { MeetMindTopBar(title = "File ghi âm") },
        bottomBar = { MeetMindBottomBar(Routes.RECORDINGS, onNavigate, onRecordClick) },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(12.dp))
            when {
                state.isLoading -> Text("Đang tải bản ghi...", color = TextMuted)
                state.recordings.isEmpty() -> Text("Chưa có file ghi âm trên thiết bị này.", color = TextMuted, style = MaterialTheme.typography.bodyLarge)
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.recordings, key = { it.meetingId }) { recording ->
                        Surface(color = InkSurface, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text(recording.title, color = TextPrimary, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${formatDuration(recording.durationSeconds)} · ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(recording.startedAtMillis))}", color = TextMuted, style = MaterialTheme.typography.bodySmall)
                                    Text("${formatSize(recording.fileSizeBytes)} · ${recording.audioFileName}", color = TextMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { viewModel.togglePlayback(recording.meetingId) }) {
                                    Icon(if (state.playingMeetingId == recording.meetingId) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = "Nghe bản ghi", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = { editTitle = recording.title; editing = recording }) { Icon(Icons.Filled.Edit, contentDescription = "Đổi tên", tint = TextMuted) }
                                IconButton(onClick = { deleting = recording }) { Icon(Icons.Filled.Delete, contentDescription = "Xóa", tint = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { recording ->
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Đổi tên bản ghi") },
            text = { OutlinedTextField(value = editTitle, onValueChange = { editTitle = it }, singleLine = true, label = { Text("Tên") }) },
            confirmButton = { TextButton(onClick = { viewModel.rename(recording, editTitle); editing = null }) { Text("Lưu") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Hủy") } }
        )
    }
    deleting?.let { recording ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Xóa bản ghi?") },
            text = { Text("File audio và metadata bản ghi sẽ bị xóa. Transcript đã đồng bộ sẽ được giữ lại.") },
            confirmButton = { TextButton(onClick = { viewModel.delete(recording); deleting = null }) { Text("Xóa") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Hủy") } }
        )
    }
}

private fun formatDuration(seconds: Int): String = "%02d:%02d".format(seconds / 60, seconds % 60)
private fun formatSize(bytes: Long): String = if (bytes < 1024 * 1024) "${bytes / 1024} KB" else "%.1f MB".format(bytes / (1024f * 1024f))
