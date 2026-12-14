package com.example.voicecontrolpro

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.appcompat.app.AppCompatActivity
import com.example.voicecontrolpro.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // درخواست معافیت از بهینه‌سازی باتری تا در صفحه خاموش متوقف نشود
        val intentBattery = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:$packageName")
        }
        try { startActivity(intentBattery) } catch (_: Exception) {}

        binding.cardAudio.setOnClickListener { openFeature(1) }
        binding.cardVideo.setOnClickListener { openFeature(2) }
        binding.cardScreen.setOnClickListener { openFeature(3) }
        binding.cardCall.setOnClickListener { openFeature(4) }

        binding.tvEmail.setOnClickListener {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:sj807002@gmail.com"))
            startActivity(Intent.createChooser(intent, "ارسال ایمیل به پشتیبانی"))
        }

        binding.tvPhone.setOnClickListener {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:09107500643"))
            startActivity(intent)
        }
    }

    private fun openFeature(featureId: Int) {
        val intent = Intent(this, FeatureDetailActivity::class.java)
        intent.putExtra("FEATURE_ID", featureId)
        startActivity(intent)
    }
}
