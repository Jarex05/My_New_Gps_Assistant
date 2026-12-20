package com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.customField.list

import android.os.Bundle
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.WarningEditorRoutes
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentListBrakeChetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentListCustomFieldChetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.brake.MyDbManagerBrake
import com.mikhail_ryumkin_r.my_gps_assistant.db.customField.MyDbManagerCustomField
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.brake.list.AdapterBrakeChet
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.brake.list.ListBrakeFragmentChet
import androidx.lifecycle.lifecycleScope
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.closeAfterViewJobs
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.loadWarningRouteLabels
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.revealSavedWarning
import kotlinx.coroutines.launch

class ListCustomFieldFragmentChet : Fragment() {
    private lateinit var warningRoutes: WarningEditorRoutes
    private lateinit var binding: FragmentListCustomFieldChetBinding
    private lateinit var myDbManagerCustomField: MyDbManagerCustomField
    private val adapterCustomFieldChet = AdapterCustomFieldChet(ArrayList(), this)

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        binding = FragmentListCustomFieldChetBinding.inflate(inflater, container, false)

        binding.fbAddCustomFieldChet.onEditorClick(R.id.listCustomFieldFragmentChet) {
            warningRoutes.openForm(R.id.action_listCustomFieldFragmentChet_to_addCustomFieldFragmentChet)
        }

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        warningRoutes = WarningEditorRoutes(this, binding.warningEditorRouteButton)
        init(view)
        myDbManagerCustomField.openDb()
        closeAfterViewJobs(myDbManagerCustomField::closeDb)
    }

    override fun onResume() {
        super.onResume()
        fillAdapter()
    }

    private fun init(v: View) = with(binding) {
        myDbManagerCustomField = MyDbManagerCustomField(v.context)
        rcCustomFieldChet.layoutManager = LinearLayoutManager(requireContext())
        val swapHelper = getSwapMg()
        swapHelper.attachToRecyclerView(rcCustomFieldChet)
        rcCustomFieldChet.adapter = adapterCustomFieldChet
    }

    private fun fillAdapter() {
        viewLifecycleOwner.lifecycleScope.launch {
            val rows = myDbManagerCustomField.readDbDataCustomFieldChet()
            adapterCustomFieldChet.updateCustomFieldChet(rows, requireContext().loadWarningRouteLabels(rows.map { it.warningRoute }))
            revealSavedWarning(binding.rcCustomFieldChet, adapterCustomFieldChet::positionOf)
        }
    }

    override fun onDestroyView() {
        binding.rcCustomFieldChet.adapter = null
        super.onDestroyView()
    }

    private fun getSwapMg() : ItemTouchHelper {
        return ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.RIGHT or ItemTouchHelper.LEFT){
            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder,
            ): Boolean {
                return false
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val position = viewHolder.adapterPosition
                if (position == RecyclerView.NO_POSITION) return
                adapterCustomFieldChet.removeItemCustomFieldChet(position, myDbManagerCustomField)
            }

        })
    }

    companion object {
        @JvmStatic
        fun newInstance() = ListCustomFieldFragmentChet()
    }
}