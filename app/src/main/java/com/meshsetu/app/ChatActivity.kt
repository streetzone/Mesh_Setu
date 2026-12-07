package com.meshsetu.app

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.location.LocationManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.meshsetu.app.databinding.ActivityChatBinding
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale

class ChatActivity : AppCompatActivity() {

    private lateinit var binding: ActivityChatBinding
    private lateinit var adapter: MessageAdapter
    private val messages = mutableListOf<ChatMessage>()

    @Volatile private var isRecordingVoice = false
    private var voiceBuffer = ByteArrayOutputStream()
    private var recStartTimeMs = 0L
    private val timerHandler = Handler(Looper.getMainLooper())
    private var micPulseAnim: ObjectAnimator? = null

    private val timerRunnable = object : Runnable {
        override fun run() {
            if (!isRecordingVoice) return
            val elapsedSec = ((System.currentTimeMillis() - recStartTimeMs) / 1000).toInt()
            val formatted = String.format(Locale.US, "%02d:%02d", elapsedSec / 60, elapsedSec % 60)
            binding.txtVoiceRecTimer.text = "RECORDING VOICE NOTE $formatted — Release mic to send"
            timerHandler.postDelayed(this, 250L)
        }
    }

    private val pickFile = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@registerForActivityResult
        val name = FileUtils.displayName(this, uri)
        val file = FileUtils.copyToCache(this, uri)
        nearbyManager().sendFile(file, name, destId = null)
        addAndSaveMessage(ChatMessage(senderName = "Me", text = "File: $name", imageUri = uri, isMine = true))
    }

    private fun nearbyManager() = (application as MeshSetuApp).nearbyManager

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityChatBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applyTheme()
        messages.addAll(ChatStorage.load(this))

        adapter = MessageAdapter(messages)
        binding.recyclerMessages.layoutManager = LinearLayoutManager(this)
        binding.recyclerMessages.adapter = adapter
        if (messages.isNotEmpty()) binding.recyclerMessages.scrollToPosition(messages.size - 1)

        binding.btnBackChat.setOnClickListener { finish() }

        binding.btnSend.setOnClickListener {
            val text = binding.editMessage.text.toString().trim()
            if (text.isEmpty()) return@setOnClickListener
            nearbyManager().sendChat(text, destId = null)
            addAndSaveMessage(ChatMessage(senderName = "Me", text = text, isMine = true))
            binding.editMessage.setText("")
            ThemeEngine.playThemeSound(this, isAlert = false)
        }

        binding.btnAttach.setOnClickListener { pickFile.launch("*/*") }
        binding.btnShareGps.setOnClickListener { shareOfflineGpsPin() }

        binding.btnChatSos.setOnClickListener {
            nearbyManager().sendSosAlert("EMERGENCY SOS from ${DeviceIdentity.getName(this)}!")
            ThemeEngine.playThemeSound(this, isAlert = true)
            Toast.makeText(this, "Emergency SOS Broadcasted", Toast.LENGTH_SHORT).show()
        }

        binding.btnVoiceNote.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startVoiceCapture()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    stopAndSendVoiceCapture()
                    true
                }
                else -> false
            }
        }

        val count = nearbyManager().peerCount()
        binding.txtPeers.text = if (count == 0) "Searching for nearby nodes…" else "$count node(s) active"

        nearbyManager().listener = object : NearbyManager.Listener {
            override fun onPeerCountChanged(c: Int) {
                runOnUiThread { binding.txtPeers.text = if (c == 0) "Searching for nearby nodes…" else "$c node(s) active" }
            }
            override fun onChatReceived(fromName: String, fromId: String, text: String, hops: Int) {
                runOnUiThread {
                    addAndSaveMessage(ChatMessage(senderName = fromName, text = text, hops = hops))
                }
            }
            override fun onVoiceNoteReceived(fromName: String, fromId: String, audioBytes: ByteArray, hops: Int) {
                runOnUiThread {
                    addAndSaveMessage(ChatMessage(senderName = fromName, text = "Voice Note", voiceBytes = audioBytes, hops = hops))
                }
            }
            override fun onIncomingFile(fromName: String, fileName: String, file: File) {
                runOnUiThread {
                    val isImage = fileName.substringAfterLast('.', "").lowercase() in setOf("jpg", "jpeg", "png", "gif", "webp")
                    addAndSaveMessage(
                        ChatMessage(
                            senderName = fromName,
                            text = "Received File: $fileName",
                            imageUri = if (isImage) android.net.Uri.fromFile(file) else null
                        )
                    )
                }
            }
            override fun onSosReceived(fromName: String, message: String) {
                runOnUiThread {
                    AlertDialog.Builder(this@ChatActivity)
                        .setTitle("SOS ALERT from $fromName")
                        .setMessage(message)
                        .setPositiveButton("OK", null)
                        .show()
                }
            }
        }
    }

    private fun shareOfflineGpsPin() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Location permission required for GPS Pin", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            if (loc != null) {
                val lat = String.format(Locale.US, "%.5f", loc.latitude)
                val lon = String.format(Locale.US, "%.5f", loc.longitude)
                val msg = "OFFLINE GPS PIN: $lat, $lon (https://maps.google.com/?q=$lat,$lon)"
                nearbyManager().sendChat(msg, destId = null)
                addAndSaveMessage(ChatMessage(senderName = "Me", text = msg, isMine = true))
                ThemeEngine.playThemeSound(this, isAlert = false)
            } else {
                Toast.makeText(this, "Acquiring GPS satellite fix… try again in a moment", Toast.LENGTH_SHORT).show()
            }
        } catch (_: Exception) {
            Toast.makeText(this, "Unable to read GPS coordinates", Toast.LENGTH_SHORT).show()
        }
    }

    private fun addAndSaveMessage(msg: ChatMessage) {
        adapter.add(msg)
        binding.recyclerMessages.scrollToPosition(messages.size - 1)
        ChatStorage.save(this, messages)
    }

    private fun applyTheme() {
        val t = ThemeEngine.getCurrentTheme(this)
        window.statusBarColor = t.surfaceColor
        binding.rootChat.setBackgroundColor(t.bgColor)
        binding.headerChat.setBackgroundColor(t.surfaceColor)
        binding.inputBarChat.setBackgroundColor(t.surfaceColor)

        ThemeEngine.styleText(binding.txtChatTitle, t, bold = true)
        ThemeEngine.styleText(binding.txtPeers, t, isSecondary = true)
        binding.txtPeers.setTextColor(t.accentColor)

        binding.editMessage.background = ThemeEngine.createCardDrawable(this, t)
        binding.editMessage.setTextColor(t.textPrimary)
        binding.editMessage.setHintTextColor(t.textSecondary)
        binding.editMessage.typeface = t.typeface

        val accentTint = ColorStateList.valueOf(t.accentColor)
        val secTint = ColorStateList.valueOf(t.secondaryColor)
        ImageViewCompat.setImageTintList(binding.btnBackChat, accentTint)
        ImageViewCompat.setImageTintList(binding.btnShareGps, secTint)
        ImageViewCompat.setImageTintList(binding.btnChatSos, ColorStateList.valueOf(0xFFEF4444.toInt()))
        ImageViewCompat.setImageTintList(binding.btnAttach, accentTint)
        ImageViewCompat.setImageTintList(binding.btnVoiceNote, secTint)

        binding.btnSend.background = ThemeEngine.createCardDrawable(this, t, highlight = true)
        ImageViewCompat.setImageTintList(binding.btnSend, accentTint)
    }

    private fun startVoiceCapture() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Microphone permission required", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            if (minBuf <= 0) return
            val recorder = AudioRecord(MediaRecorder.AudioSource.MIC, sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf * 2)
            voiceBuffer = ByteArrayOutputStream()
            isRecordingVoice = true
            recStartTimeMs = System.currentTimeMillis()
            recorder.startRecording()

            try {
                val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                v?.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
            } catch (_: Exception) {}

            binding.bannerVoiceRecording.visibility = View.VISIBLE
            binding.txtVoiceRecTimer.text = "RECORDING VOICE NOTE 00:00 — Release mic to send"
            ImageViewCompat.setImageTintList(binding.btnVoiceNote, ColorStateList.valueOf(0xFFEF4444.toInt()))

            micPulseAnim?.cancel()
            micPulseAnim = ObjectAnimator.ofPropertyValuesHolder(
                binding.btnVoiceNote,
                PropertyValuesHolder.ofFloat("scaleX", 1.0f, 1.35f),
                PropertyValuesHolder.ofFloat("scaleY", 1.0f, 1.35f)
            ).apply {
                duration = 400
                repeatCount = ObjectAnimator.INFINITE
                repeatMode = ObjectAnimator.REVERSE
                start()
            }
            timerHandler.post(timerRunnable)

            Thread {
                val buf = ByteArray(1024)
                while (isRecordingVoice && voiceBuffer.size() < 96000) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read > 0) voiceBuffer.write(buf, 0, read)
                }
                try { recorder.stop(); recorder.release() } catch (_: Exception) {}
            }.start()
        } catch (_: Exception) {}
    }

    private fun stopAndSendVoiceCapture() {
        if (!isRecordingVoice) return
        isRecordingVoice = false
        timerHandler.removeCallbacks(timerRunnable)
        micPulseAnim?.cancel()
        binding.btnVoiceNote.scaleX = 1.0f
        binding.btnVoiceNote.scaleY = 1.0f
        binding.bannerVoiceRecording.visibility = View.GONE

        val t = ThemeEngine.getCurrentTheme(this)
        ImageViewCompat.setImageTintList(binding.btnVoiceNote, ColorStateList.valueOf(t.secondaryColor))

        val bytes = voiceBuffer.toByteArray()
        if (bytes.size > 2000) {
            nearbyManager().sendVoiceNote(bytes)
            addAndSaveMessage(ChatMessage(senderName = "Me", text = "Voice Note", voiceBytes = bytes, isMine = true))
            ThemeEngine.playThemeSound(this, isAlert = false)
        } else {
            Toast.makeText(this, "Hold mic button longer to record voice", Toast.LENGTH_SHORT).show()
        }
    }
}
