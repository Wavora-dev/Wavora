package com.wavora.app.ui.screen.home

import com.wavora.app.ui.component.NotificationBadge
import wavora.composeapp.generated.resources.baseline_more_vert_24
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import wavora.composeapp.generated.resources.donate_heart_24
import wavora.composeapp.generated.resources.support_wavora_tooltip
import com.wavora.app.expect.openUrl
import wavora.composeapp.generated.resources.together
import wavora.composeapp.generated.resources.baseline_people_alt_24
import com.wavora.app.ui.component.TogetherDialog
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.kmpalette.loader.rememberNetworkLoader
import com.kmpalette.rememberDominantColorState
import com.wavora.common.CHART_SUPPORTED_COUNTRY
import com.wavora.common.Config
import com.wavora.domain.model.model.browse.album.Track
import com.wavora.domain.model.model.home.HomeItem
import com.wavora.domain.model.model.home.chart.Chart
import com.wavora.domain.model.model.mood.Mood
import com.wavora.domain.extension.now
import com.wavora.domain.mediaservice.handler.PlaylistType
import com.wavora.domain.mediaservice.handler.QueueData
import com.wavora.domain.utils.toTrack
import com.wavora.logger.Logger
import com.wavora.app.extension.angledGradientBackground
import com.wavora.app.extension.isScrollingUp
import com.wavora.app.extension.rgbFactor
import com.wavora.app.Platform
import com.wavora.app.getPlatform
import com.wavora.app.expect.ui.HorizontalGridScrollBar
import com.wavora.app.expect.ui.HorizontalScrollBar
import com.wavora.app.ui.component.CenterLoadingBox
import com.wavora.app.ui.component.Chip
import com.wavora.app.ui.component.DropdownButton
import com.wavora.app.ui.component.EndOfPage
import com.wavora.app.ui.component.HomeItem
import com.wavora.app.ui.component.SimpleTooltip
import com.wavora.app.ui.component.BlogPromoDialog
import com.wavora.app.ui.component.HomeItemContentPlaylist
import com.wavora.app.ui.component.HomeShimmer
import com.wavora.app.ui.component.ItemArtistChart
import com.wavora.app.ui.component.MoodMomentAndGenreHomeItem
import com.wavora.app.ui.component.OfflineErrorState
import com.wavora.app.ui.component.QuickPicksItem
import com.wavora.app.ui.component.ReviewDialog
import com.wavora.app.ui.component.RippleIconButton
import com.wavora.app.ui.component.ShareSavedLyricsDialog
import com.wavora.app.ui.navigation.destination.home.HomeDestination
import com.wavora.app.ui.navigation.destination.home.MoodDestination
import com.wavora.app.ui.navigation.destination.home.NotificationDestination
import com.wavora.app.ui.navigation.destination.home.LocalMixDestination
import com.wavora.app.ui.navigation.destination.home.RecentlySongsDestination
import com.wavora.app.ui.navigation.destination.home.SettingsDestination
import com.wavora.app.ui.navigation.destination.library.LibraryDynamicPlaylistDestination
import com.wavora.app.ui.navigation.destination.list.ArtistDestination
import com.wavora.app.ui.screen.library.LibraryDynamicPlaylistType
import com.wavora.app.ui.navigation.destination.list.PlaylistDestination
import com.wavora.app.ui.navigation.destination.login.LoginDestination
import com.wavora.app.ui.theme.md_theme_dark_background
import com.wavora.app.ui.theme.typo
import com.wavora.app.ui.theme.white
import com.wavora.app.viewModel.HomeViewModel
import com.wavora.app.viewModel.HomeViewModel.Companion.HOME_PARAMS_COMMUTE
import com.wavora.app.viewModel.HomeViewModel.Companion.HOME_PARAMS_ENERGIZE
import com.wavora.app.viewModel.HomeViewModel.Companion.HOME_PARAMS_FEEL_GOOD
import com.wavora.app.viewModel.HomeViewModel.Companion.HOME_PARAMS_FOCUS
import com.wavora.app.viewModel.HomeViewModel.Companion.HOME_PARAMS_PARTY
import com.wavora.app.viewModel.HomeViewModel.Companion.HOME_PARAMS_RELAX
import com.wavora.app.viewModel.HomeViewModel.Companion.HOME_PARAMS_ROMANCE
import com.wavora.app.viewModel.HomeViewModel.Companion.HOME_PARAMS_SAD
import com.wavora.app.viewModel.HomeViewModel.Companion.HOME_PARAMS_SLEEP
import com.wavora.app.viewModel.HomeViewModel.Companion.HOME_PARAMS_WORKOUT
import com.wavora.app.viewModel.ListState
import com.wavora.app.viewModel.SharedViewModel
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import dev.chrisbanes.haze.rememberHazeState
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.http.Url
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import wavora.composeapp.generated.resources.Res
import wavora.composeapp.generated.resources.all
import wavora.composeapp.generated.resources.app_name
import wavora.composeapp.generated.resources.baseline_edit_24
import wavora.composeapp.generated.resources.baseline_history_24
import wavora.composeapp.generated.resources.baseline_shuffle_24
import wavora.composeapp.generated.resources.local_mix
import wavora.composeapp.generated.resources.notification
import wavora.composeapp.generated.resources.recently
import wavora.composeapp.generated.resources.settings
import wavora.composeapp.generated.resources.baseline_settings_24
import wavora.composeapp.generated.resources.cancel
import wavora.composeapp.generated.resources.choose_genre_chips
import wavora.composeapp.generated.resources.chart
import wavora.composeapp.generated.resources.commute
import wavora.composeapp.generated.resources.do_not_show_again
import wavora.composeapp.generated.resources.energize
import wavora.composeapp.generated.resources.feel_good
import wavora.composeapp.generated.resources.focus
import wavora.composeapp.generated.resources.genre
import wavora.composeapp.generated.resources.go_to_log_in_page
import wavora.composeapp.generated.resources.good_afternoon
import wavora.composeapp.generated.resources.good_evening
import wavora.composeapp.generated.resources.good_morning
import wavora.composeapp.generated.resources.good_night
import wavora.composeapp.generated.resources.holder
import wavora.composeapp.generated.resources.let_s_pick_a_playlist_for_you
import wavora.composeapp.generated.resources.let_s_start_with_a_radio
import wavora.composeapp.generated.resources.log_in_warning
import wavora.composeapp.generated.resources.moods_amp_moment
import wavora.composeapp.generated.resources.outline_notifications_24
import wavora.composeapp.generated.resources.party
import wavora.composeapp.generated.resources.quick_picks
import wavora.composeapp.generated.resources.relax
import wavora.composeapp.generated.resources.romance
import wavora.composeapp.generated.resources.sad
import wavora.composeapp.generated.resources.save
import wavora.composeapp.generated.resources.sleep
import wavora.composeapp.generated.resources.top_artists
import wavora.composeapp.generated.resources.warning
import wavora.composeapp.generated.resources.welcome_back
import wavora.composeapp.generated.resources.what_is_best_choice_today
import wavora.composeapp.generated.resources.workout
import com.wavora.app.ui.theme.LocalAppTypography

