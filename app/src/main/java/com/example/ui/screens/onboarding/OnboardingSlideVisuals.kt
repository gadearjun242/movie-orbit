package com.example.ui.screens.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.MoBackground
import com.example.ui.theme.MoBorderSubtle
import com.example.ui.theme.MoOrangePrimary
import com.example.ui.theme.MoOrangeSecondary
import com.example.ui.theme.MoSuccess
import com.example.ui.theme.MoSurfaceRaised
import com.example.ui.theme.MoSurfaceSecondary
import com.example.ui.theme.MoTextPrimary
import com.example.ui.theme.MoTextSecondary
import com.example.ui.theme.MoWarning
import kotlin.math.cos
import kotlin.math.sin

/**
 * Slide 1 visual: Floating luminous play centerpiece with orbiting cinema ring
 * and softly drifting highlight pills over the full-bleed cinema frame backdrop.
 */
@Composable
internal fun CinemaSlideVisual(
  pageOffset: Float,
  modifier: Modifier = Modifier,
) {
  val infinite = rememberInfiniteTransition(label = "cinema_slide")
  val orbitAngle by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing)),
    label = "orbit_angle",
  )
  val pulse by infinite.animateFloat(
    initialValue = 0.94f,
    targetValue = 1.08f,
    animationSpec = infiniteRepeatable(
      animation = tween(1900, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "play_pulse",
  )
  val floatA by infinite.animateFloat(
    initialValue = -6f,
    targetValue = 6f,
    animationSpec = infiniteRepeatable(
      animation = tween(2600, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "float_a",
  )
  val floatB by infinite.animateFloat(
    initialValue = 6f,
    targetValue = -6f,
    animationSpec = infiniteRepeatable(
      animation = tween(3100, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "float_b",
  )

  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(260.dp),
    contentAlignment = Alignment.Center,
  ) {
    // Orbiting cinema ring
    Box(
      modifier = Modifier
        .size(196.dp)
        .graphicsLayer {
          translationX = pageOffset * 40f
        },
      contentAlignment = Alignment.Center,
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val outerR = size.minDimension / 2f - 6f
        val innerR = outerR * 0.72f
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(
              MoOrangePrimary.copy(alpha = 0.28f),
              MoOrangePrimary.copy(alpha = 0.08f),
              Color.Transparent,
            ),
          ),
          radius = outerR,
        )
        drawCircle(
          color = MoOrangePrimary.copy(alpha = 0.42f),
          radius = outerR,
          style = Stroke(
            width = 2.5f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 14f), 0f),
          ),
        )
        drawCircle(
          color = Color.White.copy(alpha = 0.14f),
          radius = innerR,
          style = Stroke(width = 1.5f),
        )

        val rad1 = Math.toRadians(orbitAngle.toDouble() - 90.0)
        val dot1 = androidx.compose.ui.geometry.Offset(
          x = center.x + (outerR * cos(rad1)).toFloat(),
          y = center.y + (outerR * sin(rad1)).toFloat(),
        )
        drawCircle(color = MoOrangePrimary, radius = 8f, center = dot1)

        val rad2 = Math.toRadians(-orbitAngle.toDouble() + 120.0)
        val dot2 = androidx.compose.ui.geometry.Offset(
          x = center.x + (innerR * cos(rad2)).toFloat(),
          y = center.y + (innerR * sin(rad2)).toFloat(),
        )
        drawCircle(color = MoWarning.copy(alpha = 0.9f), radius = 5f, center = dot2)
      }

      // Outer pulsing halo behind play button
      Box(
        modifier = Modifier
          .size(104.dp)
          .graphicsLayer {
            scaleX = pulse
            scaleY = pulse
          }
          .clip(CircleShape)
          .background(MoOrangePrimary.copy(alpha = 0.20f))
          .border(1.dp, MoOrangePrimary.copy(alpha = 0.40f), CircleShape),
      )

      // Glowing play button
      Surface(
        shape = CircleShape,
        color = MoOrangePrimary,
        shadowElevation = 18.dp,
        modifier = Modifier.size(72.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Filled.PlayArrow,
            contentDescription = "Play preview",
            tint = MoBackground,
            modifier = Modifier
              .size(38.dp)
              .offset(x = 2.dp),
          )
        }
      }
    }

    // Floating badge - top left
    FloatingGlassPill(
      icon = Icons.Filled.Movie,
      iconTint = MoOrangeSecondary,
      label = "Fresh Releases",
      modifier = Modifier
        .align(Alignment.TopStart)
        .padding(start = 10.dp, top = 16.dp)
        .graphicsLayer {
          translationY = floatA
          translationX = pageOffset * 70f
        },
    )

    // Floating badge - bottom right
    FloatingGlassPill(
      icon = Icons.Filled.Hd,
      iconTint = MoWarning,
      label = "Crisp HD",
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(end = 10.dp, bottom = 18.dp)
        .graphicsLayer {
          translationY = floatB
          translationX = -pageOffset * 55f
        },
    )
  }
}

