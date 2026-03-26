package com.example.renamentpcmarket.data

enum class SessionMode(val label: String) {
    BACKWARD("Dzień liczony po dacie inwentaryzacji"),
    FORWARD("Dzień liczony przed datą inwentaryzacji");

    companion object {
        fun labels(): List<String> = entries.map { it.label }
    }
}

enum class CountSourcePreference(val label: String) {
    APP_ONLY("Liczenie z aplikacji"),
    FILE_ONLY("Import z pliku"),
    BOTH("Oba źródła");

    companion object {
        fun labels(): List<String> = entries.map { it.label }
    }
}

enum class InventoryMarkerMode(val label: String) {
    IGNORE("Pomiń w ruchach"),
    CORRECTION("Traktuj jako korektę"),
    CHECKPOINT("Traktuj jako punkt kontrolny");

    companion object {
        fun labels(): List<String> = entries.map { it.label }
    }
}

enum class CountEntrySourceType(val label: String) {
    APP("Aplikacja"),
    FILE("Plik")
}

enum class SnapshotSourceType(val label: String) {
    REFERENCE("Stan na dzień inwentaryzacji"),
    DAY_START("Stan na początek dnia liczenia"),
    DAY_END("Stan na koniec dnia liczenia")
}

enum class FileImportType(
    val label: String,
    val summaryLabel: String,
    val roles: List<ImportFieldRole>
) {
    REFERENCE_SNAPSHOT(
        label = "Stan na dzień inwentaryzacji",
        summaryLabel = "Stan bazowy",
        roles = listOf(
            ImportFieldRole.EAN,
            ImportFieldRole.NAME,
            ImportFieldRole.DEPARTMENT,
            ImportFieldRole.QUANTITY
        )
    ),
    DAY_START_SNAPSHOT(
        label = "Stan na początek dnia liczenia",
        summaryLabel = "Początek dnia",
        roles = listOf(
            ImportFieldRole.EAN,
            ImportFieldRole.NAME,
            ImportFieldRole.DEPARTMENT,
            ImportFieldRole.QUANTITY
        )
    ),
    DAY_END_SNAPSHOT(
        label = "Stan na koniec dnia liczenia",
        summaryLabel = "Koniec dnia",
        roles = listOf(
            ImportFieldRole.EAN,
            ImportFieldRole.NAME,
            ImportFieldRole.DEPARTMENT,
            ImportFieldRole.QUANTITY
        )
    ),
    MOVEMENTS(
        label = "Ruchy od dnia inwentaryzacji",
        summaryLabel = "Ruchy",
        roles = listOf(
            ImportFieldRole.DATE,
            ImportFieldRole.EAN,
            ImportFieldRole.NAME,
            ImportFieldRole.DEPARTMENT,
            ImportFieldRole.DELIVERY_QUANTITY,
            ImportFieldRole.SALE_QUANTITY,
            ImportFieldRole.BALANCE_QUANTITY,
            ImportFieldRole.INVENTORY_MARKER
        )
    )
}

enum class ImportFieldRole(
    val label: String,
    val optional: Boolean
) {
    EAN("EAN / kod", optional = false),
    NAME("Nazwa", optional = true),
    DEPARTMENT("Dział", optional = true),
    QUANTITY("Ilość", optional = false),
    DATE("Data", optional = false),
    DELIVERY_QUANTITY("Ilość dostawy", optional = true),
    SALE_QUANTITY("Ilość sprzedaży", optional = true),
    BALANCE_QUANTITY("Stan / zapas", optional = true),
    INVENTORY_MARKER("Oznaczenie inwentaryzacji", optional = true)
}

enum class ConfidenceLevel(val label: String) {
    HIGH("Wysoka"),
    MEDIUM("Średnia"),
    LOW("Niska")
}

enum class InventoryStatusFilter(val label: String) {
    ALL("Wszystkie"),
    DIFFERENCES("Tylko niezgodności"),
    SURPLUS("Nadwyżki"),
    SHORTAGE("Niedobory"),
    COUNTED_TODAY("Liczone dziś"),
    COUNTED_EARLIER("Liczone wcześniej"),
    NO_REFERENCE("Brak stanu bazowego"),
    NOT_COUNTED("Niepoliczone");

    companion object {
        fun labels(): List<String> = entries.map { it.label }

        fun fromLabel(label: String): InventoryStatusFilter =
            entries.firstOrNull { it.label == label } ?: ALL
    }
}

data class SessionOption(
    val id: Long,
    val label: String
)

