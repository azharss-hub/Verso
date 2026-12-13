package com.example.music.ui

import android.content.Context
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.music.PlayerViewModel
import com.example.music.Song
import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Muted = Color.White.copy(alpha = 0.55f)

private fun duration(ms: Long): String {
    val minutes = ms / 60_000
    return when {
        minutes >= 60 -> "${minutes / 60} j ${minutes % 60} m"
        minutes >= 1 -> "$minutes m"
        else -> "${ms / 1000} d"
    }
}

private fun dayName(day: DayOfWeek) =
    listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")[day.value - 1]

private fun partOfDay(hour: Int) = when (hour) {
    in 4..10 -> "pagi"
    in 11..14 -> "siang"
    in 15..17 -> "sore"
    else -> "malam"
}

// Kolom genre baru ada di MediaStore sejak Android 11.
private fun loadGenres(context: Context): Map<Long, String> {
    if (Build.VERSION.SDK_INT < 30) return emptyMap()
    val result = mutableMapOf<Long, String>()
    runCatching {
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.GENRE),
            null, null, null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val genre = cursor.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                result[cursor.getLong(0)] = genre
            }
        }
    }
    return result
}

@Composable
fun StatsScreen(viewModel: PlayerViewModel, background: Brush, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val stats = viewModel.stats
    var weekly by rememberSaveable { mutableStateOf(true) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val genres by produceState(emptyMap<Long, String>()) {
        value = withContext(Dispatchers.IO) { loadGenres(context) }
    }

    val days = (0..6).map { LocalDate.now().minusDays(it.toLong()).toString() }.toSet()
    val songMs = if (weekly) stats.songMsIn(days) else stats.songMs
    val totalMs = if (weekly) days.sumOf { stats.dayMs[it] ?: 0L } else stats.totalMs
    val plays = if (weekly) stats.playsIn(days) else stats.totalPlays
    val hours = stats.hoursIn(if (weekly) days else null)

    val top: List<Pair<Song, Long>> = songMs.entries
        .sortedByDescending { it.value }
        .mapNotNull { e -> viewModel.songById(e.key.toLongOrNull())?.let { it to e.value } }
    val topArtist = top.groupBy { it.first.artist }
        .maxByOrNull { group -> group.value.sumOf { it.second } }
    val topGenres = top.mapNotNull { (song, ms) -> genres[song.id]?.let { it to ms } }
        .groupBy({ it.first }, { it.second })
        .entries.sortedByDescending { it.value.sum() }
        .take(3).map { it.key }

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF1B1C20), Color(0xFF0E0F12)))
        ).pointerInput(Unit) { detectTapGestures { } }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.ArrowBackIosNew, "Kembali", tint = Color.White)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label("Highlights", 30, bold = true)
                        Label(
                            if (weekly) "Kilas balik musikmu minggu ini" else "Sepanjang waktu",
                            14, Muted
                        )
                    }
                    Pill(if (weekly) "Minggu ini" else "Semua") { weekly = !weekly }
                }
            }

            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label("TOTAL MENDENGARKAN", 12, Muted)
                        Label(duration(totalMs), 36, bold = true)
                        val fresh = if (weekly) "  ·  ${stats.newSongsIn(days)} lagu baru" else ""
                        Label("$plays kali putar$fresh", 13, Muted)
                    }
                    CoverStack(top.take(3).map { it.first })
                }
            }

            if (top.isEmpty()) {
                GlassCard(Modifier.fillMaxWidth()) {
                    Label("Belum ada data. Putar lagu dulu.", 14, Muted)
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    topArtist?.let { (artist, songs) ->
                        TopCard(
                            "Artis Teratas", artist,
                            "${duration(songs.sumOf { it.second })} didengar",
                            songs.first().first, CircleShape, Modifier.weight(1f)
                        )
                    }
                    val song = top.first().first
                    TopCard(
                        "Lagu Teratas", song.title, song.artist,
                        song, RoundedCornerShape(14.dp), Modifier.weight(1f)
                    )
                }

                GlassCard(Modifier.fillMaxWidth()) {
                    Label("Genre & Suasana", 16, bold = true)
                    val title = if (topGenres.isEmpty()) "Genre belum terbaca"
                    else topGenres.joinToString(", ")
                    Label(title, 17, bold = true, modifier = Modifier.padding(top = 10.dp))
                    Label(
                        if (topGenres.isEmpty()) "Lengkapi tag genre di file lagumu."
                        else "Paling banyak kamu dengar: ${topGenres.first()}.",
                        13, Muted
                    )
                    hours.maxByOrNull { it.value }?.let { (key, ms) ->
                        val date = LocalDate.parse(key.substringBefore('|'))
                        val hour = key.substringAfter('|').toInt()
                        Label(
                            "Waktu paling aktif: ${dayName(date.dayOfWeek)} ${partOfDay(hour)} (${duration(ms)})",
                            13, modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    HourWave(hours)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label("Lagu Teratas", 17, bold = true)
                        Label("Lagu paling lama didengar", 13, Muted)
                    }
                    if (top.size > 5) {
                        Pill(if (showAll) "Ringkas" else "Lihat Semua") { showAll = !showAll }
                    }
                }
                GlassCard(Modifier.fillMaxWidth()) {
                    top.take(if (showAll) 30 else 5).forEachIndexed { index, (song, ms) ->
                        if (index > 0) HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        SongRow(index + 1, song, duration(ms))
                    }
                }
            }

            TextButton(onClick = { confirm = true }) {
                Text("Reset statistik", color = Muted)
            }
        }

        if (confirm) {
            AlertDialog(
                onDismissRequest = { confirm = false },
                title = { Text("Reset statistik?") },
                text = { Text("Semua waktu dengar dan jumlah putar dihapus.") },
                confirmButton = {
                    TextButton(onClick = {
                        stats.reset()
                        confirm = false
                    }) { Text("Reset") }
                },
                dismissButton = { TextButton(onClick = { confirm = false }) { Text("Batal") } }
            )
        }
    }
}

