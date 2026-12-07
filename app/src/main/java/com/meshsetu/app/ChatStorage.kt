package com.meshsetu.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object ChatStorage {
    private const val PREFS = "meshsetu_chat_history"
    private const val KEY_MESSAGES = "saved_messages"

    fun load(context: Context): MutableList<ChatMessage> {
        val list = mutableListOf<ChatMessage>()
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MESSAGES, null) ?: return list
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    ChatMessage(
                        senderName = o.optString("senderName", "Node"),
                        text = o.optString("text", ""),
                        hops = o.optInt("hops", 0),
                        isMine = o.optBoolean("isMine", false)
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    fun save(context: Context, messages: List<ChatMessage>) {
        try {
            val arr = JSONArray()
            for (m in messages.takeLast(120)) {
                val o = JSONObject()
                o.put("senderName", m.senderName)
                o.put("text", m.text ?: "")
                o.put("hops", m.hops)
                o.put("isMine", m.isMine)
                arr.put(o)
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_MESSAGES, arr.toString()).apply()
        } catch (_: Exception) {}
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_MESSAGES).apply()
    }
}
