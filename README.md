# MeetMind

Trợ lý ghi âm, phiên âm tiếng Việt **offline** và tóm tắt cuộc họp thông minh bằng **Gemini AI** trên nền tảng Android (Kotlin + Jetpack Compose).

---

## Tính năng chính

* **Xác thực & Hồ sơ cá nhân**
  * Đăng nhập / Đăng ký / Quên mật khẩu qua Firebase Auth (thông báo tiếng Việt).
  * Kiểm tra độ mạnh mật khẩu theo 8 tiêu chí bảo mật ngay khi nhập.
  * Đăng nhập Google qua Android `CredentialManager`.
  * Đổi ảnh đại diện (tự nén & lưu vào Firestore dưới tài khoản người dùng).
* **Ghi âm chạy nền & Quản lý bản ghi**
  * Foreground Service thu âm `.m4a` (AAC, mono 16kHz) kèm notification, hỗ trợ **Tạm dừng / Tiếp tục / Dừng** và sóng âm realtime.
  * Nghe lại bản ghi trực tiếp ở cả tab **Bản ghi** lẫn màn **Chi tiết cuộc họp**.
  * Xóa linh hoạt: chỉ xóa file âm thanh (giữ lại biên bản AI) hoặc xóa toàn bộ cuộc họp.
* **Phiên âm Offline & Phân tích AI (3 bước)**
  1. **Giải mã âm thanh:** `MediaExtractor` + `MediaCodec` chuyển `.m4a` sang PCM Float32 mono 16kHz.
  2. **Nhận diện giọng nói tiếng Việt offline:** `sherpa-onnx-2.0.4` kết hợp **Silero VAD** và **Zipformer Transducer**.
  3. **Hậu kỳ & Phân tích thông minh:** Firebase AI Logic (`gemini-3.5-flash-lite`) chuẩn hóa dấu câu/thuật ngữ, đặt tiêu đề, tóm tắt, rút tối đa 5 thẻ tag, trích xuất **Việc cần làm (Action Items)** và đề xuất **Lịch hẹn / Deadline**.
* **Quản lý biên bản, Thư mục & Tìm kiếm nâng cao**
  * Chỉnh sửa tiêu đề, nội dung tóm tắt; thêm/xóa/tích hoàn thành **Việc cần làm**.
  * Tạo/xóa thư mục phân màu và phân loại cuộc họp.
  * Tìm kiếm debounce 300ms theo tiêu đề, tóm tắt, thẻ tag, người tham gia và tên thư mục, kết hợp `FilterChip` lọc theo thư mục và trạng thái còn việc cần làm.
* **Đồng bộ Google Calendar & Nhắc ghi âm**
  * Kiểm tra trạng thái quyền và tên tài khoản Google Calendar thực tế ngay trong **Cài đặt**.
  * Ghi hàng loạt sự kiện đề xuất vào lịch máy Android (chống trùng lặp, tự gắn nhắc 15 phút).
  * Bật/tắt **Nhắc ghi** trên từng sự kiện ở tab **Lịch**, phát thông báo nhắc và mở thẳng màn ghi âm chỉ với một chạm.
* **Thẻ ghi nhớ AI (Flashcards + SM-2)**
  * Sinh 5–10 thẻ hỏi–đáp ôn tập từ nội dung cuộc họp / bài giảng bằng Gemini AI.
  * Lưu trữ cục bộ bằng **Room Database**, hỗ trợ lật thẻ 3D và lên lịch ôn lặp lại ngắt quãng **SM-2** (`Lại` / `Khó` / `Nhớ` / `Dễ`).
* **Xuất biên bản & Chia sẻ**
  * Xuất **PDF** (nhiều trang, font Unicode tiếng Việt qua `PdfDocument` + `StaticLayout`), **Word (`.docx`)** (chuẩn OpenXML bằng `ZipOutputStream`, không phụ thuộc thư viện nặng), **TXT** UTF-8.
  * Chia sẻ file hoặc bản tóm tắt nhanh qua Android Share Sheet (`FileProvider`).
* **Offline-first & Giao diện Material 3 Expressive**
  * Bật `PersistentCacheSettings` của Cloud Firestore và công tắc bật/tắt **Đồng bộ Cloud**.
  * Hỗ trợ giao diện Sáng / Tối / Theo hệ thống lưu bằng DataStore Preferences.

---

## Kiến trúc & Công nghệ

Ứng dụng áp dụng **Clean Architecture (`data` – `domain` – `presentation`)** kết hợp **MVVM + `StateFlow`**.