@Composable
private fun Label(
    text: String,
    size: Int,
    color: Color = Color.White,
    bold: Boolean = false,
    modifier: Modifier = Modifier
) {
    Text(
        text,
        modifier = modifier,
        color = color,
        fontSize = size.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal
    )
}

@Composable
private fun GlassCard(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.04f))
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .padding(16.dp),
        content = content
    )
}

@Composable
private fun Pill(text: String, onClick: () -> Unit) {
    Label(
        text, 13,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    )
}

@Composable
private fun Cover(song: Song, size: Dp, modifier: Modifier = Modifier) {
    Artwork(rememberArtwork(song.uri, 300), modifier.size(size), corner = 10.dp)
}

@Composable
private fun CoverStack(songs: List<Song>) {
    Box(Modifier.size(width = 120.dp, height = 84.dp)) {
        songs.getOrNull(1)?.let { Cover(it, 60.dp, Modifier.offset(0.dp, 14.dp).rotate(-9f)) }
        songs.getOrNull(2)?.let { Cover(it, 60.dp, Modifier.offset(60.dp, 14.dp).rotate(9f)) }
        songs.getOrNull(0)?.let { Cover(it, 76.dp, Modifier.offset(22.dp, 2.dp)) }
    }
}

@Composable
private fun TopCard(
    header: String,
    title: String,
    subtitle: String,
    song: Song,
    shape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier
) {
    GlassCard(modifier) {
        Label(header, 15, bold = true)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Cover(song, 96.dp, Modifier.padding(vertical = 12.dp).clip(shape))
            Text(
                title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(subtitle, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Gelombang dari total waktu dengar per jam (00-23). */
@Composable
private fun HourWave(hours: Map<String, Long>) {
    val byHour = hours.entries
        .groupBy { it.key.substringAfter('|').toInt() }
        .mapValues { entry -> entry.value.sumOf { it.value } }
    val peak = (byHour.values.maxOrNull() ?: 1L).toFloat()
    Canvas(Modifier.fillMaxWidth().padding(top = 16.dp).height(36.dp)) {
        val count = 48
        val step = size.width / count
        for (i in 0 until count) {
            // Dua batang per jam, yang kedua sedikit lebih pendek.
            val value = (byHour[i / 2] ?: 0L) / peak * (if (i % 2 == 0) 1f else 0.7f)
            val height = 4.dp.toPx() + value * (size.height - 4.dp.toPx())
            drawRoundRect(
                color = Color.White.copy(alpha = 0.25f + 0.55f * value),
                topLeft = Offset(i * step, (size.height - height) / 2),
                size = Size(step * 0.45f, height),
                cornerRadius = CornerRadius(step)
            )
        }
    }
}

@Composable
private fun SongRow(rank: Int, song: Song, time: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Label("$rank", 15, Muted, modifier = Modifier.width(28.dp))
        Cover(song, 44.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(song.title, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Label(
            time, 12,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.10f))
                .padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
