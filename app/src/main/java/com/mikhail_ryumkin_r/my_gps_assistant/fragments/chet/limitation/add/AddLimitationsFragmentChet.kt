package com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.limitation.add

import android.os.Bundle
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.WarningEditorRoutes
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentAddLimitationsChetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.MyDbManagerLimitations
import com.mikhail_ryumkin_r.my_gps_assistant.utils.showToast
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.readLimitationSpeed
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.saveOnMeasuredRoute
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.validateLegacyLimitationRange
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.showSavedWarning
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.writeManualLimitation
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import kotlin.text.ifEmpty

class AddLimitationsFragmentChet : Fragment() {
    private lateinit var warningRoutes: WarningEditorRoutes
    private lateinit var binding: FragmentAddLimitationsChetBinding
    private lateinit var myDbManagerLimitations: MyDbManagerLimitations

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentAddLimitationsChetBinding.inflate(inflater, container, false)

        binding.fbSaveLimitationsChet.onEditorClick(R.id.addLimitationsFragmentChet) {
            onClickSave()
        }

        binding.limitationSwitchChetAdd.setOnClickListener {
            if (binding.limitationSwitchChetAdd.isChecked) {
                binding.editLimitationChetSwitchAdd.setText("1").toString()
            } else {
                binding.editLimitationChetSwitchAdd.setText("0").toString()
            }
        }

        binding.fbCancelLimitationsChet.onEditorClick(R.id.addLimitationsFragmentChet) {
            findNavController().navigate(R.id.action_addLimitationsFragmentChet_to_listLimitationsFragmentChet)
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
        val startKm = (binding.edStartLimitationsChet.text.ifEmpty{ 0 }.toString()).toInt()
        val startPk = (binding.edPkStartLimitationsChet.text.ifEmpty{ 0 }.toString()).toInt()
        val finishKm = (binding.edFinishLimitationsChet.text.ifEmpty{ 0 }.toString()).toInt()
        val finishPk = (binding.edPkFinishLimitationsChet.text.ifEmpty{ 0 }.toString()).toInt()
        val speed = binding.edSpeedLimitationsChet.readLimitationSpeed() ?: return
        val switch = (binding.editLimitationChetSwitchAdd.text.ifEmpty{ 0 }.toString()).toInt()

        val start = WarningAddress(startKm, startPk)
        val finish = WarningAddress(finishKm, finishPk)
        val routeId = warningRoutes.routeForSave() ?: return
        fun save(route: WarningRouteBinding?) {
            val rowId = writeManualLimitation(myDbManagerLimitations) {
                    myDbManagerLimitations.insertToDbLimitationsChet(startKm, startPk, finishKm, finishPk, speed, switch, warningRoute = route)
            } ?: return
            showSavedWarning(R.id.action_addLimitationsFragmentChet_to_listLimitationsFragmentChet, rowId)
            showToast("Сохранено!")
        }
        if (saveOnMeasuredRoute(start, oddDirection = false, finish = finish,
                newWarningRouteId = routeId, save = ::save)) return

        if (validateLegacyLimitationRange(start, finish, oddDirection = false)) save(null)
    }

    override fun onDestroy() {
        super.onDestroy()
        myDbManagerLimitations.closeDb()
    }

    companion object {
        @JvmStatic
        fun newInstance() = AddLimitationsFragmentChet()
    }
}