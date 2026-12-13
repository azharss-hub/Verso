package com.example.music

import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlin.concurrent.thread

/** Taruh di sheet PlayerScreen. */
@Composable
fun FloatingLyricsButton() {
    val context = LocalContext.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable {
                if (Settings.canDrawOverlays(context)) {
                    context.startService(Intent(context, FloatingLyricsService::class.java))
                } else {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                    )
                }
            }
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.PictureInPictureAlt, contentDescription = null)
        Spacer(Modifier.width(16.dp))
        Text("Pop-up lirik")
    }
}

class FloatingLyricsService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var future: ListenableFuture<MediaController>? = null
    private var root: View? = null
    private var songKey = ""
    private var lines: List<LyricLine> = emptyList()
    private var loading = false
    private var seeking = false

    private lateinit var header: TextView
    private lateinit var cover: ImageView
    private lateinit var info: TextView
    private lateinit var previous: TextView
    private lateinit var current: TextView
    private lateinit var next: TextView
    private lateinit var seek: SeekBar
    private lateinit var clock: TextView
    private lateinit var play: ImageView

    private val windows by lazy { getSystemService(WINDOW_SERVICE) as WindowManager }
    private val player: MediaController?
        get() = future?.takeIf { it.isDone }?.let { runCatching { it.get() }.getOrNull() }

    private val tick = object : Runnable {
        override fun run() {
            player?.let { update(it) }
            handler.postDelayed(this, 200)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (root != null) return START_NOT_STICKY
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        future = MediaController.Builder(this, token).buildAsync()
        show()
        handler.post(tick)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        root?.let { windows.removeView(it) }
        root = null
        future?.let { MediaController.releaseFuture(it) }
        super.onDestroy()
    }

    // Sesuaikan lebar dan posisi saat layar diputar.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val view = root ?: return
        val params = view.layoutParams as WindowManager.LayoutParams
        val screen = resources.displayMetrics
        params.width = minOf(screen.widthPixels - dp(24), dp(360))
        params.x = params.x.coerceIn(0, maxOf(0, screen.widthPixels - params.width))
        params.y = params.y.coerceIn(0, maxOf(0, screen.heightPixels - view.height))
        windows.updateViewLayout(view, params)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun show() {
        val ui = ContextThemeWrapper(this, android.R.style.Theme_Material)
        val dim = 0x8CFFFFFF.toInt()
        val soft = 0xB3FFFFFF.toInt()
        val press = TypedValue().also {
            ui.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, it, true)
        }.resourceId

        fun label(size: Float, color: Int, bold: Boolean = false, max: Int = 1) =
            TextView(ui).apply {
                textSize = size
                setTextColor(color)
                if (bold) typeface = Typeface.DEFAULT_BOLD
                maxLines = max
                ellipsize = TextUtils.TruncateAt.END
            }

        fun icon(res: Int, onClick: () -> Unit) = ImageView(ui).apply {
            setImageResource(res)
            setColorFilter(Color.WHITE)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
            setBackgroundResource(press)
            setOnClickListener { onClick() }
        }

        fun row() = LinearLayout(ui).apply { gravity = Gravity.CENTER_VERTICAL }
        fun weighted() = LinearLayout.LayoutParams(0, -2, 1f)

        header = label(13f, soft).apply { gravity = Gravity.CENTER }
        info = label(13f, soft)
        previous = label(13f, dim)
        current = label(19f, Color.WHITE, true, 2)
        next = label(16f, dim)
        clock = label(12f, soft)

        cover = ImageView(ui).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(10).toFloat())
                }
            }
        }

        val top = row().apply {
            addView(icon(android.R.drawable.ic_menu_close_clear_cancel) { stopSelf() })
            addView(header, weighted())
            addView(icon(R.drawable.ic_w_pip) { openApp() })
        }
        val texts = LinearLayout(ui).apply {
            orientation = LinearLayout.VERTICAL
            addView(info)
            addView(previous)
        }
        val song = row().apply {
            addView(cover, LinearLayout.LayoutParams(dp(52), dp(52)))
            addView(texts, weighted().apply { marginStart = dp(12) })
        }
        seek = SeekBar(ui).apply {
            max = 1000
            fun line(color: Int) = GradientDrawable().apply {
                setColor(color)
                cornerRadius = dp(2).toFloat()
                setSize(0, dp(4))
            }
            progressDrawable = LayerDrawable(
                arrayOf(
                    line(0x40FFFFFF),
                    ClipDrawable(line(0xCCFFFFFF.toInt()), Gravity.START, ClipDrawable.HORIZONTAL)
                )
            ).apply {
                setId(0, android.R.id.background)
                setId(1, android.R.id.progress)
                for (i in 0..1) {
                    setLayerHeight(i, dp(4))
                    setLayerGravity(i, Gravity.CENTER_VERTICAL or Gravity.FILL_HORIZONTAL)
                }
            }
            thumb = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
                setSize(dp(12), dp(12))
            }
            thumbTintList = ColorStateList.valueOf(Color.WHITE)
            splitTrack = false
            setPadding(dp(6), dp(8), dp(6), dp(8))
            thumbOffset = dp(6)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {}
                override fun onStartTrackingTouch(bar: SeekBar) {
                    seeking = true
                }

                override fun onStopTrackingTouch(bar: SeekBar) {
                    seeking = false
                    player?.let {
                        if (it.duration > 0) it.seekTo(it.duration * bar.progress / 1000)
                    }
                }
            })
        }
        play = icon(R.drawable.ic_w_play) { toggle() }
        val controls = row().apply {
            addView(clock, weighted())
            addView(icon(R.drawable.ic_w_prev) { player?.seekToPrevious() })
            addView(play)
            addView(icon(R.drawable.ic_w_next) { player?.seekToNext() })
            addView(icon(android.R.drawable.ic_menu_share) { share() })
        }
        val divider = View(ui).apply { setBackgroundColor(0x24FFFFFF) }

        val card = LinearLayout(ui).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = GradientDrawable().apply {
                setColor(0xF02B2723.toInt())
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), 0x33FFFFFF)
            }
            addView(top, LinearLayout.LayoutParams(-1, -2).apply {
                marginStart = -dp(8)
                marginEnd = -dp(8)
            })
            addView(divider, LinearLayout.LayoutParams(-1, dp(1)).apply {
                topMargin = dp(4)
                bottomMargin = dp(12)
            })
            addView(song)
            addView(current, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
            addView(next, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
            addView(seek, LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(8)
                marginStart = -dp(6)
                marginEnd = -dp(6)
            })
            addView(controls, LinearLayout.LayoutParams(-1, -2).apply { marginEnd = -dp(8) })
        }

        val screen = resources.displayMetrics
        val params = WindowManager.LayoutParams(
            minOf(screen.widthPixels - dp(24), dp(360)),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = dp(60)
        }

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        card.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = params.x
                    startY = params.y
                }
                MotionEvent.ACTION_MOVE -> {
                    val bounds = resources.displayMetrics
                    params.x = (startX + (event.rawX - downX).toInt())
                        .coerceIn(0, maxOf(0, bounds.widthPixels - view.width))
                    params.y = (startY + (event.rawY - downY).toInt())
                        .coerceIn(0, maxOf(0, bounds.heightPixels - view.height))
                    windows.updateViewLayout(view, params)
                }
            }
            true
        }

        windows.addView(card, params)
        root = card
    }

    private fun update(player: MediaController) {
        val meta = player.mediaMetadata
        val title = meta.title?.toString().orEmpty()
        val artist = meta.artist?.toString().orEmpty()
        val key = "${player.currentMediaItem?.mediaId}|$title|$artist"
        if (key != songKey) {
            songKey = key
            header.text = emphasize("ılıl  ", title, " — $artist")
            info.text = emphasize("", title, " • $artist")
            showCover(meta)
            loadLyrics(key, title, artist)
        }

        val position = player.currentPosition
        val index = lines.indexOfLast { it.time <= position }
        previous.text = lines.getOrNull(index - 1)?.text.orEmpty()
        next.text = lines.getOrNull(index + 1)?.text.orEmpty()
        val line = lines.getOrNull(index)
        current.text = when {
            loading -> "Memuat lirik…"
            lines.isEmpty() -> "Lirik tidak ditemukan"
            line == null -> "♪"
            line.words.isEmpty() -> line.text
            else -> karaoke(line, position)
        }

        val duration = player.duration.coerceAtLeast(0L)
        if (!seeking && duration > 0) seek.progress = (position * 1000 / duration).toInt()
        clock.text = "${time(position)} / ${time(duration)}"
        play.setImageResource(if (player.isPlaying) R.drawable.ic_w_pause else R.drawable.ic_w_play)
    }

    // Judul putih tebal, sisanya tetap redup.
    private fun emphasize(prefix: String, title: String, rest: String): CharSequence =
        SpannableString(prefix + title + rest).apply {
            val end = prefix.length + title.length
            val flags = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            setSpan(StyleSpan(Typeface.BOLD), prefix.length, end, flags)
            setSpan(ForegroundColorSpan(Color.WHITE), prefix.length, end, flags)
        }

    private fun karaoke(line: LyricLine, position: Long): CharSequence {
        val full = line.words.joinToString("") { it.text }
        val sung = line.words.filter { it.time <= position }.sumOf { it.text.length }
        return SpannableString(full).apply {
            setSpan(
                ForegroundColorSpan(0x66FFFFFF),
                sung,
                full.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
    }

    private fun showCover(meta: MediaMetadata) {
        val data = meta.artworkData
        if (data != null) {
            cover.setImageBitmap(BitmapFactory.decodeByteArray(data, 0, data.size))
        } else {
            cover.setImageDrawable(null)
            meta.artworkUri?.let { uri -> runCatching { cover.setImageURI(uri) } }
        }
    }

    private fun loadLyrics(key: String, title: String, artist: String) {
        lines = emptyList()
        loading = true
        val app = applicationContext
        thread {
            val result = runCatching {
                val fileName = fileName(app, title, artist)
                app.contentResolver.persistedUriPermissions
                    .map { it.uri }
                    .filter { it.pathSegments.firstOrNull() == "tree" }
                    .firstNotNullOfOrNull { folder ->
                        runCatching { Lyrics.load(app, folder, fileName, artist, title) }
                            .getOrNull()
                            ?.takeIf { it.isNotEmpty() }
                    }
            }.getOrNull().orEmpty()
            handler.post {
                if (key == songKey) {
                    lines = result
                    loading = false
                }
            }
        }
    }

    private fun fileName(context: Context, title: String, artist: String): String =
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Audio.Media.DISPLAY_NAME),
            "${MediaStore.Audio.Media.TITLE}=? AND ${MediaStore.Audio.Media.ARTIST}=?",
            arrayOf(title, artist),
            null
        )?.use { if (it.moveToFirst()) it.getString(0) else null }.orEmpty()

    private fun toggle() {
        val player = player ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }

    private fun openApp() {
        startActivity(
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        stopSelf()
    }

    private fun share() {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, info.text.toString().replace(" • ", " - "))
        ContextCompat.startActivity(
            this,
            Intent.createChooser(send, "Bagikan lagu").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            null
        )
    }

    private fun time(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
}
