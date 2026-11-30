package com.team7.meetmind.data.local.flashcard

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CardDao {
    @Query("SELECT * FROM cards WHERE deckId = :deckId ORDER BY id") fun observeByDeck(deckId: Long): Flow<List<CardEntity>>
    @Query("SELECT * FROM cards WHERE id = :id") suspend fun getById(id: Long): CardEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(card: CardEntity): Long
    @Update suspend fun update(card: CardEntity): Int
    @Query("DELETE FROM cards WHERE id = :id") suspend fun deleteById(id: Long): Int
    @Query("DELETE FROM cards WHERE deckId = :deckId") suspend fun deleteByDeck(deckId: Long): Int
}
