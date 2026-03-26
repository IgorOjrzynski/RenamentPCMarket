package com.example.renamentpcmarket.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.renamentpcmarket.data.entity.ProductEntity

@Dao
interface ProductDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(list: List<ProductEntity>)

    @Query("SELECT * FROM products WHERE ean = :ean")
    fun getByEan(ean: String): ProductEntity?

    @Query(
        """
        SELECT * FROM products
        ORDER BY
            CASE
                WHEN department IS NULL OR TRIM(department) = '' THEN 1
                ELSE 0
            END,
            department COLLATE NOCASE,
            name COLLATE NOCASE,
            ean
        """
    )
    fun getAll(): List<ProductEntity>
}
