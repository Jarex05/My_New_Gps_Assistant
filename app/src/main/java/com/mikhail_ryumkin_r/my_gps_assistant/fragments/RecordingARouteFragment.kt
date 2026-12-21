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
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.View.OnClickListener
import android.view.ViewGroup
import android.widget.Switch
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.commit
import androidx.lifecycle.lifecycleScope
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.mikhail_ryumkin_r.my_gps_assistant.MainApp
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentRecordingARouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.recordingDistanceKm
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationModel.LocationModelRecording
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MyLocationServiceRecording
import com.mikhail_ryumkin_r.my_gps_assistant.mainViewModels.MainViewModel
import com.mikhail_ryumkin_r.my_gps_assistant.utils.DialogManager
import com.mikhail_ryumkin_r.my_gps_assistant.utils.RECORDING_EDITOR_BACK_STACK
import com.mikhail_ryumkin_r.my_gps_assistant.utils.SharedPref
import com.mikhail_ryumkin_r.my_gps_assistant.utils.checkPermission
import com.mikhail_ryumkin_r.my_gps_assistant.utils.showToast
import com.mikhail_ryumkin_r.my_gps_assistant.BuildConfig
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.redacktor.RedacktorFragmentChet
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.customField.CustomFieldNechetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.redacktor.RedacktorFragmentNechet
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationModel.FragmentModelMinus
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationModel.FragmentModelPlus
import org.osmdroid.config.Configuration
//import org.osmdroid.library.BuildConfig
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import kotlin.getValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Suppress("DEPRECATION")
class RecordingARouteFragment : Fragment() {
    private var pl: Polyline? = null

    private var savePlus50 = 0.0f
    private var saveMinus50 = 0.0f

