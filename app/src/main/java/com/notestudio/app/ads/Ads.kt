package com.notestudio.app.ads

import android.app.Activity
import android.util.Log
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.notestudio.app.BuildConfig

private const val TAG = "Ads"

/** Consent first, as Google requires, then the ad SDK. Nothing here runs for a subscriber. */
object Ads {
    var ready by mutableStateOf(false)
        private set

    /** True where the law lets the user change their ad choice later. */
    var hasPrivacyOptions by mutableStateOf(false)
        private set

    private var asked = false

    fun prepare(activity: Activity) {
        if (BuildConfig.ADMOB_BANNER_ID.isEmpty() || asked) return
        asked = true
        val consent = UserMessagingPlatform.getConsentInformation(activity)
        fun start() {
            hasPrivacyOptions = consent.privacyOptionsRequirementStatus ==
                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
            if (ready || !consent.canRequestAds()) return
            MobileAds.initialize(activity.applicationContext)
            ready = true
        }
        consent.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { error ->
                    if (error != null) Log.w(TAG, "Consent form: ${error.message}")
                    start()
                }
            },
            { error ->
                // Offline, most likely; the next visit asks again.
                Log.w(TAG, "Consent update: ${error.message}")
                asked = false
                start()
            },
        )
        // A choice made in an earlier run already allows ads.
        start()
    }

    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { error ->
            if (error != null) Log.w(TAG, "Privacy options: ${error.message}")
        }
    }
}

@Composable
fun AdBanner(modifier: Modifier = Modifier) {
    val activity = LocalActivity.current ?: return
    LaunchedEffect(Unit) { Ads.prepare(activity) }
    if (!Ads.ready) return
    val width = LocalConfiguration.current.screenWidthDp
    // The replacement is a much taller "large" banner, which would crowd these screens.
    @Suppress("DEPRECATION")
    AndroidView(
        factory = { context ->
            AdView(context).apply {
                adUnitId = BuildConfig.ADMOB_BANNER_ID
                setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, width))
                loadAd(AdRequest.Builder().build())
            }
        },
        modifier = modifier.fillMaxWidth(),
        onRelease = { it.destroy() },
    )
}
