package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.Canvas
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.View.OnClickListener
import android.view.ViewGroup
import android.widget.Switch
import androidx.activity.OnBackPressedCallback
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.mikhail_ryumkin_r.my_gps_assistant.MainActivity
import com.mikhail_ryumkin_r.my_gps_assistant.MainApp
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentHomeBinding
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.TrackItemChet
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationModel.LocationModel
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MyLocationService
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.NavigationGpsWatchdog
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MileageBackupRoute
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MileageSnapshot
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteMileageBackup
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteMileageStore
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningProfile
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.withKnownMileageSections
import com.mikhail_ryumkin_r.my_gps_assistant.mainViewModels.MainViewModel
import com.mikhail_ryumkin_r.my_gps_assistant.utils.DialogManager
import com.mikhail_ryumkin_r.my_gps_assistant.utils.LongTrack
import com.mikhail_ryumkin_r.my_gps_assistant.utils.SharedPref
import com.mikhail_ryumkin_r.my_gps_assistant.utils.checkPermission
import com.mikhail_ryumkin_r.my_gps_assistant.utils.showToast
import com.mikhail_ryumkin_r.my_gps_assistant.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import java.io.IOException
import java.io.File
import kotlin.getValue
import kotlin.math.roundToInt
import kotlin.text.toDouble

@Suppress("DEPRECATION")
class HomeFragment : Fragment() {
    private var routeOverlays = emptyList<Polyline>()
    private var trainOverlay: Polyline? = null
    private var trainExpiryJob: Job? = null
    private var isServiceRunning = false
    private var mileageDialog: RouteMileageDialog? = null
    private var mileageDialogJob: Job? = null
    private var mileageDocumentRouteId: Int? = null
    private lateinit var pLauncher: ActivityResultLauncher<Array<String>>
    // # Кодекс: у каждой строки ограничения собственный индикатор проезда.
    private val limitationsAdapter = ActiveLimitationsAdapter()
    // # Кодекс: Для каждого загруженного маршрута используется отдельный список точек.
    private var displayedRoutePoints: List<GeoPoint>? = null
    private var longRouteReference: String? = null
    private var longRouteIndex: LongTrack? = null
    private var routeRenderJob: Job? = null
    private val routeMapListener = object : MapListener {
        override fun onScroll(event: ScrollEvent): Boolean {
            renderLongRoute()
            return false
        }

        override fun onZoom(event: ZoomEvent): Boolean {
            renderLongRoute()
            return false
        }
    }
    private lateinit var mLocOverlay: MyLocationNewOverlay

    @SuppressLint("UseSwitchCompatOrMaterialCode")
    private lateinit var switch: Switch
    private lateinit var binding: FragmentHomeBinding

    private val model: MainViewModel by activityViewModels{
        MainViewModel.ViewModelFactory((requireContext().applicationContext as MainApp).database)
    }

    private val exportMileageDocument = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> handleMileageDocument(uri, export = true) }

    private val importMileageDocument = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> handleMileageDocument(uri, export = false) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mileageDocumentRouteId = savedInstanceState?.getInt(MILEAGE_DOCUMENT_ROUTE)?.takeIf { it > 0 }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        mileageDocumentRouteId?.let { outState.putInt(MILEAGE_DOCUMENT_ROUTE, it) }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        settingsOsm()
        binding = FragmentHomeBinding.inflate(inflater, container, false)

        return binding.root
    }

    override fun onDestroyView() {
        mileageDialogJob?.cancel()
        mileageDialogJob = null
        mileageDialog?.dismiss()
        mileageDialog = null
        // # Кодекс: принимаем события GPS только пока существует экран.
        LocalBroadcastManager.getInstance(requireContext()).unregisterReceiver(receiver)
        binding.map.removeMapListener(routeMapListener)
        clearTrainOverlay()
        routeRenderJob?.cancel()
        routeRenderJob = null
        binding.map.overlays.removeAll(routeOverlays.toSet())
        routeOverlays = emptyList()
        displayedRoutePoints = null
        longRouteReference = null
        longRouteIndex = null
        binding.activeLimitations.adapter = null
        super.onDestroyView()
    }

    private fun settingsOsm() {
        Configuration.getInstance().load(
            activity as AppCompatActivity,
            activity?.getSharedPreferences("osm_pref", Context.MODE_PRIVATE)
        )
        Configuration.getInstance().userAgentValue = BuildConfig.APPLICATION_ID
    }

    // # Кодекс: Android 12 и новее запрашивает точную геолокацию вместе с приблизительной.
    private val preciseLocationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (hasPreciseLocation()) checkAndRequestBackgroundPermission()
        else showToast(getString(R.string.navigation_gps_no_permission))
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    private val backgroundPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            showToast("Фоновое разрешение успешно получено!")
            getTrack()
