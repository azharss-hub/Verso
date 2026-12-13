package com.example.music.ui

import android.graphics.Bitmap
import com.example.music.VersoLightColors
import com.example.music.VersoColors
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.Image
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp

// The look chosen in Setelan: background theme and glass strength.
data class Look(val theme: Int = 0, val glass: Float = 1f) {
    // Light themes use dark text.
    val light: Boolean get() = theme == 3 || theme == 6
}

val LocalLook = compositionLocalOf { Look() }

fun Modifier.liquidGlass(shape: Shape): Modifier = composed {
    val look = LocalLook.current
    if (look.theme == 5) {
        return@composed this
            .clip(shape)
            .background(Color(0xFF1C1C1E))
            .border(1.dp, Color.White.copy(alpha = 0.07f), shape)
    }
    if (look.theme == 6) {
        return@composed this
            .clip(shape)
            .background(Color(0xFFF2F2F7))
            .border(1.dp, Color.Black.copy(alpha = 0.05f), shape)
    }
    if (look.theme == 3) {
        return@composed this
            .clip(shape)
            .background(Color.White.copy(alpha = (0.6f * look.glass).coerceIn(0.2f, 0.9f)))
            .border(1.dp, Color.Black.copy(alpha = 0.07f), shape)
    }
    val strength = look.glass
    fun a(value: Float) = (value * strength).coerceIn(0f, 1f)
    this
        .clip(shape)
        .background(
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = a(0.24f)),
                    Color.White.copy(alpha = a(0.06f)),
                    Color.White.copy(alpha = a(0.14f))
                )
            )
        )
        .border(
            1.dp,
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = a(0.65f)),
                    Color.White.copy(alpha = a(0.05f)),
                    Color.White.copy(alpha = a(0.35f))
                )
            ),
            shape
        )
}

@Composable
fun GlassBackground(cover: Bitmap?, brush: Brush) {
    val look = LocalLook.current
    when (look.theme) {
        1 -> Box(Modifier.fillMaxSize().background(Color.Black))
        2 -> Box(Modifier.fillMaxSize().background(Color(0xFF1C1C1E)))
        3 -> Blobs(
            base = listOf(Color(0xFFFFFFFF), Color(0xFFF6F8FB)),
            blobs = listOf(Color(0xFF7FDDD3), Color(0xFF9CC9FF), Color(0xFFB5F0C8), Color(0xFFD6C6FF)),
            strength = look.glass
        )
        4 -> Blobs(
            base = listOf(Color(0xFF0A0A0C), Color(0xFF000000)),
            blobs = listOf(Color(0xFF3A4BFF), Color(0xFF8A3CFF), Color(0xFF1FB6A6), Color(0xFF555566)),
            strength = look.glass * 0.7f
        )
        5 -> Box(Modifier.fillMaxSize().background(Color.Black))
        6 -> Box(Modifier.fillMaxSize().background(Color.White))
        else -> {
            val soft = remember(cover) {
                cover?.let {
                    Bitmap.createScaledBitmap(
                        it.copy(Bitmap.Config.ARGB_8888, false), 24, 24, true
                    ).asImageBitmap()
                }
            }
            Box(Modifier.fillMaxSize().background(brush)) {
                if (soft != null && look.glass > 0f) {
                    Image(
                        soft,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize().blur((60f * look.glass).dp),
                        contentScale = ContentScale.Crop,
                        alpha = 0.55f
                    )
                }
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
            }
        }
    }
}

// Soft color blobs that drift slowly and fade in and out behind everything.
@Composable
internal fun Blobs(base: List<Color>, blobs: List<Color>, strength: Float) {
    val transition = rememberInfiniteTransition(label = "blobs")
    val homes = listOf(Offset(0.2f, 0.2f), Offset(0.8f, 0.35f), Offset(0.3f, 0.75f), Offset(0.85f, 0.85f))
    val xs = blobs.indices.map { i ->
        transition.animateFloat(
            0f, 1f,
            infiniteRepeatable(tween(15000 + i * 4000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "x$i"
        )
    }
    val ys = blobs.indices.map { i ->
        transition.animateFloat(
            0f, 1f,
            infiniteRepeatable(tween(19000 + i * 3500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "y$i"
        )
    }
    val fades = blobs.indices.map { i ->
        transition.animateFloat(
            0f, 1f,
            infiniteRepeatable(tween(9000 + i * 2500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "a$i"
        )
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(base))) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.width * 0.75f
            blobs.forEachIndexed { i, color ->
                val center = Offset(
                    size.width * (homes[i].x + 0.3f * (xs[i].value - 0.5f)),
                    size.height * (homes[i].y + 0.25f * (ys[i].value - 0.5f))
                )
                val alpha = ((0.15f + 0.6f * fades[i].value) * strength).coerceIn(0f, 1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(color.copy(alpha = alpha), Color.Transparent),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )
            }
        }
    }
}

// Text and icon color: dark on light themes, white otherwise.
@Composable
fun ink(): Color = if (LocalLook.current.light) Color(0xFF111111) else Color.White

// Runs content with the dark look, for screens that always sit on a dark background.
@Composable
fun DarkScope(content: @Composable () -> Unit) {
    val look = LocalLook.current
    if (look.light) {
        CompositionLocalProvider(LocalLook provides look.copy(theme = 0)) {
            VersoTheme(light = false, content = content)
        }
    } else {
        content()
    }
}

@Composable
fun VersoTheme(light: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (light) VersoLightColors else VersoColors) {
        ProvideTextStyle(LocalTextStyle.current.copy(fontFamily = VersoFont), content)
    }
}
