package com.notestudio.app.ui.premium

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notestudio.app.NoteStudioApp
import com.notestudio.app.domain.PREMIUM_PRODUCT
import com.notestudio.app.domain.Plan
import com.notestudio.app.ui.components.RoundButton
import com.notestudio.app.ui.components.card
import com.notestudio.app.ui.components.pageBackground
import com.notestudio.app.ui.theme.LocalAppColors

val Plan.status: String
    get() = when (this) {
        Plan.FREE -> "Free plan, with ads"
        Plan.PENDING -> "Payment pending. Premium starts when it goes through."
        Plan.ACTIVE -> "Premium is active"
        Plan.ENDING -> "Premium is cancelled and lasts until the paid time ends"
    }

/** Says only what Premium does today. */
@Composable
fun PremiumScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val billing = (context.applicationContext as NoteStudioApp).billing
    val plan by billing.plan.collectAsStateWithLifecycle()
    val offers by billing.offers.collectAsStateWithLifecycle()
    val message by billing.message.collectAsStateWithLifecycle()
    val colors = LocalAppColors.current
    LaunchedEffect(Unit) { billing.refresh() }
    val current = plan ?: return

    Column(
        Modifier
            .fillMaxSize()
            .pageBackground()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton("Back", onBack) { Text("←", color = colors.accent, fontSize = 20.sp) }
            Text(
                "Premium", Modifier.padding(start = 14.dp).semantics { heading() },
                color = colors.heading, fontSize = 28.sp, fontWeight = FontWeight.Bold,
            )
        }
        Column(Modifier.fillMaxWidth().card(40, colors.card, colors.cardBorder).padding(20.dp)) {
            Text("👑 Note Studio without ads", color = colors.heading, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                "Your notes, checklists, folders and backups stay free either way.",
                Modifier.padding(top = 6.dp), color = colors.muted, fontSize = 14.sp,
            )
            Spacer(Modifier.height(12.dp))
            Text(current.status, color = colors.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        if (current == Plan.FREE) {
            offers.forEach { offer ->
                Button(
                    onClick = { activity?.let { billing.buy(it, offer) } },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.fab, contentColor = Color.White),
                ) { Text(offer.label, Modifier.padding(vertical = 6.dp)) }
            }
        }
        message?.let { Text(it, color = colors.heading, fontSize = 14.sp) }
        TextButton(onClick = { billing.refresh(announce = true) }) { Text("Restore purchases") }
        if (current != Plan.FREE) {
            TextButton(onClick = {
                val page = Uri.parse(
                    "https://play.google.com/store/account/subscriptions?sku=$PREMIUM_PRODUCT&package=${context.packageName}",
                )
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, page))
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(context, "No app can open Google Play", Toast.LENGTH_SHORT).show()
                }
            }) { Text("Manage subscription") }
        }
        Text(
            "Subscriptions renew automatically until cancelled. Cancel any time in Google Play.",
            color = colors.muted, fontSize = 12.sp,
        )
    }
}
