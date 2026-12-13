package com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.redacktor.list

import android.os.Bundle
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.onEditorClick
import androidx.recyclerview.widget.RecyclerView
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentListRedacktorNechetBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.redacktor.MyDbManagerRedacktor
import androidx.lifecycle.lifecycleScope
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.closeAfterViewJobs
import kotlinx.coroutines.launch

@Suppress("DEPRECATION")
class ListRedacktorFragmentNechet : Fragment() {
    private lateinit var binding: FragmentListRedacktorNechetBinding
    private lateinit var myDbManagerRedacktor: MyDbManagerRedacktor
    private val adapterRedacktorNechet = AdapterRedacktorNechet(ArrayList(), this)


    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentListRedacktorNechetBinding.inflate(inflater, container, false)

        binding.fbAddRedacktorNechet.onEditorClick(R.id.listRedacktorFragmentNechet) {
            findNavController().navigate(R.id.action_listRedacktorFragmentNechet_to_addRedacktorFragmentNechet)
        }

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        init(view)
        myDbManagerRedacktor.openDb()
        closeAfterViewJobs(myDbManagerRedacktor::closeDb)
    }

    override fun onResume() {
        super.onResume()
        fillAdapter()
    }

    private fun init(v: View) = with(binding) {
        myDbManagerRedacktor = MyDbManagerRedacktor(v.context)
        rcRedacktorNechet.layoutManager = LinearLayoutManager(requireContext())
        val swapHelper = getSwapMg()
        swapHelper.attachToRecyclerView(rcRedacktorNechet)
        rcRedacktorNechet.adapter =adapterRedacktorNechet
    }

    private fun fillAdapter(){
        viewLifecycleOwner.lifecycleScope.launch {
            adapterRedacktorNechet.updateAdapterNechet(myDbManagerRedacktor.readDbDataRedacktorNechet())
        }
    }

    override fun onDestroyView() {
        binding.rcRedacktorNechet.adapter = null
        super.onDestroyView()
    }

    private fun getSwapMg() : ItemTouchHelper{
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
                adapterRedacktorNechet.removeItemNechet(position, myDbManagerRedacktor)
            }

        })
    }

    companion object {
        @JvmStatic
        fun newInstance() = ListRedacktorFragmentNechet()
    }
}