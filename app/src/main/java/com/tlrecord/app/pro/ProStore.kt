package com.tlrecord.app.pro

import android.app.Activity
import com.tlrecord.app.data.Store
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object ProLimits {
    /** LIVEs the free plan records at the same time. Pro has no limit. */
    const val FREE_SIMULTANEOUS_RECORDINGS = 1
}

enum class PurchaseResult { UNLOCKED, CANCELLED, NOT_FOUND, UNAVAILABLE, FAILED }

/**
 * TLRecord Pro: a one-time unlock that lets the app record several LIVEs at once.
 * The Galaxy Store build sells it with Samsung In-App Purchase; the GitHub build links to Galaxy Store.
 */
interface ProStore {
    val isPro: StateFlow<Boolean>

    /** Local price from the store, once it has answered. */
    val price: StateFlow<String?>

    /** False on builds that can't sell Pro in the app (GitHub). */
    val canPurchaseInApp: Boolean

    /** Galaxy Store page for TLRecord. */
    val storeUrl: String

    /** Fetches the price. Never shows UI. */
    fun refresh()

    fun purchase(activity: Activity, onResult: (PurchaseResult) -> Unit)

    fun restore(onResult: (PurchaseResult) -> Unit)
}

/** Remembers Pro in settings so it survives restarts and works offline. */
abstract class CachedProStore(private val store: Store) : ProStore {
    private val _isPro = MutableStateFlow(store.settings.proUnlocked)
    override val isPro: StateFlow<Boolean> = _isPro.asStateFlow()

    protected val _price = MutableStateFlow<String?>(null)
    override val price: StateFlow<String?> = _price.asStateFlow()

    protected fun setPro(unlocked: Boolean) {
        _isPro.value = unlocked
        store.updateSettings { it.copy(proUnlocked = unlocked) }
    }
}
