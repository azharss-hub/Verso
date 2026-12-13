package com.example.music.ui

import android.content.ContentValues
import android.content.Context
import android.app.Activity
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.res.ResourcesCompat
import androidx.palette.graphics.Palette
import com.example.music.LyricLine
import com.example.music.Lyrics
import com.example.music.PlayerViewModel
import com.example.music.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// kind: 0 = one color, 1 = gradient, 2 = blurred album cover
class CardBg(val label: String, val kind: Int, val a: Int = 0, val b: Int = 0)

private const val CARD_W = 1080
private const val CARD_H = 1350

private fun versonce(color: Int): Float =
    (0.299f * AColor.red(color) + 0.587f * AColor.green(color) + 0.114f * AColor.blue(color)) / 255f

private fun darker(color: Int, factor: Float): Int {
    val hsv = FloatArray(3)
    AColor.colorToHSV(color, hsv)
    hsv[2] = (hsv[2] * factor).coerceIn(0f, 1f)
    return AColor.HSVToColor(hsv)
}

private fun font(context: Context, name: String, fallback: Typeface): Typeface {
    val id = context.resources.getIdentifier(name, "font", context.packageName)
    return if (id == 0) fallback else ResourcesCompat.getFont(context, id) ?: fallback
}

fun cardIsLight(bg: CardBg): Boolean = when (bg.kind) {
    2 -> false
    1 -> versonce((bg.a + bg.b) / 2) > 0.62f
    else -> versonce(bg.a) > 0.62f
}

// A smooth blur: shrink, blur a few times, and let the screen scale it back up.
fun softBlur(src: Bitmap, size: Int = 96, radius: Int = 9, passes: Int = 3): Bitmap {
    val small = Bitmap.createScaledBitmap(src, size, size, true).copy(Bitmap.Config.ARGB_8888, true)
    var px = IntArray(size * size)
    small.getPixels(px, 0, size, 0, 0, size, size)
    fun pass(input: IntArray, horizontal: Boolean): IntArray {
        val out = IntArray(input.size)
        for (y in 0 until size) for (x in 0 until size) {
            var r = 0; var g = 0; var b = 0; var n = 0
            for (d in -radius..radius) {
                val xx = if (horizontal) (x + d).coerceIn(0, size - 1) else x
                val yy = if (horizontal) y else (y + d).coerceIn(0, size - 1)
                val p = input[yy * size + xx]
                r += AColor.red(p); g += AColor.green(p); b += AColor.blue(p); n++
            }
            out[y * size + x] = AColor.rgb(r / n, g / n, b / n)
        }
        return out
    }
    repeat(passes) { px = pass(pass(px, true), false) }
    small.setPixels(px, 0, size, 0, 0, size, size)
    return small
}

// Height of the system navigation bar. Dialogs do not report it, so it is read from the activity.
@Composable
fun rememberNavBarHeight(): Dp {
    var ctx = LocalContext.current
    var activity: Activity? = null
    while (true) {
        if (ctx is Activity) { activity = ctx; break }
        ctx = (ctx as? ContextWrapper)?.baseContext ?: break
    }
    val density = LocalDensity.current
    return remember(activity) {
        val px = activity?.window?.decorView?.let {
            ViewCompat.getRootWindowInsets(it)?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom
        } ?: 0
        with(density) { px.toDp() }
    }
}

