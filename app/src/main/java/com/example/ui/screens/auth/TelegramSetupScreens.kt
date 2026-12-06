package com.example.ui.screens.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BackendConnectionConfig
import com.example.telegram.TdlibAuthStage
import com.example.ui.components.TdlibDeviceSessionCard
import com.example.model.PersonalChannelInfo
import com.example.model.PersonalChannelState
import com.example.model.TelegramAuthUiState
import com.example.model.UserProfile
import com.example.ui.components.MovieOrbitPrimaryButton
import com.example.ui.components.MovieOrbitSecondaryButton
import com.example.ui.components.MovieOrbitWordmark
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

@Composable
fun TelegramSignInScreen(
  authState: TelegramAuthUiState,
  backendStatus: BackendConnectionConfig,
  waitingMessage: String,
  tdlibStage: TdlibAuthStage,
  isPhoneAuthInProgress: Boolean,
  onBackClick: () -> Unit,
  onStartTelegramSignIn: () -> Unit,
  onCheckTelegramLoginNow: () -> Unit,
  onReopenTelegramBot: () -> Unit,
  onCancelTelegramSignIn: () -> Unit,
  onStartPhoneCodeSignIn: () -> Unit,
  onSubmitPhone: (String) -> Unit,
  onSubmitCode: (String) -> Unit,
  onSubmitPassword: (String) -> Unit,
  onOpenPrivacy: () -> Unit,
  onOpenTerms: () -> Unit,
) {
  var showWhyTelegram by remember { mutableStateOf(false) }
  var showPhoneOption by remember { mutableStateOf(false) }
  var phoneDraft by remember { mutableStateOf("") }
  var codeDraft by remember { mutableStateOf("") }
  var passwordDraft by remember { mutableStateOf("") }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MoBackground)
      .statusBarsPadding()
      .navigationBarsPadding()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 22.dp, vertical = 14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      Surface(
        onClick = onBackClick,
        shape = CircleShape,
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
        modifier = Modifier
          .size(48.dp)
          .align(Alignment.CenterStart)
          .minimumInteractiveComponentSize(),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back",
            tint = MoTextPrimary,
          )
        }
      }
      MovieOrbitWordmark(modifier = Modifier.align(Alignment.Center))
    }

    Spacer(modifier = Modifier.height(22.dp))

    Surface(
      shape = RoundedCornerShape(24.dp),
      color = MoSurfaceRaised,
      border = BorderStroke(1.dp, MoBorderSubtle),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Text(
          text = "Sign in to MovieOrbit.",
          style = MaterialTheme.typography.headlineMedium,
          color = MoTextPrimary,
        )
        Text(
          text = "Sign in with your Telegram account to unlock your personal MovieOrbit library and channel.",
          style = MaterialTheme.typography.bodyLarge,
          color = MoTextSecondary,
        )

        when (authState) {
          TelegramAuthUiState.LOADING -> {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MoSurfaceSecondary)
                .border(1.dp, MoBorderSubtle, RoundedCornerShape(16.dp))
                .padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                CircularProgressIndicator(
                  color = MoOrangePrimary,
                  modifier = Modifier.size(22.dp),
                  strokeWidth = 2.5.dp,
                )
                Text(
                  text = waitingMessage,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MoTextPrimary,
                )
              }
              MovieOrbitPrimaryButton(
                text = "Check confirmation now",
                onClick = onCheckTelegramLoginNow,
                leadingIcon = {
                  Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    tint = MoBackground,
                    modifier = Modifier.size(18.dp),
                  )
                },
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("check_telegram_login_button"),
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                MovieOrbitSecondaryButton(
                  text = "Open Telegram",
                  onClick = onReopenTelegramBot,
                  modifier = Modifier
                    .weight(1f)
                    .testTag("reopen_telegram_bot_button"),
                )
                MovieOrbitSecondaryButton(
                  text = "Cancel",
                  onClick = onCancelTelegramSignIn,
                  contentColor = MoWarning,
                  modifier = Modifier
                    .weight(1f)
                    .testTag("cancel_telegram_login_button"),
                )
              }
            }
          }
          TelegramAuthUiState.CANCELLED -> {
            StatusNoticeBanner(
              color = MoWarning,
              text = "Telegram sign-in was cancelled. Choose an option below to sign in.",
            )
          }
          TelegramAuthUiState.FAILED -> {
            StatusNoticeBanner(
              color = MoError,
              text = if (!backendStatus.isBackendReachable) {
                "Unable to reach MovieOrbit services right now. Check your internet connection and tap Continue with Telegram."
              } else {
                "Could not verify Telegram sign-in yet. Tap Continue with Telegram or use your phone number below."
              },
            )
          }
          else -> Unit
        }

        if (authState != TelegramAuthUiState.LOADING) {
          MovieOrbitPrimaryButton(
            text = "Continue with Telegram Bot",
            enabled = true,
            onClick = onStartTelegramSignIn,
            leadingIcon = {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.Send,
                contentDescription = null,
                tint = MoBackground,
                modifier = Modifier.size(18.dp),
              )
            },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("sign_in_telegram_button"),
          )
        }

        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MoSurfaceSecondary,
          border = BorderStroke(1.dp, MoBorderSubtle),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Icon(
              imageVector = Icons.Filled.Lock,
              contentDescription = null,
              tint = MoSuccess,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "Use the official MovieOrbit Telegram bot for 1-tap approval, or sign in with your phone number & Telegram verification code. Your session stays encrypted on this device.",
              style = MaterialTheme.typography.bodySmall,
              color = MoTextSecondary,
            )
          }
        }

        Row(
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { showWhyTelegram = true }
            .minimumInteractiveComponentSize()
            .padding(vertical = 4.dp, horizontal = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
            contentDescription = null,
            tint = MoOrangePrimary,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "Why Telegram?",
            style = MaterialTheme.typography.labelLarge,
            color = MoOrangePrimary,
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(14.dp))

    Surface(
      shape = RoundedCornerShape(20.dp),
      color = MoSurfaceRaised,
      border = BorderStroke(1.dp, MoBorderSubtle),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable {
              showPhoneOption = !showPhoneOption
              if (showPhoneOption && !isPhoneAuthInProgress) {
                onStartPhoneCodeSignIn()
              }
            }
            .minimumInteractiveComponentSize()
            .padding(vertical = 4.dp)
            .testTag("toggle_phone_code_signin"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              imageVector = Icons.Filled.PhoneAndroid,
              contentDescription = null,
              tint = MoOrangePrimary,
              modifier = Modifier.size(20.dp),
            )
            Column {
              Text(
                text = "Sign in with Phone & Code",
                style = MaterialTheme.typography.titleMedium,
                color = MoTextPrimary,
              )
              Text(
                text = "Verify directly with your Telegram phone number",
                style = MaterialTheme.typography.bodySmall,
                color = MoTextSecondary,
              )
            }
          }
          Icon(
            imageVector = if (showPhoneOption) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            contentDescription = if (showPhoneOption) "Collapse phone sign-in" else "Expand phone sign-in",
            tint = MoTextSecondary,
          )
        }

        AnimatedVisibility(visible = showPhoneOption) {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val fieldColors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = MoOrangePrimary,
              unfocusedBorderColor = MoBorderSubtle,
              focusedTextColor = MoTextPrimary,
              unfocusedTextColor = MoTextPrimary,
            )

            when (tdlibStage) {
              is TdlibAuthStage.Uninitialized, is TdlibAuthStage.Error -> {
                if (tdlibStage is TdlibAuthStage.Error) {
                  StatusNoticeBanner(color = MoError, text = tdlibStage.message)
                }
                MovieOrbitPrimaryButton(
                  text = if (isPhoneAuthInProgress) "Preparing Telegram session..." else "Start Phone & Code Sign-In",
                  enabled = !isPhoneAuthInProgress,
                  onClick = onStartPhoneCodeSignIn,
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("start_phone_signin_button"),
                )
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
                  Text("Connecting to Telegram...", style = MaterialTheme.typography.bodySmall, color = MoTextPrimary)
                }
              }
              is TdlibAuthStage.WaitPhoneNumber, is TdlibAuthStage.WaitQrConfirmation -> {
                OutlinedTextField(
                  value = phoneDraft,
                  onValueChange = { phoneDraft = it },
                  label = { Text("Phone number (e.g. +15551234567)") },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                  colors = fieldColors,
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("phone_signin_input"),
                )
                MovieOrbitPrimaryButton(
                  text = "Send Telegram code",
                  enabled = phoneDraft.trim().length >= 6,
                  onClick = { onSubmitPhone(phoneDraft) },
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("send_phone_code_button"),
                )
              }
              is TdlibAuthStage.WaitCode -> {
                Text(
                  text = "Enter the verification code sent to your Telegram app or SMS.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MoTextSecondary,
                )
                OutlinedTextField(
                  value = codeDraft,
                  onValueChange = { codeDraft = it },
                  label = { Text("Telegram login code") },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  colors = fieldColors,
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("code_signin_input"),
                )
                MovieOrbitPrimaryButton(
                  text = "Verify code & sign in",
                  enabled = codeDraft.trim().length >= 4,
                  onClick = { onSubmitCode(codeDraft) },
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("verify_phone_code_button"),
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
                  colors = fieldColors,
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("password_signin_input"),
                )
                MovieOrbitPrimaryButton(
                  text = "Verify password & sign in",
                  enabled = passwordDraft.isNotEmpty(),
                  onClick = { onSubmitPassword(passwordDraft) },
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("verify_phone_password_button"),
                )
              }
              is TdlibAuthStage.Ready -> {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MoSuccess.copy(alpha = 0.12f))
                    .padding(12.dp),
                ) {
                  CircularProgressIndicator(color = MoSuccess, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                  Text(
                    text = "Verified ${tdlibStage.displayName}. Finishing MovieOrbit sign-in...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MoTextPrimary,
                  )
                }
              }
            }
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(22.dp))

    Row(
      horizontalArrangement = Arrangement.spacedBy(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Privacy",
        style = MaterialTheme.typography.bodySmall,
        color = MoTextSecondary,
        modifier = Modifier
          .clickable(onClick = onOpenPrivacy)
          .minimumInteractiveComponentSize()
          .padding(horizontal = 8.dp, vertical = 10.dp),
      )
      Text("·", color = MoTextMuted)
      Text(
        text = "Terms",
        style = MaterialTheme.typography.bodySmall,
        color = MoTextSecondary,
        modifier = Modifier
          .clickable(onClick = onOpenTerms)
          .minimumInteractiveComponentSize()
          .padding(horizontal = 8.dp, vertical = 10.dp),
      )
    }
  }

  if (showWhyTelegram) {
    WhyTelegramBottomSheet(onDismiss = { showWhyTelegram = false })
  }
}

