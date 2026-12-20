package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.mikhail_ryumkin_r.my_gps_assistant.MainApp
import com.mikhail_ryumkin_r.my_gps_assistant.mainViewModels.MainViewModel
import com.mikhail_ryumkin_r.my_gps_assistant.MainActivity
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentRouteCatalogBinding
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.ItemRouteCatalogBinding
import com.mikhail_ryumkin_r.my_gps_assistant.utils.RouteCatalog

class RouteCatalogFragment : Fragment(R.layout.fragment_route_catalog) {
    private val model: MainViewModel by activityViewModels {
        MainViewModel.ViewModelFactory((requireContext().applicationContext as MainApp).database)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val screen = FragmentRouteCatalogBinding.bind(view)
        val routes = try {
            RouteCatalog.read(requireContext().assets)
        } catch (e: Exception) {
            Log.w("RouteCatalogFragment", "Не удалось открыть каталог маршрутов", e)
            emptyList()
        }
        screen.catalogUnavailable.isVisible = routes.isEmpty()
        screen.catalogSource.isVisible = routes.isNotEmpty()
        screen.catalogSource.setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.openstreetmap.org/copyright")))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(requireContext(), R.string.route_catalog_source, Toast.LENGTH_SHORT).show()
            }
        }

        var openingRoutes = false
        val rows = routes.map { route ->
            val row = ItemRouteCatalogBinding.inflate(layoutInflater, screen.catalogItems, false)
            row.catalogRouteName.text = route.title
            row.catalogImport.isEnabled = false
            row.catalogImport.setOnClickListener {
                if (openingRoutes || route.title in model.catalogTitles.value.orEmpty()) return@setOnClickListener
                openingRoutes = true
                (requireActivity() as MainActivity).showRoutesForCatalogImport(route.file)
            }
            screen.catalogItems.addView(row.root)
            route to row
        }
        model.catalogTitles.observe(viewLifecycleOwner) { installedTitles ->
            val installed = installedTitles.toSet()
            for ((route, row) in rows) {
                val added = route.title in installed
                row.catalogImport.isEnabled = !added
                row.catalogImport.alpha = if (added) 0.55f else 1f
                row.catalogImport.setText(if (added) R.string.route_catalog_added else R.string.route_catalog_import)
                row.catalogImport.contentDescription = getString(
                    if (added) R.string.route_catalog_added_named else R.string.route_catalog_import_named,
                    route.title,
                )
            }
        }
    }
}
