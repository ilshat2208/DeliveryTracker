package com.example.deliverytracker.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.deliverytracker.MainActivity
import com.example.deliverytracker.R
import com.example.deliverytracker.utils.LocationHelper
import kotlinx.coroutines.*

class LocationTrackingService : Service() {

    private val TAG = "LocationService"
    private val CHANNEL_ID = "location_tracking_channel"
    private val NOTIFICATION_ID = 12345

    private lateinit var locationHelper: LocationHelper
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "onCreate")
        locationHelper = LocationHelper(this)

        createNotificationChannel()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // Для Android 10+ нужно указывать тип сервиса
                startForeground(
                    NOTIFICATION_ID,
                    createNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
                Log.d(TAG, "Foreground service started with location type")
            } else {
                startForeground(NOTIFICATION_ID, createNotification())
                Log.d(TAG, "Foreground service started")
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Ошибка запуска foreground service: ${e.message}")
            // Если не получилось запустить foreground, запускаем как обычный сервис
            startService(Intent(this, LocationTrackingService::class.java))
        }

        startLocationTracking()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Отслеживание местоположения",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Канал для сервиса отслеживания местоположения курьера"
            }

            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Сервис доставки")
            .setContentText("Отслеживание местоположения активно")
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun startLocationTracking() {
        Log.d(TAG, "startLocationTracking")
        serviceScope.launch {
            locationHelper.locationFlow.collect { location ->
                Log.d(TAG, "Location: ${location.latitude}, ${location.longitude}")
                // Здесь можно сохранять локации в базу данных
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "onStartCommand")
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        Log.d(TAG, "onDestroy")
        super.onDestroy()
        serviceScope.cancel()
    }
}