package com.khoai.recorder

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Xin quyền ghi âm và thông báo
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        ActivityCompat.requestPermissions(this, perms.toTypedArray(), 100)

        // Giao diện tối giản bằng code
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }

        // Nút cấp quyền bong bóng nổi
        val btnOverlay = Button(this).apply {
            text = "1. Cap quyen Bong bong noi (Overlay)"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                } else {
                    Toast.makeText(this@MainActivity, "Da co quyen Overlay", Toast.LENGTH_SHORT).show()
                }
            }
        }

        // Nút cấp quyền chụp màn hình 1 chạm
        val btnAccess = Button(this).apply {
            text = "2. Bat quyen Chup man hinh (Accessibility)"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        // Nút bật thử bong bóng ngay
        val btnStartBubble = Button(this).apply {
            text = "3. Hien bong bong ngay"
            setOnClickListener {
                if (Settings.canDrawOverlays(this@MainActivity)) {
                    startService(Intent(this@MainActivity, FloatingRecorderService::class.java))
                    finish()
                } else {
                    Toast.makeText(this@MainActivity, "Hay cap quyen Overlay truoc", Toast.LENGTH_SHORT).show()
                }
            }
        }

        layout.addView(btnOverlay)
        layout.addView(btnAccess)
        layout.addView(btnStartBubble)
        setContentView(layout)
    }
}