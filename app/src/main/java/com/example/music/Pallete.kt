package com.example.music

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

val VersoNavy = Color(0xFF0B1426)
val VersoBlue = Color(0xFF4FC3F7)

val VersoColors = darkColorScheme(
    primary = VersoBlue,
    onPrimary = Color(0xFF00263A),
    secondary = Color(0xFF8AB4F8),
    background = VersoNavy,
    surface = Color(0xFF14213A),
    onBackground = Color.White,
    onSurface = Color.White
)

val VersoLightColors = lightColorScheme(
    primary = Color(0xFF0A84FF),
    onPrimary = Color.White,
    secondary = Color(0xFF0A84FF),
    background = Color.White,
    surface = Color.White,
    surfaceVariant = Color(0xFFF2F2F7),
    onBackground = Color(0xFF111111),
    onSurface = Color(0xFF111111),
    onSurfaceVariant = Color(0xFF6E6E73)
)
