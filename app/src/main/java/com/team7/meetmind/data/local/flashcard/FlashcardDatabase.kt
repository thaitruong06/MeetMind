package com.team7.meetmind.data.local.flashcard

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [DeckEntity::class, CardEntity::class], version = 1, exportSchema = false)
abstract class FlashcardDatabase : RoomDatabase() {
    abstract fun deckDao(): DeckDao
    abstract fun cardDao(): CardDao
}
