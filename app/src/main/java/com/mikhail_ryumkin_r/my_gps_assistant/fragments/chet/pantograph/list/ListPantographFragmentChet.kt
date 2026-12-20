package com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.pantograph.list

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
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentListPantographChetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.pantograph.MyDbManagerPantograph
import androidx.lifecycle.lifecycleScope
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.closeAfterViewJobs
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.loadWarningRouteLabels
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.revealSavedWarning
import kotlinx.coroutines.launch

@Suppress("DEPRECATION")
class ListPantographFragmentChet : Fragment() {
    private lateinit var warningRoutes: WarningEditorRoutes
    private lateinit var binding: FragmentListPantographChetBinding
    private lateinit var myDbManagerPantograph: MyDbManagerPantograph
    private val adapterPantographChet = AdapterPantographChet(ArrayList(), this)

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentListPantographChetBinding.inflate(inflater, container, false)

        binding.fbAddPantographChet.onEditorClick(R.id.listPantographFragmentChet) {
            warningRoutes.openForm(R.id.action_listPantographFragmentChet_to_addPantographFragmentChet)
        }

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        warningRoutes = WarningEditorRoutes(this, binding.warningEditorRouteButton)
        init(view)
        myDbManagerPantograph.openDb()
        closeAfterViewJobs(myDbManagerPantograph::closeDb)
    }

    override fun onResume() {
        super.onResume()
        fillAdapter()
    }

    private fun init(v: View) = with(binding) {
        myDbManagerPantograph = MyDbManagerPantograph(v.context)
        rcPantographChet.layoutManager = LinearLayoutManager(requireContext())
        val swapHelper = getSwapMg()
        swapHelper.attachToRecyclerView(rcPantographChet)
        rcPantographChet.adapter = adapterPantographChet
    }

    private fun fillAdapter() {
        viewLifecycleOwner.lifecycleScope.launch {
            val rows = myDbManagerPantograph.readDbDataPantographChet()
            adapterPantographChet.updatePantographChet(rows, requireContext().loadWarningRouteLabels(rows.map { it.warningRoute }))
            revealSavedWarning(binding.rcPantographChet, adapterPantographChet::positionOf)
        }
    }

    override fun onDestroyView() {
        binding.rcPantographChet.adapter = null
        super.onDestroyView()
    }

    private fun getSwapMg() : ItemTouchHelper {
        return ItemTouchHelper(object :
            ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.RIGHT or ItemTouchHelper.LEFT) {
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
                adapterPantographChet.removeItemPantographChet(
                    position,
                    myDbManagerPantograph
                )
            }

        })
    }

    companion object {
        @JvmStatic
        fun newInstance() = ListPantographFragmentChet()
    }
}