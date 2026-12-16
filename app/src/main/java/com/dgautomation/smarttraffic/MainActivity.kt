package com.dgautomation.smarttraffic

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import androidx.appcompat.app.AlertDialog
import android.content.Context
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.text.Editable
import android.text.TextWatcher
import android.view.inputmethod.InputMethodManager
import android.location.Location
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.speech.tts.TextToSpeech
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.widget.FrameLayout
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import vn.vietmap.vietmapsdk.Vietmap
import vn.vietmap.vietmapsdk.camera.CameraUpdateFactory
import vn.vietmap.vietmapsdk.camera.CameraPosition
import vn.vietmap.vietmapsdk.geometry.LatLng
import vn.vietmap.vietmapsdk.maps.MapView
import vn.vietmap.vietmapsdk.maps.Style
import vn.vietmap.vietmapsdk.maps.VietMapGL
import vn.vietmap.vietmapsdk.annotations.Marker
import vn.vietmap.vietmapsdk.annotations.MarkerOptions
import vn.vietmap.vietmapsdk.annotations.Polyline
import vn.vietmap.vietmapsdk.annotations.PolylineOptions
import vn.vietmap.vietmapsdk.style.sources.VectorSource
import vn.vietmap.vietmapsdk.style.layers.LineLayer
import vn.vietmap.vietmapsdk.style.layers.PropertyFactory
import vn.vietmap.vietmapsdk.style.expressions.Expression
import java.util.Locale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.TimeZone
import java.util.UUID
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

