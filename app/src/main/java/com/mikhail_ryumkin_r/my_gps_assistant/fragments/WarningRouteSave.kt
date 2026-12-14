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
    save: (WarningRouteBinding) -> Unit,
): Boolean {
    val context = requireContext()
    val database = (context.applicationContext as MainApp).database
    val model = ViewModelProvider(requireActivity(), MainViewModel.ViewModelFactory(database))[MainViewModel::class.java]
    val selected = model.currentTrack.value
    if (previous == null && RouteWarningProfile.forTitle(selected?.title) == null) return false
    if (!start.isValid || finish?.isValid == false) {
        showToast(getString(R.string.warning_address_invalid))
        return true
    }

    val views = requireView()
    if (views.getTag(R.id.warning_save_running) == true) return true
    views.setTag(R.id.warning_save_running, true)
    viewLifecycleOwner.lifecycleScope.launch {
        try {
            val track = previous?.let { database.getDao().getTrack(it.routeId) } ?: selected
            val id = track?.id
            val profile = RouteWarningProfile.forTitle(track?.title)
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
            if (previous == null && model.currentTrack.value?.id != id) {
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
        }
    }
    return true
}

private suspend fun Fragment.chooseWarningSection(
    profile: RouteWarningProfile,
    options: List<WarningRouteBinding>,
): WarningRouteBinding? = suspendCancellableCoroutine { result ->
    val labels = options.map { option ->
        val start = profile.sectionName(checkNotNull(option.section))
        val finish = option.finishSection
        if (finish == null || finish == option.section) start
        else getString(R.string.warning_section_range, start, profile.sectionName(finish))
    }
    val dialog = AlertDialog.Builder(requireContext())
        .setTitle(R.string.warning_choose_section)
        .setItems(labels.toTypedArray()) { _, index ->
            if (result.isActive) result.resume(options[index])
        }
        .setNegativeButton(android.R.string.cancel, null)
        .create()
    dialog.setOnDismissListener { if (result.isActive) result.resume(null) }
    result.invokeOnCancellation { dialog.dismiss() }
    dialog.show()
}