@Composable
fun TelegramConnectedScreen(
  profile: UserProfile,
  onContinue: () -> Unit,
  onSignOut: () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MoBackground)
      .statusBarsPadding()
      .navigationBarsPadding()
      .padding(horizontal = 22.dp, vertical = 18.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    MovieOrbitWordmark()
    Spacer(modifier = Modifier.weight(1f))

    Surface(
      shape = RoundedCornerShape(24.dp),
      color = MoSurfaceRaised,
      border = BorderStroke(1.dp, MoBorderSubtle),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Box(modifier = Modifier.size(72.dp)) {
          Box(
            modifier = Modifier
              .size(64.dp)
              .align(Alignment.Center)
              .clip(CircleShape)
              .background(MoSuccess.copy(alpha = 0.16f))
              .border(1.dp, MoSuccess.copy(alpha = 0.4f), CircleShape),
            contentAlignment = Alignment.Center,
          ) {
            Box(
              modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MoSuccess),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = MoBackground,
                modifier = Modifier.size(20.dp),
              )
            }
          }
          Box(
            modifier = Modifier
              .size(24.dp)
              .align(Alignment.BottomEnd)
              .clip(CircleShape)
              .background(MoOrangePrimary),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Send,
              contentDescription = null,
              tint = MoBackground,
              modifier = Modifier.size(12.dp),
            )
          }
        }

        Spacer(modifier = Modifier.height(18.dp))
        Text(
          text = "Telegram connected.",
          style = MaterialTheme.typography.headlineMedium,
          color = MoTextPrimary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = "Your MovieOrbit account is ready. One last step: connect your personal MovieOrbit channel.",
          style = MaterialTheme.typography.bodyLarge,
          color = MoTextSecondary,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))

        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MoSurfaceSecondary,
          border = BorderStroke(1.dp, MoBorderSubtle),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = profile.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = MoTextPrimary,
              )
              Text(
                text = profile.username,
                style = MaterialTheme.typography.bodySmall,
                color = MoTextSecondary,
              )
            }
            Box(
              modifier = Modifier
                .clip(CircleShape)
                .background(MoSuccess.copy(alpha = 0.16f))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
              Text("Connected", style = MaterialTheme.typography.labelSmall, color = MoSuccess)
            }
          }
        }

        Spacer(modifier = Modifier.height(22.dp))
        MovieOrbitPrimaryButton(
          text = "Continue",
          onClick = onContinue,
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
          text = "Not you? Sign out.",
          style = MaterialTheme.typography.bodyMedium,
          color = MoTextSecondary,
          modifier = Modifier
            .clickable(onClick = onSignOut)
            .padding(6.dp),
        )
      }
    }

    Spacer(modifier = Modifier.weight(1f))
  }
}

