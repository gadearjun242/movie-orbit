package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.R
import com.example.model.Movie
import com.example.model.MovieAvailability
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
import com.example.ui.theme.MoWarning
import java.util.Locale

@Composable
fun MovieOrbitWordmark(modifier: Modifier = Modifier, showBadge: Boolean = true) {
  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (showBadge) {
      Box(
        modifier = Modifier
          .size(40.dp)
          .clip(CircleShape)
          .background(
            Brush.radialGradient(
              colors = listOf(
                MoOrangePrimary.copy(alpha = 0.24f),
                MoSurfaceSecondary,
                MoSurfaceRaised,
              )
            )
          )
          .border(1.5.dp, MoOrangePrimary.copy(alpha = 0.55f), CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          painter = painterResource(id = R.drawable.ic_movieorbit_emblem),
          contentDescription = "MovieOrbit Emblem",
          tint = Color.Unspecified,
          modifier = Modifier.size(25.dp),
        )
      }
    }
    Text(
      text = buildAnnotatedString {
        withStyle(SpanStyle(color = MoTextPrimary, fontWeight = FontWeight.Bold)) {
          append("Movie")
        }
        withStyle(SpanStyle(color = MoOrangePrimary, fontWeight = FontWeight.Bold)) {
          append("Orbit")
        }
      },
      style = MaterialTheme.typography.titleLarge.copy(
        fontSize = 22.sp,
        lineHeight = 24.sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
      ),
    )
  }
}

@Composable
fun MovieOrbitBrandTopBar(
  onSearchClick: () -> Unit,
  modifier: Modifier = Modifier,
  searchHighlighted: Boolean = false,
  onDownloadsClick: (() -> Unit)? = null,
  activeDownloadsCount: Int = 0,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .statusBarsPadding()
      .padding(horizontal = 20.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    MovieOrbitWordmark()
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (onDownloadsClick != null) {
        Surface(
          onClick = onDownloadsClick,
          shape = CircleShape,
          color = MoSurfaceRaised,
          border = BorderStroke(
            width = 1.dp,
            color = if (activeDownloadsCount > 0) MoOrangePrimary else MoBorderSubtle,
          ),
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(44.dp)
            .testTag("top_bar_downloads_button"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Filled.Download,
              contentDescription = "Open downloads",
              tint = if (activeDownloadsCount > 0) MoOrangePrimary else MoTextPrimary,
              modifier = Modifier.size(20.dp),
            )
            if (activeDownloadsCount > 0) {
              Box(
                modifier = Modifier
                  .align(Alignment.TopEnd)
                  .padding(top = 7.dp, end = 7.dp)
                  .size(9.dp)
                  .clip(CircleShape)
                  .background(MoOrangePrimary)
                  .border(1.5.dp, MoSurfaceRaised, CircleShape),
              )
            }
          }
        }
      }

      Surface(
        onClick = onSearchClick,
        shape = CircleShape,
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, if (searchHighlighted) MoOrangePrimary else MoBorderSubtle),
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .size(44.dp)
          .testTag("top_bar_search_button"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = "Search movies",
            tint = if (searchHighlighted) MoOrangePrimary else MoTextPrimary,
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }
  }
}

@Composable
fun SubScreenTopBar(
  title: String,
  onBackClick: () -> Unit,
  modifier: Modifier = Modifier,
  trailingActionLabel: String? = null,
  trailingActionColor: Color = MoTextSecondary,
  onTrailingActionClick: (() -> Unit)? = null,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .statusBarsPadding()
      .padding(horizontal = 20.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      modifier = Modifier.weight(1f),
    ) {
      Surface(
        onClick = onBackClick,
        shape = CircleShape,
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .size(44.dp)
          .testTag("back_button"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Navigate back",
            tint = MoTextPrimary,
            modifier = Modifier.size(20.dp),
          )
        }
      }
      Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        color = MoTextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    if (trailingActionLabel != null && onTrailingActionClick != null) {
      Text(
        text = trailingActionLabel,
        style = MaterialTheme.typography.labelLarge,
        color = trailingActionColor,
        modifier = Modifier
          .clip(RoundedCornerShape(8.dp))
          .clickable(onClick = onTrailingActionClick)
          .padding(horizontal = 10.dp, vertical = 8.dp)
          .testTag("top_bar_trailing_action"),
      )
    }
  }
}

