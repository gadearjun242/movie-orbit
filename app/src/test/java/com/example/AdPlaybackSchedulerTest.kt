package com.example

import com.example.ads.AdBreakType
import com.example.ads.AdPlaybackScheduler
import com.example.ads.AdSessionState
import com.example.network.AdCampaignDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdPlaybackSchedulerTest {

  private fun sampleCampaigns(): List<AdCampaignDto> = listOf(
    AdCampaignDto(
      id = "ad_pre_1",
      title = "Pre-roll Promo",
      advertiserName = "MovieOrbit Partner",
      placement = "VIDEO_PREROLL",
      mediaType = "VIDEO",
      mediaUrl = "https://cdn.example.com/preroll.mp4",
      clickThroughUrl = "https://example.com/promo",
      durationSeconds = 15,
      skipAfterSeconds = 5,
    ),
    AdCampaignDto(
      id = "ad_mid_1",
      title = "Mid-roll Feature",
      advertiserName = "Studio Partner",
      placement = "VIDEO_MIDROLL",
      mediaType = "VIDEO",
      mediaUrl = "https://cdn.example.com/midroll.mp4",
      durationSeconds = 15,
      skipAfterSeconds = 5,
    ),
  )

  @Test
  fun zeroConfigReturnsNullWithoutInterruption() {
    val state = AdSessionState(movieId = "mov_1", sessionId = "s_1")
    val decision = AdPlaybackScheduler.nextBreakToShow(
      contentPositionMs = 0L,
      movieDurationMs = 120L * 60_000L,
      campaigns = emptyList(),
      state = state,
    )
    assertNull(decision)
  }

  @Test
  fun preRollPlaysOnceAndNeverRepeatsAfterRestartOrBuffering() {
    val campaigns = sampleCampaigns()
    val movieDur = 120L * 60_000L
    val initial = AdSessionState(movieId = "mov_1", sessionId = "s_1")

    val first = AdPlaybackScheduler.nextBreakToShow(0L, movieDur, campaigns, initial)
    assertNotNull(first)
    assertEquals(AdBreakType.PRE_ROLL, first?.breakType)

    val afterPre = AdPlaybackScheduler.markBreakShown(initial, first!!, 0L, movieDur)
    assertTrue(afterPre.preRollShown)

    // Simulate app restart or buffering recovery near start
    val replayAttempt = AdPlaybackScheduler.nextBreakToShow(500L, movieDur, campaigns, afterPre)
    assertNull(replayAttempt)
  }

  @Test
  fun shortMovieUnderTwentyMinutesHasNoMidRollSlots() {
    assertTrue(AdPlaybackScheduler.computeScheduledSlots(18L * 60_000L).isEmpty())
    assertTrue(AdPlaybackScheduler.computeScheduledSlots(20L * 60_000L).isEmpty())
  }

  @Test
  fun twoHourMovieSchedulesThreeSlotsWith10MinStartAnd12MinSpacing() {
    val slots = AdPlaybackScheduler.computeScheduledSlots(120L * 60_000L)
    assertEquals(listOf(10L * 60_000L, 22L * 60_000L, 34L * 60_000L), slots)
  }

  @Test
  fun neverShowsMidRollInFinalTenMinutes() {
    val campaigns = sampleCampaigns()
    val movieDur = 120L * 60_000L
    val state = AdSessionState(movieId = "mov_1", sessionId = "s_1", preRollShown = true)

    // Even with zero mid-rolls shown so far, final 10 minutes must never interrupt playback
    val inFinalTen = AdPlaybackScheduler.nextBreakToShow(111L * 60_000L, movieDur, campaigns, state)
    assertNull(inFinalTen)
  }

  @Test
  fun seekingAcrossMultipleSlotsShowsAtMostOneAndConsumesSkippedSlots() {
    val campaigns = sampleCampaigns()
    val movieDur = 120L * 60_000L
    val state = AdSessionState(movieId = "mov_1", sessionId = "s_1", preRollShown = true)

    // User jumps directly from 0:00 to 25:00 (past both 10:00 and 22:00 slots)
    val jumpDecision = AdPlaybackScheduler.nextBreakToShow(25L * 60_000L, movieDur, campaigns, state)
    assertNotNull(jumpDecision)
    assertEquals(AdBreakType.MID_ROLL, jumpDecision?.breakType)
    assertEquals(1, jumpDecision?.slotIndex)

    val updated = AdPlaybackScheduler.markBreakShown(state, jumpDecision!!, 25L * 60_000L, movieDur)
    assertTrue(updated.shownSlotIndices.containsAll(setOf(0, 1)))

    // Seeking backward to 11:00 (past slot 0) must NOT replay an ad
    assertNull(AdPlaybackScheduler.nextBreakToShow(11L * 60_000L, movieDur, campaigns, updated))
    // Seeking slightly ahead inside 12-minute cooldown (35:00 -> only 10m since 25:00) must wait
    assertNull(AdPlaybackScheduler.nextBreakToShow(35L * 60_000L, movieDur, campaigns, updated))
    // Past cooldown (37:00) triggers slot 2 cleanly
    val third = AdPlaybackScheduler.nextBreakToShow(37L * 60_000L, movieDur, campaigns, updated)
    assertNotNull(third)
    assertEquals(2, third?.slotIndex)
  }

  @Test
  fun capsMidRollsAtThreePerSession() {
    val campaigns = sampleCampaigns()
    val movieDur = 120L * 60_000L
    val maxedState = AdSessionState(
      movieId = "mov_1",
      sessionId = "s_1",
      preRollShown = true,
      midRollCount = 3,
      lastAdContentPositionMs = 34L * 60_000L,
      shownSlotIndices = setOf(0, 1, 2),
    )
    assertNull(AdPlaybackScheduler.nextBreakToShow(50L * 60_000L, movieDur, campaigns, maxedState))
  }

  @Test
  fun shownSlotsRoundTripsThroughCsv() {
    val original = setOf(0, 2)
    val csv = AdPlaybackScheduler.serializeShownSlots(original)
    assertEquals("0,2", csv)
    assertEquals(original, AdPlaybackScheduler.parseShownSlots(csv))
    assertTrue(AdPlaybackScheduler.parseShownSlots("").isEmpty())
  }
}
