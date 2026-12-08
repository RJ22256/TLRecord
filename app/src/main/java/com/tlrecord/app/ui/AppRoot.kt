@file:OptIn(ExperimentalMaterial3Api::class)

package com.tlrecord.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.tlrecord.app.container
import com.tlrecord.app.data.RecordingSource
import com.tlrecord.app.data.RecordingState
import com.tlrecord.app.record.RecorderService
import com.tlrecord.app.tiktok.TikTokParsers
import com.tlrecord.app.ui.glass.GlassAction
import com.tlrecord.app.ui.glass.GlassNavBar
import com.tlrecord.app.ui.glass.GlassNavBarHeight
import com.tlrecord.app.ui.glass.GlassTab
import com.tlrecord.app.ui.glass.LiquidBackdrop
import com.tlrecord.app.ui.glass.LocalAppBackdrop
import com.tlrecord.app.ui.glass.LocalAppHaze
import com.tlrecord.app.ui.glass.liquidSource
import com.tlrecord.app.ui.glass.LocalBottomBarSpace
import com.tlrecord.app.ui.home.AddCreatorSheet
import com.tlrecord.app.ui.home.HomeScreen
import com.tlrecord.app.ui.library.LibraryScreen
import com.tlrecord.app.ui.library.SaveLinkDialog
import com.tlrecord.app.ui.player.PlayerScreen
import com.tlrecord.app.ui.pro.ProSheet
import com.tlrecord.app.ui.profile.ProfileScreen
import com.tlrecord.app.ui.settings.SettingsScreen
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

val LocalSnackbar = staticCompositionLocalOf<SnackbarHostState> { error("No snackbar host") }

/** Opens the TLRecord Pro sheet from anywhere. */
val LocalShowPro = staticCompositionLocalOf<() -> Unit> { {} }

/** Something the app was opened for: a notification tap, a share from TikTok, or a test script. */
sealed interface LaunchRequest {
    data class OpenProfile(val username: String) : LaunchRequest
    data class OpenTab(val route: String) : LaunchRequest
    data class Shared(val text: String) : LaunchRequest
    data object ShowPro : LaunchRequest
}

private enum class Tab(val route: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    Watching("home", "Watching", Icons.Outlined.WifiTethering, Icons.Rounded.WifiTethering),
    Library("library", "Library", Icons.Outlined.VideoLibrary, Icons.Rounded.VideoLibrary),
    Settings("settings", "Settings", Icons.Outlined.Settings, Icons.Rounded.Settings),
}