enum class BottomNavTab(val label: String) {
  HOME("Home"),
  MOVIES("Movies"),
  SEARCH("Search"),
  FAVORITES("Favorites"),
  PROFILE("Profile"),
}

@Composable
fun MovieOrbitBottomBar(
  selectedTab: BottomNavTab,
  onTabSelected: (BottomNavTab) -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      .background(Color(0xFF10151D))
      .navigationBarsPadding(),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(1.dp)
        .background(MoBorderSubtle)
        .align(Alignment.TopCenter),
    )
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(68.dp)
        .padding(horizontal = 8.dp),
      horizontalArrangement = Arrangement.SpaceAround,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      BottomNavItem(
        label = "Home",
        selected = selectedTab == BottomNavTab.HOME,
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home,
        onClick = { onTabSelected(BottomNavTab.HOME) },
      )
      BottomNavItem(
        label = "Movies",
        selected = selectedTab == BottomNavTab.MOVIES,
        selectedIcon = Icons.Filled.Movie,
        unselectedIcon = Icons.Outlined.Movie,
        onClick = { onTabSelected(BottomNavTab.MOVIES) },
      )

      // Raised signature circular orange Search action
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
          .offset(y = (-12).dp)
          .clickable { onTabSelected(BottomNavTab.SEARCH) }
          .testTag("bottom_nav_search"),
      ) {
        Box(
          modifier = Modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(MoOrangePrimary)
            .border(3.dp, MoBackground, CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = "Search",
            tint = MoBackground,
            modifier = Modifier.size(24.dp),
          )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = "Search",
          style = MaterialTheme.typography.labelSmall,
          color = if (selectedTab == BottomNavTab.SEARCH) MoOrangePrimary else MoTextSecondary,
        )
      }

      BottomNavItem(
        label = "Favorites",
        selected = selectedTab == BottomNavTab.FAVORITES,
        selectedIcon = Icons.Filled.Favorite,
        unselectedIcon = Icons.Outlined.FavoriteBorder,
        onClick = { onTabSelected(BottomNavTab.FAVORITES) },
      )
      BottomNavItem(
        label = "Profile",
        selected = selectedTab == BottomNavTab.PROFILE,
        selectedIcon = Icons.Filled.Person,
        unselectedIcon = Icons.Outlined.Person,
        onClick = { onTabSelected(BottomNavTab.PROFILE) },
      )
    }
  }
}

@Composable
private fun BottomNavItem(
  label: String,
  selected: Boolean,
  selectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
  unselectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
  onClick: () -> Unit,
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
    modifier = Modifier
      .minimumInteractiveComponentSize()
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 10.dp, vertical = 6.dp)
      .testTag("bottom_nav_${label.lowercase()}"),
  ) {
    Icon(
      imageVector = if (selected) selectedIcon else unselectedIcon,
      contentDescription = label,
      tint = if (selected) MoOrangePrimary else MoTextSecondary,
      modifier = Modifier.size(22.dp),
    )
    Spacer(modifier = Modifier.height(3.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = if (selected) MoOrangePrimary else MoTextSecondary,
    )
  }
}

@Composable
fun MovieOrbitPrimaryButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  containerColor: Color = MoOrangePrimary,
  contentColor: Color = MoBackground,
  leadingIcon: (@Composable () -> Unit)? = null,
) {
  Button(
    onClick = onClick,
    enabled = enabled,
    shape = CircleShape,
    colors = ButtonDefaults.buttonColors(
      containerColor = containerColor,
      contentColor = contentColor,
      disabledContainerColor = MoSurfaceSecondary,
      disabledContentColor = MoTextMuted,
    ),
    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
    modifier = modifier
      .height(54.dp)
      .minimumInteractiveComponentSize(),
  ) {
    if (leadingIcon != null) {
      leadingIcon()
      Spacer(modifier = Modifier.width(8.dp))
    }
    Text(
      text = text,
      style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
    )
  }
}

