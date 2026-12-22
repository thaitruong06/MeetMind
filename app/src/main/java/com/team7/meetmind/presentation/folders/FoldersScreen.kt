package com.team7.meetmind.presentation.folders

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.team7.meetmind.presentation.common.EmptyView
import com.team7.meetmind.presentation.common.ErrorView
import com.team7.meetmind.presentation.common.LoadingView
import com.team7.meetmind.presentation.common.MeetMindBottomBar
import com.team7.meetmind.presentation.common.MeetMindTopBar
import com.team7.meetmind.presentation.common.MeetingCard
import com.team7.meetmind.presentation.model.FolderUi
import com.team7.meetmind.presentation.model.MeetingUi
import com.team7.meetmind.presentation.model.parseColor
import com.team7.meetmind.presentation.navigation.Routes
import com.team7.meetmind.presentation.theme.MeetMindMotion
import com.team7.meetmind.presentation.theme.MeetMindSpacing
import org.koin.compose.viewmodel.koinViewModel

private val FOLDER_COLOR_PRESETS = listOf(
    "#5B5FEF",
    "#E06D53",
    "#2E9E6B",
    "#E0912F",
    "#8B5CF6",
    "#2D8CFF"
)

@Composable
fun FoldersScreen(
    onNavigate: (String) -> Unit,
    onRecordClick: () -> Unit,
    onMeetingClick: (String) -> Unit,
    viewModel: FoldersViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showCreateDialog by remember { mutableStateOf(false) }
    var deletingFolder by remember { mutableStateOf<FolderUi?>(null) }
    var deletingMeeting by remember { mutableStateOf<MeetingUi?>(null) }

    val selectedFolder = uiState.selectedFolder

    BackHandler(enabled = selectedFolder != null) {
        viewModel.clearSelectedFolder()
    }

    LaunchedEffect(uiState.transientMessage) {
        uiState.transientMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onTransientMessageShown()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (selectedFolder == null) {
                MeetMindTopBar(
                    title = "Thư mục",
                    actions = {
                        Surface(
                            onClick = { showCreateDialog = true },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .padding(end = MeetMindSpacing.md)
                                .size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Tạo thư mục",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                )
            } else {
                MeetMindTopBar(
                    title = selectedFolder.name,
                    subtitle = "${uiState.filteredMeetings.size} cuộc họp",
                    onBack = viewModel::clearSelectedFolder,
                    actions = {
                        Surface(
                            onClick = { deletingFolder = selectedFolder },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .padding(end = MeetMindSpacing.md)
                                .size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = "Xóa thư mục",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                )
            }
        },
        bottomBar = {
            MeetMindBottomBar(
                currentRoute = Routes.FOLDERS,
                onNavigate = onNavigate,
                onRecordClick = onRecordClick
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (selectedFolder != null) {
                if (uiState.filteredMeetings.isEmpty()) {
                    EmptyView("Chưa có cuộc họp nào trong thư mục này.")
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = MeetMindSpacing.screenHorizontal,
                            end = MeetMindSpacing.screenHorizontal,
                            top = MeetMindSpacing.sm,
                            bottom = MeetMindSpacing.bottomBarClearance
                        ),
                        verticalArrangement = Arrangement.spacedBy(MeetMindSpacing.itemGap)
                    ) {
                        items(uiState.filteredMeetings, key = { it.id }) { meeting ->
                            MeetingCard(
                                meeting = meeting,
                                onDeleteClick = { deletingMeeting = meeting },
                                onClick = { onMeetingClick(meeting.id) }
                            )
                        }
                    }
                }
            } else {
                when {
                    uiState.isLoading -> LoadingView()
                    uiState.errorMessage != null && uiState.folders.isEmpty() ->
                        ErrorView(message = uiState.errorMessage.orEmpty(), onRetry = viewModel::refresh)
                    uiState.folders.isEmpty() ->
                        EmptyView("Chưa có thư mục nào. Bấm nút + để tạo thư mục mới.")
                    else -> LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = MeetMindSpacing.screenHorizontal,
                            end = MeetMindSpacing.screenHorizontal,
                            top = MeetMindSpacing.sm,
                            bottom = MeetMindSpacing.bottomBarClearance
                        ),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(uiState.folders, key = { it.id }) { folder ->
                            FolderCard(
                                folder = folder,
                                onClick = { viewModel.selectFolder(folder.id) },
                                onDeleteClick = { deletingFolder = folder }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateFolderDialog(
            isSubmitting = uiState.isSubmitting,
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, colorHex ->
                viewModel.createFolder(name, colorHex)
                showCreateDialog = false
            }
        )
    }

    deletingFolder?.let { folder ->
        AlertDialog(
            onDismissRequest = { deletingFolder = null },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Xóa thư mục?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Thư mục \"${folder.name}\" sẽ bị xóa. Các cuộc họp bên trong vẫn được giữ lại và chuyển về \"Chưa phân loại\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.deleteFolder(folder.id); deletingFolder = null },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Xóa") }
            },
            dismissButton = {
                TextButton(onClick = { deletingFolder = null }) { Text("Hủy") }
            }
        )
    }

    deletingMeeting?.let { meeting ->
        AlertDialog(
            onDismissRequest = { deletingMeeting = null },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Xóa cuộc họp?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Cuộc họp \"${meeting.title}\" cùng transcript, việc cần làm, lịch hẹn AI và file ghi âm cục bộ (nếu có) sẽ bị xóa vĩnh viễn.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.deleteMeeting(meeting.id); deletingMeeting = null },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Xóa") }
            },
            dismissButton = {
                TextButton(onClick = { deletingMeeting = null }) { Text("Hủy") }
            }
        )
    }
}

@Composable
private fun CreateFolderDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (name: String, colorHex: String) -> Unit
) {
    var folderName by remember { mutableStateOf("") }
    var selectedColorHex by remember { mutableStateOf(FOLDER_COLOR_PRESETS.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Tạo thư mục mới", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MeetMindSpacing.md)) {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    label = { Text("Tên thư mục") },
                    modifier = Modifier.fillMaxWidth()
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Màu sắc",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FOLDER_COLOR_PRESETS.forEach { hex ->
                            val selected = selectedColorHex == hex
                            val swatchColor = remember(hex) { parseColor(hex) }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .then(
                                        if (selected) {
                                            Modifier.border(
                                                width = 2.5.dp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                shape = CircleShape
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable { selectedColorHex = hex },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(folderName, selectedColorHex) },
                enabled = folderName.isNotBlank() && !isSubmitting,
                shape = CircleShape
            ) { Text("Tạo") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
private fun FolderCard(
    folder: FolderUi,
    onDeleteClick: () -> Unit,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = MeetMindMotion.spatialFloatSpring(),
        label = "folderCardScale"
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier
            .aspectRatio(1.08f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Column(modifier = Modifier.padding(MeetMindSpacing.cardPadding)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = folder.color.copy(alpha = 0.16f),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Folder,
                            contentDescription = null,
                            tint = folder.color,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = "${folder.meetingCount}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Xóa thư mục",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = folder.name,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(MeetMindSpacing.xxs))
            Text(
                text = "${folder.meetingCount} cuộc họp",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
