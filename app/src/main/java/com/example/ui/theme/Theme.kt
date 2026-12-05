package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val MovieOrbitDarkColorScheme = darkColorScheme(
  primary = MoOrangePrimary,
  onPrimary = MoBackground,
  primaryContainer = MoOrangeSecondary,
  onPrimaryContainer = MoTextPrimary,
  secondary = MoSurfaceSecondary,
  onSecondary = MoTextPrimary,
  background = MoBackground,
  onBackground = MoTextPrimary,
  surface = MoSurfaceRaised,
  onSurface = MoTextPrimary,
  surfaceVariant = MoSurfaceSecondary,
  onSurfaceVariant = MoTextSecondary,
  outline = MoBorderSubtle,
  error = MoError,
  onError = MoBackground,
)

val MovieOrbitShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(24.dp),
  extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun MovieOrbitTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = MovieOrbitDarkColorScheme,
    typography = MovieOrbitTypography,
    shapes = MovieOrbitShapes,
    content = content,
  )
}
