package com.example.voicecontrolpro

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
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

abstract class BaseVoiceService : LifecycleService(), RecognitionListener {

    protected var speechService: SpeechService? = null
    protected var isRecording = false
    private var wakeLock: PowerManager.WakeLock? = null

    abstract fun getFeatureId(): Int
    abstract fun getFeatureTitle(): String
    abstract fun onCommandAction(action: VoiceCommandParser.Action)

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "VoiceControlPro::WakeLock")
        wakeLock?.acquire(12 * 60 * 60 * 1000L)
    }

    protected fun buildNotification(statusText: String): Notification {
        return NotificationCompat.Builder(this, "VOICE_CHANNEL")
            .setContentTitle("دستیار صوتی: ${getFeatureTitle()}")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    protected fun updateNotification(statusText: String) {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        mgr.notify(100 + getFeatureId(), buildNotification(statusText))
        sendStatusBroadcast(statusText)
    }

    protected fun sendStatusBroadcast(msg: String) {
        val intent = Intent("VOICE_STATUS_UPDATE")
        intent.setPackage(packageName)
        intent.putExtra("STATUS_MSG", msg)
        sendBroadcast(intent)
    }

    protected fun startVoskListening() {
        updateNotification("در حال بارگذاری مدل صوتی فارسی...")
        StorageService.unpack(this, "model-fa", "model",
            { model: Model ->
                try {
                    val rec = Recognizer(model, 16000.0f)
                    speechService = SpeechService(rec, 16000.0f)
                    speechService?.startListening(this)
                    updateNotification("آماده و در حال گوش دادن به دستورات شما...")
                } catch (e: Exception) {
                    updateNotification("خطا در شروع میکروفون: ${e.message}")
                }
            },
            { exception ->
                updateNotification("خطا در مدل صوتی: ${exception.message}")
            }
        )
    }

    override fun onPartialResult(hypothesis: String?) {
        hypothesis?.let { parseJson(it, "partial") }
    }

    override fun onResult(hypothesis: String?) {
        hypothesis?.let { parseJson(it, "text") }
    }

    override fun onFinalResult(hypothesis: String?) {}
    override fun onError(exception: Exception?) {
        updateNotification("خطای تشخیص گفتار: ${exception?.message}")
    }
    override fun onTimeout() {}

    private fun parseJson(jsonStr: String, key: String) {
        try {
            val text = JSONObject(jsonStr).optString(key, "")
            if (text.isNotEmpty()) {
                sendStatusBroadcast("شنیده شد: «$text»")
                val action = VoiceCommandParser.parse(text, getFeatureId())
                if (action != VoiceCommandParser.Action.NONE) {
                    onCommandAction(action)
                }
            }
        } catch (_: Exception) {}
    }

    protected fun getOutputFile(ext: String): File {
        val dir = File(filesDir, "feature_${getFeatureId()}")
        if (!dir.exists()) dir.mkdirs()
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        return File(dir, "REC_$timeStamp.$ext")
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
        try {
            speechService?.stop()
            speechService?.shutdown()
        } catch (_: Exception) {}
        if (wakeLock?.isHeld == true) wakeLock?.release()
        sendStatusBroadcast("سرویس متوقف شد")
    }
}
