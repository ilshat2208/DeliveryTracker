package com.example.deliverytracker

import android.app.ProgressDialog
import android.view.MotionEvent
import android.view.View
import android.graphics.Canvas
import org.osmdroid.views.overlay.Overlay
import com.example.deliverytracker.utils.RouteHelper
import android.util.Log
import androidx.appcompat.app.AlertDialog
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import android.os.Build
import android.content.Context
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.Location
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.deliverytracker.databinding.ActivityMainBinding
import com.example.deliverytracker.models.DeliveryPoint
import com.example.deliverytracker.services.LocationTrackingService
import com.example.deliverytracker.utils.LocationHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var mapView: MapView
    private lateinit var locationHelper: LocationHelper
    private lateinit var myLocationOverlay: MyLocationNewOverlay
    private lateinit var routeHelper: RouteHelper
    private var routePolyline: Polyline? = null
    private var startPointForRoute: GeoPoint? = null
    private var endPointForRoute: GeoPoint? = null

    private var isSelectingRouteMode = false  // Режим выбора точек маршрута
    private var selectingStep = 0  // 0 - выбираем начало, 1 - выбираем конец
    private var selectedStartPoint: GeoPoint? = null
    private var selectedEndPoint: GeoPoint? = null
    private var startMarker: Marker? = null  // Маркер начала
    private var endMarker: Marker? = null

    // Маркеры для точек доставки
    private val deliveryMarkers = mutableListOf<Marker>()
    private var courierMarker: Marker? = null

    // Линия маршрута
    private var polyline: Polyline? = null
    private val routePoints = mutableListOf<GeoPoint>()

    // Данные о доставке
    private var isTracking = false
    private var startTime: Long = 0
    private var totalDistance = 0f
    private var lastLocation: Location? = null
    private var timerJob: kotlinx.coroutines.Job? = null
    private val TAG = "DeliveryTracker"

    // Точки доставки
    private val deliveryPoints = mutableListOf(
        DeliveryPoint(
            id = "1",
            title = "Точка 1 - Тверская 15",
            lat = 55.7558,
            lng = 37.6176,
            address = "ул. Тверская, д. 15",
            status = "pending"
        ),
        DeliveryPoint(
            id = "2",
            title = "Точка 2 - Арбат 23",
            lat = 55.7499,
            lng = 37.5904,
            address = "ул. Арбат, д. 23",
            status = "pending"
        ),
        DeliveryPoint(
            id = "3",
            title = "Точка 3 - Покровка 7",
            lat = 55.7612,
            lng = 37.6496,
            address = "ул. Покровка, д. 7",
            status = "pending"
        )
    )

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions: Map<String, Boolean> ->
        Log.d(TAG, "Результат запроса разрешений: $permissions")
        val fineLocationGranted = permissions.getOrDefault(Manifest.permission.ACCESS_FINE_LOCATION, false)
        val coarseLocationGranted = permissions.getOrDefault(Manifest.permission.ACCESS_COARSE_LOCATION, false)

        if (fineLocationGranted || coarseLocationGranted) {
            Log.d(TAG, "Разрешения получены, запускаем трекинг")
            setupMap()
            startLocationTracking()  // ЭТО ДОЛЖНО ВЫЗЫВАТЬСЯ!
        } else {
            Log.d(TAG, "Разрешения НЕ получены")
            Toast.makeText(this, "Нет разрешения на местоположение", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Log.d(TAG, "=== onCreate START ===")

        // Настройка OSMDroid
        Configuration.getInstance().load(
            applicationContext,
            androidx.preference.PreferenceManager.getDefaultSharedPreferences(applicationContext)
        )

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        locationHelper = LocationHelper(this)  // Исправлено!
        routeHelper = RouteHelper()
        setupMap()
        setupUI()
        checkPermissions()

        Log.d(TAG, "=== onCreate END ===")
    }

    private fun setupMap() {
        mapView = binding.mapView
        mapView.setTileSource(TileSourceFactory.MAPNIK)
        mapView.setMultiTouchControls(true)
        mapView.isTilesScaledToDpi = true

        // Настройка слоя местоположения
        val myLocationProvider = GpsMyLocationProvider(this)
        myLocationOverlay = MyLocationNewOverlay(myLocationProvider, mapView)
        myLocationOverlay.enableMyLocation()
        myLocationOverlay.enableFollowLocation()
        mapView.overlays.add(myLocationOverlay)

        // Добавляем точки доставки
        addDeliveryPoints()

        // Центрируем карту на первой точке
        if (deliveryPoints.isNotEmpty()) {
            val firstPoint = deliveryPoints[0]
            mapView.controller.setZoom(15.0)
            mapView.controller.setCenter(GeoPoint(firstPoint.lat, firstPoint.lng))
        }
        mapView.overlays.add(object : org.osmdroid.views.overlay.Overlay() {
            override fun onSingleTapConfirmed(e: MotionEvent?, mapView: MapView?): Boolean {
                if (isSelectingRouteMode && e != null) {
                    val projection = mapView?.projection
                    val geoPoint = projection?.fromPixels(e.x.toInt(), e.y.toInt()) as GeoPoint
                    handleRoutePointSelection(geoPoint)
                    return true
                }
                return false
            }

            override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
                // Ничего не рисуем
            }
        })
    }

    private fun setupUI() {
        binding.btnStartDelivery.setOnClickListener {
            if (!isTracking) {
                startDelivery()
            } else {
                stopDelivery()
            }
        }
        binding.btnBuildRoute.setOnClickListener {
            showRouteDialog()
        }

        binding.btnBuildRoute.setOnClickListener {
            startRouteSelectionMode()
        }

        binding.btnAddDeliveryPoint.setOnClickListener {
            showAddPointDialog()  // Открываем диалог добавления
        }

        binding.btnCenterMap.setOnClickListener {
            centerMapOnCourier()
        }
    }

    private fun showRouteDialog() {
        val points = deliveryPoints.toList()
        if (points.size < 2) {
            Toast.makeText(this, "Добавьте хотя бы 2 точки доставки", Toast.LENGTH_SHORT).show()
            return
        }

        val pointNames = points.map { it.title }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("Выберите начальную точку")
            .setItems(pointNames) { _, which ->
                startPointForRoute = GeoPoint(points[which].lat, points[which].lng)
                showEndPointDialog(points)
            }
            .show()
    }

    private fun buildInteractiveRoute() {
        if (selectedStartPoint == null || selectedEndPoint == null) {
            Toast.makeText(this, "Выберите начальную и конечную точки", Toast.LENGTH_SHORT).show()
            return
        }

        // Показываем прогресс
        val progressDialog = ProgressDialog(this).apply {
            setMessage("Построение маршрута...")
            setCancelable(false)
            show()
        }

        routeHelper.getRoute(selectedStartPoint!!, selectedEndPoint!!,
            object : RouteHelper.RouteCallback {
                override fun onRouteSuccess(polyline: Polyline, distance: Double, duration: Double) {
                    progressDialog.dismiss()

                    // Удаляем старый маршрут
                    routePolyline?.let { mapView.overlays.remove(it) }

                    // Добавляем новый маршрут
                    routePolyline = polyline
                    mapView.overlays.add(polyline)
                    mapView.invalidate()

                    // Показываем информацию о маршруте
                    val distanceKm = distance / 1000
                    val durationMin = duration / 60

                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("✅ Маршрут построен")
                        .setMessage("""
                        Расстояние: ${String.format("%.1f", distanceKm)} км
                        Время в пути: ${String.format("%.0f", durationMin)} мин (${String.format("%.1f", duration/60)} ч)
                        
                        Начало: ${String.format("%.4f", selectedStartPoint!!.latitude)}, ${String.format("%.4f", selectedStartPoint!!.longitude)}
                        Конец: ${String.format("%.4f", selectedEndPoint!!.latitude)}, ${String.format("%.4f", selectedEndPoint!!.longitude)}
                    """.trimIndent())
                        .setPositiveButton("OK") { _, _ ->
                            exitRouteSelectionMode()
                        }
                        .setNeutralButton("Выбрать заново") { _, _ ->
                            // Очищаем и начинаем заново
                            clearRouteSelection()
                            startRouteSelectionMode()
                        }
                        .show()

                    // Центрируем карту на маршруте
                    centerMapOnInteractiveRoute()
                }

                override fun onRouteError(error: String) {
                    progressDialog.dismiss()
                    Toast.makeText(this@MainActivity, "Ошибка построения маршрута: $error", Toast.LENGTH_LONG).show()

                    // Предлагаем выбрать заново
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("Ошибка")
                        .setMessage("Не удалось построить маршрут. Попробовать снова?")
                        .setPositiveButton("Да") { _, _ ->
                            clearRouteSelection()
                            startRouteSelectionMode()
                        }
                        .setNegativeButton("Нет") { _, _ ->
                            exitRouteSelectionMode()
                        }
                        .show()
                }
            }
        )
    }

    private fun showEndPointDialog(points: List<DeliveryPoint>) {
        val pointNames = points.map { it.title }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("Выберите конечную точку")
            .setItems(pointNames) { _, which ->
                endPointForRoute = GeoPoint(points[which].lat, points[which].lng)
                buildRoute()
            }
            .show()
    }

    private fun handleRoutePointSelection(geoPoint: GeoPoint) {
        when (selectingStep) {
            0 -> {
                // Выбираем начальную точку
                selectedStartPoint = geoPoint

                // Добавляем маркер начала
                startMarker?.let { mapView.overlays.remove(it) }
                startMarker = Marker(mapView).apply {
                    position = geoPoint
                    title = "Начало маршрута"
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    icon = ContextCompat.getDrawable(this@MainActivity, android.R.drawable.presence_online)
                }
                mapView.overlays.add(startMarker)

                // Переходим к выбору конечной точки
                selectingStep = 1
                binding.tvModeIndicator.text = "🏁 Нажмите на карту, чтобы выбрать КОНЕЧНУЮ точку"
                binding.tvModeIndicator.visibility = View.VISIBLE

                Toast.makeText(this, "Начальная точка выбрана! Теперь выберите конечную", Toast.LENGTH_LONG).show()

                // Центрируем карту на выбранной точке
                mapView.controller.animateTo(geoPoint)
            }

            1 -> {
                // Выбираем конечную точку
                selectedEndPoint = geoPoint

                // Добавляем маркер конца
                endMarker?.let { mapView.overlays.remove(it) }
                endMarker = Marker(mapView).apply {
                    position = geoPoint
                    title = "Конец маршрута"
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    icon = ContextCompat.getDrawable(this@MainActivity, android.R.drawable.presence_away)
                }
                mapView.overlays.add(endMarker)

                Toast.makeText(this, "Конечная точка выбрана! Строим маршрут...", Toast.LENGTH_LONG).show()

                // Строим маршрут
                buildInteractiveRoute()
            }
        }
        mapView.invalidate()
    }

    private fun centerMapOnInteractiveRoute() {
        if (selectedStartPoint != null && selectedEndPoint != null) {
            val centerLat = (selectedStartPoint!!.latitude + selectedEndPoint!!.latitude) / 2
            val centerLng = (selectedStartPoint!!.longitude + selectedEndPoint!!.longitude) / 2
            val center = GeoPoint(centerLat, centerLng)

            // Вычисляем зум, чтобы видеть обе точки
            val distance = selectedStartPoint!!.distanceToAsDouble(selectedEndPoint!!)
            val zoom = when {
                distance < 1000 -> 15
                distance < 5000 -> 13
                distance < 10000 -> 12
                else -> 11
            }

            mapView.controller.setCenter(center)
            mapView.controller.setZoom(zoom.toDouble())
        }
    }

    private fun clearRouteSelection() {
        selectedStartPoint = null
        selectedEndPoint = null
        startMarker?.let { mapView.overlays.remove(it) }
        endMarker?.let { mapView.overlays.remove(it) }
        routePolyline?.let { mapView.overlays.remove(it) }
        startMarker = null
        endMarker = null
        routePolyline = null
        mapView.invalidate()
    }

    private fun exitRouteSelectionMode() {
        isSelectingRouteMode = false
        selectingStep = 0

        // Возвращаем кнопку в исходное состояние
        binding.btnBuildRoute.text = "Маршрут"
        binding.btnBuildRoute.setBackgroundColor(
            ContextCompat.getColor(this, android.R.color.holo_purple)
        )

        // Скрываем индикатор
        binding.tvModeIndicator.visibility = View.GONE

        Toast.makeText(this, "Режим построения маршрута завершен", Toast.LENGTH_SHORT).show()
    }

    private fun buildRoute() {
        if (startPointForRoute == null || endPointForRoute == null) {
            Toast.makeText(this, "Выберите начальную и конечную точки", Toast.LENGTH_SHORT).show()
            return
        }

        // Показываем прогресс
        Toast.makeText(this, "Построение маршрута...", Toast.LENGTH_SHORT).show()

        routeHelper.getRoute(startPointForRoute!!, endPointForRoute!!,
            object : RouteHelper.RouteCallback {
                override fun onRouteSuccess(polyline: Polyline, distance: Double, duration: Double) {
                    // Удаляем старый маршрут
                    routePolyline?.let { mapView.overlays.remove(it) }

                    // Добавляем новый маршрут
                    routePolyline = polyline
                    mapView.overlays.add(polyline)
                    mapView.invalidate()

                    // Показываем информацию о маршруте
                    val distanceKm = distance / 1000
                    val durationMin = duration / 60

                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("Маршрут построен")
                        .setMessage("Расстояние: ${String.format("%.1f", distanceKm)} км\nВремя: ${String.format("%.1f", durationMin)} мин")
                        .setPositiveButton("OK", null)
                        .show()

                    // Центрируем карту на маршруте
                    centerMapOnRoute()
                }

                override fun onRouteError(error: String) {
                    Toast.makeText(this@MainActivity, "Ошибка: $error", Toast.LENGTH_LONG).show()
                }
            }
        )
    }

    private fun centerMapOnRoute() {
        if (startPointForRoute != null && endPointForRoute != null) {
            val centerLat = (startPointForRoute!!.latitude + endPointForRoute!!.latitude) / 2
            val centerLng = (startPointForRoute!!.longitude + endPointForRoute!!.longitude) / 2
            val center = GeoPoint(centerLat, centerLng)

            // Вычисляем зум, чтобы видеть обе точки
            val distance = startPointForRoute!!.distanceToAsDouble(endPointForRoute!!)
            val zoom = if (distance < 1000) 15 else if (distance < 5000) 13 else 11

            mapView.controller.setCenter(center)
            mapView.controller.setZoom(zoom.toDouble())
        }
    }

    private fun checkPermissions() {
        Log.d(TAG, "=== checkPermissions ===")
        val permissionsToRequest = mutableListOf<String>()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            permissionsToRequest.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        if (permissionsToRequest.isNotEmpty()) {
            Log.d(TAG, "Запрашиваем разрешения: $permissionsToRequest")
            requestPermissionLauncher.launch(permissionsToRequest.toTypedArray())
        } else {
            Log.d(TAG, "Разрешения уже есть, запускаем трекинг")
            setupMap()
            startLocationTracking()  // ЭТО ДОЛЖНО ВЫЗЫВАТЬСЯ!
        }
    }

    private fun startLocationTracking() {
        try {
            val intent = Intent(this, LocationTrackingService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(this, intent)
            } else {
                startService(intent)
            }

            observeLocationUpdates()
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Ошибка запуска сервиса: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun observeLocationUpdates() {
        Log.d(TAG, "=== observeLocationUpdates ЗАПУЩЕН ===")
        lifecycleScope.launch {
            Log.d(TAG, "Корутина запущена, ожидаем локации...")
            locationHelper.locationFlow.collect { location ->
                Log.d(TAG, "📍 ПОЛУЧЕНА ЛОКАЦИЯ В COLLECT: lat=${location.latitude}, lng=${location.longitude}")
                updateCourierLocation(location)

                Log.d(TAG, "isTracking = $isTracking")
                if (isTracking) {
                    Log.d(TAG, "✅ Трекинг активен, обновляем статистику")
                    updateDistance(location)
                    updateDeliveryStats(location)
                } else {
                    Log.d(TAG, "❌ Трекинг НЕ активен")
                }
                lastLocation = location
            }
        }
    }

    private fun addDeliveryPoints() {
        deliveryPoints.forEach { point ->
            addDeliveryPointToMap(point)
        }
    }

    private fun updateCourierLocation(location: Location) {
        val geoPoint = GeoPoint(location.latitude, location.longitude)

        if (courierMarker == null) {
            courierMarker = Marker(mapView).apply {
                position = geoPoint
                title = "Курьер"
                icon = ContextCompat.getDrawable(this@MainActivity, android.R.drawable.ic_menu_directions)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            }
            mapView.overlays.add(courierMarker)
        } else {
            courierMarker?.position = geoPoint
        }

        // Обновляем линию маршрута
        updateRouteLine(geoPoint)

        // Обновляем расстояние
        updateDistance(location)

        mapView.invalidate()
    }

    private fun updateRouteLine(currentPoint: GeoPoint) {
        routePoints.add(currentPoint)

        if (polyline == null) {
            polyline = Polyline().apply {
                setPoints(routePoints)
                color = Color.BLUE
                width = 8f
            }
            mapView.overlays.add(polyline)
        } else {
            polyline?.setPoints(routePoints)
        }
    }

    private fun updateDistance(location: Location) {
        Log.d(TAG, "=== updateDistance ===")
        Log.d(TAG, "lastLocation = $lastLocation")

        lastLocation?.let { last ->
            if (isTracking) {
                val distanceMeters = last.distanceTo(location)
                Log.d(TAG, "Расстояние между точками: ${String.format("%.2f", distanceMeters)} м")

                if (distanceMeters > 2.0) {
                    totalDistance += distanceMeters / 1000f
                    Log.d(TAG, "✅ ДОБАВЛЕНО: ${String.format("%.2f", distanceMeters)} м")
                    Log.d(TAG, "✅ ВСЕГО: ${String.format("%.4f", totalDistance)} км")

                    binding.tvDistance.text = "Расстояние: ${String.format("%.3f", totalDistance)} км"
                    Log.d(TAG, "UI обновлен: расстояние = ${String.format("%.3f", totalDistance)} км")
                } else {
                    Log.d(TAG, "⏭️ Расстояние слишком маленькое: ${String.format("%.2f", distanceMeters)} м")
                }
            } else {
                Log.d(TAG, "❌ Трекинг не активен")
            }
        } ?: run {
            Log.d(TAG, "❌ lastLocation = null, первый замер")
        }

        lastLocation = location
    }

    private fun centerMapOnCourier() {
        courierMarker?.position?.let {
            mapView.controller.animateTo(it)
            mapView.controller.setZoom(18.0)
        }
    }

    private fun startDelivery() {
        Log.d(TAG, "=== НАЧАЛО ДОСТАВКИ ===")
        isTracking = true
        startTime = System.currentTimeMillis()
        totalDistance = 0f
        lastLocation = null
        routePoints.clear()

        Log.d(TAG, "startTime = $startTime")
        Log.d(TAG, "isTracking = $isTracking")

        runOnUiThread {
            binding.tvDistance.text = "Расстояние: 0.00 км"
            binding.tvTime.text = "Время: 0 мин 0 сек"
            binding.tvSpeed.text = "Скорость: 0.0 км/ч"
        }

        binding.btnStartDelivery.text = "Завершить доставку"
        binding.btnStartDelivery.setBackgroundColor(
            ContextCompat.getColor(this, android.R.color.holo_red_dark)
        )

        Toast.makeText(this, "Доставка начата", Toast.LENGTH_SHORT).show()

        startStatsUpdates()
    }

    private fun stopDelivery() {
        isTracking = false
        timerJob?.cancel() // Останавливаем таймер

        binding.btnStartDelivery.text = "Начать доставку"
        binding.btnStartDelivery.setBackgroundColor(
            ContextCompat.getColor(this, android.R.color.holo_blue_dark)
        )

        val endTime = System.currentTimeMillis()
        val duration = (endTime - startTime) / 1000 / 60

        Toast.makeText(
            this,
            "Доставка завершена\nВремя: ${duration} мин\nРасстояние: ${String.format("%.2f", totalDistance)} км",
            Toast.LENGTH_LONG
        ).show()

        resetStats()
    }

    private fun updateDeliveryStats(location: Location) {
        Log.d(TAG, "=== updateDeliveryStats ===")
        val currentTime = System.currentTimeMillis()
        val elapsedSeconds = (currentTime - startTime) / 1000
        val minutes = elapsedSeconds / 60
        val seconds = elapsedSeconds % 60

        Log.d(TAG, "Прошло времени: $minutes мин $seconds сек (${elapsedSeconds} сек)")
        Log.d(TAG, "totalDistance = ${String.format("%.4f", totalDistance)} км")

        runOnUiThread {
            binding.tvTime.text = "Время: $minutes мин $seconds сек"

            if (elapsedSeconds > 3 && totalDistance > 0) {
                val avgSpeed = totalDistance / (elapsedSeconds / 3600.0)
                binding.tvSpeed.text = "Скорость: ${String.format("%.1f", avgSpeed)} км/ч"
                Log.d(TAG, "Скорость = ${String.format("%.1f", avgSpeed)} км/ч")
            } else {
                binding.tvSpeed.text = "Скорость: 0.0 км/ч"
                if (elapsedSeconds <= 3) {
                    Log.d(TAG, "Слишком мало времени прошло")
                }
                if (totalDistance == 0f) {
                    Log.d(TAG, "Расстояние = 0")
                }
            }
        }
    }

    private fun startStatsUpdates() {
        Log.d(TAG, "startStatsUpdates запущен")
        timerJob?.cancel()
        timerJob = lifecycleScope.launch {
            while (isTracking) {
                delay(1000)
                if (isTracking) {
                    val elapsedSeconds = (System.currentTimeMillis() - startTime) / 1000
                    val minutes = elapsedSeconds / 60
                    val seconds = elapsedSeconds % 60

                    Log.d(TAG, "Таймер тик: ${minutes}мин ${seconds}сек, расстояние=${String.format("%.4f", totalDistance)}км")

                    withContext(Dispatchers.Main) {
                        binding.tvTime.text = "Время: $minutes мин $seconds сек"
                        binding.tvDistance.text = "Расстояние: ${String.format("%.3f", totalDistance)} км"

                        if (elapsedSeconds > 3 && totalDistance > 0) {
                            val avgSpeed = totalDistance / (elapsedSeconds / 3600.0)
                            binding.tvSpeed.text = "Скорость: ${String.format("%.1f", avgSpeed)} км/ч"
                        }
                    }
                }
            }
        }
    }

    private fun resetStats() {
        runOnUiThread {
            binding.tvDistance.text = "Расстояние: 0.00 км"
            binding.tvTime.text = "Время: 0 мин"
            binding.tvSpeed.text = "Скорость: 0.0 км/ч"
        }

        polyline?.let {
            mapView.overlays.remove(it)
            polyline = null
        }
        routePoints.clear()
    }

    private fun showDeliveryPointDetails(deliveryId: String) {
        val point = deliveryPoints.find { it.id == deliveryId }
        point?.let {
            AlertDialog.Builder(this)
                .setTitle(it.title)
                .setMessage("Адрес: ${it.address}\nСтатус: ${getStatusText(it.status)}")
                .setPositiveButton("OK") { dialog, _ ->
                    dialog.dismiss()
                }
                .setNeutralButton("Отметить доставленным") { dialog, _ ->
                    markAsDelivered(deliveryId)
                    dialog.dismiss()
                }
                .show()
        }
    }

    private fun getStatusText(status: String): String {
        return when (status) {
            "completed" -> "✅ Доставлено"
            "in_progress" -> "🔄 В процессе"
            else -> "⏳ Ожидает доставки"
        }
    }

    private fun markAsDelivered(deliveryId: String) {
        val point = deliveryPoints.find { it.id == deliveryId }
        point?.let {
            it.status = "completed"

            // Обновляем иконку маркера
            val marker = deliveryMarkers.find { marker ->
                marker.title == it.title
            }
            marker?.icon = ContextCompat.getDrawable(this, android.R.drawable.presence_online)

            Toast.makeText(this, "✅ Точка отмечена как доставленная", Toast.LENGTH_SHORT).show()

            // Обновляем карту
            mapView.invalidate()
        }
    }

    override fun onResume() {
        super.onResume()
        mapView.onResume()
        locationHelper.startLocationUpdates()
        myLocationOverlay.enableMyLocation()
    }

    override fun onPause() {
        super.onPause()
        mapView.onPause()
        locationHelper.stopLocationUpdates()
        myLocationOverlay.disableMyLocation()
    }

    private fun showAddPointDialog() {
        val dialog = AddDeliveryPointDialog()
        dialog.setOnPointAddedListener(object : AddDeliveryPointDialog.OnPointAddedListener {
            override fun onPointAdded(point: DeliveryPoint) {
                // Добавляем точку в список
                deliveryPoints.add(point)
                // Добавляем маркер на карту
                addDeliveryPointToMap(point)
                Toast.makeText(this@MainActivity, "✅ Точка добавлена: ${point.title}", Toast.LENGTH_LONG).show()
            }
        })
        dialog.show(supportFragmentManager, "AddPointDialog")
    }

    private fun startRouteSelectionMode() {
        isSelectingRouteMode = true
        selectingStep = 0
        selectedStartPoint = null
        selectedEndPoint = null

        // Очищаем предыдущие маркеры
        startMarker?.let { mapView.overlays.remove(it) }
        endMarker?.let { mapView.overlays.remove(it) }
        routePolyline?.let { mapView.overlays.remove(it) }

        // Меняем внешний вид кнопки
        binding.btnBuildRoute.text = "Отменить"
        binding.btnBuildRoute.setBackgroundColor(
            ContextCompat.getColor(this, android.R.color.holo_red_dark)
        )

        // Показываем индикатор режима
        binding.tvModeIndicator.text = "📍 Нажмите на карту, чтобы выбрать НАЧАЛЬНУЮ точку"
        binding.tvModeIndicator.visibility = View.VISIBLE

        Toast.makeText(this, "Нажмите на карту, чтобы выбрать начало маршрута", Toast.LENGTH_LONG).show()
    }

    private fun addDeliveryPointToMap(point: DeliveryPoint) {
        val geoPoint = GeoPoint(point.lat, point.lng)
        val marker = Marker(mapView).apply {
            position = geoPoint
            title = point.title
            snippet = point.address
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)

            // Иконка в зависимости от статуса
            val iconRes = when (point.status) {
                "completed" -> android.R.drawable.presence_online
                "in_progress" -> android.R.drawable.presence_away
                else -> android.R.drawable.ic_menu_mylocation
            }
            icon = ContextCompat.getDrawable(this@MainActivity, iconRes)

            setOnMarkerClickListener { _, _ ->
                showDeliveryPointDetails(point.id)
                true
            }
        }

        mapView.overlays.add(marker)
        deliveryMarkers.add(marker)
        mapView.invalidate()
    }
}