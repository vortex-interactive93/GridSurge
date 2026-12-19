package com.example.gridsurge.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import android.widget.Toast
import com.example.gridsurge.BuildConfig
import com.example.gridsurge.monetization.engine.FirewallJammerManager
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AdManager {

    private const val TAG = "AdManager"

    // Production AdMob Ad Unit IDs for GridSurge
    private const val ADMOB_PROD_REWARDED_AD_UNIT_ID = "ca-app-pub-5814304531706689/9069733740"
    private const val ADMOB_PROD_INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-5814304531706689/8101313189"

    // Official Google Test Ad Unit IDs (guaranteed to load in dev/testing!)
    private const val REWARDED_TEST_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"
    private const val INTERSTITIAL_TEST_AD_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"

    private val rewardedAdUnitId: String
        get() {
            return if (!BuildConfig.DEBUG && !ADMOB_PROD_REWARDED_AD_UNIT_ID.startsWith("REPLACE_")) {
                ADMOB_PROD_REWARDED_AD_UNIT_ID
            } else {
                if (!BuildConfig.DEBUG) {
                    Log.w(TAG, "Production Rewarded Ad Unit ID is not configured! Falling back to Test Ad Unit ID.")
                }
                REWARDED_TEST_AD_UNIT_ID
            }
        }

    private val interstitialAdUnitId: String
        get() {
            return if (!BuildConfig.DEBUG && !ADMOB_PROD_INTERSTITIAL_AD_UNIT_ID.startsWith("REPLACE_")) {
                ADMOB_PROD_INTERSTITIAL_AD_UNIT_ID
            } else {
                if (!BuildConfig.DEBUG) {
                    Log.w(TAG, "Production Interstitial Ad Unit ID is not configured! Falling back to Test Ad Unit ID.")
                }
                INTERSTITIAL_TEST_AD_UNIT_ID
            }
        }

    @Volatile private var isInitialized = false
    @Volatile private var isInitializing = false
    @Volatile private var isLoadingRewarded = false
    @Volatile private var isLoadingInterstitial = false
    private var loadedRewardedAd: RewardedAd? = null
    private var loadedInterstitialAd: InterstitialAd? = null

    private val _isRewardedAdReady = MutableStateFlow(false)
    val isRewardedAdReady: StateFlow<Boolean> = _isRewardedAdReady.asStateFlow()

    private var lastInterstitialTimeMs: Long = 0L
    private const val MIN_INTERSTITIAL_GAP_MS = 180_000L // 3 minutes frequency cap

    fun initialize(context: Context) {
        if (isInitialized || isInitializing) return
        isInitializing = true
        val appContext = context.applicationContext
        try {
            MobileAds.initialize(appContext) {
                isInitialized = true
                isInitializing = false
                Log.d(TAG, "AdMob SDK Initialized successfully!")
                preloadRewardedAd(appContext)
                preloadInterstitialAd(appContext)
            }
        } catch (e: Exception) {
            isInitializing = false
            Log.e(TAG, "Error initializing AdMob SDK", e)
        }
    }

    fun preloadRewardedAd(context: Context) {
        if (loadedRewardedAd != null) {
            _isRewardedAdReady.value = true
            return
        }
        if (isLoadingRewarded) return
        isLoadingRewarded = true
        val appContext = context.applicationContext
        val adRequest = AdRequest.Builder().build()
        RewardedAd.load(
            appContext,
            rewardedAdUnitId,
            adRequest,
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(rewardedAd: RewardedAd) {
                    isLoadingRewarded = false
                    loadedRewardedAd = rewardedAd
                    _isRewardedAdReady.value = true
                    Log.d(TAG, "Rewarded Ad preloaded successfully!")
                }

                override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                    isLoadingRewarded = false
                    loadedRewardedAd = null
                    _isRewardedAdReady.value = false
                    Log.w(TAG, "Failed loading Rewarded Ad: ${loadAdError.message}")
                }
            }
        )
    }

    fun preloadInterstitialAd(context: Context) {
        if (loadedInterstitialAd != null || isLoadingInterstitial) return
        isLoadingInterstitial = true
        val appContext = context.applicationContext
        val adRequest = AdRequest.Builder().build()
        InterstitialAd.load(
            appContext,
            interstitialAdUnitId,
            adRequest,
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(interstitialAd: InterstitialAd) {
                    isLoadingInterstitial = false
                    loadedInterstitialAd = interstitialAd
                    Log.d(TAG, "Interstitial Ad preloaded successfully!")
                }

                override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                    isLoadingInterstitial = false
                    loadedInterstitialAd = null
                    Log.w(TAG, "Failed loading Interstitial Ad: ${loadAdError.message}")
                }
            }
        )
    }

    /**
     * Shows a Rewarded Video Ad (e.g. for Pity Revive or Extra Daily Attempt).
     * If user purchased No-Ads, immediately triggers onRewardEarned without video!
     */
    private val _isAdShowing = MutableStateFlow(false)
    val isAdShowing: StateFlow<Boolean> = _isAdShowing.asStateFlow()

    fun showRewardedAd(
        activity: Activity,
        isNoAdsPurchased: Boolean,
        onRewardEarned: () -> Unit,
        onAdNotReady: (() -> Unit)? = null,
        onAdDismissed: (() -> Unit)? = null
    ) {
        if (isNoAdsPurchased) {
            Log.d(TAG, "No-Ads License Active: Instant 1-tap claim!")
            onRewardEarned()
            return
        }

        val appContext = activity.applicationContext
        val ad = loadedRewardedAd
        if (ad != null) {
            loadedRewardedAd = null
            _isRewardedAdReady.value = false
            var rewardGranted = false
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdShowedFullScreenContent() {
                    _isAdShowing.value = true
                }
                override fun onAdDismissedFullScreenContent() {
                    _isAdShowing.value = false
                    if (!rewardGranted) {
                        onAdDismissed?.invoke()
                    }
                }
                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    Log.w(TAG, "Rewarded Ad failed to show: ${adError.message}")
                    _isAdShowing.value = false
                    _isRewardedAdReady.value = false
                    onAdDismissed?.invoke()
                }
            }
            _isAdShowing.value = true
            try {
                ad.show(activity) { _ ->
                    rewardGranted = true
                    Log.d(TAG, "Rewarded ad completed successfully!")
                    onRewardEarned()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Exception while showing rewarded ad", e)
                _isAdShowing.value = false
                _isRewardedAdReady.value = false
                onAdDismissed?.invoke()
            }
            preloadRewardedAd(appContext)
        } else {
            _isAdShowing.value = false
            _isRewardedAdReady.value = false
            Log.w(TAG, "Ad not ready; preloading...")
            preloadRewardedAd(appContext)
            if (onAdNotReady != null) {
                onAdNotReady()
            } else {
                Toast.makeText(activity, "AD LOADING...", Toast.LENGTH_SHORT).show()
                onAdDismissed?.invoke()
            }
        }
    }

    /**
     * Shows a Post-Match Interstitial Ad (frequency capped every 3 minutes and blocked by Firewall Jammer).
     * Skipped completely if No-Ads License or Firewall Jammer is active!
     */
    fun showInterstitialAd(
        activity: Activity,
        isNoAdsPurchased: Boolean,
        onAdShown: (() -> Unit)? = null,
        onAdDismissed: (() -> Unit)? = null
    ) {
        val appContext = activity.applicationContext
        if (isNoAdsPurchased || FirewallJammerManager.getInstance(appContext).isInterstitialBlocked()) {
            onAdDismissed?.invoke()
            return
        }

        val now = System.currentTimeMillis()
        if (now - lastInterstitialTimeMs < MIN_INTERSTITIAL_GAP_MS) {
            onAdDismissed?.invoke()
            return
        }

        val ad = loadedInterstitialAd
        if (ad != null) {
            loadedInterstitialAd = null
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdShowedFullScreenContent() {
                    _isAdShowing.value = true
                    lastInterstitialTimeMs = System.currentTimeMillis()
                    onAdShown?.invoke()
                }
                override fun onAdDismissedFullScreenContent() {
                    _isAdShowing.value = false
                    onAdDismissed?.invoke()
                }
                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    Log.w(TAG, "Interstitial Ad failed to show: ${adError.message}")
                    _isAdShowing.value = false
                    onAdDismissed?.invoke()
                }
            }
            _isAdShowing.value = true
            try {
                ad.show(activity)
            } catch (e: Exception) {
                Log.e(TAG, "Exception while showing interstitial ad", e)
                _isAdShowing.value = false
                onAdDismissed?.invoke()
            }
            preloadInterstitialAd(appContext)
        } else {
            _isAdShowing.value = false
            preloadInterstitialAd(appContext)
            onAdDismissed?.invoke()
        }
    }
}