// Draws the whole card as a picture. The same picture is shown as preview, saved and shared.
// lyrics == null draws the song card; bare = true draws the lyrics card without the lyric text.
fun renderCard(
    context: Context,
    cover: Bitmap?,
    title: String,
    artist: String,
    lyrics: String?,
    bg: CardBg,
    bare: Boolean = false
): Bitmap {
    val bmp = Bitmap.createBitmap(CARD_W, CARD_H, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    when {
        bg.kind == 2 && cover != null -> {
            val blurred = softBlur(cover)
            c.drawBitmap(blurred, null, RectF(-120f, -120f, CARD_W + 120f, CARD_H + 120f), paint)
            c.drawColor(0x66000000)
        }
        bg.kind == 1 || bg.kind == 2 -> {
            val b = if (bg.kind == 2) 0xFF222222.toInt() else bg.b
            val a = if (bg.kind == 2) 0xFF555555.toInt() else bg.a
            paint.shader = LinearGradient(0f, 0f, CARD_W * 0.4f, CARD_H.toFloat(), a, b, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, CARD_W.toFloat(), CARD_H.toFloat(), paint)
            paint.shader = null
        }
        else -> c.drawColor(bg.a)
    }
    val ink = if (cardIsLight(bg)) 0xFF111111.toInt() else 0xFFFFFFFF.toInt()
    val bold = font(context, "sf_bold", Typeface.DEFAULT_BOLD)
    val semi = font(context, "sf_semibold", Typeface.DEFAULT_BOLD)
    val regular = font(context, "sf_regular", Typeface.DEFAULT)

    fun drawCover(left: Float, top: Float, size: Float, radius: Float, shadow: Boolean) {
        val rect = RectF(left, top, left + size, top + size)
        if (cover == null) {
            paint.color = ink and 0x00FFFFFF or 0x22000000
            c.drawRoundRect(rect, radius, radius, paint)
            return
        }
        if (shadow) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = 0xFF000000.toInt()
            p.setShadowLayer(60f, 0f, 24f, 0x66000000)
            c.drawRoundRect(rect, radius, radius, p)
        }
        val side = minOf(cover.width, cover.height)
        val src = android.graphics.Rect(
            (cover.width - side) / 2, (cover.height - side) / 2,
            (cover.width + side) / 2, (cover.height + side) / 2
        )
        c.save()
        val path = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        c.clipPath(path)
        c.drawBitmap(cover, src, rect, paint)
        c.restore()
    }

    fun text(size: Float, face: Typeface, color: Int, alpha: Int = 255) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        typeface = face
        this.color = color
        this.alpha = alpha
    }

    // Small logo and name, left aligned at x, text baseline at y.
    fun watermark(x: Float, y: Float) {
        val wm = text(38f, semi, ink, 200)
        val logoSize = 44
        var id = context.resources.getIdentifier("ic_splash", "drawable", context.packageName)
        if (id == 0) id = context.resources.getIdentifier("ic_logo", "drawable", context.packageName)
        if (id != 0) {
            runCatching {
                val d = androidx.core.content.ContextCompat.getDrawable(context, id)?.mutate()
                if (d != null) {
                    d.setTint(ink)
                    d.alpha = 200
                    val top = (y - logoSize + 6).toInt()
                    d.setBounds(x.toInt(), top, x.toInt() + logoSize, top + logoSize)
                    d.draw(c)
                }
            }
        }
        c.drawText("verso", x + logoSize + 12, y, wm)
    }

    if (lyrics == null) {
        val size = 760f
        val left = (CARD_W - size) / 2
        drawCover(left, 110f, size, 44f, shadow = true)
        watermark(left, 110f + size + 84f)
        val t = text(58f, bold, ink)
        val a = text(42f, regular, ink, 170)
        c.drawText(TextUtils.ellipsize(title, t, size, TextUtils.TruncateAt.END).toString(), left, 110f + size + 190f, t)
        c.drawText(TextUtils.ellipsize(artist, a, size, TextUtils.TruncateAt.END).toString(), left, 110f + size + 255f, a)
    } else {
        drawCover(80f, 80f, 130f, 26f, shadow = false)
        val t = text(44f, bold, ink)
        val a = text(34f, regular, ink, 170)
        val w = CARD_W - 80f - 130f - 28f - 80f
        c.drawText(TextUtils.ellipsize(title, t, w, TextUtils.TruncateAt.END).toString(), 238f, 134f, t)
        c.drawText(TextUtils.ellipsize(artist, a, w, TextUtils.TruncateAt.END).toString(), 238f, 184f, a)
        if (!bare) {
            val width = CARD_W - 160
            val top = 270f
            val room = CARD_H - top - 190f
            var size = 78f
            var layout: StaticLayout
            while (true) {
                val p = text(size, bold, ink)
                layout = StaticLayout.Builder.obtain(lyrics, 0, lyrics.length, p, width)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(0f, 1.12f)
                    .build()
                if (layout.height <= room || size <= 34f) break
                size -= 3f
            }
            c.save()
            c.translate(80f, top)
            c.clipRect(0f, 0f, width.toFloat(), room)
            layout.draw(c)
            c.restore()
        }
        watermark(80f, CARD_H - 80f)
    }
    return bmp
}

fun saveCard(context: Context, bmp: Bitmap): Uri? {
    if (Build.VERSION.SDK_INT < 29) return null
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "verso_${System.currentTimeMillis()}.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Verso")
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
    return runCatching {
        resolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        uri
    }.getOrNull()
}

