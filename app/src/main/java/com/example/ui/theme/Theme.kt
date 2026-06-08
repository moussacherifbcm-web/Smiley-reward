package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme =
  darkColorScheme(
      primary = Amber400,
      secondary = Orange500,
      tertiary = Orange600,
      background = Color(0xFF121212),
      surface = Color(0xFF1E1E1E),
      onPrimary = Slate900,
      onBackground = Color(0xFFF1F1F1),
      onSurface = Color(0xFFF1F1F1)
  )

private val LightColorScheme =
  lightColorScheme(
    primary = Amber400,
    secondary = Orange500,
    background = BackgroundColor,
    surface = White,
    onPrimary = Slate900,
    onSecondary = White,
    onBackground = Slate900,
    onSurface = Slate900,
  )

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  // Dynamic color is available on Android 12+
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }

      darkTheme -> DarkColorScheme
      else -> LightColorScheme
    }

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
