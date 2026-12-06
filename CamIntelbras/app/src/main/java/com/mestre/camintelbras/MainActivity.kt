package com.mestre.camintelbras

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.ui.PlayerView

/**
 * Visualizador minimalista de 2 câmeras (canais 1 e 2) de um DVR Intelbras/Dahua via RTSP sobre TCP.
 * Usa substream (subtype=1) para abrir rápido. Config salva em SharedPreferences.
 */
class MainActivity : AppCompatActivity() {

    private val players = arrayOfNulls<ExoPlayer>(2)
    private val views = arrayOfNulls<PlayerView>(2)
    private val channels = intArrayOf(1, 2)

    private val prefs by lazy { getSharedPreferences("cfg", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val root = FrameLayout(this).apply { setBackgroundColor(0xFF000000.toInt()) }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (i in 0..1) {
            val pv = PlayerView(this).apply {
                useController = false
                setShutterBackgroundColor(0xFF000000.toInt())
            }
            views[i] = pv
            col.addView(pv, LinearLayout.LayoutParams(-1, 0, 1f).apply { setMargins(0, 0, 0, if (i == 0) 4 else 0) })
        }
        root.addView(col, FrameLayout.LayoutParams(-1, -1))

        val gear = Button(this).apply {
            text = "⚙"
            alpha = 0.5f
            setOnClickListener { showSettings() }
        }
        root.addView(gear, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END))
        setContentView(root)

        if (prefs.getString("host", "").isNullOrBlank()) showSettings()
    }

    override fun onStart() {
        super.onStart()
        startPlayers()
    }

    override fun onStop() {
        super.onStop()
        stopPlayers()
    }

    private fun streamUri(channel: Int): Uri? {
        val host = prefs.getString("host", "")?.trim().orEmpty()
        if (host.isEmpty()) return null
        val port = prefs.getString("port", "554")?.trim().orEmpty().ifEmpty { "554" }
        val user = Uri.encode(prefs.getString("user", "admin").orEmpty())
        val pass = Uri.encode(prefs.getString("pass", "").orEmpty())
        val sub = prefs.getString("sub", "1")
        return Uri.parse("rtsp://$user:$pass@$host:$port/cam/realmonitor?channel=$channel&subtype=$sub")
    }

    private fun startPlayers() {
        stopPlayers()
        for (i in 0..1) {
            val uri = streamUri(channels[i]) ?: continue
            val load = DefaultLoadControl.Builder()
                .setBufferDurationsMs(300, 1500, 150, 150)
                .build()
            val player = ExoPlayer.Builder(this).setLoadControl(load).build()
            val src = RtspMediaSource.Factory()
                .setForceUseRtpTcp(true)
                .setTimeoutMs(8000)
                .createMediaSource(MediaItem.fromUri(uri))
            player.setMediaSource(src)
            player.playWhenReady = true
            player.prepare()
            views[i]?.player = player
            players[i] = player
        }
    }

    private fun stopPlayers() {
        for (i in 0..1) {
            views[i]?.player = null
            players[i]?.release()
            players[i] = null
        }
    }

    private fun showSettings() {
        fun field(hint: String, key: String, def: String, pass: Boolean = false) = EditText(this).apply {
            this.hint = hint
            setText(prefs.getString(key, def))
            inputType = if (pass) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            else InputType.TYPE_CLASS_TEXT
        }
        val host = field("IP ou DDNS do DVR", "host", "")
        val port = field("Porta RTSP", "port", "554")
        val user = field("Usuário", "user", "admin")
        val pass = field("Senha", "pass", "", true)
        val sub = field("Stream (1=sub, 0=principal)", "sub", "1")
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 0)
            listOf(host, port, user, pass, sub).forEach { addView(it) }
        }
        AlertDialog.Builder(this)
            .setTitle("DVR")
            .setView(box)
            .setPositiveButton("Salvar") { _, _ ->
                prefs.edit()
                    .putString("host", host.text.toString())
                    .putString("port", port.text.toString())
                    .putString("user", user.text.toString())
                    .putString("pass", pass.text.toString())
                    .putString("sub", sub.text.toString())
                    .apply()
                startPlayers()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}
