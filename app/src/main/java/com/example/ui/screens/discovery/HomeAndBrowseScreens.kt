package com.example.ui.screens.discovery

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ads.UnityAdsManager
import com.example.model.BackendConnectionConfig
import com.example.model.Movie
import com.example.model.MovieAvailability
import com.example.model.MovieSortOption
import com.example.network.AdCampaignDto
import com.example.ui.components.FilterSortBottomSheet
import com.example.ui.components.HomeLoadingSkeleton
import com.example.ui.components.MovieOrbitBrandTopBar
import com.example.ui.components.MovieOrbitEmptyState
import com.example.ui.components.MovieOrbitErrorState
import com.example.ui.components.MovieOrbitFilterChip
import com.example.ui.components.MovieOrbitPrimaryButton
import com.example.ui.components.MovieOrbitSmartBannerSlot
import com.example.ui.components.MoviePosterCard
import com.example.ui.components.OrbitPosterArtwork
import com.example.ui.components.QualityBadgePill
import com.example.ui.components.bestQualityBadgeLabel
import com.example.ui.theme.MoBackground
import com.example.ui.theme.MoBorderSubtle
import com.example.ui.theme.MoOrangePrimary
import com.example.ui.theme.MoSurfaceRaised
import com.example.ui.theme.MoSurfaceSecondary
import com.example.ui.theme.MoTextMuted
import com.example.ui.theme.MoTextPrimary
import com.example.ui.theme.MoTextSecondary
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
  movies: List<Movie>,
  recommendedMovies: List<Movie> = emptyList(),
  bannerAd: AdCampaignDto? = null,
  onAdImpression: (AdCampaignDto) -> Unit = {},
  onAdClick: (AdCampaignDto) -> Unit = {},
  isLoading: Boolean,
  isRefreshing: Boolean = false,
  isOffline: Boolean,
  backendStatus: BackendConnectionConfig,
  activeDownloadsCount: Int = 0,
  onDownloadsClick: () -> Unit = {},
  onRefresh: () -> Unit = {},
  onSearchClick: () -> Unit,
  onMovieClick: (String) -> Unit,
  onWatchMovieClick: (String) -> Unit,
  onFavoriteToggle: (String) -> Unit,
  onSeeAllMoviesClick: () -> Unit,
  onOpenSettingsClick: () -> Unit,
  onOpenFavoritesClick: () -> Unit,
  onRetryConnection: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val featuredMovies = remember(movies) {
    movies.filter { it.isFeatured }.ifEmpty { movies.take(3) }
  }
  val recommendedRail = remember(recommendedMovies, movies) {
    recommendedMovies.ifEmpty { movies.sortedByDescending { it.ratingOutOfFive } }
  }
  val newReleases = remember(movies) {
    movies.sortedByDescending { it.releaseYear }
  }
  var featuredIndex by remember { mutableIntStateOf(0) }
  val unityAdsInitialized by UnityAdsManager.isInitialized.collectAsState()

  LaunchedEffect(featuredMovies.size) {
    if (featuredMovies.size <= 1) return@LaunchedEffect
    while (true) {
      kotlinx.coroutines.delay(4_500L)
      featuredIndex = (featuredIndex + 1) % featuredMovies.size
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MoBackground),
  ) {
    MovieOrbitBrandTopBar(
      onSearchClick = onSearchClick,
      onDownloadsClick = onDownloadsClick,
      activeDownloadsCount = activeDownloadsCount,
    )

    PullToRefreshBox(
      isRefreshing = isRefreshing,
      onRefresh = onRefresh,
      modifier = Modifier.fillMaxSize(),
    ) {
      when {
        isLoading && movies.isEmpty() -> {
          HomeLoadingSkeleton(modifier = Modifier.padding(top = 8.dp))
        }
        isOffline && movies.isEmpty() -> {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.Center,
          ) {
            MovieOrbitErrorState(
              statusChip = "Offline",
              title = "No internet connection",
              subtitle = "Check your Wi-Fi or mobile data and try again to browse your MovieOrbit collection.",
              onRetryClick = onRetryConnection,
              secondaryLabel = "View saved favorites",
              onSecondaryClick = onOpenFavoritesClick,
            )
          }
        }
        movies.isEmpty() -> {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.Center,
          ) {
            MovieOrbitEmptyState(
              icon = if (backendStatus.isBackendReachable) Icons.Filled.Movie else Icons.Filled.CloudOff,
              title = if (backendStatus.isBackendReachable) {
                "No movies published yet"
              } else {
                "Connect MovieOrbit to start"
              },
              subtitle = if (backendStatus.isBackendReachable) {
                "You're connected to MovieOrbit. Pull down to refresh or check back as new releases are added."
              } else {
                "Connect to MovieOrbit in Settings and link your Telegram account to start discovering and watching movies."
              },
              primaryCtaLabel = "Open settings",
              onPrimaryCtaClick = onOpenSettingsClick,
              secondaryCtaLabel = "Browse filters",
              onSecondaryCtaClick = onSeeAllMoviesClick,
            )
          }
        }
        else -> {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
          ) {
          if (featuredMovies.isNotEmpty()) {
            val activeFeatured = featuredMovies[featuredIndex.coerceIn(featuredMovies.indices)]
            item(key = "hero", contentType = "hero") {
              FeaturedHeroCard(
                movie = activeFeatured,
                totalCount = featuredMovies.size,
                activeIndex = featuredIndex.coerceIn(featuredMovies.indices),
                onSelectIndex = { featuredIndex = it },
                onCardClick = { onMovieClick(activeFeatured.id) },
                onWatchClick = {
                  if (activeFeatured.availability == MovieAvailability.AVAILABLE_IN_CHANNEL) {
                    onWatchMovieClick(activeFeatured.id)
                  } else {
                    onMovieClick(activeFeatured.id)
                  }
                },
              )
            }
          }

          if (bannerAd != null || unityAdsInitialized) {
            item(key = "banner_ad", contentType = "banner_ad") {
              Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                MovieOrbitSmartBannerSlot(
                  campaign = bannerAd,
                  onImpression = onAdImpression,
                  onClickAd = onAdClick,
                )
              }
            }
          }

          item(key = "rail_trending", contentType = "movie_rail") {
            MovieRailSection(
              title = "Trending Now",
              movies = movies,
              onSeeAllClick = onSeeAllMoviesClick,
              onMovieClick = onMovieClick,
              onFavoriteToggle = onFavoriteToggle,
            )
          }

          item(key = "rail_recommended", contentType = "movie_rail") {
            MovieRailSection(
              title = "Recommended for You",
              movies = recommendedRail,
              onSeeAllClick = onSeeAllMoviesClick,
              onMovieClick = onMovieClick,
              onFavoriteToggle = onFavoriteToggle,
            )
          }

          item(key = "rail_new_releases", contentType = "movie_rail") {
            MovieRailSection(
              title = "New Releases",
              movies = newReleases,
              onSeeAllClick = onSeeAllMoviesClick,
              onMovieClick = onMovieClick,
              onFavoriteToggle = onFavoriteToggle,
            )
          }
          }
        }
      }
    }
  }
}

