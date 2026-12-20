package com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.limitation.update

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
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentUpdateLimitationsNechetBinding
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

class UpdateLimitationsFragmentNechet : Fragment() {
    private lateinit var binding: FragmentUpdateLimitationsNechetBinding
    private val args by navArgs<UpdateLimitationsFragmentNechetArgs>()
    private lateinit var myDbManagerLimitations: MyDbManagerLimitations
    private var switchCheck = ""

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentUpdateLimitationsNechetBinding.inflate(inflater, container, false)

        // # Кодекс: используем цифровой формат маршрутных отметок.
        binding.edUpdateStartLimitationsNechet.setText(String.format(Locale.ROOT, "%d", args.itemLimitationsNechet.startNechet))
        binding.edUpdatePkStartLimitationsNechet.setText(String.format(Locale.ROOT, "%d", args.itemLimitationsNechet.picketStartNechet))
        binding.edUpdateFinishLimitationsNechet.setText(String.format(Locale.ROOT, "%d", args.itemLimitationsNechet.finishNechet))
        binding.edUpdatePkFinishLimitationsNechet.setText(String.format(Locale.ROOT, "%d", args.itemLimitationsNechet.picketFinishNechet))
        binding.edUpdateSpeedLimitationsNechet.setText(String.format(Locale.ROOT, "%d", args.itemLimitationsNechet.speedNechet))
        binding.editLimitationNechetUpdateSwitch.setText(String.format(Locale.ROOT, "%d", args.itemLimitationsNechet.switchNechetAdd))

        switchCheck = binding.editLimitationNechetUpdateSwitch.text.toString()
        Log.d("MyLog", "switchCheck: $switchCheck")

        if (switchCheck == "1") {
            binding.switchLimitationNechetUpdate.isChecked = true
        } else {
            binding.switchLimitationNechetUpdate.isChecked = false
        }

        binding.switchLimitationNechetUpdate.setOnClickListener {
            if (binding.switchLimitationNechetUpdate.isChecked) {
                binding.editLimitationNechetUpdateSwitch.setText("1").toString()
            } else {
                binding.editLimitationNechetUpdateSwitch.setText("0").toString()
            }
        }

        binding.fbUpdateCancelLimitationsNechet.onEditorClick(R.id.updateLimitationsFragmentNechet) {
            findNavController().navigate(R.id.action_updateLimitationsFragmentNechet_to_listLimitationsFragmentNechet)
        }

        binding.fbUpdateSaveLimitationsNechet.onEditorClick(R.id.updateLimitationsFragmentNechet) {
            updateNechet()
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

    private fun updateNechet() {
        val startKm = (binding.edUpdateStartLimitationsNechet.text.ifEmpty{ 0 }.toString()).toInt()
        val startPk = (binding.edUpdatePkStartLimitationsNechet.text.ifEmpty{ 0 }.toString()).toInt()
        val finishKm = (binding.edUpdateFinishLimitationsNechet.text.ifEmpty{ 0 }.toString()).toInt()
        val finishPk = (binding.edUpdatePkFinishLimitationsNechet.text.ifEmpty{ 0 }.toString()).toInt()
        val speed = binding.edUpdateSpeedLimitationsNechet.readLimitationSpeed() ?: return
        val switch = (binding.editLimitationNechetUpdateSwitch.text.ifEmpty{ 0 }.toString()).toInt()

        val item = args.itemLimitationsNechet
        val savedRoute = item.warningRoute
        val start = WarningAddress(startKm, startPk)
        val finish = WarningAddress(finishKm, finishPk)
        val unchanged = start == WarningAddress(item.startNechet, item.picketStartNechet) &&
            finish == WarningAddress(item.finishNechet, item.picketFinishNechet)
        fun save(route: WarningRouteBinding?) {
            val rowId = writeManualLimitation(myDbManagerLimitations) {
                    myDbManagerLimitations.updateDbDataLimitationsNechet(
                        startKm, startPk, finishKm, finishPk, speed, switch, item.idNechet, warningRoute = route,
                    )
            } ?: return
            SharedPref.setValueUpdateStartKm(requireActivity(), startKm)
            SharedPref.setValueUpdateStartPk(requireActivity(), startPk)
            SharedPref.setValueUpdateStartFinish(requireActivity(), finishKm)
            SharedPref.setValueUpdateFinishPk(requireActivity(), finishPk)
            SharedPref.setValueUpdateSpeed(requireActivity(), speed)
            SharedPref.setValueUpdateId(requireActivity(), item.idNechet)
            showSavedWarning(R.id.action_updateLimitationsFragmentNechet_to_listLimitationsFragmentNechet, rowId)
            showToast("Сохранено!")
        }
        if (savedRoute != null && unchanged) {
            save(savedRoute)
            return
        }
        if (saveOnMeasuredRoute(start, oddDirection = true, finish = finish, previous = savedRoute,
                allowUnprofiledLimit = true, save = ::save)) return

        if (validateLegacyLimitationRange(start, finish, oddDirection = true)) save(null)
    }

    override fun onDestroy() {
        super.onDestroy()
        myDbManagerLimitations.closeDb()
    }

    companion object {
        @JvmStatic
        fun newInstance() = UpdateLimitationsFragmentNechet()
    }
}
