package com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.limitation.add

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentAddLimitationsChetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.MyDbManagerLimitations
import com.mikhail_ryumkin_r.my_gps_assistant.utils.SharedPref
import com.mikhail_ryumkin_r.my_gps_assistant.utils.showToast
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.readLimitationSpeed
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.saveOnMeasuredRoute
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import kotlin.text.ifEmpty

class AddLimitationsFragmentChet : Fragment() {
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
        init(view)
    }

    override fun onResume() {
        super.onResume()
        myDbManagerLimitations.openDb()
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

        if (saveOnMeasuredRoute(
                WarningAddress(startKm, startPk),
                oddDirection = false,
                finish = WarningAddress(finishKm, finishPk),
            ) { route ->
                myDbManagerLimitations.insertToDbLimitationsChet(startKm, startPk, finishKm, finishPk, speed, switch, warningRoute = route)
                SharedPref.setValueChetStart(requireActivity(), startKm)
                findNavController().navigate(R.id.action_addLimitationsFragmentChet_to_listLimitationsFragmentChet)
                showToast("Сохранено!")
            }) return

        if (startKm != 0 && startPk != 0 && finishKm != 0 && finishPk != 0){
            if (startKm.toString() != "" && startPk.toString() != "" && finishKm.toString() != "" && finishPk.toString() != ""){
                if (startPk.toString() == "1" || startPk.toString() == "2" || startPk.toString() == "3" || startPk.toString() == "4" || startPk.toString() == "5" || startPk.toString() == "6" || startPk.toString() == "7" || startPk.toString() == "8" || startPk.toString() == "9" || startPk.toString() == "10"){
                    if (finishPk.toString() == "1" || finishPk.toString() == "2" || finishPk.toString() == "3" || finishPk.toString() == "4" || finishPk.toString() == "5" || finishPk.toString() == "6" || finishPk.toString() == "7" || finishPk.toString() == "8" || finishPk.toString() == "9" || finishPk.toString() == "10"){
                        if (startKm < finishKm){
                            myDbManagerLimitations.insertToDbLimitationsChet(startKm, startPk, finishKm, finishPk, speed, switch)
                            SharedPref.setValueChetStart(requireActivity(), startKm)
                            findNavController().navigate(R.id.action_addLimitationsFragmentChet_to_listLimitationsFragmentChet)
                            showToast("Сохранено!")
                        }
                        if (startKm == finishKm){
                            if (startPk < finishPk){
                                myDbManagerLimitations.insertToDbLimitationsChet(startKm, startPk, finishKm, finishPk, speed, switch)
                                SharedPref.setValueChetStart(requireActivity(), startKm)
                                findNavController().navigate(R.id.action_addLimitationsFragmentChet_to_listLimitationsFragmentChet)
                                showToast("Сохранено!")
                            }
                            if (startPk == finishPk){
                                myDbManagerLimitations.insertToDbLimitationsChet(startKm, startPk, finishKm, finishPk, speed, switch)
                                SharedPref.setValueChetStart(requireActivity(), startKm)
                                findNavController().navigate(R.id.action_addLimitationsFragmentChet_to_listLimitationsFragmentChet)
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
        fun newInstance() = AddLimitationsFragmentChet()
    }
}