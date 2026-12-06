package com.example.ui.screens.onboarding

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.MovieOrbitPrimaryButton
import com.example.ui.components.MovieOrbitWordmark
import com.example.ui.components.OrbitPosterArtwork
import com.example.ui.theme.MoBackground
import com.example.ui.theme.MoBorderSubtle
import com.example.ui.theme.MoOrangePrimary
import com.example.ui.theme.MoOrangeSecondary
import com.example.ui.theme.MoSuccess
import com.example.ui.theme.MoSurfaceRaised
import com.example.ui.theme.MoSurfaceSecondary
import com.example.ui.theme.MoTextMuted
import com.example.ui.theme.MoTextPrimary
import com.example.ui.theme.MoTextSecondary
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
  awaitStartupHydration: suspend () -> Unit = { delay(3_000L) },
  onFinished: () -> Unit,
) {
  LaunchedEffect(Unit) {
    awaitStartupHydration()
    onFinished()
  }

  val infinite = rememberInfiniteTransition(label = "splash_orbit")
  val angle by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing)),
    label = "orbit_angle",
  )

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(MoBackground)
      .statusBarsPadding()
      .navigationBarsPadding()
      .padding(24.dp),
  ) {
    Column(
      modifier = Modifier.align(Alignment.Center),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Box(
        modifier = Modifier.size(168.dp),
        contentAlignment = Alignment.Center,
      ) {
        Box(
          modifier = Modifier
            .size(134.dp)
            .clip(CircleShape)
            .background(
              Brush.radialGradient(
                colors = listOf(
                  MoOrangePrimary.copy(alpha = 0.34f),
                  MoSurfaceSecondary,
                  MoSurfaceRaised,
                )
              )
            )
            .border(1.5.dp, MoOrangePrimary.copy(alpha = 0.45f), CircleShape),
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
          val radius = size.minDimension / 2f - 8f
          drawCircle(
            color = MoOrangePrimary.copy(alpha = 0.48f),
            radius = radius,
            style = Stroke(
              width = 3f,
              pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f), 0f),
            ),
          )
          val rad1 = Math.toRadians(angle.toDouble() - 90.0)
          val p1 = Offset(
            x = center.x + (radius * cos(rad1)).toFloat(),
            y = center.y + (radius * sin(rad1)).toFloat(),
          )
          drawCircle(color = MoOrangePrimary, radius = 9.5f, center = p1)

          val rad2 = Math.toRadians(angle.toDouble() + 45.0)
          val p2 = Offset(
            x = center.x + (radius * cos(rad2)).toFloat(),
            y = center.y + (radius * sin(rad2)).toFloat(),
          )
          drawCircle(color = MoOrangeSecondary, radius = 5.5f, center = p2)
        }

        Icon(
          painter = painterResource(id = R.drawable.ic_movieorbit_emblem),
          contentDescription = "MovieOrbit Emblem",
          tint = Color.Unspecified,
          modifier = Modifier.size(76.dp),
        )
      }

      Spacer(modifier = Modifier.height(22.dp))
      Text(
        text = buildAnnotatedString {
          withStyle(SpanStyle(color = MoTextPrimary, fontWeight = FontWeight.Bold)) {
            append("Movie")
          }
          withStyle(SpanStyle(color = MoOrangePrimary, fontWeight = FontWeight.Bold)) {
            append("Orbit")
          }
        },
        style = MaterialTheme.typography.displaySmall.copy(fontSize = 32.sp),
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Your next story starts here.",
        style = MaterialTheme.typography.bodyMedium,
        color = MoTextSecondary,
      )
    }

    Column(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(bottom = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        androidx.compose.material3.CircularProgressIndicator(
          color = MoOrangePrimary,
          strokeWidth = 2.dp,
          modifier = Modifier.size(14.dp),
        )
        Text(
          text = "Preparing your library...",
          style = MaterialTheme.typography.bodySmall,
          color = MoTextSecondary,
        )
      }
      Spacer(modifier = Modifier.height(12.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(MoOrangePrimary))
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(MoBorderSubtle))
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(MoBorderSubtle))
      }
      Spacer(modifier = Modifier.height(10.dp))
      Text(
        text = "Personal Collection",
        style = MaterialTheme.typography.bodySmall,
        color = MoTextMuted,
      )
    }
  }
}

