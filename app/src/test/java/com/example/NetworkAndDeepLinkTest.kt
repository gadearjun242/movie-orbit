package com.example

import com.example.network.MovieOrbitNetworkClient
import com.example.ui.navigation.MovieOrbitRoutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkAndDeepLinkTest {

  @Test
  fun normalizesBackendBaseUrlConsistentWithRetrofitRequirements() {
    assertEquals(
      "https://api.movieorbit.example/api/v1/",
      MovieOrbitNetworkClient.normalizeApiBaseUrl("https://api.movieorbit.example"),
    )
    assertEquals(
      "https://api.movieorbit.example/api/v1/",
      MovieOrbitNetworkClient.normalizeApiBaseUrl("https://api.movieorbit.example/api/v1/"),
    )
    assertEquals(
      "http://10.0.2.2:3000/api/v1/",
      MovieOrbitNetworkClient.normalizeApiBaseUrl("http://10.0.2.2:3000/api/v1"),
    )
  }

  @Test
  fun enforcesHttpsForProductionUrlsWhileAllowingLocalEmulator() {
    assertTrue(MovieOrbitNetworkClient.isSecureProductionUrl("https://movieorbit-api.vercel.app/api/v1"))
    assertTrue(MovieOrbitNetworkClient.isSecureProductionUrl("http://10.0.2.2:3000/api/v1"))
    assertTrue(MovieOrbitNetworkClient.isSecureProductionUrl("http://localhost:3000/api/v1"))
    assertFalse(MovieOrbitNetworkClient.isSecureProductionUrl("http://public-insecure-server.com/api/v1"))
  }

  @Test
  fun encodesRouteSegmentsSafely() {
    assertEquals("movie_details/mov%20123", MovieOrbitRoutes.movieDetails("mov 123"))
    assertEquals("movie_player/mov_abc", MovieOrbitRoutes.moviePlayer("mov_abc"))
  }
}