| Thành phần | Công nghệ / Thư viện |
| :--- | :--- |
| Ngôn ngữ & UI | Kotlin `2.4.0`, Jetpack Compose (BOM `2026.02.01`), Material 3 |
| Dependency Injection | Koin `4.2.0` (`koin-android`, `koin-compose-viewmodel`) |
| Điều hướng | Navigation Compose `2.8.4` |
| Backend & AI | Firebase BoM `35.2.0` (Auth, Cloud Firestore, AI Logic `gemini-3.5-flash-lite`) |
| Lưu trữ cục bộ | Room `2.8.5` (Flashcards), DataStore Preferences `1.1.7` |
| Offline STT | `sherpa-onnx-2.0.4.aar` + Silero VAD + Zipformer tiếng Việt |
| Xử lý bất đồng bộ | Kotlin Coroutines & Flow |
| Unit Testing | JUnit 4 |

---

## Cấu trúc thư mục chính

```text
MeetMind/
├── firebase/
│   └── firestore.rules            # Quy tắc bảo mật Firestore cô lập theo từng tài khoản
├── app/
│   ├── libs/
│   │   └── sherpa-onnx-2.0.4.aar  # Thư viện nhận diện giọng nói offline
│   └── src/
│       ├── main/
│       │   ├── assets/
│       │   │   ├── silero_vad.onnx
│       │   │   └── sherpa-vi/     # encoder/decoder/joiner .onnx & tokens.txt
│       │   └── java/com/team7/meetmind/
│       │       ├── core/          # Helper xử lý kết quả suspendRunCatching
│       │       ├── data/          # AI, export (TXT/PDF/DOCX), calendar, recording, Room, Firestore
│       │       ├── di/            # Khai báo Koin modules (AppModules.kt)
│       │       ├── domain/        # Model, repository interface, use cases (auth, meeting, calendar, flashcard, recordings)
│       │       └── presentation/  # Màn hình Compose, ViewModel, Navigation, Theme
│       └── test/java/com/team7/meetmind/
│           ├── PasswordPolicyTest.kt
│           ├── MeetingMappersTest.kt
│           ├── SearchMeetingsUseCaseTest.kt
│           ├── AnalyzeRecordingUseCaseTest.kt
│           └── TxtExportAndFlashcardTest.kt
```

### Cấu trúc dữ liệu Cloud Firestore

Toàn bộ dữ liệu được cô lập dưới `users/{userId}` và bảo vệ bởi [firebase/firestore.rules](firebase/firestore.rules):

* `users/{userId}` — hồ sơ người dùng (`fullName`, `email`, `avatarBase64`, `createdAt`)
* `users/{userId}/folders/{folderId}` — thư mục phân loại (`name`, `color`, `createdAt`)
* `users/{userId}/meetings/{meetingId}` — cuộc họp (`title`, `summary`, `startedAt`, `durationSeconds`, `folderId`, `tags`, `participants`, `status`, `audioFileName`, `analyzedAt`)
* `users/{userId}/meetings/{meetingId}/transcriptLines/{lineId}` — các dòng hội thoại (`speaker`, `startSeconds`, `text`)
* `users/{userId}/actionItems/{itemId}` — việc cần làm (`meetingId`, `content`, `assignee`, `dueDate`, `done`, `createdAt`)
* `users/{userId}/calendarEvents/{eventId}` — sự kiện lịch hẹn (`meetingId`, `title`, `description`, `startsAt`, `endsAt`, `autoRecord`)

---

## Hướng dẫn cài đặt & Kiểm thử

### Yêu cầu môi trường
* **Android Studio** bản mới hỗ trợ AGP `9.5.2` / `compileSdk = 37` / `minSdk = 26`.
* **JDK 25** (khuyến nghị dùng JBR đi kèm Android Studio, được cấu hình trong `gradle/gradle-daemon-jvm.properties`).
* Tài khoản **Firebase** đã bật:
  * **Authentication** (Email/Password và Google Sign-In + thêm SHA-1 debug/release).
  * **Cloud Firestore**.
  * **Firebase AI Logic** (Gemini Developer API).

### Các bước chạy dự án
1. Clone repository và đặt file cấu hình `google-services.json` vào thư mục `app/`.
2. Triển khai quy tắc bảo mật từ `firebase/firestore.rules` lên Firebase Console (hoặc qua Firebase CLI: `firebase deploy --only firestore:rules`).
3. Đảm bảo các file model offline có mặt trong `app/src/main/assets/`:
   * `silero_vad.onnx`
   * `sherpa-vi/encoder.int8.onnx`
   * `sherpa-vi/decoder.onnx`
   * `sherpa-vi/joiner.int8.onnx`
   * `sherpa-vi/tokens.txt`
4. Mở dự án trong Android Studio, đồng bộ Gradle và nhấn **Run** trên thiết bị thật hoặc máy ảo có microphone.

### Lệnh biên dịch & chạy Unit Test (Windows PowerShell)

```powershell
# Biên dịch Kotlin debug
.\gradlew.bat :app:compileDebugKotlin --console=plain

# Chạy toàn bộ unit tests
.\gradlew.bat :app:testDebugUnitTest --console=plain
```