/** Asks for notification permission (Android 13+) the first time it matters. */
@Composable
fun rememberNotificationPermission(): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return remember {
        {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

private fun NavHostController.openTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
fun AppRoot(requests: StateFlow<LaunchRequest?>, onRequestHandled: () -> Unit) {
    val context = LocalContext.current
    val store = context.container.store
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val state by store.state.collectAsStateWithLifecycle()
    val recordingNow = state.recordings.count { it.state == RecordingState.RECORDING && it.source == RecordingSource.LIVE }

    var addSheetPrefill by rememberSaveable { mutableStateOf<String?>(null) }
    var linkDialogPrefill by rememberSaveable { mutableStateOf<String?>(null) }
    var showPro by rememberSaveable { mutableStateOf(false) }

    val request by requests.collectAsStateWithLifecycle()
    LaunchedEffect(request) {
        when (val r = request) {
            is LaunchRequest.OpenProfile -> nav.navigate("profile/${r.username}") { launchSingleTop = true }
            is LaunchRequest.OpenTab -> if (Tab.entries.any { it.route == r.route }) nav.openTab(r.route)
            is LaunchRequest.Shared -> {
                val isVideo = Regex("""/(video|photo)/|//v[mt]\.tiktok\.com""").containsMatchIn(r.text)
                val username = TikTokParsers.normalizeUsername(TikTokParsers.extractTikTokUrl(r.text) ?: r.text)
                when {
                    !isVideo && username != null -> addSheetPrefill = username
                    else -> linkDialogPrefill = r.text
                }
            }
            LaunchRequest.ShowPro -> showPro = true
            null -> Unit
        }
        if (request != null) onRequestHandled()
    }

    val appHaze = remember { HazeState() }
    val appBackdrop = remember { LiquidBackdrop() }
    val showBar = Tab.entries.any { it.route == route }
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomSpace = if (showBar) navInset + GlassNavBarHeight + 28.dp else navInset + 16.dp
    val selectedTab = Tab.entries.indexOfFirst { it.route == route }.coerceAtLeast(0)
    val action = when (route) {
        Tab.Watching.route -> GlassAction(Icons.Rounded.PersonAdd, "Add creator") { addSheetPrefill = "" }
        Tab.Library.route -> GlassAction(Icons.Rounded.Link, "Save from a link") { linkDialogPrefill = "" }
        else -> null
    }

    CompositionLocalProvider(
        LocalSnackbar provides snackbar,
        LocalAppHaze provides appHaze,
        LocalAppBackdrop provides appBackdrop,
        LocalBottomBarSpace provides bottomSpace,
        LocalContentColor provides MaterialTheme.colorScheme.onBackground,
        LocalShowPro provides { showPro = true },
    ) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            NavHost(
                navController = nav,
                startDestination = Tab.Watching.route,
                modifier = Modifier.fillMaxSize().liquidSource(appBackdrop, name = "app source").hazeSource(appHaze),
                enterTransition = { fadeIn() },
                exitTransition = { fadeOut() },
            ) {
                composable(Tab.Watching.route) {
                    HomeScreen(
                        onOpenProfile = { nav.navigate("profile/$it") },
                        onAddCreator = { addSheetPrefill = "" },
                    )
                }
                composable(Tab.Library.route) {
                    LibraryScreen(
                        onPlay = { nav.navigate("player/${it.id}") },
                        onSaveLink = { linkDialogPrefill = "" },
                    )
                }
                composable(Tab.Settings.route) { SettingsScreen() }
                composable("profile/{username}") { entry ->
                    ProfileScreen(
                        username = entry.arguments?.getString("username").orEmpty(),
                        onBack = { nav.popBackStack() },
                        onPlay = { nav.navigate("player/${it.id}") },
                    )
                }
                composable("player/{id}") { entry ->
                    PlayerScreen(recordingId = entry.arguments?.getString("id").orEmpty(), onBack = { nav.popBackStack() })
                }
            }

            AnimatedVisibility(
                visible = showBar,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                GlassNavBar(
                    tabs = Tab.entries.map { tab ->
                        GlassTab(tab.label, tab.icon, tab.selectedIcon, showDot = tab == Tab.Watching && recordingNow > 0)
                    },
                    selected = selectedTab,
                    onSelect = { nav.openTab(Tab.entries[it].route) },
                    haze = appHaze,
                    action = action,
                    backdrop = appBackdrop,
                )
            }

            SnackbarHost(
                snackbar,
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = bottomSpace - 12.dp),
            )
        }

        addSheetPrefill?.let { prefill ->
            AddCreatorSheet(
                prefill = prefill,
                onDismiss = { addSheetPrefill = null },
                onAdded = { username -> scope.launch { snackbar.showSnackbar("Watching @$username") } },
            )
        }
        if (showPro) {
            ProSheet(
                onDismiss = { showPro = false },
                onMessage = { message -> scope.launch { snackbar.showSnackbar(message) } },
            )
        }
        linkDialogPrefill?.let { prefill ->
            SaveLinkDialog(
                prefill = prefill,
                onDismiss = { linkDialogPrefill = null },
                onSubmit = { text ->
                    RecorderService.saveLink(context, text)
                    scope.launch { snackbar.showSnackbar("Downloading… it'll appear in your library") }
                },
            )
        }
    }
}
