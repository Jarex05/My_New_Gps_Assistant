package com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.redacktor.list

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.navigation.findNavController
import androidx.recyclerview.widget.RecyclerView
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.ItemRedacktorNechetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.redacktor.ListItemRedacktorNechet
import com.mikhail_ryumkin_r.my_gps_assistant.db.redacktor.MyDbManagerRedacktor
import java.util.Locale

class AdapterRedacktorNechet(listMain: ArrayList<ListItemRedacktorNechet>, private var listRedacktorFragmentNechet: ListRedacktorFragmentNechet) : RecyclerView.Adapter<AdapterRedacktorNechet.MyViewHolder>() {
    private var listArray = listMain

    class MyViewHolder(view: View, context: ListRedacktorFragmentNechet) : RecyclerView.ViewHolder(view) {
        private val binding = ItemRedacktorNechetBinding.bind(view)

        fun setData(item: ListItemRedacktorNechet) = with(binding){
            // # Кодекс: используем цифровой формат маршрутных отметок.
            kmItemRedacktorNechet.text = String.format(Locale.ROOT, "%d", item.startNechet)
            pkItemRedacktorNechet.text = String.format(Locale.ROOT, "%d", item.picketStartNechet)
            minusItemRedactorNechet.text = item.minusNechet
            plusItemRedacktorNechet.text = item.plusNechet

            idItemLayoutRedacktorNechet.onEditorClick(R.id.listRedacktorFragmentNechet) {
                val action = ListRedacktorFragmentNechetDirections.actionListRedacktorFragmentNechetToUpdateRedacktorFragmentNechet(item)
                idItemLayoutRedacktorNechet.findNavController().navigate(action)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MyViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return  MyViewHolder(inflater.inflate(R.layout.item_redacktor_nechet, parent, false), listRedacktorFragmentNechet)
    }

    override fun getItemCount(): Int {
        return listArray.size
    }

    override fun onBindViewHolder(holder: MyViewHolder, position: Int) {
        holder.setData(listArray[position])
    }

    @SuppressLint("NotifyDataSetChanged")
    fun updateAdapterNechet(listItems: List<ListItemRedacktorNechet>){
        listArray.clear()
        listArray.addAll(listItems)
        listArray.sortByDescending { it.picketStartNechet }
        listArray.sortByDescending { it.startNechet }
        notifyDataSetChanged()
    }

    fun removeItemNechet(pos: Int, dbManagerRedacktor: MyDbManagerRedacktor){
        if (pos !in listArray.indices) return
        dbManagerRedacktor.deleteDbDataRedactorNechet(listArray[pos].idNechet)
        listArray.removeAt(pos)
        notifyItemRemoved(pos)
    }
}