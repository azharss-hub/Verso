package com.example.music.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.music.PlayerViewModel
import com.example.music.Playlist
import com.example.music.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val libTabs = listOf("Playlist" to 4, "Favorit" to 3, "Artis" to 2, "Album" to 1)

@Composable
fun LibraryScreen(viewModel: PlayerViewModel, granted: Boolean, onAskPermission: () -> Unit) {
    val settings = viewModel.settings
    CompositionLocalProvider(LocalLook provides Look(settings.theme, settings.glass)) {
        ProvideTextStyle(LocalTextStyle.current.copy(fontFamily = VersoFont)) {
            LibraryContent(viewModel, granted, onAskPermission)
        }
    }
}

@Composable
private fun LibraryContent(viewModel: PlayerViewModel, granted: Boolean, onAskPermission: () -> Unit) {
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf(0) }
    var tab by rememberSaveable { mutableStateOf(4) }
    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showStats by rememberSaveable { mutableStateOf(false) }
    var openLyrics by remember { mutableStateOf(false) }
    var arranging by remember { mutableStateOf(false) }
    var menuSong by remember { mutableStateOf<Song?>(null) }
    val openPlaylist =
        if (page == 3 && tab == 4) viewModel.playlists.find { it.id.toString() == openKey } else null
    val cover = rememberArtwork(viewModel.current?.let { songUri(it.mediaId) }, 800)
    val background = rememberCoverBrush(cover)
    val onMore: (Song) -> Unit = { menuSong = it }
    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = openKey?.toLongOrNull()
        if (uri != null && target != null) viewModel.setPlaylistImage(target, uri)
    }

    BackHandler(enabled = page != 0) { page = 0 }
    BackHandler(enabled = page == 3 && openKey != null) {
        openKey = null
        arranging = false
    }
    BackHandler(enabled = page == 1 && query.isNotEmpty()) { query = "" }

    Box(Modifier.fillMaxSize()) {
        GlassBackground(cover, background)
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = page,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
                    label = "page"
                ) { current ->
                    when (current) {
                        0 -> HomePage(
                            viewModel, granted, onAskPermission, onMore,
                            onSettings = { showSettings = true },
                            onStats = { showStats = true }
                        )
                        1 -> SearchPage(viewModel, query, { query = it }, onMore)
                        2 -> Column(Modifier.fillMaxSize()) {
                            PageTitle("Lagu") { TopButtons({ showStats = true }, { showSettings = true }) }
                            Box(Modifier.weight(1f).fillMaxWidth()) {
                                if (granted) {
                                    SongList(viewModel, viewModel.songs, "Belum ada lagu", onMore)
                                } else {
                                    Button(
                                        onClick = onAskPermission,
                                        modifier = Modifier.align(Alignment.Center)
                                    ) { Text("Izinkan akses musik") }
                                }
                            }
                        }
                        else -> Column(Modifier.fillMaxSize()) {
                            PageTitle("Pustaka") { TopButtons({ showStats = true }, { showSettings = true }) }
                            Row(
                                Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                libTabs.forEach { (label, index) ->
                                    val shape = RoundedCornerShape(50)
                                    TextButton(
                                        onClick = {
                                            tab = index
                                            openKey = null
                                            arranging = false
                                        },
                                        modifier = Modifier
                                            .padding(end = 6.dp)
                                            .then(
                                                if (tab == index) Modifier.liquidGlass(shape)
                                                else Modifier
                                            )
                                    ) { Text(label, color = Color.White) }
                                }
                            }
                            Box(
                                Modifier.weight(1f).fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                val key = openKey
                                when {
                                    !granted -> Button(onClick = onAskPermission) {
                                        Text("Izinkan akses musik")
                                    }
                                    tab == 0 -> SongList(
                                        viewModel, viewModel.songs, "Belum ada lagu", onMore
                                    )
                                    tab == 1 && key == null -> AlbumGrid(viewModel) { openKey = it }
                                    tab == 1 -> {
                                        val list = viewModel.songs
                                            .filter { it.albumId.toString() == key }
                                            .sortedBy { it.track }
                                        Detail(list.firstOrNull()?.album ?: "Album", { openKey = null }) {
                                            SongList(viewModel, list, "Album kosong", onMore)
                                        }
                                    }
                                    tab == 2 && key == null -> ArtistList(viewModel) { openKey = it }
                                    tab == 2 -> Detail(key ?: "", { openKey = null }) {
                                        SongList(
                                            viewModel,
                                            viewModel.songs.filter { it.artist == key },
                                            "Belum ada lagu",
                                            onMore
                                        )
                                    }
                                    tab == 3 -> SongList(
                                        viewModel, viewModel.favoriteSongs(), "Belum ada favorit", onMore
                                    )
                                    openPlaylist == null -> PlaylistList(viewModel) { openKey = it }
                                    else -> {
                                        var confirmDelete by remember { mutableStateOf(false) }
                                        Detail(
                                            openPlaylist.name,
                                            {
                                                openKey = null
                                                arranging = false
                                            },
                                            action = {
                                                IconButton(onClick = {
                                                    imagePicker.launch(
                                                        PickVisualMediaRequest(
                                                            ActivityResultContracts.PickVisualMedia.ImageOnly
                                                        )
                                                    )
                                                }) {
                                                    Icon(Icons.Rounded.Image, "Ganti gambar", tint = Color.White)
                                                }
                                                IconButton(onClick = { arranging = !arranging }) {
                                                    Icon(
                                                        if (arranging) Icons.Rounded.Check
                                                        else Icons.Rounded.SwapVert,
                                                        "Atur urutan",
                                                        tint = Color.White
                                                    )
                                                }
                                                IconButton(onClick = { confirmDelete = true }) {
                                                    Icon(Icons.Rounded.Delete, "Hapus playlist", tint = Color.White)
                                                }
                                            }
                                        ) {
                                            val list = viewModel.songsIn(openPlaylist)
                                            if (arranging) {
                                                ArrangeList(viewModel, openPlaylist.id, list)
                                            } else {
                                                PlaylistCover(
                                                    viewModel,
                                                    openPlaylist,
                                                    Modifier.padding(start = 20.dp, bottom = 4.dp).size(140.dp)
                                                )
                                                SongList(viewModel, list, "Playlist masih kosong", onMore)
                                            }
                                        }
                                        if (confirmDelete) {
                                            AlertDialog(
                                                onDismissRequest = { confirmDelete = false },
                                                title = { Text("Hapus ${openPlaylist.name}?") },
                                                confirmButton = {
                                                    TextButton(onClick = {
                                                        viewModel.deletePlaylist(openPlaylist.id)
                                                        openKey = null
                                                    }) { Text("Hapus") }
                                                },
                                                dismissButton = {
                                                    TextButton(onClick = { confirmDelete = false }) {
                                                        Text("Batal")
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            viewModel.current?.let { item ->
                MiniPlayer(viewModel, item.mediaMetadata.title?.toString() ?: "",
                    item.mediaMetadata.artist?.toString() ?: "", cover,
                    onLyrics = {
                        openLyrics = true
                        showPlayer = true
                    }
                ) {
                    openLyrics = false
                    showPlayer = true
                }
            }
            TabBar(page) {
                page = it
                openKey = null
                arranging = false
            }
        }
        if (showSettings) {
            SettingsScreen(viewModel, background, onClose = { showSettings = false })
        }
        if (showStats) {
            StatsScreen(viewModel, background, onClose = { showStats = false })
        }
        AnimatedVisibility(
            visible = showPlayer && viewModel.current != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it }
        ) {
            PlayerScreen(
                viewModel, cover, background, onMore,
                startInLyrics = openLyrics,
                onAlbum = {
                    showPlayer = false
                    page = 3
                    tab = 1
                    openKey = it.albumId.toString()
                },
                onArtist = {
                    showPlayer = false
                    page = 3
                    tab = 2
                    openKey = it.artist
                },
                onClose = { showPlayer = false }
            )
        }
        menuSong?.let { song ->
            SongMenu(
                viewModel,
                song,
                playlist = if (!showPlayer && page == 3) openPlaylist else null,
                onDismiss = { menuSong = null }
            )
        }
    }
}

@Composable
private fun PageTitle(text: String, action: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            color = Color.White,
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        action()
        Spacer(Modifier.width(8.dp))
    }
}

@Composable
private fun TopButtons(onStats: () -> Unit, onSettings: () -> Unit) {
    RoundButton(Icons.Rounded.BarChart, "Statistik", onStats)
    Spacer(Modifier.width(10.dp))
    RoundButton(Icons.Rounded.Settings, "Setelan", onSettings)
}

@Composable
private fun SectionTitle(text: String, onClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 28.dp, bottom = 10.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        Icon(
            Icons.Rounded.ChevronRight,
            null,
            tint = Color.White.copy(alpha = 0.5f),
            modifier = Modifier.size(26.dp)
        )
    }
}

@Composable
private fun HomePage(
    viewModel: PlayerViewModel,
    granted: Boolean,
    onAskPermission: () -> Unit,
    onMore: (Song) -> Unit,
    onSettings: () -> Unit,
    onStats: () -> Unit
) {
    var open by rememberSaveable { mutableStateOf(-1) }
    BackHandler(enabled = open >= 0) { open = -1 }
    val songs = viewModel.songs

    if (open >= 0) {
        val title = listOf("Riwayat", "Baru ditambahkan", "Terbanyak diputar")[open]
        val list = when (open) {
            0 -> viewModel.recentSongs()
            1 -> songs.sortedByDescending { it.added }
            else -> songs
                .filter { (viewModel.stats.songPlays[it.id.toString()] ?: 0L) > 0L }
                .sortedByDescending { viewModel.stats.songPlays[it.id.toString()] ?: 0L }
        }
        Column(Modifier.fillMaxSize()) {
            Detail(title, { open = -1 }) {
                SongList(viewModel, list, "Belum ada data", onMore)
            }
        }
        return
    }

    var seed by rememberSaveable { mutableStateOf(0) }
    val picks = remember(songs.size, seed) {
        songs.shuffled(java.util.Random(seed.toLong() + 7)).take(6)
    }
    val artists = remember(songs.size) {
        songs.groupBy { it.artist }.entries.sortedByDescending { it.value.size }.take(10)
    }
    val favorites = viewModel.favoriteSongs()
    val hour = java.time.LocalTime.now().hour
    val greeting = when {
        hour < 11 -> "Selamat pagi,"
        hour < 15 -> "Selamat siang,"
        hour < 18 -> "Selamat sore,"
        else -> "Selamat malam,"
    }
    val tileColors = listOf(Color(0xFF6B2D2A), Color(0xFF7A4A1E), Color(0xFF2F4A5A), Color(0xFF3C2F5A))

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Avatar(44.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(greeting, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
                    Text(
                        Profile.name.ifBlank { "Verso" },
                        color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                RoundButton(Icons.Rounded.BarChart, "Statistik", onStats)
                Spacer(Modifier.width(10.dp))
                RoundButton(Icons.Rounded.Settings, "Setelan", onSettings)
            }
        }
        if (!granted) {
            item {
                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                    Button(onClick = onAskPermission) { Text("Izinkan akses musik") }
                }
            }
        } else if (songs.isEmpty()) {
            item { Text("Belum ada lagu", color = Color.White, modifier = Modifier.padding(20.dp)) }
        } else {
            item {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Chip(Icons.Rounded.History, "Riwayat") { open = 0 }
                    Chip(Icons.Rounded.NoteAdd, "Baru ditambahkan") { open = 1 }
                    Chip(Icons.Rounded.TrendingUp, "Terbanyak diputar") { open = 2 }
                    Chip(Icons.Rounded.Shuffle, "Acak") { viewModel.playShuffled(songs) }
                }
            }
            item {
                SectionTitle("Top Picks untuk Anda") { seed++ }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Box(
                            Modifier
                                .size(width = 140.dp, height = 180.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFFFF8A5C), Color(0xFFE8368F), Color(0xFF4B2A9E))
                                    )
                                )
                                .clickable { viewModel.playShuffled(picks) }
                                .padding(14.dp)
                        ) {
                            Text(
                                "Mix\nBaru",
                                color = Color.White,
                                fontSize = 30.sp,
                                lineHeight = 34.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Dibuat untuk Anda",
                                color = Color.White,
                                fontSize = 10.sp,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.22f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    itemsIndexed(picks, key = { _, song -> song.id }) { index, song ->
                        Box(
                            Modifier
                                .size(width = 140.dp, height = 180.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { viewModel.play(picks, index) }
                        ) {
                            Artwork(
                                rememberArtwork(song.uri, 500),
                                Modifier.fillMaxSize(),
                                corner = 18.dp
                            )
                            Column(
                                Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .background(Color.Black.copy(alpha = 0.45f))
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    song.title,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    song.artist,
                                    color = Color.White.copy(alpha = 0.65f),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
            item {
                SectionTitle("Artis Favorit")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(artists, key = { it.key }) { entry ->
                        Column(
                            Modifier.width(128.dp).clickable { viewModel.playInOrder(entry.value) },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Artwork(
                                rememberArtwork(entry.value.first().uri, 400),
                                Modifier.size(128.dp),
                                corner = 64.dp
                            )
                            Text(
                                entry.key,
                                color = Color.White,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                    }
                }
            }
            if (favorites.isNotEmpty() || viewModel.playlists.isNotEmpty()) {
                item {
                    SectionTitle("Favorit")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (favorites.isNotEmpty()) {
                            item {
                                Row(
                                    Modifier
                                        .width(240.dp)
                                        .clickable { viewModel.play(favorites, 0) },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Artwork(
                                        rememberArtwork(favorites.first().uri, 300),
                                        Modifier.size(104.dp),
                                        corner = 12.dp
                                    )
                                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                        Text(
                                            favorites.first().title,
                                            color = Color.White,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            favorites.first().artist,
                                            color = Color.White.copy(alpha = 0.6f),
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                        itemsIndexed(viewModel.playlists, key = { _, p -> p.id }) { index, playlist ->
                            Box(
                                Modifier
                                    .size(104.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                tileColors[index % tileColors.size],
                                                Color(0xFF1C1C1E)
                                            )
                                        )
                                    )
                                    .clickable { viewModel.playInOrder(viewModel.songsIn(playlist)) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    playlist.name,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(38.dp).liquidGlass(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun Chip(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .height(34.dp)
            .liquidGlass(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
        Text(
            label,
            color = Color.White,
            fontSize = 13.sp,
            maxLines = 1,
            modifier = Modifier.padding(start = 7.dp)
        )
    }
}

@Composable
private fun CoverRow(title: String, list: List<Song>, viewModel: PlayerViewModel) {
    if (list.isEmpty()) return
    Column(Modifier.padding(top = 16.dp)) {
        Text(
            title,
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            itemsIndexed(list, key = { _, song -> song.id }) { index, song ->
                Column(
                    Modifier
                        .width(144.dp)
                        .clickable { viewModel.play(list, index) }
                ) {
                    Artwork(
                        rememberArtwork(song.uri, 400),
                        Modifier.size(144.dp),
                        corner = 16.dp
                    )
                    Column(Modifier.padding(top = 8.dp)) {
                        SongText(song.title, song.artist)
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchPage(
    viewModel: PlayerViewModel,
    query: String,
    onQuery: (String) -> Unit,
    onMore: (Song) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        PageTitle("Cari")
        TextField(
            value = query,
            onValueChange = onQuery,
            placeholder = { Text("Lagu, artis, album") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQuery("") }) {
                        Icon(Icons.Rounded.Close, "Hapus pencarian")
                    }
                }
            },
            singleLine = true,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .liquidGlass(RoundedCornerShape(24.dp))
        )
        val term = query.trim()
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (term.isEmpty()) {
                Text(
                    "Cari dari semua lagumu",
                    color = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                val found = viewModel.songs.filter {
                    it.title.contains(term, ignoreCase = true) ||
                        it.artist.contains(term, ignoreCase = true) ||
                        it.album.contains(term, ignoreCase = true)
                }
                SongList(viewModel, found, "Tidak ketemu", onMore)
            }
        }
    }
}

@Composable
private fun MiniPlayer(
    viewModel: PlayerViewModel,
    title: String,
    artist: String,
    cover: Bitmap?,
    onLyrics: () -> Unit,
    onOpen: () -> Unit
) {
    val progress = if (viewModel.duration > 0) {
        (viewModel.position.toFloat() / viewModel.duration).coerceIn(0f, 1f)
    } else {
        0f
    }
    Column(
        Modifier
            .padding(start = 12.dp, end = 12.dp, top = 8.dp)
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(20.dp))
            .clickable { onOpen() }
    ) {
        Row(
            Modifier.padding(start = 10.dp, top = 8.dp, bottom = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Artwork(cover, Modifier.size(44.dp), corner = 10.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(
                    title,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    artist,
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onLyrics) {
                Icon(
                    Icons.Rounded.Lyrics,
                    "Lirik",
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(24.dp)
                )
            }
            IconButton(onClick = viewModel::togglePlay) {
                Icon(
                    if (viewModel.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    "Putar atau jeda",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
            IconButton(onClick = viewModel::next) {
                Icon(
                    Icons.Rounded.FastForward,
                    "Berikutnya",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth(progress)
                .height(2.dp)
                .background(Color.White.copy(alpha = 0.7f))
        )
    }
}

private class TabItem(val label: String, val icon: ImageVector)

private val bottomTabs = listOf(
    TabItem("Beranda", Icons.Rounded.Home),
    TabItem("Cari", Icons.Rounded.Search),
    TabItem("Lagu", Icons.Rounded.MusicNote),
    TabItem("Pustaka", Icons.Rounded.LibraryMusic)
)

@Composable
private fun TabBar(selected: Int, onSelect: (Int) -> Unit) {
    Box(
        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier
                .padding(horizontal = 12.dp)
                .fillMaxWidth()
                .liquidGlass(CircleShape)
                .padding(4.dp)
        ) {
            bottomTabs.forEachIndexed { index, item ->
                val on = index == selected
                val glow by animateFloatAsState(if (on) 0.24f else 0f, tween(250), label = "glow")
                val pop by animateFloatAsState(
                    if (on) 1.15f else 1f,
                    spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "pop"
                )
                val tint by animateColorAsState(
                    if (on) Color.White else Color.White.copy(alpha = 0.6f),
                    tween(250),
                    label = "tint"
                )
                val grow by animateFloatAsState(if (on) 1.7f else 1f, tween(300), label = "grow")
                Box(
                    Modifier
                        .weight(grow)
                        .height(44.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = glow))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(index) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        item.icon,
                        item.label,
                        tint = tint,
                        modifier = Modifier.size(24.dp).graphicsLayer {
                            scaleX = pop
                            scaleY = pop
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun Detail(
    title: String,
    onBack: () -> Unit,
    action: @Composable () -> Unit = {},
    content: @Composable () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBackIosNew, "Kembali", tint = Color.White)
            }
            Text(
                title,
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            action()
        }
        content()
    }
}

@Composable
private fun AlbumGrid(viewModel: PlayerViewModel, onOpen: (String) -> Unit) {
    val albums = remember(viewModel.songs) {
        viewModel.songs.groupBy { it.albumId }.values
            .sortedBy { it.first().album.lowercase() }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(albums, key = { it.first().albumId }) { list ->
            val first = list.first()
            Column(Modifier.clickable { onOpen(first.albumId.toString()) }) {
                Artwork(
                    rememberArtwork(first.uri, 400),
                    Modifier.fillMaxWidth().aspectRatio(1f),
                    corner = 16.dp
                )
                SongText(first.album, first.artist)
            }
        }
    }
}

@Composable
private fun ArtistList(viewModel: PlayerViewModel, onOpen: (String) -> Unit) {
    val artists = remember(viewModel.songs) {
        viewModel.songs.groupBy { it.artist }.toList().sortedBy { it.first.lowercase() }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(artists, key = { it.first }) { (artist, list) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(artist) }
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Artwork(rememberArtwork(list.first().uri, 160), Modifier.size(56.dp), corner = 28.dp)
                Column(Modifier.padding(start = 14.dp)) {
                    SongText(artist, "${list.size} lagu")
                }
            }
        }
    }
}

@Composable
private fun PlaylistList(viewModel: PlayerViewModel, onOpen: (String) -> Unit) {
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            GlassButton(
                Icons.Rounded.Add,
                "Playlist baru",
                Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            ) { creating = true }
        }
        items(viewModel.playlists, key = { it.id }) { playlist ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(playlist.id.toString()) }
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlaylistCover(viewModel, playlist, Modifier.size(60.dp))
                Column(Modifier.padding(start = 14.dp)) {
                    SongText(playlist.name, "${playlist.songIds.size} lagu")
                }
            }
        }
    }
    if (creating) {
        AlertDialog(
            onDismissRequest = { creating = false },
            title = { Text("Playlist baru") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        viewModel.createPlaylist(name)
                        name = ""
                        creating = false
                    }
                ) { Text("Buat") }
            },
            dismissButton = { TextButton(onClick = { creating = false }) { Text("Batal") } }
        )
    }
}

// The custom picture if there is one, otherwise the first song's cover.
@Composable
private fun PlaylistCover(viewModel: PlayerViewModel, playlist: Playlist, modifier: Modifier) {
    val custom = rememberImageFile(playlist.image)
    val first = rememberArtwork(viewModel.songsIn(playlist).firstOrNull()?.uri, 400)
    Artwork(if (playlist.image != null) custom else first, modifier, corner = 14.dp)
}

@Composable
private fun ArrangeList(viewModel: PlayerViewModel, playlistId: Long, songs: List<Song>) {
    ReorderList(
        items = songs,
        keyOf = { it.id },
        onMove = { from, to -> viewModel.reorderPlaylist(playlistId, from, to) }
    ) { song, _, handle ->
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Artwork(rememberArtwork(song.uri, 160), Modifier.size(48.dp))
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                SongText(song.title, song.artist)
            }
            Icon(
                Icons.Rounded.DragHandle,
                "Geser",
                tint = Color.White,
                modifier = handle.size(44.dp).padding(10.dp)
            )
        }
    }
}

@Composable
private fun rememberImageFile(path: String?): Bitmap? {
    val bitmap by produceState<Bitmap?>(null, path) {
        value = withContext(Dispatchers.IO) { path?.let { BitmapFactory.decodeFile(it) } }
    }
    return bitmap
}
