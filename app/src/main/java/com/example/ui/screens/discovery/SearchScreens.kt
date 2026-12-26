package com.example.ui.screens.discovery

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.model.Movie
import com.example.model.MovieSortOption
import com.example.model.SearchFilterState
import com.example.ui.components.AvailabilityBadgePill
import com.example.ui.components.MovieOrbitBrandTopBar
import com.example.ui.components.MovieOrbitEmptyState
import com.example.ui.components.MovieOrbitFilterChip
import com.example.ui.components.MovieOrbitPrimaryButton
import com.example.ui.components.OrbitPosterArtwork
import com.example.ui.components.QualityBadgePill
import com.example.ui.components.SubScreenTopBar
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
  query: String,
  recentSearches: List<String>,
  popularMovies: List<Movie>,
  liveResults: List<Movie> = emptyList(),
  isSearchingRemote: Boolean = false,
  onQueryChange: (String) -> Unit,
  onSubmitSearch: (String) -> Unit,
  onRemoveRecentSearch: (String) -> Unit,
  onClearRecentSearches: () -> Unit,
  onMovieClick: (String) -> Unit,
  onFavoriteToggle: (String) -> Unit = {},
  onOpenAllResults: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MoBackground),
  ) {
    MovieOrbitBrandTopBar(onSearchClick = { onSubmitSearch(query) }, searchHighlighted = true)

    Column(
      modifier = Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp),
    ) {
      Text("Search", style = MaterialTheme.typography.displaySmall, color = MoTextPrimary)
      Spacer(modifier = Modifier.height(14.dp))

      SearchInputPill(
        query = query,
        onQueryChange = onQueryChange,
        onSubmit = { onSubmitSearch(query) },
      )

      if (isSearchingRemote) {
        Spacer(modifier = Modifier.height(10.dp))
        LinearProgressIndicator(
          color = MoOrangePrimary,
          trackColor = MoSurfaceSecondary,
          modifier = Modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(CircleShape),
        )
      }

      Spacer(modifier = Modifier.height(20.dp))

      if (query.trim().isNotEmpty()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Matching movies (${liveResults.size})",
            style = MaterialTheme.typography.headlineSmall,
            color = MoTextPrimary,
          )
          Text(
            text = "All & filters",
            style = MaterialTheme.typography.labelLarge,
            color = MoOrangePrimary,
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .clickable(onClick = onOpenAllResults)
              .padding(horizontal = 6.dp, vertical = 4.dp),
          )
        }
        Spacer(modifier = Modifier.height(12.dp))
        if (liveResults.isEmpty()) {
          MovieOrbitEmptyState(
            icon = Icons.Filled.Search,
            title = if (isSearchingRemote) "Searching MovieOrbit..." else "No matching movies yet",
            subtitle = if (isSearchingRemote) {
              "Checking the MovieOrbit catalogue for \"${query.trim()}\"..."
            } else {
              "No titles matched \"${query.trim()}\". Try another keyword or open full filters."
            },
          )
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            liveResults.take(20).forEach { movie ->
              Surface(
                onClick = { onMovieClick(movie.id) },
                shape = RoundedCornerShape(16.dp),
                color = MoSurfaceRaised,
                border = BorderStroke(1.dp, MoBorderSubtle),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  OrbitPosterArtwork(
                    title = movie.title,
                    imageUrl = movie.posterUrl,
                    modifier = Modifier
                      .size(width = 56.dp, height = 78.dp)
                      .clip(RoundedCornerShape(10.dp)),
                    showCaptionOverlay = false,
                  )
                  Spacer(modifier = Modifier.width(14.dp))
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(movie.title, style = MaterialTheme.typography.titleMedium, color = MoTextPrimary)
                    Text(
                      text = "${movie.releaseYear} · ${movie.genres.firstOrNull().orEmpty()} · ${String.format(Locale.US, "%.1f", movie.ratingOutOfFive)} ★ / 5",
                      style = MaterialTheme.typography.bodySmall,
                      color = MoTextSecondary,
                    )
                    AvailabilityBadgePill(movie.availability)
                  }
                  IconButton(onClick = { onFavoriteToggle(movie.id) }) {
                    Icon(
                      imageVector = if (movie.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                      contentDescription = "Toggle favorite",
                      tint = if (movie.isFavorite) MoOrangePrimary else MoTextMuted,
                    )
                  }
                }
              }
            }
          }
        }
      } else {
        if (recentSearches.isNotEmpty()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Recent searches", style = MaterialTheme.typography.headlineSmall, color = MoTextPrimary)
            Text(
              text = "Clear",
              style = MaterialTheme.typography.labelLarge,
              color = MoOrangePrimary,
              modifier = Modifier
                .clickable(onClick = onClearRecentSearches)
                .padding(6.dp),
            )
          }
          Spacer(modifier = Modifier.height(12.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            recentSearches.forEach { term ->
              Surface(
                onClick = {
                  onQueryChange(term)
                  onSubmitSearch(term)
                },
                shape = CircleShape,
                color = MoSurfaceRaised,
                border = BorderStroke(1.dp, MoBorderSubtle),
              ) {
                Row(
                  modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text(term, style = MaterialTheme.typography.labelLarge, color = MoTextPrimary)
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .minimumInteractiveComponentSize()
                      .clip(CircleShape)
                      .clickable { onRemoveRecentSearch(term) }
                      .padding(4.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.Close,
                      contentDescription = "Remove $term",
                      tint = MoTextSecondary,
                      modifier = Modifier.size(16.dp),
                    )
                  }
                }
              }
            }
          }
          Spacer(modifier = Modifier.height(24.dp))
        }

        Text("Popular searches", style = MaterialTheme.typography.headlineSmall, color = MoTextPrimary)
        Spacer(modifier = Modifier.height(12.dp))

        if (popularMovies.isEmpty()) {
          MovieOrbitEmptyState(
            icon = Icons.Filled.Search,
            title = "Search your movie space",
            subtitle = "Type a movie title, genre, or actor above. Results load automatically as you type.",
          )
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            popularMovies.take(6).forEach { movie ->
              Surface(
                onClick = { onMovieClick(movie.id) },
                shape = RoundedCornerShape(16.dp),
                color = MoSurfaceRaised,
                border = BorderStroke(1.dp, MoBorderSubtle),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  OrbitPosterArtwork(
                    title = movie.title,
                    imageUrl = movie.posterUrl,
                    modifier = Modifier
                      .size(width = 52.dp, height = 68.dp)
                      .clip(RoundedCornerShape(10.dp)),
                    showCaptionOverlay = false,
                  )
                  Spacer(modifier = Modifier.width(14.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(movie.title, style = MaterialTheme.typography.titleMedium, color = MoTextPrimary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                      text = "${movie.releaseYear} · ${movie.genres.firstOrNull().orEmpty()} · ${String.format(Locale.US, "%.1f", movie.ratingOutOfFive)} ★ / 5",
                      style = MaterialTheme.typography.bodySmall,
                      color = MoTextSecondary,
                    )
                  }
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                    contentDescription = null,
                    tint = MoTextSecondary,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(24.dp))
    }
  }
}

