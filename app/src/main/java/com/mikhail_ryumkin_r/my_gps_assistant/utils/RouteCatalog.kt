package com.mikhail_ryumkin_r.my_gps_assistant.utils

import android.content.res.AssetManager
import org.json.JSONArray

internal object RouteCatalog {
    private const val DIRECTORY = "route_catalog"

    data class Route(val title: String, val file: String, val bytes: Long)

    fun read(assets: AssetManager): List<Route> {
        val manifest = assets.open("$DIRECTORY/manifest.json").bufferedReader().use { it.readText() }
        val items = JSONArray(manifest)
        return List(items.length()) { index ->
            val item = items.getJSONObject(index)
            Route(item.getString("title"), item.getString("file"), item.getLong("bytes"))
        }
    }

    fun containsTitle(assets: AssetManager, title: String): Boolean =
        read(assets).any { it.title == title }

    fun assetPath(route: Route): String = "$DIRECTORY/${route.file}"
}
