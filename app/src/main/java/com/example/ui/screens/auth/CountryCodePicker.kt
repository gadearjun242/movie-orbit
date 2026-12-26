package com.example.ui.screens.auth

import android.content.Context
import android.telephony.TelephonyManager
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.MoBorderSubtle
import com.example.ui.theme.MoOrangePrimary
import com.example.ui.theme.MoOrangeSecondary
import com.example.ui.theme.MoSurfaceRaised
import com.example.ui.theme.MoSurfaceSecondary
import com.example.ui.theme.MoTextMuted
import com.example.ui.theme.MoTextPrimary
import com.example.ui.theme.MoTextSecondary
import java.util.Locale

data class CountryDialCode(
  val iso: String,
  val name: String,
  val dialCode: String,
  val flag: String,
)

val SupportedCountryDialCodes: List<CountryDialCode> = listOf(
  CountryDialCode("IN", "India", "+91", "🇮🇳"),
  CountryDialCode("US", "United States", "+1", "🇺🇸"),
  CountryDialCode("CA", "Canada", "+1", "🇨🇦"),
  CountryDialCode("GB", "United Kingdom", "+44", "🇬🇧"),
  CountryDialCode("AE", "United Arab Emirates", "+971", "🇦🇪"),
  CountryDialCode("SA", "Saudi Arabia", "+966", "🇸🇦"),
  CountryDialCode("PK", "Pakistan", "+92", "🇵🇰"),
  CountryDialCode("BD", "Bangladesh", "+880", "🇧🇩"),
  CountryDialCode("NP", "Nepal", "+977", "🇳🇵"),
  CountryDialCode("LK", "Sri Lanka", "+94", "🇱🇰"),
  CountryDialCode("AU", "Australia", "+61", "🇦🇺"),
  CountryDialCode("NZ", "New Zealand", "+64", "🇳🇿"),
  CountryDialCode("SG", "Singapore", "+65", "🇸🇬"),
  CountryDialCode("MY", "Malaysia", "+60", "🇲🇾"),
  CountryDialCode("ID", "Indonesia", "+62", "🇮🇩"),
  CountryDialCode("PH", "Philippines", "+63", "🇵🇭"),
  CountryDialCode("TH", "Thailand", "+66", "🇹🇭"),
  CountryDialCode("VN", "Vietnam", "+84", "🇻🇳"),
  CountryDialCode("JP", "Japan", "+81", "🇯🇵"),
  CountryDialCode("KR", "South Korea", "+82", "🇰🇷"),
  CountryDialCode("DE", "Germany", "+49", "🇩🇪"),
  CountryDialCode("FR", "France", "+33", "🇫🇷"),
  CountryDialCode("ES", "Spain", "+34", "🇪🇸"),
  CountryDialCode("IT", "Italy", "+39", "🇮🇹"),
  CountryDialCode("NL", "Netherlands", "+31", "🇳🇱"),
  CountryDialCode("PT", "Portugal", "+351", "🇵🇹"),
  CountryDialCode("PL", "Poland", "+48", "🇵🇱"),
  CountryDialCode("IE", "Ireland", "+353", "🇮🇪"),
  CountryDialCode("CH", "Switzerland", "+41", "🇨🇭"),
  CountryDialCode("SE", "Sweden", "+46", "🇸🇪"),
  CountryDialCode("NO", "Norway", "+47", "🇳🇴"),
  CountryDialCode("DK", "Denmark", "+45", "🇩🇰"),
  CountryDialCode("TR", "Turkey", "+90", "🇹🇷"),
  CountryDialCode("RU", "Russia", "+7", "🇷🇺"),
  CountryDialCode("UA", "Ukraine", "+380", "🇺🇦"),
  CountryDialCode("BR", "Brazil", "+55", "🇧🇷"),
  CountryDialCode("MX", "Mexico", "+52", "🇲🇽"),
  CountryDialCode("AR", "Argentina", "+54", "🇦🇷"),
  CountryDialCode("CO", "Colombia", "+57", "🇨🇴"),
  CountryDialCode("ZA", "South Africa", "+27", "🇿🇦"),
  CountryDialCode("NG", "Nigeria", "+234", "🇳🇬"),
  CountryDialCode("EG", "Egypt", "+20", "🇪🇬"),
  CountryDialCode("KE", "Kenya", "+254", "🇰🇪"),
  CountryDialCode("QA", "Qatar", "+974", "🇶🇦"),
  CountryDialCode("KW", "Kuwait", "+965", "🇰🇼"),
  CountryDialCode("OM", "Oman", "+968", "🇴🇲"),
  CountryDialCode("BH", "Bahrain", "+973", "🇧🇭"),
  CountryDialCode("IL", "Israel", "+972", "🇮🇱"),
)

