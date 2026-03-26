package com.example.renamentpcmarket.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.example.renamentpcmarket.AppScreen
import com.example.renamentpcmarket.RefreshableScreen
import com.example.renamentpcmarket.ScreenHost
import com.example.renamentpcmarket.databinding.FragmentDashboardBinding

class DashboardFragment : Fragment(), RefreshableScreen {

    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!
    private val host get() = requireActivity() as ScreenHost

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.importButton.setOnClickListener { host.openScreen(AppScreen.IMPORT) }
        binding.scanButton.setOnClickListener { host.openScreen(AppScreen.SCAN) }
        binding.catalogButton.setOnClickListener { host.openScreen(AppScreen.CATALOG) }
        binding.historyButton.setOnClickListener { host.openScreen(AppScreen.HISTORY) }
        binding.reportsButton.setOnClickListener { host.openScreen(AppScreen.REPORTS) }
        refreshContent()
    }

    override fun refreshContent() {
        val summary = host.repository.getDashboardSummary()
        binding.productsValue.text = summary.importedProducts.toString()
        binding.departmentsValue.text = summary.departments.toString()
        binding.scansValue.text = summary.countEntries.toString()
        binding.unitsValue.text = summary.countedUnits.toString()
        binding.differencesValue.text = summary.differingProducts.toString()
        binding.statusText.text =
            "Aktywny zakres: ${summary.activeSessionLabel}\n" +
                "Produkty w inwentaryzacji: ${summary.importedProducts}\n" +
                "Wpisy liczenia: ${summary.countEntries}\n" +
                "Status liczenia: ${if (summary.isScanDataFrozen) "zamrożone" else "otwarte"}\n" +
                "Status przygotowania: ${summary.readinessText}"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
