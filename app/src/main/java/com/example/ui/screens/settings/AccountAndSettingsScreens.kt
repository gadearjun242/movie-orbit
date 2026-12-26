package com.example.ui.screens.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.core.content.ContextCompat
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.model.BackendConnectionConfig
import com.example.model.NotificationItem
import com.example.model.NotificationKind
import com.example.model.PersonalChannelInfo
import com.example.model.PersonalChannelState
import com.example.model.UserPreferences
import com.example.model.UserProfile
import com.example.telegram.TdlibAuthStage
import com.example.ui.components.MovieOrbitConfirmationDialog
import com.example.ui.components.MovieOrbitEmptyState
import com.example.ui.components.MovieOrbitPrimaryButton
import com.example.ui.components.MovieOrbitSecondaryButton
import com.example.ui.components.SubScreenTopBar
import com.example.ui.components.TdlibDeviceSessionCard
import com.example.ui.components.WhyTelegramBottomSheet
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

private enum class NotificationFilterTab(val label: String) {
  ALL("All"),
  NEW_MOVIES("New Movies"),
  FOR_YOU("For You"),
  DOWNLOADS("Downloads"),
  ALERTS("Alerts")
}

@Composable
fun NotificationsScreen(
  notifications: List<NotificationItem>,
  onBackClick: () -> Unit,
  onMarkAllRead: () -> Unit,
  onNotificationClick: (NotificationItem) -> Unit,
) {
  var selectedFilter by remember { mutableStateOf(NotificationFilterTab.ALL) }
  val filteredNotifications = remember(notifications, selectedFilter) {
    when (selectedFilter) {
      NotificationFilterTab.ALL -> notifications
      NotificationFilterTab.NEW_MOVIES -> notifications.filter { it.kind == NotificationKind.NEW_MOVIE }
      NotificationFilterTab.FOR_YOU -> notifications.filter {
        it.kind == NotificationKind.RECOMMENDATION || it.kind == NotificationKind.FAVORITE_UPDATE
      }
      NotificationFilterTab.DOWNLOADS -> notifications.filter { it.kind == NotificationKind.DOWNLOAD_COMPLETE }
      NotificationFilterTab.ALERTS -> notifications.filter {
        it.kind == NotificationKind.TELEGRAM_ACCOUNT || it.kind == NotificationKind.ANNOUNCEMENT
      }
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MoBackground)
      .navigationBarsPadding(),
  ) {
    SubScreenTopBar(
      title = "Notifications",
      onBackClick = onBackClick,
      trailingActionLabel = if (notifications.any { it.isUnread }) "Mark all read" else null,
      trailingActionColor = MoOrangePrimary,
      onTrailingActionClick = onMarkAllRead,
    )

    if (notifications.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        MovieOrbitEmptyState(
          icon = Icons.Filled.NotificationsNone,
          title = "No notifications yet",
          subtitle = "Updates about new films, personalized recommendations, downloads, and your personal channel will appear here.",
        )
      }
    } else {
      LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(NotificationFilterTab.entries, key = { it.name }, contentType = { "notif_tab" }) { tab ->
          val active = selectedFilter == tab
          Surface(
            onClick = { selectedFilter = tab },
            shape = RoundedCornerShape(999.dp),
            color = if (active) MoOrangePrimary.copy(alpha = 0.18f) else MoSurfaceRaised,
            border = BorderStroke(1.dp, if (active) MoOrangePrimary else MoBorderSubtle),
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .height(40.dp)
              .testTag("notif_filter_${tab.name.lowercase()}"),
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.padding(horizontal = 14.dp),
            ) {
              Text(
                text = tab.label,
                style = MaterialTheme.typography.labelLarge,
                color = if (active) MoOrangePrimary else MoTextSecondary,
              )
            }
          }
        }
      }

      if (filteredNotifications.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          MovieOrbitEmptyState(
            icon = Icons.Filled.NotificationsNone,
            title = "Nothing in ${selectedFilter.label}",
            subtitle = "Switch tabs above to view all MovieOrbit alerts and recommendations.",
          )
        }
      } else {
        LazyColumn(
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(filteredNotifications, key = { it.id }, contentType = { "notification_card" }) { item ->
            val (icon, tint, categoryLabel) = when (item.kind) {
              NotificationKind.NEW_MOVIE -> Triple(Icons.Filled.Movie, MoOrangePrimary, "New Movie")
              NotificationKind.FAVORITE_UPDATE -> Triple(Icons.Filled.Favorite, MoOrangePrimary, "Favorite")
              NotificationKind.TELEGRAM_ACCOUNT -> Triple(Icons.Filled.CheckCircle, MoSuccess, "Account")
              NotificationKind.DOWNLOAD_COMPLETE -> Triple(Icons.Filled.Download, MoSuccess, "Download")
              NotificationKind.RECOMMENDATION -> Triple(Icons.Filled.Notifications, MoOrangePrimary, "For You")
              NotificationKind.ANNOUNCEMENT -> Triple(Icons.Filled.Campaign, MoWarning, "Announcement")
            }
            Surface(
              onClick = { onNotificationClick(item) },
              shape = RoundedCornerShape(18.dp),
              color = MoSurfaceRaised,
              border = BorderStroke(1.dp, if (item.isUnread) MoOrangePrimary.copy(alpha = 0.35f) else MoBorderSubtle),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("notification_item_${item.id}"),
            ) {
              Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                Box(
                  modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.16f)),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(icon, contentDescription = categoryLabel, tint = tint, modifier = Modifier.size(22.dp))
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = item.title,
                      style = MaterialTheme.typography.titleMedium,
                      color = MoTextPrimary,
                      modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                      modifier = Modifier
                        .clip(CircleShape)
                        .background(tint.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                      Text(categoryLabel, style = MaterialTheme.typography.labelSmall, color = tint)
                    }
                    if (item.isUnread) {
                      Spacer(modifier = Modifier.width(6.dp))
                      Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(MoOrangePrimary))
                    }
                  }
                  if (item.body.isNotBlank()) {
                    Text(item.body, style = MaterialTheme.typography.bodyMedium, color = MoTextSecondary)
                  }
                  Text(item.timestampLabel, style = MaterialTheme.typography.bodySmall, color = MoTextMuted)
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun SettingsScreen(
  preferences: UserPreferences,
  profile: UserProfile,
  backendStatus: BackendConnectionConfig,
  onBackClick: () -> Unit,
  onUpdatePreferences: (UserPreferences) -> Unit,
  onUpdateBackendUrl: (String) -> Unit,
  onTelegramAccountClick: () -> Unit,
  onHelpSupportClick: () -> Unit,
  onAboutClick: () -> Unit,
) {
  var showBackendDialog by remember { mutableStateOf(false) }
  var showPrivacyDialog by remember { mutableStateOf(false) }
  var showAppearanceDialog by remember { mutableStateOf(false) }
  var showLanguageDialog by remember { mutableStateOf(false) }
  val context = LocalContext.current
  val notifPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    onUpdatePreferences(preferences.copy(notificationsEnabled = granted))
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MoBackground)
      .navigationBarsPadding(),
  ) {
    SubScreenTopBar(title = "Settings", onBackClick = onBackClick)

    Column(
      modifier = Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp),
      verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
      SettingsSectionHeader("APP & PLAYBACK")
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column {
          SettingsValueRow(
            icon = Icons.Filled.DarkMode,
            title = "Appearance",
            value = preferences.appearanceMode,
            onClick = { showAppearanceDialog = true },
          )
          HorizontalDivider(color = MoBorderSubtle)
          SettingsValueRow(
            icon = Icons.Filled.PlayCircle,
            title = "Playback preferences",
            value = preferences.playbackQuality,
            onClick = {
              val next = if (preferences.playbackQuality == "Auto quality") "Data saver" else "Auto quality"
              onUpdatePreferences(preferences.copy(playbackQuality = next))
            },
          )
          HorizontalDivider(color = MoBorderSubtle)
          SettingsSwitchRow(
            icon = Icons.Filled.Download,
            title = "Wi-Fi only downloads",
            checked = preferences.wifiOnlyDownloads,
            onCheckedChange = { onUpdatePreferences(preferences.copy(wifiOnlyDownloads = it)) },
          )
          HorizontalDivider(color = MoBorderSubtle)
          SettingsSwitchRow(
            icon = Icons.Filled.Notifications,
            title = "Notification preferences",
            checked = preferences.notificationsEnabled,
            onCheckedChange = { enable ->
              if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                  context,
                  Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                  onUpdatePreferences(preferences.copy(notificationsEnabled = true))
                } else {
                  notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
              } else {
                onUpdatePreferences(preferences.copy(notificationsEnabled = enable))
              }
            },
          )
          HorizontalDivider(color = MoBorderSubtle)
          SettingsValueRow(
            icon = Icons.Filled.Language,
            title = "Language",
            value = preferences.appLanguage,
            onClick = { showLanguageDialog = true },
          )
        }
      }

      SettingsSectionHeader("ACCOUNT & PRIVACY")
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column {
          SettingsValueRow(
            icon = Icons.Filled.Lock,
            title = "Privacy",
            value = if (preferences.analyticsConsent) "Analytics on" else "Minimal",
            onClick = { showPrivacyDialog = true },
          )
          HorizontalDivider(color = MoBorderSubtle)
          SettingsValueRow(
            icon = Icons.AutoMirrored.Filled.Send,
            title = "Connected Telegram account",
            value = if (profile.isSignedIn) profile.username else "Not connected",
            valueColor = if (profile.isSignedIn) MoSuccess else MoTextSecondary,
            onClick = onTelegramAccountClick,
          )
          HorizontalDivider(color = MoBorderSubtle)
          SettingsValueRow(
            icon = Icons.Filled.Shield,
            title = "Server connection",
            value = if (backendStatus.isBackendReachable) "Connected" else "Configure",
            valueColor = if (backendStatus.isBackendReachable) MoSuccess else MoWarning,
            onClick = { showBackendDialog = true },
          )
        }
      }

      SettingsSectionHeader("SUPPORT & INFO")
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column {
          SettingsValueRow(icon = Icons.AutoMirrored.Rounded.HelpOutline, title = "Help and support", value = "", onClick = onHelpSupportClick)
          HorizontalDivider(color = MoBorderSubtle)
          SettingsValueRow(icon = Icons.Filled.Info, title = "About MovieOrbit", value = "", onClick = onAboutClick)
        }
      }

      Spacer(modifier = Modifier.height(16.dp))
    }
  }

  if (showBackendDialog) {
    var draftUrl by remember(backendStatus.apiBaseUrl) { mutableStateOf(backendStatus.apiBaseUrl) }
    Dialog(onDismissRequest = { showBackendDialog = false }) {
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
      ) {
        Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("Server Connection", style = MaterialTheme.typography.headlineSmall)
          Text(
            text = "Enter your MovieOrbit server address (HTTPS recommended) to connect to your catalogue and sync your library.",
            style = MaterialTheme.typography.bodySmall,
            color = MoTextSecondary,
          )
          OutlinedTextField(
            value = draftUrl,
            onValueChange = { draftUrl = it },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = MoOrangePrimary,
              unfocusedBorderColor = MoBorderSubtle,
              focusedTextColor = MoTextPrimary,
              unfocusedTextColor = MoTextPrimary,
            ),
            modifier = Modifier.fillMaxWidth(),
          )
          MovieOrbitPrimaryButton(
            text = "Save & check connection",
            onClick = {
              onUpdateBackendUrl(draftUrl)
              showBackendDialog = false
            },
            modifier = Modifier.fillMaxWidth(),
          )
          MovieOrbitSecondaryButton(
            text = "Cancel",
            onClick = { showBackendDialog = false },
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }
  }

  if (showPrivacyDialog) {
    Dialog(onDismissRequest = { showPrivacyDialog = false }) {
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
      ) {
        Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
          Text("Privacy Preferences", style = MaterialTheme.typography.headlineSmall)
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text("Personalised recommendations", style = MaterialTheme.typography.bodyMedium, color = MoTextPrimary, modifier = Modifier.weight(1f))
            Switch(
              checked = preferences.recommendationsConsent,
              onCheckedChange = { onUpdatePreferences(preferences.copy(recommendationsConsent = it)) },
              colors = SwitchDefaults.colors(checkedTrackColor = MoOrangePrimary, checkedThumbColor = MoBackground),
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text("Usage analytics", style = MaterialTheme.typography.bodyMedium, color = MoTextPrimary, modifier = Modifier.weight(1f))
            Switch(
              checked = preferences.analyticsConsent,
              onCheckedChange = { onUpdatePreferences(preferences.copy(analyticsConsent = it)) },
              colors = SwitchDefaults.colors(checkedTrackColor = MoOrangePrimary, checkedThumbColor = MoBackground),
            )
          }
          MovieOrbitPrimaryButton(
            text = "Done",
            onClick = { showPrivacyDialog = false },
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }
  }

  if (showAppearanceDialog) {
    Dialog(onDismissRequest = { showAppearanceDialog = false }) {
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
      ) {
        Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("Cinema Dark Theme", style = MaterialTheme.typography.headlineSmall)
          Text(
            text = "MovieOrbit uses a dedicated dark charcoal cinema palette designed for comfortable movie browsing and playback.",
            style = MaterialTheme.typography.bodyMedium,
            color = MoTextSecondary,
          )
          MovieOrbitPrimaryButton(
            text = "Got it",
            onClick = { showAppearanceDialog = false },
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }
  }

  if (showLanguageDialog) {
    val languageChoices = listOf("English", "Spanish", "French", "Hindi", "Japanese", "Korean")
    Dialog(onDismissRequest = { showLanguageDialog = false }) {
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
      ) {
        Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("App Language", style = MaterialTheme.typography.headlineSmall)
          languageChoices.forEach { lang ->
            val selected = preferences.appLanguage == lang
            Surface(
              onClick = {
                onUpdatePreferences(preferences.copy(appLanguage = lang))
                showLanguageDialog = false
              },
              shape = RoundedCornerShape(12.dp),
              color = if (selected) MoOrangePrimary.copy(alpha = 0.16f) else MoSurfaceSecondary,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = if (selected) "$lang (Selected)" else lang,
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) MoOrangePrimary else MoTextPrimary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
              )
            }
          }
          MovieOrbitSecondaryButton(
            text = "Cancel",
            onClick = { showLanguageDialog = false },
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }
  }
}

