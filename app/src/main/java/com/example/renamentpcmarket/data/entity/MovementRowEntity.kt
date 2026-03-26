package com.example.renamentpcmarket.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "movement_rows",
    foreignKeys = [
        ForeignKey(
            entity = InventorySessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("sessionId"),
        Index("ean"),
        Index("movementDate")
    ]
)
data class MovementRowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val movementDate: String,
    val ean: String,
    val name: String?,
    val department: String?,
    val deliveryQty: Int,
    val saleQty: Int,
    val balanceQty: Int?,
    val inventoryMarker: String?,
    val sourceFile: String?
)
