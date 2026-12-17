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
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentUpdateLimitationsChetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.MyDbManagerLimitations
import com.mikhail_ryumkin_r.my_gps_assistant.utils.SharedPref
import com.mikhail_ryumkin_r.my_gps_assistant.utils.showToast
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.readLimitationSpeed
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.saveOnMeasuredRoute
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

    override fun onResume() {
        super.onResume()
        myDbManagerLimitations.openDb()
    }

    private fun updateChet() {
        val startKm = (binding.edUpdateStartLimitationsChet.text.ifEmpty{ 0 }.toString()).toInt()
        val startPk = (binding.edUpdatePkStartLimitationsChet.text.ifEmpty{ 0 }.toString()).toInt()
        val finishKm = (binding.edUpdateFinishLimitationsChet.text.ifEmpty{ 0 }.toString()).toInt()
        val finishPk = (binding.edUpdatePkFinishLimitationsChet.text.ifEmpty{ 0 }.toString()).toInt()
        val speed = binding.edUpdateSpeedLimitationsChet.readLimitationSpeed() ?: return
        val switch = (binding.editLimitationChetUpdateSwitch.text.ifEmpty{ 0 }.toString()).toInt()

        if (saveOnMeasuredRoute(
                WarningAddress(startKm, startPk),
                oddDirection = false,
                finish = WarningAddress(finishKm, finishPk),
                previous = args.itemLimitationsChet.warningRoute,
            ) { route ->
                myDbManagerLimitations.updateDbDataLimitationsChet(startKm, startPk, finishKm, finishPk, speed, switch, args.itemLimitationsChet.idChet, warningRoute = route)
                SharedPref.setValueChetStart(requireActivity(), startKm)
                findNavController().navigate(R.id.action_updateLimitationsFragmentChet_to_listLimitationsFragmentChet)
                showToast("Сохранено!")
            }) return

        if (startKm != 0 && startPk != 0 && finishKm != 0 && finishPk != 0){
            if (startKm.toString() != "" && startPk.toString() != "" && finishKm.toString() != "" && finishPk.toString() != ""){
                if (startPk.toString() == "1" || startPk.toString() == "2" || startPk.toString() == "3" || startPk.toString() == "4" || startPk.toString() == "5" || startPk.toString() == "6" || startPk.toString() == "7" || startPk.toString() == "8" || startPk.toString() == "9" || startPk.toString() == "10"){
                    if (finishPk.toString() == "1" || finishPk.toString() == "2" || finishPk.toString() == "3" || finishPk.toString() == "4" || finishPk.toString() == "5" || finishPk.toString() == "6" || finishPk.toString() == "7" || finishPk.toString() == "8" || finishPk.toString() == "9" || finishPk.toString() == "10"){
                        if (startKm < finishKm){
                            myDbManagerLimitations.updateDbDataLimitationsChet(startKm, startPk, finishKm, finishPk, speed, switch, args.itemLimitationsChet.idChet)
                            SharedPref.setValueChetStart(requireActivity(), startKm)
                            SharedPref.setValueUpdateStartKm(requireActivity(), startKm)
                            SharedPref.setValueUpdateStartPk(requireActivity(), startPk)
                            SharedPref.setValueUpdateStartFinish(requireActivity(), finishKm)
                            SharedPref.setValueUpdateFinishPk(requireActivity(), finishPk)
                            SharedPref.setValueUpdateSpeed(requireActivity(), speed)
                            SharedPref.setValueUpdateId(requireActivity(), args.itemLimitationsChet.idChet)
                            findNavController().navigate(R.id.action_updateLimitationsFragmentChet_to_listLimitationsFragmentChet)
                            showToast("Сохранено!")
                        }
                        if (startKm == finishKm){
                            if (startPk < finishPk){
                                myDbManagerLimitations.updateDbDataLimitationsChet(startKm, startPk, finishKm, finishPk, speed, switch, args.itemLimitationsChet.idChet)
                                SharedPref.setValueChetStart(requireActivity(), startKm)
                                SharedPref.setValueUpdateStartKm(requireActivity(), startKm)
                                SharedPref.setValueUpdateStartPk(requireActivity(), startPk)
                                SharedPref.setValueUpdateStartFinish(requireActivity(), finishKm)
                                SharedPref.setValueUpdateFinishPk(requireActivity(), finishPk)
                                SharedPref.setValueUpdateSpeed(requireActivity(), speed)
                                SharedPref.setValueUpdateId(requireActivity(), args.itemLimitationsChet.idChet)
                                findNavController().navigate(R.id.action_updateLimitationsFragmentChet_to_listLimitationsFragmentChet)
                                showToast("Сохранено!")
                            }
                            if (startPk == finishPk){
                                myDbManagerLimitations.updateDbDataLimitationsChet(startKm, startPk, finishKm, finishPk, speed, switch, args.itemLimitationsChet.idChet)
                                SharedPref.setValueChetStart(requireActivity(), startKm)
                                SharedPref.setValueUpdateStartKm(requireActivity(), startKm)
                                SharedPref.setValueUpdateStartPk(requireActivity(), startPk)
                                SharedPref.setValueUpdateStartFinish(requireActivity(), finishKm)
                                SharedPref.setValueUpdateFinishPk(requireActivity(), finishPk)
                                SharedPref.setValueUpdateSpeed(requireActivity(), speed)
                                SharedPref.setValueUpdateId(requireActivity(), args.itemLimitationsChet.idChet)
                                findNavController().navigate(R.id.action_updateLimitationsFragmentChet_to_listLimitationsFragmentChet)
                                showToast("Сохранено!")
                            }
                            if (startPk > finishPk){
                                showToast("Некорректные данные!")
                            }
                        }
                        if (startKm > finishKm){
                            showToast("Некорректные данные!")
                        }
                    }
                    else{
                        showToast("Поле 'Пикет' должно содержать число не менее '1' и не более '10'")
                    }
                }
                else{
                    showToast("Поле 'Пикет' должно содержать число не менее '1' и не более '10'")
                }
            }
        } else {
            showToast("Вы не ввели значения для сохранения!")
        }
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