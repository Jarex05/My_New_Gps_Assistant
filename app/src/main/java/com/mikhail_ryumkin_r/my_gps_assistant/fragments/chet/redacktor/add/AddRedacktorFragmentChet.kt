package com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.redacktor.add

import android.os.Bundle
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.navigation.fragment.findNavController
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentAddRedacktorChetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.redacktor.MyDbManagerRedacktor
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.redacktorValidationError
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.watchRedacktorCorrection
import com.mikhail_ryumkin_r.my_gps_assistant.utils.showToast

class AddRedacktorFragmentChet : Fragment() {
    private lateinit var binding: FragmentAddRedacktorChetBinding
    private lateinit var myDbManagerRedacktor: MyDbManagerRedacktor

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentAddRedacktorChetBinding.inflate(inflater, container, false)

        binding.fbSaveRedacktorChet.onEditorClick(R.id.addRedacktorFragmentChet) {
            onClickSave()
        }

        binding.fbCancelRedacktorChet.onEditorClick(R.id.addRedacktorFragmentChet) {
            findNavController().navigate(R.id.action_addRedacktorFragmentChet_to_listRedacktorFragmentChet)
        }

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.edMinusRedacktorChet.watchRedacktorCorrection()
        binding.edPlusRedacktorChet.watchRedacktorCorrection()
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
        val startKm = binding.edStartRedacktorChet.text.toString().toIntOrNull() ?: 0
        val startPk = binding.edPkStartRedacktorChet.text.toString().toIntOrNull() ?: 0
        val minus = binding.edMinusRedacktorChet.text.toString()
        val plus = binding.edPlusRedacktorChet.text.toString()

        redacktorValidationError(startKm, startPk, minus, plus)?.let { error ->
            showToast(getString(error))
            return
        }

        myDbManagerRedacktor.insertToDbRedacktorChet(startKm, startPk, minus, plus)
        findNavController().navigate(R.id.action_addRedacktorFragmentChet_to_listRedacktorFragmentChet)
    }

    override fun onDestroy() {
        super.onDestroy()
        myDbManagerRedacktor.closeDb()
    }

    companion object {
        @JvmStatic
        fun newInstance() = AddRedacktorFragmentChet()
    }
}