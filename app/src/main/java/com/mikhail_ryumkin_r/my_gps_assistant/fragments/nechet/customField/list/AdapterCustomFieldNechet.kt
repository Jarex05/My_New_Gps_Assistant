package com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.customField.list

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.navigation.findNavController
import androidx.recyclerview.widget.RecyclerView
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.applyWarningCardTextColor
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.ItemCustomFieldNechetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.customField.ListItemCustomFieldNechet
import com.mikhail_ryumkin_r.my_gps_assistant.db.customField.MyDbManagerCustomField
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.warningRouteLabel
import java.util.Locale

@Suppress("DEPRECATION")
class AdapterCustomFieldNechet(listMain: ArrayList<ListItemCustomFieldNechet>, listCustomFieldFragmentNechet: ListCustomFieldFragmentNechet) : RecyclerView.Adapter<AdapterCustomFieldNechet.MyViewHolder>() {
    private var listArray = listMain
    private var routeLabels = emptyMap<WarningRouteBinding?, String>()
    private var listCustomFieldFragment = listCustomFieldFragmentNechet

    class MyViewHolder(view: View, context: ListCustomFieldFragmentNechet) : RecyclerView.ViewHolder(view) {
        private val binding = ItemCustomFieldNechetBinding.bind(view)

        @SuppressLint("UseKtx")
        fun setData(item: ListItemCustomFieldNechet, routeLabel: String) = with(binding) {
            warningRouteLabel.text = routeLabel
            // # Кодекс: используем цифровой формат маршрутных отметок.
            kmStartItemCustomFieldNechet.text = String.format(Locale.ROOT, "%d", item.startNechetCustom)
            pkStartItemCustomFieldNechet.text = String.format(Locale.ROOT, "%d", item.picketStartNechetCustom)
            tvCustomFieldNechet.text = item.fieldNechetCustom

            idItemLayoutCustomFieldNechet.applyWarningCardTextColor()
            idItemLayoutCustomFieldNechet.onEditorClick(R.id.listCustomFieldFragmentNechet) {
                val action = ListCustomFieldFragmentNechetDirections.actionListCustomFieldFragmentNechetToUpdateCustomFieldFragmentNechet(item)
                idItemLayoutCustomFieldNechet.findNavController().navigate(action)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MyViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return MyViewHolder(inflater.inflate(R.layout.item_custom_field_nechet, parent, false), listCustomFieldFragment)
    }

    override fun getItemCount(): Int {
        return listArray.size
    }

    internal fun positionOf(rowId: Long): Int = listArray.indexOfFirst { it.idNechetCustom.toLong() == rowId }

    override fun onBindViewHolder(holder: MyViewHolder, position: Int) {
        val item = listArray[position]
        val label = routeLabels[item.warningRoute] ?: holder.itemView.context.warningRouteLabel(item.warningRoute, null)
        holder.setData(item, label)
    }

    @SuppressLint("NotifyDataSetChanged")
    fun updateCustomFieldNechet(
        listItems: List<ListItemCustomFieldNechet>,
        labels: Map<WarningRouteBinding?, String>,
    ) {
        routeLabels = labels
        listArray.clear()
        listArray.addAll(listItems)
        listArray.sortByDescending { it.picketStartNechetCustom }
        listArray.sortByDescending { it.startNechetCustom }
        notifyDataSetChanged()
    }

    fun removeItemCustomFieldNechet(pos: Int, dbManagerCustomField: MyDbManagerCustomField){
        if (pos !in listArray.indices) return
        dbManagerCustomField.deleteDbDataCustomFieldNechet(listArray[pos].idNechetCustom)
        listArray.removeAt(pos)
        notifyItemRemoved(pos)
    }
}