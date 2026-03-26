package com.example.renamentpcmarket.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.renamentpcmarket.data.entity.InventorySessionEntity

@Dao
interface SessionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(session: InventorySessionEntity): Long

    @Query("SELECT * FROM inventory_sessions ORDER BY createdAt DESC, id DESC")
    fun getAll(): List<InventorySessionEntity>

    @Query("SELECT * FROM inventory_sessions WHERE isActive = 1 ORDER BY createdAt DESC, id DESC LIMIT 1")
    fun getActive(): InventorySessionEntity?

    @Query("SELECT * FROM inventory_sessions WHERE id = :id LIMIT 1")
    fun getById(id: Long): InventorySessionEntity?

    @Query("UPDATE inventory_sessions SET isActive = CASE WHEN id = :id THEN 1 ELSE 0 END")
    fun setActive(id: Long)

    @Query("UPDATE inventory_sessions SET isScanDataFrozen = :isFrozen WHERE id = :id")
    fun updateScanFreeze(id: Long, isFrozen: Boolean)
}
