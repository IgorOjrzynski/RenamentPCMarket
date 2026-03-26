package com.example.renamentpcmarket.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.renamentpcmarket.data.DepartmentSummary
import com.example.renamentpcmarket.databinding.ItemDepartmentSummaryBinding
import com.example.renamentpcmarket.util.UiFormatters

class DepartmentSummaryAdapter : RecyclerView.Adapter<DepartmentSummaryAdapter.DepartmentViewHolder>() {

    private val items = mutableListOf<DepartmentSummary>()

    fun submit(data: List<DepartmentSummary>) {
        items.clear()
        items.addAll(data)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DepartmentViewHolder {
        val binding = ItemDepartmentSummaryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return DepartmentViewHolder(binding)
    }

    override fun onBindViewHolder(holder: DepartmentViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class DepartmentViewHolder(
        private val binding: ItemDepartmentSummaryBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: DepartmentSummary) {
            binding.departmentText.text = item.department
            binding.summaryText.text =
                "Produkty: ${item.productCount} • Wysoka pewność: ${item.highConfidenceCount} • Niska pewność: ${item.lowConfidenceCount}\n" +
                    "Stan bazowy: ${item.referenceTotal} • Policzono: ${item.countedTotal} • Niezgodność: ${UiFormatters.difference(item.differenceTotal)}"
        }
    }
}
