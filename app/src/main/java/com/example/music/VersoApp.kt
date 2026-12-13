package com.example.music

import android.app.Application
import android.content.Intent
import android.os.Process
import android.util.Log
import kotlin.system.exitProcess

// Shows the error on screen when the app crashes, so it can be copied and sent.
class VersoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            val trace = "Thread: ${thread.name}\n" + Log.getStackTraceString(error)
            getSharedPreferences("crash", MODE_PRIVATE).edit().putString("last", trace).commit()
            val shown = runCatching {
                startActivity(
                    Intent(this, CrashActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        .putExtra("trace", trace)
                )
            }.isSuccess
            if (!shown) old?.uncaughtException(thread, error)
            Process.killProcess(Process.myPid())
            exitProcess(10)
        }
    }
}
