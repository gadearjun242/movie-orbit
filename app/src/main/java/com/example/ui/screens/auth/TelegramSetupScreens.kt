package com.example.ui.screens.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.BackendConnectionConfig
import com.example.model.PersonalChannelInfo
import com.example.model.PersonalChannelState
import com.example.model.TelegramAuthUiState
import com.example.model.UserProfile
import com.example.telegram.TdlibAuthStage
import com.example.ui.components.MovieOrbitPrimaryButton
import com.example.ui.components.MovieOrbitSecondaryButton
import com.example.ui.components.MovieOrbitWordmark
import com.example.ui.components.WhyTelegramBottomSheet
import com.example.ui.theme.MoBackground
import com.example.ui.theme.MoBorderSubtle
import com.example.ui.theme.MoError
import com.example.ui.theme.MoOrangePrimary
import com.example.ui.theme.MoOrangeSecondary
import com.example.ui.theme.MoSuccess
import com.example.ui.theme.MoSurfaceRaised
import com.example.ui.theme.MoSurfaceSecondary
import com.example.ui.theme.MoTextMuted
import com.example.ui.theme.MoTextPrimary
import com.example.ui.theme.MoTextSecondary
import com.example.ui.theme.MoWarning
import kotlinx.coroutines.delay

@Composable
private fun AuthCinemaBackdrop(
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val isInspection = LocalInspectionMode.current
  val backdropRes = R.drawable.img_onboarding_watch_1798268907851
  val previewPainter = if (isInspection) painterResource(backdropRes) else null

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(MoBackground),
  ) {
    AsyncImage(
      model = backdropRes,
      contentDescription = null,
      placeholder = previewPainter,
      error = previewPainter,
      contentScale = ContentScale.Crop,
      modifier = Modifier
        .fillMaxSize()
        .graphicsLayer { alpha = 0.36f },
    )
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colorStops = arrayOf(
              0.0f to MoBackground.copy(alpha = 0.68f),
              0.30f to MoBackground.copy(alpha = 0.42f),
              0.72f to MoBackground.copy(alpha = 0.88f),
              1.0f to MoBackground,
            ),
          ),
        ),
    )
    content()
  }
}

@Composable
private fun EyebrowBadge(text: String, color: Color = MoOrangeSecondary) {
  Surface(
    shape = CircleShape,
    color = color.copy(alpha = 0.14f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.34f)),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall.copy(
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.1.sp,
      ),
      color = color,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
    )
  }
}

@Composable
private fun GlassAuthCard(
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(28.dp),
    color = MoSurfaceRaised.copy(alpha = 0.88f),
    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
    shadowElevation = 18.dp,
    modifier = modifier
      .fillMaxWidth()
      .widthIn(max = 500.dp),
  ) {
    Column(
      modifier = Modifier.padding(22.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
      content = content,
    )
  }
}

@Composable
private fun AuthTopHeader(
  onBackClick: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      .widthIn(max = 560.dp),
  ) {
    if (onBackClick != null) {
      Surface(
        onClick = onBackClick,
        shape = CircleShape,
        color = MoSurfaceRaised.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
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
    }
    MovieOrbitWordmark(modifier = Modifier.align(Alignment.Center))
  }
}

