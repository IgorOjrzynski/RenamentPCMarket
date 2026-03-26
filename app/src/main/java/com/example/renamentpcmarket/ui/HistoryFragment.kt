package com.example.renamentpcmarket.ui

import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.renamentpcmarket.RefreshableScreen
import com.example.renamentpcmarket.ScreenHost
import com.example.renamentpcmarket.data.CountHistoryItem
import com.example.renamentpcmarket.databinding.FragmentHistoryBinding

class HistoryFragment : Fragment(), RefreshableScreen {

    private var _binding: FragmentHistoryBinding? = null
    private val binding get() = _binding!!
    private val host get() = requireActivity() as ScreenHost
    private val adapter by lazy {
        ScanHistoryAdapter(
            onEdit = ::editScan,
            onDelete = ::deleteScan
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHistoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.historyList.layoutManager = LinearLayoutManager(requireContext())
        binding.historyList.adapter = adapter

        binding.searchInput.doAfterTextChanged { refreshContent() }
        binding.departmentSpinner.onItemSelectedListener = SimpleItemSelectedListener { refreshContent() }

        refreshContent()
    }

    override fun refreshContent() {
        val activeSession = host.repository.getSessionHeader()
        binding.sessionText.text =
            "${activeSession.inventoryLabel}\n" +
                "${activeSession.dayLabel}\n" +
                "Historia pokazuje wszystkie liczenia zapisane do tego dnia włącznie."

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
        val items = host.repository.getHistory(
            query = binding.searchInput.text?.toString().orEmpty(),
            department = selectedDepartment
        )
        adapter.submit(items)
        binding.summaryText.text = "Wiersze historii: ${items.size}"
    }

    private fun editScan(item: CountHistoryItem) {
        val input = EditText(requireContext()).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED
            setText(item.quantity.toString())
        }

        AlertDialog.Builder(requireContext())
            .setTitle("Popraw ilość")
            .setMessage("${item.ean} • ${item.productName}\nDzień liczenia: ${item.countDate}")
            .setView(input)
            .setPositiveButton("Zapisz") { _, _ ->
                val quantity = input.text.toString().toIntOrNull()
                if (quantity == null) {
                    Toast.makeText(requireContext(), "Nieprawidłowa ilość", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                try {
                    host.repository.updateScan(item.id, quantity)
                    refreshContent()
                } catch (e: Exception) {
                    Toast.makeText(requireContext(), e.message ?: "Nie udało się zapisać zmian.", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Anuluj", null)
            .show()
    }

    private fun deleteScan(item: CountHistoryItem) {
        AlertDialog.Builder(requireContext())
            .setTitle("Usunąć wpis liczenia?")
            .setMessage("${item.ean} • ${item.quantity} szt.\nDzień liczenia: ${item.countDate}")
            .setPositiveButton("Usuń") { _, _ ->
                try {
                    host.repository.deleteScan(item.id)
                    refreshContent()
                } catch (e: Exception) {
                    Toast.makeText(requireContext(), e.message ?: "Nie udało się usunąć wpisu.", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Anuluj", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