@Composable
fun ShareCardScreen(
    viewModel: PlayerViewModel,
    song: Song?,
    title: String,
    artist: String,
    cover: Bitmap?,
    lyricsMode: Boolean,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val settings = viewModel.settings

    val lines by produceState<List<LyricLine>>(emptyList(), song, settings.lyricsFolder) {
        val tree = settings.lyricsFolder
        value = withContext(Dispatchers.IO) {
            if (song == null || tree == null) emptyList()
            else runCatching { Lyrics.load(context, Uri.parse(tree), song) }.getOrDefault(emptyList())
        }
    }
    var picked by remember { mutableStateOf(setOf<Int>()) }
    val listState = rememberLazyListState()
    LaunchedEffect(lines) {
        if (lines.isNotEmpty() && picked.isEmpty()) {
            val shift = song?.let { settings.offsets[it.id] } ?: 0L
            val now = lines.indexOfLast { it.time <= viewModel.position + shift }.coerceAtLeast(0)
            picked = (now..minOf(now + 3, lines.lastIndex)).filter { lines[it].text.isNotBlank() }.toSet()
            listState.scrollToItem(maxOf(now - 1, 0))
        }
    }

    var dominant by remember { mutableIntStateOf(0xFF3A3A44.toInt()) }
    LaunchedEffect(cover) {
        if (cover != null) {
            dominant = withContext(Dispatchers.Default) {
                val p = Palette.from(cover).generate()
                p.getVibrantColor(p.getDominantColor(0xFF3A3A44.toInt()))
            }
        }
    }
    var hue by remember { mutableFloatStateOf(260f) }
    var bright by remember { mutableFloatStateOf(0.8f) }
    val options = remember(dominant, cover, hue, bright) {
        val custom = AColor.HSVToColor(floatArrayOf(hue, 0.65f, bright))
        buildList {
            if (cover != null) add(CardBg("Cover blur", 2))
            add(CardBg("Warna cover", 1, dominant, darker(dominant, 0.4f)))
            add(CardBg("Hitam", 0, 0xFF000000.toInt()))
            add(CardBg("Putih", 0, 0xFFFFFFFF.toInt()))
            add(CardBg("Ungu", 1, 0xFF6A11CB.toInt(), 0xFF2575FC.toInt()))
            add(CardBg("Senja", 1, 0xFFFF512F.toInt(), 0xFFDD2476.toInt()))
            add(CardBg("Laut", 1, 0xFF00C6FF.toInt(), 0xFF0072FF.toInt()))
            add(CardBg("Hutan", 1, 0xFF11998E.toInt(), 0xFF38EF7D.toInt()))
            add(CardBg("Malam", 1, 0xFF3A3D40.toInt(), 0xFF181719.toInt()))
            add(CardBg("Pastel", 1, 0xFFFBC2EB.toInt(), 0xFFA6C1EE.toInt()))
            add(CardBg("Kustom", 1, custom, darker(custom, 0.45f)))
        }
    }
    var choice by remember { mutableIntStateOf(if (cover != null) 0 else 1) }
    val bg = options[choice.coerceIn(0, options.lastIndex)]
    val isCustom = bg.label == "Kustom"
    val pager = rememberPagerState(initialPage = if (lyricsMode) 1 else 0) { 2 }
    val textColor = if (cardIsLight(bg)) Color(0xFF111111) else Color.White

    val songCard by produceState<Bitmap?>(null, bg.kind, bg.a, bg.b, cover, title, artist) {
        value = withContext(Dispatchers.Default) {
            runCatching { renderCard(context, cover, title, artist, null, bg) }.getOrNull()
        }
    }
    val lyricCard by produceState<Bitmap?>(null, bg.kind, bg.a, bg.b, cover, title, artist) {
        value = withContext(Dispatchers.Default) {
            runCatching { renderCard(context, cover, title, artist, "", bg, bare = true) }.getOrNull()
        }
    }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    // The picture to save or share, depending on which card is showing.
    fun finalCard(): Bitmap? {
        if (pager.currentPage == 0) return songCard
        val text = picked.sorted().mapNotNull { lines.getOrNull(it)?.text?.takeIf { t -> t.isNotBlank() } }
            .joinToString("\n")
        if (text.isEmpty()) {
            toast("Ketuk baris lirik yang mau dibagikan")
            return null
        }
        return renderCard(context, cover, title, artist, text, bg)
    }

    val nav = rememberNavBarHeight()
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        DarkScope {
            Box(Modifier.fillMaxSize().background(Color(0xFF111114)).statusBarsPadding()) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).clickable(onClick = onClose),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Rounded.Close, "Tutup", tint = Color.White) }
                        Text(
                            "Bagikan",
                            color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 16.dp).weight(1f)
                        )
                        Text(
                            if (pager.currentPage == 0) "Lagu  •  geser untuk Lirik" else "Lirik  •  ketuk baris",
                            color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp
                        )
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        HorizontalPager(
                            state = pager,
                            contentPadding = PaddingValues(start = 24.dp, end = 72.dp),
                            pageSpacing = 14.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) { page ->
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(CARD_W / CARD_H.toFloat())
                                    .clip(RoundedCornerShape(18.dp))
                            ) {
                                if (page == 0) {
                                    songCard?.let { Image(it.asImageBitmap(), "Kartu lagu", Modifier.fillMaxSize()) }
                                } else {
                                    lyricCard?.let { Image(it.asImageBitmap(), "Kartu lirik", Modifier.fillMaxSize()) }
                                    BoxWithConstraints(Modifier.fillMaxSize()) {
                                        val s = maxWidth.value / CARD_W
                                        if (lines.isEmpty()) {
                                            Text(
                                                "Lirik belum ditemukan.\nAtur folder lirik di Setelan.",
                                                color = textColor.copy(alpha = 0.7f),
                                                fontSize = (40 * s).sp,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.align(Alignment.Center)
                                            )
                                        } else {
                                            LazyColumn(
                                                state = listState,
                                                modifier = Modifier.fillMaxSize(),
                                                contentPadding = PaddingValues(
                                                    start = (80 * s).dp, end = (80 * s).dp,
                                                    top = (270 * s).dp, bottom = (190 * s).dp
                                                )
                                            ) {
                                                itemsIndexed(lines) { index, line ->
                                                    if (line.text.isNotBlank()) {
                                                        val on = index in picked
                                                        Text(
                                                            line.text,
                                                            color = textColor.copy(alpha = if (on) 1f else 0.35f),
                                                            fontSize = (50 * s).sp,
                                                            lineHeight = (60 * s).sp,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clickable {
                                                                    picked = if (on) picked - index
                                                                    else if (picked.size < 8) picked + index
                                                                    else {
                                                                        toast("Maksimal 8 baris")
                                                                        picked
                                                                    }
                                                                }
                                                                .padding(vertical = (14 * s).dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Text(
                            "Latar: ${bg.label}", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                        )
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            options.forEachIndexed { i, option ->
                                val fill = when (option.kind) {
                                    1 -> androidx.compose.ui.graphics.Brush.linearGradient(
                                        listOf(Color(option.a), Color(option.b))
                                    )
                                    2 -> androidx.compose.ui.graphics.Brush.linearGradient(
                                        listOf(Color(0xFF777777), Color(0xFF222222))
                                    )
                                    else -> androidx.compose.ui.graphics.SolidColor(Color(option.a))
                                }
                                Box(
                                    Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(fill)
                                        .border(
                                            if (i == choice) 3.dp else 1.dp,
                                            if (i == choice) Color.White else Color.White.copy(alpha = 0.3f),
                                            CircleShape
                                        )
                                        .clickable { choice = i },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (option.label == "Kustom") Icon(Icons.Rounded.Tune, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                        if (isCustom) {
                            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                                Text("Warna", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                                Slider(
                                    value = hue, onValueChange = { hue = it }, valueRange = 0f..360f,
                                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White)
                                )
                                Text("Terang", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                                Slider(
                                    value = bright, onValueChange = { bright = it }, valueRange = 0.2f..1f,
                                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White)
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = nav + 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            Modifier
                                .weight(1f).height(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.14f))
                                .clickable {
                                    val b = finalCard() ?: return@clickable
                                    if (saveCard(context, b) != null) toast("Tersimpan di Galeri (Pictures/Verso)")
                                    else toast("Simpan gambar butuh Android 10 ke atas")
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Rounded.Download, null, tint = Color.White)
                            Text("Unduh", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
                        }
                        Box(
                            Modifier
                                .weight(1.6f).height(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White)
                                .clickable {
                                    val b = finalCard() ?: return@clickable
                                    val uri = saveCard(context, b)
                                    if (uri == null) {
                                        toast("Bagikan gambar butuh Android 10 ke atas")
                                    } else {
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            type = "image/png"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(send, "Bagikan ke"))
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Bagikan ke Media Sosial", color = Color.Black, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
