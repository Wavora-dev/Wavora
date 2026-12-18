package com.wavora.app.ui.screen.library

import wavora.composeapp.generated.resources.export_done
import wavora.composeapp.generated.resources.export_failed
import wavora.composeapp.generated.resources.no_duplicates
import wavora.composeapp.generated.resources.duplicates_removed
import com.wavora.domain.repository.SongRepository
import com.wavora.app.expect.ui.rememberTextSaver
import com.wavora.app.playlistimport.playlistToCsv
import com.wavora.app.ui.component.AppMessages
import wavora.composeapp.generated.resources.share_playlist
import wavora.composeapp.generated.resources.share_playlist_text
import wavora.composeapp.generated.resources.share_playlist_cut
import wavora.composeapp.generated.resources.baseline_share_24
import com.wavora.app.playlistimport.PlaylistShare
import com.wavora.app.playlistimport.SharedPlaylist
import com.wavora.app.expect.shareUrl
import com.wavora.domain.repository.LocalPlaylistRepository
import kotlinx.coroutines.flow.first
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.sharp.Sort
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import com.wavora.app.expect.ui.toImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.toBitmap
import com.kmpalette.rememberPaletteState
import com.wavora.common.LOCAL_PLAYLIST_ID
import com.wavora.domain.model.entities.DownloadState
import com.wavora.domain.model.entities.LocalPlaylistEntity
import com.wavora.domain.model.entities.PairSongLocalPlaylist
import com.wavora.domain.model.entities.SongEntity
import com.wavora.domain.utils.FilterState
import com.wavora.domain.utils.toTrack
import com.wavora.logger.Logger
import com.wavora.app.Platform
import com.wavora.app.expect.ui.layerBackdrop
import com.wavora.app.expect.ui.rememberBackdrop
import com.wavora.app.extension.angledGradientBackground
import com.wavora.app.extension.displayNameRes
import com.wavora.app.extension.getColorFromPalette
import com.wavora.app.extension.getScreenSizeInfo
import com.wavora.app.getPlatform
import com.wavora.app.ui.component.CenterLoadingBox
import com.wavora.app.ui.component.DraggableItem
import com.wavora.app.ui.component.EndOfPage
import com.wavora.app.ui.component.LoadingDialog
import com.wavora.app.ui.component.LocalPlaylistBottomSheet
import com.wavora.app.ui.component.NowPlayingBottomSheet
import com.wavora.app.ui.component.LiquidGlassIconButton
import com.wavora.app.ui.component.RippleIconButton
import com.wavora.app.ui.component.liquidGlass
import com.wavora.app.ui.component.SongFullWidthItems
import com.wavora.app.ui.component.SortPlaylistBottomSheet
import com.wavora.app.ui.component.SuggestItems
import com.wavora.app.ui.component.painterPlaylistThumbnail
import com.wavora.app.ui.component.playlistTitleGradient
import com.wavora.app.ui.component.rememberDragDropState
import com.wavora.app.ui.theme.md_theme_dark_background
import com.wavora.app.ui.theme.seed
import com.wavora.app.ui.theme.typo
import com.wavora.app.viewModel.LocalPlaylistUIEvent
import com.wavora.app.viewModel.LocalPlaylistViewModel
import com.wavora.app.viewModel.SharedViewModel
import com.wavora.app.viewModel.UIEvent
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.rememberHazeState
import io.github.alexzhirkevich.compottie.Compottie
import io.github.alexzhirkevich.compottie.LottieCompositionSpec
import io.github.alexzhirkevich.compottie.rememberLottieComposition
import io.github.alexzhirkevich.compottie.rememberLottiePainter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.format
import kotlinx.datetime.format.MonthNames
import kotlinx.datetime.format.char
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import wavora.composeapp.generated.resources.Res
import wavora.composeapp.generated.resources.album_length
import wavora.composeapp.generated.resources.baseline_arrow_back_ios_new_24
import wavora.composeapp.generated.resources.baseline_downloaded
import wavora.composeapp.generated.resources.baseline_more_vert_24
import wavora.composeapp.generated.resources.baseline_pause_circle_24
import wavora.composeapp.generated.resources.baseline_play_circle_24
import wavora.composeapp.generated.resources.baseline_shuffle_24
import wavora.composeapp.generated.resources.baseline_tips_and_updates_24
import wavora.composeapp.generated.resources.cancel
import wavora.composeapp.generated.resources.created_at
import wavora.composeapp.generated.resources.download_button
import wavora.composeapp.generated.resources.downloaded
import wavora.composeapp.generated.resources.download
import wavora.composeapp.generated.resources.downloading
import wavora.composeapp.generated.resources.more
import wavora.composeapp.generated.resources.shuffle
import wavora.composeapp.generated.resources.reload
import wavora.composeapp.generated.resources.sort_by
import wavora.composeapp.generated.resources.suggest
import wavora.composeapp.generated.resources.sync_playlist_warning
import wavora.composeapp.generated.resources.synced_playlist_cannot_change_order
import wavora.composeapp.generated.resources.unsync_playlist_warning
import wavora.composeapp.generated.resources.warning
import wavora.composeapp.generated.resources.yes
import wavora.composeapp.generated.resources.your_playlist
import wavora.composeapp.generated.resources.change_order
import wavora.composeapp.generated.resources.done
import wavora.composeapp.generated.resources.sort_playlist
import com.wavora.app.ui.theme.LocalAppTypography
import com.wavora.app.ui.theme.wavoraBorder
import com.wavora.app.ui.theme.wavoraSecondary
import com.wavora.app.ui.theme.wavoraTextSecondary

// "AI suggestions" accent gradient (blue -> pink), intentionally distinct from the
// wavoraIconGradientBrush violet/cyan brand gradient used for playback -- it's a
// deliberate visual cue that this control triggers an AI action, not a color that
// drifted off-brand. Defined once here instead of being hardcoded twice further down.
private val aiSuggestGradientColors = listOf(Color(0xFF4C82EF), Color(0xFFD96570))

private const val TAG = "LocalPlaylistScreen"

