@file:OptIn(ExperimentalMaterial3Api::class)

package com.tlrecord.app.ui.pro

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tlrecord.app.container
import com.tlrecord.app.pro.PurchaseResult
import com.tlrecord.app.ui.components.BrandMark
import com.tlrecord.app.ui.components.IconTile
import com.tlrecord.app.ui.glass.glassCard
import com.tlrecord.app.ui.theme.BadgeText
import com.tlrecord.app.ui.theme.Brand

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** Gradient "PRO" tag. */
@Composable
fun ProBadge(modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Brand.signal)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text("PRO", style = BadgeText, color = Color.White)
    }
}

@Composable
fun ProSheet(onDismiss: () -> Unit, onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val pro = context.container.pro
    val isPro by pro.isPro.collectAsStateWithLifecycle()
    val price by pro.price.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { pro.refresh() }

    fun handle(result: PurchaseResult) {
        busy = false
        when (result) {
            PurchaseResult.UNLOCKED -> {
                onMessage("TLRecord Pro is unlocked. Thank you!")
                onDismiss()
            }
            PurchaseResult.CANCELLED -> Unit
            PurchaseResult.NOT_FOUND -> onMessage("No Pro purchase found on this Samsung account")
            PurchaseResult.UNAVAILABLE -> onMessage("Galaxy Store isn't available on this phone")
            PurchaseResult.FAILED -> onMessage("The purchase didn't go through. Please try again.")
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        scrimColor = Color.Black.copy(alpha = 0.35f),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(84.dp)
                    .glassCard(RoundedCornerShape(26.dp), strong = true)
                    .background(Brush.linearGradient(listOf(Brand.Rec.copy(alpha = 0.22f), Brand.Violet.copy(alpha = 0.22f)))),
                contentAlignment = Alignment.Center,
            ) {
                BrandMark(46.dp)
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("TLRecord", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.width(8.dp))
                ProBadge()
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (isPro) "You have Pro. Record every creator who's LIVE, all at once."
                else "Two creators LIVE at the same time? Record them both.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))

            Column(
                Modifier
                    .fillMaxWidth()
                    .glassCard(MaterialTheme.shapes.large)
                    .padding(vertical = 6.dp),
            ) {
                Benefit(Icons.Rounded.Layers, Brand.Rec, "Record several LIVEs at once", "The free plan records one at a time")
                Benefit(Icons.Rounded.NotificationsActive, MaterialTheme.colorScheme.secondary, "Never lose an overlap", "Every creator on your watchlist gets recorded")
                Benefit(Icons.Rounded.Lock, MaterialTheme.colorScheme.tertiary, "Pay once, keep it", "No subscription. Restore it on any phone with your Samsung account")
                Benefit(Icons.Rounded.Favorite, Brand.Rec, "Support an independent app", "Keeps TLRecord free of ads")
            }
            Spacer(Modifier.height(20.dp))

            when {
                isPro -> Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(54.dp)) {
                    Icon(Icons.Rounded.CheckCircle, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Pro is unlocked")
                }
                pro.canPurchaseInApp -> {
                    Button(
                        onClick = {
                            val activity = context.findActivity()
                            if (activity == null) {
                                handle(PurchaseResult.UNAVAILABLE)
                            } else {
                                busy = true
                                pro.purchase(activity) { handle(it) }
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                    ) {
                        if (busy) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Text(price?.let { "Unlock Pro · $it" } ?: "Unlock Pro")
                        }
                    }
                    TextButton(onClick = {
                        busy = true
                        pro.restore { handle(it) }
                    }, enabled = !busy) { Text("Restore purchase") }
                }
                else -> {
                    Button(
                        onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pro.storeUrl))) }
                        },
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                    ) { Text("Get Pro on Galaxy Store") }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "This copy of TLRecord is from GitHub. Pro is sold through Samsung Galaxy Store.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun Benefit(icon: ImageVector, tint: Color, title: String, body: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconTile(icon, tint, size = 38.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
