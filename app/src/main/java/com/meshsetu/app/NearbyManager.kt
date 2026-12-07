package com.meshsetu.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Base64
import android.util.Log
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.*
import java.io.File
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

class NearbyManager(private val context: Context) {

    companion object {
        private const val TAG = "NearbyManager"
        private const val SERVICE_ID = "com.meshsetu.app.MESH_V3"
        // P2P_STAR keeps links rock-solid without Wi-Fi Direct channel drops
        private val STRATEGY = Strategy.P2P_STAR
        private const val SEEN_CACHE_LIMIT = 700
    }

    data class PeerNode(val deviceId: String, val name: String, val role: String)

    interface Listener {
        fun onPeerCountChanged(count: Int) {}
        fun onPeerListUpdated(peers: List<PeerNode>) {}
        fun onPeerDisconnectedAlert(peerName: String) {}
        fun onChatReceived(fromName: String, fromId: String, text: String, hops: Int) {}
        fun onVoiceNoteReceived(fromName: String, fromId: String, audioBytes: ByteArray, hops: Int) {}
        fun onIncomingFile(fromName: String, fileName: String, file: File) {}
        fun onFrameReceived(fromId: String, fromName: String, jpegBytes: ByteArray) {}
        fun onAudioChunkReceived(fromId: String, pcmBytes: ByteArray) {}
        fun onSosReceived(fromName: String, message: String) {}
        fun onMotionAlertReceived(fromName: String) {}
        fun onRemoteCommandReceived(fromId: String, command: String) {}
        fun onCameraAuthRequest(viewerId: String, viewerName: String, code: String) {}
        fun onCameraAuthResponse(cameraId: String, cameraName: String, approved: Boolean) {}
        fun onStatus(message: String) {}
    }

    var listener: Listener? = null

    private val connectionsClient = Nearby.getConnectionsClient(context)
    private val myId = DeviceIdentity.getId(context)

    private val endpointToPeer = ConcurrentHashMap<String, PeerNode>()
    private val connectedEndpoints = Collections.synchronizedSet(mutableSetOf<String>())
    private val connectingEndpoints = Collections.synchronizedSet(mutableSetOf<String>())
    private val mainHandler = Handler(Looper.getMainLooper())
    private var isRunning = false

    private val seenMessageIds = object : LinkedHashSet<String>() {
        override fun add(element: String): Boolean {
            if (size >= SEEN_CACHE_LIMIT) remove(iterator().next())
            return super.add(element)
        }
    }

    private val pendingFileMeta = ConcurrentHashMap<Long, MeshEnvelope>()
    private val pendingFilePayloads = ConcurrentHashMap<Long, Payload>()
    private val receivedFilesDir = File(context.filesDir, "received").apply { mkdirs() }

    private fun myName() = DeviceIdentity.getName(context)
    private fun myRole() = DeviceIdentity.getRole(context)
    private fun endpointAdvertisedName(): String = "${myName()}|${myId.take(8)}"

    /** 3-second heartbeat so both phones stay 100% synced in UI and connection state */
    private val heartbeatRunnable = object : Runnable {
        override fun run() {
            if (!isRunning) return
            if (connectedEndpoints.isNotEmpty()) {
                broadcastHelloUpdate()
            }
            mainHandler.postDelayed(this, 3000L)
        }
    }

    fun start() {
        if (isRunning && connectedEndpoints.isNotEmpty()) {
            broadcastHelloUpdate()
            listener?.onPeerCountChanged(connectedEndpoints.size)
            listener?.onPeerListUpdated(getActivePeers())
            return
        }
        isRunning = true
        mainHandler.removeCallbacks(heartbeatRunnable)
        connectionsClient.stopAdvertising()
        connectionsClient.stopDiscovery()
        connectingEndpoints.clear()

        mainHandler.postDelayed({
            if (isRunning) {
                startAdvertising()
                startDiscovery()
                mainHandler.postDelayed(heartbeatRunnable, 2000L)
            }
        }, 250L)
    }