@Composable
fun OnboardingStepOneScreen(onNext: () -> Unit, onSkip: () -> Unit) {
  OnboardingScaffold(
    stepIndex = 0,
    trailingHeaderText = "Skip",
    onTrailingClick = onSkip,
    title = "Discover a universe of movies.",
    subtitle = "Explore curated films, track what you watch, and stream directly from your private space.",
    ctaLabel = "Next",
    onCtaClick = onNext,
    illustration = {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(250.dp)
          .clip(RoundedCornerShape(24.dp))
          .background(MoSurfaceRaised)
          .border(1.dp, MoBorderSubtle, RoundedCornerShape(24.dp))
          .padding(18.dp),
      ) {
        OrbitPosterArtwork(
          title = "Featured Cinema",
          modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp)),
          showCaptionOverlay = false,
        )
        Box(
          modifier = Modifier
            .align(Alignment.TopStart)
            .padding(14.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MoOrangePrimary.copy(alpha = 0.2f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
          Text("CURATED", style = MaterialTheme.typography.labelSmall, color = MoOrangePrimary)
        }
        Box(
          modifier = Modifier
            .size(58.dp)
            .align(Alignment.Center)
            .clip(CircleShape)
            .background(MoOrangePrimary),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.PlayArrow,
            contentDescription = null,
            tint = MoBackground,
            modifier = Modifier.size(32.dp),
          )
        }
      }
    },
  )
}

@Composable
fun OnboardingStepTwoScreen(onNext: () -> Unit, onSkip: () -> Unit) {
  OnboardingScaffold(
    stepIndex = 1,
    trailingHeaderText = "Skip",
    onTrailingClick = onSkip,
    title = "Find your next favourite.",
    subtitle = "Browse what is trending, explore top-rated films, and save the ones you love.",
    ctaLabel = "Next",
    onCtaClick = onNext,
    illustration = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(24.dp))
          .background(MoSurfaceRaised)
          .border(1.dp, MoBorderSubtle, RoundedCornerShape(24.dp))
          .padding(18.dp),
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          MiniTag("Sci-Fi", selected = true)
          MiniTag("Drama", selected = false)
          MiniTag("Animation", selected = false)
        }
        Spacer(modifier = Modifier.height(16.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.Bottom,
        ) {
          MiniPosterPreview(
            label = "Trending",
            labelColor = MoTextPrimary,
            highlighted = false,
            favorited = true,
            modifier = Modifier.weight(1f),
          )
          MiniPosterPreview(
            label = "Top Rated",
            labelColor = MoOrangePrimary,
            highlighted = true,
            favorited = true,
            modifier = Modifier
              .weight(1.06f)
              .offset(y = (-6).dp),
          )
          MiniPosterPreview(
            label = "For You",
            labelColor = MoTextSecondary,
            highlighted = false,
            favorited = false,
            modifier = Modifier.weight(1f),
          )
        }
      }
    },
  )
}

@Composable
fun OnboardingStepThreeScreen(onContinueWithTelegram: () -> Unit) {
  OnboardingScaffold(
    stepIndex = 2,
    trailingHeaderText = "Step 3 of 3",
    onTrailingClick = null,
    title = "Your movie space, ready.",
    subtitle = "Sign in with Telegram and connect your personal MovieOrbit channel to start watching.",
    ctaLabel = "Continue with Telegram",
    onCtaClick = onContinueWithTelegram,
    ctaLeadingIcon = {
      Icon(
        imageVector = Icons.AutoMirrored.Filled.Send,
        contentDescription = null,
        tint = MoBackground,
        modifier = Modifier.size(18.dp),
      )
    },
    footerContent = {
      Spacer(modifier = Modifier.height(14.dp))
      Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Filled.Lock,
          contentDescription = null,
          tint = MoSuccess,
          modifier = Modifier.size(15.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "MovieOrbit will never ask for your Telegram password or login code.",
          style = MaterialTheme.typography.bodySmall,
          color = MoTextSecondary,
          textAlign = TextAlign.Center,
        )
      }
    },
    illustration = {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(230.dp)
          .clip(RoundedCornerShape(24.dp))
          .background(MoSurfaceRaised)
          .border(1.dp, MoBorderSubtle, RoundedCornerShape(24.dp))
          .padding(24.dp),
        contentAlignment = Alignment.Center,
      ) {
        Box(
          modifier = Modifier
            .width(210.dp)
            .height(126.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MoBackground)
            .border(6.dp, MoSurfaceSecondary, RoundedCornerShape(18.dp)),
          contentAlignment = Alignment.Center,
        ) {
          Box(
            modifier = Modifier
              .size(56.dp)
              .clip(CircleShape)
              .background(MoOrangePrimary.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center,
          ) {
            Box(
              modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MoOrangePrimary),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = MoBackground,
                modifier = Modifier.size(22.dp),
              )
            }
          }
        }

        Box(
          modifier = Modifier
            .offset(x = (-56).dp, y = 4.dp)
            .size(34.dp)
            .clip(CircleShape)
            .background(MoSurfaceRaised)
            .border(1.5.dp, MoOrangePrimary, CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Send,
            contentDescription = null,
            tint = MoTextPrimary,
            modifier = Modifier.size(16.dp),
          )
        }
      }
    },
  )
}

