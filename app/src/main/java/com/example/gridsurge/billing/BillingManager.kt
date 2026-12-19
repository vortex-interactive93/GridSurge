package com.example.gridsurge.billing

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.android.billingclient.api.*
import com.example.gridsurge.economy.PurchaseGrantInput
import com.example.gridsurge.economy.PurchaseGrantRules
import com.example.gridsurge.economy.PurchaseGrantState
import com.example.gridsurge.meta.PlayerProfileManager
import com.example.gridsurge.store.data.StoreCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

object BillingManager : PurchasesUpdatedListener {

    private const val TAG = "BillingManager"

    // Active Google Play Console Product IDs
    const val SKU_NEURAL_BYPASS_3500 = "gridsurge_neural_bypass_3500"
    const val SKU_STARS_500 = "gridsurge_stars_500"
    const val SKU_STARS_1350 = "gridsurge_stars_1350"
    const val SKU_STARS_7200 = "gridsurge_stars_7200"
    const val SKU_STARS_19500 = "gridsurge_stars_19500"
    const val SKU_STARS_55000 = "gridsurge_stars_55000"

    private lateinit var billingClient: BillingClient
    private lateinit var profileManager: PlayerProfileManager
    private lateinit var dedupPrefs: SharedPreferences
    private var appContext: Context? = null
    private val billingScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var reconnectAttempt = 0
    @Volatile private var isConnecting = false

    private val _productDetailsMap = MutableStateFlow<Map<String, ProductDetails>>(emptyMap())
    val productDetailsMap: StateFlow<Map<String, ProductDetails>> = _productDetailsMap.asStateFlow()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _pendingPurchaseMessage = MutableStateFlow<String?>(null)
    val pendingPurchaseMessage: StateFlow<String?> = _pendingPurchaseMessage.asStateFlow()

    fun clearPendingPurchaseMessage() {
        _pendingPurchaseMessage.value = null
    }

    fun initialize(context: Context, profileManager: PlayerProfileManager) {
        val safeAppContext = context.applicationContext
        this.appContext = safeAppContext
        this.profileManager = profileManager
        this.dedupPrefs = safeAppContext.getSharedPreferences("gridsurge_billing_dedup_prefs", Context.MODE_PRIVATE)

        if (::billingClient.isInitialized) {
            if (_isConnected.value) {
                queryInAppProducts()
                restorePurchases()
                return
            }
            connectToGooglePlay()
            return
        }

        billingClient = BillingClient.newBuilder(safeAppContext)
            .setListener(this)
            .enablePendingPurchases(
                PendingPurchasesParams.newBuilder()
                    .enableOneTimeProducts()
                    .build()
            )
            .build()

        connectToGooglePlay()
    }

    fun onActivityResumed() {
        if (::billingClient.isInitialized) {
            if (_isConnected.value) {
                Log.d(TAG, "[DIAGNOSTIC] Activity resumed — triggering restorePurchases()")
                restorePurchases()
            } else {
                connectToGooglePlay()
            }
        }
    }

    private fun connectToGooglePlay() {
        if (!::billingClient.isInitialized || isConnecting || _isConnected.value) return
        isConnecting = true
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                isConnecting = false
                when (billingResult.responseCode) {
                    BillingClient.BillingResponseCode.OK -> {
                        Log.d(TAG, "[DIAGNOSTIC] BillingResponseCode.OK — Google Play Billing setup finished successfully!")
                        reconnectAttempt = 0
                        _isConnected.value = true
                        queryInAppProducts()
                        restorePurchases()
                    }
                    BillingClient.BillingResponseCode.BILLING_UNAVAILABLE -> {
                        _isConnected.value = false
                        Log.e(TAG, "[DIAGNOSTIC] BillingResponseCode.BILLING_UNAVAILABLE — Google Play Billing setup failed.")
                    }
                    else -> {
                        _isConnected.value = false
                        Log.w(TAG, "[DIAGNOSTIC] Google Play Billing setup responseCode: ${billingResult.responseCode}, message: ${billingResult.debugMessage}")
                    }
                }
            }