@Composable
fun TelegramAccountScreen(
  profile: UserProfile,
  channelInfo: PersonalChannelInfo,
  tdlibStage: TdlibAuthStage = TdlibAuthStage.Uninitialized,
  onBackClick: () -> Unit,
  onSetupOrReconnectChannel: () -> Unit,
  onDisconnectChannel: () -> Unit,
  onSignOut: () -> Unit,
  onDeleteAccount: () -> Unit = {},
  onInitializeTdlib: (apiId: String?, apiHash: String?) -> Unit = { _, _ -> },
  onRequestTdlibQr: () -> Unit = {},
  onOpenTelegramLink: (String) -> Unit = {},
  onSubmitTdlibPhone: (String) -> Unit = {},
  onSubmitTdlibCode: (String) -> Unit = {},
  onSubmitTdlibPassword: (String) -> Unit = {},
  onAutoCreateChannelViaTdlib: () -> Unit = {},
) {
  var showWhySheet by remember { mutableStateOf(false) }
  var showDisconnectDialog by remember { mutableStateOf(false) }
  var showSignOutDialog by remember { mutableStateOf(false) }
  var showDeleteDialog by remember { mutableStateOf(false) }
  val channelConnected = channelInfo.state == PersonalChannelState.CONNECTED

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MoBackground)
      .navigationBarsPadding(),
  ) {
    SubScreenTopBar(title = "Telegram account", onBackClick = onBackClick)

    Column(
      modifier = Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(profile.displayName, style = MaterialTheme.typography.titleLarge, color = MoTextPrimary)
              Text(profile.username, style = MaterialTheme.typography.bodyMedium, color = MoTextSecondary)
            }
            Box(
              modifier = Modifier
                .clip(CircleShape)
                .background((if (profile.isSignedIn) MoSuccess else MoWarning).copy(alpha = 0.16f))
                .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
              Text(
                text = if (profile.isSignedIn) "Connected" else "Not signed in",
                style = MaterialTheme.typography.labelSmall,
                color = if (profile.isSignedIn) MoSuccess else MoWarning,
              )
            }
          }
          HorizontalDivider(color = MoBorderSubtle)
          Text(
            text = "Your session stays encrypted on this device, and your private Telegram chats or messages are never accessed.",
            style = MaterialTheme.typography.bodySmall,
            color = MoTextSecondary,
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(20.dp),
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Personal channel", style = MaterialTheme.typography.titleLarge, color = MoTextPrimary)
            Box(
              modifier = Modifier
                .clip(CircleShape)
                .background((if (channelConnected) MoSuccess else MoWarning).copy(alpha = 0.16f))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
              Text(
                text = if (channelConnected) "Linked" else "Action needed",
                style = MaterialTheme.typography.labelSmall,
                color = if (channelConnected) MoSuccess else MoWarning,
              )
            }
          }
          Text(
            text = if (channelConnected) {
              "Linked channel: ${channelInfo.channelTitle}. MovieOrbit bot only holds posting permission."
            } else {
              "Create your private MovieOrbit Telegram channel to receive authorized movie deliveries."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MoTextSecondary,
          )
        }
      }

      TdlibDeviceSessionCard(
        tdlibStage = tdlibStage,
        isChannelConnected = channelConnected,
        onInitializeTdlib = onInitializeTdlib,
        onRequestQrAuth = onRequestTdlibQr,
        onOpenTelegramLink = onOpenTelegramLink,
        onSubmitPhone = onSubmitTdlibPhone,
        onSubmitCode = onSubmitTdlibCode,
        onSubmitPassword = onSubmitTdlibPassword,
        onCreateChannelViaTdlib = onAutoCreateChannelViaTdlib,
      )

      MovieOrbitPrimaryButton(
        text = if (channelConnected) "Reconnect personal channel" else "Set up personal channel",
        onClick = onSetupOrReconnectChannel,
        leadingIcon = {
          Icon(Icons.Filled.Refresh, contentDescription = null, tint = MoBackground, modifier = Modifier.size(18.dp))
        },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("setup_personal_channel_cta"),
      )

      if (channelConnected) {
        MovieOrbitSecondaryButton(
          text = "Disconnect personal channel",
          onClick = { showDisconnectDialog = true },
          contentColor = MoWarning,
          leadingIcon = {
            Icon(Icons.Filled.LinkOff, contentDescription = null, tint = MoWarning, modifier = Modifier.size(18.dp))
          },
          modifier = Modifier.fillMaxWidth(),
        )
      }

      if (profile.isSignedIn) {
        MovieOrbitSecondaryButton(
          text = "Sign out",
          onClick = { showSignOutDialog = true },
          contentColor = MoError,
          leadingIcon = {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = MoError, modifier = Modifier.size(18.dp))
          },
          modifier = Modifier.fillMaxWidth(),
        )
        MovieOrbitSecondaryButton(
          text = "Delete MovieOrbit account",
          onClick = { showDeleteDialog = true },
          contentColor = MoError,
          leadingIcon = {
            Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = MoError, modifier = Modifier.size(18.dp))
          },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("delete_account_button"),
        )
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(10.dp))
          .clickable { showWhySheet = true }
          .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(Icons.Filled.Shield, contentDescription = null, tint = MoOrangePrimary, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("What MovieOrbit can and cannot see", style = MaterialTheme.typography.labelLarge, color = MoOrangePrimary)
      }
    }
  }

  if (showWhySheet) {
    WhyTelegramBottomSheet(onDismiss = { showWhySheet = false })
  }
  if (showDisconnectDialog) {
    MovieOrbitConfirmationDialog(
      icon = Icons.Filled.LinkOff,
      title = "Disconnect personal channel?",
      message = "MovieOrbit will stop sending new movie posts to your Telegram channel. You can also remove the MovieOrbit bot from your channel admins anytime.",
      confirmLabel = "Disconnect",
      onConfirm = {
        showDisconnectDialog = false
        onDisconnectChannel()
      },
      onDismiss = { showDisconnectDialog = false },
    )
  }
  if (showSignOutDialog) {
    MovieOrbitConfirmationDialog(
      icon = Icons.AutoMirrored.Filled.Logout,
      title = "Sign out of MovieOrbit?",
      message = "Encrypted session tokens on this device will be cleared.",
      confirmLabel = "Sign out",
      onConfirm = {
        showSignOutDialog = false
        onSignOut()
      },
      onDismiss = { showSignOutDialog = false },
    )
  }
  if (showDeleteDialog) {
    MovieOrbitConfirmationDialog(
      icon = Icons.Filled.DeleteForever,
      title = "Delete MovieOrbit account?",
      message = "This permanently deletes your MovieOrbit account, watch history, favorites, and saved session data on this device.",
      confirmLabel = "Delete permanently",
      onConfirm = {
        showDeleteDialog = false
        onDeleteAccount()
      },
      onDismiss = { showDeleteDialog = false },
    )
  }
}

