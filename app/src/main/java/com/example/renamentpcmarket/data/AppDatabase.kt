package com.example.renamentpcmarket.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.renamentpcmarket.data.dao.MovementDao
import com.example.renamentpcmarket.data.dao.ProductDao
import com.example.renamentpcmarket.data.dao.ScanDao
import com.example.renamentpcmarket.data.dao.SessionDao
import com.example.renamentpcmarket.data.dao.SnapshotDao
import com.example.renamentpcmarket.data.entity.InventorySessionEntity
import com.example.renamentpcmarket.data.entity.MovementRowEntity
import com.example.renamentpcmarket.data.entity.ProductEntity
import com.example.renamentpcmarket.data.entity.ScanEntity
import com.example.renamentpcmarket.data.entity.SnapshotRowEntity

@Database(
    entities = [
        ProductEntity::class,
        ScanEntity::class,
        InventorySessionEntity::class,
        SnapshotRowEntity::class,
        MovementRowEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun productDao(): ProductDao
    abstract fun scanDao(): ScanDao
    abstract fun sessionDao(): SessionDao
    abstract fun snapshotDao(): SnapshotDao
    abstract fun movementDao(): MovementDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE products ADD COLUMN department TEXT")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS inventory_sessions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        targetDate TEXT NOT NULL,
                        countDate TEXT NOT NULL,
                        mode TEXT NOT NULL,
                        countSourcePreference TEXT NOT NULL,
                        inventoryMarkerMode TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        isActive INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS snapshot_rows (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        sessionId INTEGER NOT NULL,
                        sourceType TEXT NOT NULL,
                        ean TEXT NOT NULL,
                        name TEXT,
                        department TEXT,
                        quantity INTEGER NOT NULL,
                        sourceFile TEXT,
                        FOREIGN KEY(sessionId) REFERENCES inventory_sessions(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_snapshot_rows_sessionId ON snapshot_rows(sessionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_snapshot_rows_ean ON snapshot_rows(ean)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_snapshot_rows_sessionId_sourceType ON snapshot_rows(sessionId, sourceType)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS movement_rows (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        sessionId INTEGER NOT NULL,
                        movementDate TEXT NOT NULL,
                        ean TEXT NOT NULL,
                        name TEXT,
                        department TEXT,
                        deliveryQty INTEGER NOT NULL,
                        saleQty INTEGER NOT NULL,
                        balanceQty INTEGER,
                        inventoryMarker TEXT,
                        sourceFile TEXT,
                        FOREIGN KEY(sessionId) REFERENCES inventory_sessions(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_movement_rows_sessionId ON movement_rows(sessionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_movement_rows_ean ON movement_rows(ean)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_movement_rows_movementDate ON movement_rows(movementDate)")

                db.execSQL("ALTER TABLE scans ADD COLUMN sessionId INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE scans ADD COLUMN sourceType TEXT NOT NULL DEFAULT 'APP'")
                db.execSQL("ALTER TABLE scans ADD COLUMN sourceFile TEXT")
                db.execSQL("ALTER TABLE scans ADD COLUMN name TEXT")
                db.execSQL("ALTER TABLE scans ADD COLUMN department TEXT")

                db.execSQL(
                    """
                    INSERT INTO inventory_sessions (
                        id, name, targetDate, countDate, mode, countSourcePreference, inventoryMarkerMode, createdAt, isActive
                    ) VALUES (
                        1,
                        'Migracja z wcześniejszej wersji',
                        '2025-12-31',
                        '2025-12-31',
                        'BACKWARD',
                        'BOTH',
                        'IGNORE',
                        strftime('%s','now') * 1000,
                        1
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO snapshot_rows (sessionId, sourceType, ean, name, department, quantity, sourceFile)
                    SELECT 1, 'REFERENCE', ean, name, department, state31, 'legacy-products'
                    FROM products
                    WHERE state31 IS NOT NULL
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO snapshot_rows (sessionId, sourceType, ean, name, department, quantity, sourceFile)
                    SELECT 1, 'CURRENT', ean, name, department, stateBeforeScan, 'legacy-products'
                    FROM products
                    WHERE stateBeforeScan IS NOT NULL
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE inventory_sessions ADD COLUMN isScanDataFrozen INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE inventory_sessions ADD COLUMN isTargetDateConfigured INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE inventory_sessions ADD COLUMN isCountDateConfigured INTEGER NOT NULL DEFAULT 1")
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "inventory.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .allowMainThreadQueries()
                .build()
    }
}
