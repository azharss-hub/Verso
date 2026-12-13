package com.example.music

import android.app.Application
import android.content.ComponentName
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.os.Bundle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.example.music.ui.moved
import com.example.music.ui.clearArtworkCache
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class QueueEntry(val index: Int, val item: MediaItem)

class PlayerViewModel(app: Application) : AndroidViewModel(app) {
    private val store = PlaylistStore(app)

    private val playback = PlaybackStore(app)

    private var allSongs by mutableStateOf<List<Song>>(emptyList())
    var selectedFolders by mutableStateOf(store.loadFolders())
        private set
    val settings = AppSettings(app)
    val stats = ListenStats(app)
    var notice by mutableStateOf<String?>(null)
        private set
    val songs by derivedStateOf {
        val hidden = settings.hidden
        val shown = allSongs.filter {
            it.id !in hidden && (selectedFolders.isEmpty() || it.folder in selectedFolders)
        }
        when (settings.sort) {
            1 -> shown.sortedBy { it.artist.lowercase() }
            2 -> shown.sortedByDescending { it.added }
            else -> shown
        }
    }
    val totalSongs: Int get() = allSongs.size
    val hiddenSongs: List<Song> get() = allSongs.filter { it.id in settings.hidden }
    // Every folder that has music, with its number of songs.
    val folders by derivedStateOf {
        val counts = allSongs.groupingBy { it.folder }.eachCount()
        (counts.keys + selectedFolders).sorted().map { it to (counts[it] ?: 0) }
    }
    var lockLyrics by mutableStateOf(store.loadFlag("lockLyrics", true))
        private set
    var keepScreenOn by mutableStateOf(store.loadFlag("keepScreenOn", false))
        private set
    var sleep by mutableLongStateOf(0L)
        private set
    var favorites by mutableStateOf(store.loadFavorites())
        private set
    var playlists by mutableStateOf(store.loadPlaylists())
        private set
    var current by mutableStateOf<MediaItem?>(null)
        private set
    var queue by mutableStateOf<List<QueueEntry>>(emptyList())
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var shuffle by mutableStateOf(false)
        private set
    var repeatMode by mutableStateOf(Player.REPEAT_MODE_OFF)
        private set
    var position by mutableLongStateOf(0L)
        private set
    var duration by mutableLongStateOf(0L)
        private set

    private var controller: MediaController? = null
    private val future = MediaController.Builder(
        app, SessionToken(app, ComponentName(app, PlaybackService::class.java))
    ).buildAsync()

    init {
        future.addListener({
            val player = runCatching { future.get() }.getOrNull()
            if (player != null) {
                controller = player
                player.addListener(object : Player.Listener {
                    override fun onEvents(player: Player, events: Player.Events) {
                        update(player)
                        if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                            player.currentMediaItem?.mediaId?.toLongOrNull()
                                ?.let {
                                    settings.pushRecent(it)
                                    stats.countPlay(it)
                                }
                        }
                        if (events.containsAny(
                                Player.EVENT_TIMELINE_CHANGED,
                                Player.EVENT_MEDIA_ITEM_TRANSITION,
                                Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED
                            )
                        ) {
                            queue = playOrder(player)
                        }
                    }
                })
                update(player)
                queue = playOrder(player)
            }
        }, ContextCompat.getMainExecutor(app))