@Composable
private fun PhoneInputWithCountryCode(
  countryCode: String,
  onCountryCodeChange: (String) -> Unit,
  localNumber: String,
  onLocalNumberChange: (String) -> Unit,
  onOpenPicker: () -> Unit,
) {
  val matchedCountry = remember(countryCode) { findCountryByDialCode(countryCode) }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .background(MoSurfaceSecondary.copy(alpha = 0.90f))
      .border(1.5.dp, MoOrangePrimary.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
      .padding(horizontal = 10.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // Flag + picker button
    Row(
      modifier = Modifier
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onOpenPicker)
        .padding(horizontal = 6.dp, vertical = 8.dp)
        .testTag("country_code_picker_button"),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(text = matchedCountry?.flag ?: "🌐", fontSize = 20.sp)
      Icon(
        imageVector = Icons.Filled.KeyboardArrowDown,
        contentDescription = "Choose country code",
        tint = MoTextSecondary,
        modifier = Modifier.size(16.dp),
      )
    }

    // Editable country dial code
    BasicTextField(
      value = countryCode,
      onValueChange = { raw ->
        val digits = raw.filter { it.isDigit() }.take(4)
        onCountryCodeChange(if (digits.isEmpty()) "+" else "+$digits")
      },
      singleLine = true,
      textStyle = MaterialTheme.typography.titleMedium.copy(
        color = MoTextPrimary,
        fontWeight = FontWeight.SemiBold,
      ),
      cursorBrush = SolidColor(MoOrangePrimary),
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
      modifier = Modifier
        .width(54.dp)
        .testTag("country_code_input"),
    )

    // Divider
    Box(
      modifier = Modifier
        .width(1.dp)
        .height(26.dp)
        .background(MoBorderSubtle),
    )

    // Phone number input
    Box(
      modifier = Modifier
        .weight(1f)
        .padding(horizontal = 6.dp, vertical = 10.dp),
      contentAlignment = Alignment.CenterStart,
    ) {
      if (localNumber.isEmpty()) {
        Text(
          text = "Phone number",
          style = MaterialTheme.typography.titleMedium,
          color = MoTextMuted,
        )
      }
      BasicTextField(
        value = localNumber,
        onValueChange = { raw ->
          onLocalNumberChange(raw.filter { it.isDigit() || it == ' ' || it == '-' }.take(16))
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.titleMedium.copy(
          color = MoTextPrimary,
          letterSpacing = 0.5.sp,
        ),
        cursorBrush = SolidColor(MoOrangePrimary),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("phone_signin_input"),
      )
    }
  }
}

@Composable
fun TelegramSignInScreen(
  authState: TelegramAuthUiState,
  backendStatus: BackendConnectionConfig,
  waitingMessage: String,
  tdlibStage: TdlibAuthStage,
  isPhoneAuthInProgress: Boolean,
  onBackClick: () -> Unit,
  onCheckTelegramLoginNow: () -> Unit,
  onCancelTelegramSignIn: () -> Unit,
  onStartPhoneCodeSignIn: () -> Unit,
  onRequestQrAuth: () -> Unit,
  onOpenTelegramLink: (String) -> Unit,
  onSubmitPhone: (String) -> Unit,
  onSubmitCode: (String) -> Unit,
  onSubmitPassword: (String) -> Unit,
  onContinueWhenReady: () -> Unit = onStartPhoneCodeSignIn,
  onOpenPrivacy: () -> Unit,
  onOpenTerms: () -> Unit,
) {
  val context = LocalContext.current
  val defaultCountry = remember(context) { detectDefaultCountryDialCode(context) }

  var showWhyTelegram by remember { mutableStateOf(false) }
  var showCountryPicker by remember { mutableStateOf(false) }
  var countryCodeDraft by remember(defaultCountry) { mutableStateOf(defaultCountry.dialCode) }
  var phoneDraft by remember { mutableStateOf("") }
  var codeDraft by remember { mutableStateOf("") }
  var passwordDraft by remember { mutableStateOf("") }

  LaunchedEffect(Unit) {
    if (tdlibStage is TdlibAuthStage.Uninitialized && !isPhoneAuthInProgress) {
      onStartPhoneCodeSignIn()
    }
  }

  val fullPhone = buildFullPhoneNumber(countryCodeDraft, phoneDraft)
  val canSendPhone = phoneDraft.filter { it.isDigit() }.length >= 6

  AuthCinemaBackdrop {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 22.dp, vertical = 14.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      AuthTopHeader(onBackClick = onBackClick)
      Spacer(modifier = Modifier.weight(0.5f))
      Spacer(modifier = Modifier.height(16.dp))

      GlassAuthCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          EyebrowBadge(text = "SIGN IN")
          Text(
            text = "Connect your Telegram.",
            style = MaterialTheme.typography.headlineMedium.copy(
              fontWeight = FontWeight.Bold,
              fontSize = 26.sp,
            ),
            color = MoTextPrimary,
          )
          Text(
            text = "Sign in once to start watching movies straight on your phone.",
            style = MaterialTheme.typography.bodyLarge,
            color = MoTextSecondary,
          )
        }

        val fieldColors = OutlinedTextFieldDefaults.colors(
          focusedBorderColor = MoOrangePrimary,
          unfocusedBorderColor = MoBorderSubtle,
          focusedContainerColor = MoSurfaceSecondary.copy(alpha = 0.90f),
          unfocusedContainerColor = MoSurfaceSecondary.copy(alpha = 0.72f),
          focusedTextColor = MoTextPrimary,
          unfocusedTextColor = MoTextPrimary,
        )

        if (authState == TelegramAuthUiState.LOADING) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(18.dp))
              .background(MoSurfaceSecondary.copy(alpha = 0.90f))
              .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
              .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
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
                text = waitingMessage.ifBlank { "Setting up your movie space..." },
                style = MaterialTheme.typography.bodyMedium,
                color = MoTextPrimary,
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              MovieOrbitPrimaryButton(
                text = "Check now",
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
                  .weight(1f)
                  .testTag("check_telegram_login_button"),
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
        } else {
          if (authState == TelegramAuthUiState.CANCELLED) {
            StatusNoticeBanner(
              color = MoWarning,
              text = "Sign-in paused. Enter your number below whenever you're ready.",
            )
          } else if (authState == TelegramAuthUiState.FAILED) {
            StatusNoticeBanner(
              color = MoError,
              text = if (!backendStatus.isBackendReachable) {
                "No internet connection right now. Check your network and try again."
              } else {
                "Couldn't finish signing in just yet. Please try again."
              },
            )
          }

          AnimatedContent(
            targetState = tdlibStage,
            transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
            label = "signin_stage",
          ) { stage ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
              when (stage) {
                is TdlibAuthStage.Uninitialized, is TdlibAuthStage.Error -> {
                  val showLoading = stage is TdlibAuthStage.Uninitialized && isPhoneAuthInProgress
                  if (showLoading) {
                    var showSlowRetry by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) {
                      delay(8_000L)
                      showSlowRetry = true
                    }
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(12.dp),
                      modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MoSurfaceSecondary.copy(alpha = 0.85f))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    ) {
                      CircularProgressIndicator(
                        color = MoOrangePrimary,
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                      )
                      Text(
                        text = if (showSlowRetry) "Taking a moment longer than usual..." else "Getting things ready...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MoTextPrimary,
                      )
                    }
                    if (showSlowRetry) {
                      MovieOrbitSecondaryButton(
                        text = "Try again",
                        onClick = onStartPhoneCodeSignIn,
                        modifier = Modifier
                          .fillMaxWidth()
                          .testTag("start_phone_signin_button"),
                      )
                    }
                  } else {
                    if (stage is TdlibAuthStage.Error) {
                      StatusNoticeBanner(color = MoError, text = "Couldn't start sign-in. Please tap try again.")
                    }
                    MovieOrbitPrimaryButton(
                      text = "Try again",
                      onClick = onStartPhoneCodeSignIn,
                      modifier = Modifier
                        .fillMaxWidth()
                        .testTag("start_phone_signin_button"),
                    )
                  }
                }

                is TdlibAuthStage.Initializing -> {
                  var showSlowInitRetry by remember { mutableStateOf(false) }
                  LaunchedEffect(Unit) {
                    delay(8_000L)
                    showSlowInitRetry = true
                  }
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(16.dp))
                      .background(MoSurfaceSecondary.copy(alpha = 0.85f))
                      .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                      .padding(16.dp),
                  ) {
                    CircularProgressIndicator(
                      color = MoOrangePrimary,
                      modifier = Modifier.size(20.dp),
                      strokeWidth = 2.dp,
                    )
                    Text(
                      text = "Getting things ready...",
                      style = MaterialTheme.typography.bodyMedium,
                      color = MoTextPrimary,
                    )
                  }
                  if (showSlowInitRetry) {
                    MovieOrbitSecondaryButton(
                      text = "Try again",
                      onClick = onStartPhoneCodeSignIn,
                      modifier = Modifier
                        .fillMaxWidth()
                        .testTag("retry_init_signin_button"),
                    )
                  }
                }

                is TdlibAuthStage.WaitPhoneNumber -> {
                  PhoneInputWithCountryCode(
                    countryCode = countryCodeDraft,
                    onCountryCodeChange = { countryCodeDraft = it },
                    localNumber = phoneDraft,
                    onLocalNumberChange = { phoneDraft = it },
                    onOpenPicker = { showCountryPicker = true },
                  )
                  MovieOrbitPrimaryButton(
                    text = "Send Code",
                    enabled = canSendPhone,
                    onClick = { onSubmitPhone(fullPhone) },
                    leadingIcon = {
                      Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = null,
                        tint = if (canSendPhone) MoBackground else MoTextMuted,
                        modifier = Modifier.size(18.dp),
                      )
                    },
                    modifier = Modifier
                      .fillMaxWidth()
                      .testTag("send_phone_code_button"),
                  )
                  MovieOrbitSecondaryButton(
                    text = "Or approve in Telegram app",
                    onClick = onRequestQrAuth,
                    leadingIcon = {
                      Icon(
                        imageVector = Icons.Filled.QrCode2,
                        contentDescription = null,
                        tint = MoTextPrimary,
                        modifier = Modifier.size(18.dp),
                      )
                    },
                    modifier = Modifier
                      .fillMaxWidth()
                      .testTag("request_qr_signin_button"),
                  )
                }

                is TdlibAuthStage.WaitQrConfirmation -> {
                  Text(
                    text = "Tap below to confirm inside your Telegram app, or use your phone number.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MoTextSecondary,
                  )
                  MovieOrbitPrimaryButton(
                    text = "Open Telegram",
                    onClick = { onOpenTelegramLink(stage.qrLink) },
                    leadingIcon = {
                      Icon(
                        imageVector = Icons.Filled.QrCode2,
                        contentDescription = null,
                        tint = MoBackground,
                        modifier = Modifier.size(18.dp),
                      )
                    },
                    modifier = Modifier
                      .fillMaxWidth()
                      .testTag("open_qr_approval_button"),
                  )
                  PhoneInputWithCountryCode(
                    countryCode = countryCodeDraft,
                    onCountryCodeChange = { countryCodeDraft = it },
                    localNumber = phoneDraft,
                    onLocalNumberChange = { phoneDraft = it },
                    onOpenPicker = { showCountryPicker = true },
                  )
                  MovieOrbitSecondaryButton(
                    text = "Send Code",
                    enabled = canSendPhone,
                    onClick = { onSubmitPhone(fullPhone) },
                    modifier = Modifier
                      .fillMaxWidth()
                      .testTag("send_phone_code_button"),
                  )
                }

                is TdlibAuthStage.WaitCode -> {
                  Text(
                    text = "Enter the code we sent to your Telegram app or SMS.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MoTextSecondary,
                  )
                  OutlinedTextField(
                    value = codeDraft,
                    onValueChange = { codeDraft = it.filter { ch -> ch.isDigit() }.take(8) },
                    label = { Text("Login code") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = fieldColors,
                    modifier = Modifier
                      .fillMaxWidth()
                      .testTag("code_signin_input"),
                  )
                  MovieOrbitPrimaryButton(
                    text = "Verify & Continue",
                    enabled = codeDraft.trim().length >= 4,
                    onClick = { onSubmitCode(codeDraft) },
                    modifier = Modifier
                      .fillMaxWidth()
                      .testTag("verify_phone_code_button"),
                  )
                }

                is TdlibAuthStage.WaitPassword -> {
                  if (stage.passwordHint.isNotBlank()) {
                    Text(
                      text = "Hint: ${stage.passwordHint}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MoTextSecondary,
                    )
                  }
                  OutlinedTextField(
                    value = passwordDraft,
                    onValueChange = { passwordDraft = it },
                    label = { Text("Your Telegram password") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    visualTransformation = PasswordVisualTransformation(),
                    colors = fieldColors,
                    modifier = Modifier
                      .fillMaxWidth()
                      .testTag("password_signin_input"),
                  )
                  MovieOrbitPrimaryButton(
                    text = "Continue",
                    enabled = passwordDraft.isNotEmpty(),
                    onClick = { onSubmitPassword(passwordDraft) },
                    modifier = Modifier
                      .fillMaxWidth()
                      .testTag("verify_phone_password_button"),
                  )
                }

                is TdlibAuthStage.Ready -> {
                  var showReadyAction by remember { mutableStateOf(false) }
                  LaunchedEffect(authState) {
                    if (authState == TelegramAuthUiState.CONNECTED) {
                      onContinueWhenReady()
                    } else {
                      delay(4_000L)
                      showReadyAction = true
                    }
                  }
                  val firstName = stage.displayName.trim().substringBefore(" ")
                    .lowercase()
                    .replaceFirstChar { it.uppercase() }
                    .ifBlank { "friend" }
                  Column(
                    modifier = Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(18.dp))
                      .background(MoSuccess.copy(alpha = 0.12f))
                      .border(1.dp, MoSuccess.copy(alpha = 0.30f), RoundedCornerShape(18.dp))
                      .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Box(
                      modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MoSuccess.copy(alpha = 0.18f)),
                      contentAlignment = Alignment.Center,
                    ) {
                      CircularProgressIndicator(
                        color = MoSuccess,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(34.dp),
                      )
                      Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = MoSuccess,
                        modifier = Modifier.size(18.dp),
                      )
                    }
                    Text(
                      text = "Welcome, $firstName!",
                      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                      color = MoTextPrimary,
                    )
                    Text(
                      text = "Setting up your movie space...",
                      style = MaterialTheme.typography.bodySmall,
                      color = MoTextSecondary,
                    )
                    if (authState == TelegramAuthUiState.FAILED || showReadyAction) {
                      MovieOrbitPrimaryButton(
                        text = if (authState == TelegramAuthUiState.FAILED) "Try again" else "Continue",
                        onClick = onContinueWhenReady,
                        modifier = Modifier
                          .fillMaxWidth()
                          .testTag("ready_continue_signin_button"),
                      )
                    }
                  }
                }
              }
            }
          }
        }

        // Compact reassuring footer
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Filled.Lock,
            contentDescription = null,
            tint = MoSuccess,
            modifier = Modifier.size(15.dp),
          )
          Text(
            text = "Your chats stay private. Movies play only on your phone.",
            style = MaterialTheme.typography.bodySmall,
            color = MoTextSecondary,
          )
        }

        Row(
          modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable { showWhyTelegram = true }
            .minimumInteractiveComponentSize()
            .padding(vertical = 4.dp, horizontal = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
            contentDescription = null,
            tint = MoOrangeSecondary,
            modifier = Modifier.size(17.dp),
          )
          Text(
            text = "Why connect Telegram?",
            style = MaterialTheme.typography.labelLarge,
            color = MoOrangeSecondary,
          )
        }
      }

      Spacer(modifier = Modifier.weight(0.6f))
      Spacer(modifier = Modifier.height(14.dp))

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
  }

  if (showCountryPicker) {
    CountryCodePickerSheet(
      selectedDialCode = countryCodeDraft,
      onSelect = { countryCodeDraft = it.dialCode },
      onDismiss = { showCountryPicker = false },
    )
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
  // Smooth automatic handoff so the user doesn't have to tap an extra Continue button.
  LaunchedEffect(Unit) {
    delay(1_200L)
    onContinue()
  }

  val firstName = profile.displayName.trim().substringBefore(" ")
    .lowercase()
    .replaceFirstChar { it.uppercase() }
    .ifBlank { "there" }

  AuthCinemaBackdrop {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(horizontal = 22.dp, vertical = 18.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      AuthTopHeader(onBackClick = null)
      Spacer(modifier = Modifier.weight(1f))

      GlassAuthCard {
        Column(
          modifier = Modifier.fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Box(modifier = Modifier.size(76.dp)) {
            Box(
              modifier = Modifier
                .size(68.dp)
                .align(Alignment.Center)
                .clip(CircleShape)
                .background(MoSuccess.copy(alpha = 0.16f))
                .border(1.5.dp, MoSuccess.copy(alpha = 0.45f), CircleShape),
              contentAlignment = Alignment.Center,
            ) {
              Box(
                modifier = Modifier
                  .size(38.dp)
                  .clip(CircleShape)
                  .background(MoSuccess),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Filled.Check,
                  contentDescription = null,
                  tint = MoBackground,
                  modifier = Modifier.size(22.dp),
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(18.dp))
          Text(
            text = "You're connected, $firstName!",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MoTextPrimary,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = "Just one quick step left to finish your private movie space.",
            style = MaterialTheme.typography.bodyLarge,
            color = MoTextSecondary,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(20.dp))

          Surface(
            shape = RoundedCornerShape(16.dp),
            color = MoSurfaceSecondary.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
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
                Text("Ready", style = MaterialTheme.typography.labelSmall, color = MoSuccess)
              }
            }
          }

          Spacer(modifier = Modifier.height(22.dp))
          MovieOrbitPrimaryButton(
            text = "Continue",
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = "Not you? Sign out",
            style = MaterialTheme.typography.bodyMedium,
            color = MoTextSecondary,
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .clickable(onClick = onSignOut)
              .minimumInteractiveComponentSize()
              .padding(horizontal = 12.dp, vertical = 10.dp),
          )
        }
      }

      Spacer(modifier = Modifier.weight(1f))
    }
  }
}