class MainActivity : AppCompatActivity() {
    private lateinit var speedValue: TextView
    private lateinit var speedLimitValue: TextView
    private var speedLimitKmh = 0
    private var lastOverspeedAlertAt = 0L
    private lateinit var gpsStatus: TextView
    private lateinit var mapMessage: TextView
    private lateinit var vietMapView: MapView
    private lateinit var fusedLocation: com.google.android.gms.location.FusedLocationProviderClient
    private var vietMap: VietMapGL? = null
    private var hasCenteredMap = false
    private var mapLoaded = false
    private var trafficEnabled = false
    private var trafficLoading = false
    private lateinit var trafficToggle: TextView
    private lateinit var reportButton: TextView
    private val localTrafficReports = mutableListOf<LocalTrafficReport>()
    private val localReportMarkers = mutableListOf<Marker>()
    private var currentLocationMarker: Marker? = null
    private var destinationMarker: Marker? = null
    private val routePolylines = mutableListOf<Polyline>()
    private var availableRoutes: List<RouteOption> = emptyList()
    private var selectedRouteIndex = 0
    private lateinit var routeOptionsContainer: LinearLayout
    private var selectedDestination: SearchPlace? = null
    private lateinit var routeButton: TextView
    private lateinit var routeInfo: TextView
    private var selectedVehicle = "motorcycle"
    private var routeSearchGeneration = 0
    private var routeRequestInProgress = false
    private var isNavigating = false
    private var offRouteReadings = 0
    private var lastAnnouncedManeuver = -1
    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false
    private var navReceiverRegistered = false
    private lateinit var locateButton: TextView
    private lateinit var mapFrame: FrameLayout
    private var searchPanelContainer: View? = null
    private var vehicleModeToggle: View? = null
    private var vehicleOverlay: NavigationArrowView? = null
    private lateinit var sensorManager: SensorManager
    private var rotationSensor: Sensor? = null
    private var sensorHeading = 0f
    private var hasSensorHeading = false
    private var lastCameraHeading = 0f
    private val headingSensorListener = object : SensorEventListener {
        private val rotationMatrix = FloatArray(9)
        private val orientation = FloatArray(3)
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR || !isNavigating) return
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            @Suppress("DEPRECATION")
            val displayRotation = windowManager.defaultDisplay.rotation
            val remapped = FloatArray(9)
            val axes = when (displayRotation) {
                Surface.ROTATION_90 -> Pair(SensorManager.AXIS_Y, SensorManager.AXIS_MINUS_X)
                Surface.ROTATION_180 -> Pair(SensorManager.AXIS_MINUS_X, SensorManager.AXIS_MINUS_Y)
                Surface.ROTATION_270 -> Pair(SensorManager.AXIS_MINUS_Y, SensorManager.AXIS_X)
                else -> Pair(SensorManager.AXIS_X, SensorManager.AXIS_Y)
            }
            SensorManager.remapCoordinateSystem(rotationMatrix, axes.first, axes.second, remapped)
            SensorManager.getOrientation(remapped, orientation)
            val degrees = Math.toDegrees(orientation[0].toDouble()).toFloat()
            sensorHeading = (degrees + 360f) % 360f
            hasSensorHeading = true
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }
    private var navigationHeader: View? = null
    private var navigationFooter: View? = null
    private var followVehicle = true
    private var lastVehicleBearing = 0f
    private var mapTouchStartX = 0f
    private var mapTouchStartY = 0f
    private lateinit var searchInput: EditText
    private lateinit var searchResultsContainer: LinearLayout
    private var latestLocation: Location? = null
    private val searchHttpClient = OkHttpClient()
    private val searchHandler = Handler(Looper.getMainLooper())
    private var searchRunnable: Runnable? = null
    private val mapLoadHandler = Handler(Looper.getMainLooper())
    private val mapLoadTimeout = Runnable {
        if (!mapLoaded && ::mapMessage.isInitialized) {
            mapMessage.text = "Không tải được bản đồ. Kiểm tra Internet, Tilemap key và quyền sử dụng Tilemap trong VIETMAP Console."
            mapMessage.visibility = View.VISIBLE
        }
    }

    private val navLocationReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                NavigationTrackingService.ACTION_LOCATION -> {
                    val latitude = intent.getDoubleExtra(NavigationTrackingService.EXTRA_LATITUDE, 0.0)
                    val longitude = intent.getDoubleExtra(NavigationTrackingService.EXTRA_LONGITUDE, 0.0)
                    val location = Location("DGNavigationService").apply {
                        this.latitude = latitude
                        this.longitude = longitude
                        val accuracy = intent.getFloatExtra(NavigationTrackingService.EXTRA_ACCURACY, -1f)
                        if (accuracy >= 0f) setAccuracy(accuracy)
                        val speed = intent.getFloatExtra(NavigationTrackingService.EXTRA_SPEED, -1f)
                        if (speed >= 0f) setSpeed(speed)
                        val bearing = intent.getFloatExtra(NavigationTrackingService.EXTRA_BEARING, -1f)
                        if (bearing >= 0f && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) setBearing(bearing)
                    }
                    latestLocation = location
                    updateSpeed(location)
                    updateNavigationProgress(location)
                    if (mapLoaded) updateCurrentLocationMarker(location)
                }
                NavigationTrackingService.ACTION_STOPPED -> {
                    isNavigating = false
                    followVehicle = true
                    vehicleOverlay?.visibility = View.GONE
                    navigationHeader?.visibility = View.VISIBLE
                    navigationFooter?.visibility = View.VISIBLE
                    searchPanelContainer?.visibility = View.VISIBLE
                    vehicleModeToggle?.visibility = View.VISIBLE
                    if (::trafficToggle.isInitialized) trafficToggle.visibility = View.VISIBLE
                    if (::reportButton.isInitialized) reportButton.visibility = View.VISIBLE
                    if (::routeButton.isInitialized) {
                        routeButton.text = "➤"
                        routeButton.contentDescription = "Tính toán và dẫn đường"
                    }
                    if (::locateButton.isInitialized) {
                        locateButton.visibility = View.VISIBLE
                        locateButton.text = "◎"
                        locateButton.textSize = 30f
                        (locateButton.layoutParams as? FrameLayout.LayoutParams)?.let {
                            it.width = dp(52); it.height = dp(52); locateButton.layoutParams = it
                        }
                    }
                    offRouteReadings = 0
                    if (::routeOptionsContainer.isInitialized) renderRouteChoices()
                }
            }
        }
    }

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val location = result.lastLocation ?: return
            latestLocation = location
            updateSpeed(location)
            updateCurrentLocationMarker(location)
            updateNavigationProgress(location)
            if (isNavigating) updateNavigationCamera(location)
            val gpsAccuracyGood = location.accuracy > 0f && location.accuracy <= 35f
            gpsStatus.text = if (gpsAccuracyGood) {
                "GPS ĐANG HOẠT ĐỘNG"
            } else {
                "GPS ĐANG TÌM TÍN HIỆU"
            }
            vietMap?.let { map ->
                if (!hasCenteredMap) {
                    map.animateCamera(
                        CameraUpdateFactory.newLatLngZoom(
                            LatLng(location.latitude, location.longitude), 16.0
                        )
                    )
                    hasCenteredMap = true
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // VIETMAP SDK must be initialized before the Activity content is created.
        Vietmap.getInstance(this)
        super.onCreate(savedInstanceState)
        enableImmersiveMode()
        fusedLocation = LocationServices.getFusedLocationProviderClient(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        buildScreen()
        loadSpeedLimit()
        ContextCompat.registerReceiver(
            this, navLocationReceiver,
            IntentFilter().apply {
                addAction(NavigationTrackingService.ACTION_LOCATION)
                addAction(NavigationTrackingService.ACTION_STOPPED)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        navReceiverRegistered = true
        textToSpeech = TextToSpeech(this) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                val languageResult = textToSpeech?.setLanguage(Locale("vi", "VN"))
                if (languageResult == TextToSpeech.LANG_MISSING_DATA || languageResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                    ttsReady = false
                }
            }
        }

        vietMapView = findViewById(R.id.vmMapView)
        vietMapView.onCreate(savedInstanceState)
        if (BuildConfig.VIETMAP_TILE_API_KEY == "YOUR_VIETMAP_TILE_API_KEY" ||
            BuildConfig.VIETMAP_TILE_API_KEY.isBlank()
        ) {
            mapMessage.text = "Chưa có VIETMAP Tilemap API Key. Thêm secret VIETMAP_TILE_API_KEY trên GitHub rồi build lại."
            mapMessage.visibility = View.VISIBLE
        } else {
            mapMessage.text = "Đang kết nối bản đồ VIETMAP…"
            mapMessage.visibility = View.VISIBLE
            mapLoadHandler.postDelayed(mapLoadTimeout, 20000L)
            vietMapView.getMapAsync { map ->
                vietMap = map
                // Default view: Hanoi. GPS recenters the map when a fix arrives.
                map.moveCamera(
                    CameraUpdateFactory.newLatLngZoom(
                        LatLng(21.0278, 105.8342), 12.0
                    )
                )
                val styleUrl = "https://maps.vietmap.vn/maps/styles/dm/style.json?apikey=${BuildConfig.VIETMAP_TILE_API_KEY}"
                try {
                    map.setStyle(Style.Builder().fromUri(styleUrl)) {
                        mapLoaded = true
                        restoreLocalTrafficReports()
                        mapLoadHandler.removeCallbacks(mapLoadTimeout)
                        mapMessage.visibility = View.GONE
                        if (trafficEnabled) applyTrafficLayer()
                        enableMyLocationIfPermitted()
                    }
                } catch (error: Exception) {
                    mapLoadHandler.removeCallbacks(mapLoadTimeout)
                    mapMessage.text = "Lỗi khởi tạo bản đồ: ${error.localizedMessage ?: "Không xác định"}"
                    mapMessage.visibility = View.VISIBLE
                    android.util.Log.e("DGSmartTraffic", "VIETMAP style initialization failed", error)
                }
            }
        }
        requestLocationPermissionIfNeeded()
    }

    private fun enableImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enableImmersiveMode()
    }

    private fun showGNavigationProbeDialog() {
        val enabledListeners = Settings.Secure.getString(contentResolver, "enabled_notification_listeners").orEmpty()
        val isEnabled = enabledListeners.contains(packageName) && enabledListeners.contains("GNavigationNotificationProbe")
        if (!isEnabled) {
            AlertDialog.Builder(this)
                .setTitle("Kết nối thử G Navigation")
                .setMessage("DG Smart Traffic cần quyền Truy cập thông báo để kiểm tra thông báo do G Navigation phát ra. Dữ liệu chỉ đọc và lưu cục bộ trên điện thoại, không gửi lên máy chủ.\n\nBật quyền cho “DG Smart Traffic”, sau đó quay lại ứng dụng và nhấn G NAV để kiểm tra.")
                .setNegativeButton("Để sau", null)
                .setPositiveButton("Mở cài đặt") { _, _ ->
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
                .show()
            return
        }
        val data = getSharedPreferences(GNavigationNotificationProbe.PREFS, MODE_PRIVATE)
        val seen = data.getLong("last_seen", 0L)
        val details = if (seen == 0L) {
            "Chưa nhận được thông báo nào từ G Navigation.\n\nHãy mở G Navigation, bắt đầu một chuyến dẫn đường thử, sau đó quay lại đây và nhấn G NAV."
        } else {
            val time = java.text.SimpleDateFormat("HH:mm:ss dd/MM", Locale.getDefault()).format(java.util.Date(seen))
            "Đã bắt được thông báo G Navigation lúc $time.\n\nTiêu đề: \${data.getString("title", "").orEmpty()}\nNội dung: \${data.getString("text", "").orEmpty()}\nChi tiết: \${data.getString("big_text", "").orEmpty()}\nPhụ đề: \${data.getString("sub_text", "").orEmpty()}\nDòng bổ sung: \${data.getString("lines", "").orEmpty()}\n\nNếu các trường không có hướng rẽ/khoảng cách thì G Navigation chưa xuất dữ liệu chỉ dẫn qua thông báo Android."
        }
        AlertDialog.Builder(this)
            .setTitle("Kết quả kiểm tra G Navigation")
            .setMessage(details)
            .setPositiveButton("Đóng", null)
            .setNeutralButton("Mở G Navigation") { _, _ ->
                packageManager.getLaunchIntentForPackage(GNavigationNotificationProbe.TARGET_PACKAGE)?.let(::startActivity)
                    ?: AlertDialog.Builder(this).setMessage("Chưa cài G Navigation trên điện thoại.").setPositiveButton("OK", null).show()
            }
            .show()
    }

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
        val gnavProbeButton = TextView(this).apply {
            text = "G NAV"
            textSize = 11f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.rgb(32, 76, 125))
                cornerRadius = dp(14).toFloat()
            }
            setOnClickListener { showGNavigationProbeDialog() }
        }
        brandRow.addView(gnavProbeButton, LinearLayout.LayoutParams(-2, -2).apply {
            leftMargin = dp(8)
        })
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
        limitCard.addView(label("GIỚI HẠN CÀI ĐẶT", 10f, Color.LTGRAY, true))
        speedLimitValue = label("--", 27f, Color.WHITE, true)
        limitCard.addView(speedLimitValue)
        limitCard.addView(label("km/h • Chạm để cài", 10f, Color.LTGRAY, false))
        limitCard.isClickable = true
        limitCard.setOnClickListener { showSpeedLimitDialog() }
        limitCard.contentDescription = "Cài đặt giới hạn tốc độ và cảnh báo vượt tốc độ"
        speedRow.addView(limitCard)
        header.addView(speedRow)
        navigationHeader = header
        root.addView(header)

        mapFrame = FrameLayout(this)
        root.addView(mapFrame, LinearLayout.LayoutParams(-1, 0, 1f))
        LayoutInflater.from(this).inflate(R.layout.vietmap_map_view, mapFrame, true)

        mapMessage = label("Đang tải bản đồ VIETMAP…", 12f, Color.WHITE, false).apply {
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setBackgroundColor(Color.rgb(35, 48, 65))
        }
        val messageParams = FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)
        messageParams.setMargins(dp(12), 0, dp(12), dp(12))
        mapFrame.addView(mapMessage, messageParams)

        vehicleOverlay = NavigationArrowView(this).apply {
            elevation = dp(18).toFloat()
            visibility = View.GONE
            contentDescription = "Mũi tên xanh chỉ hướng di chuyển của phương tiện"
        }
        mapFrame.addView(vehicleOverlay, FrameLayout.LayoutParams(dp(64), dp(76), Gravity.CENTER))

        vietMapView = mapFrame.findViewById(R.id.vmMapView)
        vietMapView.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    mapTouchStartX = event.x
                    mapTouchStartY = event.y
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - mapTouchStartX
                    val dy = event.y - mapTouchStartY
                    if (isNavigating && (kotlin.math.abs(dx) > dp(8) || kotlin.math.abs(dy) > dp(8))) {
                        pauseVehicleFollowForManualMap()
                    }
                }
            }
            false
        }

        val searchPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(7), dp(10), dp(7))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(12).toFloat()
            }
            elevation = dp(8).toFloat()
        }
        searchInput = EditText(this).apply {
            hint = "Tìm địa điểm, địa chỉ, khu công nghiệp…"
            textSize = 14f
            isSingleLine = true
            setTextColor(Color.rgb(30, 42, 56))
            setHintTextColor(Color.GRAY)
            setPadding(dp(8), dp(7), dp(8), dp(7))
            background = null
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { _, _, _ ->
                val q = text.toString().trim()
                if (q.length >= 2) searchPlaces(q)
                true
            }
            setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus && text.isNullOrBlank()) showSearchHistory()
            }
        }
        searchPanel.addView(searchInput, LinearLayout.LayoutParams(-1, dp(46)))
        searchResultsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        searchPanel.addView(searchResultsContainer)
        val searchParams = FrameLayout.LayoutParams(-1, -2, Gravity.TOP)
        searchParams.setMargins(dp(12), dp(12), dp(12), 0)
        mapFrame.addView(searchPanel, searchParams)
        searchPanelContainer = searchPanel

        val vehicleToggle = TextView(this).apply {
            text = "🛵 Xe máy"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(25, 55, 80))
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(18).toFloat() }
            elevation = dp(6).toFloat()
            setOnClickListener {
                selectedVehicle = if (selectedVehicle == "motorcycle") "car" else "motorcycle"
                text = if (selectedVehicle == "car") "🚗 Ô tô" else "🛵 Xe máy"
                routeInfo.visibility = View.GONE
            }
        }
        val vehicleParams = FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.TOP)
        vehicleParams.setMargins(0, dp(72), dp(14), 0)
        mapFrame.addView(vehicleToggle, vehicleParams)
        vehicleModeToggle = vehicleToggle

        trafficEnabled = getSharedPreferences("dg_smart_traffic", Context.MODE_PRIVATE)
            .getBoolean("traffic_layer_enabled", false)
        trafficToggle = TextView(this).apply {
            text = if (trafficEnabled) "● Giao thông" else "Giao thông"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(25, 55, 80))
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(18).toFloat() }
            elevation = dp(6).toFloat()
            setOnClickListener {
                trafficEnabled = !trafficEnabled
                getSharedPreferences("dg_smart_traffic", Context.MODE_PRIVATE).edit()
                    .putBoolean("traffic_layer_enabled", trafficEnabled).apply()
                text = if (trafficEnabled) "● Giao thông" else "Giao thông"
                if (trafficEnabled) applyTrafficLayer() else removeTrafficLayer()
            }
        }
        val trafficParams = FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.TOP)
        trafficParams.setMargins(0, dp(122), dp(14), 0)
        mapFrame.addView(trafficToggle, trafficParams)

        reportButton = TextView(this).apply {
            text = "⚠ Báo cáo"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(125, 65, 10))
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(18).toFloat() }
            elevation = dp(6).toFloat()
            setOnClickListener { showLocalReportDialog() }
            contentDescription = "Báo cáo sự cố giao thông tại vị trí hiện tại"
        }
        val reportParams = FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.TOP)
        reportParams.setMargins(0, dp(172), dp(14), 0)
        mapFrame.addView(reportButton, reportParams)

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchRunnable?.let { searchHandler.removeCallbacks(it) }
                val query = s?.toString()?.trim().orEmpty()
                if (!searchInput.hasFocus()) {
                    searchResultsContainer.visibility = View.GONE
                    return
                }
                if (query.length < 2) {
                    searchResultsContainer.visibility = View.GONE
                    if (query.isEmpty() && searchInput.hasFocus()) showSearchHistory()
                    return
                }
                showSearchMessage("Đang tìm địa điểm…")
                val task = Runnable { searchPlaces(query) }
                searchRunnable = task
                searchHandler.postDelayed(task, 550L)
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        // Floating recenter control.
        locateButton = TextView(this).apply {
            text = "◎"
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(25, 105, 210))
            setBackgroundColor(Color.WHITE)
            elevation = dp(7).toFloat()
            contentDescription = "Đưa bản đồ về vị trí phương tiện"
            setOnClickListener {
                if (isNavigating) {
                    followVehicle = true
                    latestLocation?.let { updateNavigationCamera(it, true) } ?: goToCurrentLocation()
                } else goToCurrentLocation()
            }
        }
        val locateParams = FrameLayout.LayoutParams(dp(52), dp(52), Gravity.END or Gravity.BOTTOM)
        locateParams.setMargins(0, 0, dp(16), dp(64))
        mapFrame.addView(locateButton, locateParams)

        routeButton = TextView(this).apply {
            text = "➤"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply { setColor(Color.rgb(20, 115, 220)); cornerRadius = dp(28).toFloat() }
            elevation = dp(7).toFloat()
            contentDescription = "Tính toán và dẫn đường"
            setOnClickListener {
                if (isNavigating) stopNavigation()
                else selectedDestination?.let { requestRoute(it) } ?: run {
                    mapMessage.text = "Hãy tìm và chọn điểm đến trước."
                    mapMessage.visibility = View.VISIBLE
                }
            }
        }
        val routeButtonParams = FrameLayout.LayoutParams(dp(52), dp(52), Gravity.END or Gravity.BOTTOM)
        routeButtonParams.setMargins(0, 0, dp(16), dp(124))
        mapFrame.addView(routeButton, routeButtonParams)

        routeInfo = label("", 11f, Color.WHITE, false).apply {
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = GradientDrawable().apply { setColor(Color.rgb(24, 42, 61)); cornerRadius = dp(9).toFloat() }
            visibility = View.GONE
        }
        val routeInfoParams = FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)
        routeInfoParams.setMargins(dp(12), 0, dp(76), dp(12))
        mapFrame.addView(routeInfo, routeInfoParams)

        routeOptionsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(10).toFloat() }
            elevation = dp(8).toFloat()
            visibility = View.GONE
        }
        val routeOptionsParams = FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)
        routeOptionsParams.setMargins(dp(8), 0, dp(8), dp(8))
        mapFrame.addView(routeOptionsContainer, routeOptionsParams)

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(14))
            setBackgroundColor(Color.rgb(16, 27, 42))
        }
        val alerts = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        alerts.addView(infoPill("GIAO THÔNG", "Bật lớp trên bản đồ"), LinearLayout.LayoutParams(0, -2, 1f))
        alerts.addView(infoPill("CAMERA", "Chưa có dữ liệu"), LinearLayout.LayoutParams(0, -2, 1f))
        footer.addView(alerts)
        footer.addView(label(
            "VIETMAP • GPS • Đa tuyến • Dẫn đường giọng nói • Cảnh báo tốc độ",
            10f, Color.LTGRAY, false
        ).apply { setPadding(0, dp(10), 0, 0) })
        navigationFooter = footer
        root.addView(footer)
        setContentView(root)
    }

    private fun showLocalReportDialog() {
        if (latestLocation == null) {
            android.widget.Toast.makeText(this, "Cần GPS để xác định vị trí báo cáo.", android.widget.Toast.LENGTH_SHORT).show()
            enableMyLocationIfPermitted()
            return
        }
        val types = arrayOf("Tai nạn giao thông", "Ùn tắc", "Đường ngập", "Vật cản trên đường", "Đường đang thi công")
        AlertDialog.Builder(this)
            .setTitle("Báo cáo sự cố giao thông")
            .setMessage("Báo cáo được lưu trên thiết bị trong 2 giờ. Bạn có thể chia sẻ qua ứng dụng nhắn tin; hiện chưa đồng bộ tự động tới người dùng khác.")
            .setItems(types) { _, which -> createLocalTrafficReport(types[which]) }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun createLocalTrafficReport(type: String) {
        restoreLocalTrafficReports()
        val location = latestLocation ?: return
        val report = LocalTrafficReport(UUID.randomUUID().toString(), type, location.latitude, location.longitude, System.currentTimeMillis())
        localTrafficReports.add(report)
        saveLocalTrafficReports()
        addLocalReportMarker(report)
        val coordinates = String.format(Locale.US, "%.6f, %.6f", report.latitude, report.longitude)
        AlertDialog.Builder(this)
            .setTitle("Đã ghi nhận báo cáo")
            .setMessage("$type\nVị trí: $coordinates\nBáo cáo chỉ lưu trên điện thoại cho đến khi bạn chia sẻ.")
            .setPositiveButton("Chia sẻ") { _, _ -> shareLocalTrafficReport(report) }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun shareLocalTrafficReport(report: LocalTrafficReport) {
        val mapLink = "https://maps.google.com/?q=${report.latitude},${report.longitude}"
        val timeText = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(report.createdAt))
        val message = "BÁO CÁO GIAO THÔNG: ${report.type}\nVị trí: ${report.latitude}, ${report.longitude}\nBản đồ: $mapLink\nThời gian: $timeText\nThông tin do người dùng chia sẻ, vui lòng xác minh thực tế."
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Báo cáo giao thông - DG Smart Traffic")
            putExtra(Intent.EXTRA_TEXT, message)
        }
        startActivity(Intent.createChooser(intent, "Chia sẻ báo cáo qua"))
    }

    private fun saveLocalTrafficReports() {
        val array = JSONArray()
        localTrafficReports.forEach { report ->
            array.put(JSONObject().apply {
                put("id", report.id)
                put("type", report.type)
                put("latitude", report.latitude)
                put("longitude", report.longitude)
                put("createdAt", report.createdAt)
            })
        }
        getSharedPreferences("dg_smart_traffic", Context.MODE_PRIVATE).edit()
            .putString("local_traffic_reports", array.toString()).apply()
    }

    private fun restoreLocalTrafficReports() {
        val stored = getSharedPreferences("dg_smart_traffic", Context.MODE_PRIVATE)
            .getString("local_traffic_reports", "[]") ?: "[]"
        val array = try { JSONArray(stored) } catch (_: Exception) { JSONArray() }
        val cutoff = System.currentTimeMillis() - 2 * 60 * 60 * 1000L
        localTrafficReports.clear()
        localReportMarkers.forEach { vietMap?.removeMarker(it) }
        localReportMarkers.clear()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val createdAt = item.optLong("createdAt", 0L)
            if (createdAt < cutoff) continue
            val report = LocalTrafficReport(
                item.optString("id", UUID.randomUUID().toString()),
                item.optString("type", "Sự cố giao thông"),
                item.optDouble("latitude"), item.optDouble("longitude"), createdAt
            )
            localTrafficReports.add(report)
            addLocalReportMarker(report)
        }
        saveLocalTrafficReports()
    }

    private fun addLocalReportMarker(report: LocalTrafficReport) {
        val map = vietMap ?: return
        val marker = map.addMarker(
            MarkerOptions().position(LatLng(report.latitude, report.longitude))
                .title("Báo cáo: ${report.type}")
                .snippet("Báo cáo cục bộ • Hết hạn sau 2 giờ")
        )
        localReportMarkers.add(marker)
    }

    private fun showSearchMessage(message: String) {
        searchResultsContainer.removeAllViews()
        searchResultsContainer.addView(label(message, 12f, Color.DKGRAY, false).apply {
            setPadding(dp(10), dp(10), dp(10), dp(10))
        })
        searchResultsContainer.visibility = View.VISIBLE
    }

    private fun searchPlaces(query: String) {
        searchRunnable?.let { searchHandler.removeCallbacks(it) }
        val apiKey = BuildConfig.VIETMAP_SERVICE_API_KEY
        if (apiKey.isBlank() || apiKey.contains("YOUR_VIETMAP")) {
            showSearchMessage("Chưa cấu hình VIETMAP_SERVICE_API_KEY trong GitHub Secrets.")
            return
        }
        val url = "https://maps.vietmap.vn/api/autocomplete/v4".toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("apikey", apiKey)
            ?.addQueryParameter("text", query)
            ?.addQueryParameter("display_type", "5")
            ?.apply {
                latestLocation?.let { addQueryParameter("focus", "${it.latitude},${it.longitude}") }
            }?.build()
        if (url == null) {
            showSearchMessage("Không tạo được yêu cầu tìm kiếm VIETMAP.")
            return
        }
        searchHttpClient.newCall(Request.Builder().url(url).get().build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    if (searchInput.text.toString().trim() == query)
                        showSearchMessage("Không kết nối được VIETMAP. Kiểm tra Internet.")
                }
            }
            override fun onResponse(call: Call, response: Response) {
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val message = when (response.code) {
                        401 -> "VIETMAP từ chối Service Key (401). Kiểm tra key."
                        403 -> "Service Key không có quyền truy cập API này (403)."
                        423 -> if (body.contains("credit", true) || body.contains("quota", true))
                            "VIETMAP đã hết hạn mức giao dịch."
                        else "VIETMAP chưa bật Autocomplete cho Service Key (423)."
                        429 -> "VIETMAP giới hạn tần suất (429). Thử lại sau."
                        else -> "VIETMAP Search lỗi HTTP ${response.code}: ${body.take(120)}"
                    }
                    runOnUiThread {
                        if (searchInput.text.toString().trim() == query) showSearchMessage(message)
                    }
                    return
                }
                val places = try {
                    val array = JSONArray(body)
                    (0 until array.length()).mapNotNull { index ->
                        val item = array.optJSONObject(index) ?: return@mapNotNull null
                        val refId = item.optString("ref_id").takeUnless { it.isBlank() || it == "null" } ?: return@mapNotNull null
                        val name = item.optString("name").takeUnless { it.isBlank() || it == "null" } ?: "Địa điểm"
                        val display = item.optString("display").takeUnless { it.isBlank() || it == "null" } ?: name
                        SearchPlace(name, display, 0.0, 0.0, refId)
                    }
                } catch (_: Exception) { emptyList() }
                runOnUiThread {
                    if (searchInput.text.toString().trim() == query) renderSearchResults(places)
                }
            }
        })
    }

    private fun fetchVietmapPlace(place: SearchPlace) {
        val apiKey = BuildConfig.VIETMAP_SERVICE_API_KEY
        val url = "https://maps.vietmap.vn/api/place/v4".toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("apikey", apiKey)
            ?.addQueryParameter("refid", place.refId)
            ?.build()
        if (url == null) {
            showSearchMessage("Không tạo được yêu cầu chi tiết địa điểm.")
            return
        }
        showSearchMessage("Đang lấy tọa độ và địa chỉ từ VIETMAP…")
        searchHttpClient.newCall(Request.Builder().url(url).get().build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread { showSearchMessage("Không kết nối được VIETMAP Place API.") }
            }
            override fun onResponse(call: Call, response: Response) {
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    runOnUiThread { showSearchMessage("VIETMAP Place lỗi HTTP ${response.code}: ${body.take(100)}") }
                    return
                }
                try {
                    val item = JSONObject(body)
                    val lat = item.optDouble("lat", Double.NaN)
                    val lng = item.optDouble("lng", Double.NaN)
                    if (!lat.isFinite() || !lng.isFinite()) throw IOException("Missing coordinates")
                    val name = item.optString("name").takeUnless { it.isBlank() || it == "null" } ?: place.name
                    val display = item.optString("display").takeUnless { it.isBlank() || it == "null" } ?: place.detail
                    val resolved = SearchPlace(name, display, lat, lng, place.refId)
                    runOnUiThread { showSelectedPlace(resolved) }
                } catch (_: Exception) {
                    runOnUiThread { showSearchMessage("Dữ liệu Place API không hợp lệ.") }
                }
            }
        })
    }

    private fun showSelectedPlace(place: SearchPlace) {
        val map = vietMap ?: return
        destinationMarker?.let { map.removeMarker(it) }
        val point = LatLng(place.latitude, place.longitude)
        destinationMarker = map.addMarker(
            MarkerOptions().position(point).title(place.name).snippet(place.detail)
        )
        selectedDestination = place
        clearRouteLines()
        availableRoutes = emptyList()
        routeOptionsContainer.visibility = View.GONE
        routeInfo.visibility = View.GONE
        map.animateCamera(CameraUpdateFactory.newLatLngZoom(point, 16.0))
        saveSearchHistory(place)
        searchRunnable?.let { searchHandler.removeCallbacks(it) }
        searchInput.clearFocus()
        searchInput.setText(place.name)
        searchResultsContainer.visibility = View.GONE
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(searchInput.windowToken, 0)
        mapMessage.text = "Đã chọn: " + place.name
        mapMessage.visibility = View.VISIBLE
        mapMessage.postDelayed({ if (mapLoaded) mapMessage.visibility = View.GONE }, 3500L)
    }

    private data class RouteCandidate(val waypoint: LatLng?, val label: String)

    private fun requestRoute(destination: SearchPlace) {
        val origin = latestLocation
        if (origin == null) {
            routeInfo.text = "Đang chờ GPS để xác định điểm xuất phát…"
            routeInfo.visibility = View.VISIBLE
            enableMyLocationIfPermitted()
            return
        }
        val apiKey = BuildConfig.VIETMAP_SERVICE_API_KEY
        if (apiKey.isBlank() || apiKey.contains("YOUR_VIETMAP")) {
            routeInfo.text = "Chưa cấu hình VIETMAP_SERVICE_API_KEY."
            routeInfo.visibility = View.VISIBLE
            return
        }

        if (routeRequestInProgress) return
        routeRequestInProgress = true
        val requestId = ++routeSearchGeneration
        val candidates = buildRouteCandidates(origin, destination)
        val departureTime = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
        val completed = AtomicInteger(0)
        val collected = Collections.synchronizedList(mutableListOf<RouteOption>())
        val failures = Collections.synchronizedList(mutableListOf<String>())

        clearRouteLines()
        availableRoutes = emptyList()
        routeOptionsContainer.visibility = View.GONE
        routeInfo.text = "Đang tìm ${candidates.size} hướng đi bằng VIETMAP…"
        routeInfo.visibility = View.VISIBLE

        candidates.forEach { candidate ->
            val builder = "https://maps.vietmap.vn/api/route/v4".toHttpUrlOrNull()?.newBuilder()
                ?.addQueryParameter("apikey", apiKey)
                ?.addQueryParameter("point", "${origin.latitude},${origin.longitude}")
            candidate.waypoint?.let {
                builder?.addQueryParameter("point", "${it.latitude},${it.longitude}")
            }
            val url = builder
                ?.addQueryParameter("point", "${destination.latitude},${destination.longitude}")
                ?.addQueryParameter("vehicle", selectedVehicle)
                ?.addQueryParameter("time", departureTime)
                ?.apply { if (selectedVehicle == "car") addQueryParameter("annotations", "toll") }
                ?.addQueryParameter("points_encoded", "false")
                ?.addQueryParameter("alternative", "true")
                ?.build()

            if (url == null) {
                failures.add("Không tạo được yêu cầu ${candidate.label}")
                completeRouteCandidate(requestId, candidates.size, completed, collected, failures)
                return@forEach
            }

            val request = Request.Builder().url(url).get().build()
            searchHttpClient.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    val detail = e.message ?: "Lỗi kết nối"
                    failures.add("${candidate.label}: $detail")
                    completeRouteCandidate(requestId, candidates.size, completed, collected, failures)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use {
                        val body = it.body?.string().orEmpty()
                        if (!it.isSuccessful) {
                            failures.add("${candidate.label}: HTTP ${it.code}")
                        } else {
                            try {
                                val json = JSONObject(body)
                                val code = json.optString("code")
                                if (code != "OK") {
                                    val apiMessage = json.optString("messages", code)
                                    failures.add("${candidate.label}: $apiMessage")
                                } else {
                                    val paths = json.optJSONArray("paths")
                                    if (paths == null || paths.length() == 0) {
                                        failures.add("${candidate.label}: không có tuyến")
                                    } else {
                                        for (i in 0 until paths.length()) {
                                            val path = paths.optJSONObject(i) ?: continue
                                            val coordinates = path.optJSONObject("points")?.optJSONArray("coordinates") ?: continue
                                            val points = ArrayList<LatLng>(coordinates.length())
                                            for (j in 0 until coordinates.length()) {
                                                val pair = coordinates.optJSONArray(j) ?: continue
                                                if (pair.length() >= 2) {
                                                    points.add(LatLng(pair.getDouble(1), pair.getDouble(0)))
                                                }
                                            }
                                            if (points.size < 2) continue
                                            val instructions = path.optJSONArray("instructions")
                                            val maneuvers = mutableListOf<RouteManeuver>()
                                            if (instructions != null) {
                                                for (instructionIndex in 0 until instructions.length()) {
                                                    val instruction = instructions.optJSONObject(instructionIndex) ?: continue
                                                    val interval = instruction.optJSONArray("interval")
                                                    val pointIndex = interval?.optInt(1, -1) ?: -1
                                                    val text = instruction.optString("text").trim()
                                                    if (pointIndex >= 0 && text.isNotBlank()) {
                                                        maneuvers.add(RouteManeuver(pointIndex, text, instruction.optDouble("distance", 0.0)))
                                                    }
                                                }
                                            }
                                            val first = maneuvers.firstOrNull()?.text.orEmpty()
                                            val tollCost = path.optDouble("toll_cost", 0.0)
                                            val tollStationCount = path.optJSONArray("tolls")?.length() ?: 0
                                            collected.add(
                                                RouteOption(
                                                    points,
                                                    path.optDouble("distance", 0.0),
                                                    path.optDouble("time", 0.0),
                                                    first,
                                                    candidate.label,
                                                    maneuvers,
                                                    tollCost,
                                                    tollStationCount
                                                )
                                            )
                                        }
                                    }
                                }
                            } catch (e: Exception) {
                                failures.add("${candidate.label}: dữ liệu không hợp lệ")
                            }
                        }
                    }
                    completeRouteCandidate(requestId, candidates.size, completed, collected, failures)
                }
            })
        }
    }

    private fun buildRouteCandidates(origin: Location, destination: SearchPlace): List<RouteCandidate> {
        val startLat = origin.latitude
        val startLon = origin.longitude
        val endLat = destination.latitude
        val endLon = destination.longitude
        val midLatRad = Math.toRadians((startLat + endLat) / 2.0)
        val deltaEast = (endLon - startLon) * 111320.0 * kotlin.math.cos(midLatRad)
        val deltaNorth = (endLat - startLat) * 110540.0
        val length = kotlin.math.sqrt(deltaEast * deltaEast + deltaNorth * deltaNorth)
        if (length < 100.0) return listOf(RouteCandidate(null, "Trực tiếp"))

        val offsetMeters = (length * 0.06).coerceIn(350.0, 2200.0)
        val perpendicularEast = -deltaNorth / length
        val perpendicularNorth = deltaEast / length
        val candidates = mutableListOf(RouteCandidate(null, "Trực tiếp"))

        // Each corridor point is offset from the straight origin-destination axis.
        // VIETMAP snaps it to its own road network and calculates a valid via route.
        listOf(0.35, 0.65).forEachIndexed { index, fraction ->
            listOf(-1.0, 1.0).forEach { side ->
                val east = deltaEast * fraction + perpendicularEast * offsetMeters * side
                val north = deltaNorth * fraction + perpendicularNorth * offsetMeters * side
                val latitude = startLat + north / 110540.0
                val longitude = startLon + east / (111320.0 * kotlin.math.cos(midLatRad).coerceAtLeast(0.01))
                val label = if (index == 0) {
                    if (side < 0) "Hành lang A" else "Hành lang B"
                } else {
                    if (side < 0) "Hành lang C" else "Hành lang D"
                }
                candidates.add(RouteCandidate(LatLng(latitude, longitude), label))
            }
        }
        return candidates
    }

    private fun completeRouteCandidate(
        requestId: Int,
        total: Int,
        completed: AtomicInteger,
        collected: MutableList<RouteOption>,
        failures: MutableList<String>
    ) {
        if (completed.incrementAndGet() != total) return
        val snapshot = synchronized(collected) { collected.toList() }
        val deduplicated = removeDuplicateRoutes(snapshot).sortedBy { it.durationMs }
        val fastestDuration = deduplicated.firstOrNull()?.durationMs ?: 0.0
        val comparableLimit = fastestDuration + maxOf(120000.0, fastestDuration * 0.10)
        val comparableRoutes = deduplicated.filter { it.durationMs <= comparableLimit }
        val uniqueRoutes = (if (comparableRoutes.isNotEmpty()) comparableRoutes else deduplicated.take(1)).take(8)
        runOnUiThread {
            if (requestId != routeSearchGeneration) return@runOnUiThread
            routeRequestInProgress = false
            offRouteReadings = 0
            if (uniqueRoutes.isEmpty()) {
                val detail = synchronized(failures) { failures.firstOrNull() }.orEmpty()
                routeInfo.text = if (detail.isBlank()) {
                    "VIETMAP không tìm được tuyến hợp lệ cho các hướng thử nghiệm."
                } else {
                    "Không tìm được tuyến thay thế. Chi tiết: ${detail}"
                }
                routeInfo.visibility = View.VISIBLE
                return@runOnUiThread
            }
            availableRoutes = uniqueRoutes
            selectedRouteIndex = 0
            drawAvailableRoutes()
            renderRouteChoices()
            selectRoute(0)
            val failedCount = synchronized(failures) { failures.size }
            routeInfo.text = if (uniqueRoutes.size > 1) {
                "Tìm được ${uniqueRoutes.size} tuyến khác nhau từ ${total} hướng VIETMAP • Đã loại tuyến trùng"
            } else {
                "Chỉ tìm được 1 tuyến khác biệt sau khi thử ${total} hướng. VIETMAP không có đường thay thế hợp lệ ở khu vực này."
            }
            if (failedCount > 0 && uniqueRoutes.size > 1) {
                routeInfo.text = "${routeInfo.text} • ${failedCount} yêu cầu không có kết quả"
            }
            routeInfo.visibility = View.VISIBLE
        }
    }

    private fun removeDuplicateRoutes(routes: List<RouteOption>): List<RouteOption> {
        val result = mutableListOf<RouteOption>()
        routes.sortedBy { it.durationMs }.forEach { candidate ->
            if (result.none { areRoutesEquivalent(candidate, it) }) result.add(candidate)
        }
        return result
    }

    private fun areRoutesEquivalent(first: RouteOption, second: RouteOption): Boolean {
        if (first.points.isEmpty() || second.points.isEmpty()) return false
        val distanceRatio = first.distanceMeters / second.distanceMeters.coerceAtLeast(1.0)
        if (distanceRatio !in 0.82..1.22) return false
        fun sample(points: List<LatLng>): List<LatLng> {
            if (points.size <= 18) return points
            return (0 until 18).map { index ->
                points[(index.toDouble() * (points.size - 1) / 17.0).toInt()]
            }
        }
        fun overlap(source: List<LatLng>, target: List<LatLng>): Double {
            val sourceSamples = sample(source)
            val targetSamples = sample(target)
            val close = sourceSamples.count { point ->
                targetSamples.any { other -> distanceBetweenMeters(point, other) < 110.0 }
            }
            return close.toDouble() / sourceSamples.size.coerceAtLeast(1)
        }
        return overlap(first.points, second.points) > 0.78 &&
            overlap(second.points, first.points) > 0.78
    }

    private fun distanceBetweenMeters(a: LatLng, b: LatLng): Double {
        val earthRadius = 6371000.0
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val h = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
            kotlin.math.cos(lat1) * kotlin.math.cos(lat2) *
            kotlin.math.sin(dLon / 2) * kotlin.math.sin(dLon / 2)
        return 2 * earthRadius * kotlin.math.asin(kotlin.math.sqrt(h.coerceIn(0.0, 1.0)))
    }

    private fun applyTrafficLayer() {
        if (trafficLoading) return
        val apiKey = BuildConfig.VIETMAP_TILE_API_KEY
        if (apiKey.isBlank() || apiKey.contains("YOUR_VIETMAP")) {
            disableTrafficLayer("Chưa cấu hình VIETMAP Tilemap key.")
            return
        }
        trafficLoading = true
        android.widget.Toast.makeText(this, "Đang kiểm tra quyền lớp giao thông VIETMAP…", android.widget.Toast.LENGTH_SHORT).show()
        val url = "https://maps.vietmap.vn/maps/styles/tf/style.json".toHttpUrlOrNull()
            ?.newBuilder()?.addQueryParameter("apikey", apiKey)?.build()
        if (url == null) {
            trafficLoading = false
            disableTrafficLayer("Không tạo được yêu cầu lớp giao thông.")
            return
        }
        searchHttpClient.newCall(Request.Builder().url(url).get().build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    trafficLoading = false
                    if (trafficEnabled) disableTrafficLayer("Không kết nối được dịch vụ giao thông VIETMAP.")
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val code = response.code
                val body = response.use { it.body?.string().orEmpty() }
                runOnUiThread {
                    trafficLoading = false
                    if (!trafficEnabled) return@runOnUiThread
                    if (code != 200) {
                        val message = if (code == 423) {
                            "VIETMAP chưa bật quyền Traffic cho Tilemap key (HTTP 423)."
                        } else {
                            "Lớp giao thông VIETMAP lỗi HTTP $code: ${body.take(90)}"
                        }
                        disableTrafficLayer(message)
                    } else {
                        installTrafficLayer()
                    }
                }
            }
        })
    }

    private fun disableTrafficLayer(message: String) {
        trafficEnabled = false
        if (::trafficToggle.isInitialized) trafficToggle.text = "Giao thông"
        getSharedPreferences("dg_smart_traffic", Context.MODE_PRIVATE).edit()
            .putBoolean("traffic_layer_enabled", false).apply()
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show()
    }

    private fun installTrafficLayer() {
        val map = vietMap ?: return
        val style = map.style ?: return
        try {
            if (style.getSource("dg-traffic-source") == null) {
                val tileUrl = "https://maps.vietmap.vn/maps/tiles/tf/{z}/{x}/{y}.pbf?apikey=${BuildConfig.VIETMAP_TILE_API_KEY}"
                style.addSource(VectorSource("dg-traffic-source", tileUrl))
            }
            if (style.getLayer("dg-traffic-border") == null) {
                val border = LineLayer("dg-traffic-border", "dg-traffic-source").apply {
                    setSourceLayer("jam")
                    setFilter(Expression.eq(Expression.get("oneway"), Expression.literal(0)))
                    setProperties(
                        PropertyFactory.lineColor(Color.WHITE),
                        PropertyFactory.lineWidth(5f),
                        PropertyFactory.lineOpacity(0.85f)
                    )
                }
                style.addLayer(border)
            }
            if (style.getLayer("dg-traffic-left") == null) {
                val left = LineLayer("dg-traffic-left", "dg-traffic-source").apply {
                    setSourceLayer("jam")
                    setFilter(Expression.lte(Expression.get("oneway"), Expression.literal(0)))
                    setProperties(
                        PropertyFactory.lineColor(Expression.get("lcolor")),
                        PropertyFactory.lineWidth(3f),
                        PropertyFactory.lineOffset(-1.5f),
                        PropertyFactory.lineOpacity(0.95f)
                    )
                }
                style.addLayer(left)
            }
            if (style.getLayer("dg-traffic-right") == null) {
                val right = LineLayer("dg-traffic-right", "dg-traffic-source").apply {
                    setSourceLayer("jam")
                    setFilter(Expression.gte(Expression.get("oneway"), Expression.literal(0)))
                    setProperties(
                        PropertyFactory.lineColor(Expression.get("rcolor")),
                        PropertyFactory.lineWidth(3f),
                        PropertyFactory.lineOffset(1.5f),
                        PropertyFactory.lineOpacity(0.95f)
                    )
                }
                style.addLayer(right)
            }
            android.widget.Toast.makeText(this, "Đã bật lớp giao thông VIETMAP", android.widget.Toast.LENGTH_SHORT).show()
        } catch (error: Exception) {
            trafficEnabled = false
            trafficToggle.text = "Giao thông"
            getSharedPreferences("dg_smart_traffic", Context.MODE_PRIVATE).edit()
                .putBoolean("traffic_layer_enabled", false).apply()
            android.widget.Toast.makeText(
                this,
                "Không bật được lớp giao thông. Kiểm tra quyền Traffic trong VIETMAP Console.",
                android.widget.Toast.LENGTH_LONG
            ).show()
            android.util.Log.e("DGSmartTraffic", "Unable to add VIETMAP traffic layer", error)
        }
    }

    private fun removeTrafficLayer() {
        val style = vietMap?.style ?: return
        try {
            listOf("dg-traffic-right", "dg-traffic-left", "dg-traffic-border").forEach { id ->
                if (style.getLayer(id) != null) style.removeLayer(id)
            }
            if (style.getSource("dg-traffic-source") != null) style.removeSource("dg-traffic-source")
        } catch (error: Exception) {
            android.util.Log.w("DGSmartTraffic", "Unable to remove VIETMAP traffic layer", error)
        }
    }

    private fun clearRouteLines() {
        val map = vietMap ?: return
        routePolylines.forEach { map.removePolyline(it) }
        routePolylines.clear()
    }

    private fun drawAvailableRoutes() {
        val map = vietMap ?: return
        clearRouteLines()
        availableRoutes.forEachIndexed { index, route ->
            val active = index == selectedRouteIndex
            routePolylines.add(map.addPolyline(PolylineOptions().addAll(route.points).color(if (active) Color.rgb(20, 105, 235) else Color.rgb(130, 145, 160)).width(if (active) 7f else 4f)))
        }
    }

    private fun renderRouteChoices() {
        routeOptionsContainer.removeAllViews()
        if (availableRoutes.isEmpty()) {
            routeOptionsContainer.visibility = View.GONE
            return
        }
        routeOptionsContainer.setPadding(dp(16), dp(14), dp(16), dp(14))
        routeOptionsContainer.background = GradientDrawable().apply {
            setColor(Color.rgb(12, 12, 14))
            cornerRadius = dp(26).toFloat()
        }
        routeOptionsContainer.elevation = dp(16).toFloat()
        val destinationTitle = selectedDestination?.name ?: "Điểm đến"
        routeOptionsContainer.addView(label(destinationTitle, 17f, Color.WHITE, true).apply {
            setPadding(dp(2), dp(2), dp(2), dp(3))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        routeOptionsContainer.addView(label(
            "Lộ trình từ vị trí hiện tại • " + (if (selectedVehicle == "car") "Ô tô" else "Xe máy"),
            11f, Color.LTGRAY, false
        ).apply { setPadding(dp(2), 0, dp(2), dp(10)) })
        val routeCards = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        availableRoutes.forEachIndexed { index, route ->
            val minutes = (route.durationMs / 60000.0).toInt().coerceAtLeast(1)
            val km = route.distanceMeters / 1000.0
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = GradientDrawable().apply {
                    setColor(if (index == selectedRouteIndex) Color.rgb(20, 72, 145) else Color.rgb(32, 32, 35))
                    setStroke(dp(if (index == selectedRouteIndex) 2 else 1), if (index == selectedRouteIndex) Color.rgb(67, 145, 255) else Color.rgb(62, 62, 66))
                    cornerRadius = dp(14).toFloat()
                }
                isClickable = true
                isFocusable = true
                setOnClickListener { selectRoute(index) }
            }
            card.addView(label("$minutes phút", 16f, if (index == selectedRouteIndex) Color.WHITE else Color.LTGRAY, true))
            card.addView(label(String.format(Locale.getDefault(), "%.1f km", km), 12f, Color.LTGRAY, false).apply {
                setPadding(0, dp(3), 0, 0)
            })
            if (index == 0) card.addView(label("Nhanh nhất", 10f, Color.rgb(65, 205, 135), true).apply {
                setPadding(0, dp(3), 0, 0)
            })
            val params = LinearLayout.LayoutParams(0, -2, 1f)
            params.setMargins(dp(3), 0, dp(3), dp(8))
            routeCards.addView(card, params)
        }
        routeOptionsContainer.addView(routeCards)
        val route = availableRoutes.getOrNull(selectedRouteIndex)
        if (route != null) {
            val tollText = when {
                route.tollCostVnd > 0.0 -> " • Phí dự kiến " + String.format(Locale.getDefault(), "%,.0f", route.tollCostVnd) + "đ"
                route.tollStationCount > 0 -> " • " + route.tollStationCount + " trạm phí"
                else -> ""
            }
            routeOptionsContainer.addView(label(
                (if (route.firstInstruction.isNotBlank()) route.firstInstruction else "Theo tuyến đường màu xanh") + tollText,
                11f, Color.LTGRAY, false
            ).apply {
                setPadding(dp(2), 0, dp(2), dp(9))
                maxLines = 2
            })
        }
        val navigationButton = TextView(this).apply {
            text = if (isNavigating) "■   Kết thúc" else "➤   Bắt đầu"
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(dp(12), dp(15), dp(12), dp(15))
            background = GradientDrawable().apply {
                setColor(if (isNavigating) Color.rgb(190, 45, 45) else Color.rgb(20, 98, 230))
                cornerRadius = dp(28).toFloat()
            }
            setOnClickListener { if (isNavigating) stopNavigation() else startNavigation() }
        }
        routeOptionsContainer.addView(navigationButton, LinearLayout.LayoutParams(-1, -2))
        routeOptionsContainer.visibility = View.VISIBLE
        navigationHeader?.visibility = View.GONE
        navigationFooter?.visibility = View.GONE
    }

    private fun startNavigation() {
        if (availableRoutes.getOrNull(selectedRouteIndex) == null) return
        isNavigating = true
        followVehicle = true
        navigationHeader?.visibility = View.GONE
        navigationFooter?.visibility = View.GONE
        vehicleOverlay?.apply {
            visibility = View.VISIBLE
            rotation = 0f
        }
        locateButton.visibility = View.GONE
        if (::fusedLocation.isInitialized) fusedLocation.removeLocationUpdates(locationCallback)
        rotationSensor?.let { sensorManager.registerListener(headingSensorListener, it, SensorManager.SENSOR_DELAY_GAME) }
        startNavigationTrackingService()
        offRouteReadings = 0
        lastAnnouncedManeuver = -1
        renderRouteChoices()
        routeOptionsContainer.visibility = View.GONE
        routeButton.text = "■"
        routeButton.contentDescription = "Kết thúc dẫn đường"
        searchPanelContainer?.visibility = View.GONE
        vehicleModeToggle?.visibility = View.GONE
        trafficToggle.visibility = View.GONE
        reportButton.visibility = View.GONE
        val destinationName = selectedDestination?.name ?: "điểm đến"
        speakVietnamese("Bắt đầu dẫn đường đến $destinationName. Hãy chú ý an toàn khi lái xe.")
        routeInfo.text = "ĐANG DẪN ĐƯỜNG • ${destinationName}"
        routeInfo.visibility = View.VISIBLE
        latestLocation?.let { updateNavigationCamera(it, true) }
    }

    private fun stopNavigation() {
        isNavigating = false
        followVehicle = true
        vehicleOverlay?.visibility = View.GONE
        if (::sensorManager.isInitialized) sensorManager.unregisterListener(headingSensorListener)
        navigationHeader?.visibility = View.VISIBLE
        navigationFooter?.visibility = View.VISIBLE
        locateButton.visibility = View.VISIBLE
        locateButton.text = "◎"
        routeButton.text = "➤"
        routeButton.contentDescription = "Tính toán và dẫn đường"
        routeOptionsContainer.visibility = if (availableRoutes.isEmpty()) View.GONE else View.VISIBLE
        searchPanelContainer?.visibility = View.VISIBLE
        vehicleModeToggle?.visibility = View.VISIBLE
        trafficToggle.visibility = View.VISIBLE
        reportButton.visibility = View.VISIBLE
        locateButton.textSize = 30f
        (locateButton.layoutParams as? FrameLayout.LayoutParams)?.let {
            it.width = dp(52); it.height = dp(52); locateButton.layoutParams = it
        }
        offRouteReadings = 0
        stopService(Intent(this, NavigationTrackingService::class.java))
        renderRouteChoices()
        enableMyLocationIfPermitted()
        speakVietnamese("Đã kết thúc dẫn đường.")
    }

    private fun startNavigationTrackingService() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
        ) {
            isNavigating = false
            requestLocationPermissionIfNeeded()
            renderRouteChoices()
            enableMyLocationIfPermitted()
            return
        }
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this, arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), NOTIFICATION_PERMISSION_REQUEST
            )
        }
        try {
            ContextCompat.startForegroundService(this, Intent(this, NavigationTrackingService::class.java))
        } catch (error: Exception) {
            isNavigating = false
            android.widget.Toast.makeText(this, "Không thể khởi động GPS nền: ${error.localizedMessage}", android.widget.Toast.LENGTH_LONG).show()
            renderRouteChoices()
            enableMyLocationIfPermitted()
        }
    }

    private fun pauseVehicleFollowForManualMap() {
        if (!isNavigating || !followVehicle) return
        followVehicle = false
        vehicleOverlay?.visibility = View.GONE
        locateButton.visibility = View.VISIBLE
        locateButton.text = "Về giữa"
        locateButton.textSize = 12f
        locateButton.contentDescription = "Quay lại chế độ theo dõi phương tiện"
        (locateButton.layoutParams as? FrameLayout.LayoutParams)?.let {
            it.width = dp(92); it.height = dp(44); locateButton.layoutParams = it
        }
    }

    private fun updateNavigationCamera(location: Location, force: Boolean = false) {
        if (!isNavigating) return
        val gpsBearingIsReliable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && location.hasBearing() && location.speed >= 2.2f && location.accuracy <= 35f
        val heading = if (gpsBearingIsReliable) location.bearing else if (hasSensorHeading) sensorHeading else lastVehicleBearing
        lastVehicleBearing = heading
        vehicleOverlay?.apply {
            rotation = 0f
            visibility = if (followVehicle) View.VISIBLE else View.GONE
        }
        locateButton.visibility = if (followVehicle) View.GONE else View.VISIBLE
        if (!followVehicle) {
            locateButton.text = "Về giữa"
            locateButton.textSize = 12f
            (locateButton.layoutParams as? FrameLayout.LayoutParams)?.let {
                it.width = dp(92); it.height = dp(44); locateButton.layoutParams = it
            }
        }
        if (followVehicle || force) {
            val target = LatLng(location.latitude, location.longitude)
            vietMap?.animateCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(target)
                        .zoom(18.5)
                        .bearing(heading.toDouble())
                        .tilt(48.0)
                        .build()
                )
            )
        }
    }

    private fun speakVietnamese(message: String) {
        if (ttsReady) textToSpeech?.speak(message, TextToSpeech.QUEUE_ADD, null, "dg-traffic-${System.currentTimeMillis()}")
    }

    private fun updateNavigationProgress(location: Location) {
        if (!isNavigating || routeRequestInProgress) return
        val route = availableRoutes.getOrNull(selectedRouteIndex) ?: return
        if (route.points.isEmpty()) return
        var nearestIndex = 0
        var nearestDistance = Double.MAX_VALUE
        val stride = (route.points.size / 900).coerceAtLeast(1)
        for (index in route.points.indices step stride) {
            val point = route.points[index]
            val distance = distanceBetweenMeters(
                LatLng(location.latitude, location.longitude), point
            )
            if (distance < nearestDistance) {
                nearestDistance = distance
                nearestIndex = index
            }
        }
        if (nearestDistance > 85.0) {
            offRouteReadings++
            if (offRouteReadings >= 3) {
                val destination = selectedDestination
                if (destination != null) {
                    offRouteReadings = 0
                    speakVietnamese("Bạn đang đi lệch khỏi lộ trình. Đang tính lại đường đi.")
                    requestRoute(destination)
                }
            }
            return
        }
        offRouteReadings = 0
        val nextIndex = route.maneuvers.indexOfFirst {
            it.pointIndex > nearestIndex && it.pointIndex != lastAnnouncedManeuver
        }
        if (nextIndex >= 0) {
            val maneuver = route.maneuvers[nextIndex]
            val maneuverPoint = route.points.getOrNull(maneuver.pointIndex)
            if (maneuverPoint != null) {
                val distanceToTurn = distanceBetweenMeters(
                    LatLng(location.latitude, location.longitude), maneuverPoint
                )
                if (distanceToTurn <= 350.0) {
                    val distanceText = if (distanceToTurn >= 100) "Trong ${(distanceToTurn / 50).toInt() * 50} mét, " else ""
                    speakVietnamese(distanceText + maneuver.text)
                    lastAnnouncedManeuver = maneuver.pointIndex
                }
            }
        }
        val remainingKm = route.distanceMeters * (1.0 - nearestIndex.toDouble() / route.points.size.coerceAtLeast(1)) / 1000.0
        routeInfo.text = String.format(Locale.getDefault(), "ĐANG DẪN ĐƯỜNG • Còn %.1f km • %s", remainingKm.coerceAtLeast(0.0), selectedDestination?.name ?: "Điểm đến")
    }

    private fun selectRoute(index: Int) {
        if (index !in availableRoutes.indices) return
        selectedRouteIndex = index
        drawAvailableRoutes()
        renderRouteChoices()
        val route = availableRoutes[index]
        val minutes = (route.durationMs / 60000.0).toInt().coerceAtLeast(1)
        val km = route.distanceMeters / 1000.0
        val type = if (selectedVehicle == "car") "Ô tô" else "Xe máy"
        routeInfo.text = String.format(Locale.getDefault(), "%s • Tuyến %d • %.1f km • khoảng %d phút%s", type, index + 1, km, minutes, if (route.firstInstruction.isNotBlank()) "\nTiếp theo: ${route.firstInstruction}" else "")
        routeInfo.visibility = View.VISIBLE
        val bounds = vn.vietmap.vietmapsdk.geometry.LatLngBounds.Builder()
        route.points.forEach { bounds.include(it) }
        vietMap?.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds.build(), dp(48)))
    }

    private data class LocalTrafficReport(
        val id: String,
        val type: String,
        val latitude: Double,
        val longitude: Double,
        val createdAt: Long
    )

    data class RouteManeuver(val pointIndex: Int, val text: String, val distanceMeters: Double)
    data class RouteOption(
        val points: List<LatLng>,
        val distanceMeters: Double,
        val durationMs: Double,
        val firstInstruction: String,
        val sourceLabel: String = "",
        val maneuvers: List<RouteManeuver> = emptyList(),
        val tollCostVnd: Double = 0.0,
        val tollStationCount: Int = 0
    )
    private fun renderSearchResults(places: List<SearchPlace>) {
        searchResultsContainer.removeAllViews()
        if (places.isEmpty()) {
            showSearchMessage("Không tìm thấy địa điểm phù hợp.")
            return
        }
        places.forEach { place ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(9), dp(10), dp(9))
                isClickable = true
                isFocusable = true
                setBackgroundResource(android.R.drawable.list_selector_background)
                addView(label(place.name, 14f, Color.rgb(28, 40, 54), true))
                if (place.detail.isNotBlank()) addView(label(place.detail, 11f, Color.DKGRAY, false))
                setOnClickListener { fetchVietmapPlace(place) }
            }
            searchResultsContainer.addView(item)
            searchResultsContainer.addView(View(this).apply {
                setBackgroundColor(Color.rgb(230, 234, 238))
            }, LinearLayout.LayoutParams(-1, dp(1)))
        }
        searchResultsContainer.addView(label("Dữ liệu tìm kiếm: VIETMAP", 9f, Color.GRAY, false).apply {
            setPadding(dp(10), dp(7), dp(10), dp(5))
        })
        searchResultsContainer.visibility = View.VISIBLE
    }

    private fun selectSearchPlace(place: SearchPlace) {
        val map = vietMap ?: return
        selectedDestination = place
        destinationMarker?.let { map.removeMarker(it) }
        val point = LatLng(place.latitude, place.longitude)
        destinationMarker = map.addMarker(
            MarkerOptions().position(point).title(place.name).snippet(place.detail)
        )
        map.animateCamera(CameraUpdateFactory.newLatLngZoom(point, 16.0))
        saveSearchHistory(place)
        searchRunnable?.let { searchHandler.removeCallbacks(it) }
        searchInput.clearFocus()
        searchInput.setText(place.name)
        searchResultsContainer.visibility = View.GONE
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(searchInput.windowToken, 0)
        mapMessage.text = "Đã chọn: " + place.name
        mapMessage.visibility = View.VISIBLE
        mapMessage.postDelayed({ if (mapLoaded) mapMessage.visibility = View.GONE }, 3500L)
    }

    private fun saveSearchHistory(place: SearchPlace) {
        val prefs = getSharedPreferences("dg_smart_traffic", Context.MODE_PRIVATE)
        val old = try {
            val array = JSONArray(prefs.getString("search_history", "[]"))
            (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                SearchPlace(obj.optString("name"), obj.optString("detail"),
                    obj.optDouble("latitude"), obj.optDouble("longitude"), obj.optString("refId"))
            }
        } catch (_: Exception) { emptyList() }
        val updated = (listOf(place) + old.filterNot { it.name == place.name }).take(8)
        val array = JSONArray()
        updated.forEach {
            array.put(JSONObject().put("name", it.name).put("detail", it.detail)
                .put("latitude", it.latitude).put("longitude", it.longitude).put("refId", it.refId))
        }
        prefs.edit().putString("search_history", array.toString()).apply()
    }

    private fun showSearchHistory() {
        val prefs = getSharedPreferences("dg_smart_traffic", Context.MODE_PRIVATE)
        val history = try {
            val array = JSONArray(prefs.getString("search_history", "[]"))
            (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                SearchPlace(obj.optString("name"), obj.optString("detail"),
                    obj.optDouble("latitude"), obj.optDouble("longitude"))
            }
        } catch (_: Exception) { emptyList() }
        if (history.isEmpty()) {
            searchResultsContainer.visibility = View.GONE
            return
        }
        searchResultsContainer.removeAllViews()
        searchResultsContainer.addView(label("ĐỊA ĐIỂM ĐÃ TÌM", 10f, Color.GRAY, true).apply {
            setPadding(dp(10), dp(8), dp(10), dp(5))
        })
        history.forEach { place ->
            val row = TextView(this).apply {
                text = "◷  " + place.name + "\n" + place.detail
                textSize = 12f
                setTextColor(Color.DKGRAY)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                setOnClickListener { if (place.refId.isNotBlank()) fetchVietmapPlace(place) else selectSearchPlace(place) }
            }
            searchResultsContainer.addView(row)
        }
        searchResultsContainer.visibility = View.VISIBLE
    }

    data class SearchPlace(
        val name: String,
        val detail: String,
        val latitude: Double,
        val longitude: Double,
        val refId: String = ""
    )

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
        if (isNavigating) return
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            == PackageManager.PERMISSION_GRANTED ||
            ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
            == PackageManager.PERMISSION_GRANTED
        ) {
            try {
                if (mapLoaded) startLocationUpdates()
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

    private fun updateCurrentLocationMarker(location: Location) {
        val map = vietMap ?: return
        if (!mapLoaded) return
        if (isNavigating) {
            currentLocationMarker?.let { map.removeMarker(it) }
            currentLocationMarker = null
            updateNavigationCamera(location)
            return
        }
        val point = LatLng(location.latitude, location.longitude)
        currentLocationMarker?.let { map.removeMarker(it) }
        currentLocationMarker = map.addMarker(
            MarkerOptions().position(point).title("Vị trí hiện tại")
        )
    }

    private fun goToCurrentLocation() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED &&
            ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestLocationPermissionIfNeeded()
            return
        }
        fusedLocation.lastLocation
            .addOnSuccessListener { location ->
                if (location != null) {
                    updateCurrentLocationMarker(location)
                    vietMap?.animateCamera(
                        CameraUpdateFactory.newLatLngZoom(
                            LatLng(location.latitude, location.longitude), 17.0
                        )
                    )
                    hasCenteredMap = true
                    gpsStatus.text = "GPS ĐANG HOẠT ĐỘNG"
                } else {
                    gpsStatus.text = "ĐANG TÌM VỊ TRÍ GPS…"
                    hasCenteredMap = false
                    enableMyLocationIfPermitted()
                }
            }
            .addOnFailureListener {
                gpsStatus.text = "KHÔNG LẤY ĐƯỢC VỊ TRÍ GPS"
            }
    }

    private fun loadSpeedLimit() {
        speedLimitKmh = getSharedPreferences("dg_smart_traffic", Context.MODE_PRIVATE)
            .getInt("speed_limit_kmh", 0)
        if (::speedLimitValue.isInitialized) speedLimitValue.text = if (speedLimitKmh > 0) speedLimitKmh.toString() else "--"
    }

    private fun showSpeedLimitDialog() {
        val input = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            hint = "Ví dụ: 50"
            setText(if (speedLimitKmh > 0) speedLimitKmh.toString() else "")
            setSelection(text.length)
        }
        AlertDialog.Builder(this)
            .setTitle("Giới hạn tốc độ cảnh báo")
            .setMessage("Đây là giới hạn do bạn tự cài đặt, không phải dữ liệu biển báo tự động từ VIETMAP.")
            .setView(input)
            .setPositiveButton("Lưu") { _, _ ->
                val value = input.text.toString().toIntOrNull()
                if (value != null && value in 10..180) {
                    speedLimitKmh = value
                    getSharedPreferences("dg_smart_traffic", Context.MODE_PRIVATE).edit()
                        .putInt("speed_limit_kmh", value).apply()
                    speedLimitValue.text = value.toString()
                    latestLocation?.let { updateSpeed(it) }
                } else {
                    android.widget.Toast.makeText(this, "Nhập giới hạn từ 10 đến 180 km/h.", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            .setNeutralButton("Tắt cảnh báo") { _, _ ->
                speedLimitKmh = 0
                getSharedPreferences("dg_smart_traffic", Context.MODE_PRIVATE).edit()
                    .remove("speed_limit_kmh").apply()
                speedLimitValue.text = "--"
                speedValue.setTextColor(Color.WHITE)
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun updateSpeed(location: Location) {
        val hasSpeed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) location.hasSpeed() else location.speed >= 0f
        val hasAccuracy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) location.hasAccuracy() else location.accuracy > 0f
        if (!hasSpeed || (hasAccuracy && location.accuracy > 60f)) {
            speedValue.text = "-- km/h"
            speedValue.setTextColor(Color.WHITE)
            return
        }
        val kmh = (location.speed * 3.6f).coerceAtLeast(0f)
        speedValue.text = String.format(Locale.getDefault(), "%.0f km/h", kmh)
        val overspeed = speedLimitKmh > 0 && kmh >= speedLimitKmh + 5f
        speedValue.setTextColor(if (overspeed) Color.rgb(255, 90, 75) else Color.WHITE)
        if (overspeed) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastOverspeedAlertAt >= 30000L) {
                lastOverspeedAlertAt = now
                speakVietnamese("Cảnh báo. Tốc độ hiện tại ${kmh.toInt()} ki lô mét giờ, vượt giới hạn bạn đã cài đặt ${speedLimitKmh} ki lô mét giờ.")
            }
        }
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

    override fun onStart() {
        super.onStart()
        if (::vietMapView.isInitialized) vietMapView.onStart()
    }

    override fun onResume() {
        super.onResume()
        enableImmersiveMode()
        if (::vietMapView.isInitialized) vietMapView.onResume()
        if (isNavigating && ::sensorManager.isInitialized) rotationSensor?.let {
            sensorManager.registerListener(headingSensorListener, it, SensorManager.SENSOR_DELAY_GAME)
        }
        if (::fusedLocation.isInitialized) enableMyLocationIfPermitted()
    }

    override fun onPause() {
        if (::sensorManager.isInitialized) sensorManager.unregisterListener(headingSensorListener)
        if (::vietMapView.isInitialized) vietMapView.onPause()
        if (::fusedLocation.isInitialized) fusedLocation.removeLocationUpdates(locationCallback)
        super.onPause()
    }

    override fun onStop() {
        if (::vietMapView.isInitialized) vietMapView.onStop()
        super.onStop()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        if (::vietMapView.isInitialized) vietMapView.onLowMemory()
    }

    override fun onDestroy() {
        if (::sensorManager.isInitialized) sensorManager.unregisterListener(headingSensorListener)
        mapLoadHandler.removeCallbacks(mapLoadTimeout)
        if (navReceiverRegistered) {
            unregisterReceiver(navLocationReceiver)
            navReceiverRegistered = false
        }
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
        if (::vietMapView.isInitialized) vietMapView.onDestroy()
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (::vietMapView.isInitialized) vietMapView.onSaveInstanceState(outState)
        super.onSaveInstanceState(outState)
    }


    private inner class NavigationArrowView(context: Context) : View(context) {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 132, 255)
            style = Paint.Style.FILL
            setShadowLayer(dp(3).toFloat(), 0f, dp(2).toFloat(), Color.BLACK)
        }
        private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = dp(4).toFloat()
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        private val arrowPath = Path()
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            arrowPath.reset()
            arrowPath.moveTo(w * 0.50f, h * 0.04f)
            arrowPath.cubicTo(w * 0.58f, h * 0.03f, w * 0.66f, h * 0.10f, w * 0.62f, h * 0.20f)
            arrowPath.lineTo(w * 0.57f, h * 0.61f)
            arrowPath.cubicTo(w * 0.56f, h * 0.70f, w * 0.52f, h * 0.73f, w * 0.47f, h * 0.65f)
            arrowPath.lineTo(w * 0.38f, h * 0.52f)
            arrowPath.lineTo(w * 0.20f, h * 0.69f)
            arrowPath.cubicTo(w * 0.11f, h * 0.76f, w * 0.04f, h * 0.67f, w * 0.11f, h * 0.58f)
            arrowPath.lineTo(w * 0.40f, h * 0.12f)
            arrowPath.cubicTo(w * 0.43f, h * 0.07f, w * 0.46f, h * 0.04f, w * 0.50f, h * 0.04f)
            arrowPath.close()
            canvas.drawPath(arrowPath, outlinePaint)
            canvas.drawPath(arrowPath, fillPaint)
        }
    }

    companion object {
        private const val LOCATION_PERMISSION_REQUEST = 1001
        private const val NOTIFICATION_PERMISSION_REQUEST = 1002
    }
}