/**
 * Slide 2 visual: Fanned dark glass movie cards + interactive tappable mood chips
 * so users feel personalization immediately with playful spring physics.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DiscoverSlideVisual(
  pageOffset: Float,
  modifier: Modifier = Modifier,
) {
  val moods = remember { listOf("Action", "Drama", "Comedy", "Sci-Fi", "Thriller") }
  var selectedMoods by remember { mutableStateOf(setOf("Action", "Sci-Fi")) }

  val infinite = rememberInfiniteTransition(label = "discover_slide")
  val drift by infinite.animateFloat(
    initialValue = -5f,
    targetValue = 5f,
    animationSpec = infiniteRepeatable(
      animation = tween(2800, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "fan_drift",
  )

  Column(
    modifier = modifier
      .fillMaxWidth()
      .height(260.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    // Fanned trio of translucent showcase cards
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(148.dp),
      contentAlignment = Alignment.Center,
    ) {
      val fanSpread = (1f - kotlin.math.abs(pageOffset).coerceIn(0f, 1f))
      GlassShowcaseCard(
        title = "Trending",
        accent = MoOrangeSecondary,
        icon = Icons.Filled.Favorite,
        width = 104.dp,
        height = 132.dp,
        modifier = Modifier.graphicsLayer {
          translationX = (-86f * fanSpread) + (pageOffset * 60f)
          translationY = 14f + drift * 0.6f
          rotationZ = -11f * fanSpread
        },
      )
      GlassShowcaseCard(
        title = "Saved",
        accent = MoSuccess,
        icon = Icons.Filled.Bookmark,
        width = 104.dp,
        height = 132.dp,
        modifier = Modifier.graphicsLayer {
          translationX = (86f * fanSpread) + (pageOffset * 35f)
          translationY = 14f - drift * 0.6f
          rotationZ = 11f * fanSpread
        },
      )
      GlassShowcaseCard(
        title = "Top Picks",
        accent = MoOrangePrimary,
        icon = Icons.Filled.Star,
        width = 118.dp,
        height = 146.dp,
        highlighted = true,
        modifier = Modifier.graphicsLayer {
          translationY = -4f - drift * 0.5f
          translationX = pageOffset * 20f
          scaleX = 0.96f + 0.04f * fanSpread
          scaleY = 0.96f + 0.04f * fanSpread
        },
      )
    }

    Spacer(modifier = Modifier.height(18.dp))

    // Interactive mood selector chips
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp),
    ) {
      moods.forEach { mood ->
        val isSelected = mood in selectedMoods
        val scale by animateFloatAsState(
          targetValue = if (isSelected) 1.04f else 1f,
          animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
          ),
          label = "mood_scale_$mood",
        )
        val bg by animateColorAsState(
          targetValue = if (isSelected) MoOrangePrimary else MoSurfaceRaised.copy(alpha = 0.85f),
          animationSpec = tween(220),
          label = "mood_bg_$mood",
        )
        val fg by animateColorAsState(
          targetValue = if (isSelected) MoBackground else MoTextPrimary,
          animationSpec = tween(220),
          label = "mood_fg_$mood",
        )
        val borderColor by animateColorAsState(
          targetValue = if (isSelected) MoOrangeSecondary else Color.White.copy(alpha = 0.14f),
          animationSpec = tween(220),
          label = "mood_border_$mood",
        )

        Box(
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
              scaleX = scale
              scaleY = scale
            }
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, borderColor, CircleShape)
            .clickable {
              selectedMoods = if (isSelected && selectedMoods.size > 1) {
                selectedMoods - mood
              } else {
                selectedMoods + mood
              }
            }
            .padding(horizontal = 14.dp, vertical = 7.dp)
            .testTag("onboarding_mood_${mood.lowercase()}"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = mood,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
          )
        }
      }
    }
  }
}

/**
 * Slide 3 visual: Private cinema screen centerpiece with soft concentric pulses,
 * direct Telegram link badge, and offline travel badge.
 */
