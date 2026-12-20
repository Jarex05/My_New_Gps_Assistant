package com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.limitation.add

import android.os.Bundle
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.WarningEditorRoutes
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentAddLimitationsNechetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.MyDbManagerLimitations
import com.mikhail_ryumkin_r.my_gps_assistant.utils.showToast
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.readLimitationSpeed
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.saveOnMeasuredRoute
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.validateLegacyLimitationRange
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.showSavedWarning
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.writeManualLimitation
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import kotlin.text.ifEmpty

class AddLimitationsFragmentNechet : Fragment() {
    private lateinit var warningRoutes: WarningEditorRoutes
    private lateinit var binding: FragmentAddLimitationsNechetBinding
    private lateinit var myDbManagerLimitations: MyDbManagerLimitations

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentAddLimitationsNechetBinding.inflate(inflater, container, false)

        binding.fbSaveLimitationsNechet.onEditorClick(R.id.addLimitationsFragmentNechet) {
            onClickSave()
        }

        binding.limitationSwitchNechetAdd.setOnClickListener {
            if (binding.limitationSwitchNechetAdd.isChecked) {
                binding.editLimitationNechetSwitchAdd.setText("1").toString()
            } else {
                binding.editLimitationNechetSwitchAdd.setText("0").toString()
            }
        }

        binding.fbCancelLimitationsNechet.onEditorClick(R.id.addLimitationsFragmentNechet) {
            findNavController().navigate(R.id.action_addLimitationsFragmentNechet_to_listLimitationsFragmentNechet)
        }

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        warningRoutes = WarningEditorRoutes(this, binding.warningEditorRouteButton, inForm = true)
        init(view)
    }

    private fun init(v: View) {
        myDbManagerLimitations = MyDbManagerLimitations(v.context)
    }

    private fun onClickSave() {
        val startKm = (binding.edStartLimitationsNechet.text.ifEmpty{ 0 }.toString()).toInt()
        val startPk = (binding.edPkStartLimitationsNechet.text.ifEmpty{ 0 }.toString()).toInt()
        val finishKm = (binding.edFinishLimitationsNechet.text.ifEmpty{ 0 }.toString()).toInt()
        val finishPk = (binding.edPkFinishLimitationsNechet.text.ifEmpty{ 0 }.toString()).toInt()
        val speed = binding.edSpeedLimitationsNechet.readLimitationSpeed() ?: return
        val switch = (binding.editLimitationNechetSwitchAdd.text.ifEmpty{ 0 }.toString()).toInt()

        val start = WarningAddress(startKm, startPk)
        val finish = WarningAddress(finishKm, finishPk)
        val routeId = warningRoutes.routeForSave() ?: return
        fun save(route: WarningRouteBinding?) {
            val rowId = writeManualLimitation(myDbManagerLimitations) {
                    myDbManagerLimitations.insertToDbLimitationsNechet(startKm, startPk, finishKm, finishPk, speed, switch, warningRoute = route)
            } ?: return
            showSavedWarning(R.id.action_addLimitationsFragmentNechet_to_listLimitationsFragmentNechet, rowId)
            showToast("Сохранено!")
        }
        if (saveOnMeasuredRoute(start, oddDirection = true, finish = finish,
                newWarningRouteId = routeId, save = ::save)) return

        if (validateLegacyLimitationRange(start, finish, oddDirection = true)) save(null)
    }

    override fun onDestroy() {
        super.onDestroy()
        myDbManagerLimitations.closeDb()
    }

    companion object {
        @JvmStatic
        fun newInstance() = AddLimitationsFragmentNechet()
    }
}