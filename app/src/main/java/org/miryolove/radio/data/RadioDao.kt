package org.miryolove.radio.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RadioDao {
    @Query("SELECT * FROM RadioStation ORDER BY id")
    fun observeAll(): Flow<List<RadioStation>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(stations: List<RadioStation>): List<Long>

    @Delete
    suspend fun delete(station: RadioStation)
}
