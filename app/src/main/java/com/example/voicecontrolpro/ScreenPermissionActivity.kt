package com.example.voicecontrolpro

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class ScreenPermissionActivity : AppCompatActivity() {

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val serviceIntent = Intent(this, ScreenVoiceService::class.java).apply {
                putExtra("PROJECTION_CODE", result.resultCode)
                putExtra("PROJECTION_DATA", result.data)
            }
            ContextCompat.startForegroundService(this, serviceIntent)
        } else {
            getSharedPreferences("VoiceAppPrefs", Context.MODE_PRIVATE)
                .edit().putInt("ACTIVE_FEATURE", 0).apply()
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(mgr.createScreenCaptureIntent())
    }
}
