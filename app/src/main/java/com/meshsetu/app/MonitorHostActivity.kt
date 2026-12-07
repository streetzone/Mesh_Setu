package com.meshsetu.app

import android.content.ContentValues
import android.content.Intent
import android.graphics.*
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Size
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.*
import androidx.core.content.ContextCompat
import com.meshsetu.app.databinding.ActivityMonitorHostBinding
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.random.Random

class MonitorHostActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMonitorHostBinding
    private val cameraExecutor = Executors.newSingleThreadExecutor()

    private var lastFrameSentAt = 0L
    private val frameIntervalMs = 85L

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: androidx.camera.core.Camera? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null

    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private var torchEnabled = false
    private var motionDetectionEnabled = true
    private var lastLumaSample: ByteArray? = null
    private var lastMotionAlertAt = 0L

    private var audioRecord: AudioRecord? = null
    @Volatile private var recordingAudio = false

    private val sessionPairCode = Random.nextInt(100000, 999999).toString()
    private val authorizedViewers = ConcurrentHashMap.newKeySet<String>()

    private fun nearbyManager() = (application as MeshSetuApp).nearbyManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMonitorHostBinding.inflate(layoutInflater)
        setContentView(binding.root)

        loadPersistedViewers()
        binding.txtPairingCode.text = "PAIR CODE: $sessionPairCode"

        ContextCompat.startForegroundService(this, Intent(this, MeshForegroundService::class.java))

        binding.btnExitHost.setOnClickListener { finish() }
        binding.btnHostRecord.setOnClickListener { toggleVideoRecording() }

        binding.btnHostMotion.setOnClickListener {
            motionDetectionEnabled = !motionDetectionEnabled
            binding.btnHostMotion.text = if (motionDetectionEnabled) "Motion: ON" else "Motion: OFF"
        }

        binding.btnHostTorch.setOnClickListener {
            torchEnabled = !torchEnabled
            camera?.cameraControl?.enableTorch(torchEnabled)
        }

        binding.btnBlackoutMode.setOnClickListener {
            binding.overlayBlackout.visibility = View.VISIBLE
        }
        val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                binding.overlayBlackout.visibility = View.GONE
                return true
            }
        })
        binding.overlayBlackout.setOnTouchListener { _, event ->
            detector.onTouchEvent(event)
            true
        }

        nearbyManager().listener = object : NearbyManager.Listener {
            override fun onPeerCountChanged(count: Int) {
                runOnUiThread {
                    binding.txtHostStatus.text = if (count == 0)
                        "Waiting for linked viewer • Code: $sessionPairCode"
                    else "Active nodes: $count • Authorized viewers: ${authorizedViewers.size}"
                }
            }

            override fun onCameraAuthRequest(viewerId: String, viewerName: String, code: String) {
                runOnUiThread {
                    if (code.trim() == sessionPairCode) {
                        authorizeViewerPermanently(viewerId, viewerName)
                        nearbyManager().sendCameraAuthResponse(viewerId, approved = true)
                        ThemeEngine.playThemeSound(this@MonitorHostActivity, isAlert = false)
                        Toast.makeText(this@MonitorHostActivity, "Paired permanently with $viewerName", Toast.LENGTH_LONG).show()
                    } else {
                        AlertDialog.Builder(this@MonitorHostActivity)
                            .setTitle("Camera Access Request")
                            .setMessage("$viewerName requested access with code '$code' (Expected: $sessionPairCode). Approve permanent link?")
                            .setPositiveButton("Approve") { _, _ ->
                                authorizeViewerPermanently(viewerId, viewerName)
                                nearbyManager().sendCameraAuthResponse(viewerId, approved = true)
                            }
                            .setNegativeButton("Deny") { _, _ ->
                                nearbyManager().sendCameraAuthResponse(viewerId, approved = false)
                            }
                            .show()
                    }
                }
            }

            override fun onRemoteCommandReceived(fromId: String, command: String) {
                if (!authorizedViewers.contains(fromId)) return
                runOnUiThread {
                    when (command) {
                        "TOGGLE_FLASH" -> {
                            torchEnabled = !torchEnabled
                            camera?.cameraControl?.enableTorch(torchEnabled)
                        }
                        "SWITCH_CAMERA" -> {
                            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                                CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                            bindCameraUseCases()
                        }
                    }
                }
            }
        }

        startCamera()
        startMicStreaming()
    }

    private fun loadPersistedViewers() {
        val prefs = getSharedPreferences("meshsetu_host_auth", MODE_PRIVATE)
        val saved = prefs.getStringSet("authorized_viewers", emptySet()) ?: emptySet()
        authorizedViewers.addAll(saved)
    }

    private fun authorizeViewerPermanently(viewerId: String, viewerName: String) {
        authorizedViewers.add(viewerId)
        val prefs = getSharedPreferences("meshsetu_host_auth", MODE_PRIVATE)
        prefs.edit().putStringSet("authorized_viewers", HashSet(authorizedViewers)).apply()
        binding.txtHostStatus.text = "Linked permanently with $viewerName (${authorizedViewers.size} trusted)"
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            cameraProvider = providerFuture.get()
            bindCameraUseCases()
        }, ContextCompat.getMainExecutor(this))
    }

    private fun bindCameraUseCases() {
        val provider = cameraProvider ?: return
        val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()

        val preview = Preview.Builder().build().also {
            it.setSurfaceProvider(binding.previewView.surfaceProvider)
        }

        val analysis = ImageAnalysis.Builder()
            .setTargetResolution(Size(1280, 720))
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        analysis.setAnalyzer(cameraExecutor) { image -> onFrame(image) }

        val recorder = Recorder.Builder()
            .setQualitySelector(QualitySelector.from(Quality.HD, FallbackStrategy.higherQualityOrLowerThan(Quality.SD)))
            .build()
        videoCapture = VideoCapture.withOutput(recorder)

        provider.unbindAll()
        camera = provider.bindToLifecycle(this, selector, preview, analysis, videoCapture)
        if (torchEnabled && lensFacing == CameraSelector.LENS_FACING_BACK) {
            camera?.cameraControl?.enableTorch(true)
        }
    }

    private fun toggleVideoRecording() {
        val vc = videoCapture ?: return
        val current = activeRecording
        if (current != null) {
            current.stop()
            activeRecording = null
            binding.btnHostRecord.text = "Record HD"
            binding.txtRecIndicator.text = "LIVE CAM HOST"
            Toast.makeText(this, "Saved HD video to Movies/MeshSetu", Toast.LENGTH_SHORT).show()
            return
        }

        val name = "MeshSetu_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.mp4"
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/MeshSetu")
            }
        }
        val outputOptions = MediaStoreOutputOptions.Builder(contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            .setContentValues(contentValues)
            .build()

        activeRecording = vc.output.prepareRecording(this, outputOptions)
            .withAudioEnabled()
            .start(ContextCompat.getMainExecutor(this)) { event ->
                if (event is VideoRecordEvent.Start) {
                    binding.btnHostRecord.text = "Stop Rec"
                    binding.txtRecIndicator.text = "RECORDING + LIVE"
                }
            }
    }

    private fun onFrame(image: ImageProxy) {
        val now = System.currentTimeMillis()
        if (now - lastFrameSentAt < frameIntervalMs) {
            image.close()
            return
        }
        lastFrameSentAt = now
        try {
            if (motionDetectionEnabled) detectMotion(image, now)
            if (authorizedViewers.isNotEmpty()) {
                val jpeg = yuv420ToHighQualityJpeg(image)
                for (viewerId in authorizedViewers) {
                    nearbyManager().sendFrame(jpeg, destId = viewerId)
                }
            }
        } catch (_: Exception) {
        } finally {
            image.close()
        }
    }

    private fun detectMotion(image: ImageProxy, now: Long) {
        val yBuffer = image.planes[0].buffer
        val step = 64
        val sampleSize = yBuffer.remaining() / step
        if (sampleSize <= 0) return

        val currentSample = ByteArray(sampleSize)
        for (i in 0 until sampleSize) {
            currentSample[i] = yBuffer.get(i * step)
        }
        yBuffer.rewind()

        val prev = lastLumaSample
        lastLumaSample = currentSample
        if (prev != null && prev.size == currentSample.size) {
            var diffSum = 0L
            for (i in currentSample.indices) {
                diffSum += abs((currentSample[i].toInt() and 0xFF) - (prev[i].toInt() and 0xFF))
            }
            val avgDiff = diffSum / currentSample.size
            if (avgDiff > 22 && now - lastMotionAlertAt > 6000L) {
                lastMotionAlertAt = now
                nearbyManager().sendMotionAlert()
            }
        }
    }

    private fun yuv420ToHighQualityJpeg(image: ImageProxy): ByteArray {
        val yBuffer = image.planes[0].buffer
        val uBuffer = image.planes[1].buffer
        val vBuffer = image.planes[2].buffer
        val ySize = yBuffer.remaining()
        val uSize = uBuffer.remaining()
        val vSize = vBuffer.remaining()
        val nv21 = ByteArray(ySize + uSize + vSize)
        yBuffer.get(nv21, 0, ySize)
        vBuffer.get(nv21, ySize, vSize)
        uBuffer.get(nv21, ySize + vSize, uSize)

        val yuvImage = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
        val rawOut = ByteArrayOutputStream()
        yuvImage.compressToJpeg(Rect(0, 0, image.width, image.height), 85, rawOut)
        val rawBytes = rawOut.toByteArray()

        val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return rawBytes
        val matrix = Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)

        val targetW = 720
        val targetH = (rotated.height * (targetW.toFloat() / rotated.width)).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(rotated, targetW, targetH, true)

        val finalOut = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 78, finalOut)
        return finalOut.toByteArray()
    }

    private fun startMicStreaming() {
        try {
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            if (minBuf <= 0) return

            audioRecord = AudioRecord(MediaRecorder.AudioSource.MIC, sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf * 2)
            recordingAudio = true
            audioRecord?.startRecording()

            Thread {
                val buffer = ByteArray(2048)
                while (recordingAudio) {
                    val read = audioRecord?.read(buffer, 0, buffer.size) ?: -1
                    if (read > 0 && authorizedViewers.isNotEmpty()) {
                        val chunk = buffer.copyOf(read)
                        for (viewerId in authorizedViewers) {
                            nearbyManager().sendAudioChunk(chunk, destId = viewerId)
                        }
                    }
                }
            }.start()
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        super.onDestroy()
        try { activeRecording?.stop() } catch (_: Exception) {}
        recordingAudio = false
        try { audioRecord?.stop(); audioRecord?.release() } catch (_: Exception) {}
        cameraExecutor.shutdown()
        stopService(Intent(this, MeshForegroundService::class.java))
    }
}
