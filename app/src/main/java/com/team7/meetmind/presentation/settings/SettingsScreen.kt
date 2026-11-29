package com.team7.meetmind.presentation.settings

import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import coil.compose.AsyncImage
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.team7.meetmind.presentation.auth.components.GradientAuthButton
import com.team7.meetmind.presentation.common.MeetMindBottomBar
import com.team7.meetmind.presentation.common.MeetMindTopBar
import com.team7.meetmind.presentation.navigation.Routes
import com.team7.meetmind.presentation.theme.InkSurface
import com.team7.meetmind.presentation.theme.SignalAmber
import com.team7.meetmind.presentation.theme.TextFaint
import com.team7.meetmind.presentation.theme.TextMuted
import com.team7.meetmind.presentation.theme.TextPrimary
import com.team7.meetmind.presentation.theme.ThemeMode
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SettingsScreen(
    onNavigate: (String) -> Unit,
    onRecordClick: () -> Unit,
    viewModel: SettingsViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) viewModel.onAvatarSelectionCancelled()
        else runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Không thể đọc ảnh đã chọn")
        }.onSuccess(viewModel::onAvatarSelected)
            .onFailure { viewModel.onAvatarReadFailed(it.message ?: "Không thể đọc ảnh đã chọn") }
    }
    LaunchedEffect(uiState.message) {
        uiState.message?.let { snackbarHostState.showSnackbar(it); viewModel.clearMessage() }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { MeetMindTopBar(title = "Cài đặt") },
        bottomBar = {
            MeetMindBottomBar(currentRoute = Routes.SETTINGS, onNavigate = onNavigate, onRecordClick = onRecordClick)
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            SettingsSectionLabel("Tài khoản")
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(InkSurface)
                    .clickable(enabled = !uiState.isUpdatingAvatar) {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val avatarBytes = remember(uiState.avatarBase64) {
                    uiState.avatarBase64?.let { runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull() }
                }
                Surface(modifier = Modifier.size(56.dp), shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                    if (avatarBytes != null) AsyncImage(
                        model = avatarBytes,
                        contentDescription = "Ảnh đại diện",
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                    else androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                        Text(uiState.userLabel.firstOrNull()?.uppercase() ?: "?", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleLarge)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(uiState.userLabel, color = TextPrimary, style = MaterialTheme.typography.bodyLarge)
                    Text(if (uiState.isUpdatingAvatar) "Đang cập nhật ảnh..." else "Chạm để đổi ảnh đại diện", color = TextMuted, style = MaterialTheme.typography.bodyMedium)
                }
                if (uiState.isUpdatingAvatar) androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            }
            Spacer(Modifier.height(20.dp))
            SettingsSectionLabel("Ứng dụng")
            SettingsSectionLabel("Giao diện")
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant).padding(4.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)
            ) {
                listOf(ThemeMode.SYSTEM to "Hệ thống", ThemeMode.LIGHT to "Sáng", ThemeMode.DARK to "Tối").forEach { (mode, label) ->
                    val selected = uiState.themeMode == mode
                    Surface(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(50)).clickable { viewModel.onThemeModeChange(mode) },
                        shape = RoundedCornerShape(50),
                        color = if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent
                    ) {
                        Text(
                            text = label,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else TextMuted,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(vertical = 10.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }
            SettingsToggleRow(
                icon = Icons.Filled.CloudSync,
                title = "Đồng bộ Cloud",
                checked = uiState.cloudSyncEnabled,
                onCheckedChange = viewModel::onCloudSyncChange
            )
            SettingsRow(icon = Icons.Filled.Language, title = "Ngôn ngữ nhận diện", subtitle = "Tiếng Việt")
            SettingsRow(icon = Icons.Filled.CalendarMonth, title = "Kết nối Google Calendar", subtitle = "Chưa kết nối")
            Spacer(Modifier.height(28.dp))
            GradientAuthButton(
                text = "Đăng xuất",
                loading = uiState.isLoggingOut,
                enabled = !uiState.isLoggingOut,
                onClick = viewModel::onLogoutClick
            )
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(text, color = TextFaint, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 8.dp))
}

@Composable
private fun SettingsRow(icon: ImageVector, title: String, subtitle: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(InkSurface)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = TextMuted)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, color = TextPrimary, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, color = TextMuted, style = MaterialTheme.typography.bodyMedium)
        }
    }
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(InkSurface)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = TextMuted)
        Spacer(Modifier.width(12.dp))
        Text(title, color = TextPrimary, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = SignalAmber)
        )
    }
    Spacer(Modifier.height(10.dp))
}
