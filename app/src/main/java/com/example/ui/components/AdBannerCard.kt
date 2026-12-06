package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ads.UnityAdsManager
import com.example.network.AdCampaignDto
import com.example.ui.theme.MoBorderSubtle
import com.example.ui.theme.MoOrangePrimary
import com.example.ui.theme.MoSurfaceRaised
import com.example.ui.theme.MoSurfaceSecondary
import com.example.ui.theme.MoTextMuted
import com.example.ui.theme.MoTextPrimary
import com.example.ui.theme.MoTextSecondary
import com.unity3d.services.banners.BannerErrorInfo
import com.unity3d.services.banners.BannerView
import com.unity3d.services.banners.UnityBannerSize

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findHostActivity()
  else -> null
}

/**
 * Policy-compliant smart banner slot:
 * - Renders custom MovieOrbit sponsored campaign when configured on backend.
 * - Otherwise renders live non-Google Unity Ads BannerView when Unity Game ID is configured.
 * - Renders zero footprint if neither is configured or loaded.
 */
@Composable
fun MovieOrbitSmartBannerSlot(
  campaign: AdCampaignDto?,
  movieId: String = "",
  onImpression: (AdCampaignDto) -> Unit,
  onClickAd: (AdCampaignDto) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (campaign != null) {
    MovieOrbitAdBannerCard(
      campaign = campaign,
      movieId = movieId,
      onImpression = onImpression,
      onClickAd = onClickAd,
      modifier = modifier,
    )
  } else {
    val unityInitialized by UnityAdsManager.isInitialized.collectAsState()
    if (unityInitialized) {
      val config = remember { UnityAdsManager.currentConfig() }
      UnityAdsBannerCard(
        placementId = config.bannerPlacementId,
        modifier = modifier,
      )
    }
  }
}

@Composable
fun UnityAdsBannerCard(
  placementId: String,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val activity = remember(context) { context.findHostActivity() } ?: return
  var isBannerLoaded by remember(placementId) { mutableStateOf(false) }
  var hasFailed by remember(placementId) { mutableStateOf(false) }

  val bannerView = remember(activity, placementId) {
    runCatching {
      BannerView(activity, placementId, UnityBannerSize(320, 50)).apply {
        layoutParams = FrameLayout.LayoutParams(
          FrameLayout.LayoutParams.WRAP_CONTENT,
          FrameLayout.LayoutParams.WRAP_CONTENT,
        )
        listener = object : BannerView.Listener() {
          override fun onBannerLoaded(bannerAdView: BannerView?) {
            isBannerLoaded = true
            hasFailed = false
          }

          override fun onBannerFailedToLoad(bannerAdView: BannerView?, errorInfo: BannerErrorInfo?) {
            isBannerLoaded = false
            hasFailed = true
          }
        }
        load()
      }
    }.getOrNull()
  } ?: return

  DisposableEffect(bannerView) {
    onDispose {
      runCatching { bannerView.destroy() }
    }
  }

  if (hasFailed) return

  Surface(
    shape = RoundedCornerShape(18.dp),
    color = if (isBannerLoaded) MoSurfaceRaised else androidx.compose.ui.graphics.Color.Transparent,
    border = if (isBannerLoaded) BorderStroke(1.dp, MoBorderSubtle) else null,
    modifier = modifier
      .fillMaxWidth()
      .then(if (isBannerLoaded) Modifier else Modifier.height(1.dp))
      .testTag("unity_banner_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = if (isBannerLoaded) 10.dp else 0.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (isBannerLoaded) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.Start,
        ) {
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .background(MoOrangePrimary.copy(alpha = 0.16f))
              .padding(horizontal = 7.dp, vertical = 2.dp),
          ) {
            Text("Sponsored", style = MaterialTheme.typography.labelSmall, color = MoOrangePrimary)
          }
        }
      }
      AndroidView(
        factory = { bannerView },
        modifier = Modifier.align(Alignment.CenterHorizontally),
      )
    }
  }
}

/**
 * Policy-compliant sponsored banner card with explicit "Sponsored" disclosure.
 * Renders zero footprint when no campaign is eligible/configured.
 */
@Composable
fun MovieOrbitAdBannerCard(
  campaign: AdCampaignDto?,
  movieId: String = "",
  onImpression: (AdCampaignDto) -> Unit,
  onClickAd: (AdCampaignDto) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (campaign == null) return
  val context = LocalContext.current

  LaunchedEffect(campaign.id, movieId) {
    onImpression(campaign)
  }

  Surface(
    shape = RoundedCornerShape(18.dp),
    color = MoSurfaceRaised,
    border = BorderStroke(1.dp, MoBorderSubtle),
    modifier = modifier
      .fillMaxWidth()
      .testTag("sponsored_banner_card")
      .clickable {
        onClickAd(campaign)
        val url = campaign.clickThroughUrl
        if (url.startsWith("https://")) {
          runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
          }
        }
      },
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (campaign.mediaUrl.startsWith("https://") || campaign.mediaUrl.startsWith("http://")) {
        val imageRequest = remember(campaign.mediaUrl) {
          ImageRequest.Builder(context)
            .data(campaign.mediaUrl)
            .crossfade(true)
            .build()
        }
        AsyncImage(
          model = imageRequest,
          contentDescription = campaign.title,
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .size(width = 84.dp, height = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MoSurfaceSecondary),
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .background(MoOrangePrimary.copy(alpha = 0.16f))
              .padding(horizontal = 7.dp, vertical = 2.dp),
          ) {
            Text("Sponsored", style = MaterialTheme.typography.labelSmall, color = MoOrangePrimary)
          }
          Text(
            text = campaign.advertiserName,
            style = MaterialTheme.typography.labelSmall,
            color = MoTextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Text(
          text = campaign.title,
          style = MaterialTheme.typography.titleMedium,
          color = MoTextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (campaign.clickThroughUrl.startsWith("https://")) {
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
          imageVector = Icons.AutoMirrored.Filled.OpenInNew,
          contentDescription = "Open sponsored link",
          tint = MoTextSecondary,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}
