package com.meshsetu.app

import android.graphics.drawable.GradientDrawable
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.meshsetu.app.databinding.ItemMessageBinding

class MessageAdapter(private val items: MutableList<ChatMessage>) :
    RecyclerView.Adapter<MessageAdapter.VH>() {

    inner class VH(val binding: ItemMessageBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemMessageBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val ctx = holder.itemView.context
        val theme = ThemeEngine.getCurrentTheme(ctx)
        val msg = items[position]

        holder.binding.msgContainer.gravity = if (msg.isMine) Gravity.END else Gravity.START

        val bubbleBg = GradientDrawable().apply {
            cornerRadius = theme.cornerRadiusDp * ctx.resources.displayMetrics.density
            if (msg.isMine) {
                setColor(theme.accentColor)
            } else {
                setColor(theme.cardColor)
                setStroke(2, ThemeEngine.adjustAlpha(theme.accentColor, 0.4f))
            }
        }
        holder.binding.bubbleLayout.background = bubbleBg

        ThemeEngine.styleText(holder.binding.txtSender, theme, isSecondary = true)
        holder.binding.txtSender.text = msg.senderName

        holder.binding.txtBody.typeface = theme.typeface
        holder.binding.txtBody.setTextColor(if (msg.isMine) theme.bgColor else theme.textPrimary)
        holder.binding.txtBody.text = msg.text ?: ""
        holder.binding.txtBody.visibility = if (msg.text.isNullOrEmpty()) View.GONE else View.VISIBLE

        holder.binding.txtHopInfo.setTextColor(if (msg.isMine) theme.bgColor else theme.secondaryColor)
        holder.binding.txtHopInfo.text = if (msg.isMine) "Sent via Mesh" else "Relayed • ${msg.hops} hop(s)"

        if (msg.imageUri != null) {
            holder.binding.imgAttachment.visibility = View.VISIBLE
            holder.binding.imgAttachment.setImageURI(msg.imageUri)
        } else {
            holder.binding.imgAttachment.visibility = View.GONE
        }

        if (msg.voiceBytes != null) {
            holder.binding.btnPlayAudio.visibility = View.VISIBLE
            holder.binding.btnPlayAudio.setBackgroundColor(theme.secondaryColor)
            holder.binding.btnPlayAudio.setTextColor(theme.bgColor)
            holder.binding.btnPlayAudio.setOnClickListener { playPcm(msg.voiceBytes) }
        } else {
            holder.binding.btnPlayAudio.visibility = View.GONE
        }
    }

    private fun playPcm(pcm: ByteArray) {
        Thread {
            try {
                val track = AudioTrack(
                    AudioManager.STREAM_MUSIC, 16000,
                    AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    pcm.size, AudioTrack.MODE_STATIC
                )
                track.write(pcm, 0, pcm.size)
                track.play()
            } catch (_: Exception) {}
        }.start()
    }

    override fun getItemCount() = items.size

    fun add(message: ChatMessage) {
        items.add(message)
        notifyItemInserted(items.size - 1)
    }
}
