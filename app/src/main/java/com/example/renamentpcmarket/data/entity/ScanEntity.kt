package com.example.renamentpcmarket.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "scans")
data class ScanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val ean: String,
    val quantity: Int,
    val scannedAt: Long,
    val sourceType: String,
    val sourceFile: String?,
    val name: String?,
    val department: String?
)
