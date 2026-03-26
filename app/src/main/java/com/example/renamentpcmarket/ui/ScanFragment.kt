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
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.renamentpcmarket.RefreshableScreen
import com.example.renamentpcmarket.ScreenHost
import com.example.renamentpcmarket.data.CountHistoryItem
import com.example.renamentpcmarket.data.SessionOption
import com.example.renamentpcmarket.databinding.FragmentScanBinding
import com.example.renamentpcmarket.util.EanValidator
import com.example.renamentpcmarket.util.UiFormatters

class ScanFragment : Fragment(), RefreshableScreen {

    private var _binding: FragmentScanBinding? = null
    private val binding get() = _binding!!
    private val host get() = requireActivity() as ScreenHost
    private val adapter by lazy {
        ScanHistoryAdapter(
            onEdit = ::editScan,
            onDelete = ::deleteScan
        )
    }
    private var sessionOptions: List<SessionOption> = emptyList()
    private var suspendSessionSelection = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentScanBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recentList.layoutManager = LinearLayoutManager(requireContext())
        binding.recentList.adapter = adapter

        binding.sessionSpinner.onItemSelectedListener = SimpleItemSelectedListener {
            if (suspendSessionSelection) return@SimpleItemSelectedListener
            val option = sessionOptions.getOrNull(binding.sessionSpinner.selectedItemPosition) ?: return@SimpleItemSelectedListener
            if (host.repository.getActiveSession().id != option.id) {
                host.repository.setActiveSession(option.id)
                refreshContent()
            }
        }

        binding.eanInput.requestFocus()
        binding.eanInput.setOnEditorActionListener { _, _, _ ->
            handleEanScan()
            true
        }
        binding.qtyInput.setOnEditorActionListener { _, _, _ ->
            saveScan()
            true
        }
        binding.saveButton.setOnClickListener { saveScan() }
        binding.clearButton.setOnClickListener { clearInputs() }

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
        val currentIndex = sessionOptions.indexOfFirst { it.id == activeSession.id }.coerceAtLeast(0)
        binding.sessionSpinner.setSelection(currentIndex)
        suspendSessionSelection = false

        binding.sessionMetaText.text =
            "Data bazowa inwentaryzacji: ${activeSession.displayTargetDate}\n" +
                "Aktywny dzień liczenia: ${activeSession.displayCountDate}\n" +
                "Status wpisów: ${if (activeSession.isScanDataFrozen) "zamrożone" else "otwarte"}"
        binding.qtyInput.isEnabled = !activeSession.isScanDataFrozen
        binding.saveButton.isEnabled = !activeSession.isScanDataFrozen

        val items = host.repository.getRecentHistory(limit = 8)
        adapter.submit(items)
        binding.recentCount.text = "Ostatnie wpisy dla inwentaryzacji: ${items.size}"
    }

    private fun handleEanScan() {
        val ean = binding.eanInput.text?.toString()?.trim().orEmpty()
        if (!EanValidator.isValid(ean)) {
            binding.infoText.text = "Nieprawidłowy EAN. Obsługiwane są kody EAN-8 i EAN-13."
            binding.eanInput.text?.clear()
            binding.eanInput.requestFocus()
            return
        }

        val lookup = host.repository.getScanLookup(ean)
        binding.infoText.text =
            "EAN: $ean\n" +
                "Produkt: ${lookup.name}\n" +
                "Dział: ${lookup.department}\n" +
                "Stan na dzień inwentaryzacji: ${UiFormatters.quantityOrDash(lookup.referenceQuantity)}\n" +
                "Stan spodziewany na wybrany dzień: ${UiFormatters.quantityOrDash(lookup.expectedTodayQuantity)}\n" +
                "Stan na początek dnia: ${UiFormatters.quantityOrDash(lookup.dayStartQuantity)}\n" +
                "Stan na koniec dnia: ${UiFormatters.quantityOrDash(lookup.dayEndQuantity)}\n" +
                "Policzone dziś: ${UiFormatters.quantityOrDash(lookup.todayCountedQuantity)} " +
                "(${lookup.countedTodayEntries} wpisów)\n" +
                "Policzone wcześniej: ${UiFormatters.quantityOrDash(lookup.previousCountedQuantity)} " +
                "(${lookup.countedEarlierEntries} wpisów)\n" +
                "Policzono łącznie: ${UiFormatters.quantityOrDash(lookup.totalCountedQuantity)}"
        binding.qtyInput.requestFocus()
    }

    private fun saveScan() {
        val ean = binding.eanInput.text?.toString()?.trim().orEmpty()
        val qty = binding.qtyInput.text?.toString()?.trim()?.toIntOrNull()

        if (!EanValidator.isValid(ean)) {
            binding.infoText.text = "Najpierw zeskanuj poprawny EAN."
            binding.eanInput.requestFocus()
            return
        }

        if (qty == null) {
            binding.infoText.text = "Podaj ilość do zapisania."
            binding.qtyInput.requestFocus()
            return
        }

        try {
            host.repository.insertScan(ean, qty)
            val lookup = host.repository.getScanLookup(ean)
            binding.infoText.text =
                "Zapisano wpis dla $ean.\n" +
                    "Policzone dziś: ${UiFormatters.quantityOrDash(lookup.todayCountedQuantity)}\n" +
                    "Policzone łącznie: ${UiFormatters.quantityOrDash(lookup.totalCountedQuantity)}"
            clearInputs()
            refreshContent()
        } catch (e: Exception) {
            binding.infoText.text = e.message ?: "Nie udało się zapisać wpisu."
        }
    }

    private fun clearInputs() {
        binding.eanInput.text?.clear()
        binding.qtyInput.text?.clear()
        binding.eanInput.requestFocus()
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
            .setTitle("Usunąć wpis?")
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
