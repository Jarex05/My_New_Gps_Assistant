package com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.pantograph.add

import android.os.Bundle
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.WarningEditorRoutes
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.navigation.fragment.findNavController
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentAddPantographNechetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.pantograph.MyDbManagerPantograph
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.savePointFromEditor
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.closeAfterViewJobs

class AddPantographFragmentNechet : Fragment() {
    private lateinit var warningRoutes: WarningEditorRoutes
    private lateinit var binding: FragmentAddPantographNechetBinding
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
        warningRoutes = WarningEditorRoutes(this, binding.warningEditorRouteButton, inForm = true)
        init(view)
        myDbManagerPantograph.openDb()
        closeAfterViewJobs(myDbManagerPantograph::closeDb)
    }

    private fun init(v: View) {
        myDbManagerPantograph = MyDbManagerPantograph(v.context)
    }

    private fun onClickSave() {
        val startKm = (binding.edStartPantographNechet.text.ifEmpty{ 0 }.toString()).toInt()
        val startPk = (binding.edPkStartPantographNechet.text.ifEmpty{ 0 }.toString()).toInt()

        savePointFromEditor(
            WarningAddress(startKm, startPk),
            oddDirection = true,
            newWarningRouteId = warningRoutes.routeForSave() ?: return,
            destination = R.id.action_addPantographFragmentNechet_to_listPantographFragmentNechet,
        ) { route ->
            myDbManagerPantograph.insertToDbPantographNechet(startKm, startPk, warningRoute = route)
        }
    }

    companion object {
        @JvmStatic
        fun newInstance() = AddPantographFragmentNechet()
    }
}