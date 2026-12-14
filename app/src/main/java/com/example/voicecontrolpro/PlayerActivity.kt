package com.example.voicecontrolpro

import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.MediaController
import androidx.appcompat.app.AppCompatActivity
import com.example.voicecontrolpro.databinding.ActivityPlayerBinding
import java.io.File

class PlayerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPlayerBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val filePath = intent.getStringExtra("FILE_PATH") ?: return
        val file = File(filePath)
        binding.tvFileName.text = file.name

        if (file.extension.lowercase() == "png") {
            binding.videoView.visibility = View.GONE
            binding.imageView.visibility = View.VISIBLE
            binding.imageView.setImageURI(Uri.fromFile(file))
        } else {
            val mediaController = MediaController(this)
            mediaController.setAnchorView(binding.videoView)
            binding.videoView.setMediaController(mediaController)
            binding.videoView.setVideoURI(Uri.fromFile(file))
            binding.videoView.start()
        }

        binding.btnDelete.setOnClickListener {
            binding.videoView.stopPlayback()
            if (file.exists()) file.delete()
            finish()
        }
    }
}
