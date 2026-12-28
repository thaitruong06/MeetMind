package com.team7.meetmind.presentation.flashcard

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.team7.meetmind.domain.model.Deck
import com.team7.meetmind.domain.model.Flashcard
import com.team7.meetmind.domain.usecase.flashcard.ReviewQuality
import com.team7.meetmind.presentation.common.EmptyView
import com.team7.meetmind.presentation.common.LoadingView
import com.team7.meetmind.presentation.common.MeetMindTopBar
import com.team7.meetmind.presentation.theme.MeetMindSpacing
import com.team7.meetmind.presentation.theme.StateSuccess
import com.team7.meetmind.presentation.theme.StateSuccessContainer
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun FlashcardScreen(
    initialDeckId: Long = -1L,
    onBack: () -> Unit,
    viewModel: FlashcardViewModel = koinViewModel { parametersOf(initialDeckId) }
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var deletingDeck by remember { mutableStateOf<Deck?>(null) }

    val activeDeck = uiState.activeDeck

    BackHandler(enabled = activeDeck != null && initialDeckId <= 0L) {
        viewModel.closeActiveDeck()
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
            if (activeDeck == null) {
                MeetMindTopBar(
                    title = "Thẻ ghi nhớ",
                    onBack = onBack
                )
            } else {
                val total = uiState.sessionQueue.size
                val current = (uiState.currentIndex + 1).coerceAtMost(total)
                MeetMindTopBar(
                    title = activeDeck.title,
                    subtitle = if (total > 0) "$current/$total thẻ" else null,
                    onBack = {
                        if (initialDeckId > 0L) onBack() else viewModel.closeActiveDeck()
                    }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when {
                uiState.isLoading -> LoadingView()
                activeDeck == null -> DeckListContent(
                    decks = uiState.decks,
                    onOpenDeck = viewModel::openDeck,
                    onDeleteClick = { deletingDeck = it }
                )
                uiState.sessionCompleted -> SessionCompletedContent(
                    reviewedCount = uiState.reviewedCount,
                    hasCards = uiState.sessionQueue.isNotEmpty(),
                    onRestart = viewModel::restartActiveDeck,
                    onBackToDecks = {
                        if (initialDeckId > 0L) onBack() else viewModel.closeActiveDeck()
                    }
                )
                else -> StudySessionContent(
                    card = uiState.currentCard,
                    currentIndex = uiState.currentIndex,
                    totalCount = uiState.sessionQueue.size,
                    isFlipped = uiState.isFlipped,
                    onFlip = viewModel::flipCard,
                    onRate = viewModel::rateCurrentCard
                )
            }
        }
    }

    deletingDeck?.let { deck ->
        AlertDialog(
            onDismissRequest = { deletingDeck = null },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Xóa bộ thẻ?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Bộ thẻ \"${deck.title}\" cùng toàn bộ thẻ ghi nhớ bên trong sẽ bị xóa khỏi thiết bị.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteDeck(deck.id)
                        deletingDeck = null
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Xóa") }
            },
            dismissButton = {
                TextButton(onClick = { deletingDeck = null }) { Text("Hủy") }
            }
        )
    }
}