/**
 * Screen 07 — Clean, simple, automated Private Movie Space setup.
 * No technical jargon, no walls of text, no manual channel IDs required.
 */
@Composable
fun PersonalChannelSetupScreen(
  channelInfo: PersonalChannelInfo,
  backendStatus: BackendConnectionConfig,
  pairingNonce: String?,
  tdlibStage: TdlibAuthStage = TdlibAuthStage.Uninitialized,
  isSettingUpAutomatically: Boolean = false,
  autoSetupError: String? = null,
  onBackClick: () -> Unit,
  onConnectTelegramClick: () -> Unit = onBackClick,
  onCreatePersonalChannel: (consentAccepted: Boolean) -> Unit,
  onOpenTelegramLink: (String) -> Unit,
  onVerifyPairing: (channelId: String) -> Unit,
  onCheckChannelStatus: () -> Unit = {},
  onChannelConnected: () -> Unit = {},
  onAutoCreateChannelViaTdlib: () -> Unit = {},
) {
  // Never pre-select consent!
  var consentChecked by remember { mutableStateOf(false) }
  var showFallbackHelp by remember { mutableStateOf(false) }
  var channelIdInput by remember { mutableStateOf("") }

  LaunchedEffect(channelInfo.state) {
    if (channelInfo.state == PersonalChannelState.CONNECTED) {
      onChannelConnected()
    }
  }

  val isTelegramReady = tdlibStage is TdlibAuthStage.Ready
  val isBusy = isSettingUpAutomatically ||
    channelInfo.state == PersonalChannelState.CREATING_CHANNEL

  AuthCinemaBackdrop {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 22.dp, vertical = 14.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      AuthTopHeader(onBackClick = onBackClick)
      Spacer(modifier = Modifier.weight(0.5f))
      Spacer(modifier = Modifier.height(16.dp))

      GlassAuthCard {
        // Header icon + friendly title
        Column(
          modifier = Modifier.fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          EyebrowBadge(text = "ONE LAST STEP")

          Box(
            modifier = Modifier
              .size(64.dp)
              .clip(CircleShape)
              .background(MoOrangePrimary.copy(alpha = 0.16f))
              .border(1.5.dp, MoOrangePrimary.copy(alpha = 0.40f), CircleShape),
            contentAlignment = Alignment.Center,
          ) {
            if (isBusy) {
              CircularProgressIndicator(
                color = MoOrangePrimary,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(46.dp),
              )
            }
            Icon(
              imageVector = if (isTelegramReady) Icons.Filled.Shield else Icons.AutoMirrored.Filled.Send,
              contentDescription = null,
              tint = MoOrangeSecondary,
              modifier = Modifier.size(28.dp),
            )
          }

          Text(
            text = "Set up your private theater.",
            style = MaterialTheme.typography.headlineMedium.copy(
              fontWeight = FontWeight.Bold,
              fontSize = 25.sp,
            ),
            color = MoTextPrimary,
            textAlign = TextAlign.Center,
          )
          Text(
            text = "We'll make one private movie space in your Telegram automatically. Nothing is shared.",
            style = MaterialTheme.typography.bodyLarge,
            color = MoTextSecondary,
            textAlign = TextAlign.Center,
          )
        }

        // 3 compact visual highlights instead of a wall of bullets
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          BenefitPill(
            icon = Icons.Filled.Lock,
            tint = MoSuccess,
            label = "Private",
            modifier = Modifier.weight(1f),
          )
          BenefitPill(
            icon = Icons.Filled.Bolt,
            tint = MoOrangeSecondary,
            label = "Instant",
            modifier = Modifier.weight(1f),
          )
          BenefitPill(
            icon = Icons.Filled.DownloadDone,
            tint = MoWarning,
            label = "Offline",
            modifier = Modifier.weight(1f),
          )
        }

        if (!isTelegramReady) {
          StatusNoticeBanner(
            color = MoWarning,
            text = "Connect your Telegram account first so we can finish setting this up automatically.",
          )
          MovieOrbitPrimaryButton(
            text = "Connect Telegram",
            onClick = onConnectTelegramClick,
            leadingIcon = {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.Send,
                contentDescription = null,
                tint = MoBackground,
                modifier = Modifier.size(18.dp),
              )
            },
            modifier = Modifier.fillMaxWidth(),
          )
        } else if (isBusy) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(18.dp))
              .background(MoSurfaceSecondary.copy(alpha = 0.88f))
              .border(1.dp, MoOrangePrimary.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
              .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "Creating your private movie space...",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
              color = MoTextPrimary,
              textAlign = TextAlign.Center,
            )
            Text(
              text = "This only takes a few seconds.",
              style = MaterialTheme.typography.bodySmall,
              color = MoTextSecondary,
              textAlign = TextAlign.Center,
            )
          }
        } else {
          // Friendly error if something went wrong
          val errorText = autoSetupError
            ?: if (channelInfo.state == PersonalChannelState.FAILED) channelInfo.errorMessage else null
          if (!errorText.isNullOrBlank()) {
            StatusNoticeBanner(color = MoError, text = errorText)
          } else if (!backendStatus.isBackendReachable || !backendStatus.isTelegramConfigured) {
            StatusNoticeBanner(
              color = MoWarning,
              text = "We can't reach MovieOrbit right now. Check your internet and try again.",
            )
          }

          // Clean single-line consent row
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(14.dp))
              .background(MoSurfaceSecondary.copy(alpha = 0.72f))
              .border(
                width = 1.dp,
                color = if (consentChecked) MoOrangePrimary.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(14.dp),
              )
              .clickable { consentChecked = !consentChecked }
              .padding(end = 12.dp, top = 4.dp, bottom = 4.dp)
              .testTag("personal_channel_consent_row"),
            verticalAlignment = Alignment.CenterVertically,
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
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
              Text(
                text = "Create a private movie channel in my Telegram",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MoTextPrimary,
              )
              Text(
                text = "You can remove it anytime.",
                style = MaterialTheme.typography.bodySmall,
                color = MoTextSecondary,
              )
            }
          }

          MovieOrbitPrimaryButton(
            text = if (errorText != null) "Try Again Automatically" else "Set Up Automatically",
            enabled = consentChecked,
            onClick = onAutoCreateChannelViaTdlib,
            leadingIcon = {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = if (consentChecked) MoBackground else MoTextMuted,
                modifier = Modifier.size(18.dp),
              )
            },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("create_personal_channel_button"),
          )

          // Hidden collapsible fallback only if the user ever needs manual setup
          val showManualSection = showFallbackHelp ||
            channelInfo.state == PersonalChannelState.AWAITING_QR_APPROVAL ||
            channelInfo.state == PersonalChannelState.VERIFYING_NONCE

          Row(
            modifier = Modifier
              .align(Alignment.CenterHorizontally)
              .clip(RoundedCornerShape(8.dp))
              .clickable { showFallbackHelp = !showFallbackHelp }
              .minimumInteractiveComponentSize()
              .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = if (showManualSection) "Hide other option" else "Having trouble? Use Telegram app",
              style = MaterialTheme.typography.labelMedium,
              color = MoTextSecondary,
            )
          }

          AnimatedVisibility(visible = showManualSection) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MoSurfaceSecondary.copy(alpha = 0.80f))
                .border(1.dp, MoBorderSubtle, RoundedCornerShape(16.dp))
                .padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              MovieOrbitSecondaryButton(
                text = "Approve inside Telegram",
                enabled = consentChecked,
                onClick = { onCreatePersonalChannel(consentChecked) },
                leadingIcon = {
                  Icon(
                    imageVector = Icons.Filled.QrCode2,
                    contentDescription = null,
                    tint = MoTextPrimary,
                    modifier = Modifier.size(18.dp),
                  )
                },
                modifier = Modifier.fillMaxWidth(),
              )
              if (!channelInfo.qrDeepLinkUrl.isNullOrBlank()) {
                MovieOrbitSecondaryButton(
                  text = "Open Telegram link",
                  onClick = { onOpenTelegramLink(channelInfo.qrDeepLinkUrl) },
                  modifier = Modifier.fillMaxWidth(),
                )
              }
              if (channelInfo.state == PersonalChannelState.AWAITING_QR_APPROVAL ||
                channelInfo.state == PersonalChannelState.VERIFYING_NONCE
              ) {
                MovieOrbitSecondaryButton(
                  text = "Check status",
                  onClick = onCheckChannelStatus,
                  modifier = Modifier.fillMaxWidth(),
                )
              }
              if (!pairingNonce.isNullOrBlank()) {
                OutlinedTextField(
                  value = channelIdInput,
                  onValueChange = { channelIdInput = it },
                  label = { Text("Channel ID") },
                  singleLine = true,
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier.fillMaxWidth(),
                )
                MovieOrbitPrimaryButton(
                  text = "Confirm",
                  enabled = channelIdInput.trim().isNotEmpty(),
                  onClick = { onVerifyPairing(channelIdInput.trim()) },
                  modifier = Modifier.fillMaxWidth(),
                )
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.weight(0.6f))
      Spacer(modifier = Modifier.height(14.dp))
    }
  }
}

