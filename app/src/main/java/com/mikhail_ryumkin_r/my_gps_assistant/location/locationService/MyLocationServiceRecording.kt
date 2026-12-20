package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority.PRIORITY_HIGH_ACCURACY
import com.mikhail_ryumkin_r.my_gps_assistant.MainActivity
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.db.redacktor.MyDbManagerRedacktor
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.RecordingARouteFragment.Companion.LOC_MODEL_INTENT_FRAGMENT_MINUS
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.RecordingARouteFragment.Companion.LOC_MODEL_INTENT_FRAGMENT_PLUS
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationModel.FragmentModelMinus
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationModel.FragmentModelPlus
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationModel.LocationModelRecording
import com.mikhail_ryumkin_r.my_gps_assistant.utils.SharedPref
import com.mikhail_ryumkin_r.my_gps_assistant.MainApp
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.RecordingDraftPoint
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.RecordingDraftGap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.util.GeoPoint

@Suppress("DEPRECATION")
class MyLocationServiceRecording : Service() {
    private val draft by lazy { (application as MainApp).recordingDraft }
    private var distance1Recording: Double = 0.0
    private var distance2Recording: Double = 0.0
    private val recordingCorrection = RecordingMileageCorrection()
    private var lastRecordedMileage: Double? = null
    private var lastRecordedFixNanos: Long? = null
    private var gapMarkedSinceLastPoint = false
    private lateinit var geoPointsList: ArrayList<GeoPoint>

    var kmDistance: Int = 0
    var pkDistance: Int = 0

    private var faktStartKm: Int = 0
    private var faktFinishKm: Int = 0

    // # Кодекс: используем только метраж и точки, принятые фильтром записи.
    private val gpsFilter = RecordingGpsFilter<Location> { previous, current -> previous.distanceTo(current) }
    private lateinit var locProviderRecording: FusedLocationProviderClient
    private lateinit var locRequestRecording: LocationRequest
    private val recordingScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val recordingEvents = Channel<RecordingEvent>(64)
    private lateinit var recordingWorker: Job
    private var requestingGps = false

