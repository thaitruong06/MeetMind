package com.team7.meetmind.presentation.meetingdetail

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.team7.meetmind.presentation.theme.MeetMindMotion
import com.team7.meetmind.presentation.theme.MeetMindSpacing

@Composable
fun MeetingAudioAiSection(
    durationLabel: String,
    isAnalyzed: Boolean,
    isPlayingAudio: Boolean,
    isAnalyzingAi: Boolean,
    analysisStageMessage: String?,
    onTogglePlayAudio: () -> Unit,
    onAnalyzeAi: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardColor by animateColorAsState(
        targetValue = if (isPlayingAudio) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = MeetMindMotion.effectsColorSpring(),
        label = "detailAudioCardBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isPlayingAudio) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        },
        animationSpec = MeetMindMotion.effectsColorSpring(),
        label = "detailAudioCardBorder"
    )
    val playBtnCorner by animateDpAsState(
        targetValue = if (isPlayingAudio) 14.dp else 24.dp,
        animationSpec = MeetMindMotion.spatialDpSpring(),
        label = "detailPlayBtnCorner"
    )
    val playBtnColor by animateColorAsState(
        targetValue = if (isPlayingAudio) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        },
        animationSpec = MeetMindMotion.effectsColorSpring(),
        label = "detailPlayBtnBg"
    )
    val playIconColor by animateColorAsState(
        targetValue = if (isPlayingAudio) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSecondaryContainer
        },
        animationSpec = MeetMindMotion.effectsColorSpring(),
        label = "detailPlayBtnFg"
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cardColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(MeetMindSpacing.cardPadding)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MeetMindSpacing.sm)
            ) {
                Surface(
                    onClick = onTogglePlayAudio,
                    enabled = !isAnalyzingAi,
                    shape = RoundedCornerShape(playBtnCorner),
                    color = playBtnColor,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlayingAudio) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlayingAudio) "Dừng phát bản ghi" else "Nghe bản ghi",
                            tint = playIconColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bản ghi âm gốc",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (isPlayingAudio) {
                            "Đang phát · $durationLabel"
                        } else {
                            "Lưu trên thiết bị này · $durationLabel"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isAnalyzed && !isAnalyzingAi) {
                    FilledTonalButton(
                        onClick = onAnalyzeAi,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Phân tích lại",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                }
            }

            if (isAnalyzingAi) {
                Spacer(Modifier.height(MeetMindSpacing.sm))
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
                    text = analysisStageMessage ?: "Đang xử lý...",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            } else if (!isAnalyzed) {
                Spacer(Modifier.height(MeetMindSpacing.sm))
                Text(
                    text = "Bản ghi này chưa có biên bản AI. Bấm bên dưới để tự động phiên âm, tóm tắt và rút việc cần làm.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(MeetMindSpacing.sm))
                Button(
                    onClick = onAnalyzeAi,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(MeetMindSpacing.xs))
                    Text(
                        text = "Phân tích bằng AI",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
