package com.example.deliverytracker.utils

import android.util.Log
import com.example.deliverytracker.models.RouteResponse
import com.google.gson.Gson
import okhttp3.OkHttpClient
import okhttp3.Request
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.Polyline
import java.io.IOException
import java.util.concurrent.TimeUnit

class RouteHelper {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()
    private val TAG = "RouteHelper"

    interface RouteCallback {
        fun onRouteSuccess(polyline: Polyline, distance: Double, duration: Double)
        fun onRouteError(error: String)
    }

    fun getRoute(start: GeoPoint, end: GeoPoint, callback: RouteCallback) {
        val url = "http://router.project-osrm.org/route/v1/driving/${start.longitude},${start.latitude};${end.longitude},${end.latitude}?overview=full&geometries=polyline"
        Log.d(TAG, "Запрос маршрута: $url")
        val request = Request.Builder()
            .url(url)
            .build()
        Thread {
            try {
                val response = client.newCall(request).execute()
                if (response.isSuccessful) {
                    val responseBody = response.body?.string()
                    Log.d(TAG, "Ответ получен: $responseBody")
                    if (responseBody != null) {
                        val routeResponse = gson.fromJson(responseBody, RouteResponse::class.java)
                        if (routeResponse.routes.isNotEmpty()) {
                            val route = routeResponse.routes[0]
                            val geometry = route.geometry
                            val points = decodePolyline(geometry)
                            val polyline = Polyline().apply {
                                setPoints(points)
                                color = android.graphics.Color.parseColor("#FF5722")
                                width = 8f
                            }
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                callback.onRouteSuccess(polyline, route.distance, route.duration)
                            }
                        } else {
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                callback.onRouteError("Маршрут не найден")
                            }
                        }
                    }
                } else {
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        callback.onRouteError("Ошибка сервера: ${response.code}")
                    }
                }
            } catch (e: IOException) {
                Log.e(TAG, "Ошибка сети: ${e.message}")
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    callback.onRouteError("Ошибка сети: ${e.message}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Ошибка: ${e.message}")
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    callback.onRouteError("Ошибка: ${e.message}")
                }
            }
        }.start()
    }

    // Декодирование polyline (алгоритм Google)
    private fun decodePolyline(encoded: String): ArrayList<GeoPoint> {
        val points = ArrayList<GeoPoint>()
        var index = 0
        var lat = 0
        var lng = 0

        while (index < encoded.length) {
            var b: Int
            var shift = 0
            var result = 0
            do {
                b = encoded[index++].code - 63
                result = result or (b and 0x1f shl shift)
                shift += 5
            } while (b >= 0x20)
            val dlat = if (result and 1 != 0) (result shr 1).inv() else result shr 1
            lat += dlat

            shift = 0
            result = 0
            do {
                b = encoded[index++].code - 63
                result = result or (b and 0x1f shl shift)
                shift += 5
            } while (b >= 0x20)
            val dlng = if (result and 1 != 0) (result shr 1).inv() else result shr 1
            lng += dlng

            val p = GeoPoint((lat.toDouble() / 1E5), (lng.toDouble() / 1E5))
            points.add(p)
        }
        return points
    }
}