@Composable
fun AboutMovieOrbitScreen(
  onBackClick: () -> Unit,
  onOpenHelp: () -> Unit,
) {
  var legalDialogTitle by remember { mutableStateOf<String?>(null) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MoBackground)
      .navigationBarsPadding(),
  ) {
    SubScreenTopBar(title = "About MovieOrbit", onBackClick = onBackClick)

    Column(
      modifier = Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Box(
            modifier = Modifier
              .size(86.dp)
              .clip(CircleShape)
              .background(
                androidx.compose.ui.graphics.Brush.radialGradient(
                  colors = listOf(
                    MoOrangePrimary.copy(alpha = 0.28f),
                    MoSurfaceSecondary,
                    MoSurfaceRaised,
                  )
                )
              )
              .border(1.5.dp, MoOrangePrimary.copy(alpha = 0.55f), CircleShape),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              painter = painterResource(id = R.drawable.ic_movieorbit_emblem),
              contentDescription = "MovieOrbit Logo",
              tint = Color.Unspecified,
              modifier = Modifier.size(52.dp),
            )
          }
          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = buildAnnotatedString {
              withStyle(SpanStyle(color = MoTextPrimary, fontWeight = FontWeight.Bold)) { append("Movie") }
              withStyle(SpanStyle(color = MoOrangePrimary, fontWeight = FontWeight.Bold)) { append("Orbit") }
            },
            style = MaterialTheme.typography.headlineMedium,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text("Version 1.0.0 (Build 1)", style = MaterialTheme.typography.bodySmall, color = MoTextMuted)
          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = "Discover films, save your favourites, and watch through your private MovieOrbit space.",
            style = MaterialTheme.typography.bodyMedium,
            color = MoTextSecondary,
            textAlign = TextAlign.Center,
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(18.dp),
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column {
          AboutLinkRow("Terms") { legalDialogTitle = "Terms of Service" }
          HorizontalDivider(color = MoBorderSubtle)
          AboutLinkRow("Privacy") { legalDialogTitle = "Privacy Policy" }
          HorizontalDivider(color = MoBorderSubtle)
          AboutLinkRow("Help") { onOpenHelp() }
          HorizontalDivider(color = MoBorderSubtle)
          AboutLinkRow("Contact") { legalDialogTitle = "Contact MovieOrbit" }
        }
      }

      Surface(
        shape = RoundedCornerShape(18.dp),
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("MOVIE-DATA CREDITS", style = MaterialTheme.typography.labelMedium, color = MoTextMuted)
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(MoSurfaceSecondary)
                .border(1.dp, MoBorderSubtle, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
              Text("TMDB", style = MaterialTheme.typography.labelSmall, color = MoTextPrimary)
            }
          }
          Text(
            text = "This product uses the TMDB API but is not endorsed or certified by TMDB.",
            style = MaterialTheme.typography.bodyMedium,
            color = MoTextSecondary,
          )
        }
      }
      Spacer(modifier = Modifier.height(16.dp))
    }
  }

  legalDialogTitle?.let { title ->
    Dialog(onDismissRequest = { legalDialogTitle = null }) {
      Surface(shape = RoundedCornerShape(20.dp), color = MoSurfaceRaised, border = BorderStroke(1.dp, MoBorderSubtle)) {
        Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(title, style = MaterialTheme.typography.headlineSmall)
          Text(
            text = when (title) {
              "Privacy Policy" -> "MovieOrbit stores your session encrypted on this device and never collects your Telegram password or login code. You can disconnect your personal channel or delete your account anytime."
              "Terms of Service" -> "MovieOrbit only distributes authorized video titles. Respect regional rights and personal-use guidelines."
              else -> "Reach MovieOrbit support via your configured administrator contact channel."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MoTextSecondary,
          )
          MovieOrbitPrimaryButton(text = "Close", onClick = { legalDialogTitle = null }, modifier = Modifier.fillMaxWidth())
        }
      }
    }
  }
}

