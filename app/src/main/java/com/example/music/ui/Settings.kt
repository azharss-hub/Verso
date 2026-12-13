package com.example.music.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.music.CrashLog
import com.example.music.PlayerViewModel
import kotlin.math.roundToInt

private val pageTitles = listOf(
    "Setelan", "Lagu disembunyikan", "Tampilan", "Musik dan Perpustakaan", "Lirik", "Data", "Tentang"
)
private val themeNames = listOf(
    "Warna cover", "AMOLED hitam", "Abu gelap", "Gradien terang", "Gradien hitam",
    "Minimalis (bawaan)", "Minimalis terang"
)

@Composable
fun SettingsScreen(
    viewModel: PlayerViewModel,
    background: Brush,
    onClose: () -> Unit
) {
    val s = viewModel.settings
    val context = LocalContext.current
    var page by remember { mutableIntStateOf(0) }
    var confirmReset by remember { mutableStateOf(false) }
    var folderDialog by remember { mutableStateOf(false) }
    var crashDialog by remember { mutableStateOf(false) }
    fun back() {
        when (page) {
            0 -> onClose()
            1 -> page = 3
            else -> page = 0
        }
    }
    BackHandler { back() }

    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull() ?: "-"
    }
    val lyricsLabel = s.lyricsFolder
        ?.let { Uri.parse(it).lastPathSegment?.replace("primary:", "") }
        ?: "Belum dipilih"

    val lyricsPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            s.updateLyricsFolder(uri.toString())
        }
    }
    val musicPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri -> if (uri != null) viewModel.addFolderFromTree(uri) }
    val backupPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) viewModel.backup(uri) }
    val restorePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.restore(uri) }

    val folderSummary = if (viewModel.selectedFolders.isEmpty()) "Semua folder"
    else "${viewModel.selectedFolders.size} folder dipilih"

    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
        GlassBackground(null, background)
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { back() }) {
                    Icon(Icons.Rounded.ArrowBackIosNew, "Kembali", tint = ink())
                }
                Text(
                    pageTitles[page],
                    color = ink(),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            if (page == 1) {
                HiddenList(viewModel)
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    when (page) {
                        0 -> {
                            item { ProfileCard() }
                            item { SectionLink("Tampilan", Icons.Rounded.Palette, "Tampilan", "Tema, blur, ukuran teks, mode lirik") { page = 2 } }
                            item { SectionLink("Musik dan Perpustakaan", Icons.Rounded.LibraryMusic, "Musik dan Perpustakaan", "Urutan lagu, folder musik, lagu tersembunyi") { page = 3 } }
                            item { SectionLink("Lirik", Icons.Rounded.Mic, "Lirik", "Folder lirik, layar kunci, tetap menyala") { page = 4 } }
                            item { SectionLink("Data", Icons.Rounded.Storage, "Data", "Backup, restore, cache, reset setelan") { page = 5 } }
                            item { SectionLink("Tentang", Icons.Rounded.Info, "Tentang", "Versi $version") { page = 6 } }
                        }
                        2 -> {
                            item { Header("Tema") }
                            item {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(listOf(5, 6, 0, 1, 2, 3, 4)) { index ->
                                        ThemeCard(index, themeNames[index], s.theme == index) {
                                            s.updateTheme(index)
                                        }
                                    }
                                }
                            }
                            // Flat themes have no glass, so the slider would do nothing.
                            if (s.theme != 5 && s.theme != 6) {
                                item { Header("Glass") }
                                item {
                                    Group {
                                        SliderRow("Intensitas blur dan glass", s.glass, 0f..1.5f, s::updateGlass)
                                    }
                                }
                            }
                            item { Header("Lirik") }
                            item {
                                Group {
                                    ChoiceRow("Ukuran teks lirik", listOf("Kecil", "Sedang", "Besar"), s.lyricSize, s::updateLyricSize)
                                    ChoiceRow("Mode lirik", listOf("Per kata", "Per baris"), if (s.wordSync) 0 else 1) {
                                        s.updateWordSync(it == 0)
                                    }
                                }
                            }
                        }
                        3 -> {
                            item { Header("Urutan") }
                            item {
                                Group {
                                    ChoiceRow("Urutan daftar lagu", listOf("Judul", "Artis", "Terbaru"), s.sort, s::updateSort)
                                }
                            }
                            item { Header("Folder musik") }
                            item {
                                Group {
                                    ActionRow("Pilih folder", folderSummary) { folderDialog = true }
                                    Divider2()
                                    ActionRow("Tambah folder", "Pilih folder dari penyimpanan HP") { musicPicker.launch(null) }
                                    if (viewModel.selectedFolders.isNotEmpty()) {
                                        Divider2()
                                        ActionRow("Tampilkan semua folder", "Hapus semua pilihan folder") { viewModel.clearFolders() }
                                    }
                                }
                            }
                            if (viewModel.selectedFolders.isNotEmpty()) {
                                item {
                                    Spacer(Modifier.height(12.dp))
                                    Group {
                                        viewModel.selectedFolders.sorted().forEachIndexed { i, folder ->
                                            if (i > 0) Divider2()
                                            Row(
                                                Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Rounded.Folder, null, tint = ink().copy(alpha = 0.7f))
                                                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                                    SongText(folder.substringAfterLast('/'), folder)
                                                }
                                                IconButton(onClick = { viewModel.toggleFolder(folder) }) {
                                                    Icon(Icons.Rounded.Close, "Hapus", tint = ink().copy(alpha = 0.7f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            item { Header("Lainnya") }
                            item {
                                Group {
                                    ActionRow("Lagu disembunyikan", "${s.hidden.size} lagu") { page = 1 }
                                }
                            }
                        }
                        4 -> {
                            item {
                                Group {
                                    ActionRow("Folder lirik", lyricsLabel) { lyricsPicker.launch(null) }
                                    Divider2()
                                    SwitchRow("Tampil di layar kunci", "Aktif saat halaman lirik terbuka", viewModel.lockLyrics, viewModel::updateLockLyrics)
                                    Divider2()
                                    SwitchRow("Layar tetap menyala", "Saat halaman lirik terbuka, lebih boros baterai", viewModel.keepScreenOn, viewModel::updateKeepScreenOn)
                                }
                            }
                            item { Hint("Geser waktu lirik per lagu: buka player, ketuk ⋯, pilih Geser waktu lirik.") }
                        }
                        5 -> {
                            item {
                                Group {
                                    ActionRow("Backup", "Simpan playlist, favorit, dan setelan ke file") { backupPicker.launch("verso-backup.json") }
                                    Divider2()
                                    ActionRow("Restore", "Pulihkan dari file backup") { restorePicker.launch(arrayOf("*/*")) }
                                    Divider2()
                                    ActionRow("Hapus cache cover", "Gambar dimuat ulang dari file lagu") { viewModel.clearCache() }
                                    Divider2()
                                    ActionRow("Reset semua setelan", "Tampilan dan lirik kembali ke awal") { confirmReset = true }
                                }
                            }
                        }
                        else -> {
                            item {
                                Group {
                                    InfoRow("Versi", version)
                                    Divider2()
                                    InfoRow("Jumlah lagu", "${viewModel.songs.size} tampil dari ${viewModel.totalSongs}")
                                    Divider2()
                                    ActionRow("Scan ulang musik", "Cari lagu baru di HP") { viewModel.loadSongs(announce = true) }
                                    Divider2()
                                    ActionRow(
                                        "Laporan crash terakhir",
                                        if (CrashLog.last(context) == null) "Belum ada crash"
                                        else "Ada laporan. Ketuk untuk melihat, menyalin atau membagikan"
                                    ) { crashDialog = true }
                                }
                            }
                        }
                    }
                }
            }
        }

        viewModel.notice?.let { message ->
            GlassDialog(viewModel::dismissNotice) {
                Text(message, color = ink(), fontSize = 16.sp)
                TextButton(
                    onClick = viewModel::dismissNotice,
                    modifier = Modifier.align(Alignment.End)
                ) { Text("OK", color = ink()) }
            }
        }
        if (crashDialog) {
            val report = CrashLog.last(context)
            GlassDialog({ crashDialog = false }) {
                Text("Laporan crash", color = ink(), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                if (report == null) {
                    Text("Belum ada crash yang tercatat.", color = ink().copy(alpha = 0.7f), modifier = Modifier.padding(vertical = 12.dp))
                } else {
                    Text(
                        "File .txt juga tersimpan di folder Download/Verso.",
                        color = ink().copy(alpha = 0.6f), fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                    )
                    Text(
                        report, color = ink(), fontSize = 10.sp,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        modifier = Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())
                    )
                }
                Row(Modifier.align(Alignment.End).padding(top = 8.dp)) {
                    if (report != null) {
                        TextButton(onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, report)
                            }
                            context.startActivity(Intent.createChooser(send, "Kirim laporan"))
                        }) { Text("Bagikan", color = ink()) }
                        TextButton(onClick = {
                            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("crash", report))
                        }) { Text("Salin", color = ink()) }
                        TextButton(onClick = { CrashLog.clear(context); crashDialog = false }) {
                            Text("Hapus", color = ink().copy(alpha = 0.7f))
                        }
                    }
                    TextButton(onClick = { crashDialog = false }) { Text("Tutup", color = ink()) }
                }
            }
        }
        if (folderDialog) {
            GlassDialog({ folderDialog = false }) {
                Text("Pilih folder", color = ink(), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Centang folder yang mau ditampilkan. Kalau kosong, semua folder dipakai.",
                    color = ink().copy(alpha = 0.6f), fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                )
                LazyColumn(Modifier.heightIn(max = 340.dp)) {
                    items(viewModel.folders, key = { it.first }) { (folder, count) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { viewModel.toggleFolder(folder) }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = folder in viewModel.selectedFolders,
                                onCheckedChange = { viewModel.toggleFolder(folder) }
                            )
                            Column(Modifier.weight(1f)) {
                                SongText(folder.substringAfterLast('/'), "$count lagu")
                            }
                        }
                    }
                }
                Row(Modifier.align(Alignment.End).padding(top = 8.dp)) {
                    TextButton(onClick = { viewModel.clearFolders() }) {
                        Text("Semua folder", color = ink().copy(alpha = 0.7f))
                    }
                    TextButton(onClick = { folderDialog = false }) { Text("Selesai", color = ink()) }
                }
            }
        }
        if (confirmReset) {
            GlassDialog({ confirmReset = false }) {
                Text("Reset setelan?", color = ink(), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Tema, glass, lirik, dan urutan kembali ke awal. Playlist, favorit, dan folder tidak berubah.",
                    color = ink().copy(alpha = 0.7f),
                    modifier = Modifier.padding(vertical = 12.dp)
                )
                Row(Modifier.align(Alignment.End)) {
                    TextButton(onClick = { confirmReset = false }) {
                        Text("Batal", color = ink().copy(alpha = 0.7f))
                    }
                    TextButton(onClick = {
                        confirmReset = false
                        viewModel.resetSettings()
                    }) { Text("Reset", color = ink()) }
                }
            }
        }
    }
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .liquidGlass(RoundedCornerShape(20.dp))
            .padding(vertical = 4.dp),
        content = content
    )
}

