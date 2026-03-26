package com.example.renamentpcmarket.ui

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.example.renamentpcmarket.RefreshableScreen
import com.example.renamentpcmarket.ScreenHost
import com.example.renamentpcmarket.data.FileImportType
import com.example.renamentpcmarket.data.ImportFieldRole
import com.example.renamentpcmarket.data.SessionOption
import com.example.renamentpcmarket.databinding.FragmentImportBinding
import com.example.renamentpcmarket.util.ColumnMapping
import com.example.renamentpcmarket.util.ExcelImporter
import com.example.renamentpcmarket.util.ImportPreview

class ImportFragment : Fragment(), RefreshableScreen {

    private var _binding: FragmentImportBinding? = null
    private val binding get() = _binding!!
    private val host get() = requireActivity() as ScreenHost
    private val previewCache = mutableMapOf<FileImportType, PendingImportPreview>()
    private var pendingType: FileImportType? = null
    private var sessionOptions: List<SessionOption> = emptyList()
    private var suspendSessionSelection = false

    private val pickExcel =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val type = pendingType ?: return@registerForActivityResult
            uri?.let { handlePickedFile(type, it) }
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentImportBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.sessionSpinner.onItemSelectedListener = SimpleItemSelectedListener {
            if (suspendSessionSelection) return@SimpleItemSelectedListener
            val index = binding.sessionSpinner.selectedItemPosition
            val option = sessionOptions.getOrNull(index) ?: return@SimpleItemSelectedListener
            if (host.repository.getActiveSession().id != option.id) {
                host.repository.setActiveSession(option.id)
                refreshContent()
            }
        }

        binding.createSessionButton.setOnClickListener { createCountDay() }
        binding.toggleFreezeButton.setOnClickListener { toggleFreezeForActiveSession() }
        binding.clearDatabaseButton.setOnClickListener { confirmDatabaseClear() }

        binding.referencePickButton.setOnClickListener { pickFile(FileImportType.REFERENCE_SNAPSHOT) }
        binding.currentPickButton.setOnClickListener { pickFile(FileImportType.DAY_START_SNAPSHOT) }
        binding.countPickButton.setOnClickListener { pickFile(FileImportType.DAY_END_SNAPSHOT) }
        binding.movementsPickButton.setOnClickListener { pickFile(FileImportType.MOVEMENTS) }

        binding.referenceMapButton.setOnClickListener { openMappingDialog(FileImportType.REFERENCE_SNAPSHOT) }
        binding.currentMapButton.setOnClickListener { openMappingDialog(FileImportType.DAY_START_SNAPSHOT) }
        binding.countMapButton.setOnClickListener { openMappingDialog(FileImportType.DAY_END_SNAPSHOT) }
        binding.movementsMapButton.setOnClickListener { openMappingDialog(FileImportType.MOVEMENTS) }

