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
                distances.sectionsFor(start).filter { section ->
                    finish == null ||
                        distances.resolveRange(start, finish, section, distances.reverseFor(oddDirection)) != null
                }
            }
            if (options.isEmpty()) {
                showToast(getString(R.string.warning_address_absent))
                return@launch
            }
            val section = options.singleOrNull() ?: chooseWarningSection(profile, options) ?: return@launch
            if (previous == null && model.currentTrack.value?.id != id) {
                showToast(getString(R.string.warning_route_unavailable))
                return@launch
            }
            save(WarningRouteBinding(id, section))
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
    options: List<Int>,
): Int? = suspendCancellableCoroutine { result ->
    val dialog = AlertDialog.Builder(requireContext())
        .setTitle(R.string.warning_choose_section)
        .setItems(options.map(profile::sectionName).toTypedArray()) { _, index ->
            if (result.isActive) result.resume(options[index])
        }
        .setNegativeButton(android.R.string.cancel, null)
        .create()
    dialog.setOnDismissListener { if (result.isActive) result.resume(null) }
    result.invokeOnCancellation { dialog.dismiss() }
    dialog.show()
}
