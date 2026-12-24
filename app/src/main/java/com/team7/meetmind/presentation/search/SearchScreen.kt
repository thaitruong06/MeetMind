package com.team7.meetmind.presentation.search

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.team7.meetmind.presentation.auth.components.MeetMindTextField
import com.team7.meetmind.presentation.common.EmptyView
import com.team7.meetmind.presentation.common.ErrorView
import com.team7.meetmind.presentation.common.LoadingView
import com.team7.meetmind.presentation.common.MeetingCard
import com.team7.meetmind.presentation.theme.MeetMindSpacing
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onMeetingClick: (String) -> Unit,
    viewModel: SearchViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf(uiState.query) }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = MeetMindSpacing.screenHorizontal)
        ) {
            Spacer(Modifier.height(MeetMindSpacing.sm))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    onClick = onBack,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Quay lại",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(Modifier.width(MeetMindSpacing.xs))
                MeetMindTextField(
                    value = query,
                    onValueChange = { value ->
                        query = value
                        viewModel.onQueryChange(value)
                    },
                    label = "Tìm cuộc họp, người tham gia, thẻ tag...",
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    showClearButton = true,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(MeetMindSpacing.sm))
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "filter_pending") {
                    FilterChip(
                        selected = uiState.onlyPendingActions,
                        onClick = viewModel::onPendingFilterToggle,
                        leadingIcon = if (uiState.onlyPendingActions) {
                            {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        label = { Text("Còn việc cần làm") }
                    )
                }
                items(uiState.folders, key = { it.id }) { folder ->
                    val selected = uiState.selectedFolderId == folder.id
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.onFolderFilterToggle(folder.id) },
                        leadingIcon = {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(folder.color)
                                )
                            }
                        },
                        label = { Text(folder.name) }
                    )
                }
            }
            Spacer(Modifier.height(MeetMindSpacing.sm))
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    uiState.isLoading && uiState.results.isEmpty() -> LoadingView()
                    uiState.errorMessage != null ->
                        ErrorView(message = uiState.errorMessage.orEmpty(), onRetry = viewModel::retry)
                    uiState.results.isEmpty() -> EmptyView("Không tìm thấy kết quả phù hợp.")
                    else -> LazyColumn(
                        contentPadding = PaddingValues(bottom = MeetMindSpacing.xl),
                        verticalArrangement = Arrangement.spacedBy(MeetMindSpacing.itemGap)
                    ) {
                        items(uiState.results, key = { it.id }) { meeting ->
                            MeetingCard(meeting) { onMeetingClick(meeting.id) }
                        }
                    }
                }
            }
        }
    }
}
