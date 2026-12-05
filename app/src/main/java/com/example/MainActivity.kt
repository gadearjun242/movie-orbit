package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.ui.theme.MoBackground
import com.example.ui.theme.MoOrangePrimary
import com.example.ui.theme.MoSurfaceRaised
import com.example.ui.theme.MoTextMuted
import com.example.ui.theme.MoTextPrimary
import com.example.ui.theme.MoTextSecondary
import com.example.ui.theme.MovieOrbitTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    setContent {
      MovieOrbitTheme {
        PhaseOneFoundationScreen()
      }
    }
  }
}

@Composable
fun PhaseOneFoundationScreen() {
  Surface(
    modifier = Modifier.fillMaxSize(),
    color = MoBackground,
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .systemBarsPadding()
        .padding(24.dp),
    ) {
      Column(
        modifier = Modifier.align(Alignment.Center),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        Box(
          modifier = Modifier
            .size(120.dp)
            .clip(CircleShape)
            .background(MoSurfaceRaised),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            painter = painterResource(id = R.drawable.ic_launcher_foreground),
            contentDescription = "MovieOrbit Logo",
            tint = Color.Unspecified,
            modifier = Modifier.size(96.dp),
          )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
          text = buildAnnotatedString {
            withStyle(SpanStyle(color = MoTextPrimary, fontWeight = FontWeight.Bold)) {
              append("Movie")
            }
            withStyle(SpanStyle(color = MoOrangePrimary, fontWeight = FontWeight.Bold)) {
              append("Orbit")
            }
          },
          style = MaterialTheme.typography.displaySmall,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = "Your next story starts here.",
          style = MaterialTheme.typography.bodyLarge,
          color = MoTextSecondary,
        )
      }

      Text(
        text = "Phase 1 Foundation · Personal Collection",
        style = MaterialTheme.typography.labelSmall,
        color = MoTextMuted,
        modifier = Modifier.align(Alignment.BottomCenter),
      )
    }
  }
}