            override fun onBillingServiceDisconnected() {
                isConnecting = false
                _isConnected.value = false
                Log.w(TAG, "[DIAGNOSTIC] Billing service disconnected; scheduling reconnect...")
                scheduleReconnect()
            }
        })
    }

    private fun scheduleReconnect() {
        if (reconnectAttempt >= 4) return
        val attempt = reconnectAttempt++
        val delayMs = (1000L shl attempt).coerceAtMost(8000L)
        billingScope.launch {
            delay(delayMs)
            if (!_isConnected.value) {
                connectToGooglePlay()
            }
        }
    }

    private fun isTokenProcessed(purchaseToken: String): Boolean {
        return dedupPrefs.getBoolean("token_$purchaseToken", false)
    }

    private fun markTokenProcessed(purchaseToken: String) {
        dedupPrefs.edit().putBoolean("token_$purchaseToken", true).apply()
    }

    /**
     * Queries product details (prices, titles, descriptions) directly from Google Play.
     */
    private fun queryInAppProducts() {
        val productList = StoreCatalog.ALL_PRODUCTS.map { product ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(product.playStoreSku)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        }

        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(params) { billingResult, productDetailsResult ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val detailsList = productDetailsResult.productDetailsList ?: emptyList()
                val map = detailsList.associateBy { it.productId }
                _productDetailsMap.value = map
                Log.d(TAG, "[DIAGNOSTIC] BillingResponseCode.OK — Fetched ${map.size} products from Google Play Console!")
            } else {
                Log.w(TAG, "[DIAGNOSTIC] Failed querying product details. Code: ${billingResult.responseCode}, debugMessage: ${billingResult.debugMessage}")
            }
        }
    }

    fun getObfuscatedAccountId(accountUid: String): String {
        if (accountUid.isBlank()) return ""
        return try {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            val hashBytes = digest.digest(accountUid.toByteArray(Charsets.UTF_8))
            hashBytes.joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            Log.e(TAG, "Error generating obfuscated account ID", e)
            ""
        }
    }

    /**
     * Launches the native Google Play bottom-sheet purchase flow for a product.
     */
    fun launchPurchaseFlow(activity: Activity, productId: String) {
        if (!::billingClient.isInitialized || !_isConnected.value) {
            connectToGooglePlay()
            activity.runOnUiThread {
                android.widget.Toast.makeText(activity, "RECONNECTING TO PLAY STORE...", android.widget.Toast.LENGTH_SHORT).show()
            }
            return
        }

        val productDetails = _productDetailsMap.value[productId]
        if (productDetails == null) {
            Log.w(TAG, "[DIAGNOSTIC] ProductDetails for $productId not ready or not found.")
            queryInAppProducts()
            activity.runOnUiThread {
                android.widget.Toast.makeText(activity, "STORE UNAVAILABLE — PLEASE TRY AGAIN", android.widget.Toast.LENGTH_SHORT).show()
            }
            return
        }

        val productDetailsParamsBuilder = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(productDetails)

        val offerToken = productDetails.oneTimePurchaseOfferDetailsList?.firstOrNull()?.offerToken
        if (!offerToken.isNullOrEmpty()) {
            productDetailsParamsBuilder.setOfferToken(offerToken)
        }

        val billingFlowParamsBuilder = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productDetailsParamsBuilder.build()))

        val accountUid = if (::profileManager.isInitialized) profileManager.accountUid else ""
        if (accountUid.isNotBlank()) {
            val obfuscatedId = getObfuscatedAccountId(accountUid)
            if (obfuscatedId.isNotBlank()) {
                billingFlowParamsBuilder.setObfuscatedAccountId(obfuscatedId)
            }
        }

        val billingFlowParams = billingFlowParamsBuilder.build()

        val responseCode = billingClient.launchBillingFlow(activity, billingFlowParams).responseCode
        Log.d(TAG, "[DIAGNOSTIC] Launched Google Play Billing Flow for $productId -> responseCode: $responseCode")
    }

    /**
     * Called by Google Play when a purchase flow completes.
     */
    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: MutableList<Purchase>?) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                Log.d(TAG, "[DIAGNOSTIC] BillingResponseCode.OK — Purchases updated successfully. Count: ${purchases?.size ?: 0}")
                if (purchases != null) {
                    for (purchase in purchases) {
                        handlePurchase(purchase)
                    }
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                Log.d(TAG, "[DIAGNOSTIC] BillingResponseCode.USER_CANCELED — User canceled Google Play purchase flow.")
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                Log.w(TAG, "[DIAGNOSTIC] BillingResponseCode.ITEM_ALREADY_OWNED — Item already owned! Triggering restorePurchases() to sync state.")
                restorePurchases()
            }
            BillingClient.BillingResponseCode.BILLING_UNAVAILABLE -> {
                Log.e(TAG, "[DIAGNOSTIC] BillingResponseCode.BILLING_UNAVAILABLE — Billing service unavailable.")
            }
            else -> {
                Log.w(TAG, "[DIAGNOSTIC] Purchases update returned code: ${billingResult.responseCode}, debugMessage: ${billingResult.debugMessage}")
            }
        }
    }

    /**
     * Processes and acknowledges/consumes Google Play purchases.
     */
    private fun handlePurchase(purchase: Purchase) {
        if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
            val purchaseToken = purchase.purchaseToken
            val alreadyProcessed = isTokenProcessed(purchaseToken)
            val qty = purchase.quantity.coerceAtLeast(1)

            for (productId in purchase.products) {
                val catalogProduct = StoreCatalog.ALL_PRODUCTS.find { it.playStoreSku == productId }
                if (catalogProduct == null) {
                    Log.w(TAG, "[DIAGNOSTIC] Purchased product $productId not found in StoreCatalog!")
                    continue
                }

                val includesNoAds = catalogProduct.includesNoAds || productId == SKU_NEURAL_BYPASS_3500
                val plan = PurchaseGrantRules.plan(
                    PurchaseGrantInput(
                        productId = productId,
                        state = PurchaseGrantState.PURCHASED,
                        isAcknowledged = purchase.isAcknowledged,
                        quantity = qty,
                        tokenAlreadyGranted = alreadyProcessed ||
                            profileManager.isPurchaseTokenGranted(purchaseToken),
                        includesNoAds = includesNoAds,
                        starAmountPerUnit = catalogProduct.starAmount + catalogProduct.bonusStarAmount
                    )
                )

                // Non-consumable entitlement: always keep it while Play reports the purchase.
                if (plan.grantNoAds) {
                    profileManager.setNoAdsPurchased(true)
                }

                // Stars and the token marker land in one synchronous commit, so an interrupted
                // run cannot lose the stars and a replay cannot grant them twice.
                if (plan.starsToGrant > 0L) {
                    profileManager.grantPurchaseStarsOnce(purchaseToken, plan.starsToGrant)
                }
                if (plan.markTokenGranted) {
                    markTokenProcessed(purchaseToken)
                }

                if (plan.consume) {
                    if (profileManager.isAccountLinked) {
                        billingScope.launch {
                            profileManager.syncCurrentProfileToCloud()
                        }
                    }
                    consumePurchase(purchase)
                }

                if (plan.acknowledge) {
                    acknowledgePurchase(purchase)
                }
            }
        } else if (purchase.purchaseState == Purchase.PurchaseState.PENDING) {
            Log.d(TAG, "[DIAGNOSTIC] Purchase is in PENDING state for token: ${purchase.purchaseToken}")
            val msg = "PAYMENT PENDING — ITEMS WILL ARRIVE ONCE APPROVED"
            _pendingPurchaseMessage.value = msg
            appContext?.let { ctx ->
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun isRetryableBillingError(responseCode: Int): Boolean {
        return responseCode == BillingClient.BillingResponseCode.SERVICE_DISCONNECTED ||
            responseCode == BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE ||
            responseCode == BillingClient.BillingResponseCode.ERROR ||
            responseCode == BillingClient.BillingResponseCode.NETWORK_ERROR
    }

    private fun acknowledgePurchase(purchase: Purchase, attempt: Int = 0) {
        if (!purchase.isAcknowledged && ::billingClient.isInitialized) {
            val params = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()

            billingClient.acknowledgePurchase(params) { billingResult ->
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    Log.d(TAG, "[DIAGNOSTIC] BillingResponseCode.OK — Purchase acknowledged successfully!")
                } else {
                    Log.w(TAG, "[DIAGNOSTIC] Failed to acknowledge purchase. Code: ${billingResult.responseCode}, debugMessage: ${billingResult.debugMessage}")
                    if (attempt < 2 && isRetryableBillingError(billingResult.responseCode)) {
                        billingScope.launch {
                            delay(1000L * (attempt + 1))
                            if (_isConnected.value) acknowledgePurchase(purchase, attempt + 1)
                        }
                    }
                }
            }
        }
    }

    private fun consumePurchase(purchase: Purchase, attempt: Int = 0) {
        if (!::billingClient.isInitialized) return
        val params = ConsumeParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()

        billingClient.consumeAsync(params) { billingResult, _ ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                Log.d(TAG, "[DIAGNOSTIC] BillingResponseCode.OK — Purchase consumed successfully!")
            } else {
                Log.e(TAG, "[DIAGNOSTIC] Failed to consume purchase. Code: ${billingResult.responseCode}, debugMessage: ${billingResult.debugMessage}")
                if (attempt < 2 && isRetryableBillingError(billingResult.responseCode)) {
                    billingScope.launch {
                        delay(1000L * (attempt + 1))
                        if (_isConnected.value) consumePurchase(purchase, attempt + 1)
                    }
                }
            }
        }
    }

    /**
     * Restores existing purchases across reinstalls, guest-to-Google linking, or device switches.
     */
    fun restorePurchases(onComplete: ((Boolean) -> Unit)? = null) {
        if (!::billingClient.isInitialized || !_isConnected.value) {
            onComplete?.invoke(false)
            return
        }

        billingClient.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        ) { billingResult, purchasesList ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                Log.d(TAG, "[DIAGNOSTIC] BillingResponseCode.OK — Query purchases finished. Count: ${purchasesList.size}")

                var hasOwnedNoAdsPurchase = false

                for (purchase in purchasesList) {
                    if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                        val containsNoAds = purchase.products.any { productId ->
                            productId == SKU_NEURAL_BYPASS_3500 || StoreCatalog.ALL_PRODUCTS.find { it.playStoreSku == productId }?.includesNoAds == true
                        }
                        if (containsNoAds) {
                            hasOwnedNoAdsPurchase = true
                        }
                        handlePurchase(purchase)
                    } else if (purchase.purchaseState == Purchase.PurchaseState.PENDING) {
                        handlePurchase(purchase)
                    }
                }

                // Upgrade only. A missing entry can come from a partial query, a pending
                // payment or a different signed-in Play account. Revoking a paid
                // entitlement on that signal shows ads to a paying player.
                if (::profileManager.isInitialized && hasOwnedNoAdsPurchase) {
                    profileManager.setNoAdsPurchased(true)
                }

                onComplete?.invoke(true)
            } else {
                Log.w(TAG, "[DIAGNOSTIC] queryPurchasesAsync failed code: ${billingResult.responseCode}, debugMessage: ${billingResult.debugMessage}")
                onComplete?.invoke(false)
            }
        }
    }
}

