package com.example.renamentpcmarket.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.renamentpcmarket.data.FileImportType
import com.example.renamentpcmarket.data.ImportFieldRole
import com.example.renamentpcmarket.data.InventoryRepository
import com.example.renamentpcmarket.data.SnapshotSourceType
import com.example.renamentpcmarket.data.entity.InventorySessionEntity
import com.example.renamentpcmarket.data.entity.MovementRowEntity
import com.example.renamentpcmarket.data.entity.SnapshotRowEntity
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.CellType
import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.DateUtil
import org.apache.poi.ss.usermodel.Row
import org.apache.poi.ss.usermodel.Sheet
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

data class ColumnMapping(
    val sheetName: String,
    val headerRowIndex: Int,
    val dataStartRow: Int,
    val assignments: Map<ImportFieldRole, Int?>
) {
    fun columnIndex(role: ImportFieldRole): Int? = assignments[role]
}

data class ImportPreview(
    val type: FileImportType,
    val sourceFileName: String,
    val sheetName: String,
    val headerRowIndex: Int,
    val dataStartRow: Int,
    val columnLabels: List<String>,
    val sampleRows: List<List<String>>,
    val suggestedAssignments: Map<ImportFieldRole, Int?>,
    val warnings: List<String>
)

data class ImportExecutionResult(
    val importedRows: Int,
    val skippedRows: Int,
    val fileName: String,
    val warnings: List<String>
)

object ExcelImporter {

