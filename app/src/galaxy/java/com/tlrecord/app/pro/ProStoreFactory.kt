package com.tlrecord.app.pro

import android.app.Activity
import android.content.Context
import android.util.Log
import com.samsung.android.sdk.iap.lib.helper.IapHelper
import com.tlrecord.app.BuildConfig
import com.tlrecord.app.data.Store

fun createProStore(context: Context, store: Store): ProStore = GalaxyProStore(context, store)

/**
 * Sells Pro through Samsung In-App Purchase as a non-consumable item.
 * Register an item with this ID in Galaxy Store Seller Portal.
 */
private class GalaxyProStore(context: Context, store: Store) : CachedProStore(store) {
    companion object {
        const val ITEM_ID = "tlrecord_pro"
        private const val GALAXY_STORE = "com.sec.android.app.samsungapps"
        private const val TAG = "TLRecord"
    }

    private val app = context.applicationContext

    private val helper: IapHelper by lazy {
        IapHelper.getInstance(app).apply {
            // Debug builds use Samsung's test mode: licence testers are never charged.
            setMode(if (BuildConfig.DEBUG) "OPERATION_MODE_TEST" else "OPERATION_MODE_PRODUCTION")
        }
    }

    override val canPurchaseInApp = true
    override val storeUrl = BuildConfig.STORE_URL

    /** Samsung IAP needs Galaxy Store; without it the SDK would prompt to install it. */
    private fun galaxyStoreInstalled(): Boolean = runCatching {
        app.packageManager.getPackageInfo(GALAXY_STORE, 0)
        true
    }.getOrDefault(false)

    override fun refresh() {
        if (!galaxyStoreInstalled()) return
        runCatching {
            helper.getProductsDetails(ITEM_ID) { error, products ->
                if (error?.errorCode == IapHelper.IAP_ERROR_NONE) {
                    _price.value = products?.firstOrNull { it.itemId == ITEM_ID }?.itemPriceString
                }
            }
        }.onFailure { Log.w(TAG, "Couldn't load the Pro price", it) }
    }

    override fun purchase(activity: Activity, onResult: (PurchaseResult) -> Unit) {
        if (!galaxyStoreInstalled()) {
            onResult(PurchaseResult.UNAVAILABLE)
            return
        }
        val started = runCatching {
            helper.startPayment(ITEM_ID, null, null) { error, purchase ->
                when (error?.errorCode) {
                    IapHelper.IAP_ERROR_NONE -> {
                        setPro(true)
                        purchase?.purchaseId?.let { acknowledge(it) }
                        onResult(PurchaseResult.UNLOCKED)
                    }
                    IapHelper.IAP_ERROR_ALREADY_PURCHASED -> {
                        setPro(true)
                        onResult(PurchaseResult.UNLOCKED)
                    }
                    IapHelper.IAP_PAYMENT_IS_CANCELED -> onResult(PurchaseResult.CANCELLED)
                    else -> {
                        Log.w(TAG, "Pro purchase failed: ${error?.errorCode} ${error?.errorString}")
                        onResult(PurchaseResult.FAILED)
                    }
                }
            }
        }.onFailure { Log.w(TAG, "Couldn't start the Pro purchase", it) }.getOrDefault(false)
        if (!started) onResult(PurchaseResult.UNAVAILABLE)
    }

    override fun restore(onResult: (PurchaseResult) -> Unit) {
        if (!galaxyStoreInstalled()) {
            onResult(PurchaseResult.UNAVAILABLE)
            return
        }
        val started = runCatching {
            helper.getOwnedList(IapHelper.PRODUCT_TYPE_ALL) { error, owned ->
                if (error?.errorCode != IapHelper.IAP_ERROR_NONE) {
                    onResult(PurchaseResult.FAILED)
                    return@getOwnedList
                }
                val pro = owned?.firstOrNull { it.itemId == ITEM_ID }
                if (pro != null) {
                    setPro(true)
                    if ("${pro.acknowledgedStatus}" == "NOT_ACKNOWLEDGED") acknowledge(pro.purchaseId)
                    onResult(PurchaseResult.UNLOCKED)
                } else {
                    setPro(false)
                    onResult(PurchaseResult.NOT_FOUND)
                }
            }
        }.onFailure { Log.w(TAG, "Couldn't restore Pro", it) }.getOrDefault(false)
        if (!started) onResult(PurchaseResult.UNAVAILABLE)
    }

    /**
     * Sets the operation mode by name. The enum's package has moved between SDK versions,
     * so it's looked up from the method rather than imported.
     */
    private fun IapHelper.setMode(name: String) {
        runCatching {
            val method = javaClass.methods.first { it.name == "setOperationMode" && it.parameterTypes.size == 1 }
            val mode = method.parameterTypes[0].enumConstants?.firstOrNull { (it as Enum<*>).name == name }
            if (mode != null) method.invoke(this, mode)
        }.onFailure { Log.w(TAG, "Couldn't set the IAP mode", it) }
    }

    /** Tells Samsung the item was delivered, as required for non-consumables. */
    private fun acknowledge(purchaseId: String) {
        runCatching { helper.acknowledgePurchases(purchaseId) { _, _ -> } }
            .onFailure { Log.w(TAG, "Couldn't acknowledge the Pro purchase", it) }
    }
}
