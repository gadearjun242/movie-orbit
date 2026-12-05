package com.example.data

import com.example.model.Movie
import com.example.model.MovieAvailability
import com.example.model.MovieSortOption
import com.example.model.SearchFilterState

object MovieFilterEngine {
  fun filterMovies(movies: List<Movie>, filter: SearchFilterState): List<Movie> {
    val q = filter.query.trim().lowercase()
    val filtered = movies.filter { movie ->
      val matchesQuery = q.isEmpty() ||
        movie.title.lowercase().contains(q) ||
        movie.originalTitle.lowercase().contains(q) ||
        movie.genres.any { it.lowercase().contains(q) } ||
        movie.cast.any { it.name.lowercase().contains(q) }
      val matchesGenre = filter.selectedGenres.isEmpty() ||
        filter.selectedGenres.contains("All") ||
        movie.genres.any { filter.selectedGenres.contains(it) }
      val matchesYear = when (filter.releaseYearFilter) {
        "Any year" -> true
        "2020–2023" -> movie.releaseYear in 2020..2023
        else -> movie.releaseYear.toString() == filter.releaseYearFilter
      }
      val matchesRating = filter.minRating == null || movie.ratingOutOfFive >= filter.minRating
      val matchesAvailability = !filter.availableOnly ||
        movie.availability == MovieAvailability.AVAILABLE_IN_CHANNEL
      matchesQuery && matchesGenre && matchesYear && matchesRating && matchesAvailability
    }

    return when (filter.sortBy) {
      MovieSortOption.RELEVANCE -> filtered
      MovieSortOption.POPULAR -> filtered
      MovieSortOption.TOP_RATED -> filtered.sortedByDescending { it.ratingOutOfFive }
      MovieSortOption.LATEST -> filtered.sortedByDescending { it.releaseYear }
    }
  }
}
