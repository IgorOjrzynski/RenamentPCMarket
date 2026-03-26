package com.example.renamentpcmarket.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.renamentpcmarket.data.ConfidenceLevel
import com.example.renamentpcmarket.data.InventoryItem
import com.example.renamentpcmarket.databinding.ItemInventoryBinding
import com.example.renamentpcmarket.util.UiFormatters

class InventoryAdapter(
    private val onClick: (InventoryItem) -> Unit = {}
) : RecyclerView.Adapter<InventoryAdapter.InventoryViewHolder>() {

    private val items = mutableListOf<InventoryItem>()

    fun submit(data: List<InventoryItem>) {
        items.clear()
        items.addAll(data)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): InventoryViewHolder {
        val binding = ItemInventoryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return InventoryViewHolder(binding)
    }

    override fun onBindViewHolder(holder: InventoryViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class InventoryViewHolder(
        private val binding: ItemInventoryBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: InventoryItem) {
            binding.nameText.text = item.displayName
            binding.metaText.text = "${item.ean} • ${item.displayDepartment}"
            binding.statesText.text =
                "Na dzień inwentaryzacji: ${UiFormatters.quantityOrDash(item.referenceQuantity)} | " +
                    "Spodziewane dziś: ${UiFormatters.quantityOrDash(item.expectedTodayQuantity)} | " +
                    "Policzono łącznie: ${UiFormatters.quantityOrDash(item.totalCountedQuantity)}"
            binding.totalsText.text =
                "Dziś: ${UiFormatters.quantityOrDash(item.todayCountedQuantity)} | " +
                    "Wcześniej: ${UiFormatters.quantityOrDash(item.previousCountedQuantity)} | " +
                    "Niezgodność: ${UiFormatters.difference(item.difference)}"
            binding.statusText.text = "${item.statusLabel} • ${item.confidence.label}"
            binding.statusText.setTextColor(
                when (item.confidence) {
                    ConfidenceLevel.HIGH -> binding.root.context.getColor(com.example.renamentpcmarket.R.color.brand_green_dark)
                    ConfidenceLevel.MEDIUM -> binding.root.context.getColor(com.example.renamentpcmarket.R.color.brand_ink)
                    ConfidenceLevel.LOW -> binding.root.context.getColor(com.example.renamentpcmarket.R.color.brand_alert)
                }
            )
            binding.root.setOnClickListener { onClick(item) }
        }
    }
}