@Composable
private fun BenefitPill(
  icon: ImageVector,
  tint: Color,
  label: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MoSurfaceSecondary.copy(alpha = 0.80f),
    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(20.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MoTextPrimary,
      )
    }
  }
}

@Composable
fun SetupCompleteScreen(onExploreMovies: () -> Unit) {
  val infinite = rememberInfiniteTransition(label = "setup_complete_pulse")
  val pulse by infinite.animateFloat(
    initialValue = 0.94f,
    targetValue = 1.06f,
    animationSpec = infiniteRepeatable(
      animation = tween(2200, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "emblem_pulse",
  )
  val orbitAngle by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(tween(12000, easing = LinearEasing)),
    label = "ring_rotate",
  )

  AuthCinemaBackdrop {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(horizontal = 24.dp, vertical = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      MovieOrbitWordmark()
      Spacer(modifier = Modifier.weight(1f))

      Box(modifier = Modifier.size(192.dp), contentAlignment = Alignment.Center) {
        Box(
          modifier = Modifier
            .size(144.dp)
            .graphicsLayer {
              scaleX = pulse
              scaleY = pulse
            }
            .clip(CircleShape)
            .background(
              Brush.radialGradient(
                colors = listOf(
                  MoOrangePrimary.copy(alpha = 0.32f),
                  MoSurfaceSecondary,
                  MoSurfaceRaised,
                ),
              ),
            )
            .border(1.5.dp, MoOrangePrimary.copy(alpha = 0.48f), CircleShape),
        )
        Canvas(
          modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { rotationZ = orbitAngle },
        ) {
          drawCircle(
            color = MoOrangePrimary.copy(alpha = 0.62f),
            radius = size.minDimension / 2f - 8f,
            style = Stroke(
              width = 3f,
              pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f), 0f),
            ),
          )
          drawCircle(
            color = MoOrangePrimary.copy(alpha = 0.30f),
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

      Spacer(modifier = Modifier.height(24.dp))

      Row(
        modifier = Modifier
          .clip(CircleShape)
          .background(MoSuccess.copy(alpha = 0.16f))
          .border(1.dp, MoSuccess.copy(alpha = 0.36f), CircleShape)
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
        Text(text = "Ready to watch", style = MaterialTheme.typography.labelMedium, color = MoSuccess)
      }

      Spacer(modifier = Modifier.height(16.dp))
      Text(
        text = "You're all set.",
        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
        color = MoTextPrimary,
      )
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = "Your movie space is ready. Pick something great for tonight.",
        style = MaterialTheme.typography.bodyLarge,
        color = MoTextSecondary,
        textAlign = TextAlign.Center,
      )

      Spacer(modifier = Modifier.weight(1f))

      MovieOrbitPrimaryButton(
        text = "Start Watching",
        onClick = onExploreMovies,
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 460.dp)
          .testTag("setup_complete_explore_button"),
      )
      Spacer(modifier = Modifier.height(10.dp))
    }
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
