package com.team7.meetmind.di

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import androidx.room.Room
import com.team7.meetmind.data.ai.GeminiMeetingAnalyzer
import com.team7.meetmind.data.ai.M4aPcmDecoder
import com.team7.meetmind.data.ai.SherpaSpeechTranscriber
import com.team7.meetmind.data.calendar.AndroidMeetingReminderScheduler
import com.team7.meetmind.data.calendar.DeviceCalendarRepositoryImpl
import com.team7.meetmind.data.export.AndroidMeetingExporter
import com.team7.meetmind.data.local.CloudSyncPreferences
import com.team7.meetmind.data.local.flashcard.FlashcardDatabase
import com.team7.meetmind.data.repository.FlashcardRepositoryImpl
import com.team7.meetmind.data.repository.SavedRecordingRepositoryImpl
import com.team7.meetmind.data.recording.RecordingRepositoryImpl
import com.team7.meetmind.data.repository.AuthRepositoryImpl
import com.team7.meetmind.data.repository.MeetingRepositoryImpl
import com.team7.meetmind.domain.repository.AuthRepository
import com.team7.meetmind.domain.repository.DeviceCalendarRepository
import com.team7.meetmind.domain.repository.MeetingRepository
import com.team7.meetmind.domain.repository.FlashcardRepository
import com.team7.meetmind.domain.repository.MeetingAiAnalyzer
import com.team7.meetmind.domain.repository.MeetingExporter
import com.team7.meetmind.domain.repository.MeetingReminderScheduler
import com.team7.meetmind.domain.repository.SavedRecordingRepository
import com.team7.meetmind.domain.repository.SpeechTranscriber
import com.team7.meetmind.domain.repository.RecordingRepository
import com.team7.meetmind.domain.usecase.auth.LoginUseCase
import com.team7.meetmind.domain.usecase.auth.GoogleLoginUseCase
import com.team7.meetmind.domain.usecase.auth.LogoutUseCase
import com.team7.meetmind.domain.usecase.auth.ObserveSessionUseCase
import com.team7.meetmind.domain.usecase.auth.RegisterUseCase
import com.team7.meetmind.domain.usecase.auth.SendPasswordResetEmailUseCase
import com.team7.meetmind.domain.usecase.calendar.AddEventsToDeviceCalendarUseCase
import com.team7.meetmind.domain.usecase.calendar.SetEventAutoRecordUseCase
import com.team7.meetmind.domain.usecase.flashcard.GenerateMeetingFlashcardsUseCase
import com.team7.meetmind.domain.usecase.flashcard.ObserveDecksUseCase
import com.team7.meetmind.domain.usecase.flashcard.ReviewFlashcardUseCase
import com.team7.meetmind.domain.usecase.recordings.ManageSavedRecordingsUseCase
import com.team7.meetmind.domain.usecase.meeting.AddActionItemUseCase
import com.team7.meetmind.domain.usecase.meeting.AnalyzeRecordingUseCase
import com.team7.meetmind.domain.usecase.meeting.AssignMeetingFolderUseCase
import com.team7.meetmind.domain.usecase.meeting.CreateFolderUseCase
import com.team7.meetmind.domain.usecase.meeting.DeleteActionItemUseCase
import com.team7.meetmind.domain.usecase.meeting.DeleteFolderUseCase
import com.team7.meetmind.domain.usecase.meeting.DeleteMeetingUseCase
import com.team7.meetmind.domain.usecase.meeting.ExportMeetingUseCase
import com.team7.meetmind.domain.usecase.meeting.GetFoldersUseCase
import com.team7.meetmind.domain.usecase.meeting.GetMeetingDetailUseCase
import com.team7.meetmind.domain.usecase.meeting.GetMeetingsUseCase
import com.team7.meetmind.domain.usecase.meeting.GetUpcomingEventsUseCase
import com.team7.meetmind.domain.usecase.meeting.ObserveFoldersUseCase
import com.team7.meetmind.domain.usecase.meeting.ObserveMeetingDetailUseCase
import com.team7.meetmind.domain.usecase.meeting.ObserveMeetingsUseCase
import com.team7.meetmind.domain.usecase.meeting.ObserveUpcomingEventsUseCase
import com.team7.meetmind.domain.usecase.meeting.SearchMeetingsUseCase
import com.team7.meetmind.domain.usecase.meeting.SetActionItemDoneUseCase
import com.team7.meetmind.domain.usecase.meeting.UpdateMeetingInfoUseCase
import com.team7.meetmind.presentation.auth.ForgotPasswordViewModel
import com.team7.meetmind.presentation.auth.LoginViewModel
import com.team7.meetmind.presentation.auth.RegisterViewModel
import com.team7.meetmind.presentation.calendar.CalendarViewModel
import com.team7.meetmind.presentation.flashcard.FlashcardViewModel
import com.team7.meetmind.presentation.folders.FoldersViewModel
import com.team7.meetmind.presentation.home.HomeViewModel
import com.team7.meetmind.presentation.meetingdetail.MeetingDetailViewModel
import com.team7.meetmind.presentation.recording.RecordingViewModel
import com.team7.meetmind.presentation.recordings.RecordingsViewModel
import com.team7.meetmind.presentation.search.SearchViewModel
import com.team7.meetmind.presentation.session.SessionViewModel
import com.team7.meetmind.presentation.settings.SettingsViewModel
import com.team7.meetmind.presentation.theme.ThemePreferences
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Tầng data: Firebase (Auth + Firestore) và các repository (singleton, dùng chung cả app). */
val dataModule = module {
    single { ThemePreferences(androidContext()) }
    single { CloudSyncPreferences(androidContext()) }
    single { FirebaseAuth.getInstance() }
    single {
        FirebaseFirestore.getInstance().apply {
            runCatching {
                firestoreSettings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                    .build()
            }
        }
    }
    single { Room.databaseBuilder(androidContext(), FlashcardDatabase::class.java, "meetmind_flashcards.db").build() }
    single { get<FlashcardDatabase>().deckDao() }
    single { get<FlashcardDatabase>().cardDao() }
    single<AuthRepository> { AuthRepositoryImpl(get(), get()) }
    single<MeetingRepository> { MeetingRepositoryImpl(get(), get()) }
    single<FlashcardRepository> { FlashcardRepositoryImpl(get(), get()) }
    single<RecordingRepository> { RecordingRepositoryImpl(androidContext()) }
    single { M4aPcmDecoder(androidContext()) }
    single<SpeechTranscriber> { SherpaSpeechTranscriber(androidContext(), get()) }
    single<MeetingAiAnalyzer> { GeminiMeetingAnalyzer() }
    single<DeviceCalendarRepository> { DeviceCalendarRepositoryImpl(androidContext()) }
    single<MeetingReminderScheduler> { AndroidMeetingReminderScheduler(androidContext()) }
    single<MeetingExporter> { AndroidMeetingExporter(androidContext()) }
    single<SavedRecordingRepository> { SavedRecordingRepositoryImpl(androidContext(), get(), get()) }
}

