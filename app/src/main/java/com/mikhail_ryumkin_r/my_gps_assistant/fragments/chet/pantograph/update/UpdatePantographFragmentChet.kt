package com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.pantograph.update

import android.os.Bundle
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentUpdatePantographChetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.pantograph.MyDbManagerPantograph
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.pantograph.add.AddPantographFragmentChet.ListKmAndPk
import com.mikhail_ryumkin_r.my_gps_assistant.utils.showToast
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.saveOnMeasuredRoute
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import androidx.lifecycle.lifecycleScope
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.closeAfterViewJobs
import kotlinx.coroutines.launch
import java.util.Locale

class UpdatePantographFragmentChet : Fragment() {
    private lateinit var binding: FragmentUpdatePantographChetBinding
    private val listKmPk = ArrayList<ListKmAndPk>()
    private val args by navArgs<UpdatePantographFragmentChetArgs>()
    private lateinit var myDbManagerPantograph: MyDbManagerPantograph

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentUpdatePantographChetBinding.inflate(inflater, container, false)

        // # Кодекс: используем цифровой формат маршрутных отметок.
        binding.edUpdateStartPantographChet.setText(String.format(Locale.ROOT, "%d", args.itemPantographChet.startChet))
        binding.edUpdatePkStartPantographChet.setText(String.format(Locale.ROOT, "%d", args.itemPantographChet.picketStartChet))

        binding.fbUpdateCancelPantographChet.onEditorClick(R.id.updatePantographFragmentChet) {
            findNavController().navigate(R.id.action_updatePantographFragmentChet_to_listPantographFragmentChet)
        }

        binding.fbUpdateSavePantographChet.onEditorClick(R.id.updatePantographFragmentChet) {
            updateChet()
        }

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        init(view)
        myDbManagerPantograph.openDb()
        closeAfterViewJobs(myDbManagerPantograph::closeDb)
        listKmPk.clear()
        viewLifecycleOwner.lifecycleScope.launch {
            for (a in myDbManagerPantograph.readDbDataPantographChet()) {
                listKmPk.add(ListKmAndPk(a.startChet, a.picketStartChet))
            }
        }
    }

    data class ListKmAndPk(val km: Int,
                           val pk: Int){
        override fun toString(): String {
            return super.toString()
        }
    }

    private fun init(v: View) {
        myDbManagerPantograph = MyDbManagerPantograph(v.context)
    }

    private fun updateChet() {
        val startKm = (binding.edUpdateStartPantographChet.text.ifEmpty{ 0 }.toString()).toInt()
        val startPk = (binding.edUpdatePkStartPantographChet.text.ifEmpty{ 0 }.toString()).toInt()

        if (saveOnMeasuredRoute(
                WarningAddress(startKm, startPk),
                oddDirection = false,
                previous = args.itemPantographChet.warningRoute,
            ) { route ->
                myDbManagerPantograph.updateDbDataPantographChet(startKm, startPk, args.itemPantographChet.idChet, warningRoute = route)
                findNavController().navigate(R.id.action_updatePantographFragmentChet_to_listPantographFragmentChet)
                showToast("Сохранено")
            }) return

        if (startKm != 0 && startPk != 0){
            if (startKm.toString() != "" && startPk.toString() != "" && startPk.toString() == "1" || startPk.toString() == "2" || startPk.toString() == "3" || startPk.toString() == "4" || startPk.toString() == "5" || startPk.toString() == "6" || startPk.toString() == "7" || startPk.toString() == "8" || startPk.toString() == "9" || startPk.toString() == "10"){

                var list: MutableList<Pair<Int, Int>>
                var isSavedYes = false
                var isSavedNo = false

                for (a in listKmPk.indices) {
                    list = mutableListOf(Pair(listKmPk[a].km, listKmPk[a].pk))

                    val newListPairKmPk = Pair(startKm, startPk)

                    if (list.none { it == newListPairKmPk }) {
                        list.add(newListPairKmPk)
                        isSavedYes = true
                    } else {
                        isSavedNo = true
                    }
                }

                if (!isSavedYes && !isSavedNo) {
                    myDbManagerPantograph.updateDbDataPantographChet(startKm, startPk, args.itemPantographChet.idChet)
                    findNavController().navigate(R.id.action_updatePantographFragmentChet_to_listPantographFragmentChet)
                    showToast("Сохранено")
                } else if (!isSavedYes && isSavedNo) {
                    showToast("Совпадение пикетов на одном километре")
                } else if (isSavedYes && !isSavedNo) {
                    myDbManagerPantograph.updateDbDataPantographChet(startKm, startPk, args.itemPantographChet.idChet)
                    findNavController().navigate(R.id.action_updatePantographFragmentChet_to_listPantographFragmentChet)
                    showToast("Сохранено")
                } else if (isSavedYes && isSavedNo) {
                    showToast("Совпадение пикетов на одном километре")
                }

            }
            else{
                showToast("Поле 'Пикет' должно содержать число не менее '1' и не более '10'")
            }
        } else {
            showToast("Вы не ввели значения для сохранения!")
        }
    }

    companion object {
        @JvmStatic
        fun newInstance() = UpdatePantographFragmentChet()
    }
}