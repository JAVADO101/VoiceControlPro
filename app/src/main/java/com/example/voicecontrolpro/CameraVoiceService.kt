package com.example.voicecontrolpro

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.*
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat

class CameraVoiceService : BaseVoiceService() {

    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null
    private var overlayView: PreviewView? = null
    private var windowManager: WindowManager? = null

    override fun getFeatureId(): Int = 2
    override fun getFeatureTitle(): String = "فیلم‌برداری صوتی"

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(
                102,
                buildNotification("در حال آماده‌سازی دوربین..."),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(102, buildNotification("در حال آماده‌سازی دوربین..."))
        }

        setupCamera()
        startVoskListening()
        return START_STICKY
    }

    private fun setupCamera() {
        try {
            windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            overlayView = PreviewView(this)

            val params = WindowManager.LayoutParams(
                2, 2,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else
                    @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
            }
            windowManager?.addView(overlayView, params)

            val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
            cameraProviderFuture.addListener({
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(overlayView?.surfaceProvider)
                }
                val recorder = Recorder.Builder()
                    .setQualitySelector(QualitySelector.from(Quality.HD))
                    .build()
                videoCapture = VideoCapture.withOutput(recorder)

                val prefs = getSharedPreferences("VoiceAppPrefs", Context.MODE_PRIVATE)
                val useFront = prefs.getBoolean("USE_FRONT_CAMERA", false)
                val selector = if (useFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA

                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, selector, preview, videoCapture)
            }, ContextCompat.getMainExecutor(this))
        } catch (e: Exception) {
            updateNotification("خطا در اتصال دوربین: ${e.message}")
        }
    }

    override fun onCommandAction(action: VoiceCommandParser.Action) {
        when (action) {
            VoiceCommandParser.Action.START_VIDEO -> {
                if (!isRecording) startRec()
            }
            VoiceCommandParser.Action.STOP_VIDEO -> {
                if (isRecording) stopRec()
            }
            else -> {}
        }
    }

    @SuppressLint("MissingPermission")
    private fun startRec() {
        val vc = videoCapture ?: return
        try {
            val outFile = getOutputFile("mp4")
            val outputOptions = FileOutputOptions.Builder(outFile).build()
            activeRecording = vc.output
                .prepareRecording(this, outputOptions)
                .start(ContextCompat.getMainExecutor(this)) { event ->
                    if (event is VideoRecordEvent.Start) {
                        isRecording = true
                        updateNotification("🔴 در حال فیلم‌برداری...")
                    }
                    if (event is VideoRecordEvent.Finalize) {
                        isRecording = false
                        updateNotification("✅ ویدیو ذخیره شد. آماده دستور بعدی...")
                    }
                }
        } catch (e: Exception) {
            updateNotification("خطا در شروع فیلم‌برداری: ${e.message}")
        }
    }

    private fun stopRec() {
        try {
            activeRecording?.stop()
            activeRecording = null
            isRecording = false
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        stopRec()
        if (overlayView != null) {
            try { windowManager?.removeView(overlayView) } catch (_: Exception) {}
        }
        super.onDestroy()
    }
}