    private sealed interface RecordingEvent {
        data class Fix(val location: Location, val update: RecordingGpsFilter.Update) : RecordingEvent
        data class Correction(val meters: Float) : RecordingEvent
    }
    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    private val receiverPlus = object : BroadcastReceiver(){
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == LOC_MODEL_INTENT_FRAGMENT_PLUS){
                val fragmentModelPlus = intent.getSerializableExtra(LOC_MODEL_INTENT_FRAGMENT_PLUS) as FragmentModelPlus
                enqueueRecordingEvent(RecordingEvent.Correction(fragmentModelPlus.savePlus))
            }
        }
    }

    private fun registerLocReceiverPlus(){
        val locFilterPlus = IntentFilter(LOC_MODEL_INTENT_FRAGMENT_PLUS)
        LocalBroadcastManager.getInstance(this)
            .registerReceiver(receiverPlus, locFilterPlus)
    }

    private val receiverMinus = object : BroadcastReceiver(){
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == LOC_MODEL_INTENT_FRAGMENT_MINUS){
                val fragmentModelMinus = intent.getSerializableExtra(LOC_MODEL_INTENT_FRAGMENT_MINUS) as FragmentModelMinus
                enqueueRecordingEvent(RecordingEvent.Correction(-fragmentModelMinus.saveMinus))
            }
        }
    }

    private fun registerLocReceiverMinus(){
        val locFilterMinus = IntentFilter(LOC_MODEL_INTENT_FRAGMENT_MINUS)
        LocalBroadcastManager.getInstance(this)
            .registerReceiver(receiverMinus, locFilterMinus)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val accepted = launcher.accept(intent)
        try {
            startNotificationRecording()
            if (!accepted || intent == null) {
                stopSelf(startId)
                return START_NOT_STICKY
            }
            if (isRunningRecording || requestingGps) return START_NOT_STICKY
            requestingGps = true
            activeRecording = this
            startLocationUpdatesRecording()
        } catch (e: SecurityException) {
            rejectRecording(e)
        } catch (e: IllegalStateException) {
            rejectRecording(e)
        }
        return START_NOT_STICKY
    }

    private fun beginRecording() {
        startNotificationRecording(connected = true)
        requestingGps = false
        distance1Recording = SharedPref.Companion.getValueKmAddd(baseContext).toDouble()
        distance2Recording = SharedPref.Companion.getValueKmAddd(baseContext).toDouble()
        isRunningRecording = true
        recordingWorker = recordingScope.launch {
            try {
                for (event in recordingEvents) {
                    when (event) {
                        is RecordingEvent.Fix -> processRecordingFix(event.location, event.update)
                        is RecordingEvent.Correction -> {
                            distance1Recording += event.meters
                            distance2Recording = distance1Recording
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("RouteRecording", "Не удалось обработать точку записи", e)
                recordingEvents.cancel()
                reportRecordingFailure()
            }
        }
        LocalBroadcastManager.getInstance(applicationContext).sendBroadcast(Intent(RECORDING_STARTED))
    }

    private fun rejectRecording(error: Exception?) {
        Log.w("RouteRecording", "Не удалось запустить запись", error)
        requestingGps = false
        if (activeRecording === this) activeRecording = null
        stopSelf()
        notifyRecordingStartFailed()
    }

    private fun notifyRecordingStartFailed() {
        val message = if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) R.string.navigation_gps_no_permission else R.string.gps_start_failed
        android.widget.Toast.makeText(applicationContext, message, android.widget.Toast.LENGTH_LONG).show()
        LocalBroadcastManager.getInstance(applicationContext).sendBroadcast(Intent(RECORDING_START_FAILED))
    }

    override fun onCreate() {
        super.onCreate()

        geoPointsList = ArrayList()
        initLocationRecording()
        registerLocReceiverPlus()
        registerLocReceiverMinus()
    }

    override fun onDestroy() {
        val interruptedConnection = requestingGps
        requestingGps = false
        isRunningRecording = false
        val broadcasts = LocalBroadcastManager.getInstance(this)
        broadcasts.unregisterReceiver(receiverPlus)
        broadcasts.unregisterReceiver(receiverMinus)
        if (activeRecording === this) activeRecording = null
        recordingEvents.cancel()
        recordingScope.cancel()
        locProviderRecording.removeLocationUpdates(locCallbackRecording)
        // The draft stays in Room when the service releases the map preview.
        geoPointsList = arrayListOf()
        if (interruptedConnection) notifyRecordingStartFailed()
        super.onDestroy()
    }

    private fun enqueueRecordingEvent(event: RecordingEvent) {
        if (isRunningRecording && recordingEvents.trySend(event).isFailure) reportRecordingFailure()
    }

    private fun reportRecordingFailure() {
        stopRecording(this)
        android.widget.Toast.makeText(applicationContext, R.string.recording_draft_write_failed,
            android.widget.Toast.LENGTH_LONG).show()
        LocalBroadcastManager.getInstance(applicationContext)
            .sendBroadcast(Intent(RECORDING_DRAFT_WRITE_FAILED))
    }

    private val locCallbackRecording = object : LocationCallback() {
        override fun onLocationResult(lResult: LocationResult) {
            if (!isRunningRecording) return
            super.onLocationResult(lResult)
            val currentLocationRecording = lResult.lastLocation ?: return
            // # Кодекс: кэшированная точка не должна становиться началом нового отрезка.
            val fixAgeNanos = SystemClock.elapsedRealtimeNanos() - currentLocationRecording.elapsedRealtimeNanos
            if (fixAgeNanos !in 0L..10_000_000_000L) return
            if (currentLocationRecording.latitude !in -90.0..90.0 ||
                currentLocationRecording.longitude !in -180.0..180.0
            ) return

            // # Кодекс: проверяем точность, время и скорость до изменения метража.
            val speedAccuracy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                currentLocationRecording.hasSpeedAccuracy()
            ) currentLocationRecording.speedAccuracyMetersPerSecond else null
            val update = gpsFilter.update(
                RecordingGpsFilter.Fix(
                    point = currentLocationRecording,
                    elapsedRealtimeNanos = currentLocationRecording.elapsedRealtimeNanos,
                    accuracyMeters = if (currentLocationRecording.hasAccuracy()) currentLocationRecording.accuracy else Float.NaN,
                    speedMetersPerSecond = if (currentLocationRecording.hasSpeed()) currentLocationRecording.speed else null,
                    speedAccuracyMetersPerSecond = speedAccuracy
                )
            )
            if (update != null) enqueueRecordingEvent(RecordingEvent.Fix(currentLocationRecording, update))
        }
    }

    private suspend fun processRecordingFix(location: Location, update: RecordingGpsFilter.Update) {
        val gapMillis = update.gapMillis
        if (gapMillis != null && !draft.appendGap(RecordingDraftGap(distance1Recording.toFloat(), gapMillis))) {
            recordingEvents.cancel()
            reportRecordingFailure()
            return
        }
        if (gapMillis != null) gapMarkedSinceLastPoint = true
        if (update.distanceMeters > 0f) {
            val oddDirection = SharedPref.getValueRecording(baseContext) != 0
            applyRecordingCorrections(oddDirection, update.distanceMeters)
            if (oddDirection) calculationKmNechet() else calculationKmChet()
        }

        if (update.recordPoint) {
            val previousMileage = lastRecordedMileage
            val previousFixNanos = lastRecordedFixNanos
            if (!gapMarkedSinceLastPoint && previousMileage != null && previousFixNanos != null &&
                skipsCompleteRecordingPicket(previousMileage, distance1Recording)
            ) {
                val duration = (location.elapsedRealtimeNanos - previousFixNanos) / 1_000_000
                if (!draft.appendGap(RecordingDraftGap(previousMileage.toFloat(), duration))) {
                    recordingEvents.cancel()
                    reportRecordingFailure()
                    return
                }
            }
            if (!draft.append(RecordingDraftPoint(location.latitude, location.longitude, distance1Recording.toFloat()))) {
                recordingEvents.cancel()
                reportRecordingFailure()
                return
            }
            lastRecordedMileage = distance1Recording
            lastRecordedFixNanos = location.elapsedRealtimeNanos
            gapMarkedSinceLastPoint = false
            geoPointsList.add(GeoPoint(location.latitude, location.longitude))
        }

        sendLocDataRecording(LocationModelRecording(
            update.speedMetersPerSecond, distance1Recording.toFloat(), distance2Recording.toFloat(), geoPointsList, kmDistance, pkDistance,
        ))
    }

    private suspend fun applyRecordingCorrections(odd: Boolean, traveledMeters: Float) {
        val rules = if (odd) {
            readRecordingCorrections { readDbDataRedacktorNechet() }.mapNotNull { item ->
                RecordingMileageCorrection.rule(item.idNechet, item.startNechet, item.picketStartNechet,
                    item.minusNechet, item.plusNechet, odd = true)
            }
        } else {
            readRecordingCorrections { readDbDataRedacktorChet() }.mapNotNull { item ->
                RecordingMileageCorrection.rule(item.idChet, item.startChet, item.picketStartChet,
                    item.minusChet, item.plusChet, odd = false)
            }
        }
        distance1Recording = recordingCorrection.advance(distance1Recording, traveledMeters.toDouble(),
            odd, rules).meters
        distance2Recording = distance1Recording
    }

    private suspend fun <T> readRecordingCorrections(read: suspend MyDbManagerRedacktor.() -> T): T =
        withContext(Dispatchers.IO) {
            val database = MyDbManagerRedacktor(applicationContext)
            database.openDb()
            try {
                database.read()
            } finally {
                database.closeDb()
            }
        }

    private fun sendLocDataRecording(locModel: LocationModelRecording){
        val i = Intent(LOC_MODEL_INTENT_RECORDING)
        i.putExtra(LOC_MODEL_INTENT_RECORDING, locModel)
        LocalBroadcastManager.getInstance(applicationContext).sendBroadcast(i)
    }

    @SuppressLint("ObsoleteSdkInt")
    private fun startNotificationRecording(connected: Boolean = isRunningRecording){

        val v = SharedPref.Companion.getValueRecording(baseContext)

        if (v != 0) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nChanel = NotificationChannel(
                    CHANNEL_ID_RECORDING_NECHET,
                    "Location Service",
                    NotificationManager.IMPORTANCE_DEFAULT
                )
                val nManager = getSystemService(NotificationManager::class.java) as NotificationManager
                nManager.createNotificationChannel(nChanel)
            }
            val nIntent = Intent(this, MainActivity::class.java)
            val pIntent = PendingIntent.getActivity(
                this,
                57,
                nIntent,
                PendingIntent.FLAG_MUTABLE
            )
            val notification = NotificationCompat.Builder(
                this,
                CHANNEL_ID_RECORDING_NECHET
            ).setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(if (connected) "Запись маршрута с Нечётным поездом" else getString(R.string.recording_gps_connecting))
                .setContentIntent(pIntent).build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(107, notification, FOREGROUND_SERVICE_TYPE_LOCATION)
            } else {
                startForeground(107, notification)
            }
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nChanel = NotificationChannel(
                    CHANNEL_ID_RECORDING_CHET,
                    "Location Service",
                    NotificationManager.IMPORTANCE_DEFAULT
                )
                val nManager = getSystemService(NotificationManager::class.java) as NotificationManager
                nManager.createNotificationChannel(nChanel)
            }
            val nIntent = Intent(this, MainActivity::class.java)
            val pIntent = PendingIntent.getActivity(
                this,
                56,
                nIntent,
                PendingIntent.FLAG_MUTABLE
            )
            val notification = NotificationCompat.Builder(
                this,
                CHANNEL_ID_RECORDING_CHET
            ).setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(if (connected) "Запись маршрута с Чётным поездом" else getString(R.string.recording_gps_connecting))
                .setContentIntent(pIntent).build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(106, notification, FOREGROUND_SERVICE_TYPE_LOCATION)
            } else {
                startForeground(106, notification)
            }
        }
    }

    private fun initLocationRecording(){
        locRequestRecording = LocationRequest.create()
        locRequestRecording.interval = 1000
        locRequestRecording.fastestInterval = 1000
        locRequestRecording.priority = PRIORITY_HIGH_ACCURACY
        locProviderRecording = LocationServices.getFusedLocationProviderClient(baseContext)

    }

    private fun startLocationUpdatesRecording() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            rejectRecording(null)
            return
        }

        locProviderRecording.requestLocationUpdates(
            locRequestRecording,
            locCallbackRecording,
            Looper.getMainLooper(),
        ).addOnCompleteListener { result ->
            if (!requestingGps) return@addOnCompleteListener
            if (!result.isSuccessful) {
                rejectRecording(result.exception)
            } else {
                try {
                    beginRecording()
                } catch (e: SecurityException) {
                    rejectRecording(e)
                } catch (e: IllegalStateException) {
                    rejectRecording(e)
                }
            }
        }
    }

    private fun calculationKmNechet() {
        var q = 9999001
        var q1 = 9999101
        var q2 = 9999201
        var q3 = 9999301
        var q4 = 9999401
        var q5 = 9999501
        var q6 = 9999601
        var q7 = 9999701
        var q8 = 9999801
        var q9 = 9999901

        var w = 9999099
        var w1 = 9999199
        var w2 = 9999299
        var w3 = 9999399
        var w4 = 9999499
        var w5 = 9999599
        var w6 = 9999699
        var w7 = 9999799
        var w8 = 9999899
        var w9 = 9999999

        var kme = 10000
        var pke = 1

        while (w9 > 0) {
            q -= 1000
            q1 -= 1000
            q2 -= 1000
            q3 -= 1000
            q4 -= 1000
            q5 -= 1000
            q6 -= 1000
            q7 -= 1000
            q8 -= 1000
            q9 -= 1000

            w -= 1000
            w1 -= 1000
            w2 -= 1000
            w3 -= 1000
            w4 -= 1000
            w5 -= 1000
            w6 -= 1000
            w7 -= 1000
            w8 -= 1000
            w9 -= 1000

            kme -= 1

            if (distance1Recording <= w9 && distance1Recording >= q9){
                pke = 10
                kmDistance = kme
                pkDistance = pke

                faktStartKm = w9
                faktFinishKm = q9
            }

            if (distance1Recording <= w8 && distance1Recording >= q8){
                pke = 9
                kmDistance = kme
                pkDistance = pke

                faktStartKm = w8
                faktFinishKm = q8
            }

            if (distance1Recording <= w7 && distance1Recording >= q7){
                pke = 8
                kmDistance = kme
                pkDistance = pke

                faktStartKm = w7
                faktFinishKm = q7
            }

            if (distance1Recording <= w6 && distance1Recording >= q6){
                pke = 7
                kmDistance = kme
                pkDistance = pke

                faktStartKm = w6
                faktFinishKm = q6
            }

            if (distance1Recording <= w5 && distance1Recording >= q5){
                pke = 6
                kmDistance = kme
                pkDistance = pke

                faktStartKm = w5
                faktFinishKm = q5
            }

            if (distance1Recording <= w4 && distance1Recording >= q4){
                pke = 5
                kmDistance = kme
                pkDistance = pke

                faktStartKm = w4
                faktFinishKm = q4
            }

            if (distance1Recording <= w3 && distance1Recording >= q3){
                pke = 4
                kmDistance = kme
                pkDistance = pke

                faktStartKm = w3
                faktFinishKm = q3
            }

            if (distance1Recording <= w2 && distance1Recording >= q2){
                pke = 3
                kmDistance = kme
                pkDistance = pke

                faktStartKm = w2
                faktFinishKm = q2
            }

            if (distance1Recording <= w1 && distance1Recording >= q1){
                pke = 2
                kmDistance = kme
                pkDistance = pke

                faktStartKm = w1
                faktFinishKm = q1
            }

            if (distance1Recording <= w && distance1Recording >= q){
                pke = 1
                kmDistance = kme
                pkDistance = pke

                faktStartKm = w
                faktFinishKm = q
            }
        }
    }

    private fun calculationKmChet() {
        val picket = EvenRoutePicket.at(distance1Recording.toFloat()) ?: return
        kmDistance = picket.kilometer
        pkDistance = picket.picket
        faktStartKm = picket.start
        faktFinishKm = picket.end
    }

    companion object{
        const val LOC_MODEL_INTENT_RECORDING = "loc_model_intent_recording"
        internal const val RECORDING_STARTED = "recording_started"
        internal const val RECORDING_START_FAILED = "recording_start_failed"
        internal const val RECORDING_DRAFT_WRITE_FAILED = "recording_draft_write_failed"
        const val CHANNEL_ID_RECORDING_CHET = "channel_1_Recording_chet"
        const val CHANNEL_ID_RECORDING_NECHET = "channel_1_Recording_nechet"
        internal val launcher = ForegroundLaunch(MyLocationServiceRecording::class.java)
        private var activeRecording: MyLocationServiceRecording? = null
        private var recordingStop: Job? = null
        var isRunningRecording = false
            private set
        internal val isStartingRecording: Boolean
            get() = launcher.starting || activeRecording?.requestingGps == true

        internal fun stopRecording(context: Context) {
            if (recordingStop?.isActive == true) return
            isRunningRecording = false
            val service = activeRecording
            if (service == null) {
                launcher.stop(context)
                return
            }
            if (service.requestingGps) {
                service.requestingGps = false
                launcher.stop(context)
                return
            }
            service.recordingEvents.close()
            recordingStop = service.recordingScope.launch {
                service.recordingWorker.join()
                launcher.stop(service.applicationContext)
            }
        }

        internal suspend fun awaitRecordingStop() {
            recordingStop?.join()
        }
    }
}
