package com.example.deliverytracker.utils

import android.content.Context
import android.location.Location
import android.os.Looper
import android.util.Log
import com.google.android.gms.location.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class LocationHelper(private val context: Context) {

    private val TAG = "LocationHelper"
    private val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)

    private val locationRequest = LocationRequest.Builder(
        Priority.PRIORITY_HIGH_ACCURACY,
        2000
    ).apply {
        setMinUpdateIntervalMillis(1000)
        setMaxUpdateDelayMillis(5000)
    }.build()

    private val _locationFlow = MutableSharedFlow<Location>(replay = 0)
    val locationFlow: Flow<Location> = _locationFlow.asSharedFlow()

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(locationResult: LocationResult) {
            locationResult.lastLocation?.let { location ->
                Log.d(TAG, "Новая локация: ${location.latitude}, ${location.longitude}, точность=${location.accuracy}")
                try {
                    _locationFlow.tryEmit(location)
                } catch (e: Exception) {
                    Log.e(TAG, "Ошибка отправки локации: ${e.message}")
                }
            }
        }
    }

    fun startLocationUpdates() {
        try {
            Log.d(TAG, "Запуск обновления локации")
            fusedLocationClient.requestLocationUpdates(
                locationRequest,
                locationCallback,
                Looper.getMainLooper()
            )
        } catch (e: SecurityException) {
            Log.e(TAG, "Ошибка разрешений: ${e.message}")
        }
    }

    fun stopLocationUpdates() {
        Log.d(TAG, "Остановка обновления локации")
        fusedLocationClient.removeLocationUpdates(locationCallback)
    }
}