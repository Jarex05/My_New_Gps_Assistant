package com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.brake.list

import android.os.Bundle
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.WarningEditorRoutes
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentListBrakeNechetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.brake.MyDbManagerBrake
import androidx.lifecycle.lifecycleScope
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.closeAfterViewJobs
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.loadWarningRouteLabels
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.revealSavedWarning
import kotlinx.coroutines.launch

@Suppress("DEPRECATION")
class ListBrakeFragmentNechet : Fragment() {
    private lateinit var warningRoutes: WarningEditorRoutes
    private lateinit var binding: FragmentListBrakeNechetBinding
    private lateinit var myDbManagerBrake: MyDbManagerBrake
    private val adapterBrakeNechet = AdapterBrakeNechet(ArrayList(), this)

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {

        binding = FragmentListBrakeNechetBinding.inflate(inflater, container, false)

        binding.fbAddBrakeNechet.onEditorClick(R.id.listBrakeFragmentNechet) {
            warningRoutes.openForm(R.id.action_listBrakeFragmentNechet_to_addBrakeFragmentNechet)
        }

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        warningRoutes = WarningEditorRoutes(this, binding.warningEditorRouteButton)
        init(view)
        myDbManagerBrake.openDb()
        closeAfterViewJobs(myDbManagerBrake::closeDb)
    }

    override fun onResume() {
        super.onResume()
        fillAdapter()
    }

    private fun init(v: View) = with(binding) {
        myDbManagerBrake = MyDbManagerBrake(v.context)
        rcBrakeNechet.layoutManager = LinearLayoutManager(requireContext())
        val swapHelper = getSwapMg()
        swapHelper.attachToRecyclerView(rcBrakeNechet)
        rcBrakeNechet.adapter = adapterBrakeNechet
    }

    private fun fillAdapter() {
        viewLifecycleOwner.lifecycleScope.launch {
            val rows = myDbManagerBrake.readDbDataBrakeNechet()
            adapterBrakeNechet.updateBrakeNechet(rows, requireContext().loadWarningRouteLabels(rows.map { it.warningRoute }))
            revealSavedWarning(binding.rcBrakeNechet, adapterBrakeNechet::positionOf)
        }
    }

    override fun onDestroyView() {
        binding.rcBrakeNechet.adapter = null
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
                adapterBrakeNechet.removeItemBrakeNechet(position, myDbManagerBrake)
            }

        })
    }

    companion object {
        @JvmStatic
        fun newInstance() = ListBrakeFragmentNechet()
    }
}