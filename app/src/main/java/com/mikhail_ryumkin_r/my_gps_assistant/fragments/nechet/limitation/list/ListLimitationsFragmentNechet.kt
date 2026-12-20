package com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.limitation.list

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
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentListLimitationsNechetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.MyDbManagerLimitations
import androidx.lifecycle.lifecycleScope
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.closeAfterViewJobs
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.loadWarningRouteLabels
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.revealSavedWarning
import kotlinx.coroutines.launch

@Suppress("DEPRECATION")
class ListLimitationsFragmentNechet : Fragment() {
    private lateinit var warningRoutes: WarningEditorRoutes
    private lateinit var binding: FragmentListLimitationsNechetBinding
    private lateinit var myDbManagerLimitations: MyDbManagerLimitations
    private val adapterLimitationsNechet = AdapterLimitationsNechet(ArrayList(), this)

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentListLimitationsNechetBinding.inflate(inflater, container, false)

        binding.fbAddLimitationsNechet.onEditorClick(R.id.listLimitationsFragmentNechet) {
            warningRoutes.openForm(R.id.action_listLimitationsFragmentNechet_to_addLimitationsFragmentNechet)
        }

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        warningRoutes = WarningEditorRoutes(this, binding.warningEditorRouteButton)
        init(view)
        myDbManagerLimitations.openDb()
        closeAfterViewJobs(myDbManagerLimitations::closeDb)
    }

    override fun onResume() {
        super.onResume()
        fillAdapter()
    }

    private fun init(v: View) = with(binding){
        myDbManagerLimitations = MyDbManagerLimitations(v.context)
        rcLimitationsNechet.layoutManager = LinearLayoutManager(requireContext())
        val swapHelper = getSwapMg()
        swapHelper.attachToRecyclerView(rcLimitationsNechet)
        rcLimitationsNechet.adapter = adapterLimitationsNechet
    }

    private fun fillAdapter() {
        viewLifecycleOwner.lifecycleScope.launch {
            val rows = myDbManagerLimitations.readDbDataLimitationsNechet()
            adapterLimitationsNechet.updateLimitationsNechet(rows, requireContext().loadWarningRouteLabels(rows.map { it.warningRoute }))
            revealSavedWarning(binding.rcLimitationsNechet, adapterLimitationsNechet::positionOf)
        }
    }

    override fun onDestroyView() {
        binding.rcLimitationsNechet.adapter = null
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
                adapterLimitationsNechet.removeItemLimitationsNechet(position, myDbManagerLimitations)
            }

        })
    }

    companion object {
        @JvmStatic
        fun newInstance() = ListLimitationsFragmentNechet()
    }
}