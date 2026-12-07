package com.meshsetu.app

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.ToneGenerator
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.BounceInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.TextView

object ThemeEngine {

    private const val PREFS = "meshsetu_theme_prefs"
    private const val KEY_THEME_ID = "selected_theme_id"

    enum class AnimStyle { PULSE_BREATHE, RADAR_SWEEP, CYBER_GLITCH, TACTICAL_LOCK, SOLAR_WAVE, ROYAL_FLOAT, CLEAN_RIPPLE }

    data class MeshTheme(
        val id: String,
        val name: String,
        val subtitle: String,
        val bgColor: Int,
        val surfaceColor: Int,
        val cardColor: Int,
        val accentColor: Int,
        val secondaryColor: Int,
        val textPrimary: Int,
        val textSecondary: Int,
        val typeface: Typeface,
        val letterSpacing: Float,
        val cornerRadiusDp: Float,
        val strokeWidthDp: Float,
        val gradientAngle: GradientDrawable.Orientation,
        val animStyle: AnimStyle,
        val confirmTone: Int,
        val alertTone: Int
    )

    val THEMES: List<MeshTheme> = listOf(
        MeshTheme(
            id = "cyber_emerald",
            name = "1. Cyber Emerald",
            subtitle = "Obsidian Glass • Geometric Sans • Sonar Pulse",
            bgColor = Color.parseColor("#070B12"),
            surfaceColor = Color.parseColor("#0F172A"),
            cardColor = Color.parseColor("#131C2E"),
            accentColor = Color.parseColor("#10B981"),
            secondaryColor = Color.parseColor("#06B6D4"),
            textPrimary = Color.parseColor("#F8FAFC"),
            textSecondary = Color.parseColor("#94A3B8"),
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL),
            letterSpacing = 0.02f,
            cornerRadiusDp = 20f,
            strokeWidthDp = 1.2f,
            gradientAngle = GradientDrawable.Orientation.TL_BR,
            animStyle = AnimStyle.PULSE_BREATHE,
            confirmTone = ToneGenerator.TONE_PROP_ACK,
            alertTone = ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK
        ),
        MeshTheme(
            id = "neon_matrix",
            name = "2. Matrix Terminal",
            subtitle = "Pure OLED Black • Hacker Monospace • Sweep",
            bgColor = Color.parseColor("#000000"),
            surfaceColor = Color.parseColor("#08120A"),
            cardColor = Color.parseColor("#0B190E"),
            accentColor = Color.parseColor("#00FF66"),
            secondaryColor = Color.parseColor("#00CC44"),
            textPrimary = Color.parseColor("#E2FFE9"),
            textSecondary = Color.parseColor("#6EE7B7"),
            typeface = Typeface.MONOSPACE,
            letterSpacing = 0.06f,
            cornerRadiusDp = 6f,
            strokeWidthDp = 1.5f,
            gradientAngle = GradientDrawable.Orientation.TOP_BOTTOM,
            animStyle = AnimStyle.RADAR_SWEEP,
            confirmTone = ToneGenerator.TONE_DTMF_D,
            alertTone = ToneGenerator.TONE_SUP_ERROR
        ),
        MeshTheme(
            id = "arctic_cobalt",
            name = "3. Arctic Cobalt",
            subtitle = "Deep Ocean Navy • Crisp Tech Sans • Wave",
            bgColor = Color.parseColor("#061024"),
            surfaceColor = Color.parseColor("#0D1D3B"),
            cardColor = Color.parseColor("#11264D"),
            accentColor = Color.parseColor("#38BDF8"),
            secondaryColor = Color.parseColor("#818CF8"),
            textPrimary = Color.parseColor("#F0F9FF"),
            textSecondary = Color.parseColor("#7DD3FC"),
            typeface = Typeface.create("sans-serif-light", Typeface.BOLD),
            letterSpacing = 0.03f,
            cornerRadiusDp = 26f,
            strokeWidthDp = 1.0f,
            gradientAngle = GradientDrawable.Orientation.BL_TR,
            animStyle = AnimStyle.SOLAR_WAVE,
            confirmTone = ToneGenerator.TONE_PROP_BEEP2,
            alertTone = ToneGenerator.TONE_CDMA_HIGH_L
        ),
        MeshTheme(
            id = "tactical_amber",
            name = "4. Tactical Command",
            subtitle = "Armored Slate • Condensed Military • Lock-On",
            bgColor = Color.parseColor("#12110E"),
            surfaceColor = Color.parseColor("#1F1D18"),
            cardColor = Color.parseColor("#29261F"),
            accentColor = Color.parseColor("#F59E0B"),
            secondaryColor = Color.parseColor("#EF4444"),
            textPrimary = Color.parseColor("#FEF3C7"),
            textSecondary = Color.parseColor("#D97706"),
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD),
            letterSpacing = 0.05f,
            cornerRadiusDp = 10f,
            strokeWidthDp = 2.0f,
            gradientAngle = GradientDrawable.Orientation.LEFT_RIGHT,
            animStyle = AnimStyle.TACTICAL_LOCK,
            confirmTone = ToneGenerator.TONE_DTMF_9,
            alertTone = ToneGenerator.TONE_CDMA_ABBR_ALERT
        ),
        MeshTheme(
            id = "crimson_stealth",
            name = "5. Crimson Night-Ops",
            subtitle = "Zero-Glare Night Vision • Sharp Sans • Glitch",
            bgColor = Color.parseColor("#0D0406"),
            surfaceColor = Color.parseColor("#1A080C"),
            cardColor = Color.parseColor("#240B11"),
            accentColor = Color.parseColor("#F43F5E"),
            secondaryColor = Color.parseColor("#FB7185"),
            textPrimary = Color.parseColor("#FFE4E6"),
            textSecondary = Color.parseColor("#FDA4AF"),
            typeface = Typeface.SANS_SERIF,
            letterSpacing = 0.04f,
            cornerRadiusDp = 14f,
            strokeWidthDp = 1.4f,
            gradientAngle = GradientDrawable.Orientation.TR_BL,
            animStyle = AnimStyle.CYBER_GLITCH,
            confirmTone = ToneGenerator.TONE_PROP_BEEP,
            alertTone = ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK
        ),
        MeshTheme(
            id = "royal_amethyst",
            name = "6. Royal Amethyst",
            subtitle = "Velvet Indigo • Classic Editorial Serif • Float",
            bgColor = Color.parseColor("#0E081C"),
            surfaceColor = Color.parseColor("#191030"),
            cardColor = Color.parseColor("#231742"),
            accentColor = Color.parseColor("#C084FC"),
            secondaryColor = Color.parseColor("#F472B6"),
            textPrimary = Color.parseColor("#FAF5FF"),
            textSecondary = Color.parseColor("#D8B4FE"),
            typeface = Typeface.SERIF,
            letterSpacing = 0.01f,
            cornerRadiusDp = 24f,
            strokeWidthDp = 1.2f,
            gradientAngle = GradientDrawable.Orientation.TL_BR,
            animStyle = AnimStyle.ROYAL_FLOAT,
            confirmTone = ToneGenerator.TONE_DTMF_5,
            alertTone = ToneGenerator.TONE_CDMA_MED_L
        ),
        MeshTheme(
            id = "clean_daylight",
            name = "7. Daylight Frost (Light)",
            subtitle = "High-Contrast Daylight • Clean Modern • Ripple",
            bgColor = Color.parseColor("#F1F5F9"),
            surfaceColor = Color.parseColor("#FFFFFF"),
            cardColor = Color.parseColor("#FFFFFF"),
            accentColor = Color.parseColor("#0284C7"),
            secondaryColor = Color.parseColor("#0D9488"),
            textPrimary = Color.parseColor("#0F172A"),
            textSecondary = Color.parseColor("#475569"),
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL),
            letterSpacing = 0.01f,
            cornerRadiusDp = 18f,
            strokeWidthDp = 1.2f,
            gradientAngle = GradientDrawable.Orientation.TOP_BOTTOM,
            animStyle = AnimStyle.CLEAN_RIPPLE,
            confirmTone = ToneGenerator.TONE_PROP_ACK,
            alertTone = ToneGenerator.TONE_CDMA_HIGH_L
        )
    )

    fun getCurrentTheme(context: Context): MeshTheme {
        val id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_THEME_ID, "cyber_emerald") ?: "cyber_emerald"
        return THEMES.find { it.id == id } ?: THEMES.first()
    }

    fun setTheme(context: Context, themeId: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_THEME_ID, themeId).apply()
    }

    fun createCardDrawable(context: Context, theme: MeshTheme, highlight: Boolean = false): GradientDrawable {
        val density = context.resources.displayMetrics.density
        val radiusPx = theme.cornerRadiusDp * density
        val strokePx = (theme.strokeWidthDp * density).toInt().coerceAtLeast(1)
        val strokeColor = if (highlight) theme.accentColor else adjustAlpha(theme.accentColor, 0.35f)
        val endColor = if (highlight) adjustAlpha(theme.accentColor, 0.18f) else theme.surfaceColor

        return GradientDrawable(theme.gradientAngle, intArrayOf(theme.cardColor, endColor)).apply {
            cornerRadius = radiusPx
            setStroke(strokePx, strokeColor)
        }
    }

    fun createRadarDrawable(context: Context, theme: MeshTheme, outer: Boolean): GradientDrawable {
        val density = context.resources.displayMetrics.density
        val isAngular = theme.id == "neon_matrix" || theme.id == "tactical_amber"
        return GradientDrawable().apply {
            shape = if (isAngular) GradientDrawable.RECTANGLE else GradientDrawable.OVAL
            if (isAngular) cornerRadius = (if (theme.id == "neon_matrix") 8f else 22f) * density
            setColor(adjustAlpha(theme.accentColor, if (outer) 0.08f else 0.15f))
            setStroke((1.8f * density).toInt(), adjustAlpha(theme.accentColor, if (outer) 0.45f else 0.85f))
        }
    }

    fun styleText(tv: TextView, theme: MeshTheme, isSecondary: Boolean = false, bold: Boolean = false) {
        tv.typeface = Typeface.create(theme.typeface, if (bold) Typeface.BOLD else Typeface.NORMAL)
        tv.letterSpacing = theme.letterSpacing
        tv.setTextColor(if (isSecondary) theme.textSecondary else theme.textPrimary)
    }

    fun applyRadarAnimation(outerView: View, innerView: View, theme: MeshTheme): AnimatorSet {
        outerView.clearAnimation()
        innerView.clearAnimation()
        val set = AnimatorSet()

        when (theme.animStyle) {
            AnimStyle.PULSE_BREATHE -> {
                val a1 = ObjectAnimator.ofPropertyValuesHolder(
                    outerView,
                    PropertyValuesHolder.ofFloat("scaleX", 0.85f, 1.15f),
                    PropertyValuesHolder.ofFloat("scaleY", 0.85f, 1.15f),
                    PropertyValuesHolder.ofFloat("alpha", 0.9f, 0.25f)
                ).apply { duration = 1700; repeatCount = ObjectAnimator.INFINITE; repeatMode = ObjectAnimator.REVERSE }
                set.play(a1)
            }
            AnimStyle.RADAR_SWEEP -> {
                val rot = ObjectAnimator.ofFloat(outerView, "rotation", 0f, 360f).apply {
                    duration = 3200; repeatCount = ObjectAnimator.INFINITE; interpolator = LinearInterpolator()
                }
                val blink = ObjectAnimator.ofFloat(innerView, "alpha", 1f, 0.35f).apply {
                    duration = 600; repeatCount = ObjectAnimator.INFINITE; repeatMode = ObjectAnimator.REVERSE
                }
                set.playTogether(rot, blink)
            }
            AnimStyle.TACTICAL_LOCK -> {
                val rot1 = ObjectAnimator.ofFloat(outerView, "rotation", 0f, 90f).apply {
                    duration = 1400; repeatCount = ObjectAnimator.INFINITE; repeatMode = ObjectAnimator.REVERSE
                    interpolator = OvershootInterpolator()
                }
                val rot2 = ObjectAnimator.ofFloat(innerView, "rotation", 45f, -45f).apply {
                    duration = 1400; repeatCount = ObjectAnimator.INFINITE; repeatMode = ObjectAnimator.REVERSE
                }
                set.playTogether(rot1, rot2)
            }
            AnimStyle.SOLAR_WAVE -> {
                val wave = ObjectAnimator.ofPropertyValuesHolder(
                    outerView,
                    PropertyValuesHolder.ofFloat("scaleX", 0.80f, 1.22f),
                    PropertyValuesHolder.ofFloat("scaleY", 0.80f, 1.22f)
                ).apply { duration = 2000; repeatCount = ObjectAnimator.INFINITE; repeatMode = ObjectAnimator.REVERSE; interpolator = AccelerateDecelerateInterpolator() }
                val innerWave = ObjectAnimator.ofPropertyValuesHolder(
                    innerView,
                    PropertyValuesHolder.ofFloat("scaleX", 1.1f, 0.9f),
                    PropertyValuesHolder.ofFloat("scaleY", 1.1f, 0.9f)
                ).apply { duration = 2000; repeatCount = ObjectAnimator.INFINITE; repeatMode = ObjectAnimator.REVERSE }
                set.playTogether(wave, innerWave)
            }
            AnimStyle.CYBER_GLITCH -> {
                val jitter = ObjectAnimator.ofFloat(outerView, "translationX", -5f, 5f, -3f, 0f).apply {
                    duration = 450; repeatCount = ObjectAnimator.INFINITE; repeatMode = ObjectAnimator.REVERSE
                }
                val scale = ObjectAnimator.ofPropertyValuesHolder(
                    innerView,
                    PropertyValuesHolder.ofFloat("scaleX", 0.92f, 1.12f),
                    PropertyValuesHolder.ofFloat("scaleY", 0.92f, 1.12f)
                ).apply { duration = 900; repeatCount = ObjectAnimator.INFINITE; repeatMode = ObjectAnimator.REVERSE }
                set.playTogether(jitter, scale)
            }
            AnimStyle.ROYAL_FLOAT -> {
                val floatY = ObjectAnimator.ofFloat(outerView, "translationY", -8f, 8f).apply {
                    duration = 2200; repeatCount = ObjectAnimator.INFINITE; repeatMode = ObjectAnimator.REVERSE; interpolator = AccelerateDecelerateInterpolator()
                }
                set.play(floatY)
            }
            AnimStyle.CLEAN_RIPPLE -> {
                val bounce = ObjectAnimator.ofPropertyValuesHolder(
                    outerView,
                    PropertyValuesHolder.ofFloat("scaleX", 0.88f, 1.14f),
                    PropertyValuesHolder.ofFloat("scaleY", 0.88f, 1.14f)
                ).apply { duration = 1600; repeatCount = ObjectAnimator.INFINITE; repeatMode = ObjectAnimator.REVERSE; interpolator = BounceInterpolator() }
                set.play(bounce)
            }
        }
        set.start()
        return set
    }

    fun playThemeSound(context: Context, isAlert: Boolean = false) {
        try {
            val theme = getCurrentTheme(context)
            val tone = if (isAlert) theme.alertTone else theme.confirmTone
            val gen = ToneGenerator(if (isAlert) AudioManager.STREAM_ALARM else AudioManager.STREAM_NOTIFICATION, 85)
            gen.startTone(tone, if (isAlert) 900 else 180)
        } catch (_: Exception) {}
    }

    fun adjustAlpha(color: Int, factor: Float): Int {
        val alpha = (Color.alpha(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }
}
