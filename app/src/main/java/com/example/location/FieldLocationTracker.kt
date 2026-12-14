package com.example.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.BatteryManager
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class LiveGpsReading(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val bearingDegrees: Double,
    val speedMps: Double,
    val batteryPercent: Int,
    val timestampMs: Long,
)

class FieldLocationTracker(context: Context) {
    private val appContext = context.applicationContext
    private val fusedClient = LocationServices.getFusedLocationProviderClient(appContext)
    private val batteryManager = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager

    fun readBatteryPercent(): Int {
        val pct = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 100
        return pct.coerceIn(0, 100)
    }

    @SuppressLint("MissingPermission")
    fun observeLocationUpdates(intervalMs: Long = 4000L): Flow<LiveGpsReading> = callbackFlow {
        // Emit last known location immediately if available for fast map centering
        fusedClient.lastLocation.addOnSuccessListener { location: Location? ->
            if (location != null) {
                trySend(location.toReading())
            }
        }

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
            .setMinUpdateIntervalMillis(2000L)
            .setMinUpdateDistanceMeters(2f)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                trySend(loc.toReading())
            }
        }

        fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
            .addOnFailureListener { error ->
                close(error)
            }

        awaitClose {
            fusedClient.removeLocationUpdates(callback)
        }
    }

    private fun Location.toReading(): LiveGpsReading = LiveGpsReading(
        latitude = latitude.coerceIn(-90.0, 90.0),
        longitude = longitude.coerceIn(-180.0, 180.0),
        accuracyMeters = if (hasAccuracy()) accuracy.toDouble().coerceIn(0.0, 10000.0) else 15.0,
        bearingDegrees = if (hasBearing()) bearing.toDouble().coerceIn(0.0, 360.0) else 0.0,
        speedMps = if (hasSpeed()) speed.toDouble().coerceIn(0.0, 200.0) else 0.0,
        batteryPercent = readBatteryPercent(),
        timestampMs = time,
    )
}
