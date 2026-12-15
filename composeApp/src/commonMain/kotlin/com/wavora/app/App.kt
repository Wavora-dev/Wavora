package com.wavora.app

import com.wavora.app.ui.component.AppBanners
import com.wavora.app.support.SupportPromptEffect
import com.wavora.app.ui.component.DesktopLibrarySidebar
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import com.wavora.app.Platform
import com.wavora.app.getPlatform
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.window.core.layout.WindowSizeClass.Companion.WIDTH_DP_MEDIUM_LOWER_BOUND
import coil3.toUri
import com.wavora.domain.model.player.GenericMediaItem
import com.wavora.domain.manager.DataStoreManager
import com.wavora.domain.manager.DataStoreManager.Values.TRUE
import com.wavora.logger.Logger
import com.wavora.app.expect.Orientation
import com.wavora.app.expect.currentDeviceAbis
import com.wavora.app.expect.currentOrientation
import com.wavora.app.expect.installUpdate
import com.wavora.app.expect.openUrl
import com.wavora.app.expect.supportsInAppUpdate
import com.wavora.app.expect.ui.layerBackdrop
import com.wavora.app.expect.ui.rememberBackdrop
import com.wavora.domain.model.model.update.ApkAsset
import com.wavora.app.extension.copy
import com.wavora.app.ui.component.AppBottomNavigationBar
import com.wavora.app.ui.component.AppNavigationRail
import com.wavora.app.ui.component.LiquidGlassAppBottomNavigationBar
import com.wavora.app.ui.navigation.destination.home.NotificationDestination
import com.wavora.app.ui.navigation.destination.list.AlbumDestination
import com.wavora.app.ui.navigation.destination.list.ArtistDestination
import com.wavora.app.ui.navigation.destination.list.PlaylistDestination
import com.wavora.app.ui.navigation.destination.player.FullscreenDestination
import com.wavora.app.ui.navigation.graph.AppNavigationGraph
import com.wavora.app.ui.screen.home.OnboardingScreen
import com.wavora.app.ui.screen.MiniPlayer
import com.wavora.app.ui.screen.player.NowPlayingScreen
import com.wavora.app.ui.screen.player.NowPlayingScreenContent
import com.wavora.app.ui.theme.AppTheme
import com.wavora.app.ui.theme.fontFamily
import com.wavora.app.ui.theme.typo
import com.wavora.app.utils.VersionManager
import com.wavora.app.viewModel.SharedViewModel
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownTypography
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.format.MonthNames
import kotlinx.datetime.format.char
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import wavora.composeapp.generated.resources.Res
import wavora.composeapp.generated.resources.cancel
import wavora.composeapp.generated.resources.do_not_show_again
import wavora.composeapp.generated.resources.download
import wavora.composeapp.generated.resources.enjoying_wavora
import wavora.composeapp.generated.resources.good_night
import wavora.composeapp.generated.resources.later
import wavora.composeapp.generated.resources.notification
import wavora.composeapp.generated.resources.notification_primer_allow
import wavora.composeapp.generated.resources.notification_primer_description
import wavora.composeapp.generated.resources.notification_primer_title
import wavora.composeapp.generated.resources.sleep_timer_off
import wavora.composeapp.generated.resources.support_wavora_button
import wavora.composeapp.generated.resources.this_app_needs_to_access_your_notification
import wavora.composeapp.generated.resources.this_link_is_not_supported
import wavora.composeapp.generated.resources.unknown
import wavora.composeapp.generated.resources.update_available
import wavora.composeapp.generated.resources.update_message
import wavora.composeapp.generated.resources.update_launch_failed
import wavora.composeapp.generated.resources.wavora_free_forever_message
import wavora.composeapp.generated.resources.yes
import kotlin.time.ExperimentalTime
import com.wavora.app.ui.theme.LocalAppTypography

/** Matches the device's real ABIs (most-preferred first) against the
 * `.apk` assets attached to a release, using the naming convention from
 * `.github/workflows/release.yml` (`Wavora-arm64.apk`,
 * `Wavora-armeabi-v7a.apk`, `Wavora-x86_64.apk`, `Wavora-universal.apk`).
 * Falls back to the universal build if present. Returns null when
 * nothing matches confidently - callers should let the person pick
 * manually instead of guessing (see [ApkAsset] usage below), since
 * downloading the wrong architecture's APK will fail to install. */
