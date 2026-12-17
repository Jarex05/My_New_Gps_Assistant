package com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.pantograph.update

import android.os.Bundle
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentUpdatePantographNechetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.pantograph.MyDbManagerPantograph
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.savePointFromEditor
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.closeAfterViewJobs
import java.util.Locale

class UpdatePantographFragmentNechet : Fragment() {
    private lateinit var binding: FragmentUpdatePantographNechetBinding
    private val args by navArgs<UpdatePantographFragmentNechetArgs>()
    private lateinit var myDbManagerPantograph: MyDbManagerPantograph

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentUpdatePantographNechetBinding.inflate(inflater, container, false)

        // # Кодекс: используем цифровой формат маршрутных отметок.
        binding.edUpdateStartPantographNechet.setText(String.format(Locale.ROOT, "%d", args.itemPantographNechet.startNechet))
        binding.edUpdatePkStartPantographNechet.setText(String.format(Locale.ROOT, "%d", args.itemPantographNechet.picketStartNechet))

        binding.fbUpdateCancelPantographNechet.onEditorClick(R.id.updatePantographFragmentNechet) {
            findNavController().navigate(R.id.action_updatePantographFragmentNechet_to_listPantographFragmentNechet)
        }

        binding.fbUpdateSavePantographNechet.onEditorClick(R.id.updatePantographFragmentNechet) {
            updateNechet()
        }

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        init(view)
        myDbManagerPantograph.openDb()
        closeAfterViewJobs(myDbManagerPantograph::closeDb)
    }

    private fun init(v: View) {
        myDbManagerPantograph = MyDbManagerPantograph(v.context)
    }

    private fun updateNechet() {
        val startKm = (binding.edUpdateStartPantographNechet.text.ifEmpty{ 0 }.toString()).toInt()
        val startPk = (binding.edUpdatePkStartPantographNechet.text.ifEmpty{ 0 }.toString()).toInt()

        savePointFromEditor(
            WarningAddress(startKm, startPk),
            oddDirection = true,
            destination = R.id.action_updatePantographFragmentNechet_to_listPantographFragmentNechet,
            previous = args.itemPantographNechet.warningRoute,
        ) { route ->
            myDbManagerPantograph.updateDbDataPantographNechet(startKm, startPk, args.itemPantographNechet.idNechet, warningRoute = route)
        }
    }

    companion object {
        @JvmStatic
        fun newInstance() = UpdatePantographFragmentNechet()
    }
}