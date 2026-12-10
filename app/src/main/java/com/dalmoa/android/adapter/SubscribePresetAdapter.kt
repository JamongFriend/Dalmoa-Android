package com.dalmoa.android.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.dalmoa.android.databinding.ItemSubscribePresetBinding
import com.dalmoa.android.model.SubCategory
import com.dalmoa.android.model.SubscribePreset
import com.dalmoa.android.model.Term
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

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

        with(holder.binding) {
            tvPresetName.text = item.name
            tvPresetInfo.text = item.toInfoText()
            root.setOnClickListener { onItemClick(item) }
        }
    }

    override fun getItemCount(): Int = presets.size

    fun updateData(newData: List<SubscribePreset>) {
        this.presets = newData
        notifyDataSetChanged()
    }
}

// 예: "OTT · 13,500원 / 월", "AI · $20 / 월" (기타 카테고리는 세부 태그를 대신 표시)
internal fun SubscribePreset.toInfoText(): String {
    val decimalFormat = DecimalFormat("#,###.##", DecimalFormatSymbols(Locale.KOREA))
    val categoryLabel = if (subCategory == SubCategory.ETC && !customCategoryTag.isNullOrEmpty()) {
        customCategoryTag
    } else {
        subCategory.displayName
    }
    val termSuffix = when (term) {
        Term.WEEK -> " / 주"
        Term.MONTH -> " / 월"
        Term.YEAR -> " / 년"
    }
    val priceText = if (currency == "USD") {
        "$${decimalFormat.format(price)}"
    } else {
        "${decimalFormat.format(price)}원"
    }
    return "$categoryLabel · $priceText$termSuffix"
}