@Composable
internal fun PrivateCinemaSlideVisual(
  pageOffset: Float,
  modifier: Modifier = Modifier,
) {
  val infinite = rememberInfiniteTransition(label = "private_slide")
  val wave1 by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)),
    label = "wave_1",
  )
  val wave2 by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(2600, easing = LinearEasing),
      initialStartOffset = androidx.compose.animation.core.StartOffset(1300),
    ),
    label = "wave_2",
  )
  val floatOffset by infinite.animateFloat(
    initialValue = -5f,
    targetValue = 5f,
    animationSpec = infiniteRepeatable(
      animation = tween(2700, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "badge_float",
  )

  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(260.dp),
    contentAlignment = Alignment.Center,
  ) {
    // Expanding concentric light rings
    Canvas(modifier = Modifier.size(240.dp)) {
      val maxR = size.minDimension / 2f
      listOf(wave1, wave2).forEach { progress ->
        val radius = maxR * (0.35f + 0.65f * progress)
        val alpha = (1f - progress) * 0.42f
        drawCircle(
          color = MoOrangePrimary.copy(alpha = alpha),
          radius = radius,
          style = Stroke(width = 2.5f),
        )
      }
    }

    // Center mini theater frame
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = MoSurfaceRaised.copy(alpha = 0.88f),
      border = BorderStroke(1.5.dp, MoOrangePrimary.copy(alpha = 0.50f)),
      shadowElevation = 20.dp,
      modifier = Modifier
        .width(214.dp)
        .height(132.dp)
        .graphicsLayer {
          translationX = pageOffset * 32f
        },
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors = listOf(
                MoSurfaceSecondary.copy(alpha = 0.90f),
                MoBackground.copy(alpha = 0.95f),
              ),
            ),
          )
          .padding(16.dp),
      ) {
        // Top status pill
        Row(
          modifier = Modifier
            .align(Alignment.TopStart)
            .clip(CircleShape)
            .background(MoSuccess.copy(alpha = 0.16f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Lock,
            contentDescription = null,
            tint = MoSuccess,
            modifier = Modifier.size(11.dp),
          )
          Text(
            text = "Private Space",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MoSuccess,
          )
        }

        // Play orb
        Box(
          modifier = Modifier
            .size(48.dp)
            .align(Alignment.Center)
            .clip(CircleShape)
            .background(MoOrangePrimary),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.PlayArrow,
            contentDescription = null,
            tint = MoBackground,
            modifier = Modifier
              .size(28.dp)
              .offset(x = 1.dp),
          )
        }

        // Checkmark ready indicator
        Icon(
          imageVector = Icons.Filled.CheckCircle,
          contentDescription = null,
          tint = MoOrangeSecondary,
          modifier = Modifier
            .size(18.dp)
            .align(Alignment.BottomEnd),
        )
      }
    }

    // Floating Telegram link chip - top right
    FloatingGlassPill(
      icon = Icons.AutoMirrored.Filled.Send,
      iconTint = MoOrangeSecondary,
      label = "One-Time Link",
      modifier = Modifier
        .align(Alignment.TopEnd)
        .padding(end = 10.dp, top = 26.dp)
        .graphicsLayer {
          translationY = floatOffset
          translationX = pageOffset * 60f
        },
    )

    // Floating offline chip - bottom left
    FloatingGlassPill(
      icon = Icons.Filled.DownloadDone,
      iconTint = MoSuccess,
      label = "Watch Offline",
      modifier = Modifier
        .align(Alignment.BottomStart)
        .padding(start = 10.dp, bottom = 26.dp)
        .graphicsLayer {
          translationY = -floatOffset
          translationX = -pageOffset * 50f
        },
    )
  }
}

@Composable
private fun FloatingGlassPill(
  icon: ImageVector,
  iconTint: Color,
  label: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = CircleShape,
    color = MoSurfaceRaised.copy(alpha = 0.88f),
    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
    shadowElevation = 8.dp,
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = iconTint,
        modifier = Modifier.size(15.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MoTextPrimary,
      )
    }
  }
}

@Composable
private fun GlassShowcaseCard(
  title: String,
  accent: Color,
  icon: ImageVector,
  width: Dp,
  height: Dp,
  modifier: Modifier = Modifier,
  highlighted: Boolean = false,
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = MoSurfaceRaised.copy(alpha = if (highlighted) 0.94f else 0.78f),
    border = BorderStroke(
      width = if (highlighted) 1.5.dp else 1.dp,
      color = if (highlighted) accent.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.14f),
    ),
    shadowElevation = if (highlighted) 16.dp else 6.dp,
    modifier = modifier
      .width(width)
      .height(height),
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(
              accent.copy(alpha = if (highlighted) 0.28f else 0.14f),
              MoBackground.copy(alpha = 0.88f),
            ),
          ),
        )
        .padding(12.dp),
    ) {
      Box(
        modifier = Modifier
          .size(34.dp)
          .align(Alignment.TopStart)
          .clip(CircleShape)
          .background(accent.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accent,
          modifier = Modifier.size(18.dp),
        )
      }

      Column(modifier = Modifier.align(Alignment.BottomStart)) {
        Box(
          modifier = Modifier
            .width(32.dp)
            .height(3.dp)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.8f)),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = title,
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
          color = MoTextPrimary,
        )
        Text(
          text = if (highlighted) "Just for you" else "Explore",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
          color = MoTextSecondary,
        )
      }
    }
  }
}
