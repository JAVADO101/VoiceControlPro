package com.example.voicecontrolpro

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import java.io.FileOutputStream

class ScreenVoiceService : BaseVoiceService() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null

    override fun getFeatureId(): Int = 3
    override fun getFeatureTitle(): String = "ضبط صفحه و اسکرین‌شات"

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                103,
                buildNotification("در حال آماده‌سازی ضبط صفحه..."),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(103, buildNotification("در حال آماده‌سازی ضبط صفحه..."))
        }

        val code = intent?.getIntExtra("PROJECTION_CODE", Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra("PROJECTION_DATA", Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra("PROJECTION_DATA")
        }

        if (code == Activity.RESULT_OK && data != null) {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjection = mgr.getMediaProjection(code, data)
            startVoskListening()
        } else {
            updateNotification("مجوز ضبط صفحه دریافت نشد")
            stopSelf()
        }

        return START_STICKY
    }

    override fun onCommandAction(action: VoiceCommandParser.Action) {
        when (action) {
            VoiceCommandParser.Action.START_SCREEN -> {
                if (!isRecording) startScreenRec()
            }
            VoiceCommandParser.Action.STOP_SCREEN -> {
                if (isRecording) stopScreenRec()
            }
            VoiceCommandParser.Action.TAKE_SCREENSHOT -> {
                if (!isRecording) captureScreenshot()
            }
            else -> {}
        }
    }

    private fun startScreenRec() {
        val projection = mediaProjection ?: return
        try {
            val metrics = DisplayMetrics()
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)

            val outFile = getOutputFile("mp4")
            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }.apply {
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                setVideoSize(720, 1280)
                setVideoFrameRate(24)
                setVideoEncodingBitRate(3_000_000)
                setOutputFile(outFile.absolutePath)
                prepare()
            }

            virtualDisplay = projection.createVirtualDisplay(
                "ScreenRecDisplay",
                720, 1280, metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                mediaRecorder?.surface, null, null
            )
            mediaRecorder?.start()
            isRecording = true
            updateNotification("🔴 در حال فیلم‌برداری از صفحه...")
        } catch (e: Exception) {
            updateNotification("خطا در ضبط صفحه: ${e.message}")
        }
    }

    private fun stopScreenRec() {
        try {
            mediaRecorder?.stop()
            mediaRecorder?.release()
            mediaRecorder = null
            virtualDisplay?.release()
            virtualDisplay = null
            isRecording = false
            updateNotification("✅ فیلم صفحه ذخیره شد. آماده دستور بعدی...")
        } catch (e: Exception) {
            updateNotification("خطا در توقف فیلم صفحه: ${e.message}")
        }
    }

    private fun captureScreenshot() {
        val projection = mediaProjection ?: return
        try {
            val metrics = DisplayMetrics()
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)

            val width = 720
            val height = 1280
            val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            val vd = projection.createVirtualDisplay(
                "ScreenshotDisplay",
                width, height, metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.surface, null, null
            )

            Handler(Looper.getMainLooper()).postDelayed({
                try {
                    val image = imageReader.acquireLatestImage()
                    if (image != null) {
                        val planes = image.planes
                        val buffer = planes[0].buffer
                        val pixelStride = planes[0].pixelStride
                        val rowStride = planes[0].rowStride
                        val rowPadding = rowStride - pixelStride * width
                        val bitmap = Bitmap.createBitmap(width + rowPadding / pixelStride, height, Bitmap.Config.ARGB_8888)
                        bitmap.copyPixelsFromBuffer(buffer)
                        image.close()

                        val outFile = getOutputFile("png")
                        FileOutputStream(outFile).use { fos ->
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                        }
                        updateNotification("📸 اسکرین‌شات گرفته و ذخیره شد!")
                    }
                } catch (e: Exception) {
                    updateNotification("خطا در ثبت اسکرین‌شات: ${e.message}")
                } finally {
                    vd.release()
                    imageReader.close()
                }
            }, 350)
        } catch (e: Exception) {
            updateNotification("خطا در اسکرین‌شات: ${e.message}")
        }
    }

    override fun onDestroy() {
        if (isRecording) stopScreenRec()
        mediaProjection?.stop()
        super.onDestroy()
    }
}
