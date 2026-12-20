package com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.limitation.list

import android.annotation.SuppressLint
import android.graphics.Color
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.navigation.findNavController
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.RecyclerView
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.applyWarningCardTextColor
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.ItemLimitationsNechetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.ListItemLimitationsNechet
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.MyDbManagerLimitations
import com.mikhail_ryumkin_r.my_gps_assistant.utils.SharedPref
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.warningRouteLabel
import java.util.Locale

class AdapterLimitationsNechet(listMain: ArrayList<ListItemLimitationsNechet>, private var listLimitationsFragmentNechet: ListLimitationsFragmentNechet) : RecyclerView.Adapter<AdapterLimitationsNechet.MyViewHolder>() {
    private var listArray = listMain
    private var routeLabels = emptyMap<WarningRouteBinding?, String>()

    class MyViewHolder(view: View, context: ListLimitationsFragmentNechet) : RecyclerView.ViewHolder(view) {
        private val binding = ItemLimitationsNechetBinding.bind(view)

        @SuppressLint("UseKtx")
        fun setData(item: ListItemLimitationsNechet, routeLabel: String) = with(binding) {
            warningRouteLabel.text = routeLabel
            // # Кодекс: используем цифровой формат маршрутных отметок.
            kmStartItemLimitationsNechet.text = String.format(Locale.ROOT, "%d", item.startNechet)
            pkStartItemLimitationsNechet.text = String.format(Locale.ROOT, "%d", item.picketStartNechet)
            kmFinishItemLimitationsNechet.text = String.format(Locale.ROOT, "%d", item.finishNechet)
            pkFinishItemLimitationsNechet.text = String.format(Locale.ROOT, "%d", item.picketFinishNechet)
            speedItemLimitationsNechet.text = String.format(Locale.ROOT, "%d", item.speedNechet)
            // # Кодекс: показываем метку импорта, а цвет по-прежнему берём из флага временного предупреждения.
            limitationCheckNechetItem.text = item.importSource
            limitationCheckNechetItem.isVisible = item.importSource != null

            if (item.switchNechetAdd == 1) {
                idItemLayoutLimitationsNechet.setCardBackgroundColor(Color.parseColor(
                    PreferenceManager.getDefaultSharedPreferences(itemView.context)
                        .getString("color_limitation_time_key", "#FF009EDA")))
            } else {
                idItemLayoutLimitationsNechet.setCardBackgroundColor(Color.parseColor(
                    PreferenceManager.getDefaultSharedPreferences(itemView.context)
                        .getString("color_limitation_key", "#FF009EDA")))
            }

            idItemLayoutLimitationsNechet.applyWarningCardTextColor()
            idItemLayoutLimitationsNechet.onEditorClick(R.id.listLimitationsFragmentNechet) {
                val action = ListLimitationsFragmentNechetDirections.actionListLimitationsFragmentNechetToUpdateLimitationsFragmentNechet(item)
                idItemLayoutLimitationsNechet.findNavController().navigate(action)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MyViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return MyViewHolder(inflater.inflate(R.layout.item_limitations_nechet, parent, false), listLimitationsFragmentNechet)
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
    fun updateLimitationsNechet(
        listItems: List<ListItemLimitationsNechet>,
        labels: Map<WarningRouteBinding?, String>,
    ) {
        routeLabels = labels
        listArray.clear()
        listArray.addAll(listItems)
        listArray.sortBy { it.speedNechet }
        listArray.sortByDescending { it.picketStartNechet }
        listArray.sortByDescending { it.startNechet }
        notifyDataSetChanged()
    }

    fun removeItemLimitationsNechet(pos: Int, dbManagerLimitations: MyDbManagerLimitations){
        if (pos !in listArray.indices) return
        dbManagerLimitations.deleteDbDataLimitationsNechet(listArray[pos].idNechet)
        var idNechet = 0
        var a = 0
        var b = 0
        var c = 0
        var d = 0
        var e = 0
        idNechet = listArray[pos].idNechet
        a = listArray[pos].speedNechet
        b = listArray[pos].startNechet
        c = listArray[pos].picketStartNechet
        d = listArray[pos].finishNechet
        e = listArray[pos].picketFinishNechet
        listLimitationsFragmentNechet.view?.let { SharedPref.setValueDeleteId(it.context, idNechet) }
        listLimitationsFragmentNechet.view?.let { SharedPref.setValueDeleteSpeed(it.context, a) }
        listLimitationsFragmentNechet.view?.let { SharedPref.setValueDeleteKmStart(it.context, b) }
        listLimitationsFragmentNechet.view?.let { SharedPref.setValueDeleteKmFinish(it.context, d) }
        listLimitationsFragmentNechet.view?.let { SharedPref.setValueDeletePkStart(it.context, c) }
        listLimitationsFragmentNechet.view?.let { SharedPref.setValueDeletePkFinish(it.context, e) }
        Log.d("MyLog153", "${listArray[pos].idNechet}")
        listArray.removeAt(pos)
        notifyItemRemoved(pos)
    }
}