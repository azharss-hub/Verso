package com.example.music

import android.os.Handler
import android.os.Looper
import android.view.animation.AccelerateInterpolator
import android.Manifest
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.music.ui.LibraryScreen

class MainActivity : ComponentActivity() {
    private val viewModel: PlayerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
                val splash = installSplashScreen()
        var keep = true
        splash.setKeepOnScreenCondition { keep }
        Handler(Looper.getMainLooper()).postDelayed({ keep = false }, 700)
        splash.setOnExitAnimationListener { provider ->
    val icon = try {
        provider.iconView
    } catch (e: NullPointerException) {
        null
    }
    icon?.animate()
        ?.scaleX(1.3f)?.scaleY(1.3f)?.alpha(0f)
        ?.setDuration(400)
        ?.setInterpolator(AccelerateInterpolator())
        ?.start()
    provider.view.animate()
        .alpha(0f)
        .setDuration(450)
        .withEndAction { provider.remove() }
        .start()
}
        CrashLog.install(application)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        val permission = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        setContent {
            var granted by remember {
                mutableStateOf(checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED)
            }
            val launcher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted = it }
            LaunchedEffect(granted) {
                if (granted) viewModel.loadSongs() else launcher.launch(permission)
            }
            MaterialTheme(colorScheme = VersoColors) {
                LibraryScreen(viewModel, granted, onAskPermission = { launcher.launch(permission) })
            }
        }
    }
}
