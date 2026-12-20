package com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.pantograph.list

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.navigation.findNavController
import androidx.recyclerview.widget.RecyclerView
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.applyWarningCardTextColor
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.ItemPantographChetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.pantograph.ListItemPantographChet
import com.mikhail_ryumkin_r.my_gps_assistant.db.pantograph.MyDbManagerPantograph
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.warningRouteLabel
import java.util.Locale

class AdapterPantographChet(listMain: ArrayList<ListItemPantographChet>, private var listPantographFragmentChet: ListPantographFragmentChet) : RecyclerView.Adapter<AdapterPantographChet.MyViewHolder>() {
    private var listArray = listMain
    private var routeLabels = emptyMap<WarningRouteBinding?, String>()

    class MyViewHolder(view: View, context: ListPantographFragmentChet) : RecyclerView.ViewHolder(view) {
        private val binding = ItemPantographChetBinding.bind(view)

        fun setData(item: ListItemPantographChet, routeLabel: String) = with(binding) {
            warningRouteLabel.text = routeLabel
            // # Кодекс: используем цифровой формат маршрутных отметок.
            kmStartItemPantographChet.text = String.format(Locale.ROOT, "%d", item.startChet)
            pkStartItemPantographChet.text = String.format(Locale.ROOT, "%d", item.picketStartChet)

            idItemLayoutPantographChet.applyWarningCardTextColor()
            idItemLayoutPantographChet.onEditorClick(R.id.listPantographFragmentChet) {
                val action = ListPantographFragmentChetDirections.actionListPantographFragmentChetToUpdatePantographFragmentChet(item)
                idItemLayoutPantographChet.findNavController().navigate(action)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MyViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return MyViewHolder(inflater.inflate(R.layout.item_pantograph_chet, parent, false), listPantographFragmentChet)
    }

    override fun getItemCount(): Int {
        return listArray.size
    }

    internal fun positionOf(rowId: Long): Int = listArray.indexOfFirst { it.idChet.toLong() == rowId }

    override fun onBindViewHolder(holder: MyViewHolder, position: Int) {
        val item = listArray[position]
        val label = routeLabels[item.warningRoute] ?: holder.itemView.context.warningRouteLabel(item.warningRoute, null)
        holder.setData(item, label)
    }

    @SuppressLint("NotifyDataSetChanged")
    fun updatePantographChet(
        listItems: List<ListItemPantographChet>,
        labels: Map<WarningRouteBinding?, String>,
    ) {
        routeLabels = labels
        listArray.clear()
        listArray.addAll(listItems)
        listArray.sortBy { it.picketStartChet }
        listArray.sortBy { it.startChet }
        notifyDataSetChanged()
    }

    fun removeItemPantographChet(pos: Int, dbManagerPantograph: MyDbManagerPantograph){
        if (pos !in listArray.indices) return
        dbManagerPantograph.deleteDbDataPantographChet(listArray[pos].idChet)
        listArray.removeAt(pos)
        notifyItemRemoved(pos)
    }
}