        refreshContent()
    }

    override fun refreshContent() {
        val activeSession = host.repository.getSessionHeader()
        val summary = host.repository.getImportSummary()

        sessionOptions = host.repository.getSessionOptions()
        suspendSessionSelection = true
        binding.sessionSpinner.adapter = spinnerAdapter(sessionOptions.map { it.label })
        val activeIndex = sessionOptions.indexOfFirst { it.id == activeSession.id }.coerceAtLeast(0)
        binding.sessionSpinner.setSelection(activeIndex)
        suspendSessionSelection = false

        binding.sessionNameInput.setText(activeSession.name)
        binding.targetDateInput.setText(activeSession.targetDate.takeIf { activeSession.isTargetDateConfigured }.orEmpty())
        binding.countDateInput.setText(activeSession.countDate.takeIf { activeSession.isCountDateConfigured }.orEmpty())

        binding.sessionMetaText.text =
            "Data bazowa inwentaryzacji: ${activeSession.displayTargetDate}\n" +
                "Aktywny dzień liczenia: ${activeSession.displayCountDate}\n" +
                "Model pracy: jedna inwentaryzacja bazowa + kolejne dni liczenia"
        binding.sessionFreezeText.text =
            if (activeSession.isScanDataFrozen) {
                "Zeskanowane dane tego dnia są zamrożone. Dodawanie, edycja i usuwanie wpisów jest zablokowane."
            } else {
                "Zeskanowane dane tego dnia są otwarte. Możesz dalej dopisywać i poprawiać wpisy."
            }
        binding.toggleFreezeButton.text = if (activeSession.isScanDataFrozen) "Odmroź liczenia" else "Zamroź liczenia"

        binding.sessionStatusText.text =
            "Stan bazowy: ${summary.referenceRows} wierszy, ${summary.referenceDistinctEans} EAN\n" +
                "Stan na początek dnia: ${summary.dayStartRows} wierszy, ${summary.dayStartDistinctEans} EAN\n" +
                "Stan na koniec dnia: ${summary.dayEndRows} wierszy, ${summary.dayEndDistinctEans} EAN\n" +
                "Ruchy: ${summary.movementRows} wierszy, ${summary.movementDistinctEans} EAN, zakres: ${summary.movementDateRange}\n" +
                "Liczenia dziś: ${summary.countTodayRows} wpisów, ${summary.countTodayDistinctEans} EAN\n" +
                "Liczenia wcześniej: ${summary.countEarlierRows} wpisów, ${summary.countEarlierDistinctEans} EAN\n" +
                "Gotowość: ${if (summary.readyForCalculation) "TAK" else "NIE"}\n" +
                summary.notes.joinToString("\n")

        bindCardStatus(
            type = FileImportType.REFERENCE_SNAPSHOT,
            statusText = binding.referenceStatusText,
            previewText = binding.referencePreviewText,
            importedText = "Zaimportowano ${summary.referenceRows} wierszy (${summary.referenceDistinctEans} EAN). Plik: ${summary.referenceFile ?: "-"}"
        )
        bindCardStatus(
            type = FileImportType.DAY_START_SNAPSHOT,
            statusText = binding.currentStatusText,
            previewText = binding.currentPreviewText,
            importedText = "Zaimportowano ${summary.dayStartRows} wierszy (${summary.dayStartDistinctEans} EAN). Plik: ${summary.dayStartFile ?: "-"}"
        )
        bindCardStatus(
            type = FileImportType.DAY_END_SNAPSHOT,
            statusText = binding.countStatusText,
            previewText = binding.countPreviewText,
            importedText = "Zaimportowano ${summary.dayEndRows} wierszy (${summary.dayEndDistinctEans} EAN). Plik: ${summary.dayEndFile ?: "-"}"
        )
        bindCardStatus(
            type = FileImportType.MOVEMENTS,
            statusText = binding.movementsStatusText,
            previewText = binding.movementsPreviewText,
            importedText = "Zaimportowano ${summary.movementRows} wierszy (${summary.movementDistinctEans} EAN). Plik: ${summary.movementFile ?: "-"}"
        )
    }

    private fun createCountDay() {
        val name = binding.sessionNameInput.text?.toString().orEmpty()
        val targetDate = binding.targetDateInput.text?.toString().orEmpty()
        val countDate = binding.countDateInput.text?.toString().orEmpty()

        try {
            host.repository.createSession(
                name = name,
                targetDate = targetDate,
                countDate = countDate
            )
            previewCache.clear()
            Toast.makeText(requireContext(), "Dodano dzień liczenia", Toast.LENGTH_LONG).show()
            refreshContent()
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Nie udało się zapisać dnia liczenia: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun toggleFreezeForActiveSession() {
        val session = host.repository.getSessionHeader()
        val freezeTarget = !session.isScanDataFrozen
        AlertDialog.Builder(requireContext())
            .setTitle(if (freezeTarget) "Zamrozić wpisy liczenia?" else "Odmrozić wpisy liczenia?")
            .setMessage(
                if (freezeTarget) {
                    "Nowe skany oraz edycja i usuwanie dotychczasowych wpisów dla tego dnia zostaną zablokowane."
                } else {
                    "Dla tego dnia ponownie będzie można dopisywać i poprawiać wpisy liczenia."
                }
            )
            .setPositiveButton(if (freezeTarget) "Zamroź" else "Odmroź") { _, _ ->
                host.repository.setScanDataFrozen(session.id, freezeTarget)
                refreshContent()
                Toast.makeText(
                    requireContext(),
                    if (freezeTarget) "Dane liczenia zamrożone." else "Dane liczenia odblokowane.",
                    Toast.LENGTH_LONG
                ).show()
            }
            .setNegativeButton("Anuluj", null)
            .show()
    }

    private fun confirmDatabaseClear() {
        AlertDialog.Builder(requireContext())
            .setTitle("Wyczyścić bazę?")
            .setMessage("To usunie wszystkie sesje, importy, ruchy i wpisy liczenia zapisane w aplikacji.")
            .setPositiveButton("Wyczyść") { _, _ ->
                previewCache.clear()
                host.repository.clearDatabase()
                refreshContent()
                Toast.makeText(requireContext(), "Baza została wyczyszczona.", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Anuluj", null)
            .show()
    }

    private fun pickFile(type: FileImportType) {
        pendingType = type
        pickExcel.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
    }

    private fun handlePickedFile(type: FileImportType, uri: Uri) {
        try {
            val preview = ExcelImporter.preview(requireContext(), uri, type)
            previewCache[type] = PendingImportPreview(uri = uri, preview = preview)
            refreshContent()
            Toast.makeText(
                requireContext(),
                "Załadowano podgląd pliku ${preview.sourceFileName}. Możesz teraz zmapować kolumny.",
                Toast.LENGTH_LONG
            ).show()
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Nie udało się odczytać pliku: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun openMappingDialog(type: FileImportType) {
        val pending = previewCache[type]
        if (pending == null) {
            Toast.makeText(requireContext(), "Najpierw wybierz plik dla sekcji ${type.summaryLabel.lowercase()}.", Toast.LENGTH_LONG).show()
            return
        }

        val options = listOf("(pomijaj)") + pending.preview.columnLabels
        val container = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 24, 32, 24)
        }

        val intro = TextView(requireContext()).apply {
            text = buildString {
                append("Plik: ${pending.preview.sourceFileName}\n")
                append("Arkusz: ${pending.preview.sheetName}\n")
                append("Podgląd:\n")
                append(formatPreview(pending.preview))
            }
        }
        container.addView(intro)

        val spinnerByRole = linkedMapOf<ImportFieldRole, Spinner>()
        pending.preview.type.roles.forEach { role ->
            container.addView(TextView(requireContext()).apply {
                text = role.label + if (role.optional) " (opcjonalne)" else ""
                setPadding(0, 24, 0, 8)
            })
            val spinner = Spinner(requireContext()).apply {
                adapter = spinnerAdapter(options)
                val suggested = pending.preview.suggestedAssignments[role]
                setSelection((suggested ?: -1) + 1)
            }
            spinnerByRole[role] = spinner
            container.addView(spinner)
        }

        val scrollView = ScrollView(requireContext()).apply {
            addView(container)
        }

        val dialog = AlertDialog.Builder(requireContext())
            .setTitle("Mapowanie kolumn: ${pending.preview.type.label}")
            .setView(scrollView)
            .setNegativeButton("Anuluj", null)
            .setPositiveButton("Importuj", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val assignments = spinnerByRole.mapValues { (_, spinner) ->
                    (spinner.selectedItemPosition - 1).takeIf { it >= 0 }
                }
                val missingRequired = pending.preview.type.roles
                    .filterNot { it.optional }
                    .filter { assignments[it] == null }
                if (missingRequired.isNotEmpty()) {
                    Toast.makeText(
                        requireContext(),
                        "Brakuje mapowania: ${missingRequired.joinToString { it.label }}",
                        Toast.LENGTH_LONG
                    ).show()
                    return@setOnClickListener
                }

                val mapping = ColumnMapping(
                    sheetName = pending.preview.sheetName,
                    headerRowIndex = pending.preview.headerRowIndex,
                    dataStartRow = pending.preview.dataStartRow,
                    assignments = assignments
                )
                performImport(pending, mapping)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun performImport(pending: PendingImportPreview, mapping: ColumnMapping) {
        try {
            val result = ExcelImporter.import(
                context = requireContext(),
                uri = pending.uri,
                repository = host.repository,
                session = host.repository.getActiveSession(),
                preview = pending.preview,
                mapping = mapping
            )
            previewCache.remove(pending.preview.type)
            Toast.makeText(
                requireContext(),
                "Zaimportowano ${result.importedRows} wierszy, pominięto ${result.skippedRows}.",
                Toast.LENGTH_LONG
            ).show()
            refreshContent()
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Import nieudany: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun bindCardStatus(
        type: FileImportType,
        statusText: TextView,
        previewText: TextView,
        importedText: String
    ) {
        val preview = previewCache[type]?.preview
        statusText.text = importedText
        previewText.text = if (preview != null) {
            "Podgląd w pamięci dla ${preview.sourceFileName}:\n${formatPreview(preview)}"
        } else {
            "Brak wczytanego podglądu. Wybierz plik, aby sprawdzić nagłówki i uruchomić mapowanie."
        }
    }

    private fun formatPreview(preview: ImportPreview): String =
        buildString {
            if (preview.warnings.isNotEmpty()) {
                append(preview.warnings.joinToString("\n"))
                append("\n\n")
            }
            preview.sampleRows.forEachIndexed { index, row ->
                val line = row.mapIndexedNotNull { columnIndex, value ->
                    value.takeUnless { it.isBlank() }?.let {
                        "${preview.columnLabels.getOrElse(columnIndex) { "Kolumna ${columnIndex + 1}" }}=$it"
                    }
                }.joinToString(" | ")
                append("Wiersz ${index + 1}: ${line.ifBlank { "-" }}")
                if (index < preview.sampleRows.lastIndex) append("\n")
            }
        }

    private fun spinnerAdapter(items: List<String>): ArrayAdapter<String> =
        ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, items)

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private data class PendingImportPreview(
        val uri: Uri,
        val preview: ImportPreview
    )
}
