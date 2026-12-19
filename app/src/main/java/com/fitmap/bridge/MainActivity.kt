package com.fitmap.bridge

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        MapParser.loadConfig(this)
        val prefs = getSharedPreferences(MapsListenerService.PREFS_NAME, Context.MODE_PRIVATE)

        // Tự động khởi chạy lại các dịch vụ cảnh báo nếu đã bật sẵn
        if (prefs.getBoolean(WazeCameraMonitor.KEY_WAZE_ENABLED, false)) {
            WazeCameraMonitor.start(this)
        }
        if (prefs.getBoolean(OsmSpeedMonitor.KEY_OSM_ENABLED, false)) {
            OsmSpeedMonitor.start(this)
        }

        val pad = (18 * resources.displayMetrics.density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        root.addView(TextView(this).apply {
            text = "FitMap Bridge"
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, pad / 2)
        })

        statusText = TextView(this).apply {
            textSize = 15f
            setPadding(0, 0, 0, pad / 2)
        }
        root.addView(statusText)

        root.addView(Button(this).apply {
            text = "1. Cấp quyền gửi thông báo (Android 13+)"
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ActivityCompat.requestPermissions(
                        this@MainActivity,
                        arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                        100
                    )
                }
            }
        })

        root.addView(Button(this).apply {
            text = "2. Bật quyền truy cập thông báo"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        })

        root.addView(Button(this).apply {
            text = "3. Cấp quyền GPS (báo Camera & Tốc độ)"
            setOnClickListener {
                ActivityCompat.requestPermissions(
                    this@MainActivity,
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ),
                    101
                )
            }
        })

        root.addView(Switch(this).apply {
            text = "Bật chuyển đổi từ Google Maps"
            isChecked = prefs.getBoolean(MapsListenerService.KEY_ENABLED, true)
            setPadding(0, pad / 2, 0, pad / 4)
            setOnCheckedChangeListener { _, isChecked ->
                prefs.edit().putBoolean(MapsListenerService.KEY_ENABLED, isChecked).apply()
            }
        })

        root.addView(Switch(this).apply {
            text = "Chế độ mũi tên 1 dòng"
            isChecked = prefs.getBoolean(MapsListenerService.KEY_SINGLE_LINE, false)
            setPadding(0, 0, 0, pad / 4)
            setOnCheckedChangeListener { _, isChecked ->
                prefs.edit().putBoolean(MapsListenerService.KEY_SINGLE_LINE, isChecked).apply()
            }
        })

        root.addView(Switch(this).apply {
            text = "Cảnh báo Camera phạt nguội (Waze)"
            isChecked = prefs.getBoolean(WazeCameraMonitor.KEY_WAZE_ENABLED, false)
            setPadding(0, pad / 4, 0, pad / 4)
            setOnCheckedChangeListener { _, isChecked ->
                prefs.edit().putBoolean(WazeCameraMonitor.KEY_WAZE_ENABLED, isChecked).apply()
                if (isChecked) {
                    WazeCameraMonitor.start(this@MainActivity)
                } else {
                    WazeCameraMonitor.stop()
                }
            }
        })

        root.addView(Switch(this).apply {
            text = "Cảnh báo tốc độ maxspeed (OSM)"
            isChecked = prefs.getBoolean(OsmSpeedMonitor.KEY_OSM_ENABLED, false)
            setPadding(0, 0, 0, pad / 2)
            setOnCheckedChangeListener { _, isChecked ->
                prefs.edit().putBoolean(OsmSpeedMonitor.KEY_OSM_ENABLED, isChecked).apply()
                if (isChecked) {
                    OsmSpeedMonitor.start(this@MainActivity)
                } else {
                    OsmSpeedMonitor.stop()
                }
            }
        })

        // Khu vực căn chỉnh mũi tên trực tiếp
        root.addView(TextView(this).apply {
            text = "Căn chỉnh mũi tên trên đồng hồ"
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, pad / 2, 0, pad / 4)
        })

        root.addView(createStepperRow(
            label = "Dịch cả sơ đồ ra giữa",
            min = 8,
            max = 40,
            getValue = { MapParser.totalSlots },
            setValue = {
                MapParser.totalSlots = it
                MapParser.saveConfig(this)
            }
        ))

        root.addView(createStepperRow(
            label = "Nét dọc ┃ của Rẽ trái",
            min = 0,
            max = 16,
            getValue = { MapParser.leftStemSpaces },
            setValue = {
                MapParser.leftStemSpaces = it
                MapParser.saveConfig(this)
            }
        ))

        root.addView(createStepperRow(
            label = "Nét dọc ┃ của Rẽ phải",
            min = 0,
            max = 12,
            getValue = { MapParser.rightStemSpaces },
            setValue = {
                MapParser.rightStemSpaces = it
                MapParser.saveConfig(this)
            }
        ))

        root.addView(createStepperRow(
            label = "Dịch dòng số mét",
            min = -10,
            max = 10,
            getValue = { MapParser.distOffset },
            setValue = {
                MapParser.distOffset = it
                MapParser.saveConfig(this)
            }
        ))

        root.addView(TextView(this).apply {
            text = "Bấm test sau mỗi lần chỉnh:"
            textSize = 14f
            setPadding(0, pad / 2, 0, pad / 4)
        })

        root.addView(Button(this).apply {
            text = "Test Rẽ trái (←━┓)"
            setOnClickListener {
                val parsed = MapParser.parse("Rẽ trái", "30m vào Phố Huế", singleLineMode = false)
                MapsListenerService.postBridgeNotification(this@MainActivity, parsed.title, parsed.body, onlyAlertOnce = false)
            }
        })

        root.addView(Button(this).apply {
            text = "Test Rẽ phải (┏━→)"
            setOnClickListener {
                val parsed = MapParser.parse("Rẽ phải", "150m vào Phố Huế", singleLineMode = false)
                MapsListenerService.postBridgeNotification(this@MainActivity, parsed.title, parsed.body, onlyAlertOnce = false)
            }
        })

        root.addView(Button(this).apply {
            text = "Test Đi thẳng (↑)"
            setOnClickListener {
                val parsed = MapParser.parse("Đi thẳng", "200m theo Trần Hưng Đạo", singleLineMode = false)
                MapsListenerService.postBridgeNotification(this@MainActivity, parsed.title, parsed.body, onlyAlertOnce = false)
            }
        })

        root.addView(Button(this).apply {
            text = "Test mẫu: Mũi tên 1 dòng"
            setOnClickListener {
                MapsListenerService.sendTestNotification(this@MainActivity, singleLine = true)
            }
        })

        root.addView(Button(this).apply {
            text = "Test báo Camera phạt nguội (Waze)"
            setOnClickListener {
                MapsListenerService.postBridgeNotification(
                    this@MainActivity,
                    title = "[!] CAM TOC DO",
                    body = "450m phia truoc\nĐường Trần Hưng Đạo",
                    onlyAlertOnce = false
                )
            }
        })

        root.addView(Button(this).apply {
            text = "Test báo Biển tốc độ & Quá tốc độ (OSM)"
            setOnClickListener {
                MapsListenerService.postBridgeNotification(
                    this@MainActivity,
                    title = "[50] BIEN TOC DO",
                    body = "Gioi han: 50 km/h\nToc do: 55 km/h\nĐường Trần Hưng Đạo",
                    onlyAlertOnce = false
                )
            }
        })

        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun createStepperRow(
        label: String,
        min: Int,
        max: Int,
        getValue: () -> Int,
        setValue: (Int) -> Unit
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 6, 0, 6)
        }

        val labelView = TextView(this).apply {
            text = label
            textSize = 15f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val valueView = TextView(this).apply {
            text = getValue().toString()
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            minWidth = (40 * resources.displayMetrics.density).toInt()
        }

        val btnMinus = Button(this).apply {
            text = "−"
            minimumWidth = 0
            minWidth = (46 * resources.displayMetrics.density).toInt()
            setOnClickListener {
                val next = (getValue() - 1).coerceIn(min, max)
                setValue(next)
                valueView.text = next.toString()
            }
        }

        val btnPlus = Button(this).apply {
            text = "+"
            minimumWidth = 0
            minWidth = (46 * resources.displayMetrics.density).toInt()
            setOnClickListener {
                val next = (getValue() + 1).coerceIn(min, max)
                setValue(next)
                valueView.text = next.toString()
            }
        }

        row.addView(labelView)
        row.addView(btnMinus)
        row.addView(valueView)
        row.addView(btnPlus)
        return row
    }

    override fun onResume() {
        super.onResume()
        MapParser.loadConfig(this)
        updateStatus()
    }

    private fun updateStatus() {
        val hasListener = NotificationManagerCompat.getEnabledListenerPackages(this)
            .contains(packageName)
        val hasPostNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        statusText.text = buildString {
            append("• Quyền gửi thông báo: ")
            append(if (hasPostNotif) "ĐÃ BẬT" else "CHƯA BẬT")
            append("\n• Đọc thông báo Google Maps: ")
            append(if (hasListener) "ĐÃ BẬT" else "CHƯA BẬT")
        }
    }
}
