package com.example.renamentpcmarket.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "inventory_sessions")
data class InventorySessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val targetDate: String,
    val countDate: String,
    val mode: String,
    val countSourcePreference: String,
    val inventoryMarkerMode: String,
    val createdAt: Long,
    val isActive: Boolean,
    val isScanDataFrozen: Boolean,
    val isTargetDateConfigured: Boolean,
    val isCountDateConfigured: Boolean
)
