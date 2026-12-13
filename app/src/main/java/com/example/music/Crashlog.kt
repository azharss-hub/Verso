package com.example.music

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Saves every crash as a .txt file you can open from a file manager,
// and keeps the last one so Setelan > Tentang can show it.
object CrashLog {
    fun install(app: Application) {
        val old = Thread.getDefaultUncaughtExceptionHandler()
        if (old is Catcher) return
        Thread.setDefaultUncaughtExceptionHandler(Catcher(app, old))
    }

    fun last(context: Context): String? =
        context.getSharedPreferences("crash", Context.MODE_PRIVATE).getString("last", null)

    fun clear(context: Context) {
        context.getSharedPreferences("crash", Context.MODE_PRIVATE).edit().remove("last").apply()
    }

    private class Catcher(
        private val app: Application,
        private val old: Thread.UncaughtExceptionHandler?
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, error: Throwable) {
            runCatching {
                val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val text = buildString {
                    appendLine("Verso crash report")
                    appendLine("Waktu: $time")
                    appendLine("HP: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                    appendLine("Thread: ${thread.name}")
                    appendLine()
                    append(Log.getStackTraceString(error))
                }
                app.getSharedPreferences("crash", Context.MODE_PRIVATE)
                    .edit().putString("last", text).commit()
                save(app, text)
            }
            old?.uncaughtException(thread, error)
        }

        private fun save(app: Application, text: String) {
            // Copy inside the app folder.
            runCatching {
                val dir = app.getExternalFilesDir(null) ?: app.filesDir
                File(dir, "verso-crash.txt").writeText(text)
            }
            // Copy in Download/Verso, easy to find in any file manager.
            runCatching {
                if (Build.VERSION.SDK_INT >= 29) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, "verso-crash-${System.currentTimeMillis()}.txt")
                        put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                        put(MediaStore.Downloads.RELATIVE_PATH, "Download/Verso")
                    }
                    val uri = app.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    if (uri != null) {
                        app.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
                    }
                }
            }
        }
    }
}
