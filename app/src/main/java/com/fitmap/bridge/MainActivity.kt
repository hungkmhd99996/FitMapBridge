package com.fitmap.bridge

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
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

        val prefs = getSharedPreferences(MapsListenerService.PREFS_NAME, Context.MODE_PRIVATE)
        val pad = (20 * resources.displayMetrics.density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        val title = TextView(this).apply {
            text = "FitMap Bridge"
            textSize = 24f
            setPadding(0, 0, 0, pad / 2)
        }
        root.addView(title)

        statusText = TextView(this).apply {
            textSize = 15f
            setPadding(0, 0, 0, pad)
        }
        root.addView(statusText)

        val btnNotifyPerm = Button(this).apply {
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
        }
        root.addView(btnNotifyPerm)

        val btnListenerPerm = Button(this).apply {
            text = "2. Bật quyền truy cập thông báo"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        }
        root.addView(btnListenerPerm)

        val switchEnabled = Switch(this).apply {
            text = "Bật chuyển đổi từ Google Maps"
            isChecked = prefs.getBoolean(MapsListenerService.KEY_ENABLED, true)
            setPadding(0, pad, 0, pad / 2)
            setOnCheckedChangeListener { _, isChecked ->
                prefs.edit().putBoolean(MapsListenerService.KEY_ENABLED, isChecked).apply()
            }
        }
        root.addView(switchEnabled)

        val switchSingleLine = Switch(this).apply {
            text = "Chế độ mũi tên 1 dòng"
            isChecked = prefs.getBoolean(MapsListenerService.KEY_SINGLE_LINE, false)
            setPadding(0, 0, 0, pad)
            setOnCheckedChangeListener { _, isChecked ->
                prefs.edit().putBoolean(MapsListenerService.KEY_SINGLE_LINE, isChecked).apply()
            }
        }
        root.addView(switchSingleLine)

        val btnTestBlock = Button(this).apply {
            text = "Test mẫu: Mũi tên móc câu"
            setOnClickListener {
                MapsListenerService.sendTestNotification(this@MainActivity, singleLine = false)
            }
        }
        root.addView(btnTestBlock)

        val btnTestLine = Button(this).apply {
            text = "Test mẫu: Mũi tên 1 dòng"
            setOnClickListener {
                MapsListenerService.sendTestNotification(this@MainActivity, singleLine = true)
            }
        }
        root.addView(btnTestLine)

        val btnTestEmoji = Button(this).apply {
            text = "Test bộ Emoji mũi tên"
            setOnClickListener {
                MapsListenerService.postBridgeNotification(
                    this@MainActivity,
                    title = "Test Emoji",
                    body = "1: ↪️ ↩️ ⬆️\n2: ➡️ ⬅️ ↗️ ↖️\n3: 🔄 ↱ ↰ → ← ↑",
                    onlyAlertOnce = false
                )
            }
        }
        root.addView(btnTestEmoji)

        val scroll = ScrollView(this).apply {
            addView(root)
        }
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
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