@ExperimentalFoundationApi
@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalCoroutinesApi::class,
    ExperimentalHazeMaterialsApi::class,
)
@Composable
fun LocalPlaylistScreen(
    id: Long,
    sharedViewModel: SharedViewModel = koinInject(),
    viewModel: LocalPlaylistViewModel = koinViewModel(),
    navController: NavController,
) {
    val downloadedString = stringResource(Res.string.downloaded)
    val downloadingString = stringResource(Res.string.downloading)
    val composition by rememberLottieComposition {
        LottieCompositionSpec.JsonString(
            Res.readBytes("files/downloading_animation.json").decodeToString(),
        )
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val aiPainter = painterResource(Res.drawable.baseline_tips_and_updates_24)
    val limit = 1.5f
    // The shimmer/rotation values used to come from rememberInfiniteTransition declared
    // here unconditionally, which keeps both animations running for as long as this screen
    // is composed — even when the AI Suggest button (the only thing that uses them) isn't
    // visible. They're now driven by a single LaunchedEffect gated on shouldShowSuggestButton,
    // declared further below once that flag exists.
    var progressAnimated by remember { mutableFloatStateOf(-limit) }
    var angle by remember { mutableFloatStateOf(0f) }

    val lazyState = rememberLazyListState()
    val firstItemVisible by remember {
        derivedStateOf {
            lazyState.firstVisibleItemIndex == 0
        }
    }
    val downloadState by viewModel.uiState.map { it.downloadState }.collectAsState(
        initial = DownloadState.STATE_NOT_DOWNLOADED,
    )
    var shouldHideTopBar by rememberSaveable { mutableStateOf(false) }
    var shouldShowSuggestions by rememberSaveable { mutableStateOf(false) }
    var shouldShowSuggestButton by rememberSaveable { mutableStateOf(false) }

    // Drives the shimmer (progressAnimated) and rotation (angle) used by the AI Suggest
    // button's icon. Only runs while the button is actually shown — previously this ran
    // continuously via rememberInfiniteTransition for the entire lifetime of the screen.
    LaunchedEffect(shouldShowSuggestButton) {
        if (shouldShowSuggestButton) {
            val frameMs = 16L
            val shimmerPeriodMs = 5000f
            val rotationPeriodMs = 5000f
            var elapsedMs = 0L
            while (isActive) {
                val shimmerPhase = (elapsedMs % (shimmerPeriodMs * 2)) / shimmerPeriodMs
                // Triangle wave across [-limit, limit], matching RepeatMode.Reverse
                progressAnimated =
                    if (shimmerPhase <= 1f) {
                        -limit + shimmerPhase * (2 * limit)
                    } else {
                        limit - (shimmerPhase - 1f) * (2 * limit)
                    }
                angle = (elapsedMs % rotationPeriodMs) / rotationPeriodMs * 360f
                delay(frameMs)
                elapsedMs += frameMs
            }
        } else {
            progressAnimated = -limit
            angle = 0f
        }
    }

    val playingTrack by sharedViewModel.nowPlayingState
        .mapLatest {
            it?.songEntity
        }.collectAsState(initial = null)
    val isPlaying by sharedViewModel.controllerState.map { it.isPlaying }.collectAsState(initial = false)

    val queueData by sharedViewModel.getQueueDataState().collectAsStateWithLifecycle()
    val playingPlaylistId by remember {
        derivedStateOf {
            queueData?.data?.playlistId
        }
    }

    val suggestedTracks by viewModel.uiState.map { it.suggestions?.songs ?: emptyList() }.collectAsState(initial = emptyList())
    val suggestionsLoading by viewModel.loading.collectAsStateWithLifecycle()
    var showSyncAlertDialog by rememberSaveable { mutableStateOf(false) }
    var showUnsyncAlertDialog by rememberSaveable { mutableStateOf(false) }
    var firstTimeGetLocalPlaylist by rememberSaveable {
        mutableStateOf(false)
    }

    var currentItem by remember {
        mutableStateOf<SongEntity?>(null)
    }

    var itemBottomSheetShow by remember {
        mutableStateOf(false)
    }
    var playlistBottomSheetShow by remember {
        mutableStateOf(false)
    }

    var sortBottomSheetShow by remember {
        mutableStateOf(false)
    }

    var changingOrder by remember {
        mutableStateOf(false)
    }

    val trackPagingItems: LazyPagingItems<Pair<SongEntity, PairSongLocalPlaylist>> = viewModel.tracksPagingState.collectAsLazyPagingItems()
    LaunchedEffect(Unit) {
        snapshotFlow {
            trackPagingItems.loadState
        }.collectLatest {
            Logger.d("PlaylistScreen", "loadState: ${trackPagingItems.loadState}")
            viewModel.setLazyTrackPagingItems(trackPagingItems)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            firstTimeGetLocalPlaylist = true
        }
    }

    val onPlaylistItemClick: (videoId: String) -> Unit = { videoId ->
        viewModel.onUIEvent(
            LocalPlaylistUIEvent.ItemClick(
                videoId = videoId,
            ),
        )
    }
    val onItemMoreClick: (videoId: String) -> Unit = { videoId ->
        currentItem = trackPagingItems.itemSnapshotList.findLast { it?.first?.videoId == videoId }?.first
        if (currentItem != null) {
            itemBottomSheetShow = true
        }
    }
    val onPlaylistMoreClick: () -> Unit = {
        playlistBottomSheetShow = true
    }

    LaunchedEffect(key1 = shouldShowSuggestions) {
        if (suggestedTracks.isEmpty() && uiState.syncState != LocalPlaylistEntity.YouTubeSyncState.NotSynced) {
            viewModel.getSuggestions(uiState.id)
        }
    }

    LaunchedEffect(key1 = id) {
        if (id != uiState.id) {
            Logger.w("PlaylistScreen", "new id: $id")
            viewModel.setOffset(0)
            viewModel.removeListSuggestion()
            viewModel.updatePlaylistState(id, true)
            delay(100)
            firstTimeGetLocalPlaylist = true
        }
    }
    LaunchedEffect(key1 = uiState) {
        shouldShowSuggestButton =
            !uiState.ytPlaylistId.isNullOrEmpty() &&
            uiState.syncState == LocalPlaylistEntity.YouTubeSyncState.Synced
    }
    LaunchedEffect(key1 = firstItemVisible) {
        shouldHideTopBar = !firstItemVisible
    }
    val paletteState = rememberPaletteState()
    val hazeState = rememberHazeState(blurEnabled = true)
    var bitmap by remember {
        mutableStateOf<ImageBitmap?>(null)
    }
    // Track which thumbnail we've already extracted a palette from.
    // Prevents palette flash when LazyColumn recycles the header item on scroll —
    // AsyncImage re-mount fires onSuccess again, but we skip the regenerate.
    var paletteGeneratedFor by remember {
        mutableStateOf<String?>(null)
    }
    val currentThumbnail = uiState.thumbnail

    LaunchedEffect(bitmap) {
        val bm = bitmap
        if (bm != null && paletteGeneratedFor != currentThumbnail) {
            paletteState.generate(bm)
            paletteGeneratedFor = currentThumbnail
        }
    }

    LaunchedEffect(Unit) {
        snapshotFlow { paletteState.palette }
            .distinctUntilChanged()
            .collectLatest {
                viewModel.setBrush(listOf(it.getColorFromPalette(), md_theme_dark_background))
            }
    }

    // Apple Music-inspired immersive treatment: gated to mobile portrait so tablets,
    // landscape orientation, and Desktop keep the existing layout.
    val screenInfo = getScreenSizeInfo()
    val isMobilePortrait = getPlatform() == Platform.Android && screenInfo.wDP < screenInfo.hDP
    // Apple Music-style page background. When the playlist has real artwork we pick a vivid
    // swatch from its palette (getColorFromPalette). Many local playlists have NO artwork —
    // AsyncImage shows the title placeholder and onSuccess never fires, so the palette stays
    // null; in that case we fall back to the SAME deterministic title gradient the placeholder
    // draws, so the background still matches the thumbnail. Darkened slightly for readability.
    val mutedPaletteBg =
        run {
            val palette = paletteState.palette
            val base =
                if (palette != null) {
                    palette.getColorFromPalette()
                } else {
                    val titleColors = playlistTitleGradient(uiState.title)
                    if (titleColors.size >= 2) {
                        lerp(titleColors[0], titleColors[1], 0.5f)
                    } else {
                        titleColors.firstOrNull() ?: md_theme_dark_background
                    }
                }
            lerp(base, md_theme_dark_background, 0.3f)
        }

    // Loading dialog
    val showLoadingDialog by viewModel.showLoadingDialog.collectAsStateWithLifecycle()
    if (showLoadingDialog.first) {
        LoadingDialog(
            true,
            showLoadingDialog.second,
        )
    }
    val coroutineScope = rememberCoroutineScope()
    val sharePlaylists = koinInject<LocalPlaylistRepository>()
    val shareHeader = stringResource(Res.string.share_playlist_text, uiState.title)
    val songsRepo = koinInject<SongRepository>()
    val exportedText = stringResource(Res.string.export_done)
    val exportFailed = stringResource(Res.string.export_failed)
    val saveCsv = rememberTextSaver { ok -> AppMessages.text.value = if (ok) exportedText else exportFailed }
    val onExport: () -> Unit = {
        coroutineScope.launch {
            val tracks = sharePlaylists.getLocalPlaylist(uiState.id).first { it.data != null }.data?.tracks.orEmpty()
            if (tracks.isNotEmpty()) {
                val safeName = uiState.title.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifEmpty { "playlist" }
                saveCsv("$safeName.csv", playlistToCsv(tracks, songsRepo))
            }
        }
    }
    val noDuplicates = stringResource(Res.string.no_duplicates)
    val onRemoveDuplicates: () -> Unit = {
        coroutineScope.launch {
            val tracks = sharePlaylists.getLocalPlaylist(uiState.id).first { it.data != null }.data?.tracks.orEmpty()
            val unique = tracks.distinct()
            if (unique.size == tracks.size) {
                AppMessages.text.value = noDuplicates
            } else {
                sharePlaylists.updateLocalPlaylistTracks(unique, uiState.id)
                AppMessages.text.value = getString(Res.string.duplicates_removed, tracks.size - unique.size)
            }
        }
    }
    val onShare: () -> Unit = {
        coroutineScope.launch {
            val tracks = sharePlaylists.getLocalPlaylist(uiState.id).first { it.data != null }.data?.tracks.orEmpty()
            if (tracks.isNotEmpty()) {
                val link = PlaylistShare.link(SharedPlaylist(uiState.title, tracks))
                val cut =
                    if (tracks.size > PlaylistShare.MAX_TRACKS) {
                        " " + getString(Res.string.share_playlist_cut, PlaylistShare.MAX_TRACKS)
                    } else {
                        ""
                    }
                shareUrl(getString(Res.string.share_playlist), "$shareHeader$cut\n$link")
            }
        }
    }
    val dragDropState =
        rememberDragDropState(lazyState) { from, to ->
            coroutineScope.launch {
                Logger.d(TAG, "onMove from $from to $to")
                viewModel.changeLocalPlaylistItemPosition(from - 1, to - 1)
                trackPagingItems.refresh()
            }
        }
    var overscrollJob by remember { mutableStateOf<Job?>(null) }
//    Box {
    LazyColumn(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(if (isMobilePortrait) mutedPaletteBg else Color.Black)
                .hazeSource(hazeState)
                .pointerInput(changingOrder) {
                    if (!changingOrder) return@pointerInput
                    val onDrag: (change: androidx.compose.ui.input.pointer.PointerInputChange, offset: Offset) -> Unit =
                        { change, offset ->
                            Logger.d(TAG, "onDrag $offset")
                            change.consume()
                            dragDropState.onDrag(offset = offset)

                            if (overscrollJob?.isActive != true) {
                                dragDropState
                                    .checkForOverScroll()
                                    .takeIf { it != 0f }
                                    ?.let {
                                        overscrollJob =
                                            coroutineScope.launch {
                                                dragDropState.state.animateScrollBy(
                                                    it * 1.3f,
                                                    tween(easing = FastOutLinearInEasing),
                                                )
                                            }
                                    }
                                    ?: run { overscrollJob?.cancel() }
                            }
                        }
                    val onDragStart: (Offset) -> Unit = { offset ->
                        Logger.d(TAG, "onDragStart $offset")
                        dragDropState.onDragStart(offset)
                    }
                    val onDragEnd: () -> Unit = {
                        Logger.d(TAG, "onDragEnd")
                        dragDropState.onDragInterrupted(true)
                        overscrollJob?.cancel()
                    }
                    val onDragCancel: () -> Unit = {
                        Logger.d(TAG, "onDragCancel")
                        dragDropState.onDragInterrupted()
                        overscrollJob?.cancel()
                    }
                    if (getPlatform() == Platform.Desktop) {
                        // Desktop: normal drag (click-and-drag), no long press needed
                        detectDragGestures(
                            onDrag = onDrag,
                            onDragStart = onDragStart,
                            onDragEnd = onDragEnd,
                            onDragCancel = onDragCancel,
                        )
                    } else {
                        // Android: long press then drag (touch-friendly)
                        detectDragGesturesAfterLongPress(
                            onDrag = onDrag,
                            onDragStart = onDragStart,
                            onDragEnd = onDragEnd,
                            onDragCancel = onDragCancel,
                        )
                    }
                },
        state = lazyState,
    ) {
        item(contentType = "header") {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .wrapContentHeight()
                        .background(Color.Transparent),
            ) {
                if (!isMobilePortrait) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth(),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(260.dp)
                                    .clip(
                                        RoundedCornerShape(8.dp),
                                    ).angledGradientBackground(uiState.colors, 25f),
                        )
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
                    Modifier
                        .background(Color.Transparent),
                ) {
                    if (!isMobilePortrait) {
                        Row(
                            modifier =
                                Modifier
                                    .wrapContentWidth()
                                    .padding(16.dp)
                                    .windowInsetsPadding(WindowInsets.statusBars),
                        ) {
                            RippleIconButton(
                                resId = Res.drawable.baseline_arrow_back_ios_new_24,
                            ) {
                                navController.navigateUp()
                            }
                        }
                    }
                    Column(
                        horizontalAlignment = Alignment.Start,
                    ) {
                        if (isMobilePortrait) {
                            // Apple Music-style: edge-to-edge artwork + liquid glass buttons.
                            // Glass buttons MUST be siblings of the backdrop source (not children)
                            // to avoid render feedback loop / RuntimeShader crash.
                            val artworkBackdrop = rememberBackdrop()
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .height((screenInfo.hDP / 2).dp),
                            ) {
                                // Inner Box — backdrop SOURCE (artwork + overlays only, NO glass)
                                Box(modifier = Modifier.fillMaxSize().layerBackdrop(artworkBackdrop)) {
                                    AsyncImage(
                                        model =
                                            ImageRequest
                                                .Builder(LocalPlatformContext.current)
                                                .data(uiState.thumbnail)
                                                .diskCachePolicy(CachePolicy.ENABLED)
                                                .memoryCachePolicy(CachePolicy.ENABLED)
                                                .diskCacheKey(uiState.thumbnail)
                                                .memoryCacheKey(uiState.thumbnail)
                                                .crossfade(false)
                                                .build(),
                                        placeholder = painterPlaylistThumbnail(uiState.title, style = LocalAppTypography.current.labelMedium, 250.dp to 250.dp),
                                        error = painterPlaylistThumbnail(uiState.title, style = LocalAppTypography.current.labelMedium, 250.dp to 250.dp),
                                        fallback = painterPlaylistThumbnail(uiState.title, style = LocalAppTypography.current.labelMedium, 250.dp to 250.dp),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        onSuccess = {
                                            bitmap = it.result.image.toImageBitmap()
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    Box(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .height(200.dp)
                                                .align(Alignment.BottomCenter)
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(
                                                            Color.Transparent,
                                                            Color.Transparent,
                                                            mutedPaletteBg.copy(alpha = 0.5f),
                                                            mutedPaletteBg,
                                                        ),
                                                    ),
                                                ),
                                    )
                                    Column(
                                        modifier =
                                            Modifier
                                                .align(Alignment.BottomCenter)
                                                .fillMaxWidth()
                                                .padding(horizontal = 20.dp)
                                                .padding(bottom = 16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text(
                                            text = uiState.title,
                                            style = LocalAppTypography.current.titleLarge,
                                            color = Color.White,
                                            maxLines = 2,
                                            textAlign = TextAlign.Center,
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = stringResource(Res.string.your_playlist),
                                            style = LocalAppTypography.current.titleSmall,
                                            color = Color.White,
                                            textAlign = TextAlign.Center,
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text =
                                                stringResource(
                                                    Res.string.created_at,
                                                    uiState.inLibrary?.format(
                                                        LocalDateTime.Format {
                                                            hour()
                                                            char(':')
                                                            minute()
                                                            chars(" - ")
                                                            day()
                                                            char(' ')
                                                            monthName(
                                                                MonthNames.ENGLISH_FULL,
                                                            )
                                                            char(' ')
                                                            year()
                                                        },
                                                    ) ?: "",
                                                ),
                                            style = LocalAppTypography.current.bodyMedium,
                                            color = Color(0xC4FFFFFF),
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                                // Back button + right pill (More only) overlays — liquid glass, siblings of source
                                Row(
                                    modifier =
                                        Modifier
                                            .align(Alignment.TopCenter)
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 4.dp)
                                            .windowInsetsPadding(WindowInsets.statusBars),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    LiquidGlassIconButton(
                                        backdrop = artworkBackdrop,
                                        resId = Res.drawable.baseline_arrow_back_ios_new_24,
                                        modifier =
                                            Modifier
                                            .size(48.dp),
                                    ) {
                                        navController.navigateUp()
                                    }
                                    Spacer(Modifier.weight(1f))
                                    Row(
                                        modifier =
                                            Modifier
                                                .height(48.dp)
                                                .liquidGlass(artworkBackdrop, RoundedCornerShape(24.dp)),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        // AI Suggest — only when synced with YouTube
                                        if (shouldShowSuggestButton) {
                                            IconButton(
                                                onClick = {
                                                    shouldShowSuggestions = !shouldShowSuggestions
                                                },
                                            ) {
                                                Box(
                                                    modifier =
                                                        Modifier
                                                            .size(24.dp)
                                                            .graphicsLayer {
                                                                compositingStrategy = CompositingStrategy.Offscreen
                                                            }.drawWithContent {
                                                                val width = size.width
                                                                val height = size.height
                                                                val offsetDraw = width * progressAnimated
                                                                val brush =
                                                                    Brush.linearGradient(
                                                                        colors = aiSuggestGradientColors,
                                                                        start = Offset(offsetDraw, 0f),
                                                                        end =
                                                                            Offset(
                                                                                offsetDraw + width,
                                                                                height,
                                                                            ),
                                                                    )
                                                                with(aiPainter) {
                                                                    draw(size = Size(width, height))
                                                                }
                                                                drawRect(
                                                                    brush = brush,
                                                                    blendMode = BlendMode.SrcIn,
                                                                )
                                                            },
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = onPlaylistMoreClick,
                                        ) {
                                            Icon(
                                                painter = painterResource(Res.drawable.baseline_more_vert_24),
                                                contentDescription = stringResource(Res.string.more),
                                                tint = Color.White,
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            AsyncImage(
                                model =
                                    ImageRequest
                                        .Builder(LocalPlatformContext.current)
                                        .data(uiState.thumbnail)
                                        .diskCachePolicy(CachePolicy.ENABLED)
                                        .diskCacheKey(uiState.thumbnail)
                                        .crossfade(550)
                                        .build(),
                                placeholder = painterPlaylistThumbnail(uiState.title, style = LocalAppTypography.current.labelMedium, 250.dp to 250.dp),
                                error = painterPlaylistThumbnail(uiState.title, style = LocalAppTypography.current.labelMedium, 250.dp to 250.dp),
                                fallback = painterPlaylistThumbnail(uiState.title, style = LocalAppTypography.current.labelMedium, 250.dp to 250.dp),
                                contentDescription = null,
                                contentScale = ContentScale.FillHeight,
                                onSuccess = {
                                    bitmap = it.result.image.toImageBitmap()
                                },
                                modifier =
                                    Modifier
                                        .height(250.dp)
                                        .wrapContentWidth()
                                        .align(Alignment.CenterHorizontally)
                                        .clip(
                                            RoundedCornerShape(8.dp),
                                        ),
                            )
                        }
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .wrapContentHeight(),
                        ) {
                            Column(Modifier.padding(horizontal = 32.dp)) {
                                if (!isMobilePortrait) {
                                    Spacer(modifier = Modifier.size(25.dp))
                                    Text(
                                        text = uiState.title,
                                        style = LocalAppTypography.current.titleMedium,
                                        color = Color.White,
                                    )
                                    Column(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                    ) {
                                        Text(
                                            text = stringResource(Res.string.your_playlist),
                                            style = LocalAppTypography.current.titleSmall,
                                            color = Color.White,
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text =
                                                stringResource(
                                                    Res.string.created_at,
                                                    uiState.inLibrary?.format(
                                                        LocalDateTime.Format {
                                                            hour()
                                                            char(':')
                                                            minute()
                                                            chars(" - ")
                                                            day()
                                                            char(' ')
                                                            monthName(
                                                                MonthNames.ENGLISH_FULL,
                                                            )
                                                            char(' ')
                                                            year()
                                                        },
                                                    ) ?: "",
                                                ),
                                            style = LocalAppTypography.current.bodyMedium,
                                            color = Color(0xC4FFFFFF),
                                        )
                                    }
                                }
                                if (isMobilePortrait) {
                                    // Apple Music-style action row: [Shuffle][Play pill][Download][Suggest]
                                    // centered cluster. Suggest (AI) only shows when synced with YouTube.
                                    val isThisPlaying =
                                        isPlaying && playingPlaylistId == LOCAL_PLAYLIST_ID + uiState.id
                                    Row(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp),
                                        horizontalArrangement =
                                            Arrangement.spacedBy(
                                                12.dp,
                                                Alignment.CenterHorizontally,
                                            ),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier =
                                                Modifier
                                                    .size(48.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.12f))
                                                    .clickable {
                                                        viewModel.onUIEvent(LocalPlaylistUIEvent.ShuffleClick)
                                                    },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Shuffle,
                                                contentDescription = stringResource(Res.string.shuffle),
                                                tint = Color.White,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                        Box(
                                            modifier =
                                                Modifier
                                                    .height(48.dp)
                                                    .widthIn(min = 110.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White)
                                                    .clickable {
                                                        if (isThisPlaying) {
                                                            sharedViewModel.onUIEvent(UIEvent.PlayPause)
                                                        } else {
                                                            viewModel.onUIEvent(LocalPlaylistUIEvent.PlayClick)
                                                        }
                                                    }.padding(horizontal = 20.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector =
                                                        if (isThisPlaying) {
                                                            Icons.Rounded.Pause
                                                        } else {
                                                            Icons.Rounded.PlayArrow
                                                        },
                                                    contentDescription = null,
                                                    tint = Color.Black,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = if (isThisPlaying) "Pause" else "Play",
                                                    color = Color.Black,
                                                    style = LocalAppTypography.current.labelLarge,
                                                )
                                            }
                                        }
                                        Box(
                                            modifier =
                                                Modifier
                                                    .size(48.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.12f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Crossfade(targetState = downloadState) { state ->
                                                when (state) {
                                                    DownloadState.STATE_DOWNLOADED -> {
                                                        Box(
                                                            modifier =
                                                                Modifier
                                                                    .fillMaxSize()
                                                                    .clickable {
                                                                        viewModel.makeToast(
                                                                            downloadedString,
                                                                        )
                                                                    },
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            Icon(
                                                                painter = painterResource(Res.drawable.baseline_downloaded),
                                                                tint = wavoraSecondary,
                                                                contentDescription = stringResource(Res.string.downloaded),
                                                                modifier = Modifier.size(22.dp),
                                                            )
                                                        }
                                                    }

                                                    DownloadState.STATE_DOWNLOADING -> {
                                                        Box(
                                                            modifier =
                                                                Modifier
                                                                    .fillMaxSize()
                                                                    .clickable {
                                                                        viewModel.makeToast(
                                                                            downloadingString,
                                                                        )
                                                                    },
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            Image(
                                                                painter =
                                                                    rememberLottiePainter(
                                                                        composition = composition,
                                                                        iterations = Compottie.IterateForever,
                                                                    ),
                                                                contentDescription = stringResource(Res.string.downloading),
                                                                modifier = Modifier.size(28.dp),
                                                            )
                                                        }
                                                    }

                                                    else -> {
                                                        Box(
                                                            modifier =
                                                                Modifier
                                                                    .fillMaxSize()
                                                                    .clickable {
                                                                        Logger.w("PlaylistScreen", "downloadState: $downloadState")
                                                                        viewModel.downloadFullPlaylist()
                                                                    },
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            Icon(
                                                                painter = painterResource(Res.drawable.download_button),
                                                                tint = Color.White,
                                                                contentDescription = stringResource(Res.string.download),
                                                                modifier = Modifier.size(22.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier =
                                            Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Crossfade(isPlaying && playingPlaylistId == LOCAL_PLAYLIST_ID + uiState.id) { isThisPlaying ->
                                            if (isThisPlaying) {
                                                RippleIconButton(
                                                    resId = Res.drawable.baseline_pause_circle_24,
                                                    fillMaxSize = true,
                                                    tint = seed,
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    sharedViewModel.onUIEvent(UIEvent.PlayPause)
                                                }
                                            } else {
                                                RippleIconButton(
                                                    resId = Res.drawable.baseline_play_circle_24,
                                                    fillMaxSize = true,
                                                    tint = seed,
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    viewModel.onUIEvent(LocalPlaylistUIEvent.PlayClick)
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.size(5.dp))
                                        Crossfade(targetState = downloadState) {
                                            when (it) {
                                                DownloadState.STATE_DOWNLOADED -> {
                                                    Box(
                                                        modifier =
                                                            Modifier
                                                                .size(36.dp)
                                                                .clip(
                                                                    CircleShape,
                                                                ).clickable {
                                                                    viewModel.makeToast(downloadedString)
                                                                },
                                                    ) {
                                                        Icon(
                                                            painter = painterResource(Res.drawable.baseline_downloaded),
                                                            tint = wavoraSecondary,
                                                            contentDescription = stringResource(Res.string.downloaded),
                                                            modifier =
                                                                Modifier
                                                                    .size(36.dp)
                                                                    .padding(2.dp),
                                                        )
                                                    }
                                                }

                                                DownloadState.STATE_DOWNLOADING -> {
                                                    Box(
                                                        modifier =
                                                            Modifier
                                                                .size(36.dp)
                                                                .clip(
                                                                    CircleShape,
                                                                ).clickable {
                                                                    viewModel.makeToast(downloadingString)
                                                                },
                                                    ) {
                                                        Image(
                                                            painter =
                                                                rememberLottiePainter(
                                                                    composition = composition,
                                                                    iterations = Compottie.IterateForever,
                                                                ),
                                                            contentDescription = stringResource(Res.string.downloading),
                                                            modifier = Modifier.fillMaxSize(),
                                                        )
                                                    }
                                                }

                                                else -> {
                                                    RippleIconButton(
                                                        fillMaxSize = true,
                                                        resId = Res.drawable.download_button,
                                                        modifier = Modifier.size(36.dp),
                                                    ) {
                                                        Logger.w("PlaylistScreen", "downloadState: $downloadState")
                                                        viewModel.downloadFullPlaylist()
                                                    }
                                                }
                                            }
                                        }
                                        Spacer(Modifier.weight(1f))
                                        Spacer(Modifier.size(5.dp))
                                        AnimatedVisibility(visible = shouldShowSuggestButton) {
                                            Box(
                                                modifier =
                                                    Modifier
                                                        .size(36.dp)
                                                        .clip(CircleShape)
                                                        .clickable {
                                                            shouldShowSuggestions = !shouldShowSuggestions
                                                        }.graphicsLayer {
                                                            compositingStrategy =
                                                                CompositingStrategy.Offscreen
                                                        }.drawWithContent {
                                                            val width = size.width
                                                            val height = size.height
                                                            val offsetDraw = width * progressAnimated
                                                            val gradientColors = aiSuggestGradientColors
                                                            val brush =
                                                                Brush.linearGradient(
                                                                    colors = gradientColors,
                                                                    start = Offset(offsetDraw, 0f),
                                                                    end =
                                                                        Offset(
                                                                            offsetDraw + width,
                                                                            height,
                                                                        ),
                                                                )
                                                            // Destination
                                                            with(aiPainter) {
                                                                translate(
                                                                    left = (size.width - width / 1.5f) / 2,
                                                                    top = (size.height - width / 1.5f) / 2,
                                                                ) {
                                                                    draw(
                                                                        size = Size(width / 1.5f, width / 1.5f),
                                                                    )
                                                                }
                                                            }
                                                            // Source
                                                            drawRect(
                                                                brush = brush,
                                                                blendMode = BlendMode.SrcIn,
                                                            )
                                                        },
                                            )
                                        }
                                        RippleIconButton(
                                            modifier =
                                                Modifier.size(36.dp),
                                            resId = Res.drawable.baseline_shuffle_24,
                                            fillMaxSize = true,
                                        ) {
                                            viewModel.onUIEvent(LocalPlaylistUIEvent.ShuffleClick)
                                        }
                                        Spacer(Modifier.size(5.dp))
                                        RippleIconButton(
                                            modifier =
                                                Modifier.size(36.dp),
                                            resId = Res.drawable.baseline_share_24,
                                            fillMaxSize = true,
                                        ) {
                                            onShare()
                                        }
                                        Spacer(Modifier.size(5.dp))
                                        RippleIconButton(
                                            modifier =
                                                Modifier.size(36.dp),
                                            resId = Res.drawable.baseline_more_vert_24,
                                            fillMaxSize = true,
                                        ) {
                                            onPlaylistMoreClick()
                                        }
                                    }
                                }
                                Text(
                                    text =
                                        stringResource(
                                            Res.string.album_length,
                                            (uiState.trackCount).toString(),
                                            "",
                                        ),
                                    color = Color.White,
                                    style = LocalAppTypography.current.bodyMedium,
                                    modifier = Modifier.padding(vertical = 8.dp),
                                )
                                AnimatedVisibility(visible = shouldShowSuggestions) {
                                    Column(
                                        modifier = Modifier.animateContentSize(),
                                    ) {
                                        Spacer(modifier = Modifier.size(8.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text =
                                                    stringResource(
                                                        Res.string.suggest,
                                                    ),
                                                color = Color.White,
                                                modifier =
                                                    Modifier
                                                        .padding(vertical = 8.dp)
                                                        .weight(1f),
                                            )
                                            TextButton(
                                                onClick = { viewModel.reloadSuggestion() },
                                                modifier =
                                                    Modifier
                                                        .padding(horizontal = 8.dp),
                                            ) {
                                                Text(
                                                    text = stringResource(Res.string.reload),
                                                    color = Color.White,
                                                    modifier =
                                                        Modifier.align(
                                                            Alignment.CenterVertically,
                                                        ),
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.size(8.dp))
                                        Crossfade(targetState = suggestionsLoading) {
                                            if (it) {
                                                CenterLoadingBox(
                                                    modifier =
                                                        Modifier
                                                            .fillMaxWidth()
                                                            .height(200.dp)
                                                            .align(Alignment.CenterHorizontally),
                                                )
                                            } else {
                                                Column {
                                                    suggestedTracks.forEachIndexed { index, track ->
                                                        SuggestItems(
                                                            track = track,
                                                            isPlaying = playingTrack?.videoId == track.videoId,
                                                            onAddClickListener = {
                                                                viewModel.addSuggestTrackToListTrack(
                                                                    track,
                                                                )
                                                            },
                                                            onClickListener = {
                                                                viewModel.onUIEvent(LocalPlaylistUIEvent.SuggestionsItemClick(track.videoId))
                                                            },
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.size(12.dp))
                                        HorizontalDivider(
                                            color = wavoraBorder,
                                            thickness = 0.5.dp,
                                        )
                                        Spacer(modifier = Modifier.size(8.dp))
                                    }
                                }
                                Column {
                                    Row(horizontalArrangement = Arrangement.SpaceBetween) {
                                        if (isMobilePortrait) {
                                            // Match the Apple Music action buttons: flat white@12% pill, white content.
                                            Row(
                                                modifier =
                                                    Modifier
                                                        .clip(CircleShape)
                                                        .background(Color.White.copy(alpha = 0.12f))
                                                        .clickable {
                                                            sortBottomSheetShow = true
                                                        }.padding(vertical = 8.dp, horizontal = 14.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Sharp.Sort,
                                                    contentDescription = stringResource(Res.string.sort_playlist),
                                                    tint = Color.White,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                                Spacer(modifier = Modifier.size(6.dp))
                                                Text(
                                                    text =
                                                        stringResource(Res.string.sort_by) + ": " +
                                                            stringResource(
                                                                uiState.filterState.displayNameRes(),
                                                            ),
                                                    style = LocalAppTypography.current.bodySmall,
                                                    color = Color.White,
                                                )
                                            }
                                        } else {
                                            ElevatedButton(
                                                contentPadding = PaddingValues(vertical = 4.dp, horizontal = 8.dp),
                                                modifier =
                                                    Modifier
                                                        .defaultMinSize(minWidth = 1.dp, minHeight = 1.dp),
                                                onClick = {
                                                    sortBottomSheetShow = true
                                                },
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Sharp.Sort,
                                                        contentDescription = stringResource(Res.string.sort_playlist),
                                                        tint = Color.White,
                                                        modifier = Modifier.size(24.dp),
                                                    )
                                                    Spacer(modifier = Modifier.size(4.dp))
                                                    Text(
                                                        text =
                                                            stringResource(Res.string.sort_by) + ": " +
                                                                stringResource(
                                                                    uiState.filterState.displayNameRes(),
                                                                ),
                                                        style = LocalAppTypography.current.bodySmall,
                                                        color = wavoraTextSecondary,
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.weight(1f))
                                        AnimatedVisibility(
                                            visible =
                                                uiState.filterState == FilterState.CustomOrder,
                                            enter = fadeIn(),
                                            exit = fadeOut(),
                                        ) {
                                            TextButton(
                                                onClick = {
                                                    changingOrder = !changingOrder
                                                },
                                            ) {
                                                Text(
                                                    text =
                                                        if (changingOrder) {
                                                            stringResource(Res.string.done)
                                                        } else {
                                                            stringResource(Res.string.change_order)
                                                        },
                                                    style = LocalAppTypography.current.bodySmall,
                                                    color = if (isMobilePortrait) Color.White else wavoraTextSecondary,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        items(count = trackPagingItems.itemCount, key = { index ->
            val item = trackPagingItems[index]
            (item?.first?.videoId ?: "") + "item_$index" + item?.second?.inPlaylist + item?.second?.position
        }) { index ->
            val item = trackPagingItems[index]?.first
            if (item != null) {
                val content = @Composable { mod: Modifier ->
                    if (playingTrack?.videoId == item.videoId && isPlaying) {
                        SongFullWidthItems(
                            isPlaying = true,
                            shouldShowDragHandle = changingOrder,
                            songEntity = item,
                            onMoreClickListener = { onItemMoreClick(it) },
                            onClickListener = {
                                Logger.w("PlaylistScreen", "index: $index")
                                onPlaylistItemClick(it)
                            },
                            onAddToQueue = {
                                sharedViewModel.addListToQueue(
                                    arrayListOf(item.toTrack()),
                                )
                            },
                            modifier = mod,
                        )
                    } else {
                        SongFullWidthItems(
                            isPlaying = false,
                            shouldShowDragHandle = changingOrder,
                            songEntity = item,
                            onMoreClickListener = { onItemMoreClick(it) },
                            onClickListener = {
                                Logger.w("PlaylistScreen", "index: $index")
                                onPlaylistItemClick(it)
                            },
                            onAddToQueue = {
                                sharedViewModel.addListToQueue(
                                    arrayListOf(item.toTrack()),
                                )
                            },
                            modifier = mod,
                        )
                    }
                }
                if (changingOrder) {
                    DraggableItem(
                        dragDropState,
                        index + 1,
                        Modifier.animateItem(),
                    ) {
                        content(Modifier)
                    }
                } else {
                    Column(modifier = Modifier.animateItem()) {
                        content(Modifier)
                        if (isMobilePortrait && index < trackPagingItems.itemCount - 1) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                                thickness = 0.5.dp,
                                color = Color.White.copy(alpha = 0.12f),
                            )
                        }
                    }
                }
            }
        }
        trackPagingItems.apply {
            item {
                AnimatedVisibility(loadState.refresh is LoadState.Loading || loadState.append is LoadState.Loading) {
                    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(modifier = Modifier.height(15.dp))
                        CenterLoadingBox(modifier = Modifier.size(80.dp))
                        Spacer(modifier = Modifier.height(15.dp))
                    }
                }
            }
        }
        item {
            EndOfPage()
        }
    }
    if (itemBottomSheetShow && currentItem != null) {
        val track = currentItem ?: return
        NowPlayingBottomSheet(
            onDelete = { viewModel.deleteItem(uiState.id, track) },
            onDismiss = {
                itemBottomSheetShow = false
                currentItem = null
            },
            navController = navController,
            song = track,
        )
    }
    if (playlistBottomSheetShow) {
        Logger.w("PlaylistScreen", "PlaylistBottomSheet")
        LocalPlaylistBottomSheet(
            isBottomSheetVisible = playlistBottomSheetShow,
            onDismiss = { playlistBottomSheetShow = false },
            title = uiState.title,
            ytPlaylistId = uiState.ytPlaylistId,
            onEditTitle =
                { newTitle ->
                    viewModel.updatePlaylistTitle(newTitle, uiState.id)
                },
            onEditThumbnail =
                { thumbUri ->
                    viewModel.updatePlaylistThumbnail(thumbUri, uiState.id)
                },
            onAddToQueue = {
                viewModel.addAllToQueue()
            },
            onSync = {
                if (uiState.syncState == LocalPlaylistEntity.YouTubeSyncState.Synced) {
                    showUnsyncAlertDialog = true
                } else {
                    showSyncAlertDialog = true
                }
            },
            onUpdatePlaylist = {
                viewModel.updateListTrackSynced(uiState.id)
            },
            onShare = onShare,
            onExport = onExport,
            onRemoveDuplicates = onRemoveDuplicates,
            onDelete = {
                viewModel.deletePlaylist(uiState.id)
                navController.navigateUp()
            },
        )
    }
    if (showSyncAlertDialog) {
        AlertDialog(
            title = { Text(text = stringResource(Res.string.warning)) },
            text = { Text(text = stringResource(Res.string.sync_playlist_warning)) },
            onDismissRequest = { showSyncAlertDialog = false },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.syncPlaylistWithYouTubePlaylist(uiState.id)
                    showSyncAlertDialog = false
                }) {
                    Text(text = stringResource(Res.string.yes))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showSyncAlertDialog = false
                }) {
                    Text(text = stringResource(Res.string.cancel))
                }
            },
        )
    }
    if (showUnsyncAlertDialog) {
        AlertDialog(
            title = { Text(text = stringResource(Res.string.warning)) },
            text = { Text(text = stringResource(Res.string.unsync_playlist_warning)) },
            onDismissRequest = { showUnsyncAlertDialog = false },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.unsyncPlaylistWithYouTubePlaylist(uiState.id)
                    showUnsyncAlertDialog = false
                }) {
                    Text(text = stringResource(Res.string.yes))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showUnsyncAlertDialog = false
                }) {
                    Text(text = stringResource(Res.string.cancel))
                }
            },
        )
    }
    if (sortBottomSheetShow) {
        SortPlaylistBottomSheet(
            selectedState = uiState.filterState,
            onDismiss = { sortBottomSheetShow = false },
            onSortChanged = {
                viewModel.onUIEvent(LocalPlaylistUIEvent.ChangeFilter(it))
                sortBottomSheetShow = false
            },
        )
    }
    AnimatedVisibility(
        visible = shouldHideTopBar,
        enter = fadeIn() + slideInVertically(),
        exit = fadeOut() + slideOutVertically(),
    ) {
        TopAppBar(
            windowInsets =
                TopAppBarDefaults.windowInsets.exclude(
                    TopAppBarDefaults.windowInsets.only(WindowInsetsSides.Start),
                ),
            title = {
                Text(
                    text = uiState.title,
                    style = LocalAppTypography.current.titleMedium,
                )
            },
            navigationIcon = {
                Box(Modifier.padding(horizontal = 5.dp)) {
                    RippleIconButton(
                        Res.drawable.baseline_arrow_back_ios_new_24,
                        Modifier
                            .size(32.dp),
                        true,
                    ) {
                        navController.navigateUp()
                    }
                }
            },
            colors =
                TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                ),
            modifier =
                if (isMobilePortrait) {
                    Modifier.hazeEffect(hazeState) {
                        blurEnabled = true
                        blurRadius = 24.dp
                        backgroundColor = mutedPaletteBg
                        tints = listOf(HazeTint(mutedPaletteBg.copy(alpha = 0.55f)))
                    }
                } else {
                    Modifier.angledGradientBackground(uiState.colors, 90f)
                },
        )
    }
}