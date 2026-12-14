package com.example.voicecontrolpro

import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.Build

class AudioVoiceService : BaseVoiceService() {

    private var mediaRecorder: MediaRecorder? = null
    private var currentFeature = 1

    override fun getFeatureId(): Int = currentFeature
    override fun getFeatureTitle(): String = if (currentFeature == 4) "ضبط مکالمه" else "ضبط صدا"

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        currentFeature = intent?.getIntExtra("FEATURE_ID", 1) ?: 1

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(100 + currentFeature, buildNotification("در حال آماده‌سازی..."), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(100 + currentFeature, buildNotification("در حال آماده‌سازی..."))
        }

        startVoskListening()
        return START_STICKY
    }

    override fun onCommandAction(action: VoiceCommandParser.Action) {
        when (action) {
            VoiceCommandParser.Action.START_AUDIO,
            VoiceCommandParser.Action.START_CALL_RECORD -> {
                if (!isRecording) startAudioRec()
            }
            VoiceCommandParser.Action.STOP_AUDIO -> {
                if (isRecording) stopAudioRec()
            }
            else -> {}
        }
    }

    private fun startAudioRec() {
        try {
            // توقف موقت شنود تا میکروفون برای ضبط صدا آزاد شود
            speechService?.setPause(true)
            val outFile = getOutputFile("m4a")
            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            isRecording = true
            // از سرگیری شنود برای تشخیص فرمان توقف
            speechService?.setPause(false)
            updateNotification("🔴 در حال ضبط صدا...")
        } catch (e: Exception) {
            speechService?.setPause(false)
            updateNotification("خطا در ضبط صدا: ${e.message}")
        }
    }

    private fun stopAudioRec() {
        try {
            mediaRecorder?.stop()
            mediaRecorder?.release()
            mediaRecorder = null
            isRecording = false
            updateNotification("✅ فایل صوتی ذخیره شد. آماده دستور بعدی...")
        } catch (e: Exception) {
            updateNotification("خطا در توقف ضبط: ${e.message}")
        }
    }

    override fun onDestroy() {
        if (isRecording) stopAudioRec()
        super.onDestroy()
    }
}