/**
 * Screen 07 — Personal Telegram Channel Consent & Setup (adapted from Stitch 07 per user decision).
 */
@Composable
fun PersonalChannelSetupScreen(
  channelInfo: PersonalChannelInfo,
  backendStatus: BackendConnectionConfig,
  pairingNonce: String?,
  tdlibStage: TdlibAuthStage = TdlibAuthStage.Uninitialized,
  onBackClick: () -> Unit,
  onCreatePersonalChannel: (consentAccepted: Boolean) -> Unit,
  onOpenTelegramLink: (String) -> Unit,
  onVerifyPairing: (channelId: String) -> Unit,
  onCheckChannelStatus: () -> Unit = {},
  onChannelConnected: () -> Unit = {},
  onInitializeTdlib: (apiId: String?, apiHash: String?) -> Unit = { _, _ -> },
  onRequestTdlibQr: () -> Unit = {},
  onSubmitTdlibPhone: (String) -> Unit = {},
  onSubmitTdlibCode: (String) -> Unit = {},
  onSubmitTdlibPassword: (String) -> Unit = {},
  onAutoCreateChannelViaTdlib: () -> Unit = {},
) {
  // Never pre-select consent!
  var consentChecked by remember { mutableStateOf(false) }
  var channelIdInput by remember { mutableStateOf("") }

  LaunchedEffect(channelInfo.state) {
    if (channelInfo.state == PersonalChannelState.CONNECTED) {
      onChannelConnected()
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MoBackground)
      .statusBarsPadding()
      .navigationBarsPadding()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 22.dp, vertical = 14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      Surface(
        onClick = onBackClick,
        shape = CircleShape,
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
        modifier = Modifier
          .size(48.dp)
          .align(Alignment.CenterStart)
          .minimumInteractiveComponentSize(),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back",
            tint = MoTextPrimary,
          )
        }
      }
      MovieOrbitWordmark(modifier = Modifier.align(Alignment.Center))
    }

    Spacer(modifier = Modifier.height(22.dp))

    Surface(
      shape = RoundedCornerShape(24.dp),
      color = MoSurfaceRaised,
      border = BorderStroke(1.dp, MoBorderSubtle),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Text(
          text = "Create your personal MovieOrbit channel.",
          style = MaterialTheme.typography.headlineMedium,
          color = MoTextPrimary,
        )
        Text(
          text = "MovieOrbit requires a private Telegram channel belonging to you so authorized films can be delivered before you browse and watch.",
          style = MaterialTheme.typography.bodyLarge,
          color = MoTextSecondary,
        )

        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MoSurfaceSecondary,
          border = BorderStroke(1.dp, MoBorderSubtle),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(imageVector = Icons.Filled.Shield, contentDescription = null, tint = MoSuccess, modifier = Modifier.size(18.dp))
              Text("What happens with your approval", style = MaterialTheme.typography.titleMedium)
            }
            Text(
              text = "• Approve securely inside your official Telegram app.\n" +
                "• One private channel (\"MovieOrbit — My Movies\") is created for you.\n" +
                "• MovieOrbit only receives permission to post your chosen movies.\n" +
                "• Your private chats stay private, and your session stays encrypted on this device.",
              style = MaterialTheme.typography.bodySmall,
              color = MoTextSecondary,
            )
          }
        }

        if (channelInfo.state == PersonalChannelState.AWAITING_QR_APPROVAL ||
          channelInfo.state == PersonalChannelState.CREATING_CHANNEL ||
          channelInfo.state == PersonalChannelState.VERIFYING_NONCE
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(14.dp))
              .background(MoSurfaceSecondary)
              .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              CircularProgressIndicator(color = MoOrangePrimary, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
              Text(
                text = when (channelInfo.state) {
                  PersonalChannelState.AWAITING_QR_APPROVAL -> "Waiting for approval in Telegram..."
                  PersonalChannelState.CREATING_CHANNEL -> "Creating private channel..."
                  PersonalChannelState.VERIFYING_NONCE -> "Approval received! Enter your new channel ID below or use Instant Full-Movie Streaming."
                  else -> "Setting up..."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MoTextPrimary,
              )
            }
            if (!channelInfo.qrDeepLinkUrl.isNullOrBlank()) {
              MovieOrbitSecondaryButton(
                text = "Open Telegram approval link",
                onClick = { onOpenTelegramLink(channelInfo.qrDeepLinkUrl) },
                modifier = Modifier.fillMaxWidth(),
              )
            }
            MovieOrbitSecondaryButton(
              text = "Check approval status",
              onClick = onCheckChannelStatus,
              modifier = Modifier.fillMaxWidth(),
            )
            if (!pairingNonce.isNullOrBlank()) {
              OutlinedTextField(
                value = channelIdInput,
                onValueChange = { channelIdInput = it },
                label = { Text("Personal Telegram Channel ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
              MovieOrbitPrimaryButton(
                text = "Confirm channel pairing",
                enabled = channelIdInput.trim().isNotEmpty(),
                onClick = { onVerifyPairing(channelIdInput.trim()) },
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }

        if (channelInfo.state == PersonalChannelState.FAILED && !channelInfo.errorMessage.isNullOrBlank()) {
          StatusNoticeBanner(color = MoError, text = channelInfo.errorMessage)
        } else if (!backendStatus.isBackendReachable || !backendStatus.isTelegramConfigured) {
          StatusNoticeBanner(
            color = MoWarning,
            text = "Channel setup isn't available right now. Check your connection and try again.",
          )
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { consentChecked = !consentChecked }
            .padding(vertical = 4.dp)
            .testTag("personal_channel_consent_row"),
          verticalAlignment = Alignment.Top,
        ) {
          Checkbox(
            checked = consentChecked,
            onCheckedChange = { consentChecked = it },
            colors = CheckboxDefaults.colors(
              checkedColor = MoOrangePrimary,
              uncheckedColor = MoTextSecondary,
              checkmarkColor = MoBackground,
            ),
            modifier = Modifier.testTag("personal_channel_consent_checkbox"),
          )
          Text(
            text = "I understand and consent to creating one private MovieOrbit channel in my Telegram account and adding the MovieOrbit bot with posting rights. I can disconnect anytime.",
            style = MaterialTheme.typography.bodySmall,
            color = MoTextPrimary,
            modifier = Modifier.padding(top = 10.dp),
          )
        }

        MovieOrbitPrimaryButton(
          text = "Approve & create personal channel",
          enabled = consentChecked,
          onClick = { onCreatePersonalChannel(consentChecked) },
          leadingIcon = {
            Icon(
              imageVector = Icons.Filled.QrCode2,
              contentDescription = null,
              tint = if (consentChecked) MoBackground else MoTextMuted,
              modifier = Modifier.size(18.dp),
            )
          },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("create_personal_channel_button"),
        )
      }
    }

    Spacer(modifier = Modifier.height(14.dp))

    TdlibDeviceSessionCard(
      tdlibStage = tdlibStage,
      isChannelConnected = channelInfo.state == PersonalChannelState.CONNECTED,
      onInitializeTdlib = onInitializeTdlib,
      onRequestQrAuth = onRequestTdlibQr,
      onOpenTelegramLink = onOpenTelegramLink,
      onSubmitPhone = onSubmitTdlibPhone,
      onSubmitCode = onSubmitTdlibCode,
      onSubmitPassword = onSubmitTdlibPassword,
      onCreateChannelViaTdlib = if (consentChecked) onAutoCreateChannelViaTdlib else null,
    )
  }
}

@Composable
fun SetupCompleteScreen(onExploreMovies: () -> Unit) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MoBackground)
      .statusBarsPadding()
      .navigationBarsPadding()
      .padding(horizontal = 24.dp, vertical = 20.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    MovieOrbitWordmark()
    Spacer(modifier = Modifier.weight(1f))

    Box(modifier = Modifier.size(188.dp), contentAlignment = Alignment.Center) {
      Box(
        modifier = Modifier
          .size(140.dp)
          .clip(CircleShape)
          .background(
            androidx.compose.ui.graphics.Brush.radialGradient(
              colors = listOf(
                MoOrangePrimary.copy(alpha = 0.30f),
                MoSurfaceSecondary,
                MoSurfaceRaised,
              )
            )
          )
          .border(1.5.dp, MoOrangePrimary.copy(alpha = 0.48f), CircleShape),
      )
      Canvas(modifier = Modifier.fillMaxSize()) {
        drawCircle(
          color = MoOrangePrimary.copy(alpha = 0.62f),
          radius = size.minDimension / 2f - 8f,
          style = Stroke(
            width = 3f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f), 0f),
          ),
        )
        drawCircle(
          color = MoOrangePrimary.copy(alpha = 0.32f),
          radius = size.minDimension / 2f - 28f,
          style = Stroke(width = 2f),
        )
      }
      Icon(
        painter = painterResource(id = R.drawable.ic_movieorbit_emblem),
        contentDescription = "MovieOrbit Emblem",
        tint = Color.Unspecified,
        modifier = Modifier.size(78.dp),
      )
    }

    Spacer(modifier = Modifier.height(22.dp))

    Row(
      modifier = Modifier
        .clip(CircleShape)
        .background(MoSuccess.copy(alpha = 0.16f))
        .padding(horizontal = 14.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.Check,
        contentDescription = null,
        tint = MoSuccess,
        modifier = Modifier.size(15.dp),
      )
      Text(text = "Access ready", style = MaterialTheme.typography.labelMedium, color = MoSuccess)
    }

    Spacer(modifier = Modifier.height(16.dp))
    Text(
      text = "You're all set.",
      style = MaterialTheme.typography.displaySmall,
      color = MoTextPrimary,
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text = "Your MovieOrbit space is ready. Find something great to watch.",
      style = MaterialTheme.typography.bodyLarge,
      color = MoTextSecondary,
      textAlign = TextAlign.Center,
    )

    Spacer(modifier = Modifier.weight(1f))

    MovieOrbitPrimaryButton(
      text = "Explore movies",
      onClick = onExploreMovies,
      leadingIcon = null,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("setup_complete_explore_button"),
    )
    Spacer(modifier = Modifier.height(8.dp))
  }
}

@Composable
private fun StatusNoticeBanner(color: Color, text: String) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(color.copy(alpha = 0.12f))
      .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
      .padding(12.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Icon(
      imageVector = Icons.Filled.ErrorOutline,
      contentDescription = null,
      tint = color,
      modifier = Modifier.size(18.dp),
    )
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = MoTextPrimary)
  }
}
