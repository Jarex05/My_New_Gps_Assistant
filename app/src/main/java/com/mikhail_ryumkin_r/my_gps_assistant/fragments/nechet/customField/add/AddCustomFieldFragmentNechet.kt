package com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.customField.add

import android.os.Bundle
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.WarningEditorRoutes
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Spinner
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentAddCustomFieldNechetBinding

import com.mikhail_ryumkin_r.my_gps_assistant.db.customField.MyDbManagerCustomField
import com.mikhail_ryumkin_r.my_gps_assistant.utils.SharedPref
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.savePointFromEditor
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.closeAfterViewJobs
import kotlin.text.ifEmpty

class AddCustomFieldFragmentNechet : Fragment() {

    private lateinit var myDbManagerCustomField: MyDbManagerCustomField
    private lateinit var warningRoutes: WarningEditorRoutes
    private lateinit var binding: FragmentAddCustomFieldNechetBinding
    private lateinit var spinner: Spinner

    private var textSpinner = ""

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        binding = FragmentAddCustomFieldNechetBinding.inflate(inflater, container, false)

        binding.fbSaveCustomFieldNechet.onEditorClick(R.id.addCustomFieldFragmentNechet) {
            onClickSave()
        }

        binding.fbCancelCustomFieldNechet.onEditorClick(R.id.addCustomFieldFragmentNechet) {
            findNavController().navigate(R.id.action_addCustomFieldFragmentNechet_to_listCustomFieldFragmentNechet)
        }

        spinner = binding.spinnerAddNechet
        val data = mutableListOf<String?>("Нейтральная вставка", "Посадка бригады", "Высадка бригады", "Включите саут", "Выключите саут", "Впереди блокпост", "Правильность пути", "Переезд")
        val adapter = ArrayAdapter<String?>(requireActivity(), android.R.layout.simple_spinner_item, data)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinner.setAdapter(adapter)

        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View, position: Int, id: Long) {
                val selectedItem = parent.getItemAtPosition(position).toString()
                textSpinner = selectedItem
            }

            override fun onNothingSelected(parent: AdapterView<*>) {
                // Действия, если ничего не выбрано
            }
        }

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        warningRoutes = WarningEditorRoutes(this, binding.warningEditorRouteButton, inForm = true)
        init(view)
        myDbManagerCustomField.openDb()
        closeAfterViewJobs(myDbManagerCustomField::closeDb)
    }

    private fun init(v: View) {
        myDbManagerCustomField = MyDbManagerCustomField(v.context)
    }

    private fun onClickSave() {

        val startKm = (binding.edStartCustomFieldNechet.text.ifEmpty{ 0 }.toString()).toInt()
        val startPk = (binding.edPkStartCustomFieldNechet.text.ifEmpty{ 0 }.toString()).toInt()
        val customField = textSpinner

        savePointFromEditor(
            WarningAddress(startKm, startPk),
            oddDirection = true,
            newWarningRouteId = warningRoutes.routeForSave() ?: return,
            destination = R.id.action_addCustomFieldFragmentNechet_to_listCustomFieldFragmentNechet,
        ) { route ->
            myDbManagerCustomField.insertToDbCustomFieldNechet(startKm, startPk, customField, warningRoute = route)
        }
    }

    companion object {
        @JvmStatic
        fun newInstance() = AddCustomFieldFragmentNechet()
    }
}