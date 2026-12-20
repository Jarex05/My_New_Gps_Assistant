package com.mikhail_ryumkin_r.my_gps_assistant.location.locationModel

import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MyLocationService
import org.osmdroid.util.GeoPoint
import java.io.Serializable

data class LocationModel(
    val speed: Float = 0.0f,
    val distance: Float = 0.0f,
    val kmDistance: Int = 0,
    val pkDistance: Int = 0,
    val geoPointsTrack: ArrayList<GeoPoint>,
    val listOgrFakt: MutableList<MyLocationService.ListOgrFakt1> = mutableListOf(),
    val tvKmPkList: String = "",
    val navigationSessionId: Long,
    val longRouteReference: String? = null,
    val trainGeometry: List<GeoPoint> = emptyList(),
    val trainFixNanos: Long = 0L,
    val trainForwardBearing: Float? = null,
    val routeId: Int? = null,
    val mileageReading: MileageReading? = null,
    val mileageDisplay: MileageDisplay? = null,
    val unresolvedRouteWarnings: Int = 0,
    val routePositionUnavailable: Boolean = false,
) : Serializable

data class MileageReading(
    val routeId: Int,
    val fixNanos: Long,
    val routeMeters: Float,
    val section: Int? = null,
) : Serializable

data class MileageDisplay(
    val routeId: Int,
    val meters: Double,
) : Serializable
