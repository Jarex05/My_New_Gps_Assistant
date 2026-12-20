package com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.brake.add

import android.os.Bundle
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.WarningEditorRoutes
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Spinner
import androidx.navigation.fragment.findNavController
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentAddBrakeChetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.brake.MyDbManagerBrake
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.savePointFromEditor
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.closeAfterViewJobs

class AddBrakeFragmentChet : Fragment() {
    private lateinit var myDbManagerBrake: MyDbManagerBrake
    private lateinit var warningRoutes: WarningEditorRoutes
    private lateinit var binding: FragmentAddBrakeChetBinding
    private lateinit var spinner: Spinner
    private var textSpinner = ""

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        binding = FragmentAddBrakeChetBinding.inflate(inflater, container, false)

        binding.fbSaveBrakeChet.onEditorClick(R.id.addBrakeFragmentChet) {
            onClickSave()
        }

        binding.fbCancelBrakeChet.onEditorClick(R.id.addBrakeFragmentChet) {
            findNavController().navigate(R.id.action_addBrakeFragmentChet_to_listBrakeFragmentChet)
        }

        spinner = binding.spinnerAddBrakeChet
        val data = mutableListOf<String?>("Проба тормозов", "Оживление тормозов")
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
        myDbManagerBrake.openDb()
        closeAfterViewJobs(myDbManagerBrake::closeDb)
    }

    private fun init(v: View) {
        myDbManagerBrake = MyDbManagerBrake(v.context)
    }

    private fun onClickSave() {

        val startKm = (binding.edStartBrakeChet.text.ifEmpty{ 0 }.toString()).toInt()
        val startPk = (binding.edPkStartBrakeChet.text.ifEmpty{ 0 }.toString()).toInt()
        val textSpinner = textSpinner

        savePointFromEditor(
            WarningAddress(startKm, startPk),
            oddDirection = false,
            newWarningRouteId = warningRoutes.routeForSave() ?: return,
            destination = R.id.action_addBrakeFragmentChet_to_listBrakeFragmentChet,
        ) { route ->
            myDbManagerBrake.insertToDbBrakeChet(startKm, startPk, textSpinner, warningRoute = route)
        }
    }

    companion object {
        @JvmStatic
        fun newInstance() = AddBrakeFragmentChet()
    }
}