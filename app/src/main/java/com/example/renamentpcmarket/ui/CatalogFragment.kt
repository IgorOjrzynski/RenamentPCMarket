package com.example.renamentpcmarket.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.renamentpcmarket.RefreshableScreen
import com.example.renamentpcmarket.ScreenHost
import com.example.renamentpcmarket.data.InventoryStatusFilter
import com.example.renamentpcmarket.databinding.FragmentCatalogBinding

class CatalogFragment : Fragment(), RefreshableScreen {

    private var _binding: FragmentCatalogBinding? = null
    private val binding get() = _binding!!
    private val host get() = requireActivity() as ScreenHost
    private val adapter = InventoryAdapter(onClick = ::showDetails)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCatalogBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.catalogList.layoutManager = LinearLayoutManager(requireContext())
        binding.catalogList.adapter = adapter

        binding.statusSpinner.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            InventoryStatusFilter.labels()
        )

        binding.searchInput.doAfterTextChanged { refreshContent() }
        binding.departmentSpinner.onItemSelectedListener = SimpleItemSelectedListener { refreshContent() }
        binding.statusSpinner.onItemSelectedListener = SimpleItemSelectedListener { refreshContent() }

        refreshContent()
    }

    override fun refreshContent() {
        val activeSession = host.repository.getSessionHeader()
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
        val status = InventoryStatusFilter.fromLabel(
            binding.statusSpinner.selectedItem as? String ?: InventoryStatusFilter.ALL.label
        )
        val items = host.repository.getCatalogItems(
            query = binding.searchInput.text?.toString().orEmpty(),
            department = selectedDepartment,
            status = status
        )
        adapter.submit(items)
        binding.summaryText.text = "Widoczne pozycje: ${items.size}"
    }

    private fun showDetails(item: com.example.renamentpcmarket.data.InventoryItem) {
        val details = host.repository.getItemDetails(item.ean) ?: return
        AlertDialog.Builder(requireContext())
            .setTitle("${details.item.ean} • ${details.item.displayName}")
            .setMessage(
                "Inwentaryzacja: ${details.inventoryLabel}\n" +
                    "Dział: ${details.item.displayDepartment}\n" +
                    "Stan na dzień inwentaryzacji: ${details.item.referenceQuantity ?: "-"}\n" +
                    "Stan spodziewany na wybrany dzień: ${details.item.expectedTodayQuantity ?: "-"}\n" +
                    "Stan na początek dnia: ${details.item.dayStartQuantity ?: "-"}\n" +
                    "Stan na koniec dnia: ${details.item.dayEndQuantity ?: "-"}\n" +
                    "Policzone dziś: ${details.item.todayCountedQuantity ?: "-"} (${details.todayCountEntries} wpisów)\n" +
                    "Policzone wcześniej: ${details.item.previousCountedQuantity ?: "-"} (${details.earlierCountEntries} wpisów)\n" +
                    "Policzone łącznie: ${details.item.totalCountedQuantity ?: "-"}\n" +
                    "Ruchy: dostawy ${details.item.deliveries}, sprzedaż ${details.item.sales}\n" +
                    "Niezgodność: ${details.item.difference ?: "-"}\n" +
                    "Pewność: ${details.item.confidence.label}\n" +
                    "Formuła:\n${details.calculationFormula}\n\n" +
                    "Uwagi:\n${details.notes.joinToString("\n")}\n\n" +
                    "Ruchy:\n${details.movementLines.takeIf { it.isNotEmpty() }?.joinToString("\n") ?: "Brak zaimportowanych ruchów dla aktywnego dnia."}"
            )
            .setPositiveButton("Zamknij", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
