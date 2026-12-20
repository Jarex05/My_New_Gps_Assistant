package com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.redacktor.update

import android.os.Bundle
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentUpdateRedacktorChetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.redacktor.MyDbManagerRedacktor
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.redacktorValidationError
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.watchRedacktorCorrection
import com.mikhail_ryumkin_r.my_gps_assistant.utils.showToast
import java.util.Locale

class UpdateRedacktorFragmentChet : Fragment() {
    private lateinit var binding: FragmentUpdateRedacktorChetBinding
    private val args by navArgs<UpdateRedacktorFragmentChetArgs>()
    private lateinit var myDbManagerRedacktor: MyDbManagerRedacktor

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentUpdateRedacktorChetBinding.inflate(inflater, container, false)

        // # Кодекс: используем цифровой формат маршрутных отметок.
        binding.updateStartRedacktorChet.setText(String.format(Locale.ROOT, "%d", args.itemRedacktorChet.startChet))
        binding.updatePkStartRedacktorChet.setText(String.format(Locale.ROOT, "%d", args.itemRedacktorChet.picketStartChet))
        binding.updateMinusRedacktorChet.setText(args.itemRedacktorChet.minusChet)
        binding.updatePlusRedacktorChet.setText(args.itemRedacktorChet.plusChet)

        binding.fbUpdateCancelRedacktorChet.onEditorClick(R.id.updateRedacktorFragmentChet) {
            findNavController().navigate(R.id.action_updateRedacktorFragmentChet_to_listRedacktorFragmentChet)
        }

        binding.fbUpdateSaveRedacktorChet.onEditorClick(R.id.updateRedacktorFragmentChet) {
            updateChet()
        }

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.updateMinusRedacktorChet.watchRedacktorCorrection()
        binding.updatePlusRedacktorChet.watchRedacktorCorrection()
        init(view)
    }

    private fun init(v: View) {
        myDbManagerRedacktor = MyDbManagerRedacktor(v.context)
    }

    override fun onResume() {
        super.onResume()
        myDbManagerRedacktor.openDb()
    }

    private fun updateChet() {
        val startKm = binding.updateStartRedacktorChet.text.toString().toIntOrNull() ?: 0
        val startPk = binding.updatePkStartRedacktorChet.text.toString().toIntOrNull() ?: 0
        val minus = binding.updateMinusRedacktorChet.text.toString()
        val plus = binding.updatePlusRedacktorChet.text.toString()

        redacktorValidationError(startKm, startPk, minus, plus)?.let { error ->
            showToast(getString(error))
            return
        }

        myDbManagerRedacktor.updateDbDataRedacktorChet(startKm, startPk, minus, plus, args.itemRedacktorChet.idChet)
        findNavController().navigate(R.id.action_updateRedacktorFragmentChet_to_listRedacktorFragmentChet)
    }

    override fun onDestroy() {
        super.onDestroy()
        myDbManagerRedacktor.closeDb()
    }

    companion object {
        @JvmStatic
        fun newInstance() = UpdateRedacktorFragmentChet()
    }
}