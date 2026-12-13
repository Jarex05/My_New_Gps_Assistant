package com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.pantograph.add

import android.os.Bundle
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.navigation.fragment.findNavController
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentAddPantographNechetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.pantograph.MyDbManagerPantograph
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.pantograph.add.AddPantographFragmentChet.ListKmAndPk
import com.mikhail_ryumkin_r.my_gps_assistant.utils.showToast
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.saveOnMeasuredRoute
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import androidx.lifecycle.lifecycleScope
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.closeAfterViewJobs
import kotlinx.coroutines.launch

class AddPantographFragmentNechet : Fragment() {
    private lateinit var binding: FragmentAddPantographNechetBinding
    private val listKmPk = ArrayList<ListKmAndPk>()
    private lateinit var myDbManagerPantograph: MyDbManagerPantograph

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentAddPantographNechetBinding.inflate(inflater, container, false)

        binding.fbSavePantographNechet.onEditorClick(R.id.addPantographFragmentNechet) {
            onClickSave()
        }

        binding.fbCancelPantographNechet.onEditorClick(R.id.addPantographFragmentNechet) {
            findNavController().navigate(R.id.action_addPantographFragmentNechet_to_listPantographFragmentNechet)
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
            for (a in myDbManagerPantograph.readDbDataPantographNechet()) {
                listKmPk.add(ListKmAndPk(a.startNechet, a.picketStartNechet))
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

    private fun onClickSave() {
        val startKm = (binding.edStartPantographNechet.text.ifEmpty{ 0 }.toString()).toInt()
        val startPk = (binding.edPkStartPantographNechet.text.ifEmpty{ 0 }.toString()).toInt()

        if (saveOnMeasuredRoute(
                WarningAddress(startKm, startPk),
                oddDirection = true,
            ) { route ->
                myDbManagerPantograph.insertToDbPantographNechet(startKm, startPk, warningRoute = route)
                findNavController().navigate(R.id.action_addPantographFragmentNechet_to_listPantographFragmentNechet)
                showToast("Сохранено")
            }) return

        if (startKm != 0 && startPk != 0){
            if (startKm.toString() != ("") && startPk.toString() != ("") && startPk.toString() == ("1") || startPk.toString() == ("2") || startPk.toString() == ("3") || startPk.toString() == ("4") || startPk.toString() == ("5") || startPk.toString() == ("6") || startPk.toString() == ("7") || startPk.toString() == ("8") || startPk.toString() == ("9")|| startPk.toString() == ("10")){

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
                    myDbManagerPantograph.insertToDbPantographNechet(startKm, startPk)
                    findNavController().navigate(R.id.action_addPantographFragmentNechet_to_listPantographFragmentNechet)
                    showToast("Сохранено")
                } else if (!isSavedYes && isSavedNo) {
                    showToast("Совпадение пикетов на одном километре")
                } else if (isSavedYes && !isSavedNo) {
                    myDbManagerPantograph.insertToDbPantographNechet(startKm, startPk)
                    findNavController().navigate(R.id.action_addPantographFragmentNechet_to_listPantographFragmentNechet)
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
        fun newInstance() = AddPantographFragmentNechet()
    }
}