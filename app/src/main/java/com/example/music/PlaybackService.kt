package com.example.music

import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

const val SLEEP_COMMAND = "com.example.music.SLEEP"

class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private lateinit var player: ExoPlayer
    private lateinit var store: PlaybackStore
    private val handler = Handler(Looper.getMainLooper())
    private val shuffleCommand = SessionCommand("com.example.music.SHUFFLE", Bundle.EMPTY)
    private val sleepCommand = SessionCommand(SLEEP_COMMAND, Bundle.EMPTY)

    private val sleepTask = Runnable {
        player.pause()
        store.sleep = 0L
    }

    private val saveTask = object : Runnable {
        override fun run() {
            if (player.isPlaying) store.saveState(player)
            handler.postDelayed(this, 5000)
        }
    }

    // Kirim posisi lagu ke widget tiap detik.
    private val widgetTick = object : Runnable {
        override fun run() {
            WidgetProvider.updateProgress(
                this@PlaybackService,
                player.currentPosition,
                player.duration
            )
            handler.postDelayed(this, 1000)
        }
    }

    private fun shuffleButton(enabled: Boolean) = CommandButton.Builder()
        .setDisplayName(if (enabled) "Acak aktif" else "Acak mati")
        .setIconResId(if (enabled) R.drawable.ic_shuffle_on else R.drawable.ic_shuffle_off)
        .setSessionCommand(shuffleCommand)
        .build()

    // minutes: 0 = off, -1 = stop at the end of this song.
    private fun setSleep(minutes: Int) {
        handler.removeCallbacks(sleepTask)
        player.pauseAtEndOfMediaItems = minutes < 0
        if (minutes > 0) handler.postDelayed(sleepTask, minutes * 60_000L)
        store.sleep = when {
            minutes > 0 -> System.currentTimeMillis() + minutes * 60_000L
            minutes < 0 -> -1L
            else -> 0L
        }
    }

    private fun refreshWidget(playing: Boolean) {
        val data = player.mediaMetadata
        val art: Bitmap? = data.artworkData?.let { bytes ->
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val options = BitmapFactory.Options().apply {
                inSampleSize = (bounds.outWidth / 200).coerceAtLeast(1)
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        }
        WidgetProvider.render(
            this,
            data.title?.toString() ?: store.lastTitle,
            data.artist?.toString() ?: store.lastArtist,
            playing,
            art
        )
    }

    override fun onCreate() {
        super.onCreate()
        store = PlaybackStore(this)
        store.sleep = 0L
        val attributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        player = ExoPlayer.Builder(this)
            .setAudioAttributes(attributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        store.restore(player)
        player.addListener(object : Player.Listener {
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                session?.setCustomLayout(ImmutableList.of(shuffleButton(shuffleModeEnabled)))
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                    setSleep(0)
                }
            }

            override fun onEvents(player: Player, events: Player.Events) {
                if (events.contains(Player.EVENT_TIMELINE_CHANGED)) store.saveQueue(player)
                store.saveState(player)
                if (events.containsAny(
                        Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_IS_PLAYING_CHANGED,
                        Player.EVENT_MEDIA_METADATA_CHANGED
                    )
                ) {
                    refreshWidget(player.isPlaying)
                }
            }
        })
        handler.postDelayed(saveTask, 5000)
        handler.post(widgetTick)
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(openApp)
            .setCustomLayout(ImmutableList.of(shuffleButton(player.shuffleModeEnabled)))
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo
                ): MediaSession.ConnectionResult {
                    val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                        .buildUpon()
                        .add(shuffleCommand)
                        .add(sleepCommand)
                        .build()
                    return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(commands)
                        .build()
                }

                override fun onCustomCommand(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    customCommand: SessionCommand,
                    args: Bundle
                ): ListenableFuture<SessionResult> {
                    when (customCommand.customAction) {
                        shuffleCommand.customAction ->
                            session.player.shuffleModeEnabled = !session.player.shuffleModeEnabled
                        SLEEP_COMMAND -> setSleep(args.getInt("minutes"))
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>
                ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
                    mediaItems.map {
                        it.buildUpon().setUri(it.requestMetadata.mediaUri).build()
                    }.toMutableList()
                )
            })
            .build()
        refreshWidget(false)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val active = session?.player ?: return
        if (!active.playWhenReady || active.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        // Ini juga menghentikan widgetTick dan saveTask.
        handler.removeCallbacksAndMessages(null)
        store.saveState(player)
        store.sleep = 0L
        refreshWidget(false)
        session?.release()
        player.release()
        session = null
        super.onDestroy()
    }
}
