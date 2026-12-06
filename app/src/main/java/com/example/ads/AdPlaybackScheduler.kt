package com.example.ads

import com.example.network.AdCampaignDto

enum class AdBreakType {
  PRE_ROLL,
  MID_ROLL,
}

data class AdSessionState(
  val movieId: String,
  val sessionId: String,
  val preRollShown: Boolean = false,
  val midRollCount: Int = 0,
  val lastAdContentPositionMs: Long = Long.MIN_VALUE / 2,
  val shownSlotIndices: Set<Int> = emptySet(),
)

data class AdBreakDecision(
  val breakType: AdBreakType,
  val slotIndex: Int,
  val scheduledContentPositionMs: Long,
  val campaign: AdCampaignDto,
)

/**
 * Pluggable ad decision interface so future third-party providers (e.g. VAST/IMA) can replace
 * or augment MovieOrbit's native campaign scheduler without touching player UI code.
 */
interface AdDecisionProvider {
  fun nextBreakToShow(
    contentPositionMs: Long,
    movieDurationMs: Long,
    campaigns: List<AdCampaignDto>,
    state: AdSessionState,
  ): AdBreakDecision?
}

/**
 * Deterministic MovieOrbit playback ad scheduler enforcing:
 * - Maximum 1 pre-roll per session before movie playback starts.
 * - First mid-roll at >= 10:00 (600,000 ms) of movie content time.
 * - Minimum 12:00 (720,000 ms) spacing between mid-rolls.
 * - Maximum 3 mid-rolls per playback session.
 * - Never triggers mid-rolls in the final 10:00 (600,000 ms) of a movie.
 * - Never replays an already-shown slot on backward/forward seeks, buffering recovery, or restart.
 * - Seeking forward over multiple unshown slots triggers at most 1 break and consumes earlier crossed slots.
 * - Zero-config / empty campaigns immediately yields null with zero disruption to playback.
 */
object AdPlaybackScheduler : AdDecisionProvider {
  const val FIRST_MID_ROLL_MS = 10L * 60L * 1000L
  const val MIN_MID_ROLL_SPACING_MS = 12L * 60L * 1000L
  const val FINAL_NO_AD_WINDOW_MS = 10L * 60L * 1000L
  const val MAX_MID_ROLLS_PER_SESSION = 3
  private const val PRE_ROLL_THRESHOLD_MS = 1_500L

  fun computeScheduledSlots(movieDurationMs: Long): List<Long> {
    if (movieDurationMs <= FIRST_MID_ROLL_MS + FINAL_NO_AD_WINDOW_MS) {
      return emptyList()
    }
    val lastAllowedMs = movieDurationMs - FINAL_NO_AD_WINDOW_MS
    val slots = mutableListOf<Long>()
    var cursor = FIRST_MID_ROLL_MS
    while (cursor < lastAllowedMs && slots.size < MAX_MID_ROLLS_PER_SESSION) {
      slots.add(cursor)
      cursor += MIN_MID_ROLL_SPACING_MS
    }
    return slots
  }

  override fun nextBreakToShow(
    contentPositionMs: Long,
    movieDurationMs: Long,
    campaigns: List<AdCampaignDto>,
    state: AdSessionState,
  ): AdBreakDecision? {
    if (campaigns.isEmpty()) return null

    val preRollCampaign = campaigns.firstOrNull {
      it.placement == "VIDEO_PREROLL" && it.mediaType == "VIDEO" && it.mediaUrl.isNotBlank()
    }
    if (!state.preRollShown && contentPositionMs <= PRE_ROLL_THRESHOLD_MS && preRollCampaign != null) {
      return AdBreakDecision(
        breakType = AdBreakType.PRE_ROLL,
        slotIndex = -1,
        scheduledContentPositionMs = 0L,
        campaign = preRollCampaign,
      )
    }

    if (state.midRollCount >= MAX_MID_ROLLS_PER_SESSION) return null
    val midRollPool = campaigns.filter {
      it.placement == "VIDEO_MIDROLL" && it.mediaType == "VIDEO" && it.mediaUrl.isNotBlank()
    }
    if (midRollPool.isEmpty()) return null

    val slots = computeScheduledSlots(movieDurationMs)
    if (slots.isEmpty()) return null

    val lastAllowedMs = movieDurationMs - FINAL_NO_AD_WINDOW_MS
    if (contentPositionMs >= lastAllowedMs) return null

    // Find unshown slots whose scheduled time has been reached or crossed.
    val crossedUnshown = slots.mapIndexedNotNull { index, slotMs ->
      if (!state.shownSlotIndices.contains(index) && contentPositionMs >= slotMs) {
        index to slotMs
      } else {
        null
      }
    }
    if (crossedUnshown.isEmpty()) return null

    val (targetIdx, targetSlotMs) = crossedUnshown.last()
    val hasMinSpacing =
      state.midRollCount == 0 || (contentPositionMs - state.lastAdContentPositionMs) >= MIN_MID_ROLL_SPACING_MS
    if (!hasMinSpacing) return null

    val chosenCampaign = midRollPool[targetIdx % midRollPool.size]
    return AdBreakDecision(
      breakType = AdBreakType.MID_ROLL,
      slotIndex = targetIdx,
      scheduledContentPositionMs = targetSlotMs,
      campaign = chosenCampaign,
    )
  }

  fun markBreakShown(
    state: AdSessionState,
    decision: AdBreakDecision,
    currentContentPositionMs: Long,
    movieDurationMs: Long,
  ): AdSessionState {
    if (decision.breakType == AdBreakType.PRE_ROLL) {
      return state.copy(
        preRollShown = true,
        lastAdContentPositionMs = maxOf(state.lastAdContentPositionMs, currentContentPositionMs),
      )
    }

    // Consume the triggered slot plus any earlier slots that the user sought across so
    // seeking ahead never triggers stacked mid-rolls or replays skipped breaks later.
    val slots = computeScheduledSlots(movieDurationMs)
    val newlyConsumed = slots.indices.filter { idx ->
      idx <= decision.slotIndex || slots[idx] <= currentContentPositionMs
    }.toSet()

    return state.copy(
      midRollCount = state.midRollCount + 1,
      lastAdContentPositionMs = currentContentPositionMs,
      shownSlotIndices = state.shownSlotIndices + newlyConsumed,
    )
  }

  fun parseShownSlots(csv: String): Set<Int> {
    if (csv.isBlank()) return emptySet()
    return csv.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
  }

  fun serializeShownSlots(indices: Set<Int>): String =
    indices.sorted().joinToString(",")
}
