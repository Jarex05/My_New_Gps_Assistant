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
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.savePointFromEditor
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.closeAfterViewJobs
import kotlin.getValue
import java.util.Locale

class UpdateBrakeFragmentChet : Fragment() {

    private lateinit var binding: FragmentUpdateBrakeChetBinding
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
    }

    private fun init(v: View) {
        myDbManagerBrake = MyDbManagerBrake(v.context)
    }

    private fun updateChet() {
        val startKm = (binding.edUpdateStartBrakeChet.text.ifEmpty{ 0 }.toString()).toInt()
        val startPk = (binding.edUpdatePkStartBrakeChet.text.ifEmpty{ 0 }.toString()).toInt()
        val textSpinner = textSpinner

        savePointFromEditor(
            WarningAddress(startKm, startPk),
            oddDirection = false,
            destination = R.id.action_updateBrakeFragmentChet_to_listBrakeFragmentChet,
            previous = args.itemBrakeChet.warningRoute,
        ) { route ->
            myDbManagerBrake.updateDbDataBrakeChet(startKm, startPk, textSpinner, args.itemBrakeChet.idChet, warningRoute = route)
        }
    }

    companion object {
        @JvmStatic
        fun newInstance() = UpdateBrakeFragmentChet()
    }
}