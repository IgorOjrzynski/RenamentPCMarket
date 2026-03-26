package com.example.renamentpcmarket.util

import android.content.Context
import android.net.Uri
import com.example.renamentpcmarket.data.InventoryRepository
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.OutputStreamWriter
import java.io.PrintWriter

object ExportUtil {

    fun exportSessionResultXlsxToUri(
        context: Context,
        repository: InventoryRepository,
        uri: Uri
    ) {
        val session = repository.getSessionHeader()
        val rows = repository.getCatalogItems()

        context.contentResolver.openOutputStream(uri)?.use { output ->
            XSSFWorkbook().use { workbook ->
                val sheet = workbook.createSheet("Inwentaryzacja")
                val header = sheet.createRow(0)
                val headers = listOf(
                    "EAN",
                    "Nazwa",
                    "Ilość",
                    "Niezgodność"
                )
                headers.forEachIndexed { index, value ->
                    header.createCell(index).setCellValue(value)
                }

                val meta = sheet.createRow(1)
                meta.createCell(0).setCellValue("Zakres")
                meta.createCell(1).setCellValue("${session.targetDate} / ${session.countDate}")

                rows.forEachIndexed { index, item ->
                    val row = sheet.createRow(index + 3)
                    row.createCell(0).setCellValue(item.ean)
                    row.createCell(1).setCellValue(item.displayName)
                    row.createCell(2).setCellValue(item.totalCountedQuantity?.toString().orEmpty())
                    row.createCell(3).setCellValue(item.difference?.toString().orEmpty())
                }

                headers.indices.forEach(sheet::autoSizeColumn)
                workbook.write(output)
            }
        } ?: error("Nie można otworzyć strumienia zapisu")
    }

    fun exportSessionResultCsvToUri(
        context: Context,
        repository: InventoryRepository,
        uri: Uri
    ) {
        val session = repository.getSessionHeader()
        val rows = repository.getCatalogItems()

        context.contentResolver.openOutputStream(uri)?.use { os ->
            PrintWriter(OutputStreamWriter(os, Charsets.UTF_8)).use { out ->
                out.println("ZAKRES;${session.targetDate};${session.countDate}")
                out.println("EAN;NAZWA;ILOSC;NIEZGODNOSC")
                rows.forEach { item ->
                    out.println(
                        listOf(
                            item.ean,
                            item.displayName,
                            item.totalCountedQuantity ?: "",
                            item.difference ?: ""
                        ).joinToString(";")
                    )
                }
            }
        } ?: error("Nie można otworzyć strumienia zapisu")
    }
}