@Composable
fun HelpSupportScreen(
  onBackClick: () -> Unit,
  onReturnHome: () -> Unit,
) {
  val faqs = listOf(
    "Signing in with Telegram" to "Tap Continue with Telegram and approve inside Telegram. MovieOrbit never asks for your Telegram password or login code.",
    "Personal MovieOrbit channel" to "With your consent, MovieOrbit creates one private channel belonging to you and adds the MovieOrbit bot only to post movies.",
    "A movie will not play" to "Make sure your personal channel is connected and wait a moment for the movie to appear in your channel before tapping Play.",
    "Finding a movie" to "Use Search or Filters in the Movies tab to filter by genre, release year, minimum rating, or watchable availability.",
    "Managing favorites" to "Tap the heart icon on any movie card or details page to save titles for quick access even offline.",
    "Privacy and account access" to "Your session stays encrypted on this device. You can disconnect your channel or sign out anytime in Settings.",
  )
  var expandedIndex by remember { mutableStateOf(0) }
  var showSupportMessage by remember { mutableStateOf(false) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MoBackground)
      .navigationBarsPadding(),
  ) {
    SubScreenTopBar(title = "Help & support", onBackClick = onBackClick)

    Column(
      modifier = Modifier
        .weight(1f)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        text = "Quick answers for setting up Telegram, finding movies, and watching in your personal MovieOrbit space.",
        style = MaterialTheme.typography.bodyLarge,
        color = MoTextSecondary,
      )

      Surface(
        shape = RoundedCornerShape(18.dp),
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column {
          faqs.forEachIndexed { idx, (question, answer) ->
            val expanded = expandedIndex == idx
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .clickable { expandedIndex = if (expanded) -1 else idx }
                .padding(horizontal = 18.dp, vertical = 16.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = question,
                  style = MaterialTheme.typography.titleMedium,
                  color = MoTextPrimary,
                  modifier = Modifier.weight(1f),
                )
                Icon(
                  imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                  contentDescription = null,
                  tint = if (expanded) MoOrangePrimary else MoTextSecondary,
                )
              }
              AnimatedVisibility(visible = expanded) {
                Text(
                  text = answer,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MoTextSecondary,
                  modifier = Modifier.padding(top = 10.dp),
                )
              }
            }
            if (idx < faqs.lastIndex) {
              HorizontalDivider(color = MoBorderSubtle)
            }
          }
        }
      }
    }

    Column(
      modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      MovieOrbitPrimaryButton(
        text = "Contact support",
        onClick = { showSupportMessage = true },
        leadingIcon = {
          Icon(Icons.Filled.SupportAgent, contentDescription = null, tint = MoBackground, modifier = Modifier.size(18.dp))
        },
        modifier = Modifier.fillMaxWidth(),
      )
      MovieOrbitSecondaryButton(
        text = "Return to MovieOrbit",
        onClick = onReturnHome,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }

  if (showSupportMessage) {
    Dialog(onDismissRequest = { showSupportMessage = false }) {
      Surface(shape = RoundedCornerShape(20.dp), color = MoSurfaceRaised, border = BorderStroke(1.dp, MoBorderSubtle)) {
        Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("Support", style = MaterialTheme.typography.headlineSmall)
          Text(
            text = "For account help, never share Telegram login codes or passwords. Reach out to your MovieOrbit administrator with your MovieOrbit username.",
            style = MaterialTheme.typography.bodyMedium,
            color = MoTextSecondary,
          )
          MovieOrbitPrimaryButton(text = "OK", onClick = { showSupportMessage = false }, modifier = Modifier.fillMaxWidth())
        }
      }
    }
  }
}