    private var isServiceRunningRecording = false
    private var saveTrackDialog: AlertDialog? = null
    private var draftChecked = false
    private val draft get() = (requireActivity().application as MainApp).recordingDraft
    private var displayedRecordingPoints = 0
    private var mLocOverlay: MyLocationNewOverlay? = null
    private val pLauncherRecording = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (view == null) return@registerForActivityResult
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_BACKGROUND_LOCATION] == true
        ) {
            initOsmRecording()
            checkLocationEnabledRecording()
        } else {
            showToast("Вы не дали разрешения на использование местоположения!")
        }
    }

    @SuppressLint("UseSwitchCompatOrMaterialCode")
    private lateinit var switchRecording: Switch
    private lateinit var binding: FragmentRecordingARouteBinding

    private val modelRecording: MainViewModel by activityViewModels{
        MainViewModel.ViewModelFactory((requireContext().applicationContext as MainApp).database)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        settingsOsmRecording()
        binding = FragmentRecordingARouteBinding.inflate(inflater, container, false)
        return binding.root
    }

    private fun settingsOsmRecording() {
        Configuration.getInstance().load(
            activity as AppCompatActivity,
            activity?.getSharedPreferences("osm_pref_recording", Context.MODE_PRIVATE)
        )
        Configuration.getInstance().userAgentValue = BuildConfig.APPLICATION_ID
    }

    private fun initOsmRecording() = with(binding){
        if (pl != null) return

        val line = Polyline()
        pl = line
        displayedRecordingPoints = 0
        line.outlinePaint.color = if (mapRecording.isNightMap) Color.rgb(115, 183, 255) else Color.BLUE
        mapRecording.controller.setZoom(20.0)
        val mLocProvider = object : GpsMyLocationProvider(activity) {
            override fun onLocationChanged(location: Location) {
                if (!MyLocationServiceRecording.isRunningRecording) {
                    super.onLocationChanged(location)
                }
            }

            override fun getLastKnownLocation(): Location? {
                if (!MyLocationServiceRecording.isRunningRecording) {
                    return super.getLastKnownLocation()
                }
                return modelRecording.locationUpdatesRecording.value?.geoPointsList?.lastOrNull()?.toRecordingLocation()
            }
        }
        val overlay = MyLocationNewOverlay(mLocProvider, mapRecording)
        mLocOverlay = overlay
        mapRecording.overlays.add(line)
        mapRecording.overlays.add(overlay)
        overlay.enableMyLocation()
        overlay.enableFollowLocation()
        if (MyLocationServiceRecording.isRunningRecording) {
            modelRecording.locationUpdatesRecording.value?.let { updatePolylineRecording(it.geoPointsList) }
        }
    }
    private fun checkLocPermissionRecording(){
        if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q){
            checkPermissionAfter10Recording()
        } else {
            checkPermissionBefore10Recording()
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun checkPermissionAfter10Recording() {
        val hasForegroundLocationPermission
                = ContextCompat.checkSelfPermission(requireActivity(),
            Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

        if (hasForegroundLocationPermission){
            val hasBackgroundLocationPermission
                    = ContextCompat.checkSelfPermission(requireActivity(),
                Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

            if (hasBackgroundLocationPermission){
                initOsmRecording()
                checkLocationEnabledRecording()
            } else {
                pLauncherRecording.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_BACKGROUND_LOCATION
                    )
                )
            }
        } else {
            pLauncherRecording.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            )
        }
    }

    private fun checkPermissionBefore10Recording() {
        if (checkPermission(Manifest.permission.ACCESS_FINE_LOCATION)) {
            initOsmRecording()
            checkLocationEnabledRecording()
        } else {
            pLauncherRecording.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION))
        }
    }

    private fun checkLocationEnabledRecording(){
        val lManager = activity?.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val isEnabled = lManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        if (!isEnabled){
            showToast("Геолокация не включена")
            DialogManager.showLocEnableDialogRecording(
                activity as AppCompatActivity,
                object : DialogManager.ListenerRecording{
                    override fun onClickRecording() {
                        startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                    }

                }
            )
        } else {
            showToast("Геолокация включена")
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.mapRecording.applyMapTheme()

        setOnClicksRecording()
        checkServiceStateRecording()
        registerLocReceiverRecording()
        locationUpdateRecording()
        if (!isServiceRunningRecording && !MyLocationServiceRecording.isStartingRecording) showDraft(recovered = true)

        switchRecording.setOnClickListener {
            val isOdd = switchRecording.isChecked
            SharedPref.setValueRecording(requireContext(), if (isOdd) 1 else 0)
            showRecordingDirection(isOdd)
        }
    }

    private fun setOnClicksRecording() = with(binding){
        val listenerRecording = onClicksRecording()
        fStartStopRecording.setOnClickListener(listenerRecording)
        fCenterRecording.setOnClickListener(listenerRecording)
        savePlus.setOnClickListener(listenerRecording)
        saveMinus.setOnClickListener(listenerRecording)
        bRedacktorChet.setOnClickListener(listenerRecording)
        bRedacktorNechet.setOnClickListener(listenerRecording)
    }

    private fun onClicksRecording(): OnClickListener {
        return OnClickListener {
            when(it.id) {
                R.id.fStartStopRecording -> startStopServiceRecording()
                R.id.fCenterRecording -> centerLocationRecording()
                R.id.savePlus -> savePlus()
                R.id.saveMinus -> saveMinus()
                R.id.bRedacktorChet -> redacktorChet()
                R.id.bRedacktorNechet -> redacktorNechet()
            }
        }
    }

    private fun savePlus() {
        savePlus50 = 10.0f
        val fragmentPlus = FragmentModelPlus(
            savePlus50
        )
        sendFragmentPlus(fragmentPlus)
    }

    private fun sendFragmentPlus(fragmentPlus: FragmentModelPlus){
        val intent = Intent(LOC_MODEL_INTENT_FRAGMENT_PLUS)
        intent.putExtra(LOC_MODEL_INTENT_FRAGMENT_PLUS, fragmentPlus)
        context?.let { LocalBroadcastManager.getInstance(it).sendBroadcast(intent) }
    }

    private fun saveMinus() {
        saveMinus50 = 10.0f
        val fragmentMinus = FragmentModelMinus(
            saveMinus50
        )
        sendFragmentMinusChet(fragmentMinus)
    }

    private fun sendFragmentMinusChet(fragmentMinus: FragmentModelMinus){
        val intent = Intent(LOC_MODEL_INTENT_FRAGMENT_MINUS)
        intent.putExtra(LOC_MODEL_INTENT_FRAGMENT_MINUS, fragmentMinus)
        context?.let { LocalBroadcastManager.getInstance(it).sendBroadcast(intent) }
    }

    private fun redacktorChet() {
        openRecordingEditor(RedacktorFragmentChet.newInstance())
    }

    private fun redacktorNechet() {
        openRecordingEditor(RedacktorFragmentNechet.newInstance())
    }

    private fun openRecordingEditor(editor: Fragment) {
        parentFragmentManager.commit {
            setReorderingAllowed(true)
            replace(R.id.frame_layout, editor)
            setPrimaryNavigationFragment(editor)
            addToBackStack(RECORDING_EDITOR_BACK_STACK)
        }
    }

    private fun centerLocationRecording(){
        val overlay = mLocOverlay ?: return
        overlay.myLocation?.let { binding.mapRecording.controller.animateTo(it) }
        overlay.enableFollowLocation()
    }

    @SuppressLint("DefaultLocale")
    private fun locationUpdateRecording() = with(binding){
        modelRecording.locationUpdatesRecording.observe(viewLifecycleOwner){
            if (it == null || !isServiceRunningRecording) return@observe
            val distanceRecording = getString(
                R.string.recording_distance, String.format("%.3f", it.distance1Recording / 1000.0f)
            )
//            val kmPkRecording = "${it.kmDistanceRecording} км ${it.pkDistanceRecording} пк"
            val speedRecording = getString(R.string.recording_speed, String.format("%.0f", 3.6f * it.speedRecording))
            updatePolylineRecording(it.geoPointsList)
            tvDistanceRecording.text = distanceRecording
            tvSpeedRecording.text = speedRecording
            tvSpeedRecording.contentDescription = null
//            tvKmPkRecording.text = kmPkRecording
        }
    }

    private fun startStopServiceRecording() {
        if (saveTrackDialog?.isShowing == true) return
        if (!isServiceRunningRecording && !MyLocationServiceRecording.isRunningRecording &&
            !MyLocationServiceRecording.isStartingRecording
        ) {
            if (!draftChecked) {
                showDraft(recovered = true)
                return
            }
            if (!checkPermission(Manifest.permission.ACCESS_FINE_LOCATION)) {
                checkLocPermissionRecording()
                return
            }
            if (!MyLocationServiceRecording.launcher.start(requireContext())) {
                showToast(getString(R.string.gps_start_failed))
                return
            }
            showGpsConnecting()
        } else stopRecordingAndShowDraft()
    }

    private fun stopRecordingAndShowDraft() {
        MyLocationServiceRecording.stopRecording(requireContext())
        resetRecordingControls()
        showDraft(recovered = false)
    }

    private fun resetRecordingControls() {
        isServiceRunningRecording = false
        switchRecording.isVisible = true
        binding.mapRecording.isVisible = false
        binding.fCenterRecording.isVisible = false
        binding.recordingGpsConnecting.isVisible = false
        binding.recordingReadouts.isVisible = false
        binding.savePlus.isVisible = false
        binding.saveMinus.isVisible = false
        binding.tvKmPkRecording.isVisible = false
        releaseRecordingPreview()
        binding.fStartStopRecording.setImageResource(R.drawable.is_play_recording)
        binding.fStartStopRecording.contentDescription = getString(R.string.recording_start_button)
    }

    private fun releaseRecordingPreview() {
        modelRecording.locationUpdatesRecording.value = null
        pl?.setPoints(emptyList())
        displayedRecordingPoints = 0
    }

    private fun showDraft(recovered: Boolean) {
        val store = draft
        draftChecked = false
        binding.fStartStopRecording.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                MyLocationServiceRecording.awaitRecordingStop()
                val status = store.status()
                val meters = status.lastMeters
                if (status.incomplete) showToast(getString(R.string.recording_draft_write_failed))
                if (meters == null) {
                    draftChecked = true
                    binding.fStartStopRecording.isEnabled = true
                    if (!recovered) showToast(getString(R.string.recording_no_draft_points))
                    return@launch
                }
                saveTrackDialog = DialogManager.showSaveDialog(
                    context = requireContext(),
                    scope = viewLifecycleOwner.lifecycleScope,
                    distance = recordingDistanceKm(meters),
                    missingPickets = status.missingPickets,
                    recovered = recovered,
                    onDismiss = {
                        saveTrackDialog = null
                        draftChecked = true
                        binding.fStartStopRecording.isEnabled = true
                    },
                    discardTrack = store::discard,
                    saveTrack = store::save,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("RecordingDraft", "Не удалось открыть черновик маршрута", e)
                showToast(getString(R.string.recording_draft_read_failed))
                binding.fStartStopRecording.isEnabled = true
            }
        }
    }

    private fun checkServiceStateRecording(){
        switchRecording = binding.switch1Recording
        isServiceRunningRecording = MyLocationServiceRecording.isRunningRecording
        when {
            isServiceRunningRecording -> showActiveRecording()
            MyLocationServiceRecording.isStartingRecording -> showGpsConnecting()
        }
    }

    private fun showGpsConnecting() {
        switchRecording.isVisible = false
        binding.recordingGpsConnecting.isVisible = true
        binding.fStartStopRecording.setImageResource(R.drawable.is_stop_recording)
        binding.fStartStopRecording.contentDescription = getString(android.R.string.cancel)
    }

    private fun showActiveRecording() {
        binding.recordingGpsConnecting.isVisible = false
        binding.fStartStopRecording.setImageResource(R.drawable.is_stop_recording)
        binding.fStartStopRecording.contentDescription = getString(R.string.recording_stop_button)
        switchRecording.isVisible = false
        binding.mapRecording.isVisible = true
        binding.fCenterRecording.isVisible = true
        binding.recordingReadouts.isVisible = true
        binding.savePlus.isVisible = true
        binding.saveMinus.isVisible = true
        binding.tvKmPkRecording.isVisible = true
    }

    @SuppressLint("ObsoleteSdkInt")
    private fun startLocServiceRecording() {
        // # Кодекс: новый сеанс начинает новую линию и новый снимок записи.
        pl?.setPoints(emptyList())
        displayedRecordingPoints = 0
        modelRecording.locationUpdatesRecording.value = null
        binding.tvDistanceRecording.text = getString(R.string.recording_distance, "—")
        binding.tvSpeedRecording.text = getString(R.string.recording_speed, "—")
        binding.tvSpeedRecording.contentDescription = getString(R.string.navigation_gps_waiting)
        showActiveRecording()
    }

    override fun onResume() {
        super.onResume()
        showRecordingDirection(SharedPref.getValueRecording(requireContext()) != 0)
        checkLocPermissionRecording()
    }

    private fun showRecordingDirection(isOdd: Boolean) {
        switchRecording.isChecked = isOdd
        binding.bRedacktorChet.isVisible = !isOdd
        binding.bRedacktorNechet.isVisible = isOdd
    }

    private val receiverRecording = object : BroadcastReceiver(){
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == MyLocationServiceRecording.RECORDING_STARTED) {
                if (!isServiceRunningRecording && MyLocationServiceRecording.isRunningRecording) {
                    isServiceRunningRecording = true
                    startLocServiceRecording()
                }
                return
            }
            if (intent?.action == MyLocationServiceRecording.RECORDING_START_FAILED) {
                if (!MyLocationServiceRecording.isStartingRecording && !MyLocationServiceRecording.isRunningRecording &&
                    binding.recordingGpsConnecting.isVisible
                ) {
                    resetRecordingControls()
                    showDraft(recovered = true)
                }
                return
            }
            if (isServiceRunningRecording && intent?.action == MyLocationServiceRecording.RECORDING_DRAFT_WRITE_FAILED) {
                stopRecordingAndShowDraft()
                return
            }
            if (isServiceRunningRecording && intent?.action == MyLocationServiceRecording.LOC_MODEL_INTENT_RECORDING){
                val locModel = intent.getSerializableExtra(MyLocationServiceRecording.LOC_MODEL_INTENT_RECORDING) as LocationModelRecording
                modelRecording.locationUpdatesRecording.value = locModel
            }
        }
    }

    private fun registerLocReceiverRecording(){
        val locFilter = IntentFilter(MyLocationServiceRecording.LOC_MODEL_INTENT_RECORDING).apply {
            addAction(MyLocationServiceRecording.RECORDING_STARTED)
            addAction(MyLocationServiceRecording.RECORDING_START_FAILED)
            addAction(MyLocationServiceRecording.RECORDING_DRAFT_WRITE_FAILED)
        }
        LocalBroadcastManager.getInstance(activity as AppCompatActivity)
            .registerReceiver(receiverRecording, locFilter)
    }

    // # Кодекс: обновление показаний без новой GPS-точки не дублирует вершину линии.
    private fun updatePolylineRecording(list: List<GeoPoint>) {
        val polyline = pl ?: return
        if (list.size == displayedRecordingPoints) return
        if (list.size < displayedRecordingPoints) {
            polyline.setPoints(emptyList())
            displayedRecordingPoints = 0
        }
        for (index in displayedRecordingPoints until list.size) {
            polyline.addPoint(list[index])
        }
        displayedRecordingPoints = list.size
        // # Кодекс: Пока идёт запись, метка и линия следуют за одними и теми же принятыми точками.
        if (MyLocationServiceRecording.isRunningRecording) {
            list.lastOrNull()?.let { mLocOverlay?.onLocationChanged(it.toRecordingLocation(), null) }
        }
        binding.mapRecording.invalidate()
    }

    private fun GeoPoint.toRecordingLocation() = Location("route-recording").also {
        it.latitude = latitude
        it.longitude = longitude
    }

    // # Кодекс: закрываем диалог при уничтожении экрана записи.
    override fun onDestroyView() {
        saveTrackDialog?.dismiss()
        saveTrackDialog = null
        LocalBroadcastManager.getInstance(requireContext()).unregisterReceiver(receiverRecording)
        // # Кодекс: MapView сам освобождает слои при отсоединении окна.
        mLocOverlay?.takeIf { it.isMyLocationEnabled }?.disableMyLocation()
        mLocOverlay = null
        pl = null
        if (!MyLocationServiceRecording.isRunningRecording) modelRecording.locationUpdatesRecording.value = null
        super.onDestroyView()
    }

    companion object {
        @JvmStatic
        fun newInstance() = RecordingARouteFragment()

        const val LOC_MODEL_INTENT_FRAGMENT_PLUS = "fragment_intent_plus"
        const val LOC_MODEL_INTENT_FRAGMENT_MINUS = "fragment_intent_minus"
    }
}