// DataStore key for blog-promo one-shot dialog. Bump the suffix (v2, v3, …) to re-promote.
private const val BLOG_PROMO_KEY = "blog_promo_v1_seen"

private val listOfHomeChip =
    listOf(
        Res.string.all,
        Res.string.relax,
        Res.string.sleep,
        Res.string.energize,
        Res.string.sad,
        Res.string.romance,
        Res.string.feel_good,
        Res.string.workout,
        Res.string.party,
        Res.string.commute,
        Res.string.focus,
    )

@OptIn(ExperimentalMaterial3Api::class, ExperimentalHazeMaterialsApi::class)
@ExperimentalFoundationApi
@Composable
fun HomeScreen(
    onScrolling: (onTop: Boolean) -> Unit = {},
    viewModel: HomeViewModel =
        koinViewModel(),
    sharedViewModel: SharedViewModel =
        koinInject(),
    navController: NavController,
) {
    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberLazyListState()
    val isScrollingUp by scrollState.isScrollingUp()
    val accountInfo by viewModel.accountInfo.collectAsStateWithLifecycle()
    val homeData by viewModel.homeItemList.collectAsStateWithLifecycle()
    val newRelease by viewModel.newRelease.collectAsStateWithLifecycle()
    val chart by viewModel.chart.collectAsStateWithLifecycle()
    val moodMomentAndGenre by viewModel.exploreMoodItem.collectAsStateWithLifecycle()
    val chartLoading by viewModel.loadingChart.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    var accountShow by rememberSaveable {
        mutableStateOf(false)
    }
    val regionChart by viewModel.regionCodeChart.collectAsStateWithLifecycle()
    val reloadDestination by sharedViewModel.reloadDestination.collectAsStateWithLifecycle()
    val pullToRefreshState = rememberPullToRefreshState()
    var isRefreshing by remember { mutableStateOf(false) }
    val chipListState = rememberLazyListState()
    val params by viewModel.params.collectAsStateWithLifecycle()
    val visibleGenreChipTitles by viewModel.visibleGenreChipTitles.collectAsStateWithLifecycle()
    var showGenreChipEditor by remember { mutableStateOf(false) }
    val homeListState by viewModel.homeListState.collectAsStateWithLifecycle()
    val continuation by viewModel.continuation.collectAsStateWithLifecycle()

    val shouldShowLogInAlert by viewModel.showLogInAlert.collectAsStateWithLifecycle()

    val openAppTime by sharedViewModel.openAppTime.collectAsStateWithLifecycle()
    val shareLyricsPermissions by sharedViewModel.shareSavedLyrics.collectAsStateWithLifecycle()

    var topHeaderColor by remember {
        mutableStateOf(md_theme_dark_background)
    }
    val animatedColor by animateColorAsState(topHeaderColor, tween(500))
    val mainHomeThumbnail by viewModel.mainHomeThumbnail.collectAsStateWithLifecycle()
    val httpClient = remember { HttpClient(CIO) }
    val networkLoader = rememberNetworkLoader(httpClient)
    val dominantColorState =
        rememberDominantColorState(
            defaultColor = md_theme_dark_background,
            defaultOnColor = md_theme_dark_background,
            loader = networkLoader,
        )

    LaunchedEffect(mainHomeThumbnail) {
        mainHomeThumbnail?.let {
            dominantColorState.updateFrom(Url(it))
        }
    }

    LaunchedEffect(dominantColorState) {
        snapshotFlow { dominantColorState.color }.collect {
            topHeaderColor = it.rgbFactor(0.3f)
        }
    }

    var showReviewDialog by rememberSaveable {
        mutableStateOf(false)
    }
    var showRequestShareLyricsPermissions by rememberSaveable {
        mutableStateOf(false)
    }
    var showBlogPromoDialog by rememberSaveable {
        mutableStateOf(false)
    }

    var topAppBarHeightPx by rememberSaveable {
        mutableIntStateOf(0)
    }

    val hazeState =
        rememberHazeState(
            blurEnabled = true,
        )

    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.firstVisibleItemIndex }
            .collect {
                if (it <= 1) {
                    onScrolling.invoke(true)
                } else {
                    onScrolling.invoke(isScrollingUp)
                }
            }
    }

    val onRefresh: () -> Unit = {
        isRefreshing = true
        viewModel.getHomeItemList(params)
        Logger.w("HomeScreen", "onRefresh")
    }
    LaunchedEffect(key1 = reloadDestination) {
        if (reloadDestination == HomeDestination::class) {
            if (scrollState.firstVisibleItemIndex > 1) {
                Logger.w("HomeScreen", "scrollState.firstVisibleItemIndex: ${scrollState.firstVisibleItemIndex}")
                scrollState.animateScrollToItem(0)
                sharedViewModel.reloadDestinationDone()
            } else {
                Logger.w("HomeScreen", "scrollState.firstVisibleItemIndex: ${scrollState.firstVisibleItemIndex}")
                onRefresh.invoke()
            }
        }
    }
    LaunchedEffect(key1 = loading) {
        if (!loading) {
            isRefreshing = false
            sharedViewModel.reloadDestinationDone()
            coroutineScope.launch {
                pullToRefreshState.animateToHidden()
            }
        }
    }
    LaunchedEffect(key1 = homeData) {
        accountShow = homeData.find { it.subtitle == accountInfo?.first } == null
    }
    LaunchedEffect(openAppTime, shareLyricsPermissions) {
        Logger.w("HomeScreen", "openAppTime: $openAppTime, shareLyricsPermissions: $shareLyricsPermissions")
        if (openAppTime >= 10 && openAppTime % 10 == 0 && openAppTime <= 50 &&
            sharedViewModel.getString("review_done") != "true"
        ) {
            showReviewDialog = true
        } else if ((openAppTime == 2 || openAppTime % 15 == 0) && openAppTime <= 60 && !shareLyricsPermissions) {
            showRequestShareLyricsPermissions = true
        } else if (openAppTime == 5) {
            // Blog promo: one-shot after 5 app opens, bump key suffix to re-promote later
            if (sharedViewModel.getString(BLOG_PROMO_KEY) != "true") {
                showBlogPromoDialog = true
            }
        } else {
            showReviewDialog = false
            showRequestShareLyricsPermissions = false
        }
    }

    val shouldStartPaginate =
        remember {
            derivedStateOf {
                homeListState != ListState.PAGINATION_EXHAUST &&
                    (
                        scrollState.layoutInfo.visibleItemsInfo
                            .lastOrNull()
                            ?.index ?: -9
                    ) >= (scrollState.layoutInfo.totalItemsCount - 1)
            }
        }

    LaunchedEffect(key1 = shouldStartPaginate.value) {
        Logger.d("HomeScreen", "shouldStartPaginate: ${shouldStartPaginate.value}")
        Logger.d("HomeScreen", "homeListState: $homeListState")
        Logger.d("HomeScreen", "Continuation: $continuation")
        if (shouldStartPaginate.value && homeListState == ListState.IDLE) {
            viewModel.getContinueHomeItem(
                continuation,
            )
        }
    }

