package com.dalmoa.android.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.dalmoa.android.databinding.ItemSubscribePresetBinding
import com.dalmoa.android.model.SubCategory
import com.dalmoa.android.model.SubscribePreset
import com.dalmoa.android.model.Term
import java.text.DecimalFormat

class SubscribePresetAdapter(
    private var presets: List<SubscribePreset>,
    private val onItemClick: (SubscribePreset) -> Unit
) : RecyclerView.Adapter<SubscribePresetAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemSubscribePresetBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemSubscribePresetBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = presets[position]
        val decimalFormat = DecimalFormat("#,###.##")

        with(holder.binding) {
            tvPresetName.text = item.name
            val categoryLabel = if (item.subCategory == SubCategory.ETC && !item.customCategoryTag.isNullOrEmpty()) {
                item.customCategoryTag
            } else {
                item.subCategory.displayName
            }
            val termSuffix = when (item.term) {
                Term.WEEK -> " / 주"
                Term.MONTH -> " / 월"
                Term.YEAR -> " / 년"
            }
            val priceText = if (item.currency == "USD") {
                "$${decimalFormat.format(item.price)}"
            } else {
                "${decimalFormat.format(item.price)}원"
            }
            tvPresetInfo.text = "${categoryLabel} · ${priceText}${termSuffix}"

            root.setOnClickListener { onItemClick(item) }
        }
    }

    override fun getItemCount(): Int = presets.size

    fun updateData(newData: List<SubscribePreset>) {
        this.presets = newData
        notifyDataSetChanged()
    }
}