@Composable
private fun OnboardingScaffold(
  stepIndex: Int,
  trailingHeaderText: String,
  onTrailingClick: (() -> Unit)?,
  title: String,
  subtitle: String,
  ctaLabel: String,
  onCtaClick: () -> Unit,
  ctaLeadingIcon: (@Composable () -> Unit)? = null,
  footerContent: (@Composable () -> Unit)? = null,
  illustration: @Composable () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MoBackground)
      .statusBarsPadding()
      .navigationBarsPadding()
      .padding(horizontal = 22.dp, vertical = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      MovieOrbitWordmark()
      if (onTrailingClick != null) {
        Text(
          text = trailingHeaderText,
          style = MaterialTheme.typography.labelLarge,
          color = MoTextSecondary,
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onTrailingClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("onboarding_skip_button"),
        )
      } else {
        Text(
          text = trailingHeaderText,
          style = MaterialTheme.typography.bodySmall,
          color = MoTextMuted,
        )
      }
    }

    Spacer(modifier = Modifier.weight(1f))
    illustration()
    Spacer(modifier = Modifier.height(28.dp))

    Text(
      text = title,
      style = MaterialTheme.typography.displaySmall.copy(fontSize = 26.sp),
      color = MoTextPrimary,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(10.dp))
    Text(
      text = subtitle,
      style = MaterialTheme.typography.bodyLarge,
      color = MoTextSecondary,
      textAlign = TextAlign.Center,
      modifier = Modifier.padding(horizontal = 8.dp),
    )

    Spacer(modifier = Modifier.weight(1f))

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      repeat(3) { index ->
        Box(
          modifier = Modifier
            .height(6.dp)
            .width(if (index == stepIndex) 24.dp else 7.dp)
            .clip(CircleShape)
            .background(if (index == stepIndex) MoOrangePrimary else MoBorderSubtle),
        )
      }
    }

    Spacer(modifier = Modifier.height(20.dp))

    MovieOrbitPrimaryButton(
      text = ctaLabel,
      onClick = onCtaClick,
      leadingIcon = ctaLeadingIcon,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("onboarding_next_button"),
    )

    footerContent?.invoke()
    Spacer(modifier = Modifier.height(8.dp))
  }
}

@Composable
private fun MiniTag(text: String, selected: Boolean) {
  Box(
    modifier = Modifier
      .clip(CircleShape)
      .background(if (selected) MoOrangePrimary else MoSurfaceSecondary)
      .padding(horizontal = 12.dp, vertical = 6.dp),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
      color = if (selected) MoBackground else MoTextSecondary,
    )
  }
}

@Composable
private fun MiniPosterPreview(
  label: String,
  labelColor: Color,
  highlighted: Boolean,
  favorited: Boolean,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier) {
    Surface(
      shape = RoundedCornerShape(14.dp),
      border = BorderStroke(
        width = if (highlighted) 1.5.dp else 1.dp,
        color = if (highlighted) MoOrangePrimary else MoBorderSubtle,
      ),
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(2f / 3f),
    ) {
      Box {
        OrbitPosterArtwork(
          title = label,
          modifier = Modifier.fillMaxSize(),
          showCaptionOverlay = true,
        )
        Box(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(6.dp)
            .size(22.dp)
            .clip(CircleShape)
            .background(if (favorited) MoOrangePrimary else MoSurfaceRaised),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = if (favorited) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            contentDescription = null,
            tint = if (favorited) MoBackground else MoTextPrimary,
            modifier = Modifier.size(12.dp),
          )
        }
      }
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(text = label, style = MaterialTheme.typography.labelSmall, color = labelColor)
  }
}
