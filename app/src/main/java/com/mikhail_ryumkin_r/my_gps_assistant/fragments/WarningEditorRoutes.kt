package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import android.app.AlertDialog
import android.content.Context
import android.os.Bundle
import android.widget.Button
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.mikhail_ryumkin_r.my_gps_assistant.MainApp
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.WarningEditorRoute
import com.mikhail_ryumkin_r.my_gps_assistant.utils.showToast
import kotlinx.coroutines.launch

internal class WarningEditorRoutes(
    private val fragment: Fragment,
    private val button: Button,
    private val inForm: Boolean = false,
) {
    private val context = button.context
    private val prefs = context.getSharedPreferences("warning_editor", Context.MODE_PRIVATE)
    private var routes: List<WarningEditorRoute>? = null
    private var selected = if (inForm) fragment.arguments?.getInt(EDITOR_ROUTE, NONE) ?: NONE
        else prefs.getInt(EDITOR_ROUTE, NONE)
    private var dialog: AlertDialog? = null

    init {
        button.text = context.getString(R.string.warning_editor_choose_route)
        button.isEnabled = false
        button.setOnClickListener { choose() }
        val dao = (context.applicationContext as MainApp).database.getDao()
        fragment.viewLifecycleOwner.lifecycleScope.launch {
            try {
                dao.observeWarningEditorRoutes().collect { available ->
                    if (routes == null) button.isEnabled = true
                    routes = available
                    if (!inForm && available.none { it.id == selected }) {
                        selected = available.singleOrNull()?.id ?: NONE
                        if (selected != NONE) remember(selected)
                    }
                    render()
                }
            } finally {
                dialog?.dismiss()
            }
        }
    }

    fun openForm(action: Int) {
        val available = routes ?: return
        val route = available.firstOrNull { it.id == selected } ?: available.singleOrNull()
        when {
            route != null -> navigate(action, route.id)
            available.isEmpty() -> navigate(action, NONE)
            else -> choose { navigate(action, it) }
        }
    }

    fun routeForSave(): Int? {
        val available = routes ?: return null
        if (available.any { it.id == selected } || (available.isEmpty() && selected == NONE)) return selected
        fragment.showToast(context.getString(R.string.warning_editor_choose_route))
        choose()
        return null
    }

    private fun navigate(action: Int, id: Int) {
        if (id != NONE) remember(id)
        fragment.findNavController().navigate(action, Bundle().apply { putInt(EDITOR_ROUTE, id) })
    }

    private fun choose(onChosen: (Int) -> Unit = {}) {
        val available = routes ?: return
        if (dialog?.isShowing == true) return
        if (available.isEmpty()) {
            fragment.showToast(context.getString(R.string.warning_editor_no_routes))
            return
        }
        val duplicateTitles = available.groupingBy { it.title }.eachCount()
        val labels = available.map {
            if (duplicateTitles.getValue(it.title) == 1) it.title
            else context.getString(R.string.warning_editor_duplicate_title, it.title, it.id)
        }
        dialog = AlertDialog.Builder(context)
            .setTitle(R.string.warning_editor_choose_route)
            .setSingleChoiceItems(labels.toTypedArray(), available.indexOfFirst { it.id == selected }) { window, index ->
                val id = available[index].id
                window.dismiss()
                if (routes?.any { it.id == id } != true || !button.isEnabled) return@setSingleChoiceItems
                selected = id
                if (inForm) fragment.arguments?.putInt(EDITOR_ROUTE, id)
                remember(id)
                render()
                onChosen(id)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun render() {
        val available = routes.orEmpty()
        val route = available.firstOrNull { it.id == selected }
        button.text = when {
            route != null -> context.getString(R.string.warning_editor_current_route, route.title)
            available.isEmpty() && selected == NONE -> context.getString(R.string.warning_list_no_route)
            else -> context.getString(R.string.warning_editor_choose_route)
        }
    }

    private fun remember(id: Int) {
        prefs.edit().putInt(EDITOR_ROUTE, id).apply()
    }

    companion object {
        const val NONE = -1
        private const val EDITOR_ROUTE = "warning_editor_route"
    }
}
