package com.meshsetu.app

import org.json.JSONObject
import java.util.UUID

data class MeshEnvelope(
    val id: String = UUID.randomUUID().toString(),
    val type: Type,
    val originId: String,
    val originName: String? = null,
    val originRole: String? = null,
    val destId: String? = null,
    var ttl: Int = DEFAULT_TTL,
    val initialTtl: Int = DEFAULT_TTL,
    val text: String? = null,
    val fileName: String? = null,
    val fileSize: Long? = null,
    val nearbyPayloadId: Long? = null
) {
    enum class Type {
        HELLO, CHAT, FILE_META, FRAME, AUDIO, VOICE_NOTE,
        SOS_ALERT, MOTION_ALERT, REMOTE_CMD,
        CAM_AUTH_REQ, CAM_AUTH_RESP
    }

    fun hopCount(): Int = (initialTtl - ttl).coerceAtLeast(0)

    fun toJson(): String {
        val o = JSONObject()
        o.put("id", id)
        o.put("type", type.name)
        o.put("originId", originId)
        o.put("originName", originName)
        o.put("originRole", originRole)
        o.put("destId", destId)
        o.put("ttl", ttl)
        o.put("initialTtl", initialTtl)
        o.put("text", text)
        o.put("fileName", fileName)
        o.put("fileSize", fileSize)
        o.put("nearbyPayloadId", nearbyPayloadId)
        return o.toString()
    }

    companion object {
        const val DEFAULT_TTL = 5

        fun fromJson(json: String): MeshEnvelope {
            val o = JSONObject(json)
            val ttlVal = o.optInt("ttl", DEFAULT_TTL)
            return MeshEnvelope(
                id = o.getString("id"),
                type = Type.valueOf(o.getString("type")),
                originId = o.getString("originId"),
                originName = o.optString("originName").takeIf { o.has("originName") && !o.isNull("originName") },
                originRole = o.optString("originRole").takeIf { o.has("originRole") && !o.isNull("originRole") },
                destId = if (o.isNull("destId")) null else o.optString("destId"),
                ttl = ttlVal,
                initialTtl = o.optInt("initialTtl", ttlVal),
                text = if (o.isNull("text")) null else o.optString("text"),
                fileName = if (o.isNull("fileName")) null else o.optString("fileName"),
                fileSize = if (o.isNull("fileSize")) null else o.optLong("fileSize"),
                nearbyPayloadId = if (o.isNull("nearbyPayloadId")) null else o.optLong("nearbyPayloadId")
            )
        }
    }
}
