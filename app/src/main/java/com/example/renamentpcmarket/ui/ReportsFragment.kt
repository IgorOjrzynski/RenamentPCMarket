package com.example.renamentpcmarket.ui

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.renamentpcmarket.RefreshableScreen
import com.example.renamentpcmarket.ScreenHost
import com.example.renamentpcmarket.data.InventoryItem
import com.example.renamentpcmarket.data.SessionOption
import com.example.renamentpcmarket.databinding.FragmentReportsBinding
import com.example.renamentpcmarket.util.ExportUtil

class ReportsFragment : Fragment(), RefreshableScreen {

    private var _binding: FragmentReportsBinding? = null
    private val binding get() = _binding!!
    private val host get() = requireActivity() as ScreenHost
    private val differenceAdapter = InventoryAdapter(onClick = ::showDetails)
    private val departmentAdapter = DepartmentSummaryAdapter()
    private var sessionOptions: List<SessionOption> = emptyList()
    private var suspendSessionSelection = false

    private val exportXlsx =
        registerForActivityResult(
            ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
        ) { uri ->
            uri?.let(::handleXlsxExport)
        }

    private val exportCsv =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            uri?.let(::handleCsvExport)
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentReportsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.departmentSummaryList.layoutManager = LinearLayoutManager(requireContext())
        binding.departmentSummaryList.adapter = departmentAdapter
        binding.differenceList.layoutManager = LinearLayoutManager(requireContext())
        binding.differenceList.adapter = differenceAdapter

        binding.sessionSpinner.onItemSelectedListener = SimpleItemSelectedListener {
            if (suspendSessionSelection) return@SimpleItemSelectedListener
            val option = sessionOptions.getOrNull(binding.sessionSpinner.selectedItemPosition) ?: return@SimpleItemSelectedListener
            if (host.repository.getActiveSession().id != option.id) {
                host.repository.setActiveSession(option.id)
                refreshContent()
            }
        }
        binding.departmentSpinner.onItemSelectedListener = SimpleItemSelectedListener { refreshContent() }
        binding.exportXlsxButton.setOnClickListener { exportXlsx.launch("inwentaryzacja_wynik.xlsx") }
        binding.exportCsvButton.setOnClickListener { exportCsv.launch("inwentaryzacja_wynik.csv") }

        refreshContent()
    }

    override fun refreshContent() {
        val activeSession = host.repository.getSessionHeader()
        sessionOptions = host.repository.getSessionOptions()
        suspendSessionSelection = true
        binding.sessionSpinner.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            sessionOptions.map { it.label }
        )
        val activeIndex = sessionOptions.indexOfFirst { it.id == activeSession.id }.coerceAtLeast(0)
        binding.sessionSpinner.setSelection(activeIndex)
        suspendSessionSelection = false

        binding.sessionText.text =
            "${activeSession.inventoryLabel}\n" +
                "${activeSession.dayLabel}"

        val departments = listOf("Wszystkie działy") + host.repository.getDepartmentOptions()
        val currentDepartment = binding.departmentSpinner.selectedItem as? String
        binding.departmentSpinner.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            departments
        )
        currentDepartment?.let {
            val index = departments.indexOf(it)
            if (index >= 0) {
                binding.departmentSpinner.setSelection(index)
            }
        }

        val selectedDepartment = (binding.departmentSpinner.selectedItem as? String)
            ?.takeUnless { it == "Wszystkie działy" }
        val reports = host.repository.getReports(selectedDepartment)

        binding.overviewText.text =
            "Zakres raportu: ${reports.overview.activeSessionLabel}\n" +
                "Produkty w raporcie: ${reports.overview.importedProducts}\n" +
                "Działy: ${reports.overview.departments}\n" +
                "Wpisy liczenia: ${reports.overview.countEntries}\n" +
                "Suma policzonych sztuk: ${reports.overview.countedUnits}\n" +
                "Pozycje z niezgodnością: ${reports.overview.differingProducts}\n" +
                "Ruchy aktywnego dnia: ${reports.overview.movementRows}\n" +
                "Status: ${reports.overview.readinessText}"

        departmentAdapter.submit(reports.summaries)
        differenceAdapter.submit(reports.differenceItems)
        binding.departmentCount.text = "Podsumowania działów: ${reports.summaries.size}"
        binding.differenceCount.text =
            "Pozycje z niezgodnością: ${reports.differenceItems.size} • Niska pewność: ${reports.lowConfidenceItems.size}"
    }

    private fun showDetails(item: InventoryItem) {
        val details = host.repository.getItemDetails(item.ean) ?: return
        AlertDialog.Builder(requireContext())
            .setTitle("${details.item.ean} • ${details.item.displayName}")
            .setMessage(
                "Dział: ${details.item.displayDepartment}\n" +
                    "Stan na dzień inwentaryzacji: ${details.item.referenceQuantity ?: "-"}\n" +
                    "Stan spodziewany na wybrany dzień: ${details.item.expectedTodayQuantity ?: "-"}\n" +
                    "Policzone dziś: ${details.item.todayCountedQuantity ?: "-"}\n" +
                    "Policzone wcześniej: ${details.item.previousCountedQuantity ?: "-"}\n" +
                    "Policzone łącznie: ${details.item.totalCountedQuantity ?: "-"}\n" +
                    "Niezgodność: ${details.item.difference ?: "-"}\n" +
                    "Pewność: ${details.item.confidence.label}\n" +
                    "Formuła:\n${details.calculationFormula}\n\n" +
                    "Uwagi:\n${details.notes.joinToString("\n")}"
            )
            .setPositiveButton("Zamknij", null)
            .show()
    }

    private fun handleXlsxExport(uri: Uri) {
        try {
            ExportUtil.exportSessionResultXlsxToUri(requireContext(), host.repository, uri)
            Toast.makeText(requireContext(), "Zapisano plik XLSX", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Błąd eksportu XLSX: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun handleCsvExport(uri: Uri) {
        try {
            ExportUtil.exportSessionResultCsvToUri(requireContext(), host.repository, uri)
            Toast.makeText(requireContext(), "Zapisano plik CSV", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Błąd eksportu CSV: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
