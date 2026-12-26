package com.example.ui.screens.onboarding

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.components.MovieOrbitWordmark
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
        .padding(bottom = 14.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CircularProgressIndicator(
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
      Spacer(modifier = Modifier.height(10.dp))
      Text(
        text = "Personal Collection",
        style = MaterialTheme.typography.bodySmall,
        color = MoTextMuted,
      )
    }
  }
}

private data class OnboardingSlideData(
  val eyebrow: String,
  val title: String,
  val subtitle: String,
  @DrawableRes val backdropRes: Int,
)

private val onboardingSlides = listOf(
  OnboardingSlideData(
    eyebrow = "NOW SHOWING",
    title = "Every movie night, right in your pocket.",
    subtitle = "Watch fresh releases, timeless favorites, and hidden gems whenever the mood strikes.",
    backdropRes = R.drawable.img_onboarding_cinema_1798268907522,
  ),
  OnboardingSlideData(
    eyebrow = "FOR YOUR MOOD",
    title = "Find films you'll actually love.",
    subtitle = "Save picks for later, explore what's popular, and skip the endless scrolling.",
    backdropRes = R.drawable.img_onboarding_discover_1798268907172,
  ),
  OnboardingSlideData(
    eyebrow = "ALWAYS WITH YOU",
    title = "Your private cinema, ready to play.",
    subtitle = "Link your Telegram account once to watch straight on your phone and take movies offline.",
    backdropRes = R.drawable.img_onboarding_watch_1798268907851,
  ),
)

/**
 * Unified animated sliding 3-step onboarding experience using a synchronized
 * parallax backdrop, 3D-tilting centerpiece visuals, haptic snap feedback,
 * morphing progress pills, and simple non-technical copy.
 */
