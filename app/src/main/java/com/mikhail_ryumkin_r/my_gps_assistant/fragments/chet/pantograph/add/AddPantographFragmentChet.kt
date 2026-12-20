package com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.pantograph.add

import android.os.Bundle
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.WarningEditorRoutes
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.navigation.fragment.findNavController
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentAddPantographChetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.pantograph.MyDbManagerPantograph
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.savePointFromEditor
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.closeAfterViewJobs

class AddPantographFragmentChet : Fragment() {
    private lateinit var warningRoutes: WarningEditorRoutes
    private lateinit var binding: FragmentAddPantographChetBinding
    private lateinit var myDbManagerPantograph: MyDbManagerPantograph

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentAddPantographChetBinding.inflate(inflater, container, false)

        binding.fbSavePantographChet.onEditorClick(R.id.addPantographFragmentChet) {
            onClickSave()
        }

        binding.fbCancelPantographChet.onEditorClick(R.id.addPantographFragmentChet) {
            findNavController().navigate(R.id.action_addPantographFragmentChet_to_listPantographFragmentChet)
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
        val startKm = (binding.edStartPantographChet.text.ifEmpty{ 0 }.toString()).toInt()
        val startPk = (binding.edPkStartPantographChet.text.ifEmpty{ 0 }.toString()).toInt()

        savePointFromEditor(
            WarningAddress(startKm, startPk),
            oddDirection = false,
            newWarningRouteId = warningRoutes.routeForSave() ?: return,
            destination = R.id.action_addPantographFragmentChet_to_listPantographFragmentChet,
        ) { route ->
            myDbManagerPantograph.insertToDbPantographChet(startKm, startPk, warningRoute = route)
        }
    }

    companion object {
        @JvmStatic
        fun newInstance() = AddPantographFragmentChet()
    }
}