package com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.redacktor.update

import android.os.Bundle
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentUpdateRedacktorNechetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.redacktor.MyDbManagerRedacktor
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.redacktorValidationError
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.watchRedacktorCorrection
import com.mikhail_ryumkin_r.my_gps_assistant.utils.showToast
import java.util.Locale

class UpdateRedacktorFragmentNechet : Fragment() {
    private lateinit var binding: FragmentUpdateRedacktorNechetBinding
    private val args by navArgs<UpdateRedacktorFragmentNechetArgs>()
    private lateinit var myDbManagerRedacktor: MyDbManagerRedacktor

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentUpdateRedacktorNechetBinding.inflate(inflater, container, false)

        // # Кодекс: используем цифровой формат маршрутных отметок.
        binding.updateStartRedacktorNechet.setText(String.format(Locale.ROOT, "%d", args.itemRedacktorNechet.startNechet))
        binding.updatePkStartRedacktorNechet.setText(String.format(Locale.ROOT, "%d", args.itemRedacktorNechet.picketStartNechet))
        binding.updateMinusRedacktorNechet.setText(args.itemRedacktorNechet.minusNechet)
        binding.updatePlusRedacktorNechet.setText(args.itemRedacktorNechet.plusNechet)

        binding.fbUpdateCancelRedacktorNechet.onEditorClick(R.id.updateRedacktorFragmentNechet) {
            findNavController().navigate(R.id.action_updateRedacktorFragmentNechet_to_listRedacktorFragmentNechet)
        }

        binding.fbUpdateSaveRedacktorNechet.onEditorClick(R.id.updateRedacktorFragmentNechet) {
            updateNechet()
        }

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.updateMinusRedacktorNechet.watchRedacktorCorrection()
        binding.updatePlusRedacktorNechet.watchRedacktorCorrection()
        init(view)
    }

    private fun init(v: View) {
        myDbManagerRedacktor = MyDbManagerRedacktor(v.context)
    }

    override fun onResume() {
        super.onResume()
        myDbManagerRedacktor.openDb()
    }

    private fun updateNechet() {
        val startKm = binding.updateStartRedacktorNechet.text.toString().toIntOrNull() ?: 0
        val startPk = binding.updatePkStartRedacktorNechet.text.toString().toIntOrNull() ?: 0
        val minus = binding.updateMinusRedacktorNechet.text.toString()
        val plus = binding.updatePlusRedacktorNechet.text.toString()

        redacktorValidationError(startKm, startPk, minus, plus)?.let { error ->
            showToast(getString(error))
            return
        }

        myDbManagerRedacktor.updateDbDataRedacktorNechet(startKm, startPk, minus, plus, args.itemRedacktorNechet.idNechet)
        findNavController().navigate(R.id.action_updateRedacktorFragmentNechet_to_listRedacktorFragmentNechet)
    }

    override fun onDestroy() {
        super.onDestroy()
        myDbManagerRedacktor.closeDb()
    }

    companion object {
        @JvmStatic
        fun newInstance() = UpdateRedacktorFragmentNechet()
    }
}