        viewModelScope.launch {
            while (true) {
                controller?.let { updateTime(it) }
                sleep = playback.sleep
                delay(200)
            }
        }
    }

    private fun update(player: Player) {
        current = player.currentMediaItem
        isPlaying = player.isPlaying
        shuffle = player.shuffleModeEnabled
        repeatMode = player.repeatMode
        updateTime(player)
    }

    private fun updateTime(player: Player) {
        position = player.currentPosition.coerceAtLeast(0L)
        duration = player.duration.coerceAtLeast(0L)
    }

    // The current song first, then what plays after it (follows shuffle order).
    private fun playOrder(player: Player): List<QueueEntry> {
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return emptyList()
        val result = mutableListOf<QueueEntry>()
        var index = player.currentMediaItemIndex
        while (index != C.INDEX_UNSET && result.size < player.mediaItemCount) {
            result += QueueEntry(index, player.getMediaItemAt(index))
            index = timeline.getNextWindowIndex(
                index, Player.REPEAT_MODE_OFF, player.shuffleModeEnabled
            )
        }
        return result
    }

    fun loadSongs(announce: Boolean = false) {
        viewModelScope.launch {
            allSongs = withContext(Dispatchers.IO) {
                MusicLibrary.load(getApplication<Application>())
            }
            if (announce) notice = "Ditemukan ${allSongs.size} lagu"
        }
    }

    fun songById(id: Long?): Song? = allSongs.find { it.id == id }

    fun hideSong(id: Long) = settings.hide(id)

    fun showSong(id: Long) = settings.show(id)

    fun dismissNotice() {
        notice = null
    }

    fun clearCache() {
        clearArtworkCache()
        notice = "Cache cover dihapus"
    }

    fun resetSettings() {
        settings.reset()
        updateLockLyrics(true)
        updateKeepScreenOn(false)
        notice = "Setelan dikembalikan"
    }

    // Playlist covers and the lyrics folder are not part of the backup.
    fun backup(uri: Uri) {
        viewModelScope.launch {
            val lists = JSONArray()
            playlists.forEach {
                lists.put(
                    JSONObject()
                        .put("id", it.id)
                        .put("name", it.name)
                        .put("songs", JSONArray(it.songIds))
                )
            }
            val json = JSONObject()
                .put("app", "Verso")
                .put("version", 1)
                .put("favorites", JSONArray(favorites.toList()))
                .put("folders", JSONArray(selectedFolders.toList()))
                .put("playlists", lists)
                .put("settings", settings.toJson())
                .put("lockLyrics", lockLyrics)
                .put("keepScreenOn", keepScreenOn)
            notice = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!
                        .use { it.write(json.toString(2).toByteArray()) }
                    "Backup tersimpan"
                }.getOrElse { "Backup gagal" }
            }
        }
    }

    fun restore(uri: Uri) {
        viewModelScope.launch {
            val json = withContext(Dispatchers.IO) {
                runCatching {
                    val text = getApplication<Application>().contentResolver
                        .openInputStream(uri)!!.use { it.readBytes().decodeToString() }
                    JSONObject(text)
                }.getOrNull()
            }
            if (json == null || json.optString("app") !in listOf("Verso", "Lumina")) { // backup lama tetap bisa dipulihkan
                notice = "File backup tidak valid"
                return@launch
            }
            notice = runCatching {
                val fav = json.getJSONArray("favorites")
                favorites = List(fav.length()) { fav.getLong(it) }.toSet()
                store.saveFavorites(favorites)

                val folderList = json.getJSONArray("folders")
                selectedFolders = List(folderList.length()) { folderList.getString(it) }.toSet()
                store.saveFolders(selectedFolders)

                val array = json.getJSONArray("playlists")
                savePlaylists(List(array.length()) { i ->
                    val item = array.getJSONObject(i)
                    val ids = item.getJSONArray("songs")
                    val id = item.getLong("id")
                    Playlist(
                        id = id,
                        name = item.getString("name"),
                        songIds = List(ids.length()) { ids.getLong(it) },
                        image = playlists.find { it.id == id }?.image
                    )
                })

                json.optJSONObject("settings")?.let { settings.load(it) }
                updateLockLyrics(json.optBoolean("lockLyrics", true))
                updateKeepScreenOn(json.optBoolean("keepScreenOn", false))
                "Data dipulihkan"
            }.getOrElse { "Restore gagal" }
        }
    }

    fun favoriteSongs() = songs.filter { it.id in favorites }

    // Counts one second of listening time for the current song while it plays.
    init {
        viewModelScope.launch {
            while (true) {
                delay(1000)
                if (isPlaying) {
                    current?.mediaId?.toLongOrNull()?.let { stats.tick(it, 1000L) }
                } else {
                    stats.flush()
                }
            }
        }
    }

    fun recentSongs() = settings.recent.mapNotNull { id -> songs.find { it.id == id } }

    fun songsIn(playlist: Playlist): List<Song> {
        val byId = songs.associateBy { it.id }
        return playlist.songIds.mapNotNull { byId[it] }
    }

    fun toggleFavorite(id: Long) {
        favorites = if (id in favorites) favorites - id else favorites + id
        store.saveFavorites(favorites)
    }

    fun createPlaylist(name: String, firstSong: Long? = null) {
        val playlist = Playlist(System.currentTimeMillis(), name.trim(), listOfNotNull(firstSong))
        savePlaylists(playlists + playlist)
    }

    fun addToPlaylist(playlistId: Long, songId: Long) {
        savePlaylists(playlists.map {
            if (it.id == playlistId && songId !in it.songIds) {
                it.copy(songIds = it.songIds + songId)
            } else it
        })
    }

    fun removeFromPlaylist(playlistId: Long, songId: Long) {
        savePlaylists(playlists.map {
            if (it.id == playlistId) it.copy(songIds = it.songIds - songId) else it
        })
    }

    fun deletePlaylist(playlistId: Long) {
        playlists.find { it.id == playlistId }?.image?.let { File(it).delete() }
        savePlaylists(playlists.filter { it.id != playlistId })
    }

    fun setPlaylistImage(playlistId: Long, uri: Uri) {
        viewModelScope.launch {
            val path = withContext(Dispatchers.IO) {
                savePlaylistImage(getApplication<Application>(), playlistId, uri)
            } ?: return@launch
            playlists.find { it.id == playlistId }?.image?.let { File(it).delete() }
            savePlaylists(playlists.map {
                if (it.id == playlistId) it.copy(image = path) else it
            })
        }
    }

    fun reorderPlaylist(playlistId: Long, from: Int, to: Int) {
        val playlist = playlists.find { it.id == playlistId } ?: return
        val visible = songsIn(playlist).map { it.id }
        val hidden = playlist.songIds.filter { it !in visible }
        val updated = visible.moved(from, to) + hidden
        savePlaylists(playlists.map {
            if (it.id == playlistId) it.copy(songIds = updated) else it
        })
    }

    // Adds every music folder that lives inside the folder picked in the system picker.
    fun addFolderFromTree(tree: Uri) {
        val rel = runCatching {
            DocumentsContract.getTreeDocumentId(tree).substringAfter(':', "").trim('/')
        }.getOrDefault("")
        val all = allSongs.map { it.folder }.distinct()
        val matches = if (rel.isEmpty()) all else all.filter {
            val f = it.trimEnd('/')
            f.endsWith("/$rel") || f.contains("/$rel/")
        }
        if (matches.isEmpty()) {
            notice = "Belum ada lagu di folder itu. Coba Scan ulang musik di Tentang."
            return
        }
        selectedFolders = selectedFolders + matches
        store.saveFolders(selectedFolders)
        notice = "${matches.size} folder ditambahkan"
    }

    fun clearFolders() {
        selectedFolders = emptySet()
        store.saveFolders(selectedFolders)
    }

    // Android 11+: the system asks the person to confirm before files are deleted.
    fun deleteRequest(list: List<Song>): IntentSender? {
        if (Build.VERSION.SDK_INT < 30 || list.isEmpty()) return null
        return runCatching {
            MediaStore.createDeleteRequest(
                getApplication<Application>().contentResolver, list.map { it.uri }
            ).intentSender
        }.getOrNull()
    }

    // Android 10 and older: delete directly when the system allows it.
    fun deleteDirect(list: List<Song>) {
        val resolver = getApplication<Application>().contentResolver
        var failed = 0
        list.forEach { song ->
            val ok = runCatching { resolver.delete(song.uri, null, null) > 0 }.getOrDefault(false)
            if (!ok) failed++
        }
        loadSongs()
        notice = if (failed == 0) "${list.size} lagu dihapus" else "$failed lagu gagal dihapus"
    }

    fun afterDelete(count: Int) {
        loadSongs()
        notice = "$count lagu dihapus"
    }

    fun playNextAll(list: List<Song>) {
        if (list.isEmpty()) return
        if ((controller?.mediaItemCount ?: 0) == 0) play(list, 0)
        else list.asReversed().forEach { playNext(it) }
    }

    fun addAllToQueue(list: List<Song>) {
        if (list.isEmpty()) return
        if ((controller?.mediaItemCount ?: 0) == 0) play(list, 0)
        else list.forEach { addToQueue(it) }
    }

    fun hideAll(list: List<Song>) = list.forEach { settings.hide(it.id) }

    fun addAllToPlaylist(playlistId: Long, list: List<Song>) {
        savePlaylists(playlists.map { p ->
            if (p.id == playlistId) p.copy(songIds = p.songIds + list.map { it.id }.filter { it !in p.songIds })
            else p
        })
    }

    fun createPlaylistWith(name: String, list: List<Song>) {
        savePlaylists(playlists + Playlist(System.currentTimeMillis(), name.trim(), list.map { it.id }))
    }

    fun toggleFolder(folder: String) {
        selectedFolders =
            if (folder in selectedFolders) selectedFolders - folder else selectedFolders + folder
        store.saveFolders(selectedFolders)
    }

    fun updateLockLyrics(value: Boolean) {
        lockLyrics = value
        store.saveFlag("lockLyrics", value)
    }

    fun updateKeepScreenOn(value: Boolean) {
        keepScreenOn = value
        store.saveFlag("keepScreenOn", value)
    }

    fun startSleep(minutes: Int) {
        controller?.sendCustomCommand(
            SessionCommand(SLEEP_COMMAND, Bundle.EMPTY),
            Bundle().apply { putInt("minutes", minutes) }
        )
    }

    fun moveInQueue(from: Int, to: Int) {
        controller?.moveMediaItem(from, to)
    }

    private fun savePlaylists(updated: List<Playlist>) {
        playlists = updated
        store.savePlaylists(updated)
    }

    private fun toMediaItem(song: Song) = buildMediaItem(
        song.id.toString(), song.uri, song.title, song.artist, song.album
    )

    fun play(list: List<Song>, index: Int) {
        val player = controller ?: return
        player.setMediaItems(list.map { toMediaItem(it) }, index, 0L)
        player.prepare()
        player.play()
    }

    fun playInOrder(list: List<Song>) {
        val player = controller ?: return
        if (list.isEmpty()) return
        player.shuffleModeEnabled = false
        play(list, 0)
    }

    fun playShuffled(list: List<Song>) {
        val player = controller ?: return
        if (list.isEmpty()) return
        player.shuffleModeEnabled = true
        play(list, list.indices.random())
    }

    fun playNext(song: Song) {
        val player = controller ?: return
        if (player.mediaItemCount == 0) {
            play(listOf(song), 0)
        } else {
            player.addMediaItem(player.currentMediaItemIndex + 1, toMediaItem(song))
        }
    }

    fun addToQueue(song: Song) {
        val player = controller ?: return
        if (player.mediaItemCount == 0) {
            play(listOf(song), 0)
        } else {
            player.addMediaItem(toMediaItem(song))
        }
    }

    fun jumpTo(index: Int) {
        val player = controller ?: return
        player.seekTo(index, 0L)
        player.play()
    }

    fun removeFromQueue(index: Int) {
        controller?.removeMediaItem(index)
    }

    fun togglePlay() {
        val player = controller ?: return
        if (player.isPlaying) player.pause() else player.play()
    }

    fun toggleShuffle() {
        val player = controller ?: return
        player.shuffleModeEnabled = !player.shuffleModeEnabled
    }

    fun cycleRepeat() {
        val player = controller ?: return
        player.repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun seekTo(target: Long) {
        controller?.seekTo(target)
        position = target
    }

    fun next() {
        controller?.seekToNext()
    }

    fun previous() {
        controller?.seekToPrevious()
    }

    override fun onCleared() {
        MediaController.releaseFuture(future)
    }
}
