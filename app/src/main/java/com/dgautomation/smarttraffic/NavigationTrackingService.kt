package com.dgautomation.smarttraffic

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

class NavigationTrackingService : Service() {
    private val fusedLocation by lazy { LocationServices.getFusedLocationProviderClient(this) }
    private var locationCallback: LocationCallback? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTracking()
            return START_NOT_STICKY
        }

        val fineGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fineGranted && !coarseGranted) {
            stopTracking()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (locationCallback == null) {
            locationCallback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    val location = result.lastLocation ?: return
                    val update = Intent(ACTION_LOCATION).setPackage(packageName)
                        .putExtra(EXTRA_LATITUDE, location.latitude)
                        .putExtra(EXTRA_LONGITUDE, location.longitude)
                        .putExtra(EXTRA_ACCURACY, if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && location.hasAccuracy()) location.accuracy else -1f)
                        .putExtra(EXTRA_SPEED, if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && location.hasSpeed()) location.speed else -1f)
                        .putExtra(EXTRA_BEARING, if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && location.hasBearing()) location.bearing else -1f)
                    sendBroadcast(update)
                }
            }
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
                .setMinUpdateIntervalMillis(500L)
                .build()
            fusedLocation.requestLocationUpdates(request, locationCallback!!, Looper.getMainLooper())
                .addOnFailureListener { stopTracking() }
        }
        return START_STICKY
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, NavigationTrackingService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = android.app.PendingIntent.getService(
            this, 1002, stopIntent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) android.app.PendingIntent.FLAG_IMMUTABLE else 0
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_directions)
            .setContentTitle("DG Smart Traffic đang dẫn đường")
            .setContentText("GPS và cảnh báo hành trình vẫn hoạt động khi màn hình tắt.")
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(android.R.drawable.ic_media_pause, "Kết thúc", stopPendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Dẫn đường DG Smart Traffic", NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Thông báo khi DG Smart Traffic đang dẫn đường nền." }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun stopTracking() {
        locationCallback?.let { fusedLocation.removeLocationUpdates(it) }
        locationCallback = null
        sendBroadcast(Intent(ACTION_STOPPED).setPackage(packageName))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    override fun onDestroy() {
        locationCallback?.let { fusedLocation.removeLocationUpdates(it) }
        locationCallback = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_LOCATION = "com.dgautomation.smarttraffic.NAV_LOCATION"
        const val ACTION_STOP = "com.dgautomation.smarttraffic.STOP_NAVIGATION"
        const val ACTION_STOPPED = "com.dgautomation.smarttraffic.NAV_STOPPED"
        const val EXTRA_LATITUDE = "latitude"
        const val EXTRA_LONGITUDE = "longitude"
        const val EXTRA_ACCURACY = "accuracy"
        const val EXTRA_SPEED = "speed"
        const val EXTRA_BEARING = "bearing"
        private const val CHANNEL_ID = "dg_navigation_channel"
        private const val NOTIFICATION_ID = 7101
    }
}
