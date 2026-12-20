package com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.limitation.update

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentUpdateLimitationsChetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.MyDbManagerLimitations
import com.mikhail_ryumkin_r.my_gps_assistant.utils.SharedPref
import com.mikhail_ryumkin_r.my_gps_assistant.utils.showToast
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.readLimitationSpeed
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.saveOnMeasuredRoute
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.validateLegacyLimitationRange
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.showSavedWarning
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.writeManualLimitation
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import kotlin.getValue
import kotlin.text.ifEmpty
import java.util.Locale

class UpdateLimitationsFragmentChet : Fragment() {
    private lateinit var binding: FragmentUpdateLimitationsChetBinding
    private val args by navArgs<UpdateLimitationsFragmentChetArgs>()
    private lateinit var myDbManagerLimitations: MyDbManagerLimitations
    private var switchCheck = ""

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentUpdateLimitationsChetBinding.inflate(inflater, container, false)

        // # Кодекс: используем цифровой формат маршрутных отметок.
        binding.edUpdateStartLimitationsChet.setText(String.format(Locale.ROOT, "%d", args.itemLimitationsChet.startChet))
        binding.edUpdatePkStartLimitationsChet.setText(String.format(Locale.ROOT, "%d", args.itemLimitationsChet.picketStartChet))
        binding.edUpdateFinishLimitationsChet.setText(String.format(Locale.ROOT, "%d", args.itemLimitationsChet.finishChet))
        binding.edUpdatePkFinishLimitationsChet.setText(String.format(Locale.ROOT, "%d", args.itemLimitationsChet.picketFinishChet))
        binding.edUpdateSpeedLimitationsChet.setText(String.format(Locale.ROOT, "%d", args.itemLimitationsChet.speedChet))
        binding.editLimitationChetUpdateSwitch.setText(String.format(Locale.ROOT, "%d", args.itemLimitationsChet.switchChetAdd))

        switchCheck = binding.editLimitationChetUpdateSwitch.text.toString()
        Log.d("MyLog", "switchCheck: $switchCheck")

        if (switchCheck == "1") {
            binding.switchLimitationChetUpdate.isChecked = true
        } else {
            binding.switchLimitationChetUpdate.isChecked = false
        }

        binding.switchLimitationChetUpdate.setOnClickListener {
            if (binding.switchLimitationChetUpdate.isChecked) {
                binding.editLimitationChetUpdateSwitch.setText("1").toString()
            } else {
                binding.editLimitationChetUpdateSwitch.setText("0").toString()
            }
        }

        binding.fbUpdateCancelLimitationsChet.onEditorClick(R.id.updateLimitationsFragmentChet) {
            findNavController().navigate(R.id.action_updateLimitationsFragmentChet_to_listLimitationsFragmentChet)
        }

        binding.fbUpdateSaveLimitationsChet.onEditorClick(R.id.updateLimitationsFragmentChet) {
            updateChet()
        }

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        init(view)
    }

    private fun init(v: View) {
        myDbManagerLimitations = MyDbManagerLimitations(v.context)
    }

    private fun updateChet() {
        val startKm = (binding.edUpdateStartLimitationsChet.text.ifEmpty{ 0 }.toString()).toInt()
        val startPk = (binding.edUpdatePkStartLimitationsChet.text.ifEmpty{ 0 }.toString()).toInt()
        val finishKm = (binding.edUpdateFinishLimitationsChet.text.ifEmpty{ 0 }.toString()).toInt()
        val finishPk = (binding.edUpdatePkFinishLimitationsChet.text.ifEmpty{ 0 }.toString()).toInt()
        val speed = binding.edUpdateSpeedLimitationsChet.readLimitationSpeed() ?: return
        val switch = (binding.editLimitationChetUpdateSwitch.text.ifEmpty{ 0 }.toString()).toInt()

        val item = args.itemLimitationsChet
        val savedRoute = item.warningRoute
        val start = WarningAddress(startKm, startPk)
        val finish = WarningAddress(finishKm, finishPk)
        val unchanged = start == WarningAddress(item.startChet, item.picketStartChet) &&
            finish == WarningAddress(item.finishChet, item.picketFinishChet)
        fun save(route: WarningRouteBinding?) {
            val rowId = writeManualLimitation(myDbManagerLimitations) {
                    myDbManagerLimitations.updateDbDataLimitationsChet(
                        startKm, startPk, finishKm, finishPk, speed, switch, item.idChet, warningRoute = route,
                    )
            } ?: return
            if (route == null) {
                SharedPref.setValueUpdateStartKm(requireActivity(), startKm)
                SharedPref.setValueUpdateStartPk(requireActivity(), startPk)
                SharedPref.setValueUpdateStartFinish(requireActivity(), finishKm)
                SharedPref.setValueUpdateFinishPk(requireActivity(), finishPk)
                SharedPref.setValueUpdateSpeed(requireActivity(), speed)
                SharedPref.setValueUpdateId(requireActivity(), item.idChet)
            }
            showSavedWarning(R.id.action_updateLimitationsFragmentChet_to_listLimitationsFragmentChet, rowId)
            showToast("Сохранено!")
        }
        if (savedRoute != null && unchanged) {
            save(savedRoute)
            return
        }
        if (saveOnMeasuredRoute(start, oddDirection = false, finish = finish, previous = savedRoute,
                allowUnprofiledLimit = true, save = ::save)) return

        if (validateLegacyLimitationRange(start, finish, oddDirection = false)) save(null)
    }

    override fun onDestroy() {
        super.onDestroy()
        myDbManagerLimitations.closeDb()
    }

    companion object {
        @JvmStatic
        fun newInstance() = UpdateLimitationsFragmentChet()
    }
}
