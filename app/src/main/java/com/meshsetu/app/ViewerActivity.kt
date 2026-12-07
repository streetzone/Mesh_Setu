package com.meshsetu.app

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.*
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.meshsetu.app.databinding.ActivityViewerBinding
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class ViewerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityViewerBinding
    private var audioTrack: AudioTrack? = null
    private var muted = false
    private var latestBitmap: Bitmap? = null
    private var activeTrustedCamId: String? = null

    @Volatile private var isRecordingClip = false
    private var mediaCodec: MediaCodec? = null
    private var mediaMuxer: MediaMuxer? = null
    private var videoTrackIndex = -1
    private var muxerStarted = false
    private var recordedTempFile: File? = null
    private var frameIndex = 0L

    private fun nearbyManager() = (application as MeshSetuApp).nearbyManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityViewerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupAudioTrack()

        binding.btnBackViewer.setOnClickListener { finish() }
        binding.btnVerifyCamera.setOnClickListener { showOneTimeVerificationDialog() }

        binding.btnMute.setOnClickListener {
            muted = !muted
            binding.btnMute.alpha = if (muted) 0.4f else 1f
        }

        binding.btnSnapshot.setOnClickListener {
            val bmp = latestBitmap
            if (bmp != null) {
                saveSnapshotToGallery(bmp)
            } else {
                Toast.makeText(this, "No live frame available yet", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnRemoteFlash.setOnClickListener {
            nearbyManager().sendRemoteCommand("TOGGLE_FLASH", activeTrustedCamId)
            Toast.makeText(this, "Sent Remote Flashlight Command", Toast.LENGTH_SHORT).show()
        }

        binding.btnRemoteSwitchCam.setOnClickListener {
            nearbyManager().sendRemoteCommand("SWITCH_CAMERA", activeTrustedCamId)
            Toast.makeText(this, "Sent Camera Lens Flip Command", Toast.LENGTH_SHORT).show()
        }

        binding.btnViewerRecord.setOnClickListener {
            if (!isRecordingClip) startViewerClipRecording() else stopViewerClipRecording()
        }

        if (DeviceIdentity.getTrustedCameras(this).isEmpty()) {
            showOneTimeVerificationDialog()
        }

        nearbyManager().listener = object : NearbyManager.Listener {
            override fun onPeerCountChanged(count: Int) {
                runOnUiThread {
                    if (count == 0) binding.txtViewerStatus.text = "Scanning for Trusted Camera Host…"
                }
            }

            override fun onPeerDisconnectedAlert(peerName: String) {
                runOnUiThread {
                    ThemeEngine.playThemeSound(this@ViewerActivity, isAlert = true)
                    binding.txtViewerStatus.text = "Signal Lost ($peerName) • Auto-reconnecting…"
                }
            }

            override fun onCameraAuthResponse(cameraId: String, cameraName: String, approved: Boolean) {
                runOnUiThread {
                    if (approved) {
                        activeTrustedCamId = cameraId
                        ThemeEngine.playThemeSound(this@ViewerActivity, isAlert = false)
                        binding.txtViewerStatus.text = "Verified & Linked: $cameraName"
                        Toast.makeText(this@ViewerActivity, "Camera Linked Permanently!", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(this@ViewerActivity, "Verification Denied by Camera Host", Toast.LENGTH_LONG).show()
                    }
                }
            }

            override fun onFrameReceived(fromId: String, fromName: String, jpegBytes: ByteArray) {
                if (!DeviceIdentity.isCameraTrusted(this@ViewerActivity, fromId)) return
                activeTrustedCamId = fromId

                val bmp = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size) ?: return
                latestBitmap = bmp
                if (isRecordingClip) encodeFrameToClip(bmp)

                runOnUiThread {
                    binding.imgLiveFeed.setImageBitmap(bmp)
                    binding.txtViewerStatus.text = if (isRecordingClip)
                        "RECORDING CLIP • $fromName"
                    else "TRUSTED LIVE • $fromName"
                }
            }

            override fun onAudioChunkReceived(fromId: String, pcmBytes: ByteArray) {
                if (!DeviceIdentity.isCameraTrusted(this@ViewerActivity, fromId)) return
                if (!muted) audioTrack?.write(pcmBytes, 0, pcmBytes.size)
            }

            override fun onMotionAlertReceived(fromName: String) {
                runOnUiThread {
                    binding.txtMotionAlert.visibility = View.VISIBLE
                    Handler(Looper.getMainLooper()).postDelayed({
                        binding.txtMotionAlert.visibility = View.GONE
                    }, 4000)
                }
            }
        }
    }

    private fun showOneTimeVerificationDialog() {
        val input = EditText(this).apply {
            hint = "Enter 6-digit Pair Code from Camera Phone"
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        AlertDialog.Builder(this)
            .setTitle("One-Time Camera Verification")
            .setMessage("Enter the 6-digit code shown on the Camera Host phone. Once verified, this device links permanently.")
            .setView(input)
            .setPositiveButton("Verify & Link") { _, _ ->
                val code = input.text.toString().trim()
                if (code.length >= 4) {
                    nearbyManager().sendCameraAuthRequest(targetCamId = null, code = code)
                    binding.txtViewerStatus.text = "Verifying code $code with Camera Host…"
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun saveSnapshotToGallery(bmp: Bitmap) {
        try {
            val name = "MeshSetu_Snap_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/MeshSetu")
                }
            }
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                contentResolver.openOutputStream(uri)?.use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 95, out)
                }
                ThemeEngine.playThemeSound(this, isAlert = false)
                Toast.makeText(this, "HD Snapshot saved to Pictures/MeshSetu", Toast.LENGTH_SHORT).show()
            }
        } catch (_: Exception) {
            Toast.makeText(this, "Snapshot failed", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startViewerClipRecording() {
        try {
            val width = 720
            val height = 1280
            val tempFile = File(cacheDir, "clip_${System.currentTimeMillis()}.mp4")
            recordedTempFile = tempFile

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, 2_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, 12)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            mediaCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
            mediaMuxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            videoTrackIndex = -1
            muxerStarted = false
            frameIndex = 0L
            isRecordingClip = true
            binding.btnViewerRecord.text = "Stop Clip"
        } catch (_: Exception) {
            Toast.makeText(this, "Could not start clip recorder", Toast.LENGTH_SHORT).show()
        }
    }

    @Synchronized
    private fun encodeFrameToClip(src: Bitmap) {
        val codec = mediaCodec ?: return
        val muxer = mediaMuxer ?: return
        try {
            val scaled = Bitmap.createScaledBitmap(src, 720, 1280, true)
            val yuv = bitmapToNv12(scaled)
            val inIdx = codec.dequeueInputBuffer(5000)
            if (inIdx >= 0) {
                val buf = codec.getInputBuffer(inIdx)
                buf?.clear()
                buf?.put(yuv)
                val pts = frameIndex * 83_333L
                frameIndex++
                codec.queueInputBuffer(inIdx, 0, yuv.size, pts, 0)
            }

            val info = MediaCodec.BufferInfo()
            var outIdx = codec.dequeueOutputBuffer(info, 5000)
            while (outIdx >= 0) {
                val outBuf = codec.getOutputBuffer(outIdx) ?: break
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                if (info.size > 0) {
                    if (!muxerStarted) {
                        videoTrackIndex = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                    outBuf.position(info.offset)
                    outBuf.limit(info.offset + info.size)
                    muxer.writeSampleData(videoTrackIndex, outBuf, info)
                }
                codec.releaseOutputBuffer(outIdx, false)
                outIdx = codec.dequeueOutputBuffer(info, 0)
            }
        } catch (_: Exception) {}
    }

    @Synchronized
    private fun stopViewerClipRecording() {
        isRecordingClip = false
        binding.btnViewerRecord.text = "Rec Clip"
        try {
            mediaCodec?.stop()
            mediaCodec?.release()
            if (muxerStarted) mediaMuxer?.stop()
            mediaMuxer?.release()
        } catch (_: Exception) {}
        mediaCodec = null
        mediaMuxer = null

        recordedTempFile?.let { file ->
            if (file.exists() && file.length() > 1024) saveClipToGallery(file)
        }
    }

    private fun saveClipToGallery(file: File) {
        val name = "MeshSetu_Clip_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.mp4"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/MeshSetu")
            }
        }
        val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        if (uri != null) {
            contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
            Toast.makeText(this, "Saved clip to Movies/MeshSetu", Toast.LENGTH_LONG).show()
        }
    }

    private fun bitmapToNv12(bmp: Bitmap): ByteArray {
        val w = bmp.width
        val h = bmp.height
        val argb = IntArray(w * h)
        bmp.getPixels(argb, 0, w, 0, 0, w, h)
        val yuv = ByteArray(w * h * 3 / 2)
        var yIndex = 0
        var uvIndex = w * h
        for (j in 0 until h) {
            for (i in 0 until w) {
                val c = argb[j * w + i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yuv[yIndex++] = y.coerceIn(0, 255).toByte()
                if (j % 2 == 0 && i % 2 == 0) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    yuv[uvIndex++] = u.coerceIn(0, 255).toByte()
                    yuv[uvIndex++] = v.coerceIn(0, 255).toByte()
                }
            }
        }
        return yuv
    }

    private fun setupAudioTrack() {
        try {
            val sampleRate = 16000
            val minBuf = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            audioTrack = AudioTrack(
                AudioManager.STREAM_MUSIC, sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf, 4096), AudioTrack.MODE_STREAM
            )
            audioTrack?.play()
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isRecordingClip) stopViewerClipRecording()
        try { audioTrack?.stop(); audioTrack?.release() } catch (_: Exception) {}
    }
}