    private val outputDateFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val acceptedDateFormats = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("d.M.yyyy"),
        DateTimeFormatter.ofPattern("dd.MM.yyyy"),
        DateTimeFormatter.ofPattern("d-MM-yyyy"),
        DateTimeFormatter.ofPattern("dd-MM-yyyy")
    )

    fun preview(
        context: Context,
        uri: Uri,
        type: FileImportType
    ): ImportPreview {
        val fileName = resolveDisplayName(context, uri)
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Nie można otworzyć pliku" }
            XSSFWorkbook(input).use { workbook ->
                val analysis = analyzeWorkbook(workbook, type)
                val warnings = mutableListOf<String>()
                type.roles.filterNot { it.optional }.forEach { role ->
                    if (analysis.assignments[role] == null) {
                        warnings += "Nie wykryto kolumny: ${role.label}"
                    }
                }
                return ImportPreview(
                    type = type,
                    sourceFileName = fileName,
                    sheetName = analysis.sheet.sheetName,
                    headerRowIndex = analysis.headerRowIndex,
                    dataStartRow = analysis.headerRowIndex + 1,
                    columnLabels = analysis.columnLabels,
                    sampleRows = analysis.sampleRows,
                    suggestedAssignments = analysis.assignments,
                    warnings = warnings
                )
            }
        }
    }

    fun import(
        context: Context,
        uri: Uri,
        repository: InventoryRepository,
        session: InventorySessionEntity,
        preview: ImportPreview,
        mapping: ColumnMapping
    ): ImportExecutionResult {
        val fileName = resolveDisplayName(context, uri)
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Nie można otworzyć pliku" }
            XSSFWorkbook(input).use { workbook ->
                val sheet = workbook.getSheet(mapping.sheetName) ?: workbook.getSheetAt(0)
                return when (preview.type) {
                    FileImportType.REFERENCE_SNAPSHOT -> importSnapshot(
                        sheet = sheet,
                        session = session,
                        repository = repository,
                        mapping = mapping,
                        fileName = fileName,
                        snapshotType = SnapshotSourceType.REFERENCE
                    )

                    FileImportType.DAY_START_SNAPSHOT -> importSnapshot(
                        sheet = sheet,
                        session = session,
                        repository = repository,
                        mapping = mapping,
                        fileName = fileName,
                        snapshotType = SnapshotSourceType.DAY_START
                    )

                    FileImportType.DAY_END_SNAPSHOT -> importSnapshot(
                        sheet = sheet,
                        session = session,
                        repository = repository,
                        mapping = mapping,
                        fileName = fileName,
                        snapshotType = SnapshotSourceType.DAY_END
                    )

                    FileImportType.MOVEMENTS -> importMovements(
                        sheet = sheet,
                        session = session,
                        repository = repository,
                        mapping = mapping,
                        fileName = fileName
                    )
                }
            }
        }
    }

    private fun importSnapshot(
        sheet: Sheet,
        session: InventorySessionEntity,
        repository: InventoryRepository,
        mapping: ColumnMapping,
        fileName: String,
        snapshotType: SnapshotSourceType
    ): ImportExecutionResult {
        val rows = mutableListOf<SnapshotRowEntity>()
        var skipped = 0

        for (index in mapping.dataStartRow..sheet.lastRowNum) {
            val row = sheet.getRow(index) ?: continue
            val ean = row.getText(mapping.columnIndex(ImportFieldRole.EAN)).sanitizeCode()
            if (ean.isBlank()) {
                skipped++
                continue
            }

            rows += SnapshotRowEntity(
                sessionId = session.id,
                sourceType = snapshotType.name,
                ean = ean,
                name = row.getText(mapping.columnIndex(ImportFieldRole.NAME)).ifBlank { null },
                department = row.getText(mapping.columnIndex(ImportFieldRole.DEPARTMENT)).ifBlank { null },
                quantity = row.getInt(mapping.columnIndex(ImportFieldRole.QUANTITY)) ?: 0,
                sourceFile = fileName
            )
        }

        repository.replaceSnapshots(session.id, snapshotType, rows)
        return ImportExecutionResult(
            importedRows = rows.size,
            skippedRows = skipped,
            fileName = fileName,
            warnings = emptyList()
        )
    }

    private fun importMovements(
        sheet: Sheet,
        session: InventorySessionEntity,
        repository: InventoryRepository,
        mapping: ColumnMapping,
        fileName: String
    ): ImportExecutionResult {
        val rows = mutableListOf<MovementRowEntity>()
        var skipped = 0

        for (index in mapping.dataStartRow..sheet.lastRowNum) {
            val row = sheet.getRow(index) ?: continue
            val ean = row.getText(mapping.columnIndex(ImportFieldRole.EAN)).sanitizeCode()
            val date = row.getDate(mapping.columnIndex(ImportFieldRole.DATE))
            if (ean.isBlank() || date == null) {
                skipped++
                continue
            }

            rows += MovementRowEntity(
                sessionId = session.id,
                movementDate = date,
                ean = ean,
                name = row.getText(mapping.columnIndex(ImportFieldRole.NAME)).ifBlank { null },
                department = row.getText(mapping.columnIndex(ImportFieldRole.DEPARTMENT)).ifBlank { null },
                deliveryQty = row.getInt(mapping.columnIndex(ImportFieldRole.DELIVERY_QUANTITY)) ?: 0,
                saleQty = row.getInt(mapping.columnIndex(ImportFieldRole.SALE_QUANTITY)) ?: 0,
                balanceQty = row.getInt(mapping.columnIndex(ImportFieldRole.BALANCE_QUANTITY)),
                inventoryMarker = row.getText(mapping.columnIndex(ImportFieldRole.INVENTORY_MARKER)).ifBlank { null },
                sourceFile = fileName
            )
        }

        repository.replaceMovements(session.id, rows)
        return ImportExecutionResult(
            importedRows = rows.size,
            skippedRows = skipped,
            fileName = fileName,
            warnings = emptyList()
        )
    }

    private fun analyzeWorkbook(workbook: XSSFWorkbook, type: FileImportType): SheetAnalysis {
        val candidates = (0 until workbook.numberOfSheets).map { workbook.getSheetAt(it) }
        val analyses = candidates.map { sheet ->
            analyzeSheet(sheet, type)
        }
        return analyses.maxByOrNull { it.score } ?: analyzeSheet(workbook.getSheetAt(0), type)
    }

    private fun analyzeSheet(sheet: Sheet, type: FileImportType): SheetAnalysis {
        var bestHeaderIndex = 0
        var bestAssignments: Map<ImportFieldRole, Int?> = emptyMap()
        var bestScore = Int.MIN_VALUE

        for (rowIndex in 0..minOf(sheet.lastRowNum, 8)) {
            val row = sheet.getRow(rowIndex) ?: continue
            val labels = buildColumnLabels(row)
            val assignments = detectAssignments(labels, type)
            val score = assignments.count { it.value != null } * 10 + row.countNonBlankCells()
            if (score > bestScore) {
                bestScore = score
                bestHeaderIndex = rowIndex
                bestAssignments = assignments
            }
        }

        val headerRow = sheet.getRow(bestHeaderIndex)
        val columnLabels = if (headerRow != null && headerRow.lastCellNum > 0) {
            buildColumnLabels(headerRow)
        } else {
            buildDefaultColumnLabels(sheet)
        }

        val sampleRows = buildSampleRows(sheet, bestHeaderIndex + 1, columnLabels.size)
        return SheetAnalysis(
            sheet = sheet,
            headerRowIndex = bestHeaderIndex,
            columnLabels = columnLabels,
            sampleRows = sampleRows,
            assignments = bestAssignments.ifEmpty { detectAssignments(columnLabels, type) },
            score = bestScore
        )
    }

    private fun buildColumnLabels(row: Row): List<String> {
        val width = maxOf(row.lastCellNum.toInt(), 1)
        return (0 until width).map { index ->
            val label = row.getCell(index)?.let(::formatCell).orEmpty().trim()
            val columnLetter = excelColumn(index)
            if (label.isBlank()) columnLetter else "$columnLetter: $label"
        }
    }

    private fun buildDefaultColumnLabels(sheet: Sheet): List<String> {
        val maxColumns = (0..minOf(sheet.lastRowNum, 5))
            .mapNotNull(sheet::getRow)
            .maxOfOrNull { maxOf(it.lastCellNum.toInt(), 0) }
            ?: 1
        return (0 until maxColumns).map(::excelColumn)
    }

    private fun buildSampleRows(sheet: Sheet, dataStartRow: Int, columnCount: Int): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        for (rowIndex in dataStartRow..sheet.lastRowNum) {
            val row = sheet.getRow(rowIndex) ?: continue
            val values = (0 until columnCount).map { index -> row.getText(index) }
            if (values.all { it.isBlank() }) continue
            rows += values
            if (rows.size >= 5) break
        }
        return rows
    }

    private fun detectAssignments(
        columnLabels: List<String>,
        type: FileImportType
    ): Map<ImportFieldRole, Int?> {
        val normalized = columnLabels.map(::normalize)
        return type.roles.associateWith { role ->
            normalized.indexOfFirst { header ->
                when (role) {
                    ImportFieldRole.EAN -> header.contains("ean") || header.contains("kod kresk") || header == "kod" || header.endsWith(": kod")
                    ImportFieldRole.NAME -> header.contains("nazwa") || header.contains("towar") || header.contains("produkt")
                    ImportFieldRole.DEPARTMENT -> header.contains("asort") || header.contains("dzial") || header.contains("depart") || header.contains("sekcja") || header.contains("grupa")
                    ImportFieldRole.QUANTITY -> header.contains("ilosc") && !header.contains("zak") && !header.contains("sprzed") ||
                        header.contains("ilość") && !header.contains("zak") && !header.contains("sprzed") ||
                        header == "stan" || header.contains("zapas ilosciowy")
                    ImportFieldRole.DATE -> header.contains("data")
                    ImportFieldRole.DELIVERY_QUANTITY -> header.contains("zak") || header.contains("dostaw")
                    ImportFieldRole.SALE_QUANTITY -> header.contains("sprzed")
                    ImportFieldRole.BALANCE_QUANTITY -> header.contains("zapas ilosciowy") || header.contains("saldo") || header == "stan"
                    ImportFieldRole.INVENTORY_MARKER -> header.contains("inwent") || header.contains("reman") || header.contains("spis") || header.contains("korekt")
                }
            }.takeIf { it >= 0 }
        }
    }

    private fun Row.getText(index: Int?): String {
        if (index == null || index < 0) return ""
        return getCell(index)?.let(::formatCell).orEmpty().trim()
    }

    private fun Row.getInt(index: Int?): Int? {
        if (index == null || index < 0) return null
        val cell = getCell(index) ?: return null
        return when (cell.cellType) {
            CellType.NUMERIC -> cell.numericCellValue.toInt()
            CellType.STRING -> cell.stringCellValue.trim()
                .replace(" ", "")
                .replace(",", ".")
                .toDoubleOrNull()
                ?.toInt()

            else -> formatCell(cell)
                .replace(" ", "")
                .replace(",", ".")
                .toDoubleOrNull()
                ?.toInt()
        }
    }

    private fun Row.getDate(index: Int?): String? {
        if (index == null || index < 0) return null
        val cell = getCell(index) ?: return null
        if (cell.cellType == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return Instant.ofEpochMilli(cell.dateCellValue.time)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .format(outputDateFormatter)
        }
        val raw = formatCell(cell).trim()
        acceptedDateFormats.forEach { formatter ->
            try {
                return LocalDate.parse(raw, formatter).format(outputDateFormatter)
            } catch (_: DateTimeParseException) {
            }
        }
        return null
    }

    private fun formatCell(cell: Cell): String = dataFormatter.formatCellValue(cell)

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                return cursor.getString(0) ?: "import.xlsx"
            }
        }
        return uri.lastPathSegment ?: "import.xlsx"
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace("\\p{M}+".toRegex(), "")
            .lowercase()
            .trim()

    private fun String.sanitizeCode(): String =
        trim()
            .replace(".0", "")
            .replace(" ", "")

    private fun Row.countNonBlankCells(): Int =
        (0 until lastCellNum).count { getText(it).isNotBlank() }

    private fun excelColumn(index: Int): String {
        var current = index
        val result = StringBuilder()
        do {
            result.append(('A'.code + current % 26).toChar())
            current = current / 26 - 1
        } while (current >= 0)
        return result.reverse().toString()
    }

    private val dataFormatter = DataFormatter()

    private data class SheetAnalysis(
        val sheet: Sheet,
        val headerRowIndex: Int,
        val columnLabels: List<String>,
        val sampleRows: List<List<String>>,
        val assignments: Map<ImportFieldRole, Int?>,
        val score: Int
    )
}