@Composable
private fun SettingsSectionHeader(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelMedium,
    color = MoTextMuted,
    modifier = Modifier.padding(horizontal = 4.dp),
  )
}

@Composable
private fun SettingsValueRow(
  icon: ImageVector,
  title: String,
  value: String,
  valueColor: Color = MoTextSecondary,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .minimumInteractiveComponentSize()
      .clickable(onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 15.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, contentDescription = null, tint = MoOrangePrimary, modifier = Modifier.size(20.dp))
    Spacer(modifier = Modifier.width(14.dp))
    Text(title, style = MaterialTheme.typography.titleMedium, color = MoTextPrimary, modifier = Modifier.weight(1f))
    if (value.isNotEmpty()) {
      Text(value, style = MaterialTheme.typography.bodyMedium, color = valueColor)
      Spacer(modifier = Modifier.width(6.dp))
    }
    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MoTextSecondary)
  }
}

@Composable
private fun SettingsSwitchRow(
  icon: ImageVector,
  title: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .minimumInteractiveComponentSize()
      .padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, contentDescription = null, tint = MoOrangePrimary, modifier = Modifier.size(20.dp))
    Spacer(modifier = Modifier.width(14.dp))
    Text(title, style = MaterialTheme.typography.titleMedium, color = MoTextPrimary, modifier = Modifier.weight(1f))
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      colors = SwitchDefaults.colors(
        checkedThumbColor = MoBackground,
        checkedTrackColor = MoOrangePrimary,
        uncheckedThumbColor = MoTextSecondary,
        uncheckedTrackColor = MoSurfaceSecondary,
      ),
    )
  }
}

@Composable
private fun AboutLinkRow(title: String, onClick: () -> Unit) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .minimumInteractiveComponentSize()
      .clickable(onClick = onClick)
      .padding(horizontal = 18.dp, vertical = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(title, style = MaterialTheme.typography.titleMedium, color = MoTextPrimary)
    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MoTextSecondary)
  }
}