private fun pickBestApkAsset(assets: List<ApkAsset>, deviceAbis: List<String>): ApkAsset? {
    // deviceAbis is empty on Desktop (see currentDeviceAbis()'s doc) - this
    // must return null in that case, not fall through to the "universal"
    // match below. Without this check, Desktop always "matched" the
    // Android universal .apk as if it were the right asset, since the
    // ABI loop below simply does nothing on an empty list and used to
    // fall through unconditionally.
    if (assets.isEmpty() || deviceAbis.isEmpty()) return null
    val abiToFilenameToken =
        mapOf(
            "arm64-v8a" to "arm64",
            "armeabi-v7a" to "armeabi-v7a",
            "x86_64" to "x86_64",
            "x86" to "x86",
        )
    for (abi in deviceAbis) {
        val token = abiToFilenameToken[abi] ?: abi
        assets.firstOrNull { it.name.contains(token, ignoreCase = true) }?.let { return it }
    }
    return assets.firstOrNull { it.name.contains("universal", ignoreCase = true) }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalTime::class, ExperimentalFoundationApi::class, ExperimentalHazeMaterialsApi::class)
@Composable
fun App(
    viewModel: SharedViewModel = koinInject(),
    // ── First-run notification permission priming (Android only) ──────────
    // Whether the OS-level POST_NOTIFICATIONS permission hasn't been asked/declined yet.
    // MainActivity computes this synchronously (SDK check + persisted flags) and decides
    // *whether* to offer it; App decides *when* — never while onboarding is on screen.
    // Desktop/iOS never pass this, so it defaults to false and the primer never appears there.
    shouldOfferNotificationPermission: Boolean = false,
    onRequestNotificationPermission: () -> Unit = {},
    onNotificationPermissionDeclined: () -> Unit = {},
) {
    val windowSize = currentWindowAdaptiveInfo().windowSizeClass
    val navController = rememberNavController()

    val sleepTimerState by viewModel.sleepTimerState.collectAsStateWithLifecycle()
    val nowPlayingData by viewModel.nowPlayingState.collectAsStateWithLifecycle()
    val updateData by viewModel.updateResponse.collectAsStateWithLifecycle()
    val intent by viewModel.intent.collectAsStateWithLifecycle()
    val showNotificationPermissionDialog by viewModel.showNotificationPermissionDialog.collectAsStateWithLifecycle()

    val isTranslucentBottomBar by viewModel.getTranslucentBottomBar().collectAsStateWithLifecycle(DataStoreManager.FALSE)
    val isLiquidGlassEnabled by viewModel.getEnableLiquidGlass().collectAsStateWithLifecycle(DataStoreManager.FALSE)
    // MiniPlayer visibility logic
    var isShowMiniPlayer by rememberSaveable {
        mutableStateOf(true)
    }

    // Now playing screen
    var isShowNowPlaylistScreen by rememberSaveable {
        mutableStateOf(false)
    }

    // Fullscreen
    var isInFullscreen by rememberSaveable {
        mutableStateOf(false)
    }

    var isNavBarVisible by rememberSaveable {
        mutableStateOf(true)
    }

    var shouldShowUpdateDialog by rememberSaveable {
        mutableStateOf(false)
    }

    // Only used to move installUpdate()'s Windows-fallback path (disk I/O:
    // extracting the bundled updater, launching it elevated) off the UI
    // thread - see the "onClick" below. Not used anywhere else.
    val updateCoroutineScope = rememberCoroutineScope()

    // Non-null only when the update has more than one .apk asset and none
    // of them could be confidently matched to this device's ABI - shows a
    // manual picker instead of silently downloading a possibly-wrong one.
    var apkPickerAssets by remember {
        mutableStateOf<List<ApkAsset>?>(null)
    }

    val hazeState =
        rememberHazeState(
            blurEnabled = true,
        )

    LaunchedEffect(nowPlayingData) {
        isShowMiniPlayer = !(nowPlayingData?.mediaItem == null || nowPlayingData?.mediaItem == GenericMediaItem.EMPTY)
    }

    LaunchedEffect(intent) {
        val intent = intent ?: return@LaunchedEffect
        val data = intent.data
        Logger.d("MainActivity", "onCreate: $data")
        if (data != null) {
            if (data == "wavora://notification".toUri()) {
                viewModel.setIntent(null)
                navController.navigate(
                    NotificationDestination,
                )
            } else if (data.host == "wavora.org" || data.scheme == "wavora") {
                // https://wavora.org/app/watch?v=VIDEO_ID
                // https://wavora.org/app/playlist?list=PLAYLIST_ID
                // https://wavora.org/app/channel/CHANNEL_ID
                // wavora://watch?v=VIDEO_ID  (host="watch", no path)
                // wavora://playlist?list=PLAYLIST_ID
                // wavora://channel/CHANNEL_ID
                val segments = data.pathSegments
                // For wavora.org: segments = ["app", "watch"] → appPath = segments[1]
                // For wavora://: host IS the appPath (e.g. host="watch"), segments = []
                val appPath =
                    if (data.scheme == "wavora") {
                        data.host
                    } else {
                        segments.getOrNull(1)
                    }
                Logger.d("MainActivity", "wavora.org deep link, appPath: $appPath")
                viewModel.setIntent(null)
                when (appPath) {
                    "together" -> {
                        data.getQueryParameter("code")?.let {
                            com.wavora.app.together.TogetherInvite.pendingCode.value = it.uppercase()
                        }
                    }

                    "watch" -> {
                        data.getQueryParameter("v")?.let { videoId ->
                            viewModel.loadSharedMediaItem(videoId)
                        }
                    }

                    "playlist" -> {
                        data.getQueryParameter("d")?.let { code ->
                            com.wavora.app.playlistimport.PlaylistShare.decode(code)?.let {
                                com.wavora.app.playlistimport.SharedPlaylistInbox.pending.value = it
                            }
                        }
                        data.getQueryParameter("list")?.let { playlistId ->
                            if (playlistId.startsWith("OLAK5uy_")) {
                                navController.navigate(AlbumDestination(browseId = playlistId))
                            } else if (playlistId.startsWith("VL")) {
                                navController.navigate(PlaylistDestination(playlistId = playlistId))
                            } else {
                                navController.navigate(PlaylistDestination(playlistId = "VL$playlistId"))
                            }
                        }
                    }

                    "channel", "c" -> {
                        // wavora://channel/UCxxx → segments = ["UCxxx"]
                        // wavora.org/app/channel/UCxxx → segments = ["app", "channel", "UCxxx"]
                        val artistId =
                            if (data.scheme == "wavora") {
                                segments.firstOrNull()
                            } else {
                                segments.getOrNull(2)
                            }
                        artistId?.let {
                            if (it.startsWith("UC")) {
                                navController.navigate(ArtistDestination(channelId = it))
                            } else {
                                viewModel.makeToast(getString(Res.string.this_link_is_not_supported))
                            }
                        }
                    }

                    "album" -> {
                        data.getQueryParameter("id")?.let { albumId ->
                            navController.navigate(AlbumDestination(browseId = albumId))
                        }
                    }

                    else -> {
                        viewModel.makeToast(getString(Res.string.this_link_is_not_supported))
                    }
                }
            } else {
                Logger.d("MainActivity", "onCreate: $data")
                when (val path = data.pathSegments.firstOrNull()) {
                    "playlist" -> {
                        data
                            .getQueryParameter("list")
                            ?.let { playlistId ->
                                viewModel.setIntent(null)
                                if (playlistId.startsWith("OLAK5uy_")) {
                                    navController.navigate(
                                        AlbumDestination(
                                            browseId = playlistId,
                                        ),
                                    )
                                } else if (playlistId.startsWith("VL")) {
                                    navController.navigate(
                                        PlaylistDestination(
                                            playlistId = playlistId,
                                        ),
                                    )
                                } else {
                                    navController.navigate(
                                        PlaylistDestination(
                                            playlistId = "VL$playlistId",
                                        ),
                                    )
                                }
                            }
                    }

                    "channel", "c" -> {
                        data.lastPathSegment?.let { artistId ->
                            if (artistId.startsWith("UC")) {
                                viewModel.setIntent(null)
                                navController.navigate(
                                    ArtistDestination(
                                        channelId = artistId,
                                    ),
                                )
                            } else {
                                viewModel.makeToast(
                                    getString(
                                        Res.string.this_link_is_not_supported,
                                    ),
                                )
                            }
                        }
                    }

                    else -> {
                        when {
                            path == "watch" -> data.getQueryParameter("v")
                            data.host == "youtu.be" -> path
                            else -> null
                        }?.let { videoId ->
                            viewModel.loadSharedMediaItem(videoId)
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(updateData) {
        val response = updateData ?: return@LaunchedEffect
        if (viewModel.showedUpdateDialog && VersionManager.isNewerVersion(response.tagName)) {
            shouldShowUpdateDialog = true
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    LaunchedEffect(navBackStackEntry) {
        Logger.d("MainActivity", "Current destination: ${navBackStackEntry?.destination?.route}")
        if (navBackStackEntry?.destination?.route?.contains("FullscreenDestination") == true) {
            isShowNowPlaylistScreen = false
        }
        isInFullscreen = navBackStackEntry?.destination?.hierarchy?.any {
            it.hasRoute(FullscreenDestination::class)
        } == true
    }
    var isScrolledToTop by rememberSaveable {
        mutableStateOf(false)
    }
    val isTablet = windowSize.isWidthAtLeastBreakpoint(WIDTH_DP_MEDIUM_LOWER_BOUND)
    val isTabletLandscape = isTablet && currentOrientation() == Orientation.LANDSCAPE

    val backdrop = rememberBackdrop()

    var shouldShowCafecitoDialog by rememberSaveable { mutableStateOf(false) }
    var showOnboarding by rememberSaveable { mutableStateOf(false) }
    val onboardingScope = rememberCoroutineScope()
    var showNotificationPermissionPrimer by rememberSaveable { mutableStateOf(false) }
    val openAppTime by viewModel.openAppTime.collectAsStateWithLifecycle()

    // First-ever launch: show onboarding, and nothing else on top of it.
    // Everything that used to fire in this same instant (the Cafecito support dialog,
    // the notification-permission ask) is deliberately spaced out below so a brand-new
    // user only ever deals with one thing at a time.
    LaunchedEffect(openAppTime) {
        if (openAppTime == 1 && viewModel.getString("onboarding_done") != "true") {
            showOnboarding = true
            // OnboardingScreen renders inside the Scaffold's content slot, which
            // paints BEHIND the bottomBar slot — without this, the app's own
            // bottom navigation bar (Inicio/Biblioteca/Buscador) stays visible
            // on top of it and covers the bottom of the tutorial. Restored in
            // OnboardingScreen's onFinish below.
            isNavBarVisible = false
        } else if (openAppTime > 1 && shouldOfferNotificationPermission) {
            // Not the very first session (onboarding already ran, or this device skipped it) —
            // safe to offer the notification-permission primer right away.
            showNotificationPermissionPrimer = true
        }
    }

    // Cartel de apoyo (Patreon): ver SupportPrompt para la frecuencia. No sale en la primera
    // sesión ni junto con el pedido de estrella.
    SupportPromptEffect(
        canShow = !showOnboarding && openAppTime > 1 && openAppTime % 10 != 0,
        onShow = { shouldShowCafecitoDialog = true },
    )

    AppTheme {
        Scaffold(
            bottomBar = {
                if (!isTablet) {
                    AnimatedVisibility(
                        isNavBarVisible,
                        enter = fadeIn() + slideInHorizontally(),
                        exit = fadeOut(),
                    ) {
                        Column {
                            AnimatedVisibility(
                                isShowMiniPlayer && isLiquidGlassEnabled == DataStoreManager.FALSE,
                                enter = fadeIn() + slideInHorizontally(),
                                exit = fadeOut(),
                            ) {
                                MiniPlayer(
                                    Modifier
                                        .height(56.dp)
                                        .fillMaxWidth()
                                        .padding(
                                            horizontal = 12.dp,
                                        ).padding(
                                            bottom = 4.dp,
                                        ),
                                    backdrop = backdrop,
                                    onClick = {
                                        isShowNowPlaylistScreen = true
                                    },
                                    onClose = {
                                        viewModel.stopPlayer()
                                        viewModel.isServiceRunning = false
                                    },
                                )
                            }
                            if (isLiquidGlassEnabled == TRUE) {
                                LiquidGlassAppBottomNavigationBar(
                                    navController = navController,
                                    backdrop = backdrop,
                                    viewModel = viewModel,
                                    onOpenNowPlaying = { isShowNowPlaylistScreen = true },
                                    isScrolledToTop = isScrolledToTop,
                                ) { klass ->
                                    viewModel.reloadDestination(klass)
                                }
                            } else {
                                AppBottomNavigationBar(
                                    navController = navController,
                                    isTranslucentBackground = isTranslucentBottomBar == TRUE,
                                ) { klass ->
                                    viewModel.reloadDestination(klass)
                                }
                            }
                        }
                    }
                }
            },
            content = { innerPadding ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (isLiquidGlassEnabled == TRUE && !isTablet) {
                                Modifier.layerBackdrop(backdrop)
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    Row(
                        Modifier.fillMaxSize(),
                    ) {
                        if (isTablet && !isInFullscreen) {
                            AppNavigationRail(
                                navController = navController,
                            ) { klass ->
                                viewModel.reloadDestination(klass)
                            }
                            val windowWidth =
                                with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
                            if (getPlatform() == Platform.Desktop && windowWidth >= 1100.dp) {
                                DesktopLibrarySidebar(navController)
                            }
                        }
                        Box(
                            Modifier
                                .fillMaxSize()
                                .weight(1f),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (isLiquidGlassEnabled == TRUE && isTablet && !isInFullscreen) {
                                            Modifier.layerBackdrop(backdrop)
                                        } else {
                                            Modifier
                                        },
                                    ).hazeSource(hazeState),
                            ) {
                                AppNavigationGraph(
                                    innerPadding = innerPadding,
                                    navController = navController,
                                    hideNavBar = {
                                        isNavBarVisible = false
                                    },
                                    showNavBar = {
                                        isNavBarVisible = true
                                    },
                                    showNowPlayingSheet = {
                                        isShowNowPlaylistScreen = true
                                    },
                                    onScrolling = {
                                        isScrolledToTop = it
                                    },
                                )
                            }
                            this@Row.AnimatedVisibility(
                                modifier =
                                    Modifier
                                        .padding(innerPadding)
                                        .align(Alignment.BottomCenter),
                                visible = isShowMiniPlayer && isTablet && !isInFullscreen,
                                enter = fadeIn() + slideInHorizontally(),
                                exit = fadeOut(),
                            ) {
                                MiniPlayer(
                                    if (getPlatform() == Platform.Android) {
                                        Modifier
                                            .height(56.dp)
                                            .fillMaxWidth(0.8f)
                                            .padding(
                                                horizontal = 12.dp,
                                            ).padding(
                                                bottom = 4.dp,
                                            )
                                    } else {
                                        // Reverted to hazeEffect (real blur) at user's request,
                                        // testing whether it behaves acceptably in practice on
                                        // this hardware despite skiko.renderApi=SOFTWARE. If the
                                        // washed-out/violet-bleed artifact returns, the solid
                                        // md_theme_dark_background fallback from the previous
                                        // fix is the known-good alternative.
                                        Modifier
                                            .fillMaxWidth()
                                            .height(84.dp)
                                            .background(Color.Transparent)
                                            .hazeEffect(hazeState, style = HazeMaterials.ultraThin()) {
                                                blurEnabled = true
                                            }
                                    },
                                    backdrop = backdrop,
                                    onClick = {
                                        isShowNowPlaylistScreen = true
                                    },
                                    onClose = {
                                        viewModel.stopPlayer()
                                        viewModel.isServiceRunning = false
                                    },
                                )
                            }
                        }
                        if (isTablet && isTabletLandscape && !isInFullscreen) {
                            AnimatedVisibility(
                                isShowNowPlaylistScreen,
                                enter = expandHorizontally() + fadeIn(),
                                exit = fadeOut() + shrinkHorizontally(),
                            ) {
                                Row(
                                    Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(0.35f),
                                ) {
                                    Spacer(Modifier.width(8.dp))
                                    Box(
                                        Modifier
                                            .padding(
                                                innerPadding.copy(
                                                    start = 0.dp,
                                                    top = 0.dp,
                                                    bottom = 0.dp,
                                                ),
                                            ).clip(
                                                RoundedCornerShape(12.dp),
                                            ),
                                    ) {
                                        NowPlayingScreenContent(
                                            navController = navController,
                                            sharedViewModel = viewModel,
                                            isExpanded = true,
                                            dismissIcon = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                                        ) {
                                            isShowNowPlaylistScreen = false
                                        }
                                    }
                                }
                            }
                        }
                    }
                }


                // Onboarding — shown on very first launch
                if (showOnboarding) {
                    OnboardingScreen(
                        onFinish = {
                            onboardingScope.launch { viewModel.putString("onboarding_done", "true") }
                            showOnboarding = false
                            isNavBarVisible = true
                            // Only once the user has actually finished meeting the app do we
                            // consider asking for the notification permission.
                            if (shouldOfferNotificationPermission) {
                                showNotificationPermissionPrimer = true
                            }
                        },
                    )
                }

                // Notification permission primer — a plain-language "why" shown once, in-app,
                // before the OS system dialog ever appears. Replaces firing the system prompt
                // synchronously in MainActivity.onCreate() (before the user had seen anything).
                if (showNotificationPermissionPrimer) {
                    AlertDialog(
                        onDismissRequest = {
                            showNotificationPermissionPrimer = false
                            onNotificationPermissionDeclined()
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    showNotificationPermissionPrimer = false
                                    onRequestNotificationPermission()
                                },
                            ) {
                                Text(
                                    stringResource(Res.string.notification_primer_allow),
                                    style = LocalAppTypography.current.bodySmall.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    showNotificationPermissionPrimer = false
                                    onNotificationPermissionDeclined()
                                },
                            ) {
                                Text(
                                    stringResource(Res.string.later),
                                    style = LocalAppTypography.current.bodySmall,
                                )
                            }
                        },
                        title = {
                            Text(
                                stringResource(Res.string.notification_primer_title),
                                style = LocalAppTypography.current.labelSmall,
                            )
                        },
                        text = {
                            Text(
                                stringResource(Res.string.notification_primer_description),
                                style = LocalAppTypography.current.bodySmall,
                            )
                        },
                    )
                }

                if (isShowNowPlaylistScreen && !isTabletLandscape) {
                    NowPlayingScreen(
                        navController = navController,
                    ) {
                        isShowNowPlaylistScreen = false
                    }
                }

                if (sleepTimerState.isDone) {
                    Logger.w("MainActivity", "Sleep Timer Done: $sleepTimerState")
                    AlertDialog(
                        properties =
                            DialogProperties(
                                dismissOnBackPress = false,
                                dismissOnClickOutside = false,
                            ),
                        onDismissRequest = {
                            viewModel.stopSleepTimer()
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                viewModel.stopSleepTimer()
                            }) {
                                Text(
                                    stringResource(Res.string.yes),
                                    style = LocalAppTypography.current.bodySmall,
                                )
                            }
                        },
                        text = {
                            Text(
                                stringResource(Res.string.sleep_timer_off),
                                style = LocalAppTypography.current.labelSmall,
                            )
                        },
                        title = {
                            Text(
                                stringResource(Res.string.good_night),
                                style = LocalAppTypography.current.bodySmall,
                            )
                        },
                    )
                }

                if (shouldShowUpdateDialog) {
                    val response = updateData ?: return@Scaffold
                    AlertDialog(
                        properties =
                            DialogProperties(
                                dismissOnBackPress = false,
                                dismissOnClickOutside = false,
                            ),
                        onDismissRequest = {
                            shouldShowUpdateDialog = false
                            viewModel.showedUpdateDialog = false
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    val deviceAbis = currentDeviceAbis()
                                    // Empty deviceAbis means Desktop (see
                                    // currentDeviceAbis()'s doc - JVM's
                                    // actual returns emptyList()). This is
                                    // now the ONE gate for platform, checked
                                    // before anything APK-related, so a
                                    // Windows build can never reach the apk
                                    // auto-match or the "pick one of these
                                    // 4 apks" dialog just because a release
                                    // happens to have more than one .apk
                                    // asset attached - that's what actually
                                    // broke before (Desktop was reaching
                                    // apk-picking logic that was only ever
                                    // meant for Android/Android TV).
                                    if (deviceAbis.isEmpty()) {
                                        if (supportsInAppUpdate() && response.windowsZipDownloadUrl != null) {
                                            shouldShowUpdateDialog = false
                                            viewModel.showedUpdateDialog = false
                                            updateCoroutineScope.launch(Dispatchers.IO) {
                                                val failurePrefix = getString(Res.string.update_launch_failed)
                                                installUpdate(
                                                    response.windowsZipDownloadUrl!!,
                                                    response.tagName,
                                                    response.windowsZipSha256,
                                                    onError = { message ->
                                                        viewModel.makeToast("$failurePrefix: $message")
                                                    },
                                                )
                                            }
                                        } else {
                                            // No Windows zip on this release (or in-app
                                            // update unsupported for some reason) - same
                                            // manual fallback as always.
                                            shouldShowUpdateDialog = false
                                            viewModel.showedUpdateDialog = false
                                            openUrl("https://github.com/Wavora-dev/Wavora/releases")
                                        }
                                    } else {
                                        // Android / Android TV.
                                        val bestMatch = pickBestApkAsset(response.apkAssets, deviceAbis)
                                        when {
                                            supportsInAppUpdate() && bestMatch != null -> {
                                                shouldShowUpdateDialog = false
                                                viewModel.showedUpdateDialog = false
                                                installUpdate(bestMatch.downloadUrl, response.tagName)
                                            }
                                            // More than one .apk and none matched this
                                            // device's ABI confidently - ask instead of
                                            // guessing (see pickBestApkAsset's doc).
                                            supportsInAppUpdate() && response.apkAssets.size > 1 -> {
                                                apkPickerAssets = response.apkAssets
                                            }
                                            else -> {
                                                val apkUrl = response.apkDownloadUrl
                                                if (supportsInAppUpdate() && apkUrl != null) {
                                                    shouldShowUpdateDialog = false
                                                    viewModel.showedUpdateDialog = false
                                                    installUpdate(apkUrl, response.tagName)
                                                } else {
                                                    // No .apk asset found on this release
                                                    // (F-Droid channel, or a GitHub release
                                                    // that forgot to attach one) - same
                                                    // manual fallback as before this change.
                                                    shouldShowUpdateDialog = false
                                                    viewModel.showedUpdateDialog = false
                                                    openUrl("https://github.com/Wavora-dev/Wavora/releases")
                                                }
                                            }
                                        }
                                    }
                                },
                            ) {
                                Text(
                                    stringResource(Res.string.download),
                                    style = LocalAppTypography.current.bodySmall,
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    shouldShowUpdateDialog = false
                                    viewModel.showedUpdateDialog = false
                                },
                            ) {
                                Text(
                                    stringResource(Res.string.cancel),
                                    style = LocalAppTypography.current.bodySmall,
                                )
                            }
                        },
                        title = {
                            Text(
                                stringResource(Res.string.update_available),
                                style = LocalAppTypography.current.labelSmall,
                            )
                        },
                        text = {
                            val formatted =
                                response.releaseTime?.let { input ->
                                    try {
                                        val instant = kotlin.time.Instant.parse(input)
                                        val dateTime = instant.toLocalDateTime(TimeZone.currentSystemDefault())
                                        dateTime.format(
                                            LocalDateTime.Format {
                                                day()
                                                char(' ')
                                                monthName(MonthNames.ENGLISH_ABBREVIATED)
                                                char(' ')
                                                year()
                                                char(' ')
                                                hour()
                                                char(':')
                                                minute()
                                                char(':')
                                                second()
                                            },
                                        )
                                    } catch (e: Exception) {
                                        stringResource(Res.string.unknown)
                                    }
                                } ?: stringResource(Res.string.unknown)

                            val updateMessage =
                                runBlocking {
                                    getString(
                                        Res.string.update_message,
                                        response.tagName,
                                        formatted,
                                    )
                                }
                            Column(
                                Modifier
                                    .heightIn(
                                        max = 400.dp,
                                    ).verticalScroll(
                                        rememberScrollState(),
                                    ),
                            ) {
                                Text(
                                    text = updateMessage,
                                    style = LocalAppTypography.current.labelMedium,
                                    modifier =
                                        Modifier.padding(
                                            vertical = 8.dp,
                                        ),
                                )
                                Markdown(
                                    response.body.orEmpty().replace("\r\n", "\n").replace("\r", "\n"),
                                    typography =
                                        markdownTypography(
                                            h1 = LocalAppTypography.current.labelLarge,
                                            h2 = LocalAppTypography.current.labelMedium,
                                            h3 = LocalAppTypography.current.labelSmall,
                                            text = LocalAppTypography.current.bodySmall,
                                            bullet = LocalAppTypography.current.bodySmall,
                                            paragraph = LocalAppTypography.current.bodySmall,
                                            textLink =
                                                TextLinkStyles(
                                                    SpanStyle(
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Normal,
                                                        fontFamily = fontFamily(),
                                                        textDecoration = TextDecoration.Underline,
                                                    ),
                                                ),
                                        ),
                                )
                            }
                        },
                    )
                }

                if (apkPickerAssets != null) {
                    val assets = apkPickerAssets!!
                    AlertDialog(
                        onDismissRequest = { apkPickerAssets = null },
                        confirmButton = {},
                        dismissButton = {
                            TextButton(onClick = { apkPickerAssets = null }) {
                                Text(
                                    stringResource(Res.string.cancel),
                                    style = LocalAppTypography.current.bodySmall,
                                )
                            }
                        },
                        title = {
                            Text(
                                stringResource(Res.string.update_available),
                                style = LocalAppTypography.current.labelSmall,
                            )
                        },
                        text = {
                            Column {
                                assets.forEach { asset ->
                                    TextButton(
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = {
                                            val response = updateData
                                            apkPickerAssets = null
                                            shouldShowUpdateDialog = false
                                            viewModel.showedUpdateDialog = false
                                            if (response != null) {
                                                installUpdate(asset.downloadUrl, response.tagName)
                                            }
                                        },
                                    ) {
                                        val sizeMb = asset.sizeBytes?.let { it / 1024.0 / 1024.0 }
                                        Text(
                                            if (sizeMb != null) "${asset.name} (%.1f MB)".format(sizeMb) else asset.name,
                                            style = LocalAppTypography.current.bodySmall,
                                        )
                                    }
                                }
                            }
                        },
                    )
                }

                AppBanners()

                if (shouldShowCafecitoDialog) {
                    AlertDialog(
                        onDismissRequest = { shouldShowCafecitoDialog = false },
                        properties = DialogProperties(
                            dismissOnBackPress = true,
                            dismissOnClickOutside = true,
                        ),
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    shouldShowCafecitoDialog = false
                                    openUrl("https://www.patreon.com/Wavora")
                                },
                            ) {
                                Text(
                                    "💜 " + stringResource(Res.string.support_wavora_button),
                                    style = LocalAppTypography.current.bodySmall.copy(
                                        color = Color(0xFFA259FF),
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { shouldShowCafecitoDialog = false }) {
                                Text(
                                    stringResource(Res.string.later),
                                    style = LocalAppTypography.current.bodySmall.copy(color = Color(0xFF6B6B7A)),
                                )
                            }
                        },
                        title = {
                            Text(
                                stringResource(Res.string.enjoying_wavora),
                                style = LocalAppTypography.current.labelSmall.copy(fontWeight = FontWeight.Bold),
                            )
                        },
                        text = {
                            Column {
                                Text(
                                    stringResource(Res.string.wavora_free_forever_message),
                                    style = LocalAppTypography.current.bodySmall,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    "www.patreon.com/Wavora",
                                    style = LocalAppTypography.current.bodySmall.copy(
                                        color = Color(0xFF00D4FF),
                                        textDecoration = TextDecoration.Underline,
                                    ),
                                )
                            }
                        },
                        containerColor = Color(0xFF12121A),
                    )
                }

                if (showNotificationPermissionDialog) {
                    var doNotShowAgain by remember { mutableStateOf(false) }
                    AlertDialog(
                        onDismissRequest = {
                            viewModel.dismissNotificationPermissionDialog(doNotShowAgain)
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    viewModel.dismissNotificationPermissionDialog(doNotShowAgain)
                                },
                            ) {
                                Text(
                                    stringResource(Res.string.yes),
                                    style = LocalAppTypography.current.bodySmall,
                                )
                            }
                        },
                        title = {
                            Text(
                                stringResource(Res.string.notification),
                                style = LocalAppTypography.current.labelSmall,
                            )
                        },
                        text = {
                            Column {
                                Text(
                                    stringResource(Res.string.this_app_needs_to_access_your_notification),
                                    style = LocalAppTypography.current.bodySmall,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier =
                                        Modifier
                                            .clickable { doNotShowAgain = !doNotShowAgain }
                                            .fillMaxWidth(),
                                ) {
                                    Checkbox(
                                        checked = doNotShowAgain,
                                        onCheckedChange = { doNotShowAgain = it },
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        stringResource(Res.string.do_not_show_again),
                                        style = LocalAppTypography.current.bodySmall,
                                    )
                                }
                            }
                        },
                    )
                }
            },
        )
    }
}