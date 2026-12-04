package com.tlrecord.app.pro

import android.app.Activity
import android.content.Context
import com.tlrecord.app.BuildConfig
import com.tlrecord.app.data.Store

fun createProStore(context: Context, store: Store): ProStore = GitHubProStore(store)

/** GitHub builds keep the free limit and point people to Galaxy Store for Pro. */
private class GitHubProStore(store: Store) : CachedProStore(store) {
    override val canPurchaseInApp = false
    override val storeUrl = BuildConfig.STORE_URL

    override fun refresh() = Unit

    override fun purchase(activity: Activity, onResult: (PurchaseResult) -> Unit) = onResult(PurchaseResult.UNAVAILABLE)

    override fun restore(onResult: (PurchaseResult) -> Unit) = onResult(PurchaseResult.UNAVAILABLE)
}
