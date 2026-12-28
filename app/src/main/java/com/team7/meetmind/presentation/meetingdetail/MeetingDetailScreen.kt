package com.team7.meetmind.presentation.meetingdetail

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.team7.meetmind.domain.model.ExportFormat
import com.team7.meetmind.presentation.common.EmptyView
import com.team7.meetmind.presentation.common.ErrorView
import com.team7.meetmind.presentation.common.LoadingView
import com.team7.meetmind.presentation.common.MeetMindTopBar
import com.team7.meetmind.presentation.common.ParticipantStack
import com.team7.meetmind.presentation.model.ActionItemUi
import com.team7.meetmind.presentation.model.CalendarEventUi
import com.team7.meetmind.presentation.model.FolderUi
import com.team7.meetmind.presentation.model.MeetingDetailUi
import com.team7.meetmind.presentation.model.TranscriptLineUi
import com.team7.meetmind.presentation.theme.MeetMindMotion
import com.team7.meetmind.presentation.theme.MeetMindSpacing
import com.team7.meetmind.presentation.theme.SignalAmber
import com.team7.meetmind.presentation.theme.SignalCoral
import com.team7.meetmind.presentation.theme.SignalViolet
import com.team7.meetmind.presentation.theme.StateSuccess
import com.team7.meetmind.presentation.theme.groupedItemShape
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import java.io.File

