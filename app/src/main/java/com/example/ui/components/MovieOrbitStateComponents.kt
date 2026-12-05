package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.model.MovieSortOption
import com.example.ui.theme.MoBackground
import com.example.ui.theme.MoBorderSubtle
import com.example.ui.theme.MoError
import com.example.ui.theme.MoOrangePrimary
import com.example.ui.theme.MoSuccess
import com.example.ui.theme.MoSurfaceRaised
import com.example.ui.theme.MoSurfaceSecondary
import com.example.ui.theme.MoTextMuted
import com.example.ui.theme.MoTextPrimary
import com.example.ui.theme.MoTextSecondary

@Composable
fun MovieOrbitEmptyState(
  icon: ImageVector,
  title: String,
  subtitle: String,
  primaryCtaLabel: String? = null,
  onPrimaryCtaClick: (() -> Unit)? = null,
  secondaryCtaLabel: String? = null,
  onSecondaryCtaClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 28.dp, vertical = 36.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Box(
      modifier = Modifier
        .size(110.dp)
        .clip(CircleShape)
        .background(MoSurfaceRaised)
        .border(1.dp, MoBorderSubtle, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MoOrangePrimary,
        modifier = Modifier.size(42.dp),
      )
    }
    Spacer(modifier = Modifier.height(22.dp))
    Text(
      text = title,
      style = MaterialTheme.typography.headlineMedium,
      color = MoTextPrimary,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(10.dp))
    Text(
      text = subtitle,
      style = MaterialTheme.typography.bodyLarge,
      color = MoTextSecondary,
      textAlign = TextAlign.Center,
    )
    if (primaryCtaLabel != null && onPrimaryCtaClick != null) {
      Spacer(modifier = Modifier.height(24.dp))
      MovieOrbitPrimaryButton(
        text = primaryCtaLabel,
        onClick = onPrimaryCtaClick,
        modifier = Modifier.fillMaxWidth(),
      )
    }
    if (secondaryCtaLabel != null && onSecondaryCtaClick != null) {
      Spacer(modifier = Modifier.height(12.dp))
      MovieOrbitSecondaryButton(
        text = secondaryCtaLabel,
        onClick = onSecondaryCtaClick,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
fun MovieOrbitErrorState(
  statusChip: String,
  title: String,
  subtitle: String,
  onRetryClick: () -> Unit,
  secondaryLabel: String? = null,
  onSecondaryClick: (() -> Unit)? = null,
  icon: ImageVector = Icons.Filled.WifiOff,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 28.dp, vertical = 32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Box(
      modifier = Modifier
        .size(96.dp)
        .clip(CircleShape)
        .background(MoSurfaceRaised)
        .border(1.dp, MoError.copy(alpha = 0.4f), CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MoError,
        modifier = Modifier.size(36.dp),
      )
    }
    Spacer(modifier = Modifier.height(16.dp))
    Box(
      modifier = Modifier
        .clip(CircleShape)
        .background(MoError.copy(alpha = 0.14f))
        .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
      Text(text = statusChip, style = MaterialTheme.typography.labelMedium, color = MoError)
    }
    Spacer(modifier = Modifier.height(14.dp))
    Text(
      text = title,
      style = MaterialTheme.typography.headlineMedium,
      color = MoTextPrimary,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text = subtitle,
      style = MaterialTheme.typography.bodyLarge,
      color = MoTextSecondary,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(22.dp))
    MovieOrbitPrimaryButton(
      text = "Try again",
      onClick = onRetryClick,
      modifier = Modifier.fillMaxWidth(),
    )
    if (secondaryLabel != null && onSecondaryClick != null) {
      Spacer(modifier = Modifier.height(12.dp))
      MovieOrbitSecondaryButton(
        text = secondaryLabel,
        onClick = onSecondaryClick,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
fun MovieOrbitSuccessBanner(
  badgeText: String,
  title: String,
  subtitle: String,
  ctaLabel: String,
  onCtaClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 28.dp, vertical = 32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Box(
      modifier = Modifier
        .size(96.dp)
        .clip(CircleShape)
        .background(MoSuccess.copy(alpha = 0.12f))
        .border(1.dp, MoSuccess.copy(alpha = 0.35f), CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .background(MoSuccess),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.Check,
          contentDescription = null,
          tint = MoBackground,
          modifier = Modifier.size(28.dp),
        )
      }
    }
    Spacer(modifier = Modifier.height(20.dp))
    Row(
      modifier = Modifier
        .clip(CircleShape)
        .background(MoSuccess.copy(alpha = 0.16f))
        .padding(horizontal = 14.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.Check,
        contentDescription = null,
        tint = MoSuccess,
        modifier = Modifier.size(14.dp),
      )
      Text(text = badgeText, style = MaterialTheme.typography.labelMedium, color = MoSuccess)
    }
    Spacer(modifier = Modifier.height(16.dp))
    Text(
      text = title,
      style = MaterialTheme.typography.headlineMedium,
      color = MoTextPrimary,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text = subtitle,
      style = MaterialTheme.typography.bodyLarge,
      color = MoTextSecondary,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(26.dp))
    MovieOrbitPrimaryButton(
      text = ctaLabel,
      onClick = onCtaClick,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

@Composable
fun HomeLoadingSkeleton(modifier: Modifier = Modifier) {
  val transition = rememberInfiniteTransition(label = "skeleton")
  val alpha by transition.animateFloat(
    initialValue = 0.35f,
    targetValue = 0.75f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 850),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "skeleton_alpha",
  )

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 20.dp)
      .alpha(alpha),
    verticalArrangement = Arrangement.spacedBy(18.dp),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(210.dp)
        .clip(RoundedCornerShape(22.dp))
        .background(MoSurfaceRaised)
        .border(1.dp, MoBorderSubtle, RoundedCornerShape(22.dp)),
    )
    Box(
      modifier = Modifier
        .width(150.dp)
        .height(20.dp)
        .clip(CircleShape)
        .background(MoSurfaceSecondary),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      repeat(3) {
        Box(
          modifier = Modifier
            .weight(1f)
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(16.dp))
            .background(MoSurfaceRaised)
            .border(1.dp, MoBorderSubtle, RoundedCornerShape(16.dp)),
        )
      }
    }
  }
}

@Composable
fun MovieOrbitConfirmationDialog(
  icon: ImageVector,
  title: String,
  message: String,
  confirmLabel: String,
  isDestructive: Boolean = true,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = MoSurfaceRaised,
      border = BorderStroke(1.dp, MoBorderSubtle),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        val accent = if (isDestructive) MoError else MoOrangePrimary
        Box(
          modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.16f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(26.dp),
          )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
          text = title,
          style = MaterialTheme.typography.headlineSmall,
          color = MoTextPrimary,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = message,
          style = MaterialTheme.typography.bodyMedium,
          color = MoTextSecondary,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(22.dp))
        MovieOrbitPrimaryButton(
          text = confirmLabel,
          onClick = onConfirm,
          containerColor = accent,
          contentColor = MoBackground,
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(10.dp))
        MovieOrbitSecondaryButton(
          text = "Cancel",
          onClick = onDismiss,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterSortBottomSheet(
  initialSort: MovieSortOption,
  initialGenres: Set<String>,
  onApply: (MovieSortOption, Set<String>) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var sortBy by remember { mutableStateOf(initialSort) }
  var selectedGenres by remember { mutableStateOf(initialGenres) }
  val genreOptions = listOf("Sci-Fi", "Drama", "Thriller", "Action", "Adventure", "Animation")

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MoSurfaceRaised,
    contentColor = MoTextPrimary,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 28.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Filter & sort", style = MaterialTheme.typography.headlineSmall)
        Text(
          text = "Reset",
          style = MaterialTheme.typography.labelLarge,
          color = MoOrangePrimary,
          modifier = Modifier
            .clickable {
              sortBy = MovieSortOption.POPULAR
              selectedGenres = emptySet()
            }
            .padding(8.dp),
        )
      }
      Spacer(modifier = Modifier.height(16.dp))
      Text("Sort by", style = MaterialTheme.typography.titleMedium)
      Spacer(modifier = Modifier.height(10.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        listOf(MovieSortOption.POPULAR, MovieSortOption.TOP_RATED, MovieSortOption.LATEST).forEach { opt ->
          MovieOrbitFilterChip(
            label = opt.label,
            selected = sortBy == opt,
            onClick = { sortBy = opt },
          )
        }
      }
      Spacer(modifier = Modifier.height(18.dp))
      Text("Genres", style = MaterialTheme.typography.titleMedium)
      Spacer(modifier = Modifier.height(10.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        genreOptions.forEach { genre ->
          val active = selectedGenres.contains(genre)
          MovieOrbitFilterChip(
            label = genre,
            selected = active,
            onClick = {
              selectedGenres = if (active) selectedGenres - genre else selectedGenres + genre
            },
          )
        }
      }
      Spacer(modifier = Modifier.height(24.dp))
      MovieOrbitPrimaryButton(
        text = "Apply filters",
        onClick = { onApply(sortBy, selectedGenres) },
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhyTelegramBottomSheet(onDismiss: () -> Unit) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MoSurfaceRaised,
    contentColor = MoTextPrimary,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(imageVector = Icons.Filled.Lock, contentDescription = null, tint = MoSuccess)
        Text("Why Telegram & Personal Channels?", style = MaterialTheme.typography.headlineSmall)
      }
      Text(
        text = "1. Sign-in uses official Telegram verification so you never enter your Telegram password or login code into a MovieOrbit form.",
        style = MaterialTheme.typography.bodyMedium,
        color = MoTextSecondary,
      )
      Text(
        text = "2. With your explicit consent, MovieOrbit sets up one private Telegram channel belonging only to you and grants the MovieOrbit bot post-only permission.",
        style = MaterialTheme.typography.bodyMedium,
        color = MoTextSecondary,
      )
      Text(
        text = "3. Your session tokens are encrypted on this device with Android Keystore, and Telegram API credentials stay exclusively on MovieOrbit servers.",
        style = MaterialTheme.typography.bodyMedium,
        color = MoTextSecondary,
      )
      Spacer(modifier = Modifier.height(6.dp))
      MovieOrbitPrimaryButton(
        text = "Got it",
        onClick = onDismiss,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}
