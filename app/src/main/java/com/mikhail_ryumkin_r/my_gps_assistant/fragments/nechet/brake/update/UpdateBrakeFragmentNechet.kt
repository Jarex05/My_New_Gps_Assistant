package com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.brake.update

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
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentUpdateBrakeNechetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.brake.MyDbManagerBrake
import com.mikhail_ryumkin_r.my_gps_assistant.utils.SharedPref
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.savePointFromEditor
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.closeAfterViewJobs
import kotlin.text.ifEmpty
import java.util.Locale

class UpdateBrakeFragmentNechet : Fragment() {
    private lateinit var binding: FragmentUpdateBrakeNechetBinding
    private val args by navArgs<UpdateBrakeFragmentNechetArgs>()
    private lateinit var myDbManagerBrake: MyDbManagerBrake

    private lateinit var spinner: Spinner

    private var selectedItem: String? = null
    private var selectedText = ""
    private var selectedId: Int = 0

    private var textSpinner = ""
    private var switchCheck = ""

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentUpdateBrakeNechetBinding.inflate(inflater, container, false)

        // # Кодекс: используем цифровой формат маршрутных отметок.
        binding.edUpdateStartBrakeNechet.setText(String.format(Locale.ROOT, "%d", args.itemBrakeNechet.startNechet))
        binding.edUpdatePkStartBrakeNechet.setText(String.format(Locale.ROOT, "%d", args.itemBrakeNechet.picketStartNechet))
        binding.editBrakeNechetUpdate.setText(args.itemBrakeNechet.fieldNechetCustom)

        switchCheck = binding.editBrakeNechetUpdate.text.toString()
        Log.d("MyLog", "switchCheck: $switchCheck")

        binding.fbUpdateCancelBrakeNechet.onEditorClick(R.id.updateBrakeFragmentNechet) {
            findNavController().navigate(R.id.action_updateBrakeFragmentNechet_to_listBrakeFragmentNechet)
        }

        binding.fbUpdateSaveBrakeNechet.onEditorClick(R.id.updateBrakeFragmentNechet) {
            updateNechet()
        }

        spinner = binding.spinnerUpdateNechet
        val data = mutableListOf<String?>("Проба тормозов", "Оживление тормозов")
        val adapter = ArrayAdapter(requireActivity(), android.R.layout.simple_spinner_item, data)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinner.adapter = adapter

        selectedText = args.itemBrakeNechet.fieldNechetCustom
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
    }

    private fun init(v: View) {
        myDbManagerBrake = MyDbManagerBrake(v.context)
    }

    private fun updateNechet() {
        val startKm = (binding.edUpdateStartBrakeNechet.text.ifEmpty{ 0 }.toString()).toInt()
        val startPk = (binding.edUpdatePkStartBrakeNechet.text.ifEmpty{ 0 }.toString()).toInt()
        val textSpinner = textSpinner

        savePointFromEditor(
            WarningAddress(startKm, startPk),
            oddDirection = true,
            destination = R.id.action_updateBrakeFragmentNechet_to_listBrakeFragmentNechet,
            previous = args.itemBrakeNechet.warningRoute,
        ) { route ->
            myDbManagerBrake.updateDbDataBrakeNechet(startKm, startPk, textSpinner, args.itemBrakeNechet.idNechet, warningRoute = route)
        }
    }

    companion object {
        @JvmStatic
        fun newInstance() = UpdateBrakeFragmentNechet()
    }
}