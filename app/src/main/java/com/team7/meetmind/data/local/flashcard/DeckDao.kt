package com.team7.meetmind.data.local.flashcard

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DeckDao {
    @Query("SELECT * FROM decks ORDER BY createdAt DESC") fun observeAll(): Flow<List<DeckEntity>>
    @Query("SELECT * FROM decks WHERE id = :id") suspend fun getById(id: Long): DeckEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(deck: DeckEntity): Long
    @Update suspend fun update(deck: DeckEntity): Int
    @Delete suspend fun delete(deck: DeckEntity): Int
    @Query("DELETE FROM decks WHERE id = :id") suspend fun deleteById(id: Long): Int
}
