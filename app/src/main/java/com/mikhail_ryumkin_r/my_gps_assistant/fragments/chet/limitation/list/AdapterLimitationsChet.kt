package com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.limitation.list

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
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.ItemLimitationsChetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.ListItemLimitationsChet
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.MyDbManagerLimitations
import com.mikhail_ryumkin_r.my_gps_assistant.utils.SharedPref
import kotlin.collections.ArrayList
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.warningRouteLabel
import java.util.Locale

class AdapterLimitationsChet(listMain: ArrayList<ListItemLimitationsChet>, private var listLimitationsFragmentChet: ListLimitationsFragmentChet) : RecyclerView.Adapter<AdapterLimitationsChet.MyViewHolder>() {
    private var listArray = listMain
    private var routeLabels = emptyMap<WarningRouteBinding?, String>()

    inner class MyViewHolder(view: View, context: ListLimitationsFragmentChet) : RecyclerView.ViewHolder(view) {
        private val binding = ItemLimitationsChetBinding.bind(view)

        @SuppressLint("UseKtx")
        fun setData(item: ListItemLimitationsChet, routeLabel: String) = with(binding) {
            warningRouteLabel.text = routeLabel
            // # Кодекс: используем цифровой формат маршрутных отметок.
            kmStartItemLimitationsChet.text = String.format(Locale.ROOT, "%d", item.startChet)
            pkStartItemLimitationsChet.text = String.format(Locale.ROOT, "%d", item.picketStartChet)
            kmFinishItemLimitationsChet.text = String.format(Locale.ROOT, "%d", item.finishChet)
            pkFinishItemLimitationsChet.text = String.format(Locale.ROOT, "%d", item.picketFinishChet)
            speedItemLimitationsChet.text = String.format(Locale.ROOT, "%d", item.speedChet)
            // # Кодекс: показываем метку импорта, а цвет по-прежнему берём из флага временного предупреждения.
            limitationCheckChetItem.text = item.importSource
            limitationCheckChetItem.isVisible = item.importSource != null

            if (item.switchChetAdd == 1) {
                idItemLayoutLimitationsChet.setCardBackgroundColor(Color.parseColor(
                    PreferenceManager.getDefaultSharedPreferences(itemView.context)
                        .getString("color_limitation_time_key", "#FF009EDA")))
            } else {
                idItemLayoutLimitationsChet.setCardBackgroundColor(Color.parseColor(
                    PreferenceManager.getDefaultSharedPreferences(itemView.context)
                        .getString("color_limitation_key", "#FF009EDA")))
            }

            idItemLayoutLimitationsChet.applyWarningCardTextColor()
            idItemLayoutLimitationsChet.onEditorClick(R.id.listLimitationsFragmentChet) {
                val action = ListLimitationsFragmentChetDirections.actionListLimitationsFragmentChetToUpdateLimitationsFragmentChet(item)
                idItemLayoutLimitationsChet.findNavController().navigate(action)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MyViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return MyViewHolder(inflater.inflate(R.layout.item_limitations_chet, parent, false), listLimitationsFragmentChet)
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
    fun updateLimitationsChet(
        listItems: List<ListItemLimitationsChet>,
        labels: Map<WarningRouteBinding?, String>,
    ) {
        routeLabels = labels
        listArray.clear()
        listArray.addAll(listItems)
        listArray.sortBy { it.speedChet }
        listArray.sortBy { it.picketStartChet }
        listArray.sortBy { it.startChet }
        notifyDataSetChanged()
    }

    fun removeItemLimitationsChet(pos: Int, dbManagerLimitations: MyDbManagerLimitations){
        if (pos !in listArray.indices) return
        dbManagerLimitations.deleteDbDataLimitationsChet(listArray[pos].idChet)
        var idChet = 0
        var a = 0
        var b = 0
        var c = 0
        var d = 0
        var e = 0
        idChet = listArray[pos].idChet
        a = listArray[pos].speedChet
        b = listArray[pos].startChet
        c = listArray[pos].picketStartChet
        d = listArray[pos].finishChet
        e = listArray[pos].picketFinishChet
        listLimitationsFragmentChet.view?.let { SharedPref.setValueDeleteId(it.context, idChet) }
        listLimitationsFragmentChet.view?.let { SharedPref.setValueDeleteSpeed(it.context, a) }
        listLimitationsFragmentChet.view?.let { SharedPref.setValueDeleteKmStart(it.context, b) }
        listLimitationsFragmentChet.view?.let { SharedPref.setValueDeleteKmFinish(it.context, d) }
        listLimitationsFragmentChet.view?.let { SharedPref.setValueDeletePkStart(it.context, c) }
        listLimitationsFragmentChet.view?.let { SharedPref.setValueDeletePkFinish(it.context, e) }
        Log.d("MyLog153", "${listArray[pos].idChet}")
        listArray.removeAt(pos)
        notifyItemRemoved(pos)
    }
}
