package com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.customField.update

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
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentUpdateCustomFieldChetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.customField.MyDbManagerCustomField
import com.mikhail_ryumkin_r.my_gps_assistant.utils.SharedPref
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.savePointFromEditor
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.closeAfterViewJobs
import java.util.Locale

class UpdateCustomFieldFragmentChet : Fragment() {
    private lateinit var binding: FragmentUpdateCustomFieldChetBinding
    private val args by navArgs<UpdateCustomFieldFragmentChetArgs>()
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

        binding = FragmentUpdateCustomFieldChetBinding.inflate(inflater, container, false)

        // # Кодекс: используем цифровой формат маршрутных отметок.
        binding.edUpdateStartCustomFieldChet.setText(String.format(Locale.ROOT, "%d", args.itemCustomFieldChet.startChetCustom))
        binding.edUpdatePkStartCustomFieldChet.setText(String.format(Locale.ROOT, "%d", args.itemCustomFieldChet.picketStartChetCustom))
        binding.editUpdateCustomFieldChet.setText(args.itemCustomFieldChet.fieldChetCustom)

        binding.fbUpdateCancelCustomFieldChet.onEditorClick(R.id.updateCustomFieldFragmentChet) {
            findNavController().navigate(R.id.action_updateCustomFieldFragmentChet_to_listCustomFieldFragmentChet)
        }

        binding.fbUpdateSaveCustomFieldChet.onEditorClick(R.id.updateCustomFieldFragmentChet) {
            updateChet()
        }

        spinner = binding.spinnerUpdateChet
        val data = mutableListOf<String?>("Нейтральная вставка", "Посадка бригады", "Высадка бригады", "Включите саут", "Выключите саут", "Впереди блокпост", "Правильность пути", "Переезд")
        val adapter = ArrayAdapter(requireActivity(), android.R.layout.simple_spinner_item, data)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinner.adapter = adapter

        selectedText = args.itemCustomFieldChet.fieldChetCustom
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
    }

    private fun init(v: View) {
        myDbManagerCustomField = MyDbManagerCustomField(v.context)
    }

    private fun updateChet() {
        val startKm = (binding.edUpdateStartCustomFieldChet.text.ifEmpty{ 0 }.toString()).toInt()
        val startPk = (binding.edUpdatePkStartCustomFieldChet.text.ifEmpty{ 0 }.toString()).toInt()
        val customField = textSpinner

        savePointFromEditor(
            WarningAddress(startKm, startPk),
            oddDirection = false,
            destination = R.id.action_updateCustomFieldFragmentChet_to_listCustomFieldFragmentChet,
            previous = args.itemCustomFieldChet.warningRoute,
        ) { route ->
            myDbManagerCustomField.updateDbDataCustomFieldChet(startKm, startPk, customField, args.itemCustomFieldChet.idChetCustom, warningRoute = route)
        }
    }

    companion object {
        @JvmStatic
        fun newInstance() = UpdateCustomFieldFragmentChet()
    }
}