//    if (shouldShowGetDataSyncIdBottomSheet) {
//        GetDataSyncIdBottomSheet(
//            cookie = youTubeCookie,
//            onDismissRequest = {
//                shouldShowGetDataSyncIdBottomSheet = false
//            },
//        )
//    }

    if (showReviewDialog) {
        ReviewDialog(
            onDismissRequest = {
                sharedViewModel.onDoneReview(
                    isDismissOnly = true,
                )
                showReviewDialog = false
            },
            onDoneReview = {
                sharedViewModel.onDoneReview(
                    isDismissOnly = false,
                )
                showReviewDialog = false
            },
        )
    }

    if (showBlogPromoDialog) {
        BlogPromoDialog(
            onDismissRequest = {
                coroutineScope.launch { sharedViewModel.putString(BLOG_PROMO_KEY, "true") }
                showBlogPromoDialog = false
            },
            onVisitBlog = {
                coroutineScope.launch { sharedViewModel.putString(BLOG_PROMO_KEY, "true") }
                showBlogPromoDialog = false
            },
        )
    }

    if (showRequestShareLyricsPermissions) {
        ShareSavedLyricsDialog(
            onDismissRequest = {
                showRequestShareLyricsPermissions = false
                sharedViewModel.onDoneReview(
                    isDismissOnly = true,
                )
            },
            onConfirm = { contributor ->
                sharedViewModel.onDoneRequestingShareLyrics(
                    contributor,
                )
            },
        )
    }

    if (shouldShowLogInAlert) {
        var doNotShowAgain by rememberSaveable {
            mutableStateOf(false)
        }
        AlertDialog(
            title = {
                Text(stringResource(Res.string.warning))
            },
            text = {
                Column {
                    Text(text = stringResource(Res.string.log_in_warning))
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier =
                            Modifier
                                .clickable {
                                    doNotShowAgain = !doNotShowAgain
                                }.fillMaxWidth(),
                    ) {
                        Checkbox(
                            checked = doNotShowAgain,
                            onCheckedChange = {
                                doNotShowAgain = it
                            },
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(stringResource(Res.string.do_not_show_again))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.doneShowLogInAlert(doNotShowAgain)
                    navController.navigate(LoginDestination)
                }) {
                    Text(stringResource(Res.string.go_to_log_in_page))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.doneShowLogInAlert(doNotShowAgain)
                }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
            onDismissRequest = {
                viewModel.doneShowLogInAlert()
            },
        )
    }

    Box {
        PullToRefreshBox(
            modifier =
                Modifier
                    .hazeSource(hazeState),
            state = pullToRefreshState,
            onRefresh = onRefresh,
            isRefreshing = isRefreshing,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullToRefreshState,
                    isRefreshing = isRefreshing,
                    modifier =
                        Modifier
                            .align(Alignment.TopCenter)
                            .padding(
                                top =
                                    with(LocalDensity.current) {
                                        topAppBarHeightPx.toDp()
                                    },
                            ),
                    containerColor = PullToRefreshDefaults.indicatorContainerColor,
                    color = PullToRefreshDefaults.indicatorColor,
                    maxDistance = PullToRefreshDefaults.PositionalThreshold,
                )
            },
        ) {
            Crossfade(targetState = loading, label = "Home Shimmer") { loading ->
                if (!loading) {
                    if (homeData.isEmpty()) {
                        OfflineErrorState(
                            onRetry = onRefresh,
                            onOpenLocalMix = { navController.navigate(LocalMixDestination) },
                            onOpenDownloaded = {
                                navController.navigate(
                                    LibraryDynamicPlaylistDestination(
                                        type = LibraryDynamicPlaylistType.Downloaded.toStringParams(),
                                    ),
                                )
                            },
                        )
                        return@Crossfade
                    }
                    LazyColumn(
                        state = scrollState,
                        verticalArrangement = Arrangement.spacedBy(28.dp),
                    ) {
                        itemsIndexed(homeData, key = { idx, item ->
                            idx.toString() + "_" + item.hashCode().toString()
                        }) { index, item ->
                            Box {
                                if (index == 0) {
                                    Box(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .height(300.dp)
                                                .angledGradientBackground(listOf(animatedColor, md_theme_dark_background), 25f),
                                    ) {
                                        Box(
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .height(180.dp)
                                                    .align(Alignment.BottomCenter)
                                                    .background(
                                                        brush =
                                                            Brush.verticalGradient(
                                                                listOf(
                                                                    Color.Transparent,
                                                                    Color(0x75000000),
                                                                    Color.Black,
                                                                ),
                                                            ),
                                                    ),
                                        )
                                    }
                                }
                                Column(
                                    modifier =
                                        Modifier
                                            .padding(horizontal = 15.dp),
                                ) {
                                    if (index == 0) {
                                        Spacer(
                                            Modifier.height(
                                                with(LocalDensity.current) { topAppBarHeightPx.toDp() },
                                            ),
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    if (index == 0 && accountInfo != null && accountShow) {
                                        AccountLayout(
                                            accountName = accountInfo?.first ?: "",
                                            url = accountInfo?.second ?: "",
                                        )
                                        Spacer(Modifier.height(8.dp))
                                    }
                                    if (item.title == stringResource(Res.string.quick_picks)) {
                                        AnimatedVisibility(
                                            visible =
                                                homeData.find {
                                                    it.title ==
                                                        stringResource(
                                                            Res.string.quick_picks,
                                                        )
                                                } != null,
                                        ) {
                                            QuickPicks(
                                                homeItem =
                                                    (
                                                        homeData.find {
                                                            it.title ==
                                                                stringResource(
                                                                    Res.string.quick_picks,
                                                                )
                                                        } ?: return@AnimatedVisibility
                                                    ).let { content ->
                                                        content.copy(
                                                            contents =
                                                                content.contents.mapNotNull { ct ->
                                                                    ct?.copy(
                                                                        artists =
                                                                            ct.artists?.let { art ->
                                                                                if (art.size > 1) {
                                                                                    art.dropLast(1)
                                                                                } else {
                                                                                    art
                                                                                }
                                                                            },
                                                                    )
                                                                },
                                                        )
                                                    },
                                                viewModel = viewModel,
                                            )
                                        }
                                    } else {
                                        HomeItem(
                                            navController = navController,
                                            data = item,
                                        )
                                    }
                                }
                            }
                        }
                        item {
                            AnimatedVisibility(
                                homeListState == ListState.PAGINATING,
                                enter = expandVertically() + expandVertically(),
                                exit = fadeOut() + shrinkVertically(),
                            ) {
                                CenterLoadingBox(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .height(200.dp),
                                )
                            }
                        }
                        if (homeListState == ListState.PAGINATION_EXHAUST) {
                            items(newRelease, key = { it.title + (it.channelId ?: it.hashCode().toString()) }) {
                                AnimatedVisibility(
                                    visible = newRelease.isNotEmpty(),
                                ) {
                                    Box(
                                        modifier =
                                            Modifier
                                                .padding(horizontal = 15.dp),
                                    ) {
                                        HomeItem(
                                            navController = navController,
                                            data = it,
                                        )
                                    }
                                }
                            }
                            item {
                                AnimatedVisibility(
                                    visible = moodMomentAndGenre != null,
                                ) {
                                    Box(
                                        modifier =
                                            Modifier
                                                .padding(horizontal = 15.dp),
                                    ) {
                                        moodMomentAndGenre?.let {
                                            MoodMomentAndGenre(
                                                mood = it,
                                                navController = navController,
                                            )
                                        }
                                    }
                                }
                            }
                            item {
                                Column(
                                    Modifier
                                        .padding(vertical = 10.dp)
                                        .padding(horizontal = 15.dp),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    ChartTitle()
                                    Spacer(modifier = Modifier.height(5.dp))
                                    Crossfade(targetState = regionChart) {
                                        Logger.w("HomeScreen", "regionChart: $it")
                                        if (it != null) {
                                            DropdownButton(
                                                items = CHART_SUPPORTED_COUNTRY.itemsData.toList(),
                                                defaultSelected =
                                                    CHART_SUPPORTED_COUNTRY.itemsData.getOrNull(
                                                        CHART_SUPPORTED_COUNTRY.items.indexOf(it),
                                                    )
                                                        ?: CHART_SUPPORTED_COUNTRY.itemsData[1],
                                            ) {
                                                viewModel.exploreChart(
                                                    CHART_SUPPORTED_COUNTRY.items[
                                                        CHART_SUPPORTED_COUNTRY.itemsData.indexOf(
                                                            it,
                                                        ),
                                                    ],
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(5.dp))
                                    Crossfade(
                                        targetState = chartLoading,
                                        label = "Chart",
                                    ) { loading ->
                                        if (!loading) {
                                            chart?.let {
                                                ChartData(
                                                    chart = it,
                                                    navController = navController,
                                                )
                                            }
                                        } else {
                                            CenterLoadingBox(
                                                modifier =
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .height(400.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            EndOfPage()
                        }
                    }
                } else {
                    Column {
                        Spacer(
                            Modifier.height(
                                with(LocalDensity.current) {
                                    topAppBarHeightPx.toDp()
                                },
                            ),
                        )
                        HomeShimmer()
                    }
                }
            }
        }
        AnimatedContent(
            targetState = scrollState.firstVisibleItemIndex == 0 && scrollState.firstVisibleItemScrollOffset == 0,
            transitionSpec = {
                fadeIn(tween(300)).togetherWith(fadeOut(tween(300)))
            },
        ) { target ->
            Column(
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .then(
                            if (target) {
                                Modifier.background(Color.Transparent)
                            } else {
                                Modifier
                                    .hazeEffect(hazeState, style = HazeMaterials.ultraThin()) {
                                        blurEnabled = true
                                    }
                            },
                        ).onGloballyPositioned { coordinates ->
                            topAppBarHeightPx = coordinates.size.height
                        },
            ) {
                AnimatedVisibility(
                    visible = isScrollingUp,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    HomeTopAppBar(navController)
                }
                AnimatedVisibility(
                    visible = !isScrollingUp,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Spacer(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(
                                    WindowInsets.statusBars,
                                ),
                    )
                }
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    // AUDIT FIX (chips tapando/pisando el lápiz de editar): antes todo
                    // -"Todo" + géneros + lápiz- vivía adentro de un mismo Row con
                    // horizontalScroll. Con muchos chips, el lápiz quedaba empujado
                    // fuera de la pantalla junto con los últimos chips, sin ninguna
                    // señal visual de que había más para scrollear. Ahora el lápiz
                    // vive AFUERA del área scrolleable (siempre visible, a la derecha),
                    // y le agregamos una scrollbar real en Desktop (mismo componente
                    // que ya se usa en otras listas horizontales de la app).
                    Row(
                        modifier = Modifier.padding(horizontal = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LazyRow(
                            state = chipListState,
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            item(key = "all") {
                                // AUDIT FIX (chips de "mood" fijos -> géneros reales): antes esta
                                // fila mostraba Relax/Sleep/Energize/etc - tokens de YouTube Music
                                // hardcodeados a mano, sin relación con géneros musicales. Ahora
                                // muestra géneros REALES de la cuenta (mismos datos que ya se
                                // usaban más abajo para "Moods & moments"), con una selección por
                                // defecto de 10 + "Todo", editable por el usuario con el lápiz del
                                // final. Nunca se inventa un género que la cuenta no tenga.
                                Chip(
                                    isAnimated = loading,
                                    isSelected = params == null,
                                    text = stringResource(Res.string.all),
                                ) {
                                    viewModel.setParams(null)
                                }
                            }
                            val allGenres = moodMomentAndGenre?.genres ?: emptyList()
                            val visibleGenres = allGenres.filter { it.title in (visibleGenreChipTitles ?: emptyList()) }
                            items(visibleGenres, key = { it.title }) { genre ->
                                // AUDIT FIX (chips de género mostrando siempre lo mismo que "Todo"):
                                // el click llamaba a viewModel.setParams(genre.params), que recarga
                                // el feed de Home vía browseId="FEmusic_home" - PERO el params de un
                                // género real es para OTRO browseId completamente distinto
                                // ("FEmusic_moods_and_genres_category", el mismo que ya usa
                                // MoodViewModel.getMood() / la sección "Genre" de más abajo en este
                                // mismo Home). Contra el browseId equivocado, el filtro no hace nada
                                // real - por eso siempre se veía igual que "Todo". Reusamos la
                                // navegación que YA funciona para género/mood en el resto del Home
                                // (MoodDestination) en vez de intentar filtrar el feed principal.
                                Chip(
                                    isAnimated = loading,
                                    isSelected = false,
                                    text = genre.title,
                                ) {
                                    navController.navigate(MoodDestination(genre.params))
                                }
                            }
                        }
                        if ((moodMomentAndGenre?.genres ?: emptyList()).isNotEmpty()) {
                            RippleIconButton(
                                resId = Res.drawable.baseline_edit_24,
                                modifier = Modifier.padding(start = 4.dp).size(32.dp),
                            ) {
                                showGenreChipEditor = true
                            }
                        }
                    }
                    if (getPlatform() == Platform.Desktop) {
                        HorizontalScrollBar(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp),
                            scrollState = chipListState,
                        )
                    }
                }
            }
        }
    }

    if (showGenreChipEditor) {
        val allGenres = moodMomentAndGenre?.genres ?: emptyList()
        var selection by remember(visibleGenreChipTitles) { mutableStateOf((visibleGenreChipTitles ?: emptyList()).toSet()) }
        AlertDialog(
            onDismissRequest = { showGenreChipEditor = false },
            title = { Text(stringResource(Res.string.choose_genre_chips)) },
            text = {
                androidx.compose.foundation.lazy.LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                    items(allGenres, key = { it.title }) { genre ->
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selection =
                                            if (genre.title in selection) selection - genre.title else selection + genre.title
                                    }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = genre.title in selection,
                                onCheckedChange = { checked ->
                                    selection = if (checked) selection + genre.title else selection - genre.title
                                },
                            )
                            Text(genre.title, style = LocalAppTypography.current.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setVisibleGenreChips(selection.toList())
                    showGenreChipEditor = false
                }) {
                    Text(stringResource(Res.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showGenreChipEditor = false }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeTopAppBar(navController: NavController) {
    // Recompute every hour so the greeting stays current if the app is left open.
    var hour by remember { mutableIntStateOf(now().time.hour) }
    LaunchedEffect(Unit) {
        while (true) {
            val currentHour = now().time.hour
            hour = currentHour
            // Sleep until the start of the next hour
            val minutesLeft = 60 - now().time.minute
            kotlinx.coroutines.delay(minutesLeft * 60 * 1000L)
        }
    }
    TopAppBar(
        windowInsets =
            TopAppBarDefaults.windowInsets.exclude(
                TopAppBarDefaults.windowInsets.only(WindowInsetsSides.Start),
            ),
        title = {
            Column {
                Text(
                    text = stringResource(Res.string.app_name),
                    style = LocalAppTypography.current.titleMedium,
                    color = Color.White,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                Text(
                    text =
                        when (hour) {
                            in 6..12 -> {
                                stringResource(Res.string.good_morning)
                            }

                            in 13..17 -> {
                                stringResource(Res.string.good_afternoon)
                            }

                            in 18..23 -> {
                                stringResource(Res.string.good_evening)
                            }

                            else -> {
                                stringResource(Res.string.good_night)
                            }
                        },
                    style = LocalAppTypography.current.bodySmall,
                )
            }
        },
        actions = {
            SimpleTooltip(text = stringResource(Res.string.support_wavora_tooltip)) {
                RippleIconButton(resId = Res.drawable.donate_heart_24) {
                    openUrl("https://www.patreon.com/Wavora")
                }
            }
            var showTogether by rememberSaveable { mutableStateOf(false) }
            SimpleTooltip(text = stringResource(Res.string.together)) {
                RippleIconButton(resId = Res.drawable.baseline_people_alt_24) {
                    showTogether = true
                }
            }
            if (showTogether) TogetherDialog { showTogether = false }
            SimpleTooltip(text = stringResource(Res.string.notification)) {
                Box {
                    RippleIconButton(resId = Res.drawable.outline_notifications_24) {
                        navController.navigate(NotificationDestination)
                    }
                    NotificationBadge(Modifier.align(Alignment.TopEnd))
                }
            }
            Box {
                var showMenu by remember { mutableStateOf(false) }
                RippleIconButton(resId = Res.drawable.baseline_more_vert_24) { showMenu = true }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    listOf(
                        Res.string.recently to RecentlySongsDestination,
                        Res.string.local_mix to LocalMixDestination,
                        Res.string.settings to SettingsDestination,
                    ).forEach { (label, destination) ->
                        DropdownMenuItem(
                            text = { Text(stringResource(label)) },
                            onClick = {
                                showMenu = false
                                navController.navigate(destination)
                            },
                        )
                    }
                }
            }
        },
        colors =
            TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
            ),
    )
}

@Composable
fun AccountLayout(
    accountName: String,
    url: String,
) {
    Column {
        Text(
            text = stringResource(Res.string.welcome_back),
            style = LocalAppTypography.current.bodyMedium,
            color = Color.White,
            modifier = Modifier.padding(bottom = 3.dp),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 5.dp),
        ) {
            AsyncImage(
                model =
                    ImageRequest
                        .Builder(LocalPlatformContext.current)
                        .data(url)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .diskCacheKey(url)
                        .crossfade(true)
                        .build(),
                placeholder = painterResource(Res.drawable.holder),
                error = painterResource(Res.drawable.holder),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .size(40.dp)
                        .clip(
                            CircleShape,
                        ),
            )
            Text(
                text = accountName,
                style = LocalAppTypography.current.headlineMedium,
                color = Color.White,
                modifier =
                    Modifier
                        .padding(start = 8.dp),
            )
        }
    }
}

@ExperimentalFoundationApi
@Composable
fun QuickPicks(
    homeItem: HomeItem,
    viewModel: HomeViewModel = koinViewModel(),
) {
    val lazyListState = rememberLazyGridState()
    val snapperFlingBehavior = rememberSnapFlingBehavior(SnapLayoutInfoProvider(lazyGridState = lazyListState, snapPosition = SnapPosition.Start))
    val density = LocalDensity.current
    var widthDp by remember {
        mutableStateOf(0.dp)
    }
    Column(
        Modifier
            .padding(vertical = 8.dp)
            .onGloballyPositioned { coordinates ->
                with(density) {
                    widthDp = (coordinates.size.width).toDp()
                }
            },
    ) {
        Text(
            text = stringResource(Res.string.let_s_start_with_a_radio),
            style = LocalAppTypography.current.bodySmall,
        )
        Text(
            text = stringResource(Res.string.quick_picks),
            style = LocalAppTypography.current.headlineMedium,
            color = Color.White,
            maxLines = 1,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp),
        )
        LazyHorizontalGrid(
            rows = GridCells.Fixed(4),
            modifier = Modifier.height(256.dp),
            state = lazyListState,
            flingBehavior = snapperFlingBehavior,
        ) {
            items(homeItem.contents, key = { it?.videoId?.takeIf { v -> v.isNotEmpty() } ?: it?.browseId?.takeIf { b -> b.isNotEmpty() } ?: it.hashCode() }) {
                if (it != null) {
                    QuickPicksItem(
                        onClick = {
                            val firstQueue: Track = it.toTrack()
                            viewModel.setQueueData(
                                QueueData.Data(
                                    listTracks = arrayListOf(firstQueue),
                                    firstPlayedTrack = firstQueue,
                                    playlistId = "RDAMVM${it.videoId}",
                                    playlistName = "\"${it.title}\" Radio",
                                    playlistType = PlaylistType.RADIO,
                                    continuation = null,
                                ),
                            )
                            viewModel.loadMediaItem(
                                firstQueue,
                                type = Config.SONG_CLICK,
                            )
                        },
                        data = it,
                        widthDp = widthDp,
                    )
                }
            }
        }
        // AUDIT FIX (Home - "Selecciones rápidas" sin forma de scrollear en
        // Desktop): LazyHorizontalGrid no responde a la rueda del mouse por
        // default (solo a drag/touch), y esta lista nunca tuvo scrollbar -
        // en Desktop no había ninguna forma obvia de llegar al resto del
        // contenido. Mismo componente que ya usan los chips de género.
        HorizontalGridScrollBar(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            scrollState = lazyListState,
        )
    }
}

@Composable
fun MoodMomentAndGenre(
    mood: Mood,
    navController: NavController,
) {
    val lazyListState1 = rememberLazyGridState()
    val snapperFlingBehavior1 = rememberSnapFlingBehavior(SnapLayoutInfoProvider(lazyGridState = lazyListState1))

    val lazyListState2 = rememberLazyGridState()
    val snapperFlingBehavior2 = rememberSnapFlingBehavior(SnapLayoutInfoProvider(lazyGridState = lazyListState2))

    Column(
        Modifier
            .padding(vertical = 8.dp),
    ) {
        Text(
            text = stringResource(Res.string.let_s_pick_a_playlist_for_you),
            style = LocalAppTypography.current.bodyMedium,
        )
        Text(
            text = stringResource(Res.string.moods_amp_moment),
            style = LocalAppTypography.current.headlineMedium,
            color = white,
            maxLines = 1,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp),
        )
        LazyHorizontalGrid(
            rows = GridCells.Fixed(3),
            modifier = Modifier.height(210.dp),
            state = lazyListState1,
            flingBehavior = snapperFlingBehavior1,
        ) {
            items(mood.moodsMoments, key = { it.title + it.params }) {
                MoodMomentAndGenreHomeItem(title = it.title) {
                    navController.navigate(
                        MoodDestination(
                            it.params,
                        ),
                    )
                }
            }
        }
        // AUDIT FIX (Home - "Moods & moment" y "Genre" sin forma de
        // scrollear en Desktop): mismo problema y mismo fix que en
        // QuickPicks de arriba - LazyHorizontalGrid no responde a la rueda
        // del mouse, y estas dos filas nunca tuvieron scrollbar.
        HorizontalGridScrollBar(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            scrollState = lazyListState1,
        )
        Text(
            text = stringResource(Res.string.genre),
            style = LocalAppTypography.current.headlineMedium,
            maxLines = 1,
            color = white,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp),
        )
        LazyHorizontalGrid(
            rows = GridCells.Fixed(3),
            modifier = Modifier.height(210.dp),
            state = lazyListState2,
            flingBehavior = snapperFlingBehavior2,
        ) {
            items(mood.genres, key = { it.title + it.params }) {
                MoodMomentAndGenreHomeItem(title = it.title) {
                    navController.navigate(
                        MoodDestination(
                            it.params,
                        ),
                    )
                }
            }
        }
        HorizontalGridScrollBar(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            scrollState = lazyListState2,
        )
    }
}

@Composable
fun ChartTitle() {
    Column {
        Text(
            text = stringResource(Res.string.what_is_best_choice_today),
            style = LocalAppTypography.current.bodyMedium,
        )
        Text(
            text = stringResource(Res.string.chart),
            style = LocalAppTypography.current.headlineMedium,
            color = white,
            maxLines = 1,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp),
        )
    }
}

@Composable
fun ChartData(
    chart: Chart,
    navController: NavController,
) {
    var gridWidthDp by remember {
        mutableStateOf(0.dp)
    }
    val density = LocalDensity.current

    val lazyListState2 = rememberLazyGridState()
    val snapperFlingBehavior2 = rememberSnapFlingBehavior(SnapLayoutInfoProvider(lazyGridState = lazyListState2))

    Column(
        Modifier.onGloballyPositioned { coordinates ->
            with(density) {
                gridWidthDp = (coordinates.size.width).toDp()
            }
        },
    ) {
        chart.listChartItem.forEach { item ->
            Text(
                text = item.title,
                style = LocalAppTypography.current.headlineMedium,
                color = white,
                maxLines = 1,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
            )
            val lazyListState = rememberLazyListState()
            val snapperFlingBehavior = rememberSnapFlingBehavior(SnapLayoutInfoProvider(lazyListState = lazyListState))
            LazyRow(flingBehavior = snapperFlingBehavior) {
                items(item.playlists.size, key = { index ->
                    val data = item.playlists[index]
                    data.id + data.title + index
                }) {
                    HomeItemContentPlaylist(
                        onClick = {
                            navController.navigate(
                                PlaylistDestination(
                                    playlistId = item.playlists[it].id,
                                    isYourYouTubePlaylist = false,
                                ),
                            )
                        },
                        data = item.playlists[it],
                    )
                }
            }
        }
        Text(
            text = stringResource(Res.string.top_artists),
            style = LocalAppTypography.current.headlineMedium,
            color = white,
            maxLines = 1,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
        )
        LazyHorizontalGrid(
            rows = GridCells.Fixed(3),
            modifier = Modifier.height(240.dp),
            state = lazyListState2,
            flingBehavior = snapperFlingBehavior2,
        ) {
            items(chart.artists.itemArtists.size, key = { index ->
                val item = chart.artists.itemArtists[index]
                item.title + item.browseId + index
            }) {
                val data = chart.artists.itemArtists[it]
                ItemArtistChart(
                    onClick = {
                        navController.navigate(
                            ArtistDestination(
                                channelId = data.browseId,
                            ),
                        )
                    },
                    data = data,
                    widthDp = gridWidthDp,
                )
            }
        }
    }
}