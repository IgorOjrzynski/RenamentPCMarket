package com.example.renamentpcmarket.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.renamentpcmarket.data.entity.SnapshotRowEntity

@Dao
interface SnapshotDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(rows: List<SnapshotRowEntity>)

    @Query("SELECT * FROM snapshot_rows WHERE sessionId = :sessionId AND sourceType = :sourceType")
    fun getBySessionAndType(sessionId: Long, sourceType: String): List<SnapshotRowEntity>

    @Query("DELETE FROM snapshot_rows WHERE sessionId = :sessionId AND sourceType = :sourceType")
    fun deleteBySessionAndType(sessionId: Long, sourceType: String)
}
