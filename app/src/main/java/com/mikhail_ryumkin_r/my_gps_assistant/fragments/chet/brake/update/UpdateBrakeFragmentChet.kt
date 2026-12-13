package com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.brake.update

import android.os.Bundle
import android.util.Log
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Spinner
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentUpdateBrakeChetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.brake.MyDbManagerBrake
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.brake.add.AddBrakeFragmentChet.ListKmAndPk
import com.mikhail_ryumkin_r.my_gps_assistant.utils.showToast
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.saveOnMeasuredRoute
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import androidx.lifecycle.lifecycleScope
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.closeAfterViewJobs
import kotlinx.coroutines.launch
import kotlin.getValue
import java.util.Locale

class UpdateBrakeFragmentChet : Fragment() {

    private lateinit var binding: FragmentUpdateBrakeChetBinding
    private val listKmPk = ArrayList<ListKmAndPk>()
    private val args by navArgs<UpdateBrakeFragmentChetArgs>()
    private lateinit var myDbManagerBrake: MyDbManagerBrake

    private lateinit var spinner: Spinner

    private var selectedItem: String? = null
    private var selectedText = ""
    private var selectedId: Int = 0

    private var textSpinner = ""
    private var switchCheck = ""

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        binding = FragmentUpdateBrakeChetBinding.inflate(inflater, container, false)

        // # Кодекс: используем цифровой формат маршрутных отметок.
        binding.edUpdateStartBrakeChet.setText(String.format(Locale.ROOT, "%d", args.itemBrakeChet.startChet))
        binding.edUpdatePkStartBrakeChet.setText(String.format(Locale.ROOT, "%d", args.itemBrakeChet.picketStartChet))
        binding.editBrakeChetUpdate.setText(args.itemBrakeChet.fieldChetCustom)

        switchCheck = binding.editBrakeChetUpdate.text.toString()
        Log.d("MyLog", "switchCheck: $switchCheck")

        binding.fbUpdateCancelBrakeChet.onEditorClick(R.id.updateBrakeFragmentChet) {
            findNavController().navigate(R.id.action_updateBrakeFragmentChet_to_listBrakeFragmentChet)
        }

        binding.fbUpdateSaveBrakeChet.onEditorClick(R.id.updateBrakeFragmentChet) {
            updateChet()
        }

        spinner = binding.spinnerUpdateChet
        val data = mutableListOf<String?>("Проба тормозов", "Оживление тормозов")
        val adapter = ArrayAdapter(requireActivity(), android.R.layout.simple_spinner_item, data)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinner.adapter = adapter

        selectedText = args.itemBrakeChet.fieldChetCustom
        for( (index, element) in data.withIndex()){
            if (element == selectedText) {
                selectedId = index
            }
        }
        spinner.setSelection(selectedId)


        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View, position: Int, id: Long) {
                selectedItem = parent.getItemAtPosition(position).toString()
                textSpinner = selectedItem.toString()
            }

            override fun onNothingSelected(parent: AdapterView<*>) {
                // Действия, если ничего не выбрано
            }
        }

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        init(view)
        myDbManagerBrake.openDb()
        closeAfterViewJobs(myDbManagerBrake::closeDb)
        listKmPk.clear()
        viewLifecycleOwner.lifecycleScope.launch {
            for (a in myDbManagerBrake.readDbDataBrakeChet()) {
                listKmPk.add(ListKmAndPk(a.startChet, a.picketStartChet, a.fieldChetCustom))
            }
        }
    }

    data class ListKmAndPk(val km: Int,
                           val pk: Int,
                           val field: String){
        override fun toString(): String {
            return super.toString()
        }
    }

    private fun init(v: View) {
        myDbManagerBrake = MyDbManagerBrake(v.context)
    }

    private fun updateChet() {
        val startKm = (binding.edUpdateStartBrakeChet.text.ifEmpty{ 0 }.toString()).toInt()
        val startPk = (binding.edUpdatePkStartBrakeChet.text.ifEmpty{ 0 }.toString()).toInt()
        val textSpinner = textSpinner

        if (saveOnMeasuredRoute(
                WarningAddress(startKm, startPk),
                oddDirection = false,
                previous = args.itemBrakeChet.warningRoute,
            ) { route ->
                myDbManagerBrake.updateDbDataBrakeChet(startKm, startPk, textSpinner, args.itemBrakeChet.idChet, warningRoute = route)
                findNavController().navigate(R.id.action_updateBrakeFragmentChet_to_listBrakeFragmentChet)
                showToast("Сохранено")
            }) return

        if (startKm != 0 && startPk != 0){
            if (startKm.toString() != "" && startPk.toString() != ""){
                if (startPk.toString() == "1" || startPk.toString() == "2" || startPk.toString() == "3" || startPk.toString() == "4" || startPk.toString() == "5" || startPk.toString() == "6" || startPk.toString() == "7" || startPk.toString() == "8" || startPk.toString() == "9" || startPk.toString() == "10"){

                    var list: MutableList<Triple<Int, Int, String>>
                    var isSavedYes = false
                    var isSavedNo = false

                    for (a in listKmPk.indices) {
                        list = mutableListOf(Triple(listKmPk[a].km, listKmPk[a].pk, listKmPk[a].field))

                        val newListPairKmPk = Triple(startKm, startPk, textSpinner)

                        if (list.none { it == newListPairKmPk }) {
                            list.add(newListPairKmPk)
                            isSavedYes = true
                        } else {
                            isSavedNo = true
                        }
                    }

                    if (!isSavedYes && !isSavedNo) {
                        myDbManagerBrake.updateDbDataBrakeChet(startKm, startPk, textSpinner, args.itemBrakeChet.idChet)
                        findNavController().navigate(R.id.action_updateBrakeFragmentChet_to_listBrakeFragmentChet)
                        showToast("Сохранено")
                    } else if (!isSavedYes && isSavedNo) {
                        showToast("Совпадение пикетов на одном километре")
                    } else if (isSavedYes && !isSavedNo) {
                        myDbManagerBrake.updateDbDataBrakeChet(startKm, startPk, textSpinner, args.itemBrakeChet.idChet)
                        findNavController().navigate(R.id.action_updateBrakeFragmentChet_to_listBrakeFragmentChet)
                        showToast("Сохранено")
                    } else if (isSavedYes && isSavedNo) {
                        showToast("Совпадение пикетов на одном километре")
                    }

                }
                else{
                    showToast("Поле 'Пикет' должно содержать число не менее '1' и не более '10'")
                }
            }
        } else {
            showToast("Вы не ввели значения для сохранения!")
        }
    }

    companion object {
        @JvmStatic
        fun newInstance() = UpdateBrakeFragmentChet()
    }
}