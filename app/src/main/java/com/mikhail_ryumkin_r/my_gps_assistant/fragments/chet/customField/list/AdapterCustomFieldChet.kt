package com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.customField.list

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.navigation.findNavController
import androidx.recyclerview.widget.RecyclerView
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.applyWarningCardTextColor
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.ItemCustomFieldChetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.customField.ListItemCustomFieldChet
import com.mikhail_ryumkin_r.my_gps_assistant.db.customField.MyDbManagerCustomField
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.warningRouteLabel
import java.util.Locale

@Suppress("DEPRECATION")
class AdapterCustomFieldChet(listMain: ArrayList<ListItemCustomFieldChet>, listCustomFieldFragmentChet: ListCustomFieldFragmentChet) : RecyclerView.Adapter<AdapterCustomFieldChet.MyViewHolder>() {
    private var listArray = listMain
    private var routeLabels = emptyMap<WarningRouteBinding?, String>()
    private var listCustomFieldFragment = listCustomFieldFragmentChet

    class MyViewHolder(view: View, context: ListCustomFieldFragmentChet) : RecyclerView.ViewHolder(view) {
        private val binding = ItemCustomFieldChetBinding.bind(view)

        @SuppressLint("UseKtx")
        fun setData(item: ListItemCustomFieldChet, routeLabel: String) = with(binding) {
            warningRouteLabel.text = routeLabel
            // # Кодекс: используем цифровой формат маршрутных отметок.
            kmStartItemCustomFieldChet.text = String.format(Locale.ROOT, "%d", item.startChetCustom)
            pkStartItemCustomFieldChet.text = String.format(Locale.ROOT, "%d", item.picketStartChetCustom)
            tvCustomFieldChet.text = item.fieldChetCustom

            idItemLayoutCustomFieldChet.applyWarningCardTextColor()
            idItemLayoutCustomFieldChet.onEditorClick(R.id.listCustomFieldFragmentChet) {
                val action = ListCustomFieldFragmentChetDirections.actionListCustomFieldFragmentChetToUpdateCustomFieldFragmentChet(item)
                idItemLayoutCustomFieldChet.findNavController().navigate(action)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MyViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return MyViewHolder(inflater.inflate(R.layout.item_custom_field_chet, parent, false), listCustomFieldFragment)
    }

    override fun getItemCount(): Int {
        return listArray.size
    }

    internal fun positionOf(rowId: Long): Int = listArray.indexOfFirst { it.idChetCustom.toLong() == rowId }

    override fun onBindViewHolder(holder: MyViewHolder, position: Int) {
        val item = listArray[position]
        val label = routeLabels[item.warningRoute] ?: holder.itemView.context.warningRouteLabel(item.warningRoute, null)
        holder.setData(item, label)
    }

    @SuppressLint("NotifyDataSetChanged")
    fun updateCustomFieldChet(
        listItems: List<ListItemCustomFieldChet>,
        labels: Map<WarningRouteBinding?, String>,
    ) {
        routeLabels = labels
        listArray.clear()
        listArray.addAll(listItems)
        listArray.sortBy { it.picketStartChetCustom }
        listArray.sortBy { it.startChetCustom }
        notifyDataSetChanged()
    }

    fun removeItemCustomFieldChet(pos: Int, dbManagerCustomField: MyDbManagerCustomField){
        if (pos !in listArray.indices) return
        dbManagerCustomField.deleteDbDataCustomFieldChet(listArray[pos].idChetCustom)
        listArray.removeAt(pos)
        notifyItemRemoved(pos)
    }
}