@Composable
fun MeetingDetailScreen(
    meetingId: String,
    onBack: () -> Unit,
    onOpenFlashcardDeck: (Long) -> Unit = {},
    viewModel: MeetingDetailViewModel = koinViewModel { parametersOf(meetingId) }
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var showEditInfoDialog by remember { mutableStateOf(false) }
    var showAddActionDialog by remember { mutableStateOf(false) }
    var deletingActionItem by remember { mutableStateOf<ActionItemUi?>(null) }
    val tabs = listOf("Tóm tắt", "Transcript", "Việc cần làm")
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val calendarPermissions = arrayOf(
        Manifest.permission.READ_CALENDAR,
        Manifest.permission.WRITE_CALENDAR
    )
    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val allGranted = calendarPermissions.all { permission -> grants[permission] == true }
        if (allGranted) {
            viewModel.onAddAllSuggestedEventsToCalendar()
        } else {
            viewModel.onCalendarPermissionDenied()
        }
    }
    val requestAddAllToCalendar: () -> Unit = {
        val alreadyGranted = calendarPermissions.all { permission ->
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        }
        if (alreadyGranted) {
            viewModel.onAddAllSuggestedEventsToCalendar()
        } else {
            calendarPermissionLauncher.launch(calendarPermissions)
        }
    }

    LaunchedEffect(uiState.transientMessage) {
        uiState.transientMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onTransientMessageShown()
        }
    }
    LaunchedEffect(uiState.exportedFileToShare) {
        uiState.exportedFileToShare?.let { exported ->
            runCatching {
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    File(exported.path)
                )
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = exported.mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, uiState.detail?.meeting?.title ?: exported.fileName)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(sendIntent, "Xuất biên bản ${exported.format.label}"))
            }.onFailure { error ->
                snackbarHostState.showSnackbar(error.message ?: "Không thể mở chia sẻ file ${exported.format.label}")
            }
            viewModel.onExportedFileShareHandled()
        }
    }
    LaunchedEffect(uiState.shareSummaryText) {
        uiState.shareSummaryText?.let { summaryText ->
            runCatching {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, uiState.detail?.meeting?.title ?: "Biên bản cuộc họp")
                    putExtra(Intent.EXTRA_TEXT, summaryText)
                }
                context.startActivity(Intent.createChooser(sendIntent, "Chia sẻ biên bản cuộc họp"))
            }.onFailure { error ->
                snackbarHostState.showSnackbar(error.message ?: "Không thể chia sẻ biên bản")
            }
            viewModel.onShareSummaryHandled()
        }
    }
    LaunchedEffect(uiState.isDeleted) {
        if (uiState.isDeleted) onBack()
    }
    LaunchedEffect(uiState.generatedFlashcardDeckId) {
        uiState.generatedFlashcardDeckId?.let { deckId ->
            onOpenFlashcardDeck(deckId)
            viewModel.onGeneratedFlashcardHandled()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            MeetMindTopBar(
                title = uiState.detail?.meeting?.title ?: "Chi tiết cuộc họp",
                subtitle = uiState.detail?.meeting?.dateLabel?.takeIf { it.isNotBlank() },
                onBack = onBack,
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(end = MeetMindSpacing.md)
                    ) {
                        Surface(
                            onClick = viewModel::onShareSummaryClick,
                            enabled = uiState.detail != null && !uiState.isAnalyzingAi,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.IosShare,
                                    contentDescription = "Xuất / Chia sẻ",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (uiState.detail != null) {
                            Surface(
                                onClick = { showDeleteDialog = true },
                                enabled = !uiState.isDeleting && !uiState.isAnalyzingAi,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (uiState.isDeleting) {
                                        CircularProgressIndicator(
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            strokeWidth = 2.dp,
                                            strokeCap = StrokeCap.Round,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = "Xóa cuộc họp",
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val detail = uiState.detail
            when {
                uiState.isLoading -> LoadingView()
                detail == null -> ErrorView(
                    message = uiState.errorMessage ?: "Không tải được cuộc họp",
                    onRetry = viewModel::load
                )
                else -> {
                    SegmentedTabs(tabs, selectedTab) { selectedTab = it }
                    when (selectedTab) {
                        0 -> SummaryTab(
                            detail = detail,
                            hasLocalAudio = uiState.hasLocalAudio,
                            isPlayingAudio = uiState.isPlayingAudio,
                            isAnalyzingAi = uiState.isAnalyzingAi,
                            analysisStageMessage = uiState.analysisStageMessage,
                            isGeneratingFlashcards = uiState.isGeneratingFlashcards,
                            exportingFormat = uiState.exportingFormat,
                            isSyncingCalendar = uiState.isSyncingCalendar,
                            onTogglePlayAudio = viewModel::onToggleAudioPlayback,
                            onAnalyzeAi = viewModel::onAnalyzeRecording,
                            onGenerateFlashcards = viewModel::onGenerateFlashcards,
                            onExportClick = viewModel::onExportMeeting,
                            onEditInfoClick = { showEditInfoDialog = true },
                            onFolderClick = { showFolderDialog = true },
                            onAddAllToCalendar = requestAddAllToCalendar
                        )
                        1 -> TranscriptTab(detail.transcript)
                        else -> ActionItemsTab(
                            items = detail.actionItems,
                            onToggle = viewModel::onToggleActionItem,
                            onAddClick = { showAddActionDialog = true },
                            onDeleteClick = { deletingActionItem = it }
                        )
                    }
                }
            }
        }
    }

    if (showFolderDialog && uiState.detail != null) {
        FolderPickerDialog(
            folders = uiState.folders,
            currentFolderId = uiState.detail?.meeting?.folderId,
            onDismiss = { showFolderDialog = false },
            onSelectFolder = { folderId ->
                showFolderDialog = false
                viewModel.onAssignFolder(folderId)
            }
        )
    }

    if (showEditInfoDialog) {
        val currentMeeting = uiState.detail?.meeting
        if (currentMeeting != null) {
            EditMeetingInfoDialog(
                initialTitle = currentMeeting.title,
                initialSummary = currentMeeting.summary,
                isSubmitting = uiState.isMutatingMeeting,
                onDismiss = { showEditInfoDialog = false },
                onConfirm = { title, summary ->
                    viewModel.onUpdateMeetingInfo(title, summary) {
                        showEditInfoDialog = false
                    }
                }
            )
        }
    }

    if (showAddActionDialog) {
        AddActionItemDialog(
            isSubmitting = uiState.isMutatingMeeting,
            onDismiss = { showAddActionDialog = false },
            onConfirm = { content, assignee, dueDate ->
                viewModel.onAddActionItem(content, assignee, dueDate) {
                    showAddActionDialog = false
                }
            }
        )
    }

    deletingActionItem?.let { item ->
        DeleteActionItemDialog(
            content = item.content,
            isSubmitting = uiState.isMutatingMeeting,
            onDismiss = { deletingActionItem = null },
            onConfirm = {
                deletingActionItem = null
                viewModel.onDeleteActionItem(item.id)
            }
        )
    }

    if (showDeleteDialog) {
        val meetingTitle = uiState.detail?.meeting?.title.orEmpty()
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Xóa cuộc họp?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Cuộc họp \"$meetingTitle\" cùng transcript, việc cần làm, lịch hẹn AI và file ghi âm cục bộ (nếu có) sẽ bị xóa vĩnh viễn.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = { showDeleteDialog = false; viewModel.onDeleteMeeting() },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Xóa") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Hủy") }
            }
        )
    }
}

@Composable
private fun FolderPickerDialog(
    folders: List<FolderUi>,
    currentFolderId: String?,
    onDismiss: () -> Unit,
    onSelectFolder: (String?) -> Unit
) {
    val totalCount = folders.size + 1
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Chọn thư mục", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(MeetMindSpacing.groupGap)
            ) {
                FolderPickerRow(
                    label = "Chưa phân loại",
                    subtitle = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    isSelected = currentFolderId == null,
                    shape = groupedItemShape(index = 0, count = totalCount),
                    onClick = { onSelectFolder(null) }
                )
                folders.forEachIndexed { index, folder ->
                    FolderPickerRow(
                        label = folder.name,
                        subtitle = "${folder.meetingCount} cuộc họp",
                        tint = folder.color,
                        isSelected = currentFolderId == folder.id,
                        shape = groupedItemShape(index = index + 1, count = totalCount),
                        onClick = { onSelectFolder(folder.id) }
                    )
                }
                if (folders.isEmpty()) {
                    Spacer(Modifier.height(MeetMindSpacing.xs))
                    Text(
                        text = "Chưa có thư mục nào. Tạo thư mục mới ở tab Thư mục để phân loại.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}

@Composable
private fun FolderPickerRow(
    label: String,
    subtitle: String?,
    tint: Color,
    isSelected: Boolean,
    shape: Shape,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = shape,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(tint.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Folder,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (isSelected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun SegmentedTabs(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MeetMindSpacing.screenHorizontal, vertical = MeetMindSpacing.xs)
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            tabs.forEachIndexed { index, label ->
                val isSelected = index == selected
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    animationSpec = MeetMindMotion.effectsColorSpring(),
                    label = "tabBg"
                )
                val fgColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = MeetMindMotion.effectsColorSpring(),
                    label = "tabFg"
                )
                Surface(
                    onClick = { onSelect(index) },
                    shape = CircleShape,
                    color = bgColor,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = fgColor,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryTab(
    detail: MeetingDetailUi,
    hasLocalAudio: Boolean,
    isPlayingAudio: Boolean,
    isAnalyzingAi: Boolean,
    analysisStageMessage: String?,
    isGeneratingFlashcards: Boolean,
    exportingFormat: ExportFormat?,
    isSyncingCalendar: Boolean,
    onTogglePlayAudio: () -> Unit,
    onAnalyzeAi: () -> Unit,
    onGenerateFlashcards: () -> Unit,
    onExportClick: (ExportFormat) -> Unit,
    onEditInfoClick: () -> Unit,
    onFolderClick: () -> Unit,
    onAddAllToCalendar: () -> Unit
) {
    val meeting = detail.meeting
    val isAnalyzed = meeting.summary.isNotBlank() || detail.transcript.isNotEmpty() || detail.actionItems.isNotEmpty()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = MeetMindSpacing.screenHorizontal,
                vertical = MeetMindSpacing.sm
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MeetMindSpacing.xs)
        ) {
            ParticipantStack(meeting.participants)
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = meeting.durationLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            Surface(
                onClick = onFolderClick,
                shape = CircleShape,
                color = meeting.folderColor.copy(alpha = 0.14f)
            ) {
                Row(
                    modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = meeting.folder,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowDown,
                        contentDescription = "Đổi thư mục",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        if (hasLocalAudio) {
            Spacer(Modifier.height(MeetMindSpacing.md))
            MeetingAudioAiSection(
                durationLabel = meeting.durationLabel,
                isAnalyzed = isAnalyzed,
                isPlayingAudio = isPlayingAudio,
                isAnalyzingAi = isAnalyzingAi,
                analysisStageMessage = analysisStageMessage,
                onTogglePlayAudio = onTogglePlayAudio,
                onAnalyzeAi = onAnalyzeAi
            )
        }

        Spacer(Modifier.height(MeetMindSpacing.md))

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(MeetMindSpacing.heroPadding)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Tóm tắt bởi AI",
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    Surface(
                        onClick = onEditInfoClick,
                        enabled = !isAnalyzingAi,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Chỉnh sửa tiêu đề và tóm tắt",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(MeetMindSpacing.sm))
                Text(
                    text = meeting.summary.ifBlank { "Chưa có tóm tắt cho cuộc họp này." },
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }

        if (detail.suggestedEvents.isNotEmpty()) {
            Spacer(Modifier.height(MeetMindSpacing.xl))
            SuggestedEventsSection(
                events = detail.suggestedEvents,
                isSyncing = isSyncingCalendar,
                onAddAllClick = onAddAllToCalendar
            )
        }

        if (isAnalyzed) {
            Spacer(Modifier.height(MeetMindSpacing.xl))
            Text(
                text = "Ôn tập kiến thức",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(MeetMindSpacing.sm))
            FilledTonalButton(
                onClick = onGenerateFlashcards,
                enabled = !isGeneratingFlashcards && !isAnalyzingAi,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                if (isGeneratingFlashcards) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        strokeWidth = 2.dp,
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(MeetMindSpacing.xs))
                    Text("Đang tạo thẻ ghi nhớ AI...", style = MaterialTheme.typography.labelLarge)
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Style,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(MeetMindSpacing.xs))
                    Text("Tạo Flashcard ôn tập bằng AI", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        Spacer(Modifier.height(MeetMindSpacing.xl))

        Text(
            text = "Xuất biên bản",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge
        )
        Spacer(Modifier.height(MeetMindSpacing.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ExportChip(
                format = ExportFormat.PDF,
                isExporting = exportingFormat == ExportFormat.PDF,
                enabled = exportingFormat == null && !isAnalyzingAi,
                onClick = { onExportClick(ExportFormat.PDF) }
            )
            ExportChip(
                format = ExportFormat.DOCX,
                isExporting = exportingFormat == ExportFormat.DOCX,
                enabled = exportingFormat == null && !isAnalyzingAi,
                onClick = { onExportClick(ExportFormat.DOCX) }
            )
            ExportChip(
                format = ExportFormat.TXT,
                isExporting = exportingFormat == ExportFormat.TXT,
                enabled = exportingFormat == null && !isAnalyzingAi,
                onClick = { onExportClick(ExportFormat.TXT) }
            )
        }
        Spacer(Modifier.height(MeetMindSpacing.xl))
    }
}

@Composable
private fun SuggestedEventsSection(
    events: List<CalendarEventUi>,
    isSyncing: Boolean,
    onAddAllClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "Lịch hẹn AI đề xuất",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge
        )
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.tertiaryContainer
        ) {
            Text(
                text = "${events.size}",
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
            )
        }
    }
    Spacer(Modifier.height(MeetMindSpacing.sm))
    Column(verticalArrangement = Arrangement.spacedBy(MeetMindSpacing.groupGap)) {
        events.forEachIndexed { index, event ->
            Surface(
                shape = groupedItemShape(index = index, count = events.size),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(MeetMindSpacing.cardPadding)) {
                    Text(
                        text = event.dateLabel,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelMedium
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = event.title,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = event.timeLabel,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (event.description.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = event.description,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(MeetMindSpacing.sm))
    Button(
        onClick = onAddAllClick,
        enabled = !isSyncing,
        shape = CircleShape,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        if (isSyncing) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp,
                strokeCap = StrokeCap.Round,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(MeetMindSpacing.xs))
            Text("Đang thêm vào lịch...", style = MaterialTheme.typography.labelLarge)
        } else {
            Icon(
                imageVector = Icons.Outlined.CalendarMonth,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(MeetMindSpacing.xs))
            Text("Thêm tất cả vào lịch (${events.size})", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun ExportChip(
    format: ExportFormat,
    isExporting: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isExporting) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 2.dp,
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier.size(16.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = format.label,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
private fun TranscriptTab(lines: List<TranscriptLineUi>) {
    if (lines.isEmpty()) {
        EmptyView("Chưa có transcript cho cuộc họp này.")
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(
            horizontal = MeetMindSpacing.screenHorizontal,
            vertical = MeetMindSpacing.sm
        ),
        verticalArrangement = Arrangement.spacedBy(MeetMindSpacing.md)
    ) {
        items(lines, key = { it.id }) { line -> TranscriptBubble(line) }
    }
}

@Composable
private fun TranscriptBubble(line: TranscriptLineUi) {
    val accent = speakerColor(line.speaker)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(accent.copy(alpha = 0.18f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = line.speaker.firstOrNull()?.uppercase() ?: "?",
                    color = accent,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
            Spacer(Modifier.width(MeetMindSpacing.xs))
            Text(
                text = line.speaker,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(Modifier.width(MeetMindSpacing.xs))
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = line.timeLabel,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Surface(
            shape = RoundedCornerShape(
                topStart = 6.dp,
                topEnd = 20.dp,
                bottomEnd = 20.dp,
                bottomStart = 20.dp
            ),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 36.dp)
        ) {
            Text(
                text = line.text,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(14.dp)
            )
        }
    }
}

private fun speakerColor(name: String): Color {
    val palette = listOf(SignalAmber, SignalCoral, SignalViolet, StateSuccess)
    return palette[Math.floorMod(name.hashCode(), palette.size)]
}

@Composable
private fun ActionItemsTab(
    items: List<ActionItemUi>,
    onToggle: (String) -> Unit,
    onAddClick: () -> Unit,
    onDeleteClick: (ActionItemUi) -> Unit
) {
    if (items.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = MeetMindSpacing.screenHorizontal),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Cuộc họp này chưa có việc cần làm.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(MeetMindSpacing.md))
            FilledTonalButton(
                onClick = onAddClick,
                shape = CircleShape
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Thêm việc cần làm", style = MaterialTheme.typography.labelLarge)
            }
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(
            horizontal = MeetMindSpacing.screenHorizontal,
            vertical = MeetMindSpacing.sm
        ),
        verticalArrangement = Arrangement.spacedBy(MeetMindSpacing.groupGap)
    ) {
        item(key = "action_items_header") {
            val pendingCount = items.count { !it.done }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = MeetMindSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (pendingCount > 0) {
                        "$pendingCount việc chưa hoàn thành"
                    } else {
                        "Đã hoàn thành tất cả (${items.size})"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalButton(
                    onClick = onAddClick,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Thêm việc", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
            ActionItemRow(
                item = item,
                shape = groupedItemShape(index = index, count = items.size),
                onClick = { onToggle(item.id) },
                onDeleteClick = { onDeleteClick(item) }
            )
        }
    }
}

@Composable
private fun ActionItemRow(
    item: ActionItemUi,
    shape: Shape,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val checkCorner by animateDpAsState(
        targetValue = if (item.done) 8.dp else 12.dp,
        animationSpec = MeetMindMotion.spatialDpSpring(),
        label = "checkCorner"
    )
    val checkBg by animateColorAsState(
        targetValue = if (item.done) StateSuccess else Color.Transparent,
        animationSpec = MeetMindMotion.effectsColorSpring(),
        label = "checkBg"
    )
    val checkBorder by animateColorAsState(
        targetValue = if (item.done) StateSuccess else MaterialTheme.colorScheme.outline,
        animationSpec = MeetMindMotion.effectsColorSpring(),
        label = "checkBorder"
    )

    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(MeetMindSpacing.cardPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(checkBg, RoundedCornerShape(checkCorner))
                    .border(1.5.dp, checkBorder, RoundedCornerShape(checkCorner)),
                contentAlignment = Alignment.Center
            ) {
                if (item.done) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Spacer(Modifier.width(MeetMindSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.content,
                    color = if (item.done) {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (item.done) TextDecoration.LineThrough else null
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${item.assignee} · hạn ${item.dueLabel}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "Xóa việc cần làm",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
