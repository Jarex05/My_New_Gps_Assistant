package com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.redacktor.add

import android.os.Bundle
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.navigation.fragment.findNavController
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentAddRedacktorNechetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.redacktor.MyDbManagerRedacktor
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.redacktorValidationError
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.watchRedacktorCorrection
import com.mikhail_ryumkin_r.my_gps_assistant.utils.showToast
import kotlin.math.min

class AddRedacktorFragmentNechet : Fragment() {
    private lateinit var binding: FragmentAddRedacktorNechetBinding
    private lateinit var myDbManagerRedacktor: MyDbManagerRedacktor

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentAddRedacktorNechetBinding.inflate(inflater, container, false)

        binding.fbSaveRedacktorNechet.onEditorClick(R.id.addRedacktorFragmentNechet) {
            onClickSave()
        }

        binding.fbCancelRedacktorNechet.onEditorClick(R.id.addRedacktorFragmentNechet) {
            findNavController().navigate(R.id.action_addRedacktorFragmentNechet_to_listRedacktorFragmentNechet)
        }

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.edMinusRedacktorNechet.watchRedacktorCorrection()
        binding.edPlusRedacktorNechet.watchRedacktorCorrection()
        init(view)
    }

    override fun onResume() {
        super.onResume()
        myDbManagerRedacktor.openDb()
    }

    private fun init(v: View) {
        myDbManagerRedacktor = MyDbManagerRedacktor(v.context)
    }

    private fun onClickSave() {
        val startKm = binding.edStartRedacktorNechet.text.toString().toIntOrNull() ?: 0
        val startPk = binding.edPkStartRedacktorNechet.text.toString().toIntOrNull() ?: 0
        val minus = binding.edMinusRedacktorNechet.text.toString()
        val plus = binding.edPlusRedacktorNechet.text.toString()

        redacktorValidationError(startKm, startPk, minus, plus)?.let { error ->
            showToast(getString(error))
            return
        }

        myDbManagerRedacktor.insertToDbRedacktorNechet(startKm, startPk, minus, plus)
        findNavController().navigate(R.id.action_addRedacktorFragmentNechet_to_listRedacktorFragmentNechet)
    }

    override fun onDestroy() {
        super.onDestroy()
        myDbManagerRedacktor.closeDb()
    }

    companion object {
        @JvmStatic
        fun newInstance() = AddRedacktorFragmentNechet()
    }
}