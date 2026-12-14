package com.example.voicecontrolpro

import android.annotation.SuppressLint
import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.WindowManager
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.*
import androidx.camera.view.PreviewView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class VoiceControlService : LifecycleService(), RecognitionListener {

    private var speechService: SpeechService? = null
    private var mediaRecorder: MediaRecorder? = null
    private var isRecording = false
    private var activeFeature = 1
    private var wakeLock: PowerManager.WakeLock? = null

    // متغیرهای دوربین (CameraX)
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null
    private var overlayView: PreviewView? = null
    private var windowManager: WindowManager? = null

    // متغیرهای ضبط صفحه (MediaProjection)
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "VoiceControlPro::CpuWakeLock")
        wakeLock?.acquire(12 * 60 * 60 * 1000L)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        activeFeature = intent?.getIntExtra("FEATURE_ID", 1) ?: 1

        val featureName = when (activeFeature) {
            1 -> "ضبط صدا"
            2 -> "فیلم‌برداری"
            3 -> "ضبط صفحه نمایش"
            4 -> "ضبط مکالمه"
            else -> "کنترل صوتی"
        }

        val notification = NotificationCompat.Builder(this, "VOICE_CHANNEL")
            .setContentTitle("دستیار صوتی فعال: $featureName")
            .setContentText("در حال گوش دادن به دستورات شما (فعال در صفحه قفل)")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        startForeground(101, notification)

        if (activeFeature == 3) {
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
            }
        }

        if (activeFeature == 2) {
            setupCameraOverlay()
        }

        initVoskModel()
        return START_STICKY
    }

    private fun initVoskModel() {
        StorageService.unpack(this, "model-fa", "model",
            { model: Model ->
                try {
                    val rec = Recognizer(model, 16000.0f)
                    speechService = SpeechService(rec, 16000.0f)
                    speechService?.startListening(this)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            },
            { it.printStackTrace() }
        )
    }

    override fun onPartialResult(hypothesis: String?) {
        hypothesis?.let { processVoskJson(it, "partial") }
    }

    override fun onResult(hypothesis: String?) {
        hypothesis?.let { processVoskJson(it, "text") }
    }

    override fun onFinalResult(hypothesis: String?) {}
    override fun onError(exception: Exception?) {}
    override fun onTimeout() {}

    private fun processVoskJson(jsonStr: String, key: String) {
        val text = JSONObject(jsonStr).optString(key, "")
        if (text.isNotEmpty()) {
            val action = VoiceCommandParser.parse(text, activeFeature)
            when (action) {
                VoiceCommandParser.Action.START_AUDIO,
                VoiceCommandParser.Action.START_CALL_RECORD -> {
                    if (!isRecording) startAudioRecording(activeFeature)
                }
                VoiceCommandParser.Action.STOP_AUDIO -> {
                    if (isRecording) stopAudioRecording()
                }
                VoiceCommandParser.Action.START_VIDEO -> {
                    if (!isRecording) startCameraRecording()
                }
                VoiceCommandParser.Action.STOP_VIDEO -> {
                    if (isRecording) stopCameraRecording()
                }
                VoiceCommandParser.Action.START_SCREEN -> {
                    if (!isRecording) startScreenRecording()
                }
                VoiceCommandParser.Action.STOP_SCREEN -> {
                    if (isRecording) stopScreenRecording()
                }
                VoiceCommandParser.Action.NONE -> {}
            }
        }
    }

    private fun getOutputFile(folderId: Int, ext: String): File {
        val dir = File(filesDir, "feature_$folderId")
        if (!dir.exists()) dir.mkdirs()
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        return File(dir, "FILE_$timeStamp.$ext")
    }

    // --- ۱ و ۴: ضبط صدا و مکالمه ---
    private fun startAudioRecording(folderId: Int) {
        try {
            val outFile = getOutputFile(folderId, "m4a")
            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }.apply {
                setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            isRecording = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun stopAudioRecording() {
        try {
            mediaRecorder?.stop()
            mediaRecorder?.release()
            mediaRecorder = null
            isRecording = false
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // --- ۲: فیلم‌برداری با دوربین عقب یا جلو در پس‌زمینه و صفحه قفل ---
    private fun setupCameraOverlay() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        overlayView = PreviewView(this)

        val params = WindowManager.LayoutParams(
            2, 2, // ابعاد بسیار کوچک متصل به سرویس تا اندروید دوربین را در پس‌زمینه قطع نکند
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
            val cameraSelector = if (useFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, cameraSelector, preview, videoCapture)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    @SuppressLint("MissingPermission")
    private fun startCameraRecording() {
        val vc = videoCapture ?: return
        val outFile = getOutputFile(2, "mp4")
        val outputOptions = FileOutputOptions.Builder(outFile).build()

        activeRecording = vc.output
            .prepareRecording(this, outputOptions)
            .withAudioEnabled()
            .start(ContextCompat.getMainExecutor(this)) { event ->
                if (event is VideoRecordEvent.Start) isRecording = true
                if (event is VideoRecordEvent.Finalize) isRecording = false
            }
    }

    private fun stopCameraRecording() {
        activeRecording?.stop()
        activeRecording = null
        isRecording = false
    }

    // --- ۳: ضبط صفحه نمایش ---
    private fun startScreenRecording() {
        val projection = mediaProjection ?: return
        try {
            val metrics = DisplayMetrics()
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)

            val outFile = getOutputFile(3, "mp4")
            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setVideoSize(720, 1280)
                setVideoFrameRate(24)
                setVideoEncodingBitRate(3_000_000)
                setOutputFile(outFile.absolutePath)
                prepare()
            }

            virtualDisplay = projection.createVirtualDisplay(
                "ScreenRecord",
                720, 1280, metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                mediaRecorder?.surface, null, null
            )
            mediaRecorder?.start()
            isRecording = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun stopScreenRecording() {
        try {
            mediaRecorder?.stop()
            mediaRecorder?.release()
            mediaRecorder = null
            virtualDisplay?.release()
            virtualDisplay = null
            isRecording = false
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "VOICE_CHANNEL",
                "سرویس کنترل صوتی هوشمند",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        speechService?.stop()
        speechService?.shutdown()
        stopAudioRecording()
        stopCameraRecording()
        stopScreenRecording()
        if (overlayView != null) {
            try { windowManager?.removeView(overlayView) } catch (_: Exception) {}
        }
        mediaProjection?.stop()
        if (wakeLock?.isHeld == true) wakeLock?.release()
    }

    override fun onBind(intent: Intent): IBinder? {
        super.onBind(intent)
        return null
    }
}
