package com.example.renamentpcmarket.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.renamentpcmarket.data.entity.MovementRowEntity

@Dao
interface MovementDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(rows: List<MovementRowEntity>)

    @Query("SELECT * FROM movement_rows WHERE sessionId = :sessionId ORDER BY movementDate ASC, id ASC")
    fun getBySession(sessionId: Long): List<MovementRowEntity>

    @Query("DELETE FROM movement_rows WHERE sessionId = :sessionId")
    fun deleteBySession(sessionId: Long)
}
