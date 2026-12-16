package com.dgautomation.smarttraffic

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.Location
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.LatLng
import java.util.Locale

class MainActivity : AppCompatActivity(), OnMapReadyCallback {
    private lateinit var speedValue: TextView
    private lateinit var gpsStatus: TextView
    private lateinit var mapMessage: TextView
    private lateinit var fusedLocation: com.google.android.gms.location.FusedLocationProviderClient
    private var googleMap: GoogleMap? = null
    private var hasCenteredMap = false

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val location = result.lastLocation ?: return
            updateSpeed(location)
            gpsStatus.text = if (location.hasAccuracy() && location.accuracy <= 35f) {
                "GPS ĐANG HOẠT ĐỘNG"
            } else {
                "GPS ĐANG TÌM TÍN HIỆU"
            }
            googleMap?.let { map ->
                if (!hasCenteredMap) {
                    map.animateCamera(CameraUpdateFactory.newLatLngZoom(
                        LatLng(location.latitude, location.longitude), 16f
                    ))
                    hasCenteredMap = true
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fusedLocation = LocationServices.getFusedLocationProviderClient(this)
        buildScreen()

        val fragment = SupportMapFragment.newInstance()
        supportFragmentManager.beginTransaction()
            .replace(mapContainerId, fragment)
            .commit()
        fragment.getMapAsync(this)

        requestLocationPermissionIfNeeded()
    }

    private var mapContainerId: Int = View.generateViewId()

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(16, 27, 42))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
            setBackgroundColor(Color.rgb(16, 27, 42))
        }
        val brandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        brandRow.addView(label("DG SMART TRAFFIC", 18f, Color.WHITE, true), LinearLayout.LayoutParams(0, -2, 1f))
        gpsStatus = label("ĐANG KHỞI ĐỘNG GPS", 10f, Color.rgb(94, 220, 160), true)
        brandRow.addView(gpsStatus)
        header.addView(brandRow)

        val speedRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, 0)
        }
        val speedColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        speedColumn.addView(label("TỐC ĐỘ HIỆN TẠI", 10f, Color.LTGRAY, true))
        speedValue = label("-- km/h", 38f, Color.WHITE, true)
        speedColumn.addView(speedValue)
        speedRow.addView(speedColumn, LinearLayout.LayoutParams(0, -2, 1f))

        val limitCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(8), dp(18), dp(8))
            setBackgroundColor(Color.rgb(39, 57, 77))
        }
        limitCard.addView(label("GIỚI HẠN", 10f, Color.LTGRAY, true))
        limitCard.addView(label("--", 27f, Color.WHITE, true))
        limitCard.addView(label("km/h", 10f, Color.LTGRAY, false))
        speedRow.addView(limitCard)
        header.addView(speedRow)
        root.addView(header)

        val mapFrame = FrameLayout(this).apply { id = mapContainerId }
        root.addView(mapFrame, LinearLayout.LayoutParams(-1, 0, 1f))

        mapMessage = label(
            "Đang tải bản đồ Google Maps…\nCần cấu hình GOOGLE_MAPS_API_KEY để hiển thị bản đồ.",
            12f, Color.WHITE, false
        ).apply {
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setBackgroundColor(Color.rgb(35, 48, 65))
        }
        val messageParams = FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)
        messageParams.setMargins(dp(12), 0, dp(12), dp(12))
        mapFrame.addView(mapMessage, messageParams)

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(14))
            setBackgroundColor(Color.rgb(16, 27, 42))
        }
        val alerts = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        alerts.addView(infoPill("ĐÈN GIAO THÔNG", "Chưa có dữ liệu"), LinearLayout.LayoutParams(0, -2, 1f))
        alerts.addView(infoPill("CAMERA", "Chưa có dữ liệu"), LinearLayout.LayoutParams(0, -2, 1f))
        footer.addView(alerts)
        footer.addView(label(
            "Giai đoạn 1 • Bản đồ và GPS nền tảng. Cảnh báo giao thông sẽ được triển khai ở các giai đoạn tiếp theo.",
            10f, Color.LTGRAY, false
        ).apply { setPadding(0, dp(10), 0, 0) })
        root.addView(footer)
        setContentView(root)
    }

    private fun infoPill(title: String, value: String): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(9), dp(10), dp(9))
            setBackgroundColor(Color.rgb(39, 57, 77))
            addView(label(title, 9f, Color.LTGRAY, true))
            addView(label(value, 12f, Color.WHITE, true))
        }

    private fun label(text: String, size: Float, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onMapReady(map: GoogleMap) {
        googleMap = map
        map.uiSettings.isZoomControlsEnabled = true
        map.uiSettings.isCompassEnabled = true
        map.uiSettings.isMapToolbarEnabled = false
        mapMessage.text = "Bản đồ Google Maps\nĐang chờ quyền định vị…"
        enableMyLocationIfPermitted()
    }

    private fun requestLocationPermissionIfNeeded() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                LOCATION_PERMISSION_REQUEST
            )
        } else {
            enableMyLocationIfPermitted()
        }
    }

    private fun enableMyLocationIfPermitted() {
        val map = googleMap ?: return
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            == PackageManager.PERMISSION_GRANTED ||
            ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
            == PackageManager.PERMISSION_GRANTED
        ) {
            try {
                map.isMyLocationEnabled = true
                mapMessage.visibility = View.GONE
                startLocationUpdates()
            } catch (_: SecurityException) {
                gpsStatus.text = "CHƯA CÓ QUYỀN GPS"
            }
        } else {
            mapMessage.visibility = View.VISIBLE
            mapMessage.text = "Cấp quyền vị trí để hiển thị vị trí hiện tại."
        }
    }

    private fun startLocationUpdates() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED &&
            ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) return

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
            .setMinUpdateIntervalMillis(500L)
            .build()
        fusedLocation.requestLocationUpdates(request, locationCallback, mainLooper)
    }

    private fun updateSpeed(location: Location) {
        if (!location.hasSpeed() || (location.hasAccuracy() && location.accuracy > 60f)) {
            speedValue.text = "-- km/h"
            return
        }
        val kmh = (location.speed * 3.6f).coerceAtLeast(0f)
        speedValue.text = String.format(Locale.getDefault(), "%.0f km/h", kmh)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == LOCATION_PERMISSION_REQUEST) {
            if (grantResults.isNotEmpty() && grantResults.any { it == PackageManager.PERMISSION_GRANTED }) {
                enableMyLocationIfPermitted()
            } else {
                gpsStatus.text = "GPS CHƯA ĐƯỢC CẤP QUYỀN"
                mapMessage.visibility = View.VISIBLE
                mapMessage.text = "Cần cấp quyền vị trí để sử dụng định vị và đo tốc độ."
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::fusedLocation.isInitialized) enableMyLocationIfPermitted()
    }

    override fun onPause() {
        super.onPause()
        if (::fusedLocation.isInitialized) fusedLocation.removeLocationUpdates(locationCallback)
    }

    companion object {
        private const val LOCATION_PERMISSION_REQUEST = 1001
    }
}