@Composable
private fun Divider2() {
    HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = ink().copy(alpha = 0.08f))
}

@Composable
private fun SectionLink(
    header: String,
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Header(header)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .liquidGlass(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = ink().copy(alpha = 0.8f), modifier = Modifier.size(26.dp))
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(title, color = ink(), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = ink().copy(alpha = 0.6f), fontSize = 13.sp)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = ink().copy(alpha = 0.5f))
    }
}

// A small picture of what each theme looks like.
@Composable
private fun ThemeCard(index: Int, name: String, selected: Boolean, onClick: () -> Unit) {
    val light = index == 3 || index == 6
    val base = when (index) {
        0 -> Color(0xFF1B2440)
        2 -> Color(0xFF2A2A2E)
        3, 6 -> Color.White
        else -> Color.Black
    }
    val blobs = when (index) {
        0 -> listOf(Color(0xFF3FA7A0), Color(0xFF8A5CFF))
        3 -> listOf(Color(0xFF7FDDD3), Color(0xFF9CC9FF), Color(0xFFD6C6FF))
        4 -> listOf(Color(0xFF3A4BFF), Color(0xFF8A3CFF), Color(0xFF1FB6A6))
        else -> emptyList()
    }
    val fg = if (light) Color.Black else Color.White
    val card = when (index) {
        5 -> Color(0xFF1C1C1E)
        6 -> Color(0xFFF2F2F7)
        3 -> Color.White.copy(alpha = 0.75f)
        else -> Color.White.copy(alpha = 0.14f)
    }
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.width(104.dp).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(104.dp, 150.dp)
                .clip(shape)
                .drawBehind {
                    drawRect(base)
                    val spots = listOf(Offset(0.2f, 0.2f), Offset(0.85f, 0.45f), Offset(0.4f, 0.9f))
                    blobs.forEachIndexed { i, color ->
                        val center = Offset(size.width * spots[i].x, size.height * spots[i].y)
                        drawCircle(
                            Brush.radialGradient(
                                listOf(color.copy(alpha = if (index == 3) 0.6f else 0.7f), Color.Transparent),
                                center = center, radius = size.width * 0.8f
                            ),
                            radius = size.width * 0.8f, center = center
                        )
                    }
                }
                .border(
                    if (selected) 3.dp else 1.dp,
                    if (selected) Color(0xFF0A84FF) else fg.copy(alpha = 0.15f),
                    shape
                )
        ) {
            Column(Modifier.padding(12.dp)) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(9.dp)).background(fg.copy(alpha = 0.25f)))
                Spacer(Modifier.height(10.dp))
                Box(Modifier.size(62.dp, 7.dp).clip(CircleShape).background(fg.copy(alpha = 0.6f)))
                Spacer(Modifier.height(6.dp))
                Box(Modifier.size(40.dp, 6.dp).clip(CircleShape).background(fg.copy(alpha = 0.3f)))
                Spacer(Modifier.weight(1f))
                Box(Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(8.dp)).background(card))
            }
            if (selected) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(8.dp).size(22.dp).clip(CircleShape).background(Color(0xFF0A84FF)),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(15.dp)) }
            }
        }
        Text(
            name, color = ink(), fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 2, modifier = Modifier.padding(top = 8.dp),
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun HiddenList(viewModel: PlayerViewModel) {
    val list = viewModel.hiddenSongs
    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Tidak ada lagu yang disembunyikan", color = ink())
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(list, key = { it.id }) { song ->
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) { SongText(song.title, song.artist) }
                TextButton(onClick = { viewModel.showSong(song.id) }) {
                    Text("Tampilkan", color = ink())
                }
            }
        }
    }
}

