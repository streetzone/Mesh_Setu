package com.meshsetu.app

import android.content.Context
import android.os.Build
import java.util.UUID

object DeviceIdentity {
    private const val PREFS = "meshsetu_identity_v3"
    private const val KEY_ID = "device_id"
    private const val KEY_NAME = "device_name"
    private const val KEY_ROLE = "device_role"
    private const val KEY_LANG = "app_lang"
    private const val KEY_TRUSTED_CAMS = "trusted_camera_ids"

    fun getId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var id = prefs.getString(KEY_ID, null)
        if (id == null) {
            id = UUID.randomUUID().toString()
            prefs.edit().putString(KEY_ID, id).apply()
        }
        return id
    }

    fun getName(context: Context): String {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_NAME, null) ?: Build.MODEL ?: "MeshSetu Node"
    }

    fun setName(context: Context, name: String) {
        val clean = name.trim().ifEmpty { Build.MODEL ?: "MeshSetu Node" }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_NAME, clean).apply()
    }

    fun getRole(context: Context): String {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_ROLE, "Field Node") ?: "Field Node"
    }

    fun setRole(context: Context, role: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ROLE, role.trim().ifEmpty { "Field Node" }).apply()
    }

    fun getLanguage(context: Context): String {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LANG, "bn") ?: "bn"
    }

    fun setLanguage(context: Context, lang: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_LANG, lang).apply()
    }

    fun getTrustedCameras(context: Context): Set<String> {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_TRUSTED_CAMS, emptySet()) ?: emptySet()
    }

    fun isCameraTrusted(context: Context, cameraDeviceId: String): Boolean {
        return getTrustedCameras(context).contains(cameraDeviceId)
    }

    fun addTrustedCamera(context: Context, cameraDeviceId: String, cameraName: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = HashSet(getTrustedCameras(context))
        current.add(cameraDeviceId)
        prefs.edit()
            .putStringSet(KEY_TRUSTED_CAMS, current)
            .putString("cam_label_$cameraDeviceId", cameraName)
            .apply()
    }

    fun getCameraLabel(context: Context, cameraDeviceId: String): String {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("cam_label_$cameraDeviceId", cameraDeviceId.take(8)) ?: cameraDeviceId.take(8)
    }

    fun clearAllTrustedCameras(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_TRUSTED_CAMS).apply()
    }
}
