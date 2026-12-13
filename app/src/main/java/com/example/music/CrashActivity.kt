package com.example.music

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

// Plain Android screen (no Compose) that runs in its own process.
class CrashActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val trace = intent.getStringExtra("trace") ?: "Tidak ada data"
        val pad = (16 * resources.displayMetrics.density).toInt()

        val title = TextView(this).apply {
            text = "Verso berhenti. Salin laporan ini dan kirim ke Claude."
            textSize = 16f
        }
        val copy = Button(this).apply {
            text = "Salin laporan"
            setOnClickListener {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Verso crash", trace))
                Toast.makeText(this@CrashActivity, "Tersalin", Toast.LENGTH_SHORT).show()
            }
        }
        val close = Button(this).apply {
            text = "Tutup"
            setOnClickListener { finishAffinity() }
        }
        val body = TextView(this).apply {
            text = trace
            textSize = 11f
            setTextIsSelectable(true)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
            addView(title)
            addView(copy)
            addView(close)
            addView(ScrollView(this@CrashActivity).apply { addView(body) })
        }
        setContentView(root)
    }
}
