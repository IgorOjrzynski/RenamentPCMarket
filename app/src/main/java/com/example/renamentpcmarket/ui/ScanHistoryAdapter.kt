package com.example.renamentpcmarket.ui

import android.view.View
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.renamentpcmarket.data.CountHistoryItem
import com.example.renamentpcmarket.databinding.ItemScanHistoryBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ScanHistoryAdapter(
    private val onEdit: (CountHistoryItem) -> Unit,
    private val onDelete: (CountHistoryItem) -> Unit
) : RecyclerView.Adapter<ScanHistoryAdapter.ScanHistoryViewHolder>() {

    private val items = mutableListOf<CountHistoryItem>()
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

    fun submit(data: List<CountHistoryItem>) {
        items.clear()
        items.addAll(data)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ScanHistoryViewHolder {
        val binding = ItemScanHistoryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ScanHistoryViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ScanHistoryViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ScanHistoryViewHolder(
        private val binding: ItemScanHistoryBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: CountHistoryItem) {
            binding.titleText.text = "${item.ean} • ${item.productName}"
            binding.detailText.text =
                "Dział: ${item.department}\n" +
                    "Dzień liczenia: ${item.countDate}${if (item.isCurrentDay) " • dziś" else " • wcześniej"}\n" +
                    "Ilość: ${item.quantity} • Suma dla EAN: ${item.totalForEan}\n" +
                    "Źródło: ${item.sourceType.label}\n" +
                    "Status wpisu: ${if (item.isFrozen) "zamrożone" else "edytowalne"}"
            binding.dateText.text = dateFormat.format(Date(item.scannedAt))
            binding.editButton.setOnClickListener { onEdit(item) }
            binding.deleteButton.setOnClickListener { onDelete(item) }
            binding.editButton.visibility = if (item.isFrozen) View.GONE else View.VISIBLE
            binding.deleteButton.visibility = if (item.isFrozen) View.GONE else View.VISIBLE
        }
    }
}
