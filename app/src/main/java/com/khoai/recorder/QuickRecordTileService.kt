package com.khoai.recorder

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService

class QuickRecordTileService : TileService() {
    override fun onClick() {
        super.onClick()
        // Khởi chạy bong bóng nổi và tự động đóng thanh thông báo
        val intent = Intent(this, TransparentPermissionActivity::class.java).apply {
            putExtra("ACTION_MODE", "SHOW_BUBBLE")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}