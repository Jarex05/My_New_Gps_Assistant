package com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.customField.list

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
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentListCustomFieldNechetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.customField.MyDbManagerCustomField
import androidx.lifecycle.lifecycleScope
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.closeAfterViewJobs
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.loadWarningRouteLabels
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.revealSavedWarning
import kotlinx.coroutines.launch

class ListCustomFieldFragmentNechet : Fragment() {
    private lateinit var warningRoutes: WarningEditorRoutes
    private lateinit var binding: FragmentListCustomFieldNechetBinding
    private lateinit var myDbManagerCustomField: MyDbManagerCustomField
    private val adapterCustomFieldNechet = AdapterCustomFieldNechet(ArrayList(), this)

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        binding = FragmentListCustomFieldNechetBinding.inflate(inflater, container, false)

        binding.fbAddCustomFieldNechet.onEditorClick(R.id.listCustomFieldFragmentNechet) {
            warningRoutes.openForm(R.id.action_listCustomFieldFragmentNechet_to_addCustomFieldFragmentNechet)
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
        rcCustomFieldNechet.layoutManager = LinearLayoutManager(requireContext())
        val swapHelper = getSwapMg()
        swapHelper.attachToRecyclerView(rcCustomFieldNechet)
        rcCustomFieldNechet.adapter = adapterCustomFieldNechet
    }

    private fun fillAdapter() {
        viewLifecycleOwner.lifecycleScope.launch {
            val rows = myDbManagerCustomField.readDbDataCustomFieldNechet()
            adapterCustomFieldNechet.updateCustomFieldNechet(rows, requireContext().loadWarningRouteLabels(rows.map { it.warningRoute }))
            revealSavedWarning(binding.rcCustomFieldNechet, adapterCustomFieldNechet::positionOf)
        }
    }

    override fun onDestroyView() {
        binding.rcCustomFieldNechet.adapter = null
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
                adapterCustomFieldNechet.removeItemCustomFieldNechet(position, myDbManagerCustomField)
            }

        })
    }

    companion object {
        @JvmStatic
        fun newInstance() = ListCustomFieldFragmentNechet()
    }
}