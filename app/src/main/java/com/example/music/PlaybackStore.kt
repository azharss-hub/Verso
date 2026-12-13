package com.example.music

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import org.json.JSONArray
import org.json.JSONObject

fun buildMediaItem(
    id: String,
    uri: Uri,
    title: String,
    artist: String,
    album: String
): MediaItem = MediaItem.Builder()
    .setMediaId(id)
    .setUri(uri)
    .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .build()
    )
    .build()

// Remembers the queue, the last position, and the sleep timer.
class PlaybackStore(context: Context) {
    private val prefs = context.getSharedPreferences("playback", Context.MODE_PRIVATE)

    // 0 = off, -1 = end of song, otherwise the time (ms) when music stops.
    var sleep: Long
        get() = prefs.getLong("sleep", 0L)
        set(value) {
            prefs.edit().putLong("sleep", value).apply()
        }

    val lastTitle: String get() = lastItem()?.optString("title") ?: "Verso"
    val lastArtist: String get() = lastItem()?.optString("artist") ?: "Belum ada lagu"

    private fun queue() = JSONArray(prefs.getString("queue", "[]"))

    private fun lastItem(): JSONObject? = queue().optJSONObject(prefs.getInt("index", 0))

    fun saveQueue(player: Player) {
        if (player.mediaItemCount == 0) return
        val array = JSONArray()
        for (i in 0 until player.mediaItemCount) {
            val item = player.getMediaItemAt(i)
            val data = item.mediaMetadata
            array.put(
                JSONObject()
                    .put("id", item.mediaId)
                    .put("title", data.title?.toString() ?: "")
                    .put("artist", data.artist?.toString() ?: "")
                    .put("album", data.albumTitle?.toString() ?: "")
            )
        }
        prefs.edit().putString("queue", array.toString()).apply()
    }

    fun saveState(player: Player) {
        if (player.mediaItemCount == 0) return
        prefs.edit()
            .putInt("index", player.currentMediaItemIndex)
            .putLong("position", player.currentPosition)
            .putBoolean("shuffle", player.shuffleModeEnabled)
            .putInt("repeat", player.repeatMode)
            .apply()
    }

    fun restore(player: Player) {
        runCatching {
            player.shuffleModeEnabled = prefs.getBoolean("shuffle", false)
            player.repeatMode = prefs.getInt("repeat", Player.REPEAT_MODE_OFF)
            val array = queue()
            if (array.length() == 0) return
            val items = List(array.length()) { i ->
                val saved = array.getJSONObject(i)
                val id = saved.getString("id")
                buildMediaItem(
                    id,
                    ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id.toLong()
                    ),
                    saved.getString("title"),
                    saved.getString("artist"),
                    saved.getString("album")
                )
            }
            player.setMediaItems(
                items,
                prefs.getInt("index", 0).coerceIn(0, items.lastIndex),
                prefs.getLong("position", 0L)
            )
            player.prepare()
        }
    }
}