@Composable
fun MovieOrbitSecondaryButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  contentColor: Color = MoTextPrimary,
  leadingIcon: (@Composable () -> Unit)? = null,
) {
  OutlinedButton(
    onClick = onClick,
    enabled = enabled,
    shape = CircleShape,
    border = BorderStroke(1.dp, MoBorderSubtle),
    colors = ButtonDefaults.outlinedButtonColors(
      containerColor = MoSurfaceSecondary,
      contentColor = contentColor,
    ),
    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
    modifier = modifier
      .height(52.dp)
      .minimumInteractiveComponentSize(),
  ) {
    if (leadingIcon != null) {
      leadingIcon()
      Spacer(modifier = Modifier.width(8.dp))
    }
    Text(
      text = text,
      style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
    )
  }
}

@Composable
fun MovieOrbitFilterChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    shape = CircleShape,
    color = if (selected) MoOrangePrimary else MoSurfaceSecondary,
    border = if (selected) null else BorderStroke(1.dp, MoBorderSubtle),
    modifier = modifier.minimumInteractiveComponentSize(),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge.copy(
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      ),
      color = if (selected) MoBackground else MoTextSecondary,
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
    )
  }
}

@Composable
fun OrbitPosterArtwork(
  title: String,
  imageUrl: String? = null,
  modifier: Modifier = Modifier,
  showCaptionOverlay: Boolean = true,
) {
  Box(modifier = modifier.background(MoSurfaceRaised)) {
    if (!imageUrl.isNullOrBlank()) {
      val context = LocalContext.current
      val imageRequest = remember(imageUrl) {
        ImageRequest.Builder(context)
          .data(imageUrl)
          .memoryCacheKey(imageUrl)
          .diskCacheKey(imageUrl)
          .precision(Precision.INEXACT)
          .allowHardware(true)
          .crossfade(180)
          .build()
      }
      AsyncImage(
        model = imageRequest,
        contentDescription = "$title artwork",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(
          brush = Brush.linearGradient(
            colors = listOf(Color(0xFF1A2A38), Color(0xFF111822), Color(0xFF0D1117)),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
          )
        )
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(MoOrangePrimary.copy(alpha = 0.55f), Color.Transparent),
            center = Offset(size.width * 0.65f, size.height * 0.35f),
            radius = size.width * 0.65f,
          ),
          center = Offset(size.width * 0.65f, size.height * 0.35f),
          radius = size.width * 0.65f,
        )
        drawCircle(
          color = Color.White.copy(alpha = 0.14f),
          radius = size.width * 0.72f,
          center = Offset(size.width * 0.35f, size.height * 0.78f),
          style = Stroke(width = 1.5f),
        )
        drawCircle(
          color = MoOrangeSecondary.copy(alpha = 0.22f),
          radius = size.width * 0.58f,
          center = Offset(size.width * 0.35f, size.height * 0.78f),
          style = Stroke(width = 1.2f),
        )
        val wave = Path().apply {
          moveTo(0f, size.height * 0.78f)
          cubicTo(
            size.width * 0.35f,
            size.height * 0.66f,
            size.width * 0.68f,
            size.height * 0.88f,
            size.width,
            size.height * 0.75f,
          )
          lineTo(size.width, size.height)
          lineTo(0f, size.height)
          close()
        }
        drawPath(path = wave, color = Color(0xFF0B0F15).copy(alpha = 0.88f))
      }
      if (showCaptionOverlay) {
        Column(
          modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(12.dp),
        ) {
          Text(
            text = "MOVIEORBIT",
            style = MaterialTheme.typography.labelSmall.copy(
              letterSpacing = 0.8.sp,
              fontWeight = FontWeight.Bold,
            ),
            color = MoTextPrimary.copy(alpha = 0.9f),
          )
          Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MoTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
fun MoviePosterCard(
  movie: Movie,
  onClick: () -> Unit,
  onFavoriteToggle: () -> Unit,
  modifier: Modifier = Modifier,
  cardWidth: Dp? = null,
) {
  Column(
    modifier = (if (cardWidth != null) modifier.width(cardWidth) else modifier.fillMaxWidth())
      .clickable(onClick = onClick)
      .testTag("movie_poster_card_${movie.id}"),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(2f / 3f)
        .clip(RoundedCornerShape(16.dp))
        .border(1.dp, MoBorderSubtle, RoundedCornerShape(16.dp)),
    ) {
      OrbitPosterArtwork(
        title = movie.title,
        imageUrl = movie.posterUrl,
        modifier = Modifier.fillMaxSize(),
      )
      val topQuality = remember(movie.videoQualities) { bestQualityBadgeLabel(movie) }
      if (topQuality != null) {
        QualityBadgePill(
          label = topQuality,
          modifier = Modifier
            .align(Alignment.TopStart)
            .padding(8.dp),
        )
      }
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .align(Alignment.TopEnd)
          .size(48.dp)
          .clip(CircleShape)
          .clickable(onClick = onFavoriteToggle),
      ) {
        Surface(
          shape = CircleShape,
          color = Color(0xCC171D26),
          border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
          modifier = Modifier.size(34.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (movie.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
              contentDescription = if (movie.isFavorite) "Remove from favorites" else "Add to favorites",
              tint = if (movie.isFavorite) MoOrangePrimary else MoTextPrimary,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }
    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text = movie.title,
      style = MaterialTheme.typography.titleMedium,
      color = MoTextPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(modifier = Modifier.height(2.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        text = String.format(Locale.US, "%.1f", movie.ratingOutOfFive),
        style = MaterialTheme.typography.bodySmall,
        color = MoTextPrimary,
      )
      Spacer(modifier = Modifier.width(3.dp))
      Icon(
        imageVector = Icons.Filled.Star,
        contentDescription = null,
        tint = MoOrangePrimary,
        modifier = Modifier.size(13.dp),
      )
      Text(
        text = " · ${movie.releaseYear}",
        style = MaterialTheme.typography.bodySmall,
        color = MoTextMuted,
      )
    }
  }
}

fun bestQualityBadgeLabel(movie: Movie): String? {
  if (movie.videoQualities.isEmpty()) return null
  fun rank(label: String): Int {
    val l = label.lowercase(Locale.US)
    return when {
      "4k" in l || "2160" in l -> 5
      "1440" in l || "2k" in l -> 4
      "1080" in l -> 3
      "720" in l -> 2
      "480" in l -> 1
      else -> 0
    }
  }
  val best = movie.videoQualities.maxByOrNull { rank(it.qualityLabel) }?.qualityLabel?.trim().orEmpty()
  if (best.isEmpty()) return null
  return when {
    "2160" in best || best.equals("4K", ignoreCase = true) -> "4K"
    else -> best
  }
}

@Composable
fun QualityBadgePill(label: String, modifier: Modifier = Modifier) {
  val isUltraHd = label.equals("4K", ignoreCase = true) || label.contains("2160")
  Box(
    modifier = modifier
      .clip(RoundedCornerShape(6.dp))
      .background(if (isUltraHd) MoOrangePrimary.copy(alpha = 0.9f) else Color(0xCC0D1117))
      .border(
        width = 0.75.dp,
        color = if (isUltraHd) MoOrangePrimary else Color.White.copy(alpha = 0.22f),
        shape = RoundedCornerShape(6.dp),
      )
      .padding(horizontal = 6.dp, vertical = 2.dp),
  ) {
    Text(
      text = label.uppercase(Locale.US),
      style = MaterialTheme.typography.labelSmall.copy(
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.4.sp,
      ),
      color = if (isUltraHd) MoBackground else MoTextPrimary,
    )
  }
}

@Composable
fun AvailabilityBadgePill(availability: MovieAvailability, modifier: Modifier = Modifier) {
  val (label, bg, fg) = when (availability) {
    MovieAvailability.AVAILABLE_IN_CHANNEL -> Triple("Available", MoSuccess.copy(alpha = 0.16f), MoSuccess)
    MovieAvailability.DELIVERY_PENDING -> Triple("Preparing", MoWarning.copy(alpha = 0.16f), MoWarning)
    MovieAvailability.CATALOGUE_ONLY -> Triple("Info only", MoSurfaceSecondary, MoTextSecondary)
    MovieAvailability.UNAVAILABLE -> Triple("Unavailable", MoSurfaceSecondary, MoTextMuted)
  }
  Box(
    modifier = modifier
      .clip(CircleShape)
      .background(bg)
      .padding(horizontal = 10.dp, vertical = 4.dp),
  ) {
    Text(text = label, style = MaterialTheme.typography.labelSmall, color = fg)
  }
}