@Composable
private fun FeaturedHeroCard(
  movie: Movie,
  totalCount: Int,
  activeIndex: Int,
  onSelectIndex: (Int) -> Unit,
  onCardClick: () -> Unit,
  onWatchClick: () -> Unit,
) {
  Column(
    modifier = Modifier.padding(horizontal = 20.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Crossfade(
      targetState = movie,
      animationSpec = tween(durationMillis = 420),
      label = "featured_hero_crossfade",
    ) { heroMovie ->
      val topQuality = remember(heroMovie.videoQualities) { bestQualityBadgeLabel(heroMovie) }
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(224.dp)
          .clip(RoundedCornerShape(22.dp))
          .border(1.dp, MoBorderSubtle, RoundedCornerShape(22.dp))
          .clickable(onClick = onCardClick)
          .testTag("home_featured_hero"),
      ) {
        OrbitPosterArtwork(
          title = heroMovie.title,
          imageUrl = heroMovie.backdropUrl ?: heroMovie.posterUrl,
          modifier = Modifier.fillMaxSize(),
          showCaptionOverlay = false,
        )
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color(0xCC0D1117), Color(0xF20D1117)),
              )
            ),
        )

        Column(
          modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(18.dp),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(MoOrangePrimary.copy(alpha = 0.22f))
                .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
              Text("FEATURED", style = MaterialTheme.typography.labelSmall, color = MoOrangePrimary)
            }
            if (topQuality != null) {
              QualityBadgePill(label = topQuality)
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = heroMovie.title,
            style = MaterialTheme.typography.headlineMedium,
            color = MoTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = heroMovie.synopsis,
            style = MaterialTheme.typography.bodySmall,
            color = MoTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.height(14.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "${heroMovie.releaseYear} · ${String.format(Locale.US, "%.1f", heroMovie.ratingOutOfFive)} ★ / 5",
              style = MaterialTheme.typography.bodySmall,
              color = MoTextPrimary,
            )
            MovieOrbitPrimaryButton(
              text = if (heroMovie.availability == MovieAvailability.AVAILABLE_IN_CHANNEL) "Watch now" else "View details",
              onClick = onWatchClick,
              leadingIcon = {
                Icon(
                  imageVector = Icons.Filled.PlayArrow,
                  contentDescription = null,
                  tint = MoBackground,
                  modifier = Modifier.size(18.dp),
                )
              },
              modifier = Modifier.height(44.dp),
            )
          }
        }
      }
    }

    if (totalCount > 1) {
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        repeat(totalCount) { idx ->
          val dotWidth by animateDpAsState(
            targetValue = if (idx == activeIndex) 20.dp else 6.dp,
            animationSpec = tween(durationMillis = 250),
            label = "hero_dot_width",
          )
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .clickable { onSelectIndex(idx) }
              .padding(horizontal = 4.dp, vertical = 10.dp),
          ) {
            Box(
              modifier = Modifier
                .height(5.dp)
                .width(dotWidth)
                .clip(CircleShape)
                .background(if (idx == activeIndex) MoOrangePrimary else MoBorderSubtle),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun MovieRailSection(
  title: String,
  movies: List<Movie>,
  onSeeAllClick: () -> Unit,
  onMovieClick: (String) -> Unit,
  onFavoriteToggle: (String) -> Unit,
) {
  Column {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(title, style = MaterialTheme.typography.headlineSmall, color = MoTextPrimary)
      Text(
        text = "See all",
        style = MaterialTheme.typography.labelLarge,
        color = MoOrangePrimary,
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .clip(RoundedCornerShape(8.dp))
          .clickable(onClick = onSeeAllClick)
          .padding(horizontal = 8.dp, vertical = 8.dp),
      )
    }
    Spacer(modifier = Modifier.height(8.dp))
    LazyRow(
      contentPadding = PaddingValues(horizontal = 20.dp),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      items(movies, key = { it.id }, contentType = { "poster_card" }) { movie ->
        MoviePosterCard(
          movie = movie,
          onClick = { onMovieClick(movie.id) },
          onFavoriteToggle = { onFavoriteToggle(movie.id) },
          cardWidth = 148.dp,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoviesBrowseScreen(
  allMovies: List<Movie>,
  isRefreshing: Boolean = false,
  onRefresh: () -> Unit = {},
  onSearchClick: () -> Unit,
  onMovieClick: (String) -> Unit,
  onFavoriteToggle: (String) -> Unit,
  onOpenSearchFilters: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val genreTabs = listOf("All", "Action", "Adventure", "Comedy", "Drama", "Sci-Fi", "Thriller", "Animation")
  var selectedGenre by remember { mutableStateOf("All") }
  var selectedSort by remember { mutableStateOf(MovieSortOption.POPULAR) }
  var showFilterSheet by remember { mutableStateOf(false) }

  val filteredMovies = remember(allMovies, selectedGenre, selectedSort) {
    val byGenre = if (selectedGenre == "All") {
      allMovies
    } else {
      allMovies.filter { it.genres.contains(selectedGenre) }
    }
    when (selectedSort) {
      MovieSortOption.TOP_RATED -> byGenre.sortedByDescending { it.ratingOutOfFive }
      MovieSortOption.LATEST -> byGenre.sortedByDescending { it.releaseYear }
      else -> byGenre
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MoBackground),
  ) {
    MovieOrbitBrandTopBar(onSearchClick = onSearchClick)

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text("Movies", style = MaterialTheme.typography.displaySmall, color = MoTextPrimary)
      Surface(
        onClick = { showFilterSheet = true },
        shape = CircleShape,
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
        modifier = Modifier.testTag("browse_filters_button"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Tune,
            contentDescription = null,
            tint = MoOrangePrimary,
            modifier = Modifier.size(16.dp),
          )
          Text("Filters", style = MaterialTheme.typography.labelLarge, color = MoTextPrimary)
        }
      }
    }

    Spacer(modifier = Modifier.height(14.dp))

    LazyRow(
      contentPadding = PaddingValues(horizontal = 20.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      items(genreTabs, key = { it }, contentType = { "genre_chip" }) { genre ->
        MovieOrbitFilterChip(
          label = genre,
          selected = selectedGenre == genre,
          onClick = { selectedGenre = genre },
        )
      }
    }

    Spacer(modifier = Modifier.height(14.dp))

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(MovieSortOption.POPULAR, MovieSortOption.TOP_RATED, MovieSortOption.LATEST).forEach { sort ->
          val active = selectedSort == sort
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .clip(CircleShape)
              .background(if (active) MoSurfaceSecondary else Color.Transparent)
              .clickable { selectedSort = sort }
              .padding(horizontal = 14.dp, vertical = 8.dp),
          ) {
            Text(
              text = sort.label,
              style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
              ),
              color = if (active) MoTextPrimary else MoTextSecondary,
            )
          }
        }
      }
      Text(
        text = "${filteredMovies.size} titles",
        style = MaterialTheme.typography.bodySmall,
        color = MoTextMuted,
      )
    }

    Spacer(modifier = Modifier.height(12.dp))

    PullToRefreshBox(
      isRefreshing = isRefreshing,
      onRefresh = onRefresh,
      modifier = Modifier.fillMaxSize(),
    ) {
      if (filteredMovies.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
          contentAlignment = Alignment.Center,
        ) {
          MovieOrbitEmptyState(
            icon = Icons.Filled.Movie,
            title = "No movies available",
            subtitle = if (allMovies.isEmpty()) {
              "Published titles from your MovieOrbit catalogue will appear here once synced. Pull down to refresh."
            } else {
              "Try selecting a different genre or clearing your filters."
            },
            primaryCtaLabel = if (allMovies.isEmpty()) "Open Search Filters" else "Reset filters",
            onPrimaryCtaClick = {
              if (allMovies.isEmpty()) onOpenSearchFilters() else selectedGenre = "All"
            },
          )
        }
      } else {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
          val columns = if (maxWidth >= 600.dp) 3 else 2
          LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
          ) {
            items(filteredMovies, key = { it.id }, contentType = { "poster_card" }) { movie ->
              MoviePosterCard(
                movie = movie,
                onClick = { onMovieClick(movie.id) },
                onFavoriteToggle = { onFavoriteToggle(movie.id) },
              )
            }
          }
        }
      }
    }
  }

  if (showFilterSheet) {
    FilterSortBottomSheet(
      initialSort = selectedSort,
      initialGenres = if (selectedGenre == "All") emptySet() else setOf(selectedGenre),
      onApply = { sort, genres ->
        selectedSort = sort
        selectedGenre = genres.firstOrNull() ?: "All"
        showFilterSheet = false
      },
      onDismiss = { showFilterSheet = false },
    )
  }
}
