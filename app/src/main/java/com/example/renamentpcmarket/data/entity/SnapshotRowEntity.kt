package com.example.renamentpcmarket.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "snapshot_rows",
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
        Index(value = ["sessionId", "sourceType"])
    ]
)
data class SnapshotRowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val sourceType: String,
    val ean: String,
    val name: String?,
    val department: String?,
    val quantity: Int,
    val sourceFile: String?
)
