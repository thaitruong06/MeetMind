package com.team7.meetmind.presentation.meetingdetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.team7.meetmind.domain.model.CalendarEvent
import com.team7.meetmind.domain.model.ExportFormat
import com.team7.meetmind.domain.model.ExportedFile
import com.team7.meetmind.domain.model.Meeting
import com.team7.meetmind.domain.model.MeetingDetail
import com.team7.meetmind.domain.model.SavedRecording
import com.team7.meetmind.domain.usecase.calendar.AddEventsToDeviceCalendarUseCase
import com.team7.meetmind.domain.usecase.flashcard.GenerateMeetingFlashcardsUseCase
import com.team7.meetmind.domain.usecase.meeting.AddActionItemUseCase
import com.team7.meetmind.domain.usecase.meeting.AnalysisStage
import com.team7.meetmind.domain.usecase.meeting.AnalyzeRecordingUseCase
import com.team7.meetmind.domain.usecase.meeting.AssignMeetingFolderUseCase
import com.team7.meetmind.domain.usecase.meeting.DeleteActionItemUseCase
import com.team7.meetmind.domain.usecase.meeting.DeleteMeetingUseCase
import com.team7.meetmind.domain.usecase.meeting.ExportMeetingUseCase
import com.team7.meetmind.domain.usecase.meeting.ObserveFoldersUseCase
import com.team7.meetmind.domain.usecase.meeting.ObserveMeetingDetailUseCase
import com.team7.meetmind.domain.usecase.meeting.SetActionItemDoneUseCase
import com.team7.meetmind.domain.usecase.meeting.UpdateMeetingInfoUseCase
import com.team7.meetmind.domain.usecase.recordings.ManageSavedRecordingsUseCase
import com.team7.meetmind.presentation.common.toUserMessage
import com.team7.meetmind.presentation.model.FolderUi
import com.team7.meetmind.presentation.model.MeetingDetailUi
import com.team7.meetmind.presentation.model.toUi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class MeetingDetailUiState(
    val isLoading: Boolean = true,
    val detail: MeetingDetailUi? = null,
    val folders: List<FolderUi> = emptyList(),
    val hasLocalAudio: Boolean = false,
    val isPlayingAudio: Boolean = false,
    val isAnalyzingAi: Boolean = false,
    val analysisStageMessage: String? = null,
    val exportingFormat: ExportFormat? = null,
    val exportedFileToShare: ExportedFile? = null,
    val shareSummaryText: String? = null,
    val isUpdatingFolder: Boolean = false,
    val isMutatingMeeting: Boolean = false,
    val isGeneratingFlashcards: Boolean = false,
    val generatedFlashcardDeckId: Long? = null,
    val isSyncingCalendar: Boolean = false,
    val isDeleting: Boolean = false,
    val isDeleted: Boolean = false,
    val errorMessage: String? = null,
    /** Lỗi nhẹ (vd. đổi trạng thái việc thất bại) hiện bằng snackbar, không thay cả màn hình. */
    val transientMessage: String? = null
)

