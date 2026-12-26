package com.example.ui.screens.library

import android.os.StatFs
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DownloadRecord
import com.example.model.DownloadStatus
import com.example.ui.components.MovieOrbitConfirmationDialog
import com.example.ui.components.MovieOrbitEmptyState
import com.example.ui.components.MovieOrbitPrimaryButton
import com.example.ui.components.OrbitPosterArtwork
import com.example.ui.components.SubScreenTopBar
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
import com.example.ui.theme.MoWarning
import java.util.Locale

@Composable
fun DownloadsScreen(
  downloads: List<DownloadRecord>,
  wifiOnlyDownloads: Boolean,
  onToggleWifiOnly: (Boolean) -> Unit,
  onBackClick: () -> Unit,
  onMovieClick: (String) -> Unit,
  onPlayClick: (String) -> Unit,
  onPauseClick: (String) -> Unit,
  onResumeClick: (String) -> Unit,
  onCancelOrDeleteClick: (String) -> Unit,
  onDiscoverClick: () -> Unit,
) {
  val context = LocalContext.current
  val freeBytes = remember(downloads.size) {
    runCatching { StatFs(context.filesDir.absolutePath).availableBytes }.getOrDefault(0L)
  }
  val usedBytes = remember(downloads) {
    downloads.sumOf { it.downloadedBytes }
  }

  val activeDownloads = remember(downloads) {
    downloads.filter { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED }
  }
  val pausedOrFailed = remember(downloads) {
    downloads.filter { it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.FAILED }
  }
  val completedDownloads = remember(downloads) {
    downloads.filter { it.status == DownloadStatus.COMPLETED }
  }

  var pendingDeleteRecord by remember { mutableStateOf<DownloadRecord?>(null) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MoBackground)
      .navigationBarsPadding(),
  ) {
    SubScreenTopBar(
      title = "Downloads",
      onBackClick = onBackClick,
    )

    LazyColumn(
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
      modifier = Modifier.fillMaxSize(),
    ) {
      // Storage & Wi-Fi Summary Card
      item {
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = MoSurfaceRaised,
          border = BorderStroke(1.dp, MoBorderSubtle),
          modifier = Modifier.fillMaxWidth().testTag("downloads_storage_card"),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Box(
                modifier = Modifier
                  .size(42.dp)
                  .clip(CircleShape)
                  .background(MoOrangePrimary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(Icons.Filled.Storage, contentDescription = null, tint = MoOrangePrimary, modifier = Modifier.size(20.dp))
              }
              Column(modifier = Modifier.weight(1f)) {
                Text("Offline Storage", style = MaterialTheme.typography.titleMedium, color = MoTextPrimary)
                Text(
                  text = "${formatSize(usedBytes)} used · ${formatSize(freeBytes)} free on device",
                  style = MaterialTheme.typography.bodySmall,
                  color = MoTextSecondary,
                )
              }
            }

            val totalPool = (usedBytes + freeBytes).coerceAtLeast(1L)
            val usedFraction = (usedBytes.toFloat() / totalPool.toFloat()).coerceIn(
              if (usedBytes > 0L) 0.02f else 0f,
              1f,
            )
            LinearProgressIndicator(
              progress = { usedFraction },
              color = MoOrangePrimary,
              trackColor = MoSurfaceSecondary,
              modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Download over Wi-Fi only", style = MaterialTheme.typography.titleSmall, color = MoTextPrimary)
                Text(
                  text = "Mobile data & Wi-Fi enabled by default. Turn on for Wi-Fi only.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MoTextMuted,
                )
              }
              Switch(
                checked = wifiOnlyDownloads,
                onCheckedChange = onToggleWifiOnly,
                colors = SwitchDefaults.colors(
                  checkedThumbColor = MoBackground,
                  checkedTrackColor = MoOrangePrimary,
                ),
                modifier = Modifier.testTag("downloads_wifi_only_switch"),
              )
            }
          }
        }
      }

      if (downloads.isEmpty()) {
        item {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 36.dp),
            contentAlignment = Alignment.Center,
          ) {
            MovieOrbitEmptyState(
              icon = Icons.Filled.Download,
              title = "No downloads yet",
              subtitle = "Download movies from your personal channel to watch offline at any time.",
              primaryCtaLabel = "Browse movies",
              onPrimaryCtaClick = onDiscoverClick,
            )
          }
        }
      } else {
        if (activeDownloads.isNotEmpty()) {
          item(key = "header_active", contentType = "section_header") {
            Text("Downloading (${activeDownloads.size})", style = MaterialTheme.typography.headlineSmall, color = MoTextPrimary)
          }
          items(activeDownloads, key = { "active_${it.movieId}" }, contentType = { "download_card" }) { record ->
            DownloadItemCard(
              record = record,
              onCardClick = { onMovieClick(record.movieId) },
              onPlayClick = { onPlayClick(record.movieId) },
              onPauseClick = { onPauseClick(record.movieId) },
              onResumeClick = { onResumeClick(record.movieId) },
              onDeleteClick = { pendingDeleteRecord = record },
            )
          }
        }

        if (pausedOrFailed.isNotEmpty()) {
          item(key = "header_paused", contentType = "section_header") {
            Text("Paused & Waiting (${pausedOrFailed.size})", style = MaterialTheme.typography.headlineSmall, color = MoTextPrimary)
          }
          items(pausedOrFailed, key = { "paused_${it.movieId}" }, contentType = { "download_card" }) { record ->
            DownloadItemCard(
              record = record,
              onCardClick = { onMovieClick(record.movieId) },
              onPlayClick = { onPlayClick(record.movieId) },
              onPauseClick = { onPauseClick(record.movieId) },
              onResumeClick = { onResumeClick(record.movieId) },
              onDeleteClick = { pendingDeleteRecord = record },
            )
          }
        }

        if (completedDownloads.isNotEmpty()) {
          item(key = "header_done", contentType = "section_header") {
            Text("Downloaded Offline (${completedDownloads.size})", style = MaterialTheme.typography.headlineSmall, color = MoTextPrimary)
          }
          items(completedDownloads, key = { "done_${it.movieId}" }, contentType = { "download_card" }) { record ->
            DownloadItemCard(
              record = record,
              onCardClick = { onMovieClick(record.movieId) },
              onPlayClick = { onPlayClick(record.movieId) },
              onPauseClick = { onPauseClick(record.movieId) },
              onResumeClick = { onResumeClick(record.movieId) },
              onDeleteClick = { pendingDeleteRecord = record },
            )
          }
        }
      }

      item { Spacer(modifier = Modifier.height(16.dp)) }
    }
  }

  pendingDeleteRecord?.let { target ->
    MovieOrbitConfirmationDialog(
      icon = Icons.Filled.DeleteOutline,
      title = if (target.status == DownloadStatus.COMPLETED) "Remove offline movie?" else "Cancel download?",
      message = "Remove ${target.title} and free ${formatSize(target.downloadedBytes)} on this device?",
      confirmLabel = "Remove",
      onConfirm = {
        onCancelOrDeleteClick(target.movieId)
        pendingDeleteRecord = null
      },
      onDismiss = { pendingDeleteRecord = null },
    )
  }
}

