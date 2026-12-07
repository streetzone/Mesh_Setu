package com.meshsetu.app

import android.animation.AnimatorSet
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.ImageViewCompat
import com.meshsetu.app.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var radarAnim: AnimatorSet? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.all { it }) {
            startMesh()
        } else {
            binding.txtStatus.text = "Grant Bluetooth, Location & Camera permissions to activate MeshSetu."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.cardChat.setOnClickListener { startActivity(Intent(this, ChatActivity::class.java)) }
        binding.cardBecomeCamera.setOnClickListener { startActivity(Intent(this, MonitorHostActivity::class.java)) }
        binding.cardViewCamera.setOnClickListener { startActivity(Intent(this, ViewerActivity::class.java)) }
        binding.btnProfile.setOnClickListener { showProfileDialog() }
        binding.cardRadar.setOnClickListener { (application as MeshSetuApp).nearbyManager.forceRescan() }

        binding.cardSos.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Broadcast Emergency SOS?")
                .setMessage("Triggers high-priority siren and alert across all connected MeshSetu nodes.")
                .setPositiveButton("SEND SOS") { _, _ ->
                    (application as MeshSetuApp).nearbyManager.sendSosAlert("EMERGENCY SOS from ${DeviceIdentity.getName(this)} (${DeviceIdentity.getRole(this)})")
                    ThemeEngine.playThemeSound(this, isAlert = true)
                    Toast.makeText(this, "Emergency SOS Broadcasted", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> true
                R.id.nav_chat -> { startActivity(Intent(this, ChatActivity::class.java)); false }
                R.id.nav_camera -> { startActivity(Intent(this, MonitorHostActivity::class.java)); false }
                R.id.nav_viewer -> { startActivity(Intent(this, ViewerActivity::class.java)); false }
                R.id.nav_settings -> { startActivity(Intent(this, SettingsActivity::class.java)); false }
                else -> false
            }
        }

        val perms = Permissions.nearbyAndMedia()
        if (Permissions.allGranted(this, perms)) {
            startMesh()
        } else {
            permissionLauncher.launch(perms)
        }
    }

    override fun onResume() {
        super.onResume()
        binding.bottomNav.selectedItemId = R.id.nav_home
        applyCurrentTheme()
        refreshIdentityHeader()
        attachListener()
    }

    private fun applyCurrentTheme() {
        val t = ThemeEngine.getCurrentTheme(this)
        window.statusBarColor = t.bgColor
        window.navigationBarColor = t.surfaceColor
        binding.rootMain.setBackgroundColor(t.bgColor)

        binding.cardRadar.background = ThemeEngine.createCardDrawable(this, t, highlight = true)
        binding.cardConnectedList.background = ThemeEngine.createCardDrawable(this, t)
        binding.cardChat.background = ThemeEngine.createCardDrawable(this, t)
        binding.cardBecomeCamera.background = ThemeEngine.createCardDrawable(this, t)
        binding.cardViewCamera.background = ThemeEngine.createCardDrawable(this, t)
        binding.btnProfile.background = ThemeEngine.createCardDrawable(this, t, highlight = true)
        binding.cardSos.background = ThemeEngine.createCardDrawable(this, t, highlight = true)

        binding.radarOuter.background = ThemeEngine.createRadarDrawable(this, t, outer = true)
        binding.radarInner.background = ThemeEngine.createRadarDrawable(this, t, outer = false)
        radarAnim?.cancel()
        radarAnim = ThemeEngine.applyRadarAnimation(binding.radarOuter, binding.radarInner, t)

        ThemeEngine.styleText(binding.txtAppTitle, t, bold = true)
        ThemeEngine.styleText(binding.txtDeviceIdentity, t, isSecondary = true)
        binding.txtDeviceIdentity.setTextColor(t.accentColor)
        ThemeEngine.styleText(binding.txtProfileLabel, t, bold = true)
        ThemeEngine.styleText(binding.txtPeerCountBig, t, bold = true)
        binding.txtPeerCountBig.setTextColor(t.accentColor)
        ThemeEngine.styleText(binding.txtActiveNodesSub, t, isSecondary = true)
        ThemeEngine.styleText(binding.txtStatus, t, isSecondary = true)
        ThemeEngine.styleText(binding.txtConnectedHeader, t, bold = true)
        binding.txtConnectedHeader.setTextColor(t.secondaryColor)
        ThemeEngine.styleText(binding.txtConnectedPeersList, t, isSecondary = true)

        ThemeEngine.styleText(binding.titleCardChat, t, bold = true)
        ThemeEngine.styleText(binding.subCardChat, t, isSecondary = true)
        ThemeEngine.styleText(binding.titleCardCam, t, bold = true)
        ThemeEngine.styleText(binding.subCardCam, t, isSecondary = true)
        ThemeEngine.styleText(binding.titleCardViewer, t, bold = true)
        ThemeEngine.styleText(binding.subCardViewer, t, isSecondary = true)
        ThemeEngine.styleText(binding.titleCardSos, t, bold = true)
        ThemeEngine.styleText(binding.subCardSos, t, isSecondary = true)

        val accentTint = ColorStateList.valueOf(t.accentColor)
        val secTint = ColorStateList.valueOf(t.secondaryColor)
        ImageViewCompat.setImageTintList(binding.iconProfile, accentTint)
        ImageViewCompat.setImageTintList(binding.iconCardChat, accentTint)
        ImageViewCompat.setImageTintList(binding.iconCardCam, secTint)
        ImageViewCompat.setImageTintList(binding.iconCardViewer, accentTint)
        ImageViewCompat.setImageTintList(binding.iconCardLock, secTint)
        ImageViewCompat.setImageTintList(binding.iconCardSos, ColorStateList.valueOf(0xFFEF4444.toInt()))

        binding.bottomNav.setBackgroundColor(t.surfaceColor)
        binding.bottomNav.itemIconTintList = accentTint
        binding.bottomNav.itemTextColor = ColorStateList.valueOf(t.textPrimary)
    }

    private fun refreshIdentityHeader() {
        val name = DeviceIdentity.getName(this)
        val role = DeviceIdentity.getRole(this)
        binding.txtDeviceIdentity.text = "$name ($role) • Offline Mesh"
        binding.txtProfileLabel.text = name.take(12)
    }

    private fun showProfileDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 12)
        }
        val inputName = EditText(this).apply {
            hint = "Your Display Name (e.g. Main Counter)"
            setText(DeviceIdentity.getName(this@MainActivity))
        }
        val inputRole = EditText(this).apply {
            hint = "Node Role (e.g. Admin, Gate Cam, Guard)"
            setText(DeviceIdentity.getRole(this@MainActivity))
        }
        layout.addView(inputName)
        layout.addView(inputRole)

        AlertDialog.Builder(this)
            .setTitle("Node Profile & Identity")
            .setMessage("Set how your device appears to nearby MeshSetu users.")
            .setView(layout)
            .setPositiveButton("Save Profile") { _, _ ->
                DeviceIdentity.setName(this, inputName.text.toString())
                DeviceIdentity.setRole(this, inputRole.text.toString())
                refreshIdentityHeader()
                (application as MeshSetuApp).nearbyManager.broadcastHelloUpdate()
                ThemeEngine.playThemeSound(this, isAlert = false)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun attachListener() {
        val app = application as MeshSetuApp
        updatePeersUI(app.nearbyManager.getActivePeers())
        app.nearbyManager.listener = object : NearbyManager.Listener {
            override fun onPeerCountChanged(count: Int) {
                runOnUiThread {
                    binding.txtPeerCountBig.text = count.toString()
                    binding.txtStatus.text = if (count == 0)
                        "Scanning offline Bluetooth & Wi-Fi Direct…"
                    else "$count active node(s) connected"
                }
            }
            override fun onPeerListUpdated(peers: List<NearbyManager.PeerNode>) {
                runOnUiThread { updatePeersUI(peers) }
            }
            override fun onStatus(message: String) {
                runOnUiThread { binding.txtStatus.text = message }
            }
            override fun onSosReceived(fromName: String, message: String) {
                runOnUiThread {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("EMERGENCY SOS from $fromName")
                        .setMessage(message)
                        .setPositiveButton("Acknowledge", null)
                        .show()
                }
            }
        }
    }

    private fun updatePeersUI(peers: List<NearbyManager.PeerNode>) {
        binding.txtPeerCountBig.text = peers.size.toString()
        binding.txtConnectedPeersList.text = if (peers.isEmpty()) {
            "No devices linked yet. Keep MeshSetu open on nearby phones."
        } else {
            peers.joinToString("\n") { "• ${it.name}  [${it.role}] — Online" }
        }
    }

    private fun startMesh() {
        attachListener()
        (application as MeshSetuApp).nearbyManager.start()
    }
}