//            checkLocationEnabled()
        } else {
            showToast("Фоновый доступ отклонен. Приложение не сможет работать в режиме сна")
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.map.applyMapTheme()
        reserveZoomControlsSpace()
        binding.map.addMapListener(routeMapListener)
        binding.map.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> renderLongRoute() }
        setOnClicks()
        checkServiceState()
        registerLocReceiver()
        binding.activeLimitations.adapter = limitationsAdapter
        // # Кодекс: обновление прогресса не должно мигать при каждом сообщении GPS.
        binding.activeLimitations.itemAnimator = null
        locationUpdate()
        // # Кодекс: Передаём вновь выбранный маршрут работающему сервису.
        model.currentTrack.observe(viewLifecycleOwner) { track ->
            mileageDialogJob?.cancel()
            mileageDialog?.dismiss()
            binding.mileageCorrections.isVisible = track?.id != null
            clearTrainOverlay()
            if (track == null) {
                updatePolyline(arrayListOf())
                return@observe
            }
            if (LongTrack.fileFor(requireContext().filesDir, track.geoPoints) != null) {
                updatePolyline(arrayListOf(), track.geoPoints)
            } else if (longRouteReference != null) {
                updatePolyline(arrayListOf())
            }
            if (isServiceRunning && (activity as? MainActivity)?.isStartupReady != false) {
                sendRouteToService(track.id)
            }
        }

        switch = binding.switch1

        val v = SharedPref.getValue(requireActivity())

        if (v != 0) {
            switch.isChecked = true
        } else {
            switch.isChecked = false
        }

        switchMain()
    }

    private fun reserveZoomControlsSpace() {
        val icon = ContextCompat.getDrawable(requireContext(), org.osmdroid.library.R.drawable.sharp_add_black_36)
            as? BitmapDrawable ?: return
        // # Кодекс: у кнопок osmdroid нижний отступ равен половине высоты значка.
        val controlsHeight = kotlin.math.ceil(icon.bitmap.width * 1.5).toInt()
        binding.activeLimitations.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            bottomMargin = controlsHeight
        }
    }

    private fun checkAndRequestBackgroundPermission() {
        if (!hasPreciseLocation()) return
        if (::mLocOverlay.isInitialized) mLocOverlay.enableMyLocation() else getTrack()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return

        val backgroundGranted = ContextCompat.checkSelfPermission(
            requireActivity(), Manifest.permission.ACCESS_BACKGROUND_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!backgroundGranted) showBackgroundRationaleDialog()
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun showBackgroundRationaleDialog() {
        AlertDialog.Builder(requireActivity())
            .setTitle("Требуется фоновый доступ")
            .setMessage("Этому приложению необходим доступ к геолокации " +
                    "в фоновом режиме для корректной работы приложения при выключенном экране телефона.\n\n" +
                    "На следующем экране выберите пункт 'Разрешить в любом режиме'.")
            .setPositiveButton("В настройки") { _, _ ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", requireActivity().packageName, null)
                    }
                    startActivity(intent)
                    showToast("Пожалуйста, выберите 'Разрешить в любом режиме'")
                } else {
                    backgroundPermissionLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                }
            }
            .setNegativeButton("Отмена") { dialog, _ ->
                dialog.dismiss()
                showToast("Фоновый режим не активирован")
            }
            .create()
            .show()
    }

    private fun hasPreciseLocation(): Boolean =
        ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun requestPreciseLocation() {
        preciseLocationLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    // # Кодекс: на Android 13 и новее один раз запрашиваем показ состояния навигации в шторке.
    private fun requestNavigationNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val context = requireContext()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) return
        val preferences = context.getSharedPreferences("navigation_ui", Context.MODE_PRIVATE)
        if (preferences.getBoolean("asked_for_notifications", false)) return
        preferences.edit { putBoolean("asked_for_notifications", true) }
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun checkLocationEnabled(){
        val lManager = activity?.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val isEnabled = lManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        if (!isEnabled){
            showToast("Геолокация не включена")
            DialogManager.showLocEnableDialog(
                activity as AppCompatActivity,
                object : DialogManager.Listener{
                    override fun onClick() {
                        startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                    }
                }
            )
        } else {
            checkAndRequestBackgroundPermission()
            showToast("Геолокация включена")
        }
    }

    private fun setOnClicks() = with(binding){
        val listener = onClicks()
        fStartStop.setOnClickListener(listener)
        fCenter.setOnClickListener(listener)
        mileageCorrections.setOnClickListener { showMileageCorrections() }
    }

    private fun showMileageCorrections() {
        val track = model.currentTrack.value ?: return
        val routeId = track.id ?: return
        val filesDir = requireContext().filesDir
        mileageDialogJob?.cancel()
        mileageDialog?.dismiss()
        mileageDialogJob = viewLifecycleOwner.lifecycleScope.launch {
            val ranges = try {
                withContext(Dispatchers.IO) { loadMileageRanges(filesDir, track) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("HomeFragment", "Mileage sections could not be loaded", e)
                showToast(getString(R.string.warning_route_unavailable))
                return@launch
            }
            if (model.currentTrack.value?.id == routeId) openMileageDialog(track, routeId, ranges)
        }
    }

    private suspend fun loadMileageRanges(filesDir: File, track: TrackItemChet): List<IntRange>? {
        if (RouteWarningProfile.forTrack(track)?.mileageUsesSections != true) return null
        val file = LongTrack.fileFor(filesDir, track.geoPoints) ?: return null
        val scope = currentCoroutineContext()
        return LongTrack.read(file).warningDistances(scope::ensureActive).mileageRanges()
    }

    private fun openMileageDialog(track: TrackItemChet, routeId: Int, ranges: List<IntRange>?) {
        mileageDialog = RouteMileageDialog(
            requireActivity(), routeId, track.title,
            exportFile = {
                mileageDocumentRouteId = routeId
                val title = track.title.replace('/', '-').replace('\\', '-')
                val name = getString(R.string.mileage_export_name, title)
                exportMileageDocument.launch(name + RouteMileageBackup.FILE_EXTENSION)
            },
            importFile = {
                mileageDocumentRouteId = routeId
                importMileageDocument.launch(arrayOf("*/*"))
            },
            mileageRanges = ranges,
            profile = RouteWarningProfile.forTrack(track),
        ) {
            val update = model.locationUpdates.value
            val reading = update?.mileageReading
            if (isServiceRunning && update != null && reading != null && reading.routeId == routeId &&
                MyLocationService.isCurrentNavigationUpdate(update) &&
                NavigationGpsWatchdog.isFresh(reading.fixNanos, SystemClock.elapsedRealtimeNanos())
            ) MileageSnapshot(
                reading.routeMeters, reading.section,
                update.mileageDisplay?.takeIf { it.routeId == routeId }?.meters,
            ) else null
        }.also { it.show() }
    }

    private fun handleMileageDocument(uri: Uri?, export: Boolean) {
        val routeId = mileageDocumentRouteId
        mileageDocumentRouteId = null
        if (uri == null) return
        val track = model.currentTrack.value
        if (routeId == null || track == null || track.id != routeId) {
            showToast(getString(R.string.mileage_selection_changed))
            return
        }
        val context = requireContext().applicationContext
        val resolver = context.contentResolver
        val store = RouteMileageStore(context)
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                if (export) {
                    val marks = store.load(routeId)
                    withContext(Dispatchers.IO) {
                        val scope = currentCoroutineContext()
                        val route = MileageBackupRoute.forTrack(context.filesDir, track, scope::ensureActive)
                        val stream = resolver.openOutputStream(uri, "wt") ?: throw IOException("No output stream")
                        stream.buffered().use { RouteMileageBackup(route, marks).writeTo(it) }
                    }
                    showToast(getString(R.string.mileage_export_success))
                } else {
                    val (backup, matches, ranges) = withContext(Dispatchers.IO) {
                        val scope = currentCoroutineContext()
                        val stream = resolver.openInputStream(uri) ?: throw IOException("No input stream")
                        val backup = stream.buffered().use { RouteMileageBackup.readFrom(it) }
                        val matches = backup.route.title == track.title.trim() &&
                            backup.route.matches(MileageBackupRoute.forTrack(context.filesDir, track, scope::ensureActive))
                        Triple(backup, matches, if (matches) loadMileageRanges(context.filesDir, track) else null)
                    }
                    when {
                        model.currentTrack.value?.id != routeId ->
                            showToast(getString(R.string.mileage_selection_changed))
                        !matches ->
                            showToast(getString(R.string.mileage_wrong_route, backup.route.title))
                        else -> {
                            val existing = store.load(routeId).withKnownMileageSections(ranges)
                            val incoming = backup.copy(marks = backup.marks.withKnownMileageSections(ranges))
                            val additions = incoming.additionalMarks(existing)
                            val invalidSection = incoming.marks.any { mark ->
                                val section = mark.section
                                section != null && ranges?.getOrNull(section)?.contains(mark.routeMeters) != true
                            }
                            if (invalidSection || !store.save(routeId, additions + existing)) {
                                showToast(getString(R.string.mileage_import_conflict))
                            } else {
                                showToast(getString(R.string.mileage_import_success, additions.size, backup.marks.size - additions.size))
                                showMileageCorrections()
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("HomeFragment", "Mileage backup failed", e)
                showToast(getString(if (export) R.string.mileage_export_failed else R.string.mileage_import_failed))
            }
        }
    }

    private fun onClicks(): OnClickListener {
        return OnClickListener {
            when(it.id) {
                R.id.fStartStop -> startStopService()
                R.id.fCenter -> centerLocation()
            }
        }
    }

    private fun centerLocation() {
        if (!::mLocOverlay.isInitialized || mLocOverlay !in binding.map.overlays) getTrack()
        mLocOverlay.enableMyLocation()
        mLocOverlay.enableFollowLocation()
    }

    @SuppressLint("DefaultLocale", "UseKtx")
    private fun locationUpdate() = with(binding){
        model.locationUpdates.observe(viewLifecycleOwner){
            // # Кодекс: экран принимает данные только от текущего запуска сервиса.
            if (it == null || !isServiceRunning || !MyLocationService.isCurrentNavigationUpdate(it)) return@observe
            if (it.routePositionUnavailable) {
                tvDistance.text = null
                tvKmPk.setText(R.string.navigation_route_position_unavailable)
                tvSpeed.text = "${String.format("%.0f", 3.6f * it.speed)} км/h"
                clearTrainOverlay()
                activeLimitations.isVisible = false
                tvNoLimitations.isVisible = false
                tvUnresolvedRouteWarnings.isVisible = false
                limitationsAdapter.submitList(emptyList())
                return@observe
            }
            val corrected = it.mileageDisplay
                ?.takeIf { reading -> reading.routeId == model.currentTrack.value?.id }
                ?.meters
            val displayedKm = corrected?.div(1000) ?: (it.distance / 1000f).toDouble()
            val distance = "${String.format("%.3f", displayedKm)} км"
            val kmPk = if (corrected == null) {
                "${it.kmDistance} км ${it.pkDistance} пк"
            } else {
                val meters = corrected.roundToInt()
                "${meters / 1000 + 1} км ${meters % 1000 / 100 + 1} пк"
            }
            val speed = "${String.format("%.0f", 3.6f * it.speed)} км/h"
            tvDistance.text = distance
            tvKmPk.text = kmPk
            tvSpeed.text = speed
            updatePolyline(it.geoPointsTrack, it.longRouteReference)
            updateTrainOverlay(it)
            map.invalidate()

            activeLimitations.isVisible = it.listOgrFakt.isNotEmpty()
            tvUnresolvedRouteWarnings.isVisible = it.unresolvedRouteWarnings > 0
            tvUnresolvedRouteWarnings.text = getString(R.string.warning_unresolved, it.unresolvedRouteWarnings)
            tvNoLimitations.isVisible = it.listOgrFakt.isEmpty() && it.unresolvedRouteWarnings == 0
            limitationsAdapter.submitList(it.listOgrFakt)
        }
    }

    private fun resetUiOnStop() = with(binding) {
        // # Кодекс: сбрасываем сохранённые данные экрана сразу при остановке.
        model.locationUpdates.value = null
        clearTrainOverlay()
        tvDistance.text = null
        tvKmPk.text = null
        tvSpeed.text = null
        limitationsAdapter.submitList(emptyList())
        activeLimitations.isVisible = false
        tvNoLimitations.isVisible = false
        tvUnresolvedRouteWarnings.isVisible = false
        // # Кодекс: Очищаем линию маршрута на карте при сбросе состояния сервиса.
        updatePolyline(arrayListOf())

        // 3. Явно возвращаем видимость переключателю (радиокнопке/свитчу) и скрываем карту/скорость
        switch1.isVisible = true
        map.isVisible = false
        fCenter.isVisible = false
        tvDistance.isVisible = false
        tvSpeed.isVisible = false
        tvKmPk.isVisible = false
    }

    @SuppressLint("ImplicitSamInstance")
    private fun startStopService() {
        if (!isServiceRunning && !MyLocationService.isRunning){
            if (!hasPreciseLocation()) {
                requestPreciseLocation()
                return
            }
            if (!sendRouteToService(model.currentTrack.value?.id)) return
            isServiceRunning = true
            startLocService()
            requestNavigationNotifications()

        } else {
            isServiceRunning = false // Сначала сбрасываем флаг, чтобы заблокировать запоздалые данные из сервиса!

            activity?.let { MyLocationService.stopNavigation(it) }
            binding.fStartStop.setImageResource(R.drawable.is_play)

            resetUiOnStop()

        }
    }

    private fun checkServiceState() = with(binding) {
        isServiceRunning = MyLocationService.hasActiveNavigation
        switch = switch1
        if (isServiceRunning){
            binding.fStartStop.setImageResource(R.drawable.is_stop)

            // Явно скрываем переключатель и показываем рабочие поля
            switch1.isVisible = false
            map.isVisible = true
            fCenter.isVisible = true
            tvDistance.isVisible = true
            tvSpeed.isVisible = true
            tvKmPk.isVisible = true
        } else {
            // Если сервис не запущен при открытии фрагмента — приводим экран в исходное состояние
            fStartStop.setImageResource(R.drawable.is_play)
            resetUiOnStop()
        }
    }

    private fun startLocService() {
        binding.fStartStop.setImageResource(R.drawable.is_stop)
        binding.map.isVisible = true
        model.currentTrack.value?.let { track ->
            if (LongTrack.fileFor(requireContext().filesDir, track.geoPoints) != null) {
                updatePolyline(arrayListOf(), track.geoPoints)
            }
        }

        switch.isVisible = switch.isGone
        binding.fCenter.isGone = binding.fCenter.isVisible
        binding.tvDistance.isGone = binding.tvDistance.isVisible
        binding.tvSpeed.isGone = binding.tvSpeed.isVisible
        binding.tvKmPk.isGone = binding.tvKmPk.isVisible
    }

    // # Кодекс: Передаём идентификатор выбранного маршрута при запуске сервиса и при смене маршрута.
    private fun sendRouteToService(routeId: Int?): Boolean {
        val started = MyLocationService.launcher.start(requireContext()) {
            routeId?.let { putExtra(MyLocationService.EXTRA_ROUTE_ID, it) }
        }
        if (!started) showToast(getString(R.string.gps_start_failed))
        return started
    }

    override fun onResume() {
        super.onResume()
        showRouteLoadFailure()
        if (isServiceRunning != MyLocationService.hasActiveNavigation) checkServiceState()
        if ((activity as? MainActivity)?.isStartupReady != false) checkLocationEnabled()
    }

    // # Кодекс: открываем системные запросы GPS только после снятия экрана подготовки.
    internal fun onStartupReady() {
        if (!isResumed) return
        checkLocationEnabled()
        if (isServiceRunning) model.currentTrack.value?.let {
            if (it.id != MyLocationService.savedNavigationRouteId(requireContext())) sendRouteToService(it.id)
        }
    }

    override fun onPause() {
        super.onPause()

        val fineLocation = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val coarseLocation = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineLocation || coarseLocation) {
            checkAndRequestBackgroundPermission()
        } else {
            return
        }

        Log.d("MyLog150", "onPause")
        if (::mLocOverlay.isInitialized) mLocOverlay.disableMyLocation()

        switch = binding.switch1

        val v = SharedPref.getValue(requireActivity())

        if (v != 0) {
            switch.isChecked = true
        } else {
            switch.isChecked = false
        }
    }

    private fun switchMain() {
        switch = binding.switch1

        switch.setOnClickListener {
            if (switch.isChecked) {
                SharedPref.setValue(requireActivity(), 1)
            } else {
                SharedPref.setValue(requireActivity(), 0)
            }
        }
    }

    private val receiver = object : BroadcastReceiver(){
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == MyLocationService.ROUTE_LOAD_FAILED_INTENT) {
                if (isResumed) showRouteLoadFailure()
                return
            }
            if (intent?.action != MyLocationService.LOC_MODEL_INTENT) return
            val location = intent.getSerializableExtra(MyLocationService.LOC_MODEL_INTENT) as? LocationModel
                ?: return
            if (MyLocationService.isCurrentNavigationUpdate(location)) {
                if (!isServiceRunning) checkServiceState()
                model.locationUpdates.value = location
            }
        }
    }

    private fun registerLocReceiver(){
        val locFilter = IntentFilter(MyLocationService.LOC_MODEL_INTENT).apply {
            addAction(MyLocationService.ROUTE_LOAD_FAILED_INTENT)
        }
        LocalBroadcastManager.getInstance(requireContext()).registerReceiver(receiver, locFilter)
    }

    private fun showRouteLoadFailure() {
        if (!MyLocationService.takeRouteLoadFailure()) return
        checkServiceState()
        showToast(getString(R.string.navigation_route_load_failed))
    }

    private fun getTrack() = with(binding) {

        map.controller.setZoom(13.0)
        val mLocProvider = GpsMyLocationProvider(activity)
        if (::mLocOverlay.isInitialized) {
            mLocOverlay.disableMyLocation()
            map.overlays.remove(mLocOverlay)
        }
        mLocOverlay = object : MyLocationNewOverlay(mLocProvider, map) {
            init {
                setPersonIcon(mDirectionArrowBitmap)
                setPersonAnchor(0.5f, 0.5f)
            }

            override fun drawMyLocation(canvas: Canvas, projection: Projection, lastFix: Location) {
                val track = model.currentTrack.value
                if (!isServiceRunning || track == null) {
                    super.drawMyLocation(canvas, projection, lastFix)
                    return
                }
                val navigation = model.locationUpdates.value
                val bearing = navigation?.takeIf {
                    it.routeId == track.id && MyLocationService.isCurrentNavigationUpdate(it) &&
                        NavigationGpsWatchdog.isFresh(it.trainFixNanos, SystemClock.elapsedRealtimeNanos())
                }?.trainForwardBearing
                val cursorFix = Location(lastFix)
                // # Кодекс: сохраняем GPS-координаты курсора, а поворот берём с линии пути.
                if (bearing == null) cursorFix.removeBearing() else cursorFix.bearing = bearing
                super.drawMyLocation(canvas, projection, cursorFix)
            }
        }
        mLocOverlay.enableMyLocation()
        mLocOverlay.enableFollowLocation()
        map.overlays.add(mLocOverlay)
        map.post { renderLongRoute() }

    }

    // # Кодекс: Заменяем линию на карте после получения нового маршрута от сервиса.
    private fun updatePolyline(points: ArrayList<GeoPoint>, reference: String? = null) {
        if (reference != longRouteReference) {
            routeRenderJob?.cancel()
            routeRenderJob = null
            longRouteReference = reference
            longRouteIndex = null
            displayedRoutePoints = null
            drawRoute(emptyList())
        }
        if (reference != null) {
            if (routeRenderJob == null || routeRenderJob?.isCancelled == true) renderLongRoute()
            return
        }
        if (displayedRoutePoints === points) return
        displayedRoutePoints = points
        drawRoute(if (points.size >= 2) listOf(points) else emptyList())
    }

    private fun renderLongRoute() {
        val reference = longRouteReference ?: return
        val map = binding.map
        if (map.height == 0 || !map.isVisible) return
        val box = map.boundingBox
        val tolerance = if (map.zoomLevelDouble >= 15.0) {
            0.0
        } else {
            (box.latNorth - box.latSouth) / (map.height * 2.0)
        }
        val file = LongTrack.fileFor(requireContext().filesDir, reference) ?: return
        val cached = longRouteIndex
        routeRenderJob?.cancel()
        routeRenderJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(120)
            try {
                val (index, lines) = withContext(Dispatchers.IO) {
                    val loadedIndex = cached ?: LongTrack.read(file)
                    val jobContext = currentCoroutineContext()
                    val visible = loadedIndex.mapLines(
                        box.latSouth, box.latNorth, box.lonWest, box.lonEast, tolerance, jobContext::ensureActive,
                    )
                    loadedIndex to visible.map { line -> line.map { GeoPoint(it.latitude, it.longitude) } }
                }
                longRouteIndex = index
                drawRoute(lines)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("HomeFragment", "Could not draw long route", e)
                drawRoute(emptyList())
            }
        }
    }

    private fun drawRoute(lines: List<List<GeoPoint>>) {
        val map = binding.map
        map.overlays.removeAll(routeOverlays.toSet())
        routeOverlays = lines.map { points ->
            Polyline(map).apply {
                if (map.isNightMap) outlinePaint.color = Color.rgb(115, 183, 255)
                setPoints(points)
            }
        }
        map.overlays.addAll(0, routeOverlays)
        trainOverlay?.let(::styleTrainOverlay)
        map.invalidate()
    }

    private fun updateTrainOverlay(location: LocationModel) {
        val now = SystemClock.elapsedRealtimeNanos()
        if (location.routeId != model.currentTrack.value?.id || location.trainGeometry.size < 2 ||
            !NavigationGpsWatchdog.isFresh(location.trainFixNanos, now)
        ) {
            clearTrainOverlay()
            return
        }
        val map = binding.map
        val overlay = trainOverlay ?: Polyline(map).also { line ->
            trainOverlay = line
            styleTrainOverlay(line)
            // # Кодекс: состав поверх маршрута, значок местоположения поверх состава.
            map.overlays.add(routeOverlays.size, line)
        }
        overlay.setPoints(location.trainGeometry)
        map.invalidate()
        trainExpiryJob?.cancel()
        val untilExpiry = NavigationGpsWatchdog.TIMEOUT_NANOS - (now - location.trainFixNanos)
        trainExpiryJob = viewLifecycleOwner.lifecycleScope.launch {
            delay((untilExpiry + 999_999L) / 1_000_000L)
            clearTrainOverlay()
        }
    }

    private fun styleTrainOverlay(line: Polyline) {
        val routePaint = routeOverlays.firstOrNull()?.outlinePaint
        val routeColor = ColorUtils.setAlphaComponent(routePaint?.color ?: Color.BLACK, 255)
        val orange = Color.rgb(255, 145, 0)
        val purple = Color.rgb(88, 30, 132)
        val cyan = Color.rgb(0, 213, 230)
        line.outlinePaint.color = if (binding.map.isNightMap) Color.rgb(255, 170, 45)
            else if (ColorUtils.calculateContrast(orange, routeColor) >= 4.5) orange
            else listOf(purple, cyan).maxBy { ColorUtils.calculateContrast(it, routeColor) }
        line.outlinePaint.strokeWidth = (routePaint?.strokeWidth ?: 10f) + 2f
    }

    private fun clearTrainOverlay() {
        trainExpiryJob?.cancel()
        trainExpiryJob = null
        val line = trainOverlay ?: return
        trainOverlay = null
        binding.map.overlays.remove(line)
        binding.map.invalidate()
    }

    companion object {
        private const val MILEAGE_DOCUMENT_ROUTE = "mileage_document_route"

        @JvmStatic
        fun newInstance() = HomeFragment()

    }
}
