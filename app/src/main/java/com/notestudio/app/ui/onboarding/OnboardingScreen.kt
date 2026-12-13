package com.notestudio.app.ui.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import com.notestudio.app.R
import com.notestudio.app.ui.theme.LightColors
import com.notestudio.app.ui.theme.mdp
import com.notestudio.app.ui.theme.msp

private val Purple = Color(0xFF6431E8)

/** Label, art and left edge in mock pixels. */
private val features = listOf(
    Triple("Rich Notes", R.drawable.feature_0, 60),
    Triple("Checklists", R.drawable.feature_1, 213),
    Triple("Photos", R.drawable.feature_2, 366),
    Triple("Voice", R.drawable.feature_3, 517),
    Triple("Drawing", R.drawable.feature_4, 668),
)

/** Launch screen: the startup page without its tiles, dots, button and link. */
@Composable
fun SplashScreen() = BrandPage {}

@Composable
fun OnboardingScreen(onGetStarted: () -> Unit, onPrivacyPolicy: () -> Unit) =
    BrandPage { Actions(onGetStarted, onPrivacyPolicy) }

/** Artwork, wordmark and tagline. Always light: it is brand artwork, and the mock has no dark version. */
@Composable
private fun BrandPage(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.TopCenter) {
        Image(
            painterResource(R.drawable.onboarding_art),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        // Scale the whole 841 x 1870 composition so it fits any screen without scrolling.
        val fit = minOf(constraints.maxWidth / 841f, constraints.maxHeight / 1870f)
        val fontScale = LocalDensity.current.fontScale.coerceAtMost(1.1f)
        CompositionLocalProvider(LocalDensity provides Density(fit * 2.048f, fontScale)) {
            Box(Modifier.requiredSize(841.mdp, 1870.mdp)) {
                Title()
                content()
            }
        }
    }
}

@Composable
private fun Title() {
    Band(top = 900, height = 130) {
        Text(
            buildAnnotatedString {
                append("Note ")
                withStyle(SpanStyle(color = Purple)) { append("Studio") }
            },
            color = LightColors.heading,
            fontSize = 110.msp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
    Box(Modifier.offset(420.mdp, 1028.mdp).size(278.mdp, 8.mdp).clip(CircleShape).background(Purple))
    Band(top = 1062, height = 110) {
        Text(
            "Capture Your Thoughts,\nOrganize Your Life",
            color = LightColors.muted,
            fontSize = 41.msp,
            lineHeight = 53.msp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Actions(onGetStarted: () -> Unit, onPrivacyPolicy: () -> Unit) {
    features.forEach { (label, art, left) ->
        Image(
            painterResource(art),
            contentDescription = null,
            modifier = Modifier.offset(left.mdp, 1217.mdp).size(115.mdp).clip(RoundedCornerShape(36.mdp)),
        )
        Box(Modifier.offset((left - 20).mdp, 1332.mdp).size(155.mdp, 36.mdp), contentAlignment = Alignment.Center) {
            Text(label, color = LightColors.heading, fontSize = 23.msp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
    // Only page one has a mock; the other two dots wait for their pages.
    Band(top = 1445, height = 22) {
        Row(Modifier.width(122.mdp), horizontalArrangement = Arrangement.SpaceBetween) {
            repeat(3) {
                Box(Modifier.size(22.mdp).clip(CircleShape).background(if (it == 0) Purple else Color(0xFFDDD1FA)))
            }
        }
    }
    Box(
        Modifier
            .offset(75.mdp, 1519.mdp)
            .size(691.mdp, 130.mdp)
            .shadow(24.mdp, CircleShape, spotColor = Purple, ambientColor = Purple)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF9C5CFF), Color(0xFF6C35F5))))
            .clickable(role = Role.Button, onClick = onGetStarted),
        contentAlignment = Alignment.Center,
    ) {
        Text("Get Started   ›", color = Color.White, fontSize = 43.msp, fontWeight = FontWeight.SemiBold)
    }
    Band(top = 1684, height = 60) {
        Text(
            "Privacy Policy",
            modifier = Modifier.clickable(role = Role.Button, onClick = onPrivacyPolicy),
            color = Purple,
            fontSize = 29.msp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** A full-width row of the composition with its content centred, positioned in mock pixels. */
@Composable
private fun Band(top: Int, height: Int, content: @Composable () -> Unit) {
    Box(Modifier.offset(y = top.mdp).fillMaxWidth().height(height.mdp), contentAlignment = Alignment.Center) {
        content()
    }
}