class MeetingDetailViewModel(
    private val meetingId: String,
    private val observeMeetingDetail: ObserveMeetingDetailUseCase,
    private val observeFolders: ObserveFoldersUseCase,
    private val assignMeetingFolderUseCase: AssignMeetingFolderUseCase,
    private val setActionItemDone: SetActionItemDoneUseCase,
    private val addEventsToDeviceCalendar: AddEventsToDeviceCalendarUseCase,
    private val deleteMeetingUseCase: DeleteMeetingUseCase,
    private val manageSavedRecordings: ManageSavedRecordingsUseCase,
    private val analyzeRecordingUseCase: AnalyzeRecordingUseCase,
    private val exportMeetingUseCase: ExportMeetingUseCase,
    private val updateMeetingInfoUseCase: UpdateMeetingInfoUseCase,
    private val addActionItemUseCase: AddActionItemUseCase,
    private val deleteActionItemUseCase: DeleteActionItemUseCase,
    private val generateMeetingFlashcardsUseCase: GenerateMeetingFlashcardsUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(MeetingDetailUiState())
    val uiState: StateFlow<MeetingDetailUiState> = _uiState.asStateFlow()

    private var domainSuggestedEvents: List<CalendarEvent> = emptyList()
    private var domainMeeting: Meeting? = null
    private var domainDetail: MeetingDetail? = null
    private var cachedSavedRecording: SavedRecording? = null
    private var observeJob: Job? = null

    init {
        _uiState.update { it.copy(hasLocalAudio = manageSavedRecordings.hasLocalAudio(meetingId)) }
        load()
        viewModelScope.launch {
            observeFolders()
                .catch { /* giữ danh sách thư mục hiện tại nếu lỗi nhẹ */ }
                .collect { folders ->
                    _uiState.update { it.copy(folders = folders.map { f -> f.toUi() }) }
                }
        }
        viewModelScope.launch {
            manageSavedRecordings.playingMeetingId.collect { playingId ->
                _uiState.update { it.copy(isPlayingAudio = playingId == meetingId) }
            }
        }
        viewModelScope.launch {
            manageSavedRecordings.observeById(meetingId)
                .catch { /* giữ trạng thái kiểm tra file cục bộ */ }
                .collect { record ->
                    cachedSavedRecording = record
                    val localAvailable = record?.hasLocalAudio ?: manageSavedRecordings.hasLocalAudio(meetingId)
                    _uiState.update { it.copy(hasLocalAudio = localAvailable) }
                }
        }
    }

    fun load() {
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = it.detail == null, errorMessage = null) }
            observeMeetingDetail(meetingId)
                .catch { error ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = error.toUserMessage()) }
                }
                .collect { detail ->
                    if (detail == null) {
                        if (_uiState.value.isDeleting || _uiState.value.isDeleted) return@collect
                        domainSuggestedEvents = emptyList()
                        domainMeeting = null
                        domainDetail = null
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                detail = null,
                                errorMessage = "Không tìm thấy cuộc họp hoặc cuộc họp đã bị xóa"
                            )
                        }
                    } else {
                        domainSuggestedEvents = detail.suggestedEvents
                        domainMeeting = detail.meeting
                        domainDetail = detail
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                detail = detail.toUi(),
                                hasLocalAudio = manageSavedRecordings.hasLocalAudio(meetingId),
                                errorMessage = null
                            )
                        }
                    }
                }
        }
    }

    /** Cập nhật giao diện ngay (optimistic), rồi lưu lên Firestore; lỗi thì hoàn tác. */
    fun onToggleActionItem(actionItemId: String) {
        val current = _uiState.value.detail ?: return
        val item = current.actionItems.firstOrNull { it.id == actionItemId } ?: return
        val newDone = !item.done
        setLocalDone(actionItemId, newDone)

        viewModelScope.launch {
            setActionItemDone(actionItemId, newDone).onFailure { error ->
                setLocalDone(actionItemId, !newDone)
                _uiState.update { it.copy(transientMessage = error.toUserMessage()) }
            }
        }
    }

    fun onAddAllSuggestedEventsToCalendar() {
        val events = domainSuggestedEvents
        if (events.isEmpty() || _uiState.value.isSyncingCalendar) return
        _uiState.update { it.copy(isSyncingCalendar = true) }
        val fallbackDescription = _uiState.value.detail?.meeting?.summary.orEmpty()
        viewModelScope.launch {
            addEventsToDeviceCalendar(events, fallbackDescription = fallbackDescription)
                .onSuccess { result ->
                    val message = when {
                        result.addedCount > 0 && result.skippedCount > 0 ->
                            "Đã thêm ${result.addedCount} sự kiện vào lịch (bỏ qua ${result.skippedCount} sự kiện đã có)"
                        result.addedCount > 0 ->
                            "Đã thêm tất cả ${result.addedCount} sự kiện vào lịch của máy"
                        else ->
                            "Tất cả sự kiện đều đã có trong lịch của máy"
                    }
                    _uiState.update { it.copy(isSyncingCalendar = false, transientMessage = message) }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSyncingCalendar = false,
                            transientMessage = error.message ?: "Không thể thêm sự kiện vào lịch thiết bị"
                        )
                    }
                }
        }
    }

    fun onCalendarPermissionDenied() {
        _uiState.update {
            it.copy(transientMessage = "Cần cấp quyền Lịch để tự động thêm sự kiện vào thiết bị")
        }
    }

    fun onToggleAudioPlayback() {
        if (_uiState.value.isAnalyzingAi) return
        if (!manageSavedRecordings.hasLocalAudio(meetingId)) {
            _uiState.update {
                it.copy(
                    hasLocalAudio = false,
                    transientMessage = "Không tìm thấy file ghi âm trên thiết bị này"
                )
            }
            return
        }
        if (manageSavedRecordings.playingMeetingId.value == meetingId) {
            manageSavedRecordings.stopPlayback()
        } else {
            manageSavedRecordings.play(meetingId)
        }
    }

    fun onAnalyzeRecording() {
        if (_uiState.value.isAnalyzingAi || _uiState.value.isDeleting) return
        if (!manageSavedRecordings.hasLocalAudio(meetingId)) {
            _uiState.update {
                it.copy(
                    hasLocalAudio = false,
                    transientMessage = "Không tìm thấy file ghi âm trên thiết bị này để phân tích"
                )
            }
            return
        }
        if (manageSavedRecordings.playingMeetingId.value == meetingId) {
            manageSavedRecordings.stopPlayback()
        }
        val currentMeeting = domainMeeting
        val targetRecording = cachedSavedRecording ?: SavedRecording(
            meetingId = meetingId,
            title = currentMeeting?.title?.takeIf { it.isNotBlank() } ?: "Cuộc họp",
            audioFileName = "$meetingId.m4a",
            durationSeconds = currentMeeting?.durationSeconds ?: 0,
            startedAtMillis = currentMeeting?.startedAt?.toEpochMilli() ?: System.currentTimeMillis(),
            fileSizeBytes = 0L,
            hasLocalAudio = true,
            isAnalyzed = !currentMeeting?.summary.isNullOrBlank()
        )
        _uiState.update {
            it.copy(
                isAnalyzingAi = true,
                analysisStageMessage = "Đang chuẩn bị phân tích...",
                transientMessage = null
            )
        }
        viewModelScope.launch {
            analyzeRecordingUseCase(targetRecording) { stage ->
                val message = when (stage) {
                    AnalysisStage.TRANSCRIBING -> "Đang chuyển giọng nói sang văn bản..."
                    AnalysisStage.ANALYZING -> "AI đang tóm tắt & lên kế hoạch lịch..."
                    AnalysisStage.SAVING -> "Đang lưu kết quả cuộc họp..."
                }
                _uiState.update { it.copy(analysisStageMessage = message) }
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        isAnalyzingAi = false,
                        analysisStageMessage = null,
                        transientMessage = "Đã hoàn tất phân tích biên bản bằng AI"
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isAnalyzingAi = false,
                        analysisStageMessage = null,
                        transientMessage = error.message ?: "Không phân tích được bản ghi âm"
                    )
                }
            }
        }
    }

    fun onDeleteMeeting() {
        if (_uiState.value.isDeleting || _uiState.value.isDeleted || _uiState.value.isAnalyzingAi) return
        _uiState.update { it.copy(isDeleting = true) }
        viewModelScope.launch {
            deleteMeetingUseCase(meetingId)
                .onSuccess {
                    observeJob?.cancel()
                    _uiState.update { it.copy(isDeleting = false, isDeleted = true) }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isDeleting = false,
                            transientMessage = error.toUserMessage()
                        )
                    }
                }
        }
    }

    fun onAssignFolder(folderId: String?) {
        val currentFolderId = _uiState.value.detail?.meeting?.folderId
        if (currentFolderId == folderId || _uiState.value.isUpdatingFolder) return
        _uiState.update { it.copy(isUpdatingFolder = true) }
        viewModelScope.launch {
            assignMeetingFolderUseCase(meetingId, folderId)
                .onSuccess {
                    val folderName = folderId?.let { id ->
                        _uiState.value.folders.firstOrNull { it.id == id }?.name
                    }
                    val message = if (folderName != null) {
                        "Đã chuyển vào thư mục \"$folderName\""
                    } else {
                        "Đã chuyển về \"Chưa phân loại\""
                    }
                    _uiState.update { it.copy(isUpdatingFolder = false, transientMessage = message) }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isUpdatingFolder = false,
                            transientMessage = error.toUserMessage()
                        )
                    }
                }
        }
    }

    fun onExportMeeting(format: ExportFormat) {
        if (_uiState.value.exportingFormat != null || _uiState.value.isAnalyzingAi) return
        val currentDetail = domainDetail
        if (currentDetail == null) {
            _uiState.update { it.copy(transientMessage = "Chưa tải xong dữ liệu cuộc họp để xuất file") }
            return
        }
        _uiState.update { it.copy(exportingFormat = format, transientMessage = null) }
        viewModelScope.launch {
            exportMeetingUseCase(currentDetail, format)
                .onSuccess { exported ->
                    _uiState.update {
                        it.copy(
                            exportingFormat = null,
                            exportedFileToShare = exported
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            exportingFormat = null,
                            transientMessage = error.message ?: "Không thể xuất file ${format.label}"
                        )
                    }
                }
        }
    }

    fun onShareSummaryClick() {
        val currentDetail = domainDetail ?: return
        val summaryText = exportMeetingUseCase.buildShareSummary(currentDetail)
        _uiState.update { it.copy(shareSummaryText = summaryText) }
    }

    fun onExportedFileShareHandled() {
        _uiState.update { it.copy(exportedFileToShare = null) }
    }

    fun onShareSummaryHandled() {
        _uiState.update { it.copy(shareSummaryText = null) }
    }

    fun onGenerateFlashcards() {
        if (_uiState.value.isGeneratingFlashcards || _uiState.value.isAnalyzingAi) return
        val currentDetail = domainDetail
        if (currentDetail == null) {
            _uiState.update { it.copy(transientMessage = "Chưa tải xong nội dung cuộc họp để tạo thẻ ghi nhớ") }
            return
        }
        _uiState.update { it.copy(isGeneratingFlashcards = true, transientMessage = null) }
        viewModelScope.launch {
            generateMeetingFlashcardsUseCase(currentDetail)
                .onSuccess { deckId ->
                    _uiState.update {
                        it.copy(
                            isGeneratingFlashcards = false,
                            generatedFlashcardDeckId = deckId,
                            transientMessage = "Đã tạo bộ thẻ ghi nhớ bằng AI"
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isGeneratingFlashcards = false,
                            transientMessage = error.message ?: "Không thể tạo thẻ ghi nhớ"
                        )
                    }
                }
        }
    }

    fun onGeneratedFlashcardHandled() {
        _uiState.update { it.copy(generatedFlashcardDeckId = null) }
    }

    fun onUpdateMeetingInfo(title: String, summary: String, onSaved: () -> Unit = {}) {
        if (_uiState.value.isMutatingMeeting || _uiState.value.isAnalyzingAi) return
        _uiState.update { it.copy(isMutatingMeeting = true) }
        viewModelScope.launch {
            updateMeetingInfoUseCase(meetingId, title, summary)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isMutatingMeeting = false,
                            transientMessage = "Đã cập nhật nội dung cuộc họp"
                        )
                    }
                    onSaved()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isMutatingMeeting = false,
                            transientMessage = error.toUserMessage()
                        )
                    }
                }
        }
    }

    fun onAddActionItem(
        content: String,
        assignee: String,
        dueDate: LocalDate?,
        onAdded: () -> Unit = {}
    ) {
        if (_uiState.value.isMutatingMeeting) return
        _uiState.update { it.copy(isMutatingMeeting = true) }
        viewModelScope.launch {
            addActionItemUseCase(meetingId, content, assignee, dueDate)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isMutatingMeeting = false,
                            transientMessage = "Đã thêm việc cần làm"
                        )
                    }
                    onAdded()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isMutatingMeeting = false,
                            transientMessage = error.toUserMessage()
                        )
                    }
                }
        }
    }

    fun onDeleteActionItem(actionItemId: String) {
        if (_uiState.value.isMutatingMeeting) return
        _uiState.update { it.copy(isMutatingMeeting = true) }
        viewModelScope.launch {
            deleteActionItemUseCase(actionItemId)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isMutatingMeeting = false,
                            transientMessage = "Đã xóa việc cần làm"
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isMutatingMeeting = false,
                            transientMessage = error.toUserMessage()
                        )
                    }
                }
        }
    }

    fun onTransientMessageShown() {
        _uiState.update { it.copy(transientMessage = null) }
    }

    private fun setLocalDone(actionItemId: String, done: Boolean) {
        domainDetail = domainDetail?.let { detail ->
            detail.copy(
                actionItems = detail.actionItems.map { item ->
                    if (item.id == actionItemId) item.copy(done = done) else item
                }
            )
        }
        _uiState.update { state ->
            val detail = state.detail ?: return@update state
            state.copy(
                detail = detail.copy(
                    actionItems = detail.actionItems.map { if (it.id == actionItemId) it.copy(done = done) else it }
                )
            )
        }
    }

    override fun onCleared() {
        if (manageSavedRecordings.playingMeetingId.value == meetingId) {
            manageSavedRecordings.stopPlayback()
        }
        super.onCleared()
    }
}
