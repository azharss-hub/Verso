package com.example.music

import android.app.Dialog
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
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
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlin.concurrent.thread

private object Glass {
    const val RADIUS = 28
    const val PADDING = 16
    const val COVER_RADIUS = RADIUS - PADDING // sudut konsentris
    const val BASE = 0xFF24201C.toInt()       // gelap hangat
    const val PRIMARY = Color.WHITE
    const val SECONDARY = 0x99FFFFFF.toInt()
    const val TERTIARY = 0x6BFFFFFF
}

class FloatingLyricsService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var future: ListenableFuture<MediaController>? = null
    private var dialog: Dialog? = null
    private var songKey = ""
    private var lineIndex = -1
    private var lines: List<LyricLine> = emptyList()
    private var loading = false
    private var seeking = false
    private var blurred = false

    private val background = GradientDrawable()
    private lateinit var header: TextView
    private lateinit var cover: ImageView
    private lateinit var info: TextView
    private lateinit var previous: TextView
    private lateinit var current: TextView
    private lateinit var next: TextView
    private lateinit var seek: SeekBar
    private lateinit var clock: TextView
    private lateinit var play: ImageView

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
        if (dialog != null) return START_NOT_STICKY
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
        dialog?.dismiss()
        dialog = null
        future?.let { MediaController.releaseFuture(it) }
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        dialog?.window?.setLayout(cardWidth(), WindowManager.LayoutParams.WRAP_CONTENT)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun cardWidth() = minOf(resources.displayMetrics.widthPixels - dp(32), dp(360))

    // ---------- Window ----------

    private fun show() {
        val dialog = Dialog(this, android.R.style.Theme_Material_Dialog_NoActionBar)
        val window = dialog.window ?: return
        window.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        )
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setFormat(PixelFormat.TRANSLUCENT)

        blurred = Build.VERSION.SDK_INT >= 31 &&
            getSystemService(WindowManager::class.java).isCrossWindowBlurEnabled
        background.cornerRadius = dp(Glass.RADIUS).toFloat()
        applyTint(Glass.BASE)

        val card = buildCard(dialog.context)
        dialog.setContentView(card)
        window.setBackgroundDrawable(background)
        window.setElevation(dp(16).toFloat())
        if (blurred && Build.VERSION.SDK_INT >= 31) window.setBackgroundBlurRadius(dp(48))
        window.setGravity(Gravity.TOP or Gravity.START)
        window.attributes = window.attributes.apply {
            x = dp(16)
            y = dp(48)
        }
        dialog.setCanceledOnTouchOutside(false)
        dialog.show()
        window.setLayout(cardWidth(), WindowManager.LayoutParams.WRAP_CONTENT)
        makeDraggable(card, dialog)
        this.dialog = dialog
    }

    private fun makeDraggable(card: View, dialog: Dialog) {
        val window = dialog.window ?: return
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        card.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = window.attributes.x
                    startY = window.attributes.y
                }
                MotionEvent.ACTION_MOVE -> {
                    val screen = resources.displayMetrics
                    window.attributes = window.attributes.apply {
                        x = (startX + (event.rawX - downX).toInt())
                            .coerceIn(0, maxOf(0, screen.widthPixels - view.width))
                        y = (startY + (event.rawY - downY).toInt())
                            .coerceIn(0, maxOf(0, screen.heightPixels - view.height))
                    }
                }
            }
            true
        }
    }

    /** Warna kaca mengikuti cover; lebih pekat kalau blur tidak tersedia. */
    private fun applyTint(accent: Int) {
        val mixed = ColorUtils.blendARGB(Glass.BASE, accent, 0.28f)
        background.setColor(ColorUtils.setAlphaComponent(mixed, if (blurred) 0xA6 else 0xF2))
    }

    // ---------- Views ----------

    private fun buildCard(ui: Context): View {
        fun text(size: Float, color: Int, bold: Boolean = false) = TextView(ui).apply {
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
            includeFontPadding = false
        }

        // Satu baris dengan ujung yang memudar, bukan "...".
        fun TextView.fading() = apply {
            setSingleLine()
            setHorizontallyScrolling(true)
            isHorizontalFadingEdgeEnabled = true
            setFadingEdgeLength(dp(28))
        }

        fun icon(res: Int, size: Int, inset: Int, label: String, onClick: () -> Unit) =
            ImageView(ui).apply {
                setImageResource(res)
                setColorFilter(Glass.PRIMARY)
                setPadding(dp(inset), dp(inset), dp(inset), dp(inset))
                contentDescription = label
                layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
                setOnClickListener { onClick() }
                setOnTouchListener { view, event ->
                    view.alpha = if (event.action == MotionEvent.ACTION_DOWN) 0.5f else 1f
                    false
                }
            }

        fun row() = LinearLayout(ui).apply { gravity = Gravity.CENTER_VERTICAL }
        fun below(top: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }

        header = text(13f, Glass.SECONDARY).fading()
        info = text(14f, Glass.SECONDARY).fading()
        previous = text(13f, Glass.TERTIARY).fading()
        next = text(16f, Glass.TERTIARY).fading()
        clock = text(12f, Glass.SECONDARY).apply { fontFeatureSettings = "tnum" }
        current = text(20f, Glass.PRIMARY, true).apply {
            minLines = 2
            maxLines = 2
            gravity = Gravity.BOTTOM
            ellipsize = TextUtils.TruncateAt.END
            letterSpacing = -0.01f
            setLineSpacing(0f, 1.12f)
        }

        cover = ImageView(ui).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    val radius = dp(Glass.COVER_RADIUS).toFloat()
                    outline.setRoundRect(0, 0, view.width, view.height, radius)
                }
            }
        }

        val top = row().apply {
            val close = icon(android.R.drawable.ic_menu_close_clear_cancel, 28, 7, "Tutup") {
                stopSelf()
            }
            close.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x1FFFFFFF)
            }
            val title = FrameLayout(ui).apply {
                addView(header, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
            }
            addView(close)
            addView(title, LinearLayout.LayoutParams(0, -2, 1f).apply {
                marginStart = dp(12)
                marginEnd = dp(12)
            })
            addView(icon(R.drawable.ic_w_pip, 28, 4, "Buka aplikasi") { openApp() })
        }

        val song = row().apply {
            val texts = LinearLayout(ui).apply {
                orientation = LinearLayout.VERTICAL
                addView(info)
                addView(previous, below(6))
            }
            addView(cover, LinearLayout.LayoutParams(dp(48), dp(48)))
            addView(texts, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(12) })
        }

        seek = buildSeekBar(ui)
        play = icon(R.drawable.ic_w_play, 40, 7, "Putar atau jeda") { toggle() }
        val controls = row().apply {
            addView(clock, LinearLayout.LayoutParams(0, -2, 1f))
            addView(icon(R.drawable.ic_w_prev, 40, 9, "Sebelumnya") { player?.seekToPrevious() })
            addView(play)
            addView(icon(R.drawable.ic_w_next, 40, 9, "Berikutnya") { player?.seekToNext() })
        }

        return LinearLayout(ui).apply {
            orientation = LinearLayout.VERTICAL
            val side = dp(Glass.PADDING)
            setPadding(side, dp(14), side, dp(8))
            foreground = TopHighlight(dp(Glass.RADIUS).toFloat(), dp(1).toFloat())
            addView(top)
            addView(song, below(14))
            addView(current, below(10))
            addView(next, below(8))
            addView(seek, below(6))
            addView(controls, LinearLayout.LayoutParams(-1, -2).apply { marginEnd = -dp(8) })
        }
    }

    /** Capsule tipis tanpa thumb; tetap bisa digeser. */
    private fun buildSeekBar(ui: Context) = SeekBar(ui).apply {
        fun pill(color: Int) = GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(3).toFloat()
        }
        max = 1000
        thumb = null
        background = null
        splitTrack = false
        setPadding(0, dp(10), 0, dp(10))
        progressDrawable = LayerDrawable(
            arrayOf(
                pill(0x33FFFFFF),
                ClipDrawable(pill(0xE6FFFFFF.toInt()), Gravity.START, ClipDrawable.HORIZONTAL)
            )
        ).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
            for (i in 0..1) {
                setLayerHeight(i, dp(5))
                setLayerGravity(i, Gravity.CENTER_VERTICAL or Gravity.FILL_HORIZONTAL)
            }
        }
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

    // ---------- State ----------

    private fun update(player: MediaController) {
        val meta = player.mediaMetadata
        val title = meta.title?.toString().orEmpty()
        val artist = meta.artist?.toString().orEmpty()
        val key = "${player.currentMediaItem?.mediaId}|$title|$artist"
        if (key != songKey) {
            songKey = key
            header.text = emphasize(title, " — $artist")
            info.text = emphasize(title, " • $artist")
            showCover(meta)
            loadLyrics(key, title, artist)
        }

        val position = player.currentPosition
        val index = lines.indexOfLast { it.time <= position }
        val line = lines.getOrNull(index)
        previous.text = lines.getOrNull(index - 1)?.text.orEmpty()
        next.text = lines.getOrNull(index + 1)?.text.orEmpty()
        current.text = when {
            loading -> "Memuat lirik…"
            lines.isEmpty() -> "Lirik tidak ditemukan"
            line == null -> "♪"
            line.words.isEmpty() -> line.text
            else -> karaoke(line, position)
        }
        if (index != lineIndex) {
            lineIndex = index
            animateLine()
        }

        val duration = player.duration.coerceAtLeast(0L)
        if (!seeking && duration > 0) seek.progress = (position * 1000 / duration).toInt()
        clock.text = "${time(position)} / ${time(duration)}"
        play.setImageResource(if (player.isPlaying) R.drawable.ic_w_pause else R.drawable.ic_w_play)
    }

    private fun animateLine() {
        listOf(current, next).forEach {
            it.animate().cancel()
            it.alpha = 0.2f
            it.translationY = dp(6).toFloat()
            it.animate().alpha(1f).translationY(0f).setDuration(260).start()
        }
    }

    private fun emphasize(title: String, rest: String): CharSequence =
        SpannableString(title + rest).apply {
            val flags = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            setSpan(StyleSpan(Typeface.BOLD), 0, title.length, flags)
            setSpan(ForegroundColorSpan(Glass.PRIMARY), 0, title.length, flags)
        }

    private fun karaoke(line: LyricLine, position: Long): CharSequence {
        val full = line.words.joinToString("") { it.text }
        val sung = line.words.filter { it.time <= position }.sumOf { it.text.length }
        return SpannableString(full).apply {
            setSpan(
                ForegroundColorSpan(Glass.TERTIARY),
                sung,
                full.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
    }

    private fun showCover(meta: MediaMetadata) {
        val art: Bitmap? = meta.artworkData?.let {
            BitmapFactory.decodeByteArray(it, 0, it.size)
        }
        if (art != null) {
            cover.setImageBitmap(art)
            applyTint(Bitmap.createScaledBitmap(art, 1, 1, true).getPixel(0, 0))
        } else {
            cover.setImageDrawable(null)
            meta.artworkUri?.let { uri -> runCatching { cover.setImageURI(uri) } }
            applyTint(Glass.BASE)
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

    private fun time(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
}

/** Garis cahaya tipis di tepi atas yang memudar ke bawah. */
private class TopHighlight(private val radius: Float, private val width: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = width
    }

    override fun draw(canvas: Canvas) {
        val half = width / 2
        paint.shader = LinearGradient(
            0f, 0f, 0f, bounds.height() * 0.45f,
            0x59FFFFFF, Color.TRANSPARENT, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(
            half, half, bounds.width() - half, bounds.height() - half, radius, radius, paint
        )
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(filter: ColorFilter?) {
        paint.colorFilter = filter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
