package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.ItemActiveLimitationBinding
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MyLocationService.ListOgrFakt1

// # Кодекс: обновляем прогресс каждой записи и сохраняем существующий порядок предупреждений.
internal class ActiveLimitationsAdapter :
    ListAdapter<ListOgrFakt1, ActiveLimitationsAdapter.Holder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemActiveLimitationBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    class Holder(private val binding: ItemActiveLimitationBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: ListOgrFakt1) = with(binding) {
            val context = root.context
            val section = context.getString(
                R.string.home_limitation_section, item.nachalo, item.piketNachalo, item.finish, item.piketFinish
            )
            limitationSpeed.text = context.getString(R.string.home_limitation_speed, item.speed)
            limitationSection.text = section
            limitationProgress.progress = item.progressPercent
            limitationProgress.contentDescription = context.getString(R.string.home_limitation_progress, item.speed, section)
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<ListOgrFakt1>() {
        override fun areItemsTheSame(oldItem: ListOgrFakt1, newItem: ListOgrFakt1): Boolean =
            oldItem.idService == newItem.idService

        override fun areContentsTheSame(oldItem: ListOgrFakt1, newItem: ListOgrFakt1): Boolean =
            oldItem == newItem
    }
}
