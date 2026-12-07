package com.example

import com.example.network.MovieOrbitNetworkClient
import com.example.player.TdlibStreamingDataSource
import com.example.ui.navigation.MovieOrbitRoutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

  @Test
  fun parsesValidTdlibStreamUriAndRejectsMalformedUris() {
    assertEquals(
      -1001987654321L to 42L,
      TdlibStreamingDataSource.parseChannelAndMessageString("tdlib://channel/-1001987654321/msg/42"),
    )
    assertNull(TdlibStreamingDataSource.parseChannelAndMessageString("https://channel/-1001987654321/msg/42"))
    assertNull(TdlibStreamingDataSource.parseChannelAndMessageString("tdlib://other/-1001987654321/msg/42"))
    assertNull(TdlibStreamingDataSource.parseChannelAndMessageString("tdlib://channel/notanumber/msg/42"))
    assertNull(TdlibStreamingDataSource.parseChannelAndMessageString("tdlib://channel/-1001987654321/msg/0"))
    assertNull(TdlibStreamingDataSource.parseChannelAndMessageString("tdlib://channel/-1001987654321"))
  }

  @Test
  fun parsesContentRangeTotalForChunkedHttpStreams() {
    assertEquals(15_728_640L, com.example.player.Media3PlaybackManager.parseContentRangeTotal("bytes 0-2097151/15728640"))
    assertEquals(524_288L, com.example.player.Media3PlaybackManager.parseContentRangeTotal("bytes 100-524287/524288"))
    assertNull(com.example.player.Media3PlaybackManager.parseContentRangeTotal("bytes 0-1023/*"))
    assertNull(com.example.player.Media3PlaybackManager.parseContentRangeTotal(null))
  }
}