@Composable
private fun Header(text: String) {
    Text(
        text,
        color = ink(),
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 20.dp, top = 24.dp, bottom = 8.dp)
    )
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        color = ink().copy(alpha = 0.6f),
        fontSize = 13.sp,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
    )
}

@Composable
private fun InfoRow(title: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
        Text(title, color = ink(), fontSize = 16.sp, modifier = Modifier.weight(1f))
        Text(value, color = ink().copy(alpha = 0.6f), fontSize = 16.sp)
    }
}

@Composable
private fun ActionRow(title: String, detail: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Text(title, color = ink(), fontSize = 16.sp)
        Text(detail, color = ink().copy(alpha = 0.6f), fontSize = 13.sp)
    }
}

@Composable
private fun ChoiceRow(
    title: String,
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(title, color = ink(), fontSize = 16.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp)) {
            options.forEachIndexed { index, label ->
                val shape = RoundedCornerShape(20.dp)
                TextButton(
                    onClick = { onSelect(index) },
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .then(if (index == selected) Modifier.liquidGlass(shape) else Modifier)
                ) {
                    Text(
                        label,
                        color = if (index == selected) ink() else ink().copy(alpha = 0.6f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SliderRow(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onDone: (Float) -> Unit
) {
    var temp by remember(value) { mutableFloatStateOf(value) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row {
            Text(title, color = ink(), fontSize = 16.sp, modifier = Modifier.weight(1f))
            Text("${(temp * 100).roundToInt()}%", color = ink().copy(alpha = 0.6f))
        }
        Slider(
            value = temp,
            onValueChange = { temp = it },
            onValueChangeFinished = { onDone(temp) },
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = ink(),
                activeTrackColor = ink(),
                inactiveTrackColor = ink().copy(alpha = 0.25f)
            )
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    detail: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = ink(), fontSize = 16.sp)
            Text(detail, color = ink().copy(alpha = 0.6f), fontSize = 13.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun GlassDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Dialog(onDismissRequest = onDismiss) {
        DarkScope {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xF01A1A22), shape)
                    .liquidGlass(shape)
                    .padding(24.dp),
                content = content
            )
        }
    }
}

// Moves the lyrics of one song earlier or later.
@Composable
fun OffsetDialog(viewModel: PlayerViewModel, songId: Long, onDismiss: () -> Unit) {
    val s = viewModel.settings
    val current = s.offsets[songId] ?: 0L
    GlassDialog(onDismiss) {
        Text("Geser waktu lirik", color = ink(), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(
            "Plus = lirik muncul lebih cepat. Minus = lebih lambat.",
            color = ink().copy(alpha = 0.6f),
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
        Text(
            "%+.1f detik".format(current / 1000f),
            color = ink(),
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 16.dp)
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf(-500L, -100L, 100L, 500L).forEach { step ->
                TextButton(
                    onClick = { s.updateOffset(songId, current + step) },
                    modifier = Modifier.liquidGlass(RoundedCornerShape(16.dp))
                ) { Text("%+.1f".format(step / 1000f), color = ink()) }
            }
        }
        Row(Modifier.align(Alignment.End).padding(top = 8.dp)) {
            TextButton(onClick = { s.updateOffset(songId, 0L) }) {
                Text("Reset", color = ink().copy(alpha = 0.7f))
            }
            TextButton(onClick = onDismiss) { Text("Selesai", color = ink()) }
        }
    }
}

// While this is on screen, Verso may stay visible over the lock screen.
@Composable
fun LockScreenEffect(showWhenLocked: Boolean, keepScreenOn: Boolean) {
    val activity = LocalContext.current as? Activity
    DisposableEffect(activity, showWhenLocked, keepScreenOn) {
        if (Build.VERSION.SDK_INT >= 27) activity?.setShowWhenLocked(showWhenLocked)
        if (keepScreenOn) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (Build.VERSION.SDK_INT >= 27) activity?.setShowWhenLocked(false)
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}