/**
 * Detects the device's likely country dialing code from SIM, network, or locale
 * without requiring runtime permissions.
 */
fun detectDefaultCountryDialCode(context: Context): CountryDialCode {
  val telephony = runCatching {
    context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
  }.getOrNull()

  val simIso = runCatching { telephony?.simCountryIso?.uppercase(Locale.US) }.getOrNull().orEmpty()
  val networkIso = runCatching { telephony?.networkCountryIso?.uppercase(Locale.US) }.getOrNull().orEmpty()
  val localeIso = Locale.getDefault().country.uppercase(Locale.US)

  val candidateIso = listOf(simIso, networkIso, localeIso)
    .firstOrNull { iso -> iso.length == 2 && SupportedCountryDialCodes.any { it.iso == iso } }

  return SupportedCountryDialCodes.firstOrNull { it.iso == candidateIso }
    ?: SupportedCountryDialCodes.first()
}

fun findCountryByDialCode(dialCodeInput: String): CountryDialCode? {
  val digits = dialCodeInput.filter { it.isDigit() }
  if (digits.isEmpty()) return null
  return SupportedCountryDialCodes.firstOrNull { it.dialCode.removePrefix("+") == digits }
}

fun buildFullPhoneNumber(countryCodeInput: String, localNumberInput: String): String {
  val cleanLocal = localNumberInput.trim()
  if (cleanLocal.startsWith("+")) {
    return "+" + cleanLocal.filter { it.isDigit() }
  }
  val codeDigits = countryCodeInput.filter { it.isDigit() }
  val localDigits = cleanLocal.filter { it.isDigit() }
  return if (codeDigits.isNotEmpty()) "+$codeDigits$localDigits" else "+$localDigits"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountryCodePickerSheet(
  selectedDialCode: String,
  onSelect: (CountryDialCode) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var query by remember { mutableStateOf("") }

  val filtered = remember(query) {
    val q = query.trim().lowercase(Locale.US)
    if (q.isEmpty()) {
      SupportedCountryDialCodes
    } else {
      SupportedCountryDialCodes.filter {
        it.name.lowercase(Locale.US).contains(q) ||
          it.dialCode.contains(q) ||
          it.iso.lowercase(Locale.US).contains(q)
      }
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MoSurfaceRaised,
    contentColor = MoTextPrimary,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 20.dp)
        .padding(bottom = 16.dp),
    ) {
      Text(
        text = "Choose your country",
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        color = MoTextPrimary,
      )
      Spacer(modifier = Modifier.height(12.dp))
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text("Search country or code", color = MoTextMuted) },
        leadingIcon = {
          Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            tint = MoTextSecondary,
          )
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedBorderColor = MoOrangePrimary,
          unfocusedBorderColor = MoBorderSubtle,
          focusedContainerColor = MoSurfaceSecondary,
          unfocusedContainerColor = MoSurfaceSecondary,
          focusedTextColor = MoTextPrimary,
          unfocusedTextColor = MoTextPrimary,
        ),
        modifier = Modifier.fillMaxWidth(),
      )
      Spacer(modifier = Modifier.height(12.dp))
      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 360.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        items(filtered, key = { it.iso }) { country ->
          val isSelected = country.dialCode == selectedDialCode.let {
            val d = it.filter { ch -> ch.isDigit() }
            if (d.isNotEmpty()) "+$d" else it
          }
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (isSelected) MoOrangePrimary.copy(alpha = 0.14f) else MoSurfaceRaised,
            border = if (isSelected) BorderStroke(1.dp, MoOrangePrimary.copy(alpha = 0.4f)) else null,
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(14.dp))
              .clickable {
                onSelect(country)
                onDismiss()
              },
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(text = country.flag, fontSize = 22.sp)
              Text(
                text = country.name,
                style = MaterialTheme.typography.bodyLarge,
                color = MoTextPrimary,
                modifier = Modifier.weight(1f),
              )
              Box(
                modifier = Modifier
                  .clip(CircleShape)
                  .background(MoSurfaceSecondary)
                  .padding(horizontal = 10.dp, vertical = 4.dp),
              ) {
                Text(
                  text = country.dialCode,
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                  color = if (isSelected) MoOrangeSecondary else MoTextSecondary,
                )
              }
              if (isSelected) {
                Icon(
                  imageVector = Icons.Filled.Check,
                  contentDescription = null,
                  tint = MoOrangePrimary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}
