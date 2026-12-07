package com.meshsetu.app

import android.net.Uri

data class ChatMessage(
    val senderName: String,
    val text: String?,
    val imageUri: Uri? = null,
    val voiceBytes: ByteArray? = null,
    val hops: Int = 0,
    val isMine: Boolean = false
)
