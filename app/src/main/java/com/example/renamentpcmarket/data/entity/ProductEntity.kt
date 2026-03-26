package com.example.renamentpcmarket.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "products")
data class ProductEntity(
    @PrimaryKey val ean: String,
    val name: String?,
    val department: String?,
    val state31: Int?,
    val stateBeforeScan: Int?
)
