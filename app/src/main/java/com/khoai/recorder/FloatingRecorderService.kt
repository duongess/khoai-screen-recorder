package com.khoai.recorder

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat

class FloatingRecorderService : Service() {

    private lateinit var windowManager: WindowManager
    private var bubbleView: View? = null
    private lateinit var btnRecord: TextView

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null
    private var currentVideoUri: Uri? = null
    private var currentPfd: ParcelFileDescriptor? = null
    private var isRecording = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        showFloatingBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "ACTION_START_RECORD") {
            val resultCode = intent.getIntExtra("RESULT_CODE", -1)
            val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra("DATA", Intent::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra("DATA")
            }

            if (data != null && !isRecording) {
                startForegroundNotification()
                startRecording(resultCode, data)
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundNotification() {
        val channelId = "khoai_record_channel"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(channelId, "Khoai Recorder", NotificationManager.IMPORTANCE_LOW)
        )
        val notification = Notification.Builder(this, channelId)
            .setContentTitle("Khoai Recorder")
            .setContentText("Dang quay man hinh...")
            .setSmallIcon(R.drawable.ic_tile)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(1, notification)
        }
    }

    private fun showFloatingBubble() {
        if (bubbleView != null) return

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(16, 12, 16, 12)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC1E1E1E"))
                cornerRadius = 48f
            }
        }

        btnRecord = createChipButton("REC", Color.parseColor("#E53935"))
        val btnShot = createChipButton("SHOT", Color.parseColor("#1E88E5"))
        val btnClose = createChipButton("X", Color.parseColor("#616161"))

        container.addView(btnRecord)
        container.addView(btnShot)
        container.addView(btnClose)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 50
            y = 300
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager.updateViewLayout(container, params)
                    true
                }
                else -> false
            }
        }

        btnRecord.setOnClickListener {
            if (!isRecording) {
                val permIntent = Intent(this, TransparentPermissionActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(permIntent)
            } else {
                stopRecording()
            }
        }

        btnShot.setOnClickListener {
            val acc = ScreenCaptureAccessibilityService.instance
            if (acc != null) {
                bubbleView?.visibility = View.INVISIBLE
                container.postDelayed({
                    acc.takeScreenshotNow()
                    container.postDelayed({ bubbleView?.visibility = View.VISIBLE }, 300)
                }, 150)
            } else {
                Toast.makeText(this, "Chua bat Accessibility", Toast.LENGTH_SHORT).show()
            }
        }

        btnClose.setOnClickListener {
            if (isRecording) stopRecording()
            stopSelf()
        }

        bubbleView = container
        windowManager.addView(container, params)
    }

    private fun createChipButton(label: String, bgColor: Int): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(20, 10, 20, 10)
            background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = 32f
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(6, 0, 6, 0) }
        }
    }

    private fun startRecording(resultCode: Int, data: Intent) {
        try {
            val metrics = resources.displayMetrics
            val width = (metrics.widthPixels / 16) * 16
            val height = (metrics.heightPixels / 16) * 16
            val dpi = metrics.densityDpi

            val hasMic = ContextCompat.checkSelfPermission(
                this, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

            // Lưu vào DCIM/KhoaiRecorder và đánh dấu IS_PENDING = 1 khi đang ghi
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "REC_${System.currentTimeMillis()}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "DCIM/KhoaiRecorder")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Khong tao duoc file MediaStore")
            val pfd = contentResolver.openFileDescriptor(uri, "w")
                ?: throw IllegalStateException("Khong mo duoc FileDescriptor")

            currentVideoUri = uri
            currentPfd = pfd

            mediaRecorder = MediaRecorder(this).apply {
                if (hasMic) setAudioSource(MediaRecorder.AudioSource.MIC)
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setOutputFile(pfd.fileDescriptor)
                setVideoSize(width, height)
                setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                if (hasMic) setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setVideoEncodingBitRate(5_000_000)
                setVideoFrameRate(30)
                prepare()
            }

            val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjection = mpm.getMediaProjection(resultCode, data)

            mediaProjection?.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    if (isRecording) stopRecording()
                }
            }, Handler(Looper.getMainLooper()))

            virtualDisplay = mediaProjection?.createVirtualDisplay(
                "KhoaiDisplay", width, height, dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                mediaRecorder?.surface, null, null
            )

            mediaRecorder?.start()
            isRecording = true
            btnRecord.text = "STOP"
        } catch (e: Exception) {
            Toast.makeText(this, "Loi: ${e.message}", Toast.LENGTH_LONG).show()
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
    }

    private fun stopRecording() {
        try {
            mediaRecorder?.stop()
            mediaRecorder?.reset()
            mediaRecorder?.release()
        } catch (_: Exception) {}

        try {
            currentPfd?.close()
        } catch (_: Exception) {}

        // Gỡ cờ IS_PENDING để Bộ sưu tập hiển thị video ngay lập tức
        currentVideoUri?.let { uri ->
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.IS_PENDING, 0)
            }
            contentResolver.update(uri, values, null, null)
        }

        virtualDisplay?.release()
        mediaProjection?.stop()

        mediaRecorder = null
        currentPfd = null
        currentVideoUri = null
        virtualDisplay = null
        mediaProjection = null
        isRecording = false
        btnRecord.text = "REC"
        stopForeground(STOP_FOREGROUND_REMOVE)
        Toast.makeText(this, "Da luu vao DCIM/KhoaiRecorder", Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (bubbleView != null) {
            windowManager.removeView(bubbleView)
            bubbleView = null
        }
    }
}