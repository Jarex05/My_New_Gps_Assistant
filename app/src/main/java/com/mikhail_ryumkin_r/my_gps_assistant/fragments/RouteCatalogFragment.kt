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
import com.mikhail_ryumkin_r.my_gps_assistant.MainActivity
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentRouteCatalogBinding
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.ItemRouteCatalogBinding
import com.mikhail_ryumkin_r.my_gps_assistant.utils.RouteCatalog

class RouteCatalogFragment : Fragment(R.layout.fragment_route_catalog) {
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
        for (route in routes) {
            val row = ItemRouteCatalogBinding.inflate(layoutInflater, screen.catalogItems, false)
            row.catalogRouteName.text = route.title
            row.catalogImport.contentDescription = getString(R.string.route_catalog_import_named, route.title)
            row.catalogImport.setOnClickListener {
                if (openingRoutes) return@setOnClickListener
                openingRoutes = true
                (requireActivity() as MainActivity).showRoutesForCatalogImport(route.file)
            }
            screen.catalogItems.addView(row.root)
        }
    }
}
