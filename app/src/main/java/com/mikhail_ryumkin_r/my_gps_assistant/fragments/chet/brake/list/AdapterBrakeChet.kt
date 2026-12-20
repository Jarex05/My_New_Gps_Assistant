package com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.brake.list

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.navigation.findNavController
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.RecyclerView
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.ItemBrakeChetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.brake.ListItemBrakeChet
import com.mikhail_ryumkin_r.my_gps_assistant.db.brake.MyDbManagerBrake
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.applyWarningCardTextColor
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.warningRouteLabel
import java.util.Locale

@Suppress("DEPRECATION")
class AdapterBrakeChet(listMain: ArrayList<ListItemBrakeChet>, listBrakeFragmentChet: ListBrakeFragmentChet) : RecyclerView.Adapter<AdapterBrakeChet.MyViewHolder>() {
    private var listArray = listMain
    private var routeLabels = emptyMap<WarningRouteBinding?, String>()

    private var listBrakeFragment = listBrakeFragmentChet

    class MyViewHolder(view: View, context: ListBrakeFragmentChet) : RecyclerView.ViewHolder(view) {
        private val binding = ItemBrakeChetBinding.bind(view)

        @SuppressLint("UseKtx")
        fun setData(item: ListItemBrakeChet, routeLabel: String) = with(binding) {
            warningRouteLabel.text = routeLabel
            // # Кодекс: используем цифровой формат маршрутных отметок.
            kmStartItemBrakeChet.text = String.format(Locale.ROOT, "%d", item.startChet)
            pkStartItemBrakeChet.text = String.format(Locale.ROOT, "%d", item.picketStartChet)
            brakeCheckChetItem.text = item.fieldChetCustom

            if (brakeCheckChetItem.text == "Оживление тормозов") {
                idItemLayoutBrakeChet.setCardBackgroundColor(Color.parseColor(
                    PreferenceManager.getDefaultSharedPreferences(itemView.context)
                        .getString("color_brake_refresh_key", "#FF009EDA")))
            } else {
                idItemLayoutBrakeChet.setCardBackgroundColor(Color.parseColor(
                    PreferenceManager.getDefaultSharedPreferences(itemView.context)
                        .getString("color_brake_key", "#FF009EDA")))
            }

            idItemLayoutBrakeChet.applyWarningCardTextColor()
            idItemLayoutBrakeChet.onEditorClick(R.id.listBrakeFragmentChet) {
                val action = ListBrakeFragmentChetDirections.actionListBrakeFragmentChetToUpdateBrakeFragmentChet(item)
                idItemLayoutBrakeChet.findNavController().navigate(action)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MyViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return MyViewHolder(inflater.inflate(R.layout.item_brake_chet, parent, false), listBrakeFragment)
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
    fun updateBrakeChet(
        listItems: List<ListItemBrakeChet>,
        labels: Map<WarningRouteBinding?, String>,
    ) {
        routeLabels = labels
        listArray.clear()
        listArray.addAll(listItems)
        listArray.sortBy { it.picketStartChet }
        listArray.sortBy { it.startChet }
        notifyDataSetChanged()
    }

    fun removeItemBrakeChet(pos: Int, dbManagerBrake: MyDbManagerBrake){
        if (pos !in listArray.indices) return
        dbManagerBrake.deleteDbDataBrakeChet(listArray[pos].idChet)
        listArray.removeAt(pos)
        notifyItemRemoved(pos)
    }
}