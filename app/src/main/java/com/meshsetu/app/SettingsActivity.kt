package com.meshsetu.app

import android.content.res.ColorStateList
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.ImageViewCompat
import com.meshsetu.app.databinding.ActivitySettingsBinding

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnBackSettings.setOnClickListener { finish() }

        binding.btnToggleLang.setOnClickListener {
            val next = if (DeviceIdentity.getLanguage(this) == "bn") "en" else "bn"
            DeviceIdentity.setLanguage(this, next)
            renderFullGuide()
            ThemeEngine.playThemeSound(this, isAlert = false)
        }

        binding.btnUnlinkCameras.setOnClickListener {
            DeviceIdentity.clearAllTrustedCameras(this)
            getSharedPreferences("meshsetu_host_auth", MODE_PRIVATE).edit().clear().apply()
            refreshTrustedDevicesList()
            ThemeEngine.playThemeSound(this, isAlert = true)
            Toast.makeText(this, "All paired cameras unlinked", Toast.LENGTH_SHORT).show()
        }

        renderAll()
    }

    private fun renderAll() {
        val t = ThemeEngine.getCurrentTheme(this)
        window.statusBarColor = t.surfaceColor
        binding.rootSettings.setBackgroundColor(t.bgColor)
        binding.headerSettings.setBackgroundColor(t.surfaceColor)

        ImageViewCompat.setImageTintList(binding.btnBackSettings, ColorStateList.valueOf(t.accentColor))
        ThemeEngine.styleText(binding.txtSettingsTitle, t, bold = true)

        binding.cardThemeSection.background = ThemeEngine.createCardDrawable(this, t)
        binding.cardSecuritySection.background = ThemeEngine.createCardDrawable(this, t)
        binding.cardGuideSection.background = ThemeEngine.createCardDrawable(this, t)

        ThemeEngine.styleText(binding.titleThemeSection, t, bold = true)
        binding.titleThemeSection.setTextColor(t.accentColor)
        ThemeEngine.styleText(binding.subThemeSection, t, isSecondary = true)

        ThemeEngine.styleText(binding.titleSecuritySection, t, bold = true)
        binding.titleSecuritySection.setTextColor(t.secondaryColor)
        ThemeEngine.styleText(binding.txtTrustedList, t)

        ThemeEngine.styleText(binding.titleGuideSection, t, bold = true)
        binding.titleGuideSection.setTextColor(t.accentColor)

        binding.btnToggleLang.setBackgroundColor(t.accentColor)
        binding.btnToggleLang.setTextColor(t.bgColor)
        binding.btnUnlinkCameras.setBackgroundColor(t.secondaryColor)
        binding.btnUnlinkCameras.setTextColor(t.bgColor)

        buildThemeCards(t)
        refreshTrustedDevicesList()
        renderFullGuide()
    }

    private fun buildThemeCards(activeTheme: ThemeEngine.MeshTheme) {
        binding.themeListContainer.removeAllViews()
        for (itemTheme in ThemeEngine.THEMES) {
            val isSelected = itemTheme.id == activeTheme.id
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(32, 26, 32, 26)
                background = ThemeEngine.createCardDrawable(this@SettingsActivity, itemTheme, highlight = isSelected)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 20 }
                layoutParams = lp
                setOnClickListener {
                    ThemeEngine.setTheme(this@SettingsActivity, itemTheme.id)
                    ThemeEngine.playThemeSound(this@SettingsActivity, isAlert = false)
                    renderAll()
                    Toast.makeText(this@SettingsActivity, "Applied: ${itemTheme.name}", Toast.LENGTH_SHORT).show()
                }
            }

            val title = TextView(this).apply {
                text = if (isSelected) "${itemTheme.name}  [ACTIVE]" else itemTheme.name
                textSize = 15f
                ThemeEngine.styleText(this, itemTheme, bold = true)
                if (isSelected) setTextColor(itemTheme.accentColor)
            }
            val sub = TextView(this).apply {
                text = itemTheme.subtitle
                textSize = 12f
                ThemeEngine.styleText(this, itemTheme, isSecondary = true)
            }
            card.addView(title)
            card.addView(sub)
            binding.themeListContainer.addView(card)
        }
    }

    private fun refreshTrustedDevicesList() {
        val cams = DeviceIdentity.getTrustedCameras(this)
        binding.txtTrustedList.text = if (cams.isEmpty()) {
            "Trusted Linked Cameras: None paired yet."
        } else {
            "Trusted Linked Cameras (${cams.size}):\n" +
                cams.joinToString("\n") { "• ${DeviceIdentity.getCameraLabel(this, it)} (Verified)" }
        }
    }

    private fun renderFullGuide() {
        val t = ThemeEngine.getCurrentTheme(this)
        val isBangla = DeviceIdentity.getLanguage(this) == "bn"
        ThemeEngine.styleText(binding.txtFullGuideBody, t)

        binding.txtFullGuideBody.text = if (isBangla) {
            """১. অফলাইন মেশ নেটওয়ার্ক কীভাবে কাজ করে:
MeshSetu কোনো ইন্টারনেট, মোবাইল ডেটা বা ওয়াই-ফাই রাউটার ছাড়াই ফোনের নিজস্ব Bluetooth ও Wi-Fi Direct ব্যবহার করে আশেপাশের ফোনের সাথে সরাসরি যুক্ত হয়।

২. ওয়ান-টাইম ভেরিফিকেশন ও সুরক্ষিত ক্যামেরা লিংকিং:
• 'Camera Host' চালু করলে ওপরে একটি ৬-ডিজিটের PAIR CODE দেখাবে।
• 'Trusted Live Viewer' খুলে ওই কোডটি একবার ভেরিফাই করলেই দুটি ফোন স্থায়ীভাবে লিংক হয়ে যাবে।

৩. Blackout Mode ও HD রেকর্ডিং:
• ক্যামেরা হোস্ট স্ক্রিনে ব্ল্যাকআউট আইকনে চাপলে স্ক্রিন কালো হয়ে ব্যাটারি সাশ্রয় করবে এবং ডাবল-ট্যাপ করলে আবার স্ক্রিন চালু হবে।""".trimIndent()
        } else {
            """1. HOW OFFLINE MULTI-HOP MESH WORKS:
MeshSetu operates with zero internet, zero SIM data, and zero routers using Bluetooth LE and Wi-Fi Direct.

2. ONE-TIME CAMERA VERIFICATION & PERMANENT PAIRING:
• Open 'Camera Host' to display a 6-digit One-Time Pair Code.
• Enter that code once in 'Trusted Live Viewer' to link devices permanently.

3. OLED POWER-SAVER BLACKOUT & DUAL RECORDING:
• Tap the Blackout icon on Camera Host to turn off the display while streaming continues. Double-tap to wake.""".trimIndent()
        }
    }
}
