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
import java.net.URLEncoder
import java.util.concurrent.Executors

object OsmSpeedMonitor {

    const val KEY_OSM_ENABLED = "osm_speed_enabled"

    private val executor = Executors.newSingleThreadExecutor()
    private val numberRegex = Regex("""(\d+)""")
    private var locationManager: LocationManager? = null
    private var listener: LocationListener? = null
    private var isRunning = false

    private var lastFetchMs = 0L
    private var lastSpeedLimit: Int? = null
    private var lastOverspeedAlertMs = 0L

    private const val FETCH_INTERVAL_MS = 20_000L       // Gọi Overpass API mỗi 20 giây
    private const val OVERSPEED_COOLDOWN_MS = 60_000L   // Nhắc quá tốc độ tối đa 1 phút/lần
    private const val SEARCH_RADIUS_METERS = 35         // Quét đoạn đường trong bán kính 35m

    @SuppressLint("MissingPermission")
    fun start(context: Context) {
        if (isRunning) return
        val appCtx = context.applicationContext
        val lm = appCtx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        locationManager = lm

        val locListener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val now = System.currentTimeMillis()
                val currentKmh = if (location.hasSpeed()) (location.speed * 3.6f).toInt() else -1

                // Kiểm tra quá tốc độ ngay lập tức dựa trên biển tốc độ gần nhất
                val knownLimit = lastSpeedLimit
                if (knownLimit != null && currentKmh > knownLimit + 3) {
                    if (now - lastOverspeedAlertMs >= OVERSPEED_COOLDOWN_MS) {
                        lastOverspeedAlertMs = now
                        MapsListenerService.postBridgeNotification(
                            context = appCtx,
                            title = "[!] QUA TOC DO",
                            body = "Dang chay: $currentKmh km/h\nGioi han: $knownLimit km/h",
                            onlyAlertOnce = false
                        )
                    }
                }

                // Giới hạn tần suất gọi API OpenStreetMap
                if (now - lastFetchMs < FETCH_INTERVAL_MS) return
                lastFetchMs = now
                executor.execute { fetchMaxSpeed(appCtx, location, currentKmh) }
            }

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        listener = locListener

        try {
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 4000L, 15f, locListener)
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
        lastSpeedLimit = null
        isRunning = false
    }

    private fun fetchMaxSpeed(context: Context, loc: Location, currentKmh: Int) {
        val query = """[out:json][timeout:6];way(around:$SEARCH_RADIUS_METERS,${loc.latitude},${loc.longitude})["highway"]["maxspeed"];out tags 3;"""
        val encoded = URLEncoder.encode(query, "UTF-8")
        val apiUrl = "https://overpass-api.de/api/interpreter?data=$encoded"

        val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 7000
            readTimeout = 7000
            setRequestProperty("User-Agent", "FitMapBridge/1.0 (Android)")
        }

        try {
            if (conn.responseCode != 200) return
            val responseText = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(responseText)
            val elements = json.optJSONArray("elements") ?: return
            if (elements.length() == 0) return

            var foundLimit: Int? = null
            var streetName = ""

            for (i in 0 until elements.length()) {
                val tags = elements.optJSONObject(i)?.optJSONObject("tags") ?: continue
                val rawMax = tags.optString("maxspeed", "").trim()
                val num = numberRegex.find(rawMax)?.groupValues?.get(1)?.toIntOrNull()
                if (num != null && num in 10..130) {
                    foundLimit = num
                    streetName = tags.optString("name", "").trim()
                    break
                }
            }

            if (foundLimit != null && foundLimit != lastSpeedLimit) {
                lastSpeedLimit = foundLimit
                val body = buildString {
                    append("Gioi han: $foundLimit km/h")
                    if (currentKmh >= 0) append("\nToc do: $currentKmh km/h")
                    if (streetName.isNotEmpty()) append("\n$streetName")
                }
                MapsListenerService.postBridgeNotification(
                    context = context,
                    title = "[$foundLimit] BIEN TOC DO",
                    body = body,
                    onlyAlertOnce = false
                )
            }
        } catch (_: Exception) {
            // Bỏ qua lỗi mạng tạm thời để không crash app
        } finally {
            conn.disconnect()
        }
    }
}
