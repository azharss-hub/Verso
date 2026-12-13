package com.example.music.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Nama dan foto profil, disimpan di HP saja. */
object Profile {
    var name by mutableStateOf("")
        private set
    var photo by mutableStateOf<Bitmap?>(null)
        private set
    private var loaded = false

    private fun prefs(context: Context) =
        context.getSharedPreferences("profile", Context.MODE_PRIVATE)

    private fun file(context: Context) = File(context.filesDir, "profile.jpg")

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        name = prefs(context).getString("name", "") ?: ""
        photo = BitmapFactory.decodeFile(file(context).path)
    }

    fun saveName(context: Context, value: String) {
        name = value.trim().take(30)
        prefs(context).edit().putString("name", name).apply()
    }

    suspend fun savePhoto(context: Context, uri: Uri) {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val source = decode(context, uri)
                val side = minOf(source.width, source.height)
                val square = Bitmap.createBitmap(
                    source, (source.width - side) / 2, (source.height - side) / 2, side, side
                )
                val small = Bitmap.createScaledBitmap(square, 512, 512, true)
                file(context).outputStream().use {
                    small.compress(Bitmap.CompressFormat.JPEG, 90, it)
                }
                small
            }.getOrNull()
        }
        if (result != null) photo = result
    }

    private fun decode(context: Context, uri: Uri): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val largest = maxOf(info.size.width, info.size.height)
                decoder.setTargetSampleSize((largest / 1024).coerceAtLeast(1))
            }
        }
        return context.contentResolver.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 4 })!!
        }
    }
}

@Composable
fun Avatar(size: Dp, modifier: Modifier = Modifier) {
    Profile.load(LocalContext.current)
    val photo = Profile.photo
    val shape = modifier.size(size).clip(CircleShape)
    if (photo != null) {
        Image(photo.asImageBitmap(), "Foto profil", shape, contentScale = ContentScale.Crop)
    } else {
        Icon(Icons.Rounded.AccountCircle, "Foto profil", shape, tint = ink().copy(alpha = 0.8f))
    }
}

/** Kartu profil di halaman utama Setelan. */
@Composable
fun ProfileCard() {
    val context = LocalContext.current
    Profile.load(context)
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { Profile.savePhoto(context, uri) }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .liquidGlass(RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(
            64.dp,
            Modifier.clickable {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        )
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(
                Profile.name.ifBlank { "Nama kamu" },
                color = ink(), fontSize = 18.sp, fontWeight = FontWeight.Bold
            )
            Text("Ketuk foto untuk mengganti", color = ink().copy(alpha = 0.6f), fontSize = 13.sp)
        }
        IconButton(onClick = { editing = true }) {
            Icon(Icons.Rounded.Edit, "Ubah nama", tint = ink())
        }
    }
    if (editing) {
        var text by remember { mutableStateOf(Profile.name) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Nama profil") },
            text = { OutlinedTextField(text, { text = it.take(30) }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    Profile.saveName(context, text)
                    editing = false
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Batal") } }
        )
    }
}
