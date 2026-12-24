package com.team7.meetmind.presentation.meetingdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.team7.meetmind.presentation.theme.MeetMindSpacing
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val dueDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

@Composable
fun EditMeetingInfoDialog(
    initialTitle: String,
    initialSummary: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (title: String, summary: String) -> Unit
) {
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var summary by remember(initialSummary) { mutableStateOf(initialSummary) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Chỉnh sửa biên bản", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(MeetMindSpacing.sm)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    label = { Text("Tiêu đề cuộc họp") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = summary,
                    onValueChange = { summary = it },
                    minLines = 4,
                    maxLines = 8,
                    shape = MaterialTheme.shapes.medium,
                    label = { Text("Tóm tắt nội dung") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, summary) },
                enabled = title.trim().isNotEmpty() && !isSubmitting,
                shape = CircleShape
            ) { Text("Lưu") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddActionItemDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (content: String, assignee: String, dueDate: LocalDate?) -> Unit
) {
    var content by remember { mutableStateOf("") }
    var assignee by remember { mutableStateOf("") }
    var selectedDate by remember { mutableStateOf<LocalDate?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    val tomorrow = remember { LocalDate.now().plusDays(1) }
    val nextWeek = remember { LocalDate.now().plusWeeks(1) }
    val isCustomDate = selectedDate != null && selectedDate != tomorrow && selectedDate != nextWeek

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Thêm việc cần làm", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(MeetMindSpacing.sm)
            ) {
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    minLines = 2,
                    maxLines = 4,
                    shape = MaterialTheme.shapes.medium,
                    label = { Text("Nội dung công việc") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = assignee,
                    onValueChange = { assignee = it },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    label = { Text("Người phụ trách (tùy chọn)") },
                    placeholder = { Text("Mặc định: Chưa giao") },
                    modifier = Modifier.fillMaxWidth()
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Hạn hoàn thành",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedDate == null,
                                onClick = { selectedDate = null },
                                label = { Text("Không hạn") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedDate == tomorrow,
                                onClick = { selectedDate = tomorrow },
                                label = { Text("Ngày mai") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedDate == nextWeek,
                                onClick = { selectedDate = nextWeek },
                                label = { Text("Tuần sau") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = isCustomDate,
                                onClick = { showDatePicker = true },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.CalendarMonth,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        if (isCustomDate) {
                                            selectedDate!!.format(dueDateFormatter)
                                        } else {
                                            "Chọn ngày..."
                                        }
                                    )
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(content, assignee, selectedDate) },
                enabled = content.trim().isNotEmpty() && !isSubmitting,
                shape = CircleShape
            ) { Text("Thêm") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )

    if (showDatePicker) {
        val initialMillis = selectedDate?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            selectedDate = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                        }
                        showDatePicker = false
                    }
                ) { Text("Chọn") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Hủy") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
fun DeleteActionItemDialog(
    content: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Xóa việc cần làm?", style = MaterialTheme.typography.titleLarge) },
        text = {
            Text(
                text = "Bạn có chắc muốn xóa công việc \"$content\" khỏi cuộc họp này?",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isSubmitting,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) { Text("Xóa") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}
