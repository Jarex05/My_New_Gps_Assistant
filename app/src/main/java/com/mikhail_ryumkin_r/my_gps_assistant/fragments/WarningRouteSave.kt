package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import android.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.mikhail_ryumkin_r.my_gps_assistant.MainApp
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningProfile
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import com.mikhail_ryumkin_r.my_gps_assistant.mainViewModels.MainViewModel
import com.mikhail_ryumkin_r.my_gps_assistant.utils.LongTrack
import com.mikhail_ryumkin_r.my_gps_assistant.utils.showToast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

internal fun Fragment.saveOnMeasuredRoute(
    start: WarningAddress,
    oddDirection: Boolean,
    finish: WarningAddress? = null,
    previous: WarningRouteBinding? = null,
    allowUnprofiledLimit: Boolean = false,
    newWarningRouteId: Int? = null,
    save: (WarningRouteBinding) -> Unit,
): Boolean {
    val context = requireContext()
    if (newWarningRouteId == WarningEditorRoutes.NONE) return false
    val database = (context.applicationContext as MainApp).database
    val model = ViewModelProvider(requireActivity(), MainViewModel.ViewModelFactory(database))[MainViewModel::class.java]
    val selected = model.currentTrack.value
    val selectedHasProfile = RouteWarningProfile.forTrack(selected) != null
    val bindNewWarning = newWarningRouteId != null
    if (previous == null && !selectedHasProfile && !bindNewWarning) return false
    if (!start.isValid || finish?.isValid == false) {
        showToast(getString(R.string.warning_address_invalid))
        return true
    }

    val views = requireView()
    if (views.getTag(R.id.warning_save_running) == true) return true
    views.setTag(R.id.warning_save_running, true)
    val routeButton = views.findViewById<android.widget.Button>(R.id.warning_editor_route_button)
    routeButton?.isEnabled = false
    viewLifecycleOwner.lifecycleScope.launch {
        try {
            val requestedId = previous?.routeId ?: newWarningRouteId
            val track = if (requestedId == null) selected else database.getDao().getTrack(requestedId)
            val id = track?.id
            val profile = RouteWarningProfile.forTrack(track)
            val routeOnly = previous?.takeIf {
                (finish == null || allowUnprofiledLimit) && it.section == null &&
                    it.finishSection == null && id == it.routeId
            } ?: id?.takeIf { it == newWarningRouteId }?.let {
                WarningRouteBinding(it, section = null)
            }
            if (profile == null && routeOnly != null) {
                val ordered = finish == null || if (oddDirection) start.firstMeter >= finish.firstMeter
                    else start.firstMeter <= finish.firstMeter
                if (ordered) save(routeOnly) else showToast(getString(R.string.warning_address_absent))
                return@launch
            }
            val file = track?.let { LongTrack.fileFor(context.filesDir, it.geoPoints) }
            if (id == null || profile == null || file == null || (previous != null && id != previous.routeId)) {
                showToast(getString(R.string.warning_route_unavailable))
                return@launch
            }
            val options = withContext(Dispatchers.IO) {
                val scope = currentCoroutineContext()
                val distances = LongTrack.read(file).warningDistances(scope::ensureActive)
                if (finish == null) {
                    distances.sectionsFor(start).map { WarningRouteBinding(id, it) }
                } else {
                    distances.rangeSections(start, finish, distances.reverseFor(oddDirection)).map {
                        WarningRouteBinding(id, it.start, it.finish)
                    }
                }
            }
            if (options.isEmpty()) {
                showToast(getString(R.string.warning_address_absent))
                return@launch
            }
            val binding = options.singleOrNull() ?: chooseWarningSection(profile, options) ?: return@launch
            if (requestedId == null && model.currentTrack.value?.id != id) {
                showToast(getString(R.string.warning_route_unavailable))
                return@launch
            }
            save(binding)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            showToast(getString(R.string.warning_route_unavailable))
        } finally {
            views.setTag(R.id.warning_save_running, null)
            routeButton?.isEnabled = true
        }
    }
    return true
}

internal suspend fun Fragment.chooseWarningSection(
    profile: RouteWarningProfile,
    options: List<WarningRouteBinding>,
    title: String = getString(R.string.warning_choose_section),
    suggested: WarningRouteBinding? = null,
): WarningRouteBinding? = suspendCancellableCoroutine { result ->
    val labels = options.map { option ->
        val label = checkNotNull(requireContext().warningSectionLabel(option, profile))
        if (option == suggested) getString(R.string.du61_section_suggested, label) else label
    }
    val dialog = AlertDialog.Builder(requireContext())
        .setTitle(title)
        .setItems(labels.toTypedArray()) { _, index ->
            if (result.isActive) result.resume(options[index])
        }
        .setNegativeButton(android.R.string.cancel, null)
        .create()
    dialog.setOnDismissListener { if (result.isActive) result.resume(null) }
    result.invokeOnCancellation { dialog.dismiss() }
    dialog.show()
}