data class SessionHeader(
    val id: Long,
    val name: String,
    val targetDate: String,
    val countDate: String,
    val isScanDataFrozen: Boolean,
    val isTargetDateConfigured: Boolean,
    val isCountDateConfigured: Boolean
) {
    val displayTargetDate: String
        get() = if (isTargetDateConfigured) targetDate else "ustaw ręcznie"

    val displayCountDate: String
        get() = if (isCountDateConfigured) countDate else "ustaw ręcznie"

    val inventoryLabel: String
        get() = "Inwentaryzacja: $displayTargetDate"

    val dayLabel: String
        get() = "Dzień liczenia: $displayCountDate"
}

data class DashboardSummary(
    val activeSessionLabel: String,
    val importedProducts: Int,
    val departments: Int,
    val countEntries: Int,
    val countedUnits: Int,
    val differingProducts: Int,
    val movementRows: Int,
    val readinessText: String,
    val isScanDataFrozen: Boolean
)

data class ImportSummary(
    val session: SessionHeader?,
    val referenceRows: Int,
    val referenceDistinctEans: Int,
    val referenceFile: String?,
    val dayStartRows: Int,
    val dayStartDistinctEans: Int,
    val dayStartFile: String?,
    val dayEndRows: Int,
    val dayEndDistinctEans: Int,
    val dayEndFile: String?,
    val movementRows: Int,
    val movementDistinctEans: Int,
    val movementFile: String?,
    val movementDateRange: String,
    val countTodayRows: Int,
    val countTodayDistinctEans: Int,
    val countEarlierRows: Int,
    val countEarlierDistinctEans: Int,
    val readyForCalculation: Boolean,
    val notes: List<String>
)

data class DepartmentSummary(
    val department: String,
    val productCount: Int,
    val referenceTotal: Int,
    val countedTotal: Int,
    val differenceTotal: Int,
    val highConfidenceCount: Int,
    val lowConfidenceCount: Int
)

data class InventoryItem(
    val ean: String,
    val name: String?,
    val department: String?,
    val referenceQuantity: Int?,
    val expectedTodayQuantity: Int?,
    val totalCountedQuantity: Int?,
    val todayCountedQuantity: Int?,
    val previousCountedQuantity: Int?,
    val dayStartQuantity: Int?,
    val dayEndQuantity: Int?,
    val deliveries: Int,
    val sales: Int,
    val difference: Int?,
    val confidence: ConfidenceLevel,
    val countedTodayEntries: Int,
    val countedEarlierEntries: Int,
    val note: String
) {
    val displayName: String
        get() = name?.takeUnless { it.isBlank() } ?: "Produkt nierozpoznany"

    val displayDepartment: String
        get() = department?.takeUnless { it.isBlank() } ?: "Bez działu"

    val statusLabel: String
        get() = when {
            referenceQuantity == null -> "Brak stanu bazowego"
            totalCountedQuantity == null -> "Niepoliczone"
            difference == 0 -> "Zgodne"
            difference != null && difference > 0 -> "Nadwyżka"
            difference != null && difference < 0 -> "Niedobór"
            countedTodayEntries > 0 -> "Liczone dziś"
            countedEarlierEntries > 0 -> "Liczone wcześniej"
            else -> "Do sprawdzenia"
        }
}

data class ReportsData(
    val overview: DashboardSummary,
    val summaries: List<DepartmentSummary>,
    val differenceItems: List<InventoryItem>,
    val lowConfidenceItems: List<InventoryItem>
)

data class CountHistoryItem(
    val id: Long,
    val sessionId: Long,
    val sessionName: String,
    val countDate: String,
    val ean: String,
    val productName: String,
    val department: String,
    val quantity: Int,
    val totalForEan: Int,
    val sourceType: CountEntrySourceType,
    val scannedAt: Long,
    val isCurrentDay: Boolean,
    val isFrozen: Boolean
)

data class InventoryItemDetails(
    val item: InventoryItem,
    val inventoryLabel: String,
    val todayCountEntries: Int,
    val earlierCountEntries: Int,
    val movementLines: List<String>,
    val calculationFormula: String,
    val notes: List<String>
)

data class ScanLookup(
    val ean: String,
    val name: String,
    val department: String,
    val referenceQuantity: Int?,
    val expectedTodayQuantity: Int?,
    val totalCountedQuantity: Int?,
    val todayCountedQuantity: Int?,
    val previousCountedQuantity: Int?,
    val dayStartQuantity: Int?,
    val dayEndQuantity: Int?,
    val countedTodayEntries: Int,
    val countedEarlierEntries: Int
)
