package com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.brake.list

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.navigation.findNavController
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.RecyclerView
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.ItemBrakeNechetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.brake.ListItemBrakeNechet
import com.mikhail_ryumkin_r.my_gps_assistant.db.brake.MyDbManagerBrake
import java.util.Locale

@Suppress("DEPRECATION")
class AdapterBrakeNechet(listMain: ArrayList<ListItemBrakeNechet>, listBrakeFragmentNechet: ListBrakeFragmentNechet) : RecyclerView.Adapter<AdapterBrakeNechet.MyViewHolder>() {
    private var listArray = listMain

    private var listBrakeFragment = listBrakeFragmentNechet

    class MyViewHolder(view: View, context: ListBrakeFragmentNechet) : RecyclerView.ViewHolder(view) {
        private val binding = ItemBrakeNechetBinding.bind(view)

        @SuppressLint("UseKtx")
        fun setData(item: ListItemBrakeNechet) = with(binding){
            // # Кодекс: используем цифровой формат маршрутных отметок.
            kmStartItemBrakeNechet.text = String.format(Locale.ROOT, "%d", item.startNechet)
            pkStartItemBrakeNechet.text = String.format(Locale.ROOT, "%d", item.picketStartNechet)
            brakeCheckNechetItem.text = item.fieldNechetCustom

            if (brakeCheckNechetItem.text == "Оживление тормозов") {
                idItemLayoutBrakeNechet.setCardBackgroundColor(Color.parseColor(
                    PreferenceManager.getDefaultSharedPreferences(itemView.context)
                        .getString("color_brake_refresh_key", "#FF009EDA")))
            } else {
                idItemLayoutBrakeNechet.setCardBackgroundColor(Color.parseColor(
                    PreferenceManager.getDefaultSharedPreferences(itemView.context)
                        .getString("color_brake_key", "#FF009EDA")))
            }

            idItemLayoutBrakeNechet.onEditorClick(R.id.listBrakeFragmentNechet) {
                val action = ListBrakeFragmentNechetDirections.actionListBrakeFragmentNechetToUpdateBrakeFragmentNechet(item)
                idItemLayoutBrakeNechet.findNavController().navigate(action)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MyViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return MyViewHolder(inflater.inflate(R.layout.item_brake_nechet, parent, false), listBrakeFragment)
    }

    override fun getItemCount(): Int {
        return listArray.size
    }

    override fun onBindViewHolder(holder: MyViewHolder, position: Int) {
        holder.setData(listArray[position])
    }

    @SuppressLint("NotifyDataSetChanged")
    fun updateBrakeNechet(listItems: List<ListItemBrakeNechet>){
        listArray.clear()
        listArray.addAll(listItems)
        listArray.sortByDescending { it.picketStartNechet }
        listArray.sortByDescending { it.startNechet }
        notifyDataSetChanged()
    }

    fun removeItemBrakeNechet(pos: Int, dbManagerBrake: MyDbManagerBrake){
        if (pos !in listArray.indices) return
        dbManagerBrake.deleteDbDataBrakeNechet(listArray[pos].idNechet)
        listArray.removeAt(pos)
        notifyItemRemoved(pos)
    }
}