@Composable
fun SearchResultsScreen(
  filterState: SearchFilterState,
  results: List<Movie>,
  isSearchingRemote: Boolean = false,
  onBackClick: () -> Unit,
  onQueryChange: (String) -> Unit,
  onSubmitSearch: (String) -> Unit,
  onOpenFilters: () -> Unit,
  onCycleSort: () -> Unit,
  onMovieClick: (String) -> Unit,
  onFavoriteToggle: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MoBackground),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        onClick = onBackClick,
        shape = CircleShape,
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .size(44.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back",
            tint = MoTextPrimary,
          )
        }
      }
      SearchInputPill(
        query = filterState.query,
        onQueryChange = onQueryChange,
        onSubmit = { onSubmitSearch(filterState.query) },
        modifier = Modifier.weight(1f),
      )
    }

    if (isSearchingRemote) {
      LinearProgressIndicator(
        color = MoOrangePrimary,
        trackColor = MoSurfaceSecondary,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp)
          .height(3.dp)
          .clip(CircleShape),
      )
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val querySuffix = if (filterState.query.isNotBlank()) " for \"${filterState.query}\"" else ""
      Text(
        text = "${results.size} matches$querySuffix",
        style = MaterialTheme.typography.bodyMedium,
        color = MoTextPrimary,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
          onClick = onOpenFilters,
          shape = CircleShape,
          color = MoSurfaceRaised,
          border = BorderStroke(1.dp, MoBorderSubtle),
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Icon(Icons.Filled.Tune, contentDescription = null, tint = MoOrangePrimary, modifier = Modifier.size(15.dp))
            Text("Filter", style = MaterialTheme.typography.labelMedium, color = MoTextPrimary)
          }
        }
        Surface(
          onClick = onCycleSort,
          shape = CircleShape,
          color = MoSurfaceRaised,
          border = BorderStroke(1.dp, MoBorderSubtle),
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Icon(Icons.Filled.SwapVert, contentDescription = null, tint = MoTextSecondary, modifier = Modifier.size(15.dp))
            Text(filterState.sortBy.label, style = MaterialTheme.typography.labelMedium, color = MoTextPrimary)
          }
        }
      }
    }

    if (results.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        MovieOrbitEmptyState(
          icon = Icons.Filled.Search,
          title = "No matching movies",
          subtitle = "No films matched your current search or filters. Adjust filters or clear your search query.",
          primaryCtaLabel = "Adjust filters",
          onPrimaryCtaClick = onOpenFilters,
        )
      }
    } else {
      LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        items(results, key = { it.id }, contentType = { "search_result_card" }) { movie ->
          val topQuality = remember(movie.videoQualities) { bestQualityBadgeLabel(movie) }
          Surface(
            onClick = { onMovieClick(movie.id) },
            shape = RoundedCornerShape(18.dp),
            color = MoSurfaceRaised,
            border = BorderStroke(1.dp, MoBorderSubtle),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              OrbitPosterArtwork(
                title = movie.title,
                imageUrl = movie.posterUrl,
                modifier = Modifier
                  .size(width = 68.dp, height = 96.dp)
                  .clip(RoundedCornerShape(12.dp)),
                showCaptionOverlay = true,
              )
              Spacer(modifier = Modifier.width(14.dp))
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(movie.title, style = MaterialTheme.typography.titleMedium, color = MoTextPrimary)
                Text(
                  text = "${movie.releaseYear} · ${movie.genres.firstOrNull().orEmpty()} · ${movie.runtimeMinutes / 60}h ${movie.runtimeMinutes % 60}m",
                  style = MaterialTheme.typography.bodySmall,
                  color = MoTextSecondary,
                )
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                      text = String.format(Locale.US, "%.1f", movie.ratingOutOfFive),
                      style = MaterialTheme.typography.bodySmall,
                      color = MoTextPrimary,
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(Icons.Filled.Star, contentDescription = null, tint = MoOrangePrimary, modifier = Modifier.size(13.dp))
                    Text(" / 5", style = MaterialTheme.typography.bodySmall, color = MoTextMuted)
                  }
                  AvailabilityBadgePill(movie.availability)
                  if (topQuality != null) {
                    QualityBadgePill(label = topQuality)
                  }
                }
              }
              IconButton(onClick = { onFavoriteToggle(movie.id) }) {
                Icon(
                  imageVector = if (movie.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                  contentDescription = "Toggle favorite",
                  tint = if (movie.isFavorite) MoOrangePrimary else MoTextMuted,
                )
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchFiltersScreen(
  currentFilter: SearchFilterState,
  matchingCountProvider: (SearchFilterState) -> Int,
  onBackClick: () -> Unit,
  onApplyFilters: (SearchFilterState) -> Unit,
) {
  var draft by remember { mutableStateOf(currentFilter) }
  val genreOptions = listOf("All", "Action", "Adventure", "Comedy", "Drama", "Sci-Fi", "Thriller", "Animation")
  val yearOptions = listOf("Any year", "2025", "2024", "2020–2023")
  val ratingOptions = listOf<Pair<String, Double?>>(
    "Any" to null,
    "3.5 ★ +" to 3.5,
    "4.0 ★ +" to 4.0,
    "4.5 ★ +" to 4.5,
  )

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MoBackground)
      .navigationBarsPadding(),
  ) {
    SubScreenTopBar(
      title = "Search filters",
      onBackClick = onBackClick,
      trailingActionLabel = "Reset",
      trailingActionColor = MoOrangePrimary,
      onTrailingActionClick = { draft = SearchFilterState(query = draft.query) },
    )

    Column(
      modifier = Modifier
        .weight(1f)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp),
      verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Sort by", style = MaterialTheme.typography.titleLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          MovieSortOption.entries.forEach { option ->
            MovieOrbitFilterChip(
              label = option.label,
              selected = draft.sortBy == option,
              onClick = { draft = draft.copy(sortBy = option) },
            )
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("Genres", style = MaterialTheme.typography.titleLarge)
          Text("Select one or more", style = MaterialTheme.typography.bodySmall, color = MoTextMuted)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          genreOptions.forEach { genre ->
            val selected = if (genre == "All") draft.selectedGenres.isEmpty() else draft.selectedGenres.contains(genre)
            MovieOrbitFilterChip(
              label = genre,
              selected = selected,
              onClick = {
                draft = if (genre == "All") {
                  draft.copy(selectedGenres = emptySet())
                } else {
                  val next = if (draft.selectedGenres.contains(genre)) {
                    draft.selectedGenres - genre
                  } else {
                    draft.selectedGenres + genre
                  }
                  draft.copy(selectedGenres = next)
                }
              },
            )
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Release year", style = MaterialTheme.typography.titleLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          yearOptions.forEach { yr ->
            MovieOrbitFilterChip(
              label = yr,
              selected = draft.releaseYearFilter == yr,
              onClick = { draft = draft.copy(releaseYearFilter = yr) },
            )
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Minimum rating", style = MaterialTheme.typography.titleLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          ratingOptions.forEach { (label, value) ->
            MovieOrbitFilterChip(
              label = label,
              selected = draft.minRating == value,
              onClick = { draft = draft.copy(minRating = value) },
            )
          }
        }
      }

      Surface(
        shape = RoundedCornerShape(18.dp),
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text("Available to watch now", style = MaterialTheme.typography.titleMedium, color = MoTextPrimary)
            Spacer(modifier = Modifier.height(3.dp))
            Text(
              text = "Only show titles ready to play in your personal MovieOrbit channel.",
              style = MaterialTheme.typography.bodySmall,
              color = MoTextSecondary,
            )
          }
          Switch(
            checked = draft.availableOnly,
            onCheckedChange = { draft = draft.copy(availableOnly = it) },
            colors = SwitchDefaults.colors(
              checkedThumbColor = MoBackground,
              checkedTrackColor = MoOrangePrimary,
              uncheckedThumbColor = MoTextSecondary,
              uncheckedTrackColor = MoSurfaceSecondary,
            ),
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
    }

    val count = matchingCountProvider(draft)
    Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
      MovieOrbitPrimaryButton(
        text = "Show $count movies",
        onClick = { onApplyFilters(draft) },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("apply_search_filters_button"),
      )
    }
  }
}

@Composable
private fun SearchInputPill(
  query: String,
  onQueryChange: (String) -> Unit,
  onSubmit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = CircleShape,
    color = MoSurfaceRaised,
    border = BorderStroke(1.dp, MoBorderSubtle),
    modifier = modifier.height(50.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Filled.Search,
        contentDescription = null,
        tint = MoOrangePrimary,
        modifier = Modifier.size(20.dp),
      )
      Spacer(modifier = Modifier.width(10.dp))
      Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
        if (query.isEmpty()) {
          Text(
            text = "Search movies, titles, or people...",
            style = MaterialTheme.typography.bodyMedium,
            color = MoTextMuted,
          )
        }
        BasicTextField(
          value = query,
          onValueChange = onQueryChange,
          singleLine = true,
          textStyle = MaterialTheme.typography.bodyLarge.copy(color = MoTextPrimary),
          cursorBrush = SolidColor(MoOrangePrimary),
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
          keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("search_input_field"),
        )
      }
      if (query.isNotEmpty()) {
        IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(32.dp)) {
          Icon(Icons.Filled.Close, contentDescription = "Clear query", tint = MoTextSecondary, modifier = Modifier.size(18.dp))
        }
      }
    }
  }
}
