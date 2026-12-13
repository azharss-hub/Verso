package com.example.music

import android.app.PendingIntent
import android.os.Build
import android.content.res.ColorStateList
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlin.math.abs
import kotlin.math.sin

class WidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val store = PlaybackStore(context)
        render(context, store.lastTitle, store.lastArtist, false, null)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        id: Int,
        options: Bundle
    ) {
        val last = state
        if (last != null) {
            render(context, last.title, last.artist, last.playing, last.art)
        } else {
            onUpdate(context, manager, intArrayOf(id))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action
        if (action != PLAY && action != NEXT && action != PREVIOUS) return
        val pending = goAsync()
        val app = context.applicationContext
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener({
            runCatching {
                val player = future.get()
                when (action) {
                    NEXT -> player.seekToNext()
                    PREVIOUS -> player.seekToPrevious()
                    else -> if (player.isPlaying) {
                        player.pause()
                    } else {
                        if (player.playbackState == Player.STATE_IDLE) player.prepare()
                        player.play()
                    }
                }
            }
            // Give the service time to start before disconnecting.
            Handler(Looper.getMainLooper()).postDelayed({
                MediaController.releaseFuture(future)
                pending.finish()
            }, 3000)
        }, ContextCompat.getMainExecutor(app))
    }

    companion object {
        private const val PLAY = "com.example.music.widget.PLAY"
        private const val NEXT = "com.example.music.widget.NEXT"
        private const val PREVIOUS = "com.example.music.widget.PREVIOUS"

        private class State(
            val title: String,
            val artist: String,
            val playing: Boolean,
            val art: Bitmap?
        )

        private var state: State? = null
        // Konsentris dengan kartu: (28dp - 14dp) pada cover 88dp di bitmap 256px.
        private const val CORNER = 41f
        private const val GLASS = 0xFF24201C.toInt()

        private var position = 0L
        private var duration = 0L

        fun render(
            context: Context,
            title: String,
            artist: String,
            playing: Boolean,
            art: Bitmap?
        ) {
            state = State(title, artist, playing, art)
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, WidgetProvider::class.java))
            if (ids.isEmpty()) return

            fun action(name: String) = PendingIntent.getBroadcast(
                context,
                0,
                Intent(context, WidgetProvider::class.java).setAction(name),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            for (id in ids) {
                val views = viewsFor(context, manager, id)
                views.setTextViewText(R.id.widget_title, title)
                views.setTextViewText(R.id.widget_artist, artist)
                views.setImageViewBitmap(R.id.widget_cover, cover(art))
                views.setImageViewResource(
                    R.id.widget_play,
                    if (playing) R.drawable.ic_w_pause else R.drawable.ic_w_play
                )
                bindProgress(context, views, manager, id)
                tint(views, art)
                views.setOnClickPendingIntent(R.id.widget_previous, action(PREVIOUS))
                views.setOnClickPendingIntent(R.id.widget_play, action(PLAY))
                views.setOnClickPendingIntent(R.id.widget_next, action(NEXT))

                val openApp = PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(android.R.id.background, openApp)
                manager.updateAppWidget(id, views)
            }
        }

        /** Warna kaca mengikuti cover (Android 12+). */
        private fun tint(views: RemoteViews, art: Bitmap?) {
            if (Build.VERSION.SDK_INT < 31) return
            val accent = art?.let {
                val soft = it.copy(Bitmap.Config.ARGB_8888, false)
                Bitmap.createScaledBitmap(soft, 1, 1, true).getPixel(0, 0)
            } ?: GLASS
            val color = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(GLASS, accent, 0.28f), 0x73)
            views.setColorStateList(
                android.R.id.background,
                "setBackgroundTintList",
                ColorStateList.valueOf(color)
            )
        }

        private fun viewsFor(context: Context, manager: AppWidgetManager, id: Int): RemoteViews {
            val options = manager.getAppWidgetOptions(id)
            val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
            val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110)
            val layout = when {
                height < 110 -> R.layout.widget_lumina_small
                width < 250 -> R.layout.widget_lumina_tall
                else -> R.layout.widget_lumina
            }
            val views = RemoteViews(context.packageName, layout)
            if (layout == R.layout.widget_lumina_small) {
                views.setViewVisibility(
                    R.id.widget_cover,
                    if (width >= 220) View.VISIBLE else View.GONE
                )
            }
            return views
        }

        /** Panggil tiap detik dari PlaybackService. */
        fun updateProgress(context: Context, positionMs: Long, durationMs: Long) {
            val newDuration = durationMs.coerceAtLeast(0L)
            if (positionMs / 1000 == position / 1000 && newDuration == duration) return
            position = positionMs
            duration = newDuration
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, WidgetProvider::class.java))
            if (ids.isEmpty()) return
            for (id in ids) {
                val views = viewsFor(context, manager, id)
                bindProgress(context, views, manager, id)
                manager.partiallyUpdateAppWidget(id, views)
            }
        }

        private fun bindProgress(
            context: Context,
            views: RemoteViews,
            manager: AppWidgetManager,
            id: Int
        ) {
            val options = manager.getAppWidgetOptions(id)
            val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
            val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110)
            // Lebar bar = lebar widget dikurangi cover, label waktu, dan padding.
            val barDp = width - if (width >= 250 && height >= 110) 194 else 90
            views.setTextViewText(R.id.widget_elapsed, time(position))
            views.setTextViewText(R.id.widget_duration, time(duration))
            val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
            val density = context.resources.displayMetrics.density
            views.setImageViewBitmap(R.id.widget_progress, bar(fraction, barDp.coerceAtLeast(40), density))
        }

        private fun time(ms: Long): String {
            val s = ms / 1000
            return "%d:%02d".format(s / 60, s % 60)
        }

        private fun bar(fraction: Float, widthDp: Int, density: Float): Bitmap {
            val width = (widthDp * density).toInt()
            val height = (10 * density).toInt()
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val radius = height / 2f
            val half = 2.5f * density
            val x = width * fraction
            paint.color = 0x66FFFFFF
            canvas.drawRoundRect(0f, radius - half, width.toFloat(), radius + half, half, half, paint)
            paint.color = Color.WHITE
            canvas.drawRoundRect(0f, radius - half, x, radius + half, half, half, paint)
            return bmp
        }

        private fun cover(art: Bitmap?): Bitmap {
            val size = 256
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            if (art != null) {
                val src = if (art.config == Bitmap.Config.HARDWARE) {
                    art.copy(Bitmap.Config.ARGB_8888, false)
                } else art
                val scale = size.toFloat() / minOf(src.width, src.height)
                val matrix = Matrix()
                matrix.setScale(scale, scale)
                matrix.postTranslate((size - src.width * scale) / 2, (size - src.height * scale) / 2)
                paint.shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                    .apply { setLocalMatrix(matrix) }
                canvas.drawRoundRect(0f, 0f, 256f, 256f, CORNER, CORNER, paint)
            } else {
                paint.color = 0xFF10161A.toInt()
                canvas.drawRoundRect(0f, 0f, 256f, 256f, CORNER, CORNER, paint)
                paint.color = Color.WHITE
                paint.strokeWidth = 4f
                paint.strokeCap = Paint.Cap.ROUND
                for (i in 0..31) {
                    val x = 8f + i * 7.7f
                    val h = 4f + 36f * abs(sin(i * 0.2f))
                    canvas.drawLine(x, 128f - h, x, 128f + h, paint)
                }
            }
            return out
        }
    }
}
