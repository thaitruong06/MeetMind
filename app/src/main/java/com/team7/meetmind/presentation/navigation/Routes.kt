package com.team7.meetmind.presentation.navigation

object Routes {
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val FORGOT_PASSWORD = "forgot_password"

    const val HOME = "home"
    const val FOLDERS = "folders"
    const val CALENDAR = "calendar"
    const val SETTINGS = "settings"

    const val RECORDING = "recording"
    const val RECORDINGS = "recordings"
    const val SEARCH = "search"
    const val FLASHCARDS = "flashcards"

    const val FLASHCARD_DECK = "flashcards/{deckId}"
    fun flashcardDeck(deckId: Long) = "flashcards/$deckId"

    const val MEETING_DETAIL = "meeting_detail/{meetingId}"
    fun meetingDetail(meetingId: String) = "meeting_detail/$meetingId"

    /** Các màn hình dành cho người CHƯA đăng nhập. */
    val AUTH_ROUTES: Set<String> = setOf(LOGIN, REGISTER, FORGOT_PASSWORD)
}