    fun forceRescan() {
        listener?.onStatus("Resetting mesh radio & rescanning…")
        isRunning = false
        connectionsClient.stopAllEndpoints()
        connectedEndpoints.clear()
        connectingEndpoints.clear()
        endpointToPeer.clear()
        listener?.onPeerCountChanged(0)
        listener?.onPeerListUpdated(emptyList())
        mainHandler.postDelayed({ start() }, 400L)
    }

    fun stop() {
        isRunning = false
        mainHandler.removeCallbacks(heartbeatRunnable)
        connectionsClient.stopAdvertising()
        connectionsClient.stopDiscovery()
        connectionsClient.stopAllEndpoints()
        connectedEndpoints.clear()
        connectingEndpoints.clear()
        endpointToPeer.clear()
    }

    fun getActivePeers(): List<PeerNode> = endpointToPeer.values.toList()

    private fun startAdvertising() {
        val options = AdvertisingOptions.Builder()
            .setStrategy(STRATEGY)
            .setLowPower(false)
            .build()
        connectionsClient.startAdvertising(endpointAdvertisedName(), SERVICE_ID, connectionLifecycleCallback, options)
            .addOnSuccessListener {
                if (connectedEndpoints.isEmpty()) {
                    listener?.onStatus("Radar Active • Scanning nearby nodes…")
                }
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "advertise failed", e)
            }
    }

    private fun startDiscovery() {
        val options = DiscoveryOptions.Builder()
            .setStrategy(STRATEGY)
            .setLowPower(false)
            .build()
        connectionsClient.startDiscovery(SERVICE_ID, endpointDiscoveryCallback, options)
            .addOnFailureListener { e ->
                Log.w(TAG, "discovery failed", e)
                listener?.onStatus("Enable Location (GPS) & Wi-Fi to scan")
            }
    }

    private val endpointDiscoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            if (connectedEndpoints.contains(endpointId) || connectingEndpoints.contains(endpointId)) return

            val remoteTag = info.endpointName.substringAfterLast("|", "")
            val myTag = myId.take(8)
            val displayRemote = info.endpointName.substringBeforeLast("|")

            val shouldInitiateImmediately = myTag >= remoteTag
            val delayMs = if (shouldInitiateImmediately) 0L else 1400L

            listener?.onStatus("Found $displayRemote • Handshaking…")
            connectingEndpoints.add(endpointId)

            mainHandler.postDelayed({
                if (!connectedEndpoints.contains(endpointId) && isRunning) {
                    connectionsClient.requestConnection(endpointAdvertisedName(), endpointId, connectionLifecycleCallback)
                        .addOnFailureListener {
                            connectingEndpoints.remove(endpointId)
                        }
                }
            }, delayMs)
        }

        override fun onEndpointLost(endpointId: String) {
            connectingEndpoints.remove(endpointId)
        }
    }

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            connectingEndpoints.add(endpointId)
            val remoteName = info.endpointName.substringBeforeLast("|")
            endpointToPeer.putIfAbsent(endpointId, PeerNode(endpointId, remoteName, "Syncing…"))
            connectionsClient.acceptConnection(endpointId, payloadCallback)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            connectingEndpoints.remove(endpointId)
            if (result.status.statusCode == ConnectionsStatusCodes.STATUS_OK) {
                connectedEndpoints.add(endpointId)
                // Stop active discovery once linked so Wi-Fi hardware stays locked on the link
                connectionsClient.stopDiscovery()
                ThemeEngine.playThemeSound(context, isAlert = false)
                listener?.onPeerCountChanged(connectedEndpoints.size)
                listener?.onPeerListUpdated(getActivePeers())
                listener?.onStatus("Stable Link • ${connectedEndpoints.size} node(s) connected")
                sendHello(endpointId)
                mainHandler.postDelayed({
                    if (connectedEndpoints.contains(endpointId)) sendHello(endpointId)
                }, 600L)
            } else {
                endpointToPeer.remove(endpointId)
                mainHandler.postDelayed({
                    if (isRunning && connectedEndpoints.isEmpty()) startDiscovery()
                }, 1200L)
            }
        }

        override fun onDisconnected(endpointId: String) {
            connectingEndpoints.remove(endpointId)
            dropEndpoint(endpointId)
            if (isRunning) {
                mainHandler.postDelayed({
                    if (isRunning) {
                        startAdvertising()
                        startDiscovery()
                    }
                }, 1200L)
            }
        }
    }

    private fun dropEndpoint(endpointId: String) {
        connectedEndpoints.remove(endpointId)
        val lost = endpointToPeer.remove(endpointId)
        listener?.onPeerCountChanged(connectedEndpoints.size)
        listener?.onPeerListUpdated(getActivePeers())
        if (lost != null) {
            listener?.onStatus("Disconnected from ${lost.name} • Reconnecting…")
            listener?.onPeerDisconnectedAlert(lost.name)
        }
    }

    private fun sendHello(toEndpointId: String) {
        val env = MeshEnvelope(
            type = MeshEnvelope.Type.HELLO,
            originId = myId,
            originName = myName(),
            originRole = myRole(),
            ttl = 1,
            initialTtl = 1
        )
        connectionsClient.sendPayload(toEndpointId, Payload.fromBytes(env.toJson().toByteArray()))
    }

    fun broadcastHelloUpdate() {
        synchronized(connectedEndpoints) {
            for (ep in connectedEndpoints) sendHello(ep)
        }
    }

    fun sendChat(text: String, destId: String? = null) {
        flood(MeshEnvelope(type = MeshEnvelope.Type.CHAT, originId = myId, originName = myName(), originRole = myRole(), destId = destId, text = text))
    }

    fun sendVoiceNote(pcmBytes: ByteArray, destId: String? = null) {
        val env = MeshEnvelope(type = MeshEnvelope.Type.VOICE_NOTE, originId = myId, originName = myName(), destId = destId)
        floodWithInlineBytes(env, pcmBytes)
    }

    fun sendSosAlert(message: String) {
        flood(MeshEnvelope(type = MeshEnvelope.Type.SOS_ALERT, originId = myId, originName = myName(), destId = null, text = message))
    }

    fun sendMotionAlert() {
        flood(MeshEnvelope(type = MeshEnvelope.Type.MOTION_ALERT, originId = myId, originName = myName(), destId = null, ttl = 3, initialTtl = 3))
    }

    fun sendRemoteCommand(cmd: String, targetCamId: String?) {
        flood(MeshEnvelope(type = MeshEnvelope.Type.REMOTE_CMD, originId = myId, originName = myName(), destId = targetCamId, ttl = 3, initialTtl = 3, text = cmd))
    }

    fun sendCameraAuthRequest(targetCamId: String?, code: String) {
        flood(MeshEnvelope(type = MeshEnvelope.Type.CAM_AUTH_REQ, originId = myId, originName = myName(), destId = targetCamId, ttl = 3, initialTtl = 3, text = code))
    }

    fun sendCameraAuthResponse(viewerId: String, approved: Boolean) {
        flood(MeshEnvelope(type = MeshEnvelope.Type.CAM_AUTH_RESP, originId = myId, originName = myName(), destId = viewerId, ttl = 3, initialTtl = 3, text = if (approved) "APPROVED" else "DENIED"))
    }

    fun sendFrame(jpegBytes: ByteArray, destId: String? = null) {
        val env = MeshEnvelope(type = MeshEnvelope.Type.FRAME, originId = myId, originName = myName(), destId = destId, ttl = 3, initialTtl = 3)
        floodWithInlineBytes(env, jpegBytes)
    }

    fun sendAudioChunk(pcmBytes: ByteArray, destId: String? = null) {
        val env = MeshEnvelope(type = MeshEnvelope.Type.AUDIO, originId = myId, originName = myName(), destId = destId, ttl = 3, initialTtl = 3)
        floodWithInlineBytes(env, pcmBytes)
    }

    fun sendFile(file: File, fileName: String, destId: String? = null) {
        val filePayload = Payload.fromFile(file)
        val env = MeshEnvelope(
            type = MeshEnvelope.Type.FILE_META, originId = myId, originName = myName(), destId = destId,
            fileName = fileName, fileSize = file.length(), nearbyPayloadId = filePayload.id
        )
        pendingFileMeta[filePayload.id] = env
        synchronized(connectedEndpoints) {
            for (ep in connectedEndpoints) {
                connectionsClient.sendPayload(ep, Payload.fromBytes(env.toJson().toByteArray()))
                connectionsClient.sendPayload(ep, filePayload)
            }
        }
    }

    private fun flood(envelope: MeshEnvelope, exceptEndpoint: String? = null) {
        seenMessageIds.add(envelope.id)
        val bytes = envelope.toJson().toByteArray()
        synchronized(connectedEndpoints) {
            for (ep in connectedEndpoints) {
                if (ep == exceptEndpoint) continue
                connectionsClient.sendPayload(ep, Payload.fromBytes(bytes))
            }
        }
    }

    private fun floodWithInlineBytes(envelope: MeshEnvelope, raw: ByteArray, exceptEndpoint: String? = null) {
        seenMessageIds.add(envelope.id)
        val encoded = Base64.encodeToString(raw, Base64.NO_WRAP)
        val withBody = envelope.copy(text = encoded)
        val bytes = withBody.toJson().toByteArray()
        synchronized(connectedEndpoints) {
            for (ep in connectedEndpoints) {
                if (ep == exceptEndpoint) continue
                connectionsClient.sendPayload(ep, Payload.fromBytes(bytes))
            }
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            try {
                when (payload.type) {
                    Payload.Type.BYTES -> {
                        val bytes = payload.asBytes() ?: return
                        handleEnvelope(endpointId, MeshEnvelope.fromJson(String(bytes)))
                    }
                    Payload.Type.FILE -> {
                        pendingFilePayloads[payload.id] = payload
                    }
                    else -> {}
                }
            } catch (e: Exception) {
                Log.w(TAG, "Payload parse error", e)
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            if (update.status != PayloadTransferUpdate.Status.SUCCESS) return
            val meta = pendingFileMeta[update.payloadId] ?: return
            onFileTransferComplete(endpointId, update.payloadId, meta)
        }
    }

    private fun handleEnvelope(fromEndpoint: String, envelope: MeshEnvelope) {
        if (envelope.type == MeshEnvelope.Type.HELLO) {
            connectedEndpoints.add(fromEndpoint)
            endpointToPeer[fromEndpoint] = PeerNode(
                deviceId = envelope.originId,
                name = envelope.originName ?: "Node",
                role = envelope.originRole ?: "Member"
            )
            listener?.onPeerCountChanged(connectedEndpoints.size)
            listener?.onPeerListUpdated(getActivePeers())
            return
        }

        if (envelope.id in seenMessageIds) return
        seenMessageIds.add(envelope.id)

        val isForMe = envelope.destId == null || envelope.destId == myId
        val shouldRelay = (envelope.destId == null || envelope.destId != myId) && envelope.ttl > 0
        val forwarded = envelope.copy(ttl = envelope.ttl - 1)

        if (envelope.type == MeshEnvelope.Type.FILE_META) {
            val key = envelope.nearbyPayloadId ?: -1L
            pendingFileMeta[key] = if (isForMe && !shouldRelay) envelope else forwarded
            return
        }

        if (isForMe) deliverLocally(envelope)

        if (shouldRelay) {
            val bytes = forwarded.toJson().toByteArray()
            synchronized(connectedEndpoints) {
                for (ep in connectedEndpoints) {
                    if (ep == fromEndpoint) continue
                    connectionsClient.sendPayload(ep, Payload.fromBytes(bytes))
                }
            }
        }
    }

    private fun deliverLocally(envelope: MeshEnvelope) {
        when (envelope.type) {
            MeshEnvelope.Type.CHAT -> {
                ThemeEngine.playThemeSound(context, isAlert = false)
                listener?.onChatReceived(envelope.originName ?: "Unknown", envelope.originId, envelope.text ?: "", envelope.hopCount())
            }
            MeshEnvelope.Type.VOICE_NOTE -> {
                ThemeEngine.playThemeSound(context, isAlert = false)
                val bytes = Base64.decode(envelope.text, Base64.NO_WRAP)
                listener?.onVoiceNoteReceived(envelope.originName ?: "Unknown", envelope.originId, bytes, envelope.hopCount())
            }
            MeshEnvelope.Type.FRAME -> {
                val bytes = Base64.decode(envelope.text, Base64.NO_WRAP)
                listener?.onFrameReceived(envelope.originId, envelope.originName ?: "Camera", bytes)
            }
            MeshEnvelope.Type.AUDIO -> {
                val bytes = Base64.decode(envelope.text, Base64.NO_WRAP)
                listener?.onAudioChunkReceived(envelope.originId, bytes)
            }
            MeshEnvelope.Type.SOS_ALERT -> {
                triggerSirenAndVibrate()
                listener?.onSosReceived(envelope.originName ?: "Nearby Node", envelope.text ?: "EMERGENCY SOS!")
            }
            MeshEnvelope.Type.MOTION_ALERT -> {
                ThemeEngine.playThemeSound(context, isAlert = true)
                listener?.onMotionAlertReceived(envelope.originName ?: "Camera Host")
            }
            MeshEnvelope.Type.REMOTE_CMD -> {
                listener?.onRemoteCommandReceived(envelope.originId, envelope.text ?: "")
            }
            MeshEnvelope.Type.CAM_AUTH_REQ -> {
                listener?.onCameraAuthRequest(envelope.originId, envelope.originName ?: "Viewer", envelope.text ?: "")
            }
            MeshEnvelope.Type.CAM_AUTH_RESP -> {
                val approved = envelope.text == "APPROVED"
                if (approved) {
                    DeviceIdentity.addTrustedCamera(context, envelope.originId, envelope.originName ?: "Camera")
                }
                listener?.onCameraAuthResponse(envelope.originId, envelope.originName ?: "Camera", approved)
            }
            else -> {}
        }
    }

    private fun triggerSirenAndVibrate() {
        try {
            ThemeEngine.playThemeSound(context, isAlert = true)
            val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            v?.vibrate(VibrationEffect.createOneShot(1200, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {}
    }

    private fun onFileTransferComplete(fromEndpoint: String, payloadId: Long, meta: MeshEnvelope) {
        val payload = pendingFilePayloads.remove(payloadId) ?: return
        pendingFileMeta.remove(payloadId)
        val receivedFile = payload.asFile()?.asJavaFile() ?: return

        val isForMe = meta.destId == null || meta.destId == myId
        if (isForMe) {
            val finalFile = File(receivedFilesDir, "${System.currentTimeMillis()}_${meta.fileName ?: "file"}")
            receivedFile.copyTo(finalFile, overwrite = true)
            ThemeEngine.playThemeSound(context, isAlert = false)
            listener?.onIncomingFile(meta.originName ?: "Unknown", meta.fileName ?: finalFile.name, finalFile)
        }

        if ((meta.destId == null || meta.destId != myId) && meta.ttl > 0) {
            val forwardPayload = Payload.fromFile(receivedFile)
            val forwardMeta = meta.copy(ttl = meta.ttl - 1, nearbyPayloadId = forwardPayload.id)
            pendingFileMeta[forwardPayload.id] = forwardMeta
            synchronized(connectedEndpoints) {
                for (ep in connectedEndpoints) {
                    if (ep == fromEndpoint) continue
                    connectionsClient.sendPayload(ep, Payload.fromBytes(forwardMeta.toJson().toByteArray()))
                    connectionsClient.sendPayload(ep, forwardPayload)
                }
            }
        }
    }

    fun peerCount(): Int = connectedEndpoints.size
}
