package com.fitmap.bridge

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object WazeCameraMonitor {

    const val KEY_WAZE_ENABLED = "waze_camera_enabled"

    private val executor = Executors.newSingleThreadExecutor()
    private val alertedCooldown = ConcurrentHashMap<String, Long>()
    private var locationManager: LocationManager? = null
    private var lastFetchMs = 0L
    private var isRunning = false

    private const val FETCH_INTERVAL_MS = 18_000L       // Gọi Waze mỗi 18 giây
    private const val ALERT_RADIUS_METERS = 700.0       // Báo khi cách <= 700m
    private const val COOLDOWN_MS = 180_000L            // Không báo lặp lại cùng 1 camera trong 3 phút
    private const val BOX_DELTA = 0.015                 // Bán kính quét ~1.5km quanh vị trí hiện tại

    private var listener: LocationListener? = null

    @SuppressLint("MissingPermission")
    fun start(context: Context) {
        if (isRunning) return
        val appCtx = context.applicationContext
        val lm = appCtx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        locationManager = lm

        val locListener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val now = System.currentTimeMillis()
                if (now - lastFetchMs < FETCH_INTERVAL_MS) return
                lastFetchMs = now
                executor.execute { checkNearbyCameras(appCtx, location) }
            }

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        listener = locListener

        try {
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 5000L, 20f, locListener)
            }
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 10000L, 50f, locListener)
            }
            isRunning = true
        } catch (_: SecurityException) {
            isRunning = false
        }
    }

    fun stop() {
        val locListener = listener
        if (locListener != null) {
            locationManager?.removeUpdates(locListener)
        }
        listener = null
        isRunning = false
    }

    private fun checkNearbyCameras(context: Context, myLoc: Location) {
        val top = myLoc.latitude + BOX_DELTA
        val bottom = myLoc.latitude - BOX_DELTA
        val left = myLoc.longitude - BOX_DELTA
        val right = myLoc.longitude + BOX_DELTA

        val apiUrl = "https://www.waze.com/live-map/api/georss" +
            "?top=$top&bottom=$bottom&left=$left&right=$right" +
            "&env=row&types=alerts"

        val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6000
            readTimeout = 6000
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36"
            )
            setRequestProperty("Referer", "https://www.waze.com/live-map/")
        }

        try {
            if (conn.responseCode != 200) return
            val responseText = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(responseText)
            val alerts = json.optJSONArray("alerts") ?: return

            var closestDist = Double.MAX_VALUE
            var closestTitle = ""
            var closestBody = ""
            var closestId = ""

            val now = System.currentTimeMillis()
            for (i in 0 until alerts.length()) {
                val a = alerts.optJSONObject(i) ?: continue
                val type = a.optString("type", "").uppercase()
                val subtype = a.optString("subtype", "").uppercase()

                val label = mapAlertLabel(type, subtype) ?: continue

                val locObj = a.optJSONObject("location") ?: continue
                val lon = locObj.optDouble("x", Double.NaN)
                val lat = locObj.optDouble("y", Double.NaN)
                if (lon.isNaN() || lat.isNaN()) continue

                val dist = haversineMeters(myLoc.latitude, myLoc.longitude, lat, lon)
                if (dist > ALERT_RADIUS_METERS) continue

                val uuid = a.optString("uuid", "${lat}_${lon}")
                val lastAlert = alertedCooldown[uuid] ?: 0L
                if (now - lastAlert < COOLDOWN_MS) continue

                if (dist < closestDist) {
                    val street = a.optString("street", "").trim()
                    closestDist = dist
                    closestId = uuid
                    closestTitle = "[!] $label"
                    closestBody = buildString {
                        append("${dist.toInt()}m phia truoc")
                        if (street.isNotEmpty()) append("\n$street")
                    }
                }
            }

            if (closestId.isNotEmpty()) {
                alertedCooldown[closestId] = now
                MapsListenerService.postBridgeNotification(
                    context = context,
                    title = closestTitle,
                    body = closestBody,
                    onlyAlertOnce = false
                )
            }
        } catch (_: Exception) {
            // Bỏ qua lỗi mạng tạm thời để không crash app
        } finally {
            conn.disconnect()
        }
    }

    private fun mapAlertLabel(type: String, subtype: String): String? {
        return when {
            subtype.contains("RED_LIGHT") -> "CAM DEN DO"
            subtype.contains("SPEED") && (subtype.contains("CAM") || type.contains("CAM")) -> "CAM TOC DO"
            type.contains("CAM") || subtype.contains("CAM") -> "CAMERA PHAT NGUOI"
            type == "POLICE" -> "CO CANH SAT / CHOT"
            else -> null
        }
    }

    private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(a))
    }
}
