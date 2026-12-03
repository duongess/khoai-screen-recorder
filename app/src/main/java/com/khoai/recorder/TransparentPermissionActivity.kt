package com.khoai.recorder

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle

// Activity trong suốt làm cầu nối xin quyền quay màn hình từ Service
class TransparentPermissionActivity : Activity() {
    private val REQ_CODE_CAPTURE = 1001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val mode = intent.getStringExtra("ACTION_MODE")
        if (mode == "SHOW_BUBBLE") {
            startService(Intent(this, FloatingRecorderService::class.java))
            finish()
            return
        }

        // Bật hộp thoại hệ thống xin quyền quay màn hình
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(mpm.createScreenCaptureIntent(), REQ_CODE_CAPTURE)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQ_CODE_CAPTURE && resultCode == RESULT_OK && data != null) {
            // Chuyển token quyền quay màn hình sang Service chạy ngầm
            val serviceIntent = Intent(this, FloatingRecorderService::class.java).apply {
                action = "ACTION_START_RECORD"
                putExtra("RESULT_CODE", resultCode)
                putExtra("DATA", data)
            }
            startForegroundService(serviceIntent)
        }
        finish()
    }
}