@Composable
private fun DeckListContent(
    decks: List<DeckSummaryUi>,
    onOpenDeck: (Long) -> Unit,
    onDeleteClick: (Deck) -> Unit
) {
    if (decks.isEmpty()) {
        EmptyView("Chưa có bộ thẻ nào. Mở chi tiết một cuộc họp đã phân tích và bấm \"Tạo Flashcard AI\" để ôn tập.")
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = MeetMindSpacing.screenHorizontal,
            end = MeetMindSpacing.screenHorizontal,
            top = MeetMindSpacing.sm,
            bottom = MeetMindSpacing.xl
        ),
        verticalArrangement = Arrangement.spacedBy(MeetMindSpacing.itemGap)
    ) {
        items(decks, key = { it.deck.id }) { summary ->
            Surface(
                onClick = { onOpenDeck(summary.deck.id) },
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(MeetMindSpacing.cardPadding),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Style,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(MeetMindSpacing.sm))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = summary.deck.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (summary.deck.description.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = summary.deck.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            shape = CircleShape,
                            color = if (summary.dueCards > 0) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        ) {
                            Text(
                                text = "${summary.dueCards} cần ôn / ${summary.totalCards} thẻ",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (summary.dueCards > 0) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                    IconButton(onClick = { onDeleteClick(summary.deck) }) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Xóa bộ thẻ",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudySessionContent(
    card: Flashcard?,
    currentIndex: Int,
    totalCount: Int,
    isFlipped: Boolean,
    onFlip: () -> Unit,
    onRate: (ReviewQuality) -> Unit
) {
    if (card == null) return

    val progress = if (totalCount > 0) {
        (currentIndex.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val rotation by animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = tween(durationMillis = 360),
        label = "flashcardFlip"
    )
    val showBack = rotation > 90f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = MeetMindSpacing.screenHorizontal, vertical = MeetMindSpacing.md),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            strokeCap = StrokeCap.Round
        )

        Spacer(Modifier.height(MeetMindSpacing.xl))

        Surface(
            onClick = onFlip,
            shape = RoundedCornerShape(28.dp),
            color = if (showBack) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
            border = BorderStroke(
                1.dp,
                if (showBack) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .graphicsLayer {
                    rotationY = rotation
                    cameraDistance = 12f * density
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(MeetMindSpacing.xl)
                    .graphicsLayer {
                        rotationY = if (showBack) 180f else 0f
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (showBack) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        }
                    ) {
                        Text(
                            text = if (showBack) "Đáp án" else "Câu hỏi",
                            color = if (showBack) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                        )
                    }
                    Spacer(Modifier.height(MeetMindSpacing.lg))
                    Text(
                        text = if (showBack) card.back else card.front,
                        style = if (showBack) {
                            MaterialTheme.typography.titleLarge
                        } else {
                            MaterialTheme.typography.headlineSmall
                        },
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(MeetMindSpacing.lg))
                    Text(
                        text = if (showBack) {
                            card.sourceInfo.takeIf { it.isNotBlank() }?.let { "Nguồn: $it" }
                                ?: "Đánh giá mức độ ghi nhớ của bạn bên dưới"
                        } else {
                            "Chạm vào thẻ để xem đáp án"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(Modifier.height(MeetMindSpacing.lg))

        if (!isFlipped) {
            Button(
                onClick = onFlip,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text("Xem đáp án", style = MaterialTheme.typography.labelLarge)
            }
        } else {
            Text(
                text = "Bạn nhớ thẻ này ở mức nào?",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(MeetMindSpacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RateQualityButton(
                    label = ReviewQuality.AGAIN.label,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    onClick = { onRate(ReviewQuality.AGAIN) },
                    modifier = Modifier.weight(1f)
                )
                RateQualityButton(
                    label = ReviewQuality.HARD.label,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    onClick = { onRate(ReviewQuality.HARD) },
                    modifier = Modifier.weight(1f)
                )
                RateQualityButton(
                    label = ReviewQuality.GOOD.label,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    onClick = { onRate(ReviewQuality.GOOD) },
                    modifier = Modifier.weight(1f)
                )
                RateQualityButton(
                    label = ReviewQuality.EASY.label,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    onClick = { onRate(ReviewQuality.EASY) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(MeetMindSpacing.lg))
    }
}

@Composable
private fun RateQualityButton(
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier.height(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SessionCompletedContent(
    reviewedCount: Int,
    hasCards: Boolean,
    onRestart: () -> Unit,
    onBackToDecks: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = MeetMindSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = StateSuccessContainer,
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = StateSuccess,
                    modifier = Modifier.size(40.dp)
                )
            }
        }
        Spacer(Modifier.height(MeetMindSpacing.md))
        Text(
            text = if (hasCards) "Hoàn thành phiên ôn tập!" else "Bộ thẻ chưa có thẻ nào",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(MeetMindSpacing.xs))
        Text(
            text = if (hasCards) {
                "Bạn đã ôn $reviewedCount lượt thẻ. MeetMind đã tự lên lịch ôn tập tiếp theo theo thuật toán SM-2."
            } else {
                "Hãy quay lại chi tiết cuộc họp và tạo thẻ mới bằng AI."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(MeetMindSpacing.xl))
        if (hasCards) {
            FilledTonalButton(
                onClick = onRestart,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Ôn lại từ đầu", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(MeetMindSpacing.sm))
        }
        OutlinedButton(
            onClick = onBackToDecks,
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Quay lại danh sách", style = MaterialTheme.typography.labelLarge)
        }
    }
}
