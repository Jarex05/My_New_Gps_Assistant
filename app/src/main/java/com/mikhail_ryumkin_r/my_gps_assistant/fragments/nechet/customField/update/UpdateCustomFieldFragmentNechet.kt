package com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.customField.update

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Spinner
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentUpdateCustomFieldNechetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.customField.MyDbManagerCustomField
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.customField.add.AddCustomFieldFragmentNechet.ListKmAndPk
import com.mikhail_ryumkin_r.my_gps_assistant.utils.SharedPref
import com.mikhail_ryumkin_r.my_gps_assistant.utils.showToast
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.saveOnMeasuredRoute
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import androidx.lifecycle.lifecycleScope
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.closeAfterViewJobs
import kotlinx.coroutines.launch
import kotlin.getValue
import kotlin.text.ifEmpty
import java.util.Locale

class UpdateCustomFieldFragmentNechet : Fragment() {
    private lateinit var binding: FragmentUpdateCustomFieldNechetBinding
    private val listKmPk = ArrayList<ListKmAndPk>()
    private val args by navArgs<UpdateCustomFieldFragmentNechetArgs>()
    private lateinit var myDbManagerCustomField: MyDbManagerCustomField

    private lateinit var spinner: Spinner
    private var selectedItem: String? = null
    private var selectedText = ""
    private var selectedId: Int = 0

    private var textSpinner = ""

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        binding = FragmentUpdateCustomFieldNechetBinding.inflate(inflater, container, false)

        // # Кодекс: используем цифровой формат маршрутных отметок.
        binding.edUpdateStartCustomFieldNechet.setText(String.format(Locale.ROOT, "%d", args.itemCustomFieldNechet.startNechetCustom))
        binding.edUpdatePkStartCustomFieldNechet.setText(String.format(Locale.ROOT, "%d", args.itemCustomFieldNechet.picketStartNechetCustom))
        binding.editUpdateCustomFieldNechet.setText(args.itemCustomFieldNechet.fieldNechetCustom)

        binding.fbUpdateCancelCustomFieldNechet.onEditorClick(R.id.updateCustomFieldFragmentNechet) {
            findNavController().navigate(R.id.action_updateCustomFieldFragmentNechet_to_listCustomFieldFragmentNechet)
        }

        binding.fbUpdateSaveCustomFieldNechet.onEditorClick(R.id.updateCustomFieldFragmentNechet) {
            updateChet()
        }

        spinner = binding.spinnerUpdateNechet
        val data = mutableListOf<String?>("Нейтральная вставка", "Посадка бригады", "Высадка бригады", "Включите саут", "Выключите саут", "Впереди блокпост", "Правильность пути", "Переезд")
        val adapter = ArrayAdapter<String?>(requireActivity(), android.R.layout.simple_spinner_item, data)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinner.adapter = adapter

        selectedText = args.itemCustomFieldNechet.fieldNechetCustom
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
        myDbManagerCustomField.openDb()
        closeAfterViewJobs(myDbManagerCustomField::closeDb)
        listKmPk.clear()
        viewLifecycleOwner.lifecycleScope.launch {
            for (a in myDbManagerCustomField.readDbDataCustomFieldNechet()) {
                listKmPk.add(ListKmAndPk(a.startNechetCustom, a.picketStartNechetCustom, a.fieldNechetCustom))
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
        myDbManagerCustomField = MyDbManagerCustomField(v.context)
    }

    private fun updateChet() {
        val startKm = (binding.edUpdateStartCustomFieldNechet.text.ifEmpty{ 0 }.toString()).toInt()
        val startPk = (binding.edUpdatePkStartCustomFieldNechet.text.ifEmpty{ 0 }.toString()).toInt()
        val customField = textSpinner

        if (saveOnMeasuredRoute(
                WarningAddress(startKm, startPk),
                oddDirection = true,
                previous = args.itemCustomFieldNechet.warningRoute,
            ) { route ->
                myDbManagerCustomField.updateDbDataCustomFieldNechet(startKm, startPk, customField, args.itemCustomFieldNechet.idNechetCustom, warningRoute = route)
                findNavController().navigate(R.id.action_updateCustomFieldFragmentNechet_to_listCustomFieldFragmentNechet)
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

                        val newListPairKmPk = Triple(startKm, startPk, customField)

                        if (list.none { it == newListPairKmPk }) {
                            list.add(newListPairKmPk)
                            isSavedYes = true
                        } else {
                            isSavedNo = true
                        }
                    }

                    if (!isSavedYes && !isSavedNo) {
                        myDbManagerCustomField.updateDbDataCustomFieldNechet(startKm, startPk, customField, args.itemCustomFieldNechet.idNechetCustom)
                        findNavController().navigate(R.id.action_updateCustomFieldFragmentNechet_to_listCustomFieldFragmentNechet)
                        showToast("Сохранено")
                    } else if (!isSavedYes && isSavedNo) {
                        showToast("Совпадение пикетов на одном километре")
                    } else if (isSavedYes && !isSavedNo) {
                        myDbManagerCustomField.updateDbDataCustomFieldNechet(startKm, startPk, customField, args.itemCustomFieldNechet.idNechetCustom)
                        findNavController().navigate(R.id.action_updateCustomFieldFragmentNechet_to_listCustomFieldFragmentNechet)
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
        fun newInstance() = UpdateCustomFieldFragmentNechet()
    }
}