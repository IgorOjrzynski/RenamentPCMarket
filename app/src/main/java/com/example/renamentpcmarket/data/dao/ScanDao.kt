package com.example.renamentpcmarket.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.renamentpcmarket.data.entity.ScanEntity

@Dao
interface ScanDao {

    @Insert
    fun insert(scan: ScanEntity): Long

    @Insert
    fun insertAll(scans: List<ScanEntity>)

    @Query("DELETE FROM scans WHERE id = :id")
    fun deleteById(id: Long)

    @Query("UPDATE scans SET quantity = :qty WHERE id = :id")
    fun updateQuantity(id: Long, qty: Int)

    @Query("SELECT * FROM scans WHERE id = :id LIMIT 1")
    fun getById(id: Long): ScanEntity?

    @Query("SELECT * FROM scans WHERE sessionId = :sessionId ORDER BY scannedAt DESC, id DESC LIMIT :limit")
    fun getRecentForSession(sessionId: Long, limit: Int): List<ScanEntity>

    @Query("SELECT * FROM scans WHERE sessionId = :sessionId ORDER BY scannedAt DESC, id DESC")
    fun getAllDescForSession(sessionId: Long): List<ScanEntity>

    @Query("SELECT * FROM scans WHERE sessionId = :sessionId")
    fun getAllForSession(sessionId: Long): List<ScanEntity>

    @Query("SELECT COUNT(*) FROM scans WHERE sessionId = :sessionId")
    fun countAllForSession(sessionId: Long): Int

    @Query("SELECT IFNULL(SUM(quantity), 0) FROM scans WHERE sessionId = :sessionId")
    fun totalQuantityForSession(sessionId: Long): Int

    @Query("DELETE FROM scans WHERE sessionId = :sessionId AND sourceType = :sourceType")
    fun deleteBySessionAndSourceType(sessionId: Long, sourceType: String)
}
