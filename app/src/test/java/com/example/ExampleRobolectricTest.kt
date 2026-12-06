package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.EntityMappers.toDomain
import com.example.data.local.EntityMappers.toEntity
import com.example.network.CastMemberDto
import com.example.network.MovieDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("MovieOrbit", appName)
  }

  @Test
  fun `movie entity mapper preserves cast director and favorite flag`() {
    val dto = MovieDto(
      id = "mov_2",
      title = "Orbit Two",
      director = "Jane Doe",
      cast = listOf(
        CastMemberDto(
          id = "c10",
          name = "John Actor",
          characterName = "Commander",
          role = "Actor",
          profileUrl = "https://image.tmdb.org/t/p/w185/actor.jpg",
        )
      ),
    )
    val mappedMovie = dto.toEntity().toDomain(isFavorite = true)
    assertTrue(mappedMovie.isFavorite)
    assertEquals("Jane Doe", mappedMovie.director)
    assertEquals(1, mappedMovie.cast.size)
    assertEquals("John Actor", mappedMovie.cast.first().name)
    assertEquals("Commander", mappedMovie.cast.first().characterName)
    assertEquals("https://image.tmdb.org/t/p/w185/actor.jpg", mappedMovie.cast.first().profileUrl)
  }
}