@Composable
private fun DownloadItemCard(
  record: DownloadRecord,
  onCardClick: () -> Unit,
  onPlayClick: () -> Unit,
  onPauseClick: () -> Unit,
  onResumeClick: () -> Unit,
  onDeleteClick: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = MoSurfaceRaised,
    border = BorderStroke(
      1.dp,
      if (record.status == DownloadStatus.DOWNLOADING) MoOrangePrimary.copy(alpha = 0.45f) else MoBorderSubtle,
    ),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onCardClick)
      .testTag("download_item_${record.movieId}"),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      OrbitPosterArtwork(
        title = record.title,
        imageUrl = record.posterUrl,
        modifier = Modifier
          .size(width = 62.dp, height = 90.dp)
          .clip(RoundedCornerShape(10.dp))
          .border(1.dp, MoBorderSubtle, RoundedCornerShape(10.dp)),
        showCaptionOverlay = false,
      )

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = record.title,
          style = MaterialTheme.typography.titleMedium,
          color = MoTextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        val statusLabel = when (record.status) {
          DownloadStatus.QUEUED -> "Queued for download"
          DownloadStatus.DOWNLOADING -> {
            val speedStr = formatSpeed(record.speedBytesPerSec)
            val etaStr = formatEta(record.downloadedBytes, record.totalBytes, record.speedBytesPerSec)
            listOfNotNull("${record.progressPercent}%", speedStr, etaStr).joinToString(" · ")
          }
          DownloadStatus.PAUSED -> record.errorMessage.ifBlank { "Paused · ${record.progressPercent}%" }
          DownloadStatus.FAILED -> record.errorMessage.ifBlank { "Download failed" }
          DownloadStatus.COMPLETED -> "Ready offline · ${formatSize(record.totalBytes)}"
        }

        val statusColor = when (record.status) {
          DownloadStatus.DOWNLOADING -> MoOrangePrimary
          DownloadStatus.COMPLETED -> MoSuccess
          DownloadStatus.FAILED -> MoError
          DownloadStatus.PAUSED -> MoWarning
          DownloadStatus.QUEUED -> MoTextSecondary
        }

        Text(
          text = statusLabel,
          style = MaterialTheme.typography.bodySmall,
          color = statusColor,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        if (record.status != DownloadStatus.COMPLETED && record.totalBytes > 0L) {
          Text(
            text = "${formatSize(record.downloadedBytes)} / ${formatSize(record.totalBytes)}",
            style = MaterialTheme.typography.labelSmall,
            color = MoTextMuted,
          )
        }

        if (record.status != DownloadStatus.COMPLETED) {
          LinearProgressIndicator(
            progress = { (record.progressPercent / 100f).coerceIn(0f, 1f) },
            color = if (record.status == DownloadStatus.FAILED) MoError else MoOrangePrimary,
            trackColor = MoSurfaceSecondary,
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
          )
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(top = 2.dp),
        ) {
          when (record.status) {
            DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
              SmallActionPill(
                label = "Pause",
                icon = Icons.Filled.Pause,
                onClick = onPauseClick,
                modifier = Modifier.testTag("download_pause_${record.movieId}"),
              )
            }
            DownloadStatus.PAUSED, DownloadStatus.FAILED -> {
              SmallActionPill(
                label = if (record.status == DownloadStatus.FAILED) "Retry" else "Resume",
                icon = if (record.status == DownloadStatus.FAILED) Icons.Filled.Refresh else Icons.Filled.Download,
                highlighted = true,
                onClick = onResumeClick,
                modifier = Modifier.testTag("download_resume_${record.movieId}"),
              )
            }
            DownloadStatus.COMPLETED -> {
              MovieOrbitPrimaryButton(
                text = "Play",
                onClick = onPlayClick,
                leadingIcon = {
                  Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = MoBackground, modifier = Modifier.size(16.dp))
                },
                modifier = Modifier.height(38.dp).testTag("download_play_${record.movieId}"),
              )
            }
          }

          Spacer(modifier = Modifier.weight(1f))

          IconButton(
            onClick = onDeleteClick,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("download_delete_${record.movieId}"),
          ) {
            Icon(
              imageVector = Icons.Filled.DeleteOutline,
              contentDescription = "Remove download",
              tint = MoTextSecondary,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SmallActionPill(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  highlighted: Boolean = false,
) {
  Surface(
    onClick = onClick,
    shape = CircleShape,
    color = if (highlighted) MoOrangePrimary.copy(alpha = 0.16f) else MoSurfaceSecondary,
    border = BorderStroke(1.dp, if (highlighted) MoOrangePrimary else MoBorderSubtle),
    modifier = modifier.minimumInteractiveComponentSize(),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = if (highlighted) MoOrangePrimary else MoTextPrimary,
        modifier = Modifier.size(15.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (highlighted) MoOrangePrimary else MoTextPrimary,
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

private fun formatSize(bytes: Long): String {
  if (bytes <= 0L) return "0 MB"
  val mb = bytes.toDouble() / (1024.0 * 1024.0)
  return if (mb >= 1024.0) {
    String.format(Locale.US, "%.2f GB", mb / 1024.0)
  } else {
    String.format(Locale.US, "%.1f MB", mb)
  }
}

private fun formatSpeed(bytesPerSec: Long): String? {
  if (bytesPerSec <= 0L) return null
  val kb = bytesPerSec.toDouble() / 1024.0
  return if (kb >= 1024.0) {
    String.format(Locale.US, "%.1f MB/s", kb / 1024.0)
  } else {
    String.format(Locale.US, "%.0f KB/s", kb)
  }
}

private fun formatEta(downloadedBytes: Long, totalBytes: Long, speedBytesPerSec: Long): String? {
  if (speedBytesPerSec <= 0L || totalBytes <= downloadedBytes) return null
  val remainingSec = (totalBytes - downloadedBytes) / speedBytesPerSec
  return when {
    remainingSec < 60L -> "${remainingSec}s left"
    remainingSec < 3600L -> "${remainingSec / 60L}m ${remainingSec % 60L}s left"
    else -> "${remainingSec / 3600L}h ${(remainingSec % 3600L) / 60L}m left"
  }
}