@Composable
fun OnboardingFlowScreen(
  initialPage: Int = 0,
  onSkip: () -> Unit,
  onConnectTelegram: () -> Unit,
) {
  val safeInitialPage = initialPage.coerceIn(0, onboardingSlides.lastIndex)
  val pagerState = rememberPagerState(
    initialPage = safeInitialPage,
    pageCount = { onboardingSlides.size },
  )
  val scope = rememberCoroutineScope()
  val haptic = LocalHapticFeedback.current
  val isInspection = LocalInspectionMode.current

  var lastSettledPage by remember { mutableIntStateOf(safeInitialPage) }
  LaunchedEffect(pagerState.settledPage) {
    if (pagerState.settledPage != lastSettledPage) {
      lastSettledPage = pagerState.settledPage
      haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
  }

  val infinite = rememberInfiniteTransition(label = "backdrop_ken_burns")
  val kenBurnsScale by infinite.animateFloat(
    initialValue = 1.04f,
    targetValue = 1.11f,
    animationSpec = infiniteRepeatable(
      animation = tween(9000, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "ken_burns_scale",
  )

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(MoBackground),
  ) {
    val currentPage = pagerState.currentPage
    val pagePosition = pagerState.currentPage + pagerState.currentPageOffsetFraction
    val isLastPage = currentPage == onboardingSlides.lastIndex

    // Layer 1: Full-bleed parallax artwork backdrop driven by live pager offset
    Box(modifier = Modifier.fillMaxSize()) {
      onboardingSlides.forEachIndexed { page, slide ->
        val pageOffset = page - pagePosition
        if (abs(pageOffset) <= 1.05f) {
          val previewPainter = if (isInspection) painterResource(slide.backdropRes) else null
          Box(
            modifier = Modifier
              .fillMaxSize()
              .graphicsLayer {
                translationX = pageOffset * size.width * 0.32f
                scaleX = kenBurnsScale
                scaleY = kenBurnsScale
                alpha = lerpFloat(1f, 0f, abs(pageOffset))
              },
          ) {
            AsyncImage(
              model = slide.backdropRes,
              contentDescription = null,
              placeholder = previewPainter,
              error = previewPainter,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          }
        }
      }
    }

    // Cinematic vignette gradient for high text readability
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colorStops = arrayOf(
              0.0f to MoBackground.copy(alpha = 0.72f),
              0.24f to MoBackground.copy(alpha = 0.18f),
              0.52f to MoBackground.copy(alpha = 0.56f),
              0.74f to MoBackground.copy(alpha = 0.94f),
              1.0f to MoBackground,
            ),
          ),
        ),
    )

    // Layer 2: Interactive foreground content
    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding(),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Pinned top bar
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 560.dp)
          .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        MovieOrbitWordmark()

        AnimatedContent(
          targetState = isLastPage,
          transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
          label = "header_trailing",
        ) { last ->
          if (!last) {
            Box(
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(MoSurfaceRaised.copy(alpha = 0.68f))
                .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                .clickable(onClick = onSkip)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("onboarding_skip_button"),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "Skip",
                style = MaterialTheme.typography.labelLarge,
                color = MoTextPrimary,
              )
            }
          } else {
            Surface(
              shape = CircleShape,
              color = MoSurfaceRaised.copy(alpha = 0.72f),
              border = androidx.compose.foundation.BorderStroke(1.dp, MoOrangePrimary.copy(alpha = 0.36f)),
            ) {
              Text(
                text = "3 of 3",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MoOrangeSecondary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
              )
            }
          }
        }
      }

      // Swipeable centerpiece pager
      HorizontalPager(
        state = pagerState,
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth(),
      ) { page ->
        val pageOffset = pagerState.getOffsetDistanceInPages(page)
        val absOffset = abs(pageOffset).coerceIn(0f, 1f)

        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp)
            .graphicsLayer {
              val scale = lerpFloat(1f, 0.86f, absOffset)
              scaleX = scale
              scaleY = scale
              alpha = lerpFloat(1f, 0.25f, absOffset)
              rotationY = -pageOffset * 10f
              cameraDistance = 12f * density
            },
          contentAlignment = Alignment.Center,
        ) {
          when (page) {
            0 -> CinemaSlideVisual(pageOffset = pageOffset)
            1 -> DiscoverSlideVisual(pageOffset = pageOffset)
            else -> PrivateCinemaSlideVisual(pageOffset = pageOffset)
          }
        }
      }

      // Pinned bottom thumb-zone copy & controls
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 520.dp)
          .padding(horizontal = 24.dp)
          .padding(bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        // Eyebrow pill + Headline + Subtitle animated on slide change
        AnimatedContent(
          targetState = currentPage,
          transitionSpec = {
            val forward = targetState >= initialState
            val slideIn = slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { width ->
              if (forward) width / 4 else -width / 4
            } + fadeIn(tween(260))
            val slideOut = slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { width ->
              if (forward) -width / 4 else width / 4
            } + fadeOut(tween(180))
            slideIn togetherWith slideOut
          },
          label = "onboarding_copy",
        ) { page ->
          val slide = onboardingSlides[page]
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
              shape = CircleShape,
              color = MoOrangePrimary.copy(alpha = 0.16f),
              border = androidx.compose.foundation.BorderStroke(1.dp, MoOrangePrimary.copy(alpha = 0.35f)),
            ) {
              Text(
                text = slide.eyebrow,
                style = MaterialTheme.typography.labelSmall.copy(
                  fontWeight = FontWeight.Bold,
                  letterSpacing = 1.2.sp,
                ),
                color = MoOrangeSecondary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
              )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
              text = slide.title,
              style = MaterialTheme.typography.displaySmall.copy(
                fontSize = 27.sp,
                lineHeight = 33.sp,
                fontWeight = FontWeight.Bold,
              ),
              color = MoTextPrimary,
              textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
              text = slide.subtitle,
              style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 23.sp),
              color = MoTextSecondary,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(horizontal = 6.dp),
            )
          }
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Live-interpolated tappable progress pills
        Row(
          horizontalArrangement = Arrangement.spacedBy(2.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          repeat(onboardingSlides.size) { index ->
            val proximity = (1f - abs(pagePosition - index)).coerceIn(0f, 1f)
            val dotWidth = lerpFloat(8f, 30f, proximity).dp
            val dotColor = lerpColor(MoBorderSubtle, MoOrangePrimary, proximity)
            Box(
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .clickable {
                  scope.launch {
                    pagerState.animateScrollToPage(
                      page = index,
                      animationSpec = tween(420, easing = FastOutSlowInEasing),
                    )
                  }
                }
                .padding(horizontal = 4.dp, vertical = 10.dp),
              contentAlignment = Alignment.Center,
            ) {
              Box(
                modifier = Modifier
                  .height(6.dp)
                  .width(dotWidth)
                  .clip(CircleShape)
                  .background(dotColor),
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Primary thumb-zone action button
        Button(
          onClick = {
            if (!isLastPage) {
              scope.launch {
                pagerState.animateScrollToPage(
                  page = currentPage + 1,
                  animationSpec = tween(420, easing = FastOutSlowInEasing),
                )
              }
            } else {
              onConnectTelegram()
            }
          },
          shape = CircleShape,
          colors = ButtonDefaults.buttonColors(
            containerColor = MoOrangePrimary,
            contentColor = MoBackground,
          ),
          contentPadding = PaddingValues(horizontal = 24.dp, vertical = 15.dp),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .testTag("onboarding_next_button"),
        ) {
          AnimatedContent(
            targetState = isLastPage,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            label = "cta_content",
          ) { last ->
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (last) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.Send,
                  contentDescription = null,
                  tint = MoBackground,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = "Connect Telegram",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                  color = MoBackground,
                )
              } else {
                Text(
                  text = "Next",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                  color = MoBackground,
                )
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                  contentDescription = null,
                  tint = MoBackground,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }

        // Gentle privacy reassurance on the final slide
        AnimatedVisibility(
          visible = isLastPage,
          enter = fadeIn(tween(280)),
          exit = fadeOut(tween(160)),
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
              horizontalArrangement = Arrangement.Center,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = MoSuccess,
                modifier = Modifier.size(14.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Private to your phone. Only you control what you watch.",
                style = MaterialTheme.typography.bodySmall,
                color = MoTextSecondary,
                textAlign = TextAlign.Center,
              )
            }
          }
        }
      }
    }
  }
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float {
  val t = fraction.coerceIn(0f, 1f)
  return start + (stop - start) * t
}

@Composable
fun OnboardingStepOneScreen(onNext: () -> Unit, onSkip: () -> Unit) {
  OnboardingFlowScreen(initialPage = 0, onSkip = onSkip, onConnectTelegram = onNext)
}

@Composable
fun OnboardingStepTwoScreen(onNext: () -> Unit, onSkip: () -> Unit) {
  OnboardingFlowScreen(initialPage = 1, onSkip = onSkip, onConnectTelegram = onNext)
}

@Composable
fun OnboardingStepThreeScreen(onContinueWithTelegram: () -> Unit) {
  OnboardingFlowScreen(initialPage = 2, onSkip = onContinueWithTelegram, onConnectTelegram = onContinueWithTelegram)
}
