package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.telegram.TdlibAuthStage
import com.example.ui.theme.MoBackground
import com.example.ui.theme.MoBorderSubtle
import com.example.ui.theme.MoError
import com.example.ui.theme.MoOrangePrimary
import com.example.ui.theme.MoSuccess
import com.example.ui.theme.MoSurfaceRaised
import com.example.ui.theme.MoSurfaceSecondary
import com.example.ui.theme.MoTextPrimary
import com.example.ui.theme.MoTextSecondary
import com.example.ui.theme.MoWarning

/**
 * Reusable card managing on-device TDLib MTProto authorization for direct 2 GB streaming
 * from the user's personal Telegram channel into Media3 ExoPlayer.
 */
@Composable
fun TdlibDeviceSessionCard(
  tdlibStage: TdlibAuthStage,
  isChannelConnected: Boolean,
  onInitializeTdlib: (apiId: String?, apiHash: String?) -> Unit,
  onRequestQrAuth: () -> Unit,
  onOpenTelegramLink: (String) -> Unit,
  onSubmitPhone: (String) -> Unit,
  onSubmitCode: (String) -> Unit,
  onSubmitPassword: (String) -> Unit,
  onCreateChannelViaTdlib: (() -> Unit)? = null,
) {
  var showManualApiFields by remember { mutableStateOf(false) }
  var apiIdDraft by remember { mutableStateOf("") }
  var apiHashDraft by remember { mutableStateOf("") }
  var phoneDraft by remember { mutableStateOf("") }
  var codeDraft by remember { mutableStateOf("") }
  var passwordDraft by remember { mutableStateOf("") }

  val isReady = tdlibStage is TdlibAuthStage.Ready
  val badgeColor = when (tdlibStage) {
    is TdlibAuthStage.Ready -> MoSuccess
    is TdlibAuthStage.Error -> MoError
    is TdlibAuthStage.Uninitialized -> MoWarning
    else -> MoOrangePrimary
  }
  val badgeLabel = when (tdlibStage) {
    is TdlibAuthStage.Ready -> "Direct Playback Ready"
    is TdlibAuthStage.Initializing -> "Starting"
    is TdlibAuthStage.WaitQrConfirmation -> "Approve in Telegram"
    is TdlibAuthStage.WaitCode -> "Enter Code"
    is TdlibAuthStage.WaitPassword -> "2FA Password"
    is TdlibAuthStage.WaitPhoneNumber -> "Sign In Needed"
    is TdlibAuthStage.Error -> "Action Needed"
    is TdlibAuthStage.Uninitialized -> "Not Connected"
  }

  Surface(
    shape = RoundedCornerShape(20.dp),
    color = MoSurfaceRaised,
    border = BorderStroke(1.dp, MoBorderSubtle),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("tdlib_device_session_card"),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = if (isReady) Icons.Filled.CheckCircle else Icons.Filled.Bolt,
            contentDescription = null,
            tint = if (isReady) MoSuccess else MoOrangePrimary,
            modifier = Modifier.size(20.dp),
          )
          Text("Instant Full-Movie Streaming", style = MaterialTheme.typography.titleMedium, color = MoTextPrimary)
        }
        Box(
          modifier = Modifier
            .clip(CircleShape)
            .background(badgeColor.copy(alpha = 0.16f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
          Text(badgeLabel, style = MaterialTheme.typography.labelSmall, color = badgeColor)
        }
      }

      Text(
        text = "Stream full-length movies (up to 2 GB) straight from your personal Telegram channel with fast seeking and minimal storage use.",
        style = MaterialTheme.typography.bodySmall,
        color = MoTextSecondary,
      )

      when (tdlibStage) {
        is TdlibAuthStage.Uninitialized, is TdlibAuthStage.Error -> {
          if (tdlibStage is TdlibAuthStage.Error) {
            Text(
              text = tdlibStage.message,
              style = MaterialTheme.typography.bodySmall,
              color = MoError,
            )
          }
          MovieOrbitPrimaryButton(
            text = "Enable direct playback",
            onClick = {
              onInitializeTdlib(
                apiIdDraft.takeIf { showManualApiFields && it.isNotBlank() },
                apiHashDraft.takeIf { showManualApiFields && it.isNotBlank() },
              )
            },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("tdlib_enable_button"),
          )
          MovieOrbitSecondaryButton(
            text = if (showManualApiFields) "Hide custom app keys" else "Use custom Telegram app keys (Optional)",
            onClick = { showManualApiFields = !showManualApiFields },
            modifier = Modifier.fillMaxWidth(),
          )
          if (showManualApiFields) {
            OutlinedTextField(
              value = apiIdDraft,
              onValueChange = { apiIdDraft = it },
              label = { Text("Telegram API ID") },
              singleLine = true,
              colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MoOrangePrimary,
                unfocusedBorderColor = MoBorderSubtle,
                focusedTextColor = MoTextPrimary,
                unfocusedTextColor = MoTextPrimary,
              ),
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = apiHashDraft,
              onValueChange = { apiHashDraft = it },
              label = { Text("Telegram API Hash") },
              singleLine = true,
              visualTransformation = PasswordVisualTransformation(),
              colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MoOrangePrimary,
                unfocusedBorderColor = MoBorderSubtle,
                focusedTextColor = MoTextPrimary,
                unfocusedTextColor = MoTextPrimary,
              ),
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }

        is TdlibAuthStage.Initializing -> {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(MoSurfaceSecondary)
              .padding(12.dp),
          ) {
            CircularProgressIndicator(color = MoOrangePrimary, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text("Connecting direct playback...", style = MaterialTheme.typography.bodySmall, color = MoTextPrimary)
          }
        }

        is TdlibAuthStage.WaitPhoneNumber -> {
          MovieOrbitPrimaryButton(
            text = "Approve via Telegram app",
            onClick = onRequestQrAuth,
            leadingIcon = {
              Icon(Icons.Filled.QrCode2, contentDescription = null, tint = MoBackground, modifier = Modifier.size(18.dp))
            },
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = phoneDraft,
            onValueChange = { phoneDraft = it },
            label = { Text("Or enter phone number (+15551234567)") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = MoOrangePrimary,
              unfocusedBorderColor = MoBorderSubtle,
              focusedTextColor = MoTextPrimary,
              unfocusedTextColor = MoTextPrimary,
            ),
            modifier = Modifier.fillMaxWidth(),
          )
          MovieOrbitSecondaryButton(
            text = "Send Telegram login code",
            enabled = phoneDraft.trim().length >= 6,
            onClick = { onSubmitPhone(phoneDraft) },
            modifier = Modifier.fillMaxWidth(),
          )
        }

        is TdlibAuthStage.WaitQrConfirmation -> {
          Text(
            text = "Tap below to approve direct streaming inside your Telegram app.",
            style = MaterialTheme.typography.bodySmall,
            color = MoTextPrimary,
          )
          MovieOrbitPrimaryButton(
            text = "Open Telegram approval",
            onClick = { onOpenTelegramLink(tdlibStage.qrLink) },
            modifier = Modifier.fillMaxWidth(),
          )
        }

        is TdlibAuthStage.WaitCode -> {
          OutlinedTextField(
            value = codeDraft,
            onValueChange = { codeDraft = it },
            label = { Text("Telegram verification code") },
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
            text = "Verify code",
            enabled = codeDraft.trim().length >= 4,
            onClick = { onSubmitCode(codeDraft) },
            modifier = Modifier.fillMaxWidth(),
          )
        }

        is TdlibAuthStage.WaitPassword -> {
          if (tdlibStage.passwordHint.isNotBlank()) {
            Text(
              text = "2FA hint: ${tdlibStage.passwordHint}",
              style = MaterialTheme.typography.bodySmall,
              color = MoTextSecondary,
            )
          }
          OutlinedTextField(
            value = passwordDraft,
            onValueChange = { passwordDraft = it },
            label = { Text("Telegram 2FA Cloud Password") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = MoOrangePrimary,
              unfocusedBorderColor = MoBorderSubtle,
              focusedTextColor = MoTextPrimary,
              unfocusedTextColor = MoTextPrimary,
            ),
            modifier = Modifier.fillMaxWidth(),
          )
          MovieOrbitPrimaryButton(
            text = "Unlock playback",
            enabled = passwordDraft.isNotEmpty(),
            onClick = { onSubmitPassword(passwordDraft) },
            modifier = Modifier.fillMaxWidth(),
          )
        }

        is TdlibAuthStage.Ready -> {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(MoSuccess.copy(alpha = 0.10f))
              .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MoSuccess, modifier = Modifier.size(18.dp))
            Text(
              text = "Direct streaming active: ${tdlibStage.displayName} (${tdlibStage.username})",
              style = MaterialTheme.typography.bodySmall,
              color = MoTextPrimary,
            )
          }
          if (!isChannelConnected && onCreateChannelViaTdlib != null) {
            MovieOrbitPrimaryButton(
              text = "Create & connect personal channel",
              onClick = onCreateChannelViaTdlib,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("tdlib_autocreate_channel_button"),
            )
          }
        }
      }
    }
  }
}
