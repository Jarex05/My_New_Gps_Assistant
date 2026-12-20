package com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.pantograph.list

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.navigation.findNavController
import androidx.recyclerview.widget.RecyclerView
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.applyWarningCardTextColor
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.ItemPantographNechetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.pantograph.ListItemPantographNechet
import com.mikhail_ryumkin_r.my_gps_assistant.db.pantograph.MyDbManagerPantograph
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.warningRouteLabel
import java.util.Locale

class AdapterPantographNechet(listMain: ArrayList<ListItemPantographNechet>, private var listPantographFragmentNechet: ListPantographFragmentNechet) : RecyclerView.Adapter<AdapterPantographNechet.MyViewHolder>() {
    private var listArray = listMain
    private var routeLabels = emptyMap<WarningRouteBinding?, String>()

    class MyViewHolder(view: View, context: ListPantographFragmentNechet) : RecyclerView.ViewHolder(view) {
        private val binding = ItemPantographNechetBinding.bind(view)

        fun setData(item: ListItemPantographNechet, routeLabel: String) = with(binding) {
            warningRouteLabel.text = routeLabel
            // # Кодекс: используем цифровой формат маршрутных отметок.
            kmStartItemPantographNechet.text = String.format(Locale.ROOT, "%d", item.startNechet)
            pkStartItemPantographNechet.text = String.format(Locale.ROOT, "%d", item.picketStartNechet)

            idItemLayoutPantographNechet.applyWarningCardTextColor()
            idItemLayoutPantographNechet.onEditorClick(R.id.listPantographFragmentNechet) {
                val action = ListPantographFragmentNechetDirections.actionListPantographFragmentNechetToUpdatePantographFragmentNechet(item)
                idItemLayoutPantographNechet.findNavController().navigate(action)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MyViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return MyViewHolder(inflater.inflate(R.layout.item_pantograph_nechet, parent, false), listPantographFragmentNechet)
    }

    override fun getItemCount(): Int {
        return listArray.size
    }

    internal fun positionOf(rowId: Long): Int = listArray.indexOfFirst { it.idNechet.toLong() == rowId }

    override fun onBindViewHolder(holder: MyViewHolder, position: Int) {
        val item = listArray[position]
        val label = routeLabels[item.warningRoute] ?: holder.itemView.context.warningRouteLabel(item.warningRoute, null)
        holder.setData(item, label)
    }

    @SuppressLint("NotifyDataSetChanged")
    fun updatePantographNechet(
        listItems: List<ListItemPantographNechet>,
        labels: Map<WarningRouteBinding?, String>,
    ) {
        routeLabels = labels
        listArray.clear()
        listArray.addAll(listItems)
        listArray.sortByDescending { it.picketStartNechet }
        listArray.sortByDescending { it.startNechet }
        notifyDataSetChanged()
    }

    fun removeItemPantographNechet(pos: Int, dbManagerPantograph: MyDbManagerPantograph){
        if (pos !in listArray.indices) return
        dbManagerPantograph.deleteDbDataPantographNechet(listArray[pos].idNechet)
        listArray.removeAt(pos)
        notifyItemRemoved(pos)
    }
}