/** Tầng domain: mỗi use case một lớp nhỏ, tạo mới khi cần (factory). */
val domainModule = module {
    factoryOf(::LoginUseCase)
    factoryOf(::GoogleLoginUseCase)
    factoryOf(::RegisterUseCase)
    factoryOf(::LogoutUseCase)
    factoryOf(::ObserveSessionUseCase)
    factoryOf(::SendPasswordResetEmailUseCase)
    factoryOf(::ManageSavedRecordingsUseCase)

    factoryOf(::ObserveMeetingsUseCase)
    factoryOf(::ObserveMeetingDetailUseCase)
    factoryOf(::ObserveFoldersUseCase)
    factoryOf(::ObserveUpcomingEventsUseCase)
    factoryOf(::GetMeetingsUseCase)
    factoryOf(::GetMeetingDetailUseCase)
    factoryOf(::SearchMeetingsUseCase)
    factoryOf(::GetFoldersUseCase)
    factoryOf(::GetUpcomingEventsUseCase)
    factoryOf(::SetActionItemDoneUseCase)
    factoryOf(::UpdateMeetingInfoUseCase)
    factoryOf(::AddActionItemUseCase)
    factoryOf(::DeleteActionItemUseCase)
    factoryOf(::AnalyzeRecordingUseCase)
    factoryOf(::DeleteMeetingUseCase)
    factoryOf(::CreateFolderUseCase)
    factoryOf(::DeleteFolderUseCase)
    factoryOf(::AssignMeetingFolderUseCase)
    factoryOf(::ExportMeetingUseCase)
    factoryOf(::AddEventsToDeviceCalendarUseCase)
    factoryOf(::SetEventAutoRecordUseCase)
    factoryOf(::GenerateMeetingFlashcardsUseCase)
    factoryOf(::ReviewFlashcardUseCase)
    factoryOf(::ObserveDecksUseCase)
}

/** Tầng presentation: ViewModel do Koin tạo và gắn với vòng đời màn hình. */
val presentationModule = module {
    viewModelOf(::SessionViewModel)
    viewModelOf(::LoginViewModel)
    viewModelOf(::RegisterViewModel)
    viewModelOf(::ForgotPasswordViewModel)
    viewModelOf(::HomeViewModel)
    viewModelOf(::RecordingViewModel)
    viewModelOf(::RecordingsViewModel)
    viewModelOf(::MeetingDetailViewModel) // nhận meetingId qua parametersOf(...)
    viewModelOf(::FoldersViewModel)
    viewModelOf(::SearchViewModel)
    viewModelOf(::CalendarViewModel)
    viewModelOf(::FlashcardViewModel) // nhận initialDeckId qua parametersOf(...)
    viewModelOf(::SettingsViewModel)
}

val appModules = listOf(dataModule, domainModule, presentationModule)
