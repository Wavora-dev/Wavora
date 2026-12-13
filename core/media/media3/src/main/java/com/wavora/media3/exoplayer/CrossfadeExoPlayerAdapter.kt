package com.wavora.media3.exoplayer

import android.annotation.SuppressLint
import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.SessionAvailabilityListener
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import com.wavora.domain.model.player.GenericMediaItem
import com.wavora.domain.model.player.GenericPlaybackParameters
import com.wavora.domain.model.player.PlayerConstants
import com.wavora.domain.model.player.PlayerError
import com.wavora.domain.manager.DataStoreManager
import com.wavora.domain.mediaservice.player.MediaPlayerInterface
import com.wavora.domain.mediaservice.player.MediaPlayerListener
import com.wavora.domain.repository.StreamRepository
import com.wavora.logger.Logger
import com.wavora.media3.audio.BiquadFilter
import com.wavora.media3.audio.CrossfadeFilterAudioProcessor
import com.wavora.media3.cast.CastPlayerManager
import com.wavora.media3.exoplayer.CrossfadeExoPlayerAdapter.Companion.SPEED_PITCH_STEP
import com.wavora.media3.service.mediasourcefactory.MergingMediaSourceFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.lastOrNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin

private const val TAG = "CrossfadeExoPlayerAdapter"

/**
 * ExoPlayer implementation of [MediaPlayerInterface] with crossfade support.
 *
 * Architecture mirrors [com.wavora.media_jvm.GstreamerPlayerAdapter]:
 * - Internal playlist management (not ExoPlayer's playlist)
 * - Multi-player instance model: each track gets its own ExoPlayer
 * - Precaching system for smooth transitions
 * - Crossfade with listener swap pattern
 * - [DelegatingForwardingPlayer] for MediaSession integration
 *
 * Key difference from GstreamerPlayerAdapter:
 * - Uses [MergingMediaSourceFactory] + ResolvingDataSource for URL resolution
 *   (instead of manually extracting URLs via StreamRepository)
 * - Each ExoPlayer gets a single [MediaItem] and auto-resolves the stream URL
 */
@SuppressLint("UnsafeOptInUsageError")
@OptIn(UnstableApi::class)
internal class CrossfadeExoPlayerAdapter(
    private val context: Context,
    private val coroutineScope: CoroutineScope,
    private val dataStoreManager: DataStoreManager,
    private val mediaSourceFactory: MergingMediaSourceFactory,
    private val audioAttributes: AudioAttributes,
    private val streamRepository: StreamRepository,
    private val castPlayerManager: CastPlayerManager,
) : MediaPlayerInterface {
    // ========== Internal State Enum (same as GstreamerPlayerAdapter) ==========

    private enum class InternalState {
        IDLE, // No media loaded
        PREPARING, // Loading media
        READY, // Ready to play/paused
        PLAYING, // Currently playing
        PAUSED,
        ENDED, // Playback ended
        ERROR, // Error state
    }

    private fun InternalState.isInReadyState(): Boolean = this == InternalState.READY || this == InternalState.PLAYING || this == InternalState.PAUSED

    // ========== Crossfade Settings (loaded from DataStore) ==========

    init {
        coroutineScope.launch {
            dataStoreManager.crossfadeEnabled.collect { enabled ->
                crossfadeEnabled = (enabled == DataStoreManager.TRUE)
                Logger.d(TAG, "Crossfade enabled: $crossfadeEnabled")
            }
        }
        coroutineScope.launch {
            dataStoreManager.crossfadeDuration.collect { duration ->
                crossfadeDurationMs = duration
                Logger.d(TAG, "Crossfade duration: $crossfadeDurationMs ms")
            }
        }
        coroutineScope.launch {
            dataStoreManager.crossfadeDjMode.collect { enabled ->
                djCrossfadeEnabled = (enabled == DataStoreManager.TRUE)
                Logger.d(TAG, "DJ crossfade mode: $djCrossfadeEnabled")
            }
        }
        coroutineScope.launch {
            dataStoreManager.watchVideoInsteadOfPlayingAudio.collect { value ->
                watchVideoModeEnabled = (value == DataStoreManager.TRUE)
                Logger.d(TAG, "Watch video instead of audio: $watchVideoModeEnabled")
            }
        }
        coroutineScope.launch {
            dataStoreManager.ignoreAudioFocusLoss.collect { value ->
                ignoreAudioFocusLossEnabled = (value == DataStoreManager.TRUE)
                Logger.d(TAG, "Ignore audio focus loss: $ignoreAudioFocusLossEnabled")
                // Re-aplicar en caliente sobre el player activo: no hace falta
                // reiniciar la reproducción para que el toggle tenga efecto, ni
                // esperar a que arranque la próxima canción.
                currentPlayer?.setAudioAttributes(audioAttributes, !ignoreAudioFocusLossEnabled)
            }
        }
        coroutineScope.launch {
            castPlayerManager.castPlayerFlow.collect { cast ->
                cast?.setSessionAvailabilityListener(
                    object : SessionAvailabilityListener {
                        override fun onCastSessionAvailable() {
                            onCastSessionAvailable(cast)
                        }

                        override fun onCastSessionUnavailable() {
                            onCastSessionUnavailable(cast)
                        }
                    },
                )
            }
        }
    }

    // ========== State Management ==========

    private val listeners = mutableListOf<MediaPlayerListener>()

    @Volatile
    private var currentPlayer: ExoPlayer? = null

    @Volatile
    private var internalState = InternalState.IDLE

    @Volatile
    private var internalPlayWhenReady = true

    @Volatile
    private var internalVolume = 1.0f

    @Volatile
    private var internalRepeatMode = PlayerConstants.REPEAT_MODE_OFF

    @Volatile
    private var internalShuffleModeEnabled = false

    @Volatile
    private var internalPlaybackSpeed = 1.0f

    @Volatile
    private var internalPlaybackPitch = 1.0f

    @Volatile
    private var internalSkipSilence = false

    // Position tracking - updated periodically, not on every query
    @Volatile
    private var cachedPosition = 0L

    @Volatile
    private var cachedDuration = 0L

    @Volatile
    private var cachedBufferedPosition = 0L

    @Volatile
    private var cachedIsLoading = false

    private var positionUpdateJob: Job? = null
    private var castPositionUpdateJob: Job? = null

    // Active Player.Listener (equivalent to BusListeners in GstreamerPlayerAdapter)
    // Only ONE listener instance, attached to ONE ExoPlayer at a time.
    // Swapped between players during crossfade.
    private var activePlayerListener: Player.Listener? = null

    // ========== Precaching System ==========

    private data class PrecachedPlayer(
        val player: ExoPlayer,
        val mediaItem: GenericMediaItem,
        val filter: CrossfadeFilterAudioProcessor? = null,
    )

    // VideoId -> PrecachedPlayer
    private val precachedPlayers = ConcurrentHashMap<String, PrecachedPlayer>()
    private var precacheEnabled = true
    private val maxPrecacheCount = 2
    private var precacheJob: Job? = null

    // ========== Crossfade System ==========

    @Volatile
    private var crossfadeEnabled = false

    @Volatile
    private var crossfadeDurationMs = 5000

    @Volatile
    private var djCrossfadeEnabled = true

    // AUDIT FIX: ver init{} y createExoPlayerInstance() para el porqué completo.
    @Volatile
    private var watchVideoModeEnabled = false

    // FEATURE: ver init{} y createExoPlayerInstance() — permite que Wavora siga
    // sonando cuando otra app (Instagram, un juego, etc.) le pide audio focus.
    @Volatile
    private var ignoreAudioFocusLossEnabled = false

    private val SWAP_FOCUS_GRACE_MS = 2_000L

    // Momento del último relevo de players (crossfade o cambio de tema). Una pérdida de
    // foco inmediatamente después la provoca la propia app, no otra.
    private var lastPlayerSwapAtMs = 0L

    // Google Cast (Fase 5). true mientras haya una sesión Cast conectada — los
    // métodos de control (play/pause/seekTo/loadAndPlayTrackInternal) chequean
    // esto primero y delegan en castPlayerManager.castPlayerFlow.value en vez
    // de currentPlayer. Ver setupCastSessionListener() y los métodos afectados.
    @Volatile
    private var isCastingActive = false

    // Listener paralelo, separado de setupPlayerListenerInternal() a propósito
    // (esa función maneja crossfade/retry/precache — nada de eso aplica a
    // Cast). Solo actualiza los mismos campos cacheados que ya leen los
    // getters de MediaPlayerInterface (cachedPosition, internalState, etc.).
    private var castPlayerListener: Player.Listener? = null

    @Volatile
    private var secondaryPlayer: ExoPlayer? = null

    @Volatile
    private var crossfadeJob: Job? = null

    @Volatile
    private var isCrossfading = false

    // Per-player filter references for DJ-style crossfade
    @Volatile
    private var currentPlayerFilter: CrossfadeFilterAudioProcessor? = null

    @Volatile
    private var secondaryPlayerFilter: CrossfadeFilterAudioProcessor? = null

    /** Index we're crossfading from; used when cancelling to revert localCurrentMediaItemIndex. */
    @Volatile
    private var crossfadeFromIndex = -1

    // ========== Retry on Source Error ==========
    // Track retry attempts per media item to avoid infinite retry loops
    private var retryCount = 0
    private var retryVideoId: String? = null
    private val maxRetryCount = 2

    // Posición desde la que se reanudó el último reintento: el contador solo se
    // resetea tras avanzar RETRY_RESET_AFTER_PROGRESS_MS más allá de ella.
    private var retryResumePositionMs = 0L

    // Watchdog: ticks seguidos con el player actual en IDLE mientras deberíamos sonar.
    private var idleWhilePlayingTicks = 0

    // ========== AutoMix Metadata Cache ==========
    // videoId -> audio analysis data from Tidal (populated externally when 320kbps stream is fetched)
    private val audioMetaCache = ConcurrentHashMap<String, SongAudioMeta>()

    /**
     * Update crossfade state and notify listeners when it changes.
     */
    private fun setCrossfading(value: Boolean) {
        if (isCrossfading != value) {
            isCrossfading = value
            listeners.forEach { it.onCrossfadeStateChanged(value) }
        }
    }

    // ========== Playlist Management ==========

    private val playlist = mutableListOf<GenericMediaItem>()
    private var localCurrentMediaItemIndex = -1

    // Shuffle management
    private var shuffleIndices = mutableListOf<Int>()
    private var shuffleOrder = mutableListOf<Int>()

    // Loading management
    private var currentLoadJob: Job? = null

    // ========== ForwardingPlayer for MediaSession ==========

    // Create an initial idle ExoPlayer for MediaSession to hold
    private val initialPlayerWithFilter = createExoPlayerInstance(handleAudioFocus = !ignoreAudioFocusLossEnabled)

    /**
     * Stable [Player] reference for MediaSession.
     * Delegates all calls to the currently active [ExoPlayer] instance.
     * Updated via [DelegatingForwardingPlayer.swapDelegate] when the active player changes.
     */
    val forwardingPlayer: DelegatingForwardingPlayer = DelegatingForwardingPlayer(initialPlayerWithFilter.player)

    init {
        currentPlayer = initialPlayerWithFilter.player
        currentPlayerFilter = initialPlayerWithFilter.filter

        // Wire up playlist navigation so ForwardingPlayer (and thus MediaSession)
        // can see the full playlist state instead of the single-item ExoPlayer state.
        // Only navigation commands are overridden — NOT getMediaItemCount/getCurrentMediaItemIndex
        // which must stay consistent with ExoPlayer's internal Timeline to avoid crashes.
        forwardingPlayer.playlistNavigationProvider =
            object : DelegatingForwardingPlayer.PlaylistNavigationProvider {
                override fun hasNextMediaItem(): Boolean = this@CrossfadeExoPlayerAdapter.hasNextMediaItem()

                override fun hasPreviousMediaItem(): Boolean = this@CrossfadeExoPlayerAdapter.hasPreviousMediaItem()

                override fun seekToNext(): Unit = this@CrossfadeExoPlayerAdapter.seekToNext()

                override fun seekToPrevious(): Unit = this@CrossfadeExoPlayerAdapter.seekToPrevious()

                override fun seekToPreviousMediaItem(): Unit = this@CrossfadeExoPlayerAdapter.seekToPreviousMediaItem()
            }

        restoreEqualizerFromDataStore()
    }

    // ========== ExoPlayer Instance Factory ==========

    /**
     * Result of creating an ExoPlayer instance, bundled with its per-player crossfade filter.
     */
    private data class PlayerWithFilter(
        val player: ExoPlayer,
        val filter: CrossfadeFilterAudioProcessor,
    )

    /**
     * Create a new ExoPlayer instance with a per-player [CrossfadeFilterAudioProcessor].
     *
     * Each player gets its own filter instance so the fade-out player can have
     * an independent low-pass filter while the fade-in player has a high-pass filter.
     *
     * @param handleAudioFocus true for the current playing player, false for precached/secondary
     */
    private fun createExoPlayerInstance(
        handleAudioFocus: Boolean = false,
        // WAVORA CROSSFADE FIX (Objetivo 2): 0 acá significaba "STATE_READY apenas
        // hay CUALQUIER dato bufferizado", lo cual es deseable para la respuesta
        // instantánea de una selección manual de track (comportamiento existente,
        // no lo tocamos), pero es exactamente lo que permitía que el crossfade
        // automático arrancara a reproducir con un buffer insuficiente y sufriera
        // underrun audible los primeros segundos. Los call-sites de crossfade /
        // precache pasan un valor > 0 acá; el resto sigue igual que antes (0).
        bufferForPlaybackMs: Int = 0,
    ): PlayerWithFilter {
        val crossfadeFilter = CrossfadeFilterAudioProcessor()

        val perPlayerRenderers =
            object : DefaultRenderersFactory(context) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean,
                ): AudioSink =
                    DefaultAudioSink
                        .Builder(context)
                        .setEnableFloatOutput(enableFloatOutput)
                        .setEnableAudioOutputPlaybackParameters(enableAudioTrackPlaybackParams)
                        .setAudioProcessorChain(
                            DefaultAudioSink.DefaultAudioProcessorChain(
                                arrayOf(crossfadeFilter),
                                SilenceSkippingAudioProcessor(
                                    2_000_000,
                                    (20_000 / 2_000_000).toFloat(),
                                    2_000_000,
                                    0,
                                    256,
                                ),
                                SonicAudioProcessor(),
                            ),
                        ).build()
            }

        // AUDIT FIX (causa raíz de los MediaCodecVideoRenderer / c2.qti.avc.decoder
        // errors en Sentry Android): antes no había ningún DefaultTrackSelector acá,
        // así que ExoPlayer usaba su selección de tracks por defecto — que instancia
        // un renderer de VIDEO para cualquier track cuyo contenedor tenga una pista de
        // video, sin importar si el usuario solo pidió audio ("Song", no "watch video").
        // Para canciones que en YouTube no tienen un itag de audio-only disponible y
        // caen a un formato combinado video+audio (como el video/mp4 360x360 avc1 que
        // se ve en los breadcrumbs), esto significa que un fallo del decoder de
        // hardware (c2.qti.avc.decoder) en la pista de VIDEO tira todo el player
        // abajo — aunque la pista de audio del mismo contenedor esté perfecta.
        // Ahora, salvo que el usuario tenga activo "ver video en vez de audio"
        // (watchVideoInsteadOfPlayingAudio), deshabilitamos el track type de video
        // en el selector: ExoPlayer ni siquiera va a intentar tocar ese decoder.
        val trackSelector =
            DefaultTrackSelector(context).apply {
                parameters =
                    buildUponParameters()
                        .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !watchVideoModeEnabled)
                        .build()
            }

        val player =
            ExoPlayer
                .Builder(context)
                .setAudioAttributes(audioAttributes, handleAudioFocus)
                .setTrackSelector(trackSelector)
                .setLoadControl(
                    DefaultLoadControl
                        .Builder()
                        .setBufferDurationsMs(
                            // MIN: keep default (15s) — enough to handle brief network hiccups.
                            // MAX: 2x default (100s) instead of 4x (200s). With up to 4
                            // simultaneous ExoPlayer instances (active + crossfade + 2 precached),
                            // 4x was downloading up to 800s of audio in parallel, causing
                            // sustained high network + CPU activity and battery drain.
                            DefaultLoadControl.DEFAULT_MIN_BUFFER_MS,
                            DefaultLoadControl.DEFAULT_MAX_BUFFER_MS * 2,
                            bufferForPlaybackMs,
                            bufferForPlaybackMs,
                        ).build(),
                ).setWakeMode(C.WAKE_MODE_NETWORK)
                .setHandleAudioBecomingNoisy(handleAudioFocus)
                .setSeekForwardIncrementMs(5000)
                .setSeekBackIncrementMs(5000)
                .setMediaSourceFactory(mediaSourceFactory)
                .setRenderersFactory(perPlayerRenderers)
                .build()

        return PlayerWithFilter(player, crossfadeFilter)
    }

    // ========== Playback Control ==========

    override fun play() {
        Logger.d(TAG, "play() called (state: $internalState, playWhenReady: $internalPlayWhenReady)")

        // Google Cast (Fase 5): delega en el CastPlayer, no en currentPlayer.
        if (isCastingActive) {
            castPlayerManager.castPlayerFlow.value?.play()
            internalPlayWhenReady = true
            transitionToState(InternalState.PLAYING)
            return
        }

        coroutineScope.launch {
            when (internalState) {
                InternalState.READY, InternalState.ENDED, InternalState.PAUSED -> {
                    currentPlayer?.let { player ->
                        player.play()
                        transitionToState(InternalState.PLAYING)
                        internalPlayWhenReady = true
                    } ?: Logger.w(TAG, "Play called but currentPlayer is null")
                }

                InternalState.PREPARING -> {
                    internalPlayWhenReady = true
                    Logger.d(TAG, "Play: During PREPARING - will auto-play when ready")
                }

                InternalState.PLAYING -> {
                    // FIX: antes esta rama solo actualizaba banderas internas y confiaba en
                    // que el player real ya estuviera sonando porque internalState decía
                    // "PLAYING". Si ese estado quedaba desincronizado del ExoPlayer real
                    // (ej: tras una transición de pista que se traba a medias), tocar play()
                    // acá no hacía nada de verdad -> quedaba "pausado" sin forma de
                    // reactivarlo desde el botón de la app. Llamar a play() en el player real
                    // es inofensivo aunque ya esté sonando, así que lo forzamos siempre.
                    currentPlayer?.play()
                    internalPlayWhenReady = true
                    cachedIsLoading = false
                }

                InternalState.ERROR -> {
                    // FIX: antes ERROR caía en el `else` de abajo y no hacía nada -> tocar
                    // play() después de un error de red a mitad de canción (o al cargar la
                    // siguiente) quedaba sin ningún efecto, dejando la app "trabada" hasta
                    // que se forzaba una recarga completa con next/back. Ahora reintenta
                    // cargar la pista actual desde la última posición conocida.
                    Logger.w(TAG, "Play: Recovering from ERROR state, reloading current track")
                    internalPlayWhenReady = true
                    loadAndPlayTrackInternal(localCurrentMediaItemIndex, cachedPosition, true)
                }

                else -> {
                    Logger.w(TAG, "Play: Called in invalid state: $internalState")
                }
            }
        }
    }

    override fun pause() {
        Logger.d(
            "PB_TRACE",
            "t=${java.time.Instant.now()} thread=${Thread.currentThread().name} " +
                "CrossfadeExoPlayerAdapter.pause() CALLED | state=$internalState playWhenReady=$internalPlayWhenReady " +
                "isCrossfading=$isCrossfading song=${currentPlayer?.currentMediaItem?.mediaId}",
        )
        Logger.d(TAG, "pause() called (state: $internalState, playWhenReady: $internalPlayWhenReady)")

        // Google Cast (Fase 5): delega en el CastPlayer, no en currentPlayer.
        if (isCastingActive) {
            castPlayerManager.castPlayerFlow.value?.pause()
            internalPlayWhenReady = false
            transitionToState(InternalState.PAUSED)
            return
        }

        coroutineScope.launch {
            forwardingPlayer.suppressPlaybackEnded = false
            // Cancel any ongoing crossfade
            if (isCrossfading) {
                Logger.d(TAG, "Pause: Cancelling crossfade")
                crossfadeJob?.cancel()
                crossfadeJob = null
                currentPlayerFilter?.enabled = false
                secondaryPlayerFilter?.enabled = false
                setCrossfading(false)
                // Remove listener from secondaryPlayer BEFORE release to prevent STATE_ENDED
                // from triggering handleTrackEndInternal() and skipping to A+2
                cleanupPlayerListenerInternal()
                stopPositionUpdates()
                // Swap delegate back to currentPlayer (was pointing to secondaryPlayer)
                currentPlayer?.let { forwardingPlayer.swapDelegate(it) }
                setupPlayerListenerInternal(currentPlayer!!)
                // Revert index: we're staying on the track currentPlayer was playing (A)
                if (crossfadeFromIndex >= 0) {
                    localCurrentMediaItemIndex = crossfadeFromIndex
                    playlist.getOrNull(crossfadeFromIndex)?.let { mediaItem ->
                        listeners.forEach {
                            it.onMediaItemTransition(
                                mediaItem,
                                PlayerConstants.MEDIA_ITEM_TRANSITION_REASON_SEEK,
                            )
                        }
                    }
                    forwardingPlayer.notifyMediaItemChanged()
                    crossfadeFromIndex = -1
                }
                secondaryPlayer?.release()
                secondaryPlayer = null
                secondaryPlayerFilter = null
            }

            when (internalState) {
                InternalState.PLAYING, InternalState.READY -> {
                    currentPlayer?.let { player ->
                        player.pause()
                        transitionToState(InternalState.PAUSED)
                        internalPlayWhenReady = false
                    }
                }

                InternalState.PREPARING -> {
                    internalPlayWhenReady = false
                }

                else -> {
                    Logger.w(TAG, "Pause: Called in invalid state: $internalState")
                }
            }
        }
    }

    override fun stop() {
        coroutineScope.launch {
            forwardingPlayer.suppressPlaybackEnded = false
            currentPlayer?.let { player ->
                Logger.d(TAG, "Stop called")
                player.stop()
                transitionToState(InternalState.IDLE)
                stopPositionUpdates()
                notifyEqualizerIntent(false)
            }
        }
    }

    override fun seekTo(positionMs: Long) {
        // Google Cast (Fase 5): delega en el CastPlayer, no en currentPlayer.
        if (isCastingActive) {
            castPlayerManager.castPlayerFlow.value?.seekTo(positionMs)
            cachedPosition = positionMs
            return
        }
        currentPlayer?.let { player ->
            try {
                player.seekTo(positionMs)
                cachedPosition = positionMs
            } catch (e: Exception) {
                Logger.e(TAG, "Seek exception: ${e.message}", e)
            }
        }
    }

    override fun seekTo(
        mediaItemIndex: Int,
        positionMs: Long,
    ) {
        if (mediaItemIndex !in playlist.indices) return

        // ROOT CAUSE FIX (see PROMPT_02 Playback Transition Report): `shouldPlay` MUST be
        // captured here, synchronously, on the caller's thread — NOT inside the coroutine below.
        // The auto-advance path (STATE_ENDED -> handleTrackEndInternal() -> seekToNext() ->
        // this function) calls this synchronously from Player.Listener.onPlaybackStateChanged(),
        // i.e. from ExoPlayer's own internal application thread, at the exact instant we know
        // for a fact playback was active. Reading `internalPlayWhenReady` here, before any
        // coroutine dispatch happens, means nothing else can have run in between — no queued
        // MediaSession/Bluetooth/Android Auto PLAY_PAUSE command, no sleep timer firing, no
        // concurrent pause() coroutine — because control hasn't been yielded back to a dispatcher
        // yet. Previously this read happened INSIDE `coroutineScope.launch { }`, which is an
        // async dispatch with no ordering guarantee relative to other coroutines already queued
        // on the same scope (e.g. a pause() call racing in from a different thread) — a classic
        // TOCTOU (time-of-check-to-time-of-use) window. If `pause()` (which also assigns
        // `internalPlayWhenReady = false` inside its own `coroutineScope.launch { }`) happened to
        // run before this one during that window, the NEW track would silently start paused even
        // though the transition itself succeeded — matching the "next song ends up Paused" bug
        // exactly, and only intermittently, because it required a second unrelated event to land
        // inside a narrow, non-deterministic async gap. Capturing the value synchronously closes
        // that gap entirely instead of masking it.
        val shouldPlay = internalPlayWhenReady
        Logger.d(
            "PB_TRACE",
            "t=${java.time.Instant.now()} thread=${Thread.currentThread().name} " +
                "CrossfadeExoPlayerAdapter.seekTo(index=$mediaItemIndex) shouldPlay captured synchronously = $shouldPlay",
        )

        coroutineScope.launch {
            // Cancel any ongoing crossfade
            if (isCrossfading) {
                Logger.d(TAG, "seekTo: Cancelling crossfade")
                crossfadeJob?.cancel()
                crossfadeJob = null
                currentPlayerFilter?.enabled = false
                secondaryPlayerFilter?.enabled = false
                secondaryPlayer?.release()
                secondaryPlayer = null
                secondaryPlayerFilter = null
                setCrossfading(false)
            }

            // Cancel any ongoing load
            currentLoadJob?.cancel()

            // Load the new track
            localCurrentMediaItemIndex = mediaItemIndex
            loadAndPlayTrackInternal(mediaItemIndex, positionMs, shouldPlay)
        }
    }

    override fun seekBack() {
        val newPosition = (cachedPosition - 5000).coerceAtLeast(0)
        seekTo(newPosition)
    }

    override fun seekForward() {
        val newPosition = (cachedPosition + 5000).coerceAtMost(cachedDuration)
        seekTo(newPosition)
    }

    override fun seekToNext() {
        if (hasNextMediaItem()) {
            // During crossfade A→A+1: user pressing "next" means go to the track we're fading in (A+1).
            // localCurrentMediaItemIndex was already updated to A+1 in triggerCrossfadeTransition,
            // so getNextMediaItemIndex() would return A+2. We must seek to localCurrentMediaItemIndex instead.
            if (isCrossfading) {
                Logger.d(TAG, "seekToNext: Cancelling crossfade, seeking to track we're fading in (index $localCurrentMediaItemIndex)")
                coroutineScope.launch {
                    crossfadeJob?.cancel()
                    crossfadeJob = null
                    currentPlayerFilter?.enabled = false
                    secondaryPlayerFilter?.enabled = false
                    secondaryPlayer?.release()
                    secondaryPlayer = null
                    secondaryPlayerFilter = null
                    setCrossfading(false)
                }
                seekTo(localCurrentMediaItemIndex, 0)
                return
            }

            val nextIndex = getNextMediaItemIndex()
            seekTo(nextIndex, 0)
        }
    }

    override fun seekToPrevious() {
        // Cancel any ongoing crossfade first
        if (isCrossfading) {
            Logger.d(TAG, "seekToPrevious: Cancelling crossfade")
            coroutineScope.launch {
                crossfadeJob?.cancel()
                crossfadeJob = null
                currentPlayerFilter?.enabled = false
                secondaryPlayerFilter?.enabled = false
                secondaryPlayer?.release()
                secondaryPlayer = null
                secondaryPlayerFilter = null
                setCrossfading(false)
                if (crossfadeFromIndex >= 0) {
                    localCurrentMediaItemIndex = crossfadeFromIndex
                    playlist.getOrNull(crossfadeFromIndex)?.let { mediaItem ->
                        listeners.forEach {
                            it.onMediaItemTransition(
                                mediaItem,
                                PlayerConstants.MEDIA_ITEM_TRANSITION_REASON_SEEK,
                            )
                        }
                    }
                    forwardingPlayer.notifyMediaItemChanged()
                    crossfadeFromIndex = -1
                }
            }
        }

        // Standard music player behavior:
        // - Position > 3s  → seek to start of current track
        // - Position <= 3s → go to previous track
        val positionThresholdMs = 3000L
        if (cachedPosition > positionThresholdMs) {
            Logger.d(TAG, "seekToPrevious: pos=${cachedPosition}ms > ${positionThresholdMs}ms — seeking to start")
            currentPlayer?.seekTo(0)
            cachedPosition = 0
        } else if (hasPreviousMediaItem()) {
            Logger.d(TAG, "seekToPrevious: pos=${cachedPosition}ms <= ${positionThresholdMs}ms — going to previous track")
            val prevIndex = getPreviousMediaItemIndex()
            seekTo(prevIndex, 0)
        } else {
            Logger.d(TAG, "seekToPrevious: No previous item, seeking to start")
            currentPlayer?.seekTo(0)
            cachedPosition = 0
        }
    }

    override fun seekToPreviousMediaItem() {
        // Cancel any ongoing crossfade first (mirror seekToPrevious()).
        if (isCrossfading) {
            Logger.d(TAG, "seekToPreviousMediaItem: Cancelling crossfade")
            coroutineScope.launch {
                crossfadeJob?.cancel()
                crossfadeJob = null
                currentPlayerFilter?.enabled = false
                secondaryPlayerFilter?.enabled = false
                secondaryPlayer?.release()
                secondaryPlayer = null
                secondaryPlayerFilter = null
                setCrossfading(false)
                if (crossfadeFromIndex >= 0) {
                    localCurrentMediaItemIndex = crossfadeFromIndex
                    playlist.getOrNull(crossfadeFromIndex)?.let { mediaItem ->
                        listeners.forEach {
                            it.onMediaItemTransition(
                                mediaItem,
                                PlayerConstants.MEDIA_ITEM_TRANSITION_REASON_SEEK,
                            )
                        }
                    }
                    forwardingPlayer.notifyMediaItemChanged()
                    crossfadeFromIndex = -1
                }
            }
        }

        // Always advance to the previous track regardless of `cachedPosition` —
        // skips the 3-second "seek to start" rule used by seekToPrevious().
        if (hasPreviousMediaItem()) {
            val prevIndex = getPreviousMediaItemIndex()
            Logger.d(TAG, "seekToPreviousMediaItem: jumping to previous index=$prevIndex")
            seekTo(prevIndex, 0)
        } else {
            Logger.d(TAG, "seekToPreviousMediaItem: No previous item — no-op")
        }
    }

    override fun prepare() {
        if (playlist.isNotEmpty() && localCurrentMediaItemIndex >= 0) {
            coroutineScope.launch {
                loadAndPlayTrackInternal(localCurrentMediaItemIndex, 0, false)
            }
        }
    }

    // ========== Media Item Management ==========

    override fun setMediaItem(mediaItem: GenericMediaItem) {
        coroutineScope.launch {
            // Cancel ongoing operations
            currentLoadJob?.cancel()
            cancelPrecaching()

            playlist.clear()
            clearAllPrecacheInternal()
            playlist.add(mediaItem)
            localCurrentMediaItemIndex = 0

            if (internalShuffleModeEnabled) {
                createShuffleOrder()
            }

            notifyTimelineChanged("TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED")
            loadAndPlayTrackInternal(0, 0, internalPlayWhenReady)
        }
    }

    override fun addMediaItem(mediaItem: GenericMediaItem) {
        playlist.add(mediaItem)

        if (internalShuffleModeEnabled) {
            createShuffleOrder()
        }

        notifyTimelineChanged("TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED")

        if (playlist.size - 1 - currentMediaItemIndex <= maxPrecacheCount) {
            coroutineScope.launch {
                clearPrecacheExceptCurrentInternal()
                triggerPrecachingInternal()
            }
        }
    }

    override fun addMediaItem(
        index: Int,
        mediaItem: GenericMediaItem,
    ) {
        if (index in 0..playlist.size) {
            val currentIndexBeforeInsert = localCurrentMediaItemIndex

            playlist.add(index, mediaItem)

            // Adjust current index if needed
            if (index <= localCurrentMediaItemIndex) {
                localCurrentMediaItemIndex++
            }

            // Update shuffle order if enabled
            if (internalShuffleModeEnabled) {
                if (currentIndexBeforeInsert >= 0 && index == currentIndexBeforeInsert + 1) {
                    val currentShufflePos = shuffleIndices.getOrNull(currentIndexBeforeInsert) ?: 0
                    insertIntoShuffleOrder(index, currentShufflePos)
                } else {
                    createShuffleOrder()
                }
            }

            notifyTimelineChanged("TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED")

            if (index - 1 - currentMediaItemIndex <= maxPrecacheCount) {
                coroutineScope.launch {
                    clearPrecacheExceptCurrentInternal()
                    triggerPrecachingInternal()
                }
            }
        }
    }

    override fun removeMediaItem(index: Int) {
        if (index !in playlist.indices) return

        coroutineScope.launch {
            val track = playlist.removeAt(index)

            // Remove from precache
            precachedPlayers.remove(track.mediaId)?.let { cached ->
                cleanupPlayerInternal(cached.player)
            }

            when {
                index < localCurrentMediaItemIndex -> {
                    localCurrentMediaItemIndex--
                    clearPrecacheExceptCurrentInternal()
                    triggerPrecachingInternal()
                }

                index == localCurrentMediaItemIndex -> {
                    if (localCurrentMediaItemIndex >= playlist.size) {
                        localCurrentMediaItemIndex = playlist.size - 1
                    }
                    if (localCurrentMediaItemIndex >= 0) {
                        loadAndPlayTrackInternal(localCurrentMediaItemIndex, 0, internalPlayWhenReady)
                    } else {
                        cleanupCurrentPlayerInternal()
                    }
                }

                else -> {
                    clearPrecacheExceptCurrentInternal()
                    triggerPrecachingInternal()
                }
            }

            if (internalShuffleModeEnabled) {
                createShuffleOrder()
            }

            notifyTimelineChanged("TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED")
        }
    }

    override fun moveMediaItem(
        fromIndex: Int,
        toIndex: Int,
    ) {
        if (fromIndex !in playlist.indices || toIndex !in playlist.indices) return

        coroutineScope.launch {
            val item = playlist.removeAt(fromIndex)
            playlist.add(toIndex, item)

            // Update current index
            localCurrentMediaItemIndex =
                when {
                    localCurrentMediaItemIndex == fromIndex -> {
                        toIndex
                    }
                    fromIndex < localCurrentMediaItemIndex && toIndex >= localCurrentMediaItemIndex -> {
                        localCurrentMediaItemIndex - 1
                    }
                    fromIndex > localCurrentMediaItemIndex && toIndex <= localCurrentMediaItemIndex -> {
                        localCurrentMediaItemIndex + 1
                    }
                    else -> {
                        localCurrentMediaItemIndex
                    }
                }

            if (internalShuffleModeEnabled) {
                createShuffleOrder()
            }

            notifyTimelineChanged("TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED")

            clearPrecacheExceptCurrentInternal()
            triggerPrecachingInternal()
        }
    }

    override fun clearMediaItems() {
        coroutineScope.launch {
            playlist.clear()
            localCurrentMediaItemIndex = -1
            clearShuffleOrder()
            notifyTimelineChanged("TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED")
            cleanupCurrentPlayerInternal()
            clearAllPrecacheInternal()
        }
    }

    override fun replaceMediaItem(
        index: Int,
        mediaItem: GenericMediaItem,
    ) {
        if (index !in playlist.indices) return

        coroutineScope.launch {
            playlist[index] = mediaItem

            precachedPlayers.remove(mediaItem.mediaId)?.let { cached ->
                cleanupPlayerInternal(cached.player)
            }

            if (internalShuffleModeEnabled) {
                createShuffleOrder()
            }

            notifyTimelineChanged("TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED")

            if (index == localCurrentMediaItemIndex) {
                loadAndPlayTrackInternal(index, 0, internalPlayWhenReady)
            } else {
                triggerPrecachingInternal()
            }
        }
    }

    override fun getMediaItemAt(index: Int): GenericMediaItem? = playlist.getOrNull(index)

    override fun getCurrentMediaTimeLine(): List<GenericMediaItem> =
        if (internalShuffleModeEnabled) {
            shuffleOrder.mapNotNull { shuffledIndex -> playlist.getOrNull(shuffledIndex) }
        } else {
            playlist.toList()
        }

    override fun getUnshuffledIndex(shuffledIndex: Int): Int =
        if (internalShuffleModeEnabled) {
            shuffleOrder.getOrNull(shuffledIndex) ?: -1
        } else {
            shuffledIndex
        }

    // ========== Playback State Properties ==========

    override val isPlaying: Boolean
        get() = internalState == InternalState.PLAYING

    override val currentPosition: Long
        get() = cachedPosition

    override val duration: Long
        get() = currentPlayer?.duration ?: cachedDuration

    override val bufferedPosition: Long
        get() = cachedBufferedPosition

    override val bufferedPercentage: Int
        get() {
            val dur = duration
            if (dur <= 0) return 0
            return ((bufferedPosition * 100) / dur).toInt().coerceIn(0, 100)
        }

    override val currentMediaItem: GenericMediaItem?
        get() = playlist.getOrNull(localCurrentMediaItemIndex)

    override val currentMediaItemIndex: Int
        get() = localCurrentMediaItemIndex

    override val mediaItemCount: Int
        get() = playlist.size

    override val contentPosition: Long
        get() = cachedPosition

    override val playbackState: Int
        get() =
            when (internalState) {
                InternalState.IDLE -> PlayerConstants.STATE_IDLE
                InternalState.PREPARING -> PlayerConstants.STATE_BUFFERING
                InternalState.READY -> PlayerConstants.STATE_READY
                InternalState.PLAYING -> PlayerConstants.STATE_READY
                InternalState.ENDED -> PlayerConstants.STATE_ENDED
                InternalState.ERROR -> PlayerConstants.STATE_IDLE
                InternalState.PAUSED -> PlayerConstants.STATE_READY
            }

    // ========== Navigation ==========

    override fun hasNextMediaItem(): Boolean =
        when (internalRepeatMode) {
            PlayerConstants.REPEAT_MODE_ONE -> true
            PlayerConstants.REPEAT_MODE_ALL -> true
            else -> localCurrentMediaItemIndex < playlist.size - 1
        }

    override fun hasPreviousMediaItem(): Boolean =
        when (internalRepeatMode) {
            PlayerConstants.REPEAT_MODE_ONE -> true
            PlayerConstants.REPEAT_MODE_ALL -> true
            else -> localCurrentMediaItemIndex > 0
        }

    private fun getNextMediaItemIndex(): Int =
        when (internalRepeatMode) {
            PlayerConstants.REPEAT_MODE_ONE -> {
                localCurrentMediaItemIndex
            }
            PlayerConstants.REPEAT_MODE_ALL -> {
                if (internalShuffleModeEnabled && shuffleOrder.isNotEmpty()) {
                    val currentShufflePos = shuffleIndices.getOrNull(localCurrentMediaItemIndex) ?: 0
                    val nextShufflePos = (currentShufflePos + 1) % shuffleOrder.size
                    shuffleOrder.getOrNull(nextShufflePos) ?: localCurrentMediaItemIndex
                } else {
                    if (localCurrentMediaItemIndex < playlist.size - 1) {
                        localCurrentMediaItemIndex + 1
                    } else {
                        0
                    }
                }
            }
            else -> {
                if (internalShuffleModeEnabled && shuffleOrder.isNotEmpty()) {
                    val currentShufflePos = shuffleIndices.getOrNull(localCurrentMediaItemIndex) ?: 0
                    val nextShufflePos = currentShufflePos + 1
                    if (nextShufflePos < shuffleOrder.size) {
                        shuffleOrder.getOrNull(nextShufflePos) ?: localCurrentMediaItemIndex
                    } else {
                        localCurrentMediaItemIndex
                    }
                } else {
                    (localCurrentMediaItemIndex + 1).coerceAtMost(playlist.size - 1)
                }
            }
        }

    private fun getPreviousMediaItemIndex(): Int =
        when (internalRepeatMode) {
            PlayerConstants.REPEAT_MODE_ONE -> {
                localCurrentMediaItemIndex
            }
            PlayerConstants.REPEAT_MODE_ALL -> {
                if (internalShuffleModeEnabled && shuffleOrder.isNotEmpty()) {
                    val currentShufflePos = shuffleIndices.getOrNull(localCurrentMediaItemIndex) ?: 0
                    val prevShufflePos =
                        if (currentShufflePos > 0) {
                            currentShufflePos - 1
                        } else {
                            shuffleOrder.size - 1
                        }
                    shuffleOrder.getOrNull(prevShufflePos) ?: localCurrentMediaItemIndex
                } else {
                    if (localCurrentMediaItemIndex > 0) {
                        localCurrentMediaItemIndex - 1
                    } else {
                        playlist.size - 1
                    }
                }
            }
            else -> {
                if (internalShuffleModeEnabled && shuffleOrder.isNotEmpty()) {
                    val currentShufflePos = shuffleIndices.getOrNull(localCurrentMediaItemIndex) ?: 0
                    val prevShufflePos = currentShufflePos - 1
                    if (prevShufflePos >= 0) {
                        shuffleOrder.getOrNull(prevShufflePos) ?: localCurrentMediaItemIndex
                    } else {
                        localCurrentMediaItemIndex
                    }
                } else {
                    (localCurrentMediaItemIndex - 1).coerceAtLeast(0)
                }
            }
        }

    // ========== Playback Modes ==========

    override var shuffleModeEnabled: Boolean
        get() = internalShuffleModeEnabled
        set(value) {
            if (internalShuffleModeEnabled == value) return

            internalShuffleModeEnabled = value

            if (value) {
                createShuffleOrder()
            } else {
                clearShuffleOrder()
            }

            val mediaItemList = getShuffledMediaItemList()
            listeners.forEach { it.onShuffleModeEnabledChanged(value, mediaItemList) }
            notifyTimelineChanged("TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED")

            Logger.d(TAG, "Shuffle mode ${if (value) "enabled" else "disabled"}")
        }

    override var repeatMode: Int
        get() = internalRepeatMode
        set(value) {
            if (internalRepeatMode == value) return
            internalRepeatMode = value
            listeners.forEach { it.onRepeatModeChanged(value) }
        }

    override var playWhenReady: Boolean
        get() = internalPlayWhenReady
        set(value) {
            internalPlayWhenReady = value
            if (value) play() else pause()
        }

    override var playbackParameters: GenericPlaybackParameters
        get() = GenericPlaybackParameters(internalPlaybackSpeed, internalPlaybackPitch)
        set(value) {
            internalPlaybackSpeed = value.speed
            internalPlaybackPitch = value.pitch
            val params = PlaybackParameters(value.speed, value.pitch)
            currentPlayer?.playbackParameters = params
            // Also apply to secondary player during crossfade
            secondaryPlayer?.playbackParameters = params
        }

    // ========== Audio Settings ==========

    override val audioSessionId: Int
        get() = currentPlayer?.audioSessionId ?: 0

    override var volume: Float
        get() = internalVolume
        set(value) {
            Logger.w(TAG, "Setting volume to $value")
            internalVolume = value.coerceIn(0f, 1f)
            currentPlayer?.volume = internalVolume
            listeners.forEach { it.onVolumeChanged(internalVolume) }
        }

    override var skipSilenceEnabled: Boolean
        get() = internalSkipSilence
        set(value) {
            internalSkipSilence = value
            currentPlayer?.skipSilenceEnabled = value
            // Also apply to secondary player during crossfade
            secondaryPlayer?.skipSilenceEnabled = value
        }

    // ========== Equalizer (paridad con Desktop/VLC) ==========
    // A diferencia de libVLC (un solo Equalizer de software aplicado a todos
    // los players activos), acá cada instancia de ExoPlayer tiene su propio
    // audioSessionId nativo, y ese id cambia con cada crossfade (currentPlayer
    // se reemplaza en triggerCrossfadeTransition/swap). Enganchar el efecto a
    // un audioSessionId puntual se rompería en cada transición. La sesión de
    // audio 0 le pide al framework que aplique el efecto al output mix GLOBAL
    // del proceso en vez de a un player puntual - se sigue aplicando sin
    // importar cuál ExoPlayer esté sonando, incluso durante el overlap de un
    // crossfade con dos instancias native activas a la vez.
    //
    // Presets: NO son un set curado a mano como en Desktop - son los presets
    // NATIVOS que el propio android.media.audiofx.Equalizer reporta para este
    // dispositivo (Equalizer.getPresetName), que varían por fabricante/chip
    // de audio. Es justo lo pedido ("con presets nativos del dispositivo").
    private var androidEqualizer: android.media.audiofx.Equalizer? = null
    // Sesión de audio a la que está enganchada la instancia actual de
    // [androidEqualizer] - se compara contra la sesión real del player en
    // cada [ensureAndroidEqualizer] para saber si hay que reconstruirlo.
    private var androidEqualizerSessionId: Int? = null
    private var equalizerIsEnabled = false
    private var equalizerPresetName: String? = null

    // Android no separa un control de "preamp" de las bandas individuales
    // (a diferencia de libVLC) - lo modelamos igual que un preamp real: un
    // offset parejo que se suma a cada banda antes de escribirla al
    // hardware, clampeado al rango que reporte el equalizer nativo.
    private var equalizerPreampDb = 0f
    private var equalizerBandAmpsDb: MutableList<Float> = mutableListOf()

    /**
     * BUGFIX (Android: la pantalla de ecualizador solo mostraba el
     * preamp y los slots Custom 1/2, sin bandas ni presets reales): la
     * primera versión enganchaba el Equalizer a la sesión de audio
     * "global" del proceso (id 0), pensada para sobrevivir a los cambios
     * de player nativo en cada crossfade sin tener que reengancharse. En
     * la teoría de Android eso debería aplicarse a toda la mezcla de
     * salida sin importar qué player suene - pero en la práctica, varios
     * fabricantes (Samsung en particular, por su propia cadena de audio)
     * rechazan o ignoran en silencio los efectos enganchados a la sesión
     * 0: `getNumberOfBands()`/`getNumberOfPresets()` devuelven 0 sin
     * lanzar ninguna excepción, así que quedaba "andando" pero vacío.
     *
     * Ahora se engancha a la sesión REAL del ExoPlayer que está sonando
     * (`this.audioSessionId`, la misma que ya expone este adapter) - el
     * camino estándar y mucho más probado en el ecosistema Android. Como
     * esa sesión SÍ cambia en cada crossfade (cada ExoPlayer nativo tiene
     * la suya), acá se detecta el cambio y se reconstruye el efecto en la
     * sesión nueva, reaplicando enabled + preamp + bandas guardadas para
     * que el usuario no note el salto a mitad de un crossfade.
     */
    private fun ensureAndroidEqualizer(): android.media.audiofx.Equalizer {
        val targetSessionId = audioSessionId
        val current = androidEqualizer
        if (current != null && androidEqualizerSessionId == targetSessionId) {
            return current
        }
        runCatching { current?.release() }
        // Si construir sobre la sesión real del player falla por lo que sea
        // (dispositivo raro, sesión inválida en ese instante), caemos a la
        // sesión global (0) como último recurso en vez de dejar que la
        // excepción se propague y tumbe a quien haya llamado a esto.
        val fresh =
            runCatching { android.media.audiofx.Equalizer(0, targetSessionId) }
                .getOrElse {
                    Logger.w(TAG, "ensureAndroidEqualizer: falló con sesión $targetSessionId (${it.message}), probando sesión global")
                    android.media.audiofx.Equalizer(0, 0)
                }
        androidEqualizer = fresh
        androidEqualizerSessionId = targetSessionId
        runCatching { fresh.enabled = equalizerIsEnabled }
            .onFailure { Logger.w(TAG, "ensureAndroidEqualizer: no se pudo restaurar 'enabled': ${it.message}") }
        // Reaplica las bandas guardadas a la instancia nueva. Es seguro
        // llamar a applyEqualizerBandsToHardware() acá adentro: internamente
        // vuelve a pedir ensureAndroidEqualizer(), pero como androidEqualizer
        // y androidEqualizerSessionId ya quedaron seteados arriba, esa
        // llamada recursiva entra por el "return current" de arriba y no
        // reconstruye de nuevo.
        applyEqualizerBandsToHardware()
        return fresh
    }

    override fun supportsEqualizer(): Boolean = true

    override fun getEqualizerBandFrequencies(): List<Float> =
        runCatching {
            val eq = ensureAndroidEqualizer()
            (0 until eq.numberOfBands.toInt()).map { eq.getCenterFreq(it.toShort()) / 1000f }
        }.getOrElse {
            Logger.w(TAG, "getEqualizerBandFrequencies falló: ${it.message}")
            emptyList()
        }

    override fun getEqualizerPresetNames(): List<String> =
        runCatching {
            val eq = ensureAndroidEqualizer()
            (0 until eq.numberOfPresets.toInt()).map { eq.getPresetName(it.toShort()) }
        }.getOrElse {
            Logger.w(TAG, "getEqualizerPresetNames falló: ${it.message}")
            emptyList()
        }

    override fun isEqualizerEnabled(): Boolean = equalizerIsEnabled

    override fun setEqualizerEnabled(enabled: Boolean) {
        equalizerIsEnabled = enabled
        runCatching { ensureAndroidEqualizer().enabled = enabled }
            .onFailure { Logger.w(TAG, "setEqualizerEnabled falló: ${it.message}") }
        coroutineScope.launch { dataStoreManager.setEqualizerEnabled(enabled) }
    }

    override fun getEqualizerPreamp(): Float = equalizerPreampDb

    override fun setEqualizerPreamp(preamp: Float) {
        equalizerPreampDb = preamp.coerceIn(-20f, 20f)
        applyEqualizerBandsToHardware()
        persistCurrentBandsOrSlot()
    }

    override fun getEqualizerBandAmps(): List<Float> = equalizerBandAmpsDb.toList()

    override fun setEqualizerBandAmp(
        index: Int,
        amp: Float,
    ) {
        if (equalizerBandAmpsDb.isEmpty()) {
            equalizerBandAmpsDb = getEqualizerBandFrequencies().map { 0f }.toMutableList()
        }
        if (index !in equalizerBandAmpsDb.indices) return
        equalizerBandAmpsDb[index] = amp.coerceIn(-20f, 20f)
        applyEqualizerBandsToHardware()
        persistCurrentBandsOrSlot()
    }

    /** Vuelca [equalizerPreampDb] + [equalizerBandAmpsDb] al Equalizer nativo, banda por banda. */
    private fun applyEqualizerBandsToHardware() {
        runCatching {
            val eq = ensureAndroidEqualizer()
            val range = eq.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()
            equalizerBandAmpsDb.forEachIndexed { index, amp ->
                if (index >= eq.numberOfBands.toInt()) return@forEachIndexed
                val combinedMb = ((amp + equalizerPreampDb) * 100).toInt().coerceIn(minMb, maxMb)
                eq.setBandLevel(index.toShort(), combinedMb.toShort())
            }
        }.onFailure { Logger.w(TAG, "applyEqualizerBandsToHardware falló: ${it.message}") }
    }

    /**
     * A dónde persistir un cambio de banda/preamp depende de qué había
     * seleccionado ANTES del cambio: si era Custom 1/2, se guarda EN esa
     * misma ranura (y sigue quedando seleccionada). Si era un preset nativo
     * o nada, pasa a ser "no hay preset seleccionado" - mismo criterio que
     * JvmMediaPlayerHandlerImpl/VlcPlayerAdapter en Desktop.
     */
    private fun persistCurrentBandsOrSlot() {
        when (equalizerPresetName) {
            MediaPlayerInterface.EQUALIZER_CUSTOM_1_NAME ->
                coroutineScope.launch {
                    dataStoreManager.setEqualizerCustom1Preamp(equalizerPreampDb)
                    dataStoreManager.setEqualizerCustom1BandAmps(equalizerBandAmpsDb)
                }
            MediaPlayerInterface.EQUALIZER_CUSTOM_2_NAME ->
                coroutineScope.launch {
                    dataStoreManager.setEqualizerCustom2Preamp(equalizerPreampDb)
                    dataStoreManager.setEqualizerCustom2BandAmps(equalizerBandAmpsDb)
                }
            else -> {
                equalizerPresetName = null
                coroutineScope.launch {
                    dataStoreManager.setEqualizerPreamp(equalizerPreampDb)
                    dataStoreManager.setEqualizerBandAmps(equalizerBandAmpsDb)
                    dataStoreManager.setEqualizerPresetName("")
                }
            }
        }
    }

    override fun getEqualizerPresetName(): String? = equalizerPresetName

    override fun loadEqualizerPreset(name: String) {
        runCatching {
            val eq = ensureAndroidEqualizer()
            val presetIndex = (0 until eq.numberOfPresets.toInt()).firstOrNull { eq.getPresetName(it.toShort()) == name }
            if (presetIndex == null) {
                Logger.w(TAG, "loadEqualizerPreset: preset desconocido '$name'")
                return@runCatching
            }
            runCatching { eq.usePreset(presetIndex.toShort()) }
                .onFailure { Logger.w(TAG, "loadEqualizerPreset falló: ${it.message}") }
            // Releemos los band levels reales que el preset dejó en el hardware -
            // el fabricante decide los dB de cada uno, no algo que sepamos de
            // este lado. Android no separa preamp de bandas, así que queda en 0.
            equalizerPreampDb = 0f
            equalizerBandAmpsDb =
                (0 until eq.numberOfBands.toInt()).map { eq.getBandLevel(it.toShort()) / 100f }.toMutableList()
            equalizerPresetName = name
            coroutineScope.launch {
                dataStoreManager.setEqualizerPreamp(0f)
                dataStoreManager.setEqualizerBandAmps(equalizerBandAmpsDb)
                dataStoreManager.setEqualizerPresetName(name)
            }
        }.onFailure { Logger.w(TAG, "loadEqualizerPreset falló al preparar el Equalizer: ${it.message}") }
    }

    /** Carga la ranura de usuario Custom 1 (slot=1) o Custom 2 (slot=2). Arrancan planas (0 en todo) hasta que el usuario las edita. */
    override suspend fun loadEqualizerCustomSlot(slot: Int) {
        require(slot == 1 || slot == 2) { "slot debe ser 1 o 2, recibido $slot" }
        val preamp = if (slot == 1) dataStoreManager.equalizerCustom1Preamp.first() else dataStoreManager.equalizerCustom2Preamp.first()
        val ampsRaw = if (slot == 1) dataStoreManager.equalizerCustom1BandAmps.first() else dataStoreManager.equalizerCustom2BandAmps.first()
        val parsedAmps = parseEqualizerBandAmps(ampsRaw)
        equalizerPreampDb = preamp
        equalizerBandAmpsDb =
            (parsedAmps.takeIf { it.isNotEmpty() } ?: getEqualizerBandFrequencies().map { 0f }).toMutableList()
        applyEqualizerBandsToHardware()
        equalizerPresetName = if (slot == 1) MediaPlayerInterface.EQUALIZER_CUSTOM_1_NAME else MediaPlayerInterface.EQUALIZER_CUSTOM_2_NAME
    }

    override fun resetEqualizerToDefault() {
        when (val current = equalizerPresetName) {
            MediaPlayerInterface.EQUALIZER_CUSTOM_1_NAME -> {
                equalizerPreampDb = 0f
                equalizerBandAmpsDb = getEqualizerBandFrequencies().map { 0f }.toMutableList()
                applyEqualizerBandsToHardware()
                coroutineScope.launch {
                    dataStoreManager.setEqualizerCustom1Preamp(0f)
                    dataStoreManager.setEqualizerCustom1BandAmps(equalizerBandAmpsDb)
                }
            }
            MediaPlayerInterface.EQUALIZER_CUSTOM_2_NAME -> {
                equalizerPreampDb = 0f
                equalizerBandAmpsDb = getEqualizerBandFrequencies().map { 0f }.toMutableList()
                applyEqualizerBandsToHardware()
                coroutineScope.launch {
                    dataStoreManager.setEqualizerCustom2Preamp(0f)
                    dataStoreManager.setEqualizerCustom2BandAmps(equalizerBandAmpsDb)
                }
            }
            else -> {
                val presetNames = getEqualizerPresetNames()
                val target =
                    current?.takeIf { it in presetNames }
                        ?: presetNames.firstOrNull { it.equals("Normal", ignoreCase = true) || it.equals("Flat", ignoreCase = true) }
                        ?: presetNames.firstOrNull()
                if (target != null) {
                    loadEqualizerPreset(target)
                } else {
                    equalizerPreampDb = 0f
                    equalizerBandAmpsDb = getEqualizerBandFrequencies().map { 0f }.toMutableList()
                    applyEqualizerBandsToHardware()
                }
            }
        }
    }

    private fun parseEqualizerBandAmps(raw: String): List<Float> =
        raw
            .takeIf { it.isNotBlank() }
            ?.split(",")
            ?.mapNotNull { it.trim().toFloatOrNull() }
            ?: emptyList()

    /**
     * Restaura el estado del ecualizador guardado en DataStore. Se llama una
     * sola vez al arrancar (ver init más arriba).
     */
    private fun restoreEqualizerFromDataStore() {
        coroutineScope.launch {
            val enabled = dataStoreManager.equalizerEnabled.first() == DataStoreManager.Values.TRUE
            val preamp = dataStoreManager.equalizerPreamp.first()
            val bandAmps = parseEqualizerBandAmps(dataStoreManager.equalizerBandAmps.first())
            val presetName = dataStoreManager.equalizerPresetName.first()

            equalizerPreampDb = preamp
            equalizerBandAmpsDb =
                (bandAmps.takeIf { it.isNotEmpty() } ?: getEqualizerBandFrequencies().map { 0f }).toMutableList()
            equalizerPresetName = presetName.takeIf { it.isNotBlank() }
            equalizerIsEnabled = enabled
            applyEqualizerBandsToHardware()
            runCatching { ensureAndroidEqualizer().enabled = enabled }
                .onFailure { Logger.w(TAG, "restoreEqualizerFromDataStore: enabled falló: ${it.message}") }
        }
    }

    // ========== Scrobbling (Last.fm) ==========
    // Mismo criterio que en VlcPlayerAdapter (Desktop): delegamos la parte de
    // red/firma a LastFmApi, que acá vive en el androidMain de lyricsService
    // (código prácticamente idéntico al de Desktop - MessageDigest y ktor
    // funcionan igual en Android, por eso se pudo copiar en vez de reescribir).

    override fun supportsScrobbling(): Boolean = true

    override fun isLastFmConfigured(): Boolean = org.app.lyrics.scrobbler.LastFmApi.isConfigured

    override suspend fun loginToLastFm(
        username: String,
        password: String,
    ): Result<String> = org.app.lyrics.scrobbler.LastFmApi.getMobileSession(username, password)

    // ========== Listener Management ==========

    override fun addListener(listener: MediaPlayerListener) {
        listeners.add(listener)
    }

    override fun removeListener(listener: MediaPlayerListener) {
        listeners.remove(listener)
    }

    // ========== Release Resources ==========

    override fun release() {
        // Cancel all ongoing jobs
        currentLoadJob?.cancel()
        precacheJob?.cancel()
        positionUpdateJob?.cancel()
        stopCastPositionUpdates()
        castPlayerManager.castPlayerFlow.value?.let { cleanupCastPlayerListenerInternal(it) }

        // Cancel crossfade
        crossfadeJob?.cancel()
        secondaryPlayer?.release()
        secondaryPlayer = null
        secondaryPlayerFilter = null
        currentPlayerFilter = null
        isCrossfading = false

        coroutineScope.cancel()
        cleanupCurrentPlayerInternal()
        clearAllPrecacheInternal()
        listeners.clear()
        runCatching { androidEqualizer?.release() }
        androidEqualizer = null
    }

    // ========== Internal: State Transition ==========

    /**
     * State transition helper - mirrors GstreamerPlayerAdapter.transitionToState()
     */
    private fun propagatePlayerError(error: PlaybackException) {
        val genericError =
            PlayerError(
                errorCode =
                    when (error.errorCode) {
                        PlaybackException.ERROR_CODE_TIMEOUT -> PlayerConstants.ERROR_CODE_TIMEOUT
                        else -> error.errorCode
                    },
                errorCodeName = error.errorCodeName,
                message = error.message,
            )
        Logger.e(TAG, "Playback error: ${error.message}")
        // FIX (error notificado dos veces): antes se emitía onPlayerError acá Y otra vez
        // (genérico, 403) dentro de transitionToState(ERROR). El handler contaba dos
        // reintentos por cada fallo real (agotaba su presupuesto de 2 con UN solo
        // error), lanzaba dos recargas en paralelo y mostraba dos toasts.
        transitionToState(InternalState.ERROR, genericError)
    }

    /**
     * FIX ("error de red" a mitad de canción → había que pasar a mano): antes solo
     * se reintentaban 3001 (PARSING_CONTAINER_MALFORMED) y 2004 (BAD_HTTP_STATUS),
     * aunque el comentario original decía que también 2001. Los errores de red
     * reales (conexión caída, timeout, IO genérico — justamente lo que pasa con
     * wifi/datos inestables o una URL que el resolver no pudo renovar) iban directo
     * a ERROR sin ningún reintento ni reanudación.
     */
    private fun isRetryablePlaybackError(error: PlaybackException): Boolean =
        when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_TIMEOUT,
            PlaybackException.ERROR_CODE_UNSPECIFIED,
            -> true
            else -> false
        }

    /**
     * Manejo de error del player actual: reintenta (con backoff) recargando la pista
     * con una URL nueva DESDE la posición donde falló; si se agotan los reintentos,
     * reporta el error UNA vez y el handler decide (reintento propio / saltar).
     */
    private fun handleCurrentPlayerError(error: PlaybackException) {
        val currentVideoId = playlist.getOrNull(localCurrentMediaItemIndex)?.mediaId
        if (isRetryablePlaybackError(error) && currentVideoId != null) {
            if (retryVideoId != currentVideoId) {
                retryVideoId = currentVideoId
                retryCount = 0
            }
            if (retryCount < maxRetryCount) {
                retryCount++
                val attempt = retryCount
                // Snapshot the current position so the retry resumes where playback
                // failed instead of restarting the track from the beginning.
                val resumePositionMs = cachedPosition.coerceAtLeast(0L)
                retryResumePositionMs = resumePositionMs
                Logger.w(
                    TAG,
                    "Retryable error (attempt $attempt/$maxRetryCount) for $currentVideoId: " +
                        "${error.errorCodeName} — reloading at ${resumePositionMs}ms",
                )
                // UI en "cargando" mientras esperamos el backoff (en vez de quedar
                // en PLAYING con el player muerto).
                transitionToState(InternalState.PREPARING)
                coroutineScope.launch {
                    try {
                        // Backoff: recargar al instante durante un corte de red falla
                        // igual; 1 s, 2 s le dan tiempo a la conexión a volver.
                        delay(RETRY_BACKOFF_BASE_MS * attempt)
                        // Invalidate cached format so ResolvingDataSource fetches a fresh URL
                        streamRepository.invalidateFormat(currentVideoId)
                        streamRepository.invalidateFormat("${com.wavora.common.MERGING_DATA_TYPE.VIDEO}$currentVideoId")
                        // Evict from precache (it may hold a stale player)
                        precachedPlayers.remove(currentVideoId)?.player?.release()
                        // El usuario pudo cambiar de pista durante el backoff.
                        if (playlist.getOrNull(localCurrentMediaItemIndex)?.mediaId != currentVideoId) return@launch
                        loadAndPlayTrackInternal(localCurrentMediaItemIndex, resumePositionMs, internalPlayWhenReady)
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        Logger.e(TAG, "Retry failed: ${e.message}", e)
                        propagatePlayerError(error)
                    }
                }
                return
            }
            Logger.e(TAG, "Max retries ($maxRetryCount) exhausted for $currentVideoId")
        }
        propagatePlayerError(error)
    }

    /**
     * FIX (pasa a la siguiente y queda muda/trabada en Android): durante el crossfade
     * el listener ya está en el player ENTRANTE, pero currentPlayer sigue siendo el
     * saliente, así que el chequeo `player != currentPlayer` descartaba TODOS los
     * errores del entrante. Si fallaba (red, URL vencida) a mitad del fundido,
     * finalizeCrossfade() lo promovía muerto y no quedaba ningún evento que
     * disparara recuperación: silencio hasta tocar "siguiente" a mano. Ahora se
     * aborta el crossfade y se recarga esa pista con una URL nueva.
     */
    private fun handleIncomingCrossfadePlayerError(error: PlaybackException) {
        val failedIndex = localCurrentMediaItemIndex
        val failedVideoId = playlist.getOrNull(failedIndex)?.mediaId
        Logger.w(
            TAG,
            "Incoming crossfade player failed (${error.errorCodeName}) for $failedVideoId — " +
                "aborting crossfade and reloading the track",
        )
        coroutineScope.launch {
            if (failedVideoId != null) {
                streamRepository.invalidateFormat(failedVideoId)
                streamRepository.invalidateFormat("${com.wavora.common.MERGING_DATA_TYPE.VIDEO}$failedVideoId")
            }
            // seekTo() cancela el crossfade, libera el entrante y carga uno nuevo.
            seekTo(failedIndex, 0)
        }
    }

    /** Un player precacheado que ya falló (o quedó en IDLE) no se puede reusar. */
    private fun isPrecachedPlayerUsable(player: ExoPlayer): Boolean =
        player.playerError == null && player.playbackState != Player.STATE_IDLE

    private fun transitionToState(
        newState: InternalState,
        error: PlayerError? = null,
    ) {
        if (internalState == newState) {
            Logger.d(TAG, "State transition ignored: already in $newState")
            return
        }

        val oldState = internalState
        internalState = newState

        Logger.d(TAG, "State: $oldState -> $newState (playWhenReady=$internalPlayWhenReady)")

        // Update cached duration from player
        currentPlayer?.let {
            val dur = it.duration
            if (dur > 0L) {
                cachedDuration = dur
            }
        }

        // Notify listeners
        when (newState) {
            InternalState.PAUSED -> {
                listeners.forEach { it.onPlaybackStateChanged(PlayerConstants.STATE_READY) }
                listeners.forEach { it.onIsPlayingChanged(false) }
            }

            InternalState.IDLE -> {
                listeners.forEach { it.onPlaybackStateChanged(PlayerConstants.STATE_IDLE) }
                listeners.forEach { it.onIsPlayingChanged(false) }
            }

            InternalState.PREPARING -> {
                listeners.forEach { it.onPlaybackStateChanged(PlayerConstants.STATE_BUFFERING) }
            }

            InternalState.READY -> {
                if (internalPlayWhenReady) {
                    play()
                } else {
                    listeners.forEach { it.onPlaybackStateChanged(PlayerConstants.STATE_READY) }
                    listeners.forEach { it.onIsPlayingChanged(false) }
                }
            }

            InternalState.PLAYING -> {
                listeners.forEach { it.onPlaybackStateChanged(PlayerConstants.STATE_READY) }
                listeners.forEach { it.onIsLoadingChanged(false) }
                listeners.forEach { it.onIsPlayingChanged(true) }
            }

            InternalState.ENDED -> {
                listeners.forEach { it.onPlaybackStateChanged(PlayerConstants.STATE_ENDED) }
                listeners.forEach { it.onIsPlayingChanged(false) }
            }

            InternalState.ERROR -> {
                listeners.forEach { it.onPlaybackStateChanged(PlayerConstants.STATE_IDLE) }
                listeners.forEach { it.onIsPlayingChanged(false) }
                // Una sola emisión: el error real si lo hay, si no el genérico.
                val reported =
                    error ?: PlayerError(
                        errorCode = 403,
                        errorCodeName = "ERROR_UNKNOWN",
                        message = "Can not extract playable URL or playback error",
                    )
                listeners.forEach { it.onPlayerError(reported) }
            }
        }
    }

    // ========== Internal: Load and Play Track ==========

    /**
     * Load and play track - mirrors GstreamerPlayerAdapter.loadAndPlayTrackInternal()
     *
     * Key difference: instead of extracting URL + creating PlayBin,
     * we create an ExoPlayer, set a MediaItem, and let MediaSourceFactory resolve the URL.
     */
    private fun loadAndPlayTrackInternal(
        index: Int,
        startPositionMs: Long,
        shouldPlay: Boolean,
    ) {
        if (index !in playlist.indices) return

        val mediaItem = playlist[index]
        val videoId = mediaItem.mediaId

        // Google Cast (Fase 5): mientras haya sesión activa, cargar acá
        // significa cargar en el CastPlayer, no crear/reusar un ExoPlayer
        // local. Esto cubre automáticamente seekToNext/seekToPrevious/
        // repeat-mode-one, porque todos convergen en esta misma función.
        //
        // IMPORTANTE: mediaItem.toMedia3MediaItem() NO alcanza acá. Su URI es
        // el mediaId/videoId simbólico — el ResolvingDataSource.Factory
        // (Media3ServiceModule.kt) es quien lo intercepta y resuelve la URL
        // real recién cuando ExoPlayer abre el DataSpec. El CastPlayer no
        // pasa por ese mecanismo: hay que resolver la URL real ANTES de
        // dársela, con la misma llamada que ya usa el ResolvingDataSource
        // para el caso de audio.
        if (isCastingActive) {
            val cast = castPlayerManager.castPlayerFlow.value
            if (cast != null) {
                localCurrentMediaItemIndex = index
                listeners.forEach {
                    it.onMediaItemTransition(
                        mediaItem,
                        PlayerConstants.MEDIA_ITEM_TRANSITION_REASON_AUTO,
                    )
                }
                coroutineScope.launch {
                    val resolvedUrl =
                        streamRepository
                            .getStream(
                                dataStoreManager,
                                videoId,
                                isDownloading = false,
                                isVideo = false,
                            ).lastOrNull()

                    if (resolvedUrl == null) {
                        Logger.e(TAG, "Cast: no se pudo resolver la URL de stream para $videoId")
                        return@launch
                    }
                    if (!isCastingActive || castPlayerManager.castPlayerFlow.value !== cast) {
                        // La sesión Cast cambió mientras resolvíamos la URL
                        // (usuario desconectó/reconectó). No pisar el estado
                        // de una sesión que ya no es la actual.
                        return@launch
                    }

                    // AUDIT FIX (Chromecast no avanza sola al terminar la canción):
                    // este MediaItem nunca declaraba un MIME type. Google Cast's
                    // MediaInfo requiere `contentType` como campo esperado (no
                    // opcional en la práctica - ver docs oficiales de Cast), y
                    // DefaultMediaItemConverter (el converter que usa CastPlayer
                    // acá, no pasamos uno custom) lo toma directo de
                    // `mediaItem.localConfiguration.mimeType` - que quedaba en
                    // null. Sin un contentType explícito, el receiver depende de
                    // sniffear el stream/URL para saber qué está reproduciendo,
                    // lo cual es plausible que degrade justo la detección de
                    // fin-de-pista (duración/idle-reason) sin impedir que el
                    // audio arranque - consistente con "castea y suena bien,
                    // pero no avanza sola al terminar".
                    //
                    // NewFormatEntity ya tiene el mimeType real (limpio, sin el
                    // ";codecs=..." - ver StreamRepositoryImpl.getStream) desde
                    // la misma resolución de itag que acabamos de esperar acá
                    // arriba, así que no hace falta adivinar ni hardcodear nada.
                    val realMimeType = streamRepository.getNewFormat(videoId).firstOrNull()?.mimeType

                    val castMediaItem =
                        MediaItem
                            .Builder()
                            .setMediaId(mediaItem.mediaId)
                            .setUri(resolvedUrl)
                            .apply { if (!realMimeType.isNullOrBlank()) setMimeType(realMimeType) }
                            .setMediaMetadata(mediaItem.metadata.toMedia3MediaMetadata())
                            .build()

                    cast.setMediaItem(castMediaItem, startPositionMs)
                    cast.playWhenReady = shouldPlay
                    cast.prepare()
                }
                return
            }
            // Caso borde: la sesión Cast cayó justo ahora y todavía no llegó
            // onCastSessionUnavailable() a resetear isCastingActive. Preferible
            // caer al camino local (audible) antes que dejar la reproducción
            // trabada esperando un CastPlayer que ya no está.
            Logger.w(TAG, "isCastingActive=true pero castPlayer es null; uso el player local como fallback")
        }

        // Cancel previous load
        currentLoadJob?.cancel()

        currentLoadJob =
            coroutineScope.launch {
                try {
                    transitionToState(InternalState.PREPARING)

                    // Notify media item transition
                    listeners.forEach {
                        it.onMediaItemTransition(
                            mediaItem,
                            PlayerConstants.MEDIA_ITEM_TRANSITION_REASON_AUTO,
                        )
                    }

                    // Use precached player if available
                    // FIX (pasa a la siguiente y no suena, sin ningún error): un player
                    // precacheado que falló en segundo plano (ExoPlayer reporta el error
                    // de preparación aunque no esté reproduciendo, p.ej. red caída al
                    // precachear) queda en STATE_IDLE con playerError. Se lo reusaba
                    // igual: play() sobre un player en IDLE no hace nada, y su error ya
                    // se había emitido ANTES de que tuviera nuestro listener → silencio
                    // sin ningún evento que dispare recuperación. Ahora se descarta.
                    val cachedPlayerEntry =
                        precachedPlayers.remove(videoId)?.let { entry ->
                            if (isPrecachedPlayerUsable(entry.player)) {
                                entry
                            } else {
                                Logger.w(TAG, "Discarding failed precached player for $videoId (error=${entry.player.playerError?.errorCodeName})")
                                cleanupPlayerInternal(entry.player)
                                null
                            }
                        }
                    val player: ExoPlayer
                    val playerFilter: CrossfadeFilterAudioProcessor?
                    if (cachedPlayerEntry?.player != null) {
                        Logger.d(TAG, "Using precached player for $videoId")
                        player = cachedPlayerEntry.player
                        playerFilter = cachedPlayerEntry.filter
                    } else {
                        Logger.d(TAG, "Creating new player for $videoId")
                        val pwf = createExoPlayerInstance(handleAudioFocus = false)
                        player = pwf.player
                        playerFilter = pwf.filter
                        player.setMediaItem(mediaItem.toMedia3MediaItem())
                        player.prepare()
                    }

                    // === CAREFUL ORDER for ForwardingPlayer integration ===

                    // 1. Remove our active listener from old player
                    cleanupPlayerListenerInternal()
                    stopPositionUpdates()
                    crossfadeJob?.cancel()
                    crossfadeJob = null
                    setCrossfading(false)

                    // 2. Save old player reference
                    val oldPlayer = currentPlayer

                    // 3. Set new player as current
                    currentPlayer = player
                    currentPlayerFilter = playerFilter
                    // FIX: posición cacheada = la de ESTA pista. Antes conservaba la de
                    // la anterior hasta el primer tick (200 ms); un error en ese lapso
                    // reanudaba la canción nueva en el minuto donde terminó la anterior.
                    cachedPosition = startPositionMs
                    cachedBufferedPosition = 0L

                    // 4. Setup our listener on new player
                    setupPlayerListenerInternal(player)

                    // 5. Swap ForwardingPlayer delegate (moves MediaSession's listeners from old to new)
                    forwardingPlayer.swapDelegate(player)

                    // 5b. Notify MediaSession about the new media item
                    // The MediaItem was set before the swap (either during precache or above),
                    // so MediaSession's listener missed the onMediaItemTransition event.
                    // play() below will trigger onIsPlayingChanged which causes MediaSession
                    // to re-query metadata, but this explicit notify is safer and ensures
                    // the notification updates immediately even if play() is delayed.
                    forwardingPlayer.notifyMediaItemChanged()

                    // 6. NOW release old player (it has no listeners anymore)
                    if (oldPlayer != null && oldPlayer !== player) {
                        try {
                            oldPlayer.setAudioAttributes(audioAttributes, false)
                            oldPlayer.stop()
                            oldPlayer.release()
                        } catch (e: Exception) {
                            Logger.w(TAG, "Error releasing old player: ${e.message}")
                        }
                    }

                    // Enable audio focus and headphone-disconnect handling on the current player
                    // (salvo que el usuario haya activado "ignorar audio focus")
                    lastPlayerSwapAtMs = android.os.SystemClock.elapsedRealtime()
                    player.setAudioAttributes(audioAttributes, !ignoreAudioFocusLossEnabled)
                    player.setHandleAudioBecomingNoisy(!ignoreAudioFocusLossEnabled)

                    // Apply settings
                    player.volume = internalVolume
                    player.playbackParameters = PlaybackParameters(internalPlaybackSpeed, internalPlaybackPitch)
                    player.skipSilenceEnabled = internalSkipSilence

                    // Seek if needed
                    if (startPositionMs > 0) {
                        player.seekTo(startPositionMs)
                        cachedPosition = startPositionMs
                    }

                    // Auto-play if requested
                    if (shouldPlay) {
                        player.play()
                        transitionToState(InternalState.PLAYING)
                    } else {
                        player.pause()
                        transitionToState(InternalState.READY)
                    }

                    forwardingPlayer.suppressPlaybackEnded = false

                    // Start position updates
                    startPositionUpdates()

                    // Eagerly load audio metadata for auto crossfade calculations
                    // so it's available when position updates check the trigger threshold
                    if (crossfadeEnabled && crossfadeDurationMs == DataStoreManager.CROSSFADE_DURATION_AUTO) {
                        loadAudioMetaIfNeeded(videoId)
                    }

                    // Trigger precaching
                    triggerPrecachingInternal()
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    Logger.e(TAG, "Load track error: ${e.message}", e)
                    forwardingPlayer.suppressPlaybackEnded = false
                    transitionToState(InternalState.ERROR)
                }
            }
    }

    // ========== Internal: Player Listener Management ==========
    // Equivalent to setupPlayerListenersInternal / cleanupBusListenersInternal

    /**
     * Setup Player.Listener on the given player.
     * First removes any existing listener from the old player (like cleanupBusListenersInternal),
     * then creates and attaches a new listener to the given player.
     *
     * This is the KEY crossfade mechanism:
     * When crossfade starts, the listener is moved from old player to new player.
     * The old player's STATE_ENDED event is then ignored (no listener to handle it).
     */
    private fun setupPlayerListenerInternal(player: ExoPlayer) {
        // Clean up old listener first
        cleanupPlayerListenerInternal()

        val listener =
            object : Player.Listener {
                override fun onPlayWhenReadyChanged(
                    playWhenReady: Boolean,
                    reason: Int,
                ) {
                    if (!playWhenReady &&
                        reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS &&
                        player == currentPlayer &&
                        android.os.SystemClock.elapsedRealtime() - lastPlayerSwapAtMs < SWAP_FOCUS_GRACE_MS
                    ) {
                        lastPlayerSwapAtMs = 0L // un solo intento por relevo
                        Logger.w(TAG, "Audio focus lost right after player swap, resuming")
                        android.os.Handler(player.applicationLooper).postDelayed(
                            { if (player == currentPlayer) player.play() },
                            250,
                        )
                    }
                    // Fase 1 instrumentation (see PROMPT_02 Playback Transition Report). This is
                    // the RAW ExoPlayer event — MediaPlayerListener (the domain-layer
                    // abstraction) doesn't propagate playWhenReady changes on their own, only
                    // derived isPlaying changes, so this is the only place this specific signal
                    // is visible at all.
                    Logger.d(
                        "PB_TRACE",
                        "t=${java.time.Instant.now()} thread=${Thread.currentThread().name} " +
                            "CrossfadeExoPlayerAdapter.onPlayWhenReadyChanged($playWhenReady, reason=$reason) | " +
                            "internalState=$internalState internalPlayWhenReady=$internalPlayWhenReady " +
                            "isCurrentPlayer=${player == currentPlayer} song=${player.currentMediaItem?.mediaId}",
                    )
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    when (playbackState) {
                        Player.STATE_ENDED -> {
                            Logger.d(TAG, "End of stream reached")
                            if (hasNextMediaItem()) {
                                forwardingPlayer.suppressPlaybackEnded = true
                                transitionToState(InternalState.PREPARING)
                            } else {
                                transitionToState(InternalState.ENDED)
                            }
                            handleTrackEndInternal()
                        }

                        Player.STATE_READY -> {
                            // Always clear loading state when ExoPlayer is ready
                            // (handles both initial load AND mid-playback rebuffer)
                            if (cachedIsLoading && player == currentPlayer) {
                                cachedIsLoading = false
                                listeners.forEach { it.onIsLoadingChanged(false) }
                            }
                            // Duration should be available now
                            val dur = player.duration
                            if (dur > 0) cachedDuration = dur
                            // FIX: el contador de reintentos ya NO se resetea en
                            // STATE_READY (tras una recarga llega READY enseguida, desde
                            // el caché, aunque vaya a volver a fallar en el mismo punto:
                            // bucle infinito de reintentos). Se resetea en
                            // startPositionUpdates() tras avanzar de verdad.
                        }

                        Player.STATE_BUFFERING -> {
                            // Playback is stalled waiting for data — report buffering
                        }
                    }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (player != currentPlayer) {
                        Logger.d(TAG, "Ignoring onPlaybackStateChanged from non-current player")
                        return
                    }
                    if (isPlaying) {
                        if (internalState != InternalState.PLAYING) {
                            transitionToState(InternalState.PLAYING)
                            notifyEqualizerIntent(true)
                        }
                    } else {
                        if (internalState == InternalState.PLAYING) {
                            if (!player.playWhenReady) {
                                transitionToState(InternalState.PAUSED)
                                notifyEqualizerIntent(false)
                            }
                        }
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    // FIX: errores del player ENTRANTE durante el crossfade (antes se
                    // descartaban todos por el chequeo de abajo).
                    if (isCrossfading && player === secondaryPlayer) {
                        handleIncomingCrossfadePlayerError(error)
                        return
                    }
                    if (player != currentPlayer) {
                        Logger.d(TAG, "Ignoring onPlayerError from non-current player")
                        return
                    }
                    handleCurrentPlayerError(error)
                }

                override fun onIsLoadingChanged(isLoading: Boolean) {
                    // ExoPlayer reports isLoading=true during normal background buffer refill,
                    // not just when playback is stalled. Only propagate loading=true when
                    // playback is actually stalled (STATE_BUFFERING) AND the player intends
                    // to play. Ignore buffering events while paused to avoid showing
                    // a loading spinner when the user has explicitly paused.
                    val isPlaybackStalled = isLoading && player.playbackState == Player.STATE_BUFFERING && player.playWhenReady
                    val isCurrentPlayer = player == currentPlayer
                    Logger.d(TAG, "onIsLoadingChanged: isLoading=$isLoading, isPlaybackStalled=$isPlaybackStalled, isCurrentPlayer=$isCurrentPlayer")
                    if (cachedIsLoading != isPlaybackStalled && isCurrentPlayer) {
                        cachedIsLoading = isPlaybackStalled
                        listeners.forEach { it.onIsLoadingChanged(isPlaybackStalled) }
                    }
                }

                override fun onTracksChanged(tracks: Tracks) {
                    if (player != currentPlayer) {
                        Logger.d(TAG, "Ignoring onPlaybackStateChanged from non-current player")
                        return
                    }
                    val genericTracks = tracks.toGenericTracks()
                    listeners.forEach { it.onTracksChanged(genericTracks) }
                }

                override fun onEvents(
                    player: Player,
                    events: Player.Events,
                ) {
                    if (player != currentPlayer) {
                        Logger.d(TAG, "Ignoring onPlaybackStateChanged from non-current player")
                        return
                    }
                    // PROMPT_02/06 instrumentation: merged into this pre-existing onEvents
                    // instead of a second override (Kotlin doesn't allow two `onEvents` overrides
                    // with the same signature in one Player.Listener — a duplicate was
                    // mistakenly added here in the PROMPT_02 pass and is fixed by this merge).
                    Logger.d(
                        "PB_TRACE",
                        "t=${java.time.Instant.now()} thread=${Thread.currentThread().name} " +
                            "CrossfadeExoPlayerAdapter.onEvents(${(0 until events.size()).map { events.get(it) }}) | " +
                            "isCurrentPlayer=${player == currentPlayer}",
                    )
                    val shouldBePlaying =
                        !(player.playbackState == Player.STATE_ENDED || !player.playWhenReady)
                    if (events.containsAny(
                            Player.EVENT_PLAYBACK_STATE_CHANGED,
                            Player.EVENT_PLAY_WHEN_READY_CHANGED,
                            Player.EVENT_IS_PLAYING_CHANGED,
                            Player.EVENT_POSITION_DISCONTINUITY,
                        )
                    ) {
                        if (shouldBePlaying) {
                            listeners.forEach { it.shouldOpenOrCloseEqualizerIntent(true) }
                        } else {
                            listeners.forEach { it.shouldOpenOrCloseEqualizerIntent(false) }
                        }
                    }
                }
            }

        player.addListener(listener)
        activePlayerListener = listener
    }

    /**
     * Clean up active player listener from whichever player has it.
     * During crossfade the listener is on secondaryPlayer, not currentPlayer.
     */
    private fun cleanupPlayerListenerInternal() {
        activePlayerListener?.let { listener ->
            currentPlayer?.removeListener(listener)
            secondaryPlayer?.removeListener(listener)
        }
        activePlayerListener = null
    }

    // ========== Internal: Player Cleanup ==========

    private fun cleanupPlayerInternal(player: ExoPlayer) {
        try {
            player.stop()
            player.release()
        } catch (e: Exception) {
            Logger.w(TAG, "Error cleaning up player: ${e.message}")
        }
    }

    private fun cleanupCurrentPlayerInternal() {
        stopPositionUpdates()
        cleanupPlayerListenerInternal()

        // Cancel any ongoing crossfade
        crossfadeJob?.cancel()
        crossfadeJob = null
        setCrossfading(false)

        currentPlayer?.let { cleanupPlayerInternal(it) }
        currentPlayer = null
    }

    // ========== Internal: Track End ==========

    /**
     * Handle track end - mirrors GstreamerPlayerAdapter.handleTrackEndInternal()
     */
    private fun handleTrackEndInternal() {
        Logger.d(
            "PB_TRACE",
            "t=${java.time.Instant.now()} thread=${Thread.currentThread().name} " +
                "CrossfadeExoPlayerAdapter.handleTrackEndInternal() | internalPlayWhenReady=$internalPlayWhenReady " +
                "repeatMode=$internalRepeatMode crossfadeEnabled=$crossfadeEnabled index=$localCurrentMediaItemIndex",
        )
        // Check if crossfade should be used. Nunca durante una sesión Cast
        // (Fase 6 del plan): el crossfade asume dos ExoPlayer locales, y
        // durante Cast el audio real lo maneja el CastPlayer, no ellos.
        val shouldCrossfade =
            !isCastingActive &&
                crossfadeEnabled &&
                hasNextMediaItem() &&
                !isCrossfading

        if (shouldCrossfade) {
            val nextIndex = getNextMediaItemIndex()
            triggerCrossfadeTransition(nextIndex)
        } else {
            // Original behavior
            when (internalRepeatMode) {
                PlayerConstants.REPEAT_MODE_ONE -> {
                    seekTo(localCurrentMediaItemIndex, 0)
                }

                PlayerConstants.REPEAT_MODE_ALL -> {
                    if (hasNextMediaItem()) {
                        seekToNext()
                    }
                }

                else -> {
                    if (localCurrentMediaItemIndex < playlist.size - 1) {
                        seekToNext()
                    } else {
                        notifyEqualizerIntent(false)
                    }
                }
            }
        }
    }

    // ========== Internal: Crossfade ==========

    /**
     * Trigger crossfade to next track.
     * Mirrors GstreamerPlayerAdapter.triggerCrossfadeTransition()
     *
     * Key mechanism: [setupPlayerListenerInternal] moves the active listener
     * from the current player to the next player. The old player's STATE_ENDED
     * event is then ignored (no listener to fire).
     */
    /**
     * Espera hasta que [player] llegue realmente a [Player.STATE_READY] (o a un
     * estado terminal como ENDED/error, para no bloquear indefinidamente), con un
     * timeout de seguridad de [timeoutMs]. Si ya está en READY, retorna al toque.
     *
     * Esto es lo que le faltaba al crossfade de Android: antes se asumía "listo"
     * apenas se llamaba `prepare()`, sin confirmar el estado real del player.
     */
    private suspend fun awaitPlayerReady(
        player: ExoPlayer,
        timeoutMs: Long = READY_WAIT_TIMEOUT_MS,
    ) {
        if (player.playbackState == Player.STATE_READY) return

        withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Unit> { continuation ->
                val readyListener =
                    object : Player.Listener {
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            when (playbackState) {
                                Player.STATE_READY, Player.STATE_ENDED, Player.STATE_IDLE -> {
                                    player.removeListener(this)
                                    if (continuation.isActive) continuation.resume(Unit)
                                }
                                else -> Unit
                            }
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            player.removeListener(this)
                            if (continuation.isActive) continuation.resume(Unit)
                        }
                    }
                player.addListener(readyListener)
                continuation.invokeOnCancellation { player.removeListener(readyListener) }
                // El estado pudo cambiar a READY entre el chequeo de arriba y el
                // addListener recién hecho — sin este re-chequeo quedaría esperando
                // un callback que ya pasó.
                if (player.playbackState == Player.STATE_READY) {
                    player.removeListener(readyListener)
                    if (continuation.isActive) continuation.resume(Unit)
                }
            }
        }
        // Si hay timeout, seguimos igual: preferimos un crossfade que arranque un
        // poco antes de estar 100% listo (peor caso: el problema original, pero
        // acotado a un escenario límite) a un crossfade que jamás dispare porque
        // STATE_READY no llegó por algún motivo inesperado.
    }

    private fun triggerCrossfadeTransition(nextIndex: Int) {
        if (nextIndex !in playlist.indices || isCrossfading) return

        // ROOT CAUSE FIX (mismo patrón que seekTo() — ver el comentario ahí
        // sobre el bug "next song ends up Paused"): esta función puede
        // tardar (awaitPlayerReady + carga de metadata AutoMix + espera de
        // red), todo ANTES de que crossfadeJob quede asignado (recién se
        // asignaba dentro de performCrossfade, varias líneas más abajo).
        // Durante esa ventana, un pause() del usuario (o de un comando de
        // MediaSession/Bluetooth) no tenía ningún job real para cancelar
        // (crossfadeJob seguía null o apuntando a un job viejo ya
        // terminado), así que la transición seguía su curso y llamaba
        // nextPlayer.play() sin condición — igual que el bug ya
        // documentado en seekTo(), pero sin el fix. Capturar
        // internalPlayWhenReady acá, sincrónicamente, en el mismo thread
        // que decide iniciar el crossfade (ExoPlayer's STATE_ENDED
        // callback o el chequeo periódico de posición, ambos evidencia
        // directa de que se estaba reproduciendo), cierra la misma
        // ventana de carrera para el camino de crossfade.
        val shouldPlay = internalPlayWhenReady
        Logger.d(
            "PB_TRACE",
            "t=${java.time.Instant.now()} thread=${Thread.currentThread().name} " +
                "CrossfadeExoPlayerAdapter.triggerCrossfadeTransition(index=$nextIndex) shouldPlay captured synchronously = $shouldPlay",
        )

        if (!shouldPlay) {
            // Fading volume in/out only makes sense while actually listening.
            // Falls back to the plain (non-crossfade) path, which already
            // respects shouldPlay=false correctly (loads the next track
            // paused, no play() call at all).
            seekTo(nextIndex, 0)
            return
        }

        setCrossfading(true)
        crossfadeJob?.cancel()
        crossfadeJob =
            coroutineScope.launch {
            try {
                val nextMediaItem = playlist[nextIndex]
                val nextVideoId = nextMediaItem.mediaId

                Logger.d(TAG, "Starting crossfade to track $nextIndex")

                // Get or create secondary player
                // FIX: mismo descarte de precacheados fallidos que en loadAndPlayTrackInternal.
                val cachedPlayerEntry =
                    precachedPlayers.remove(nextVideoId)?.let { entry ->
                        if (isPrecachedPlayerUsable(entry.player)) {
                            entry
                        } else {
                            Logger.w(TAG, "Crossfade: discarding failed precached player for $nextVideoId")
                            cleanupPlayerInternal(entry.player)
                            null
                        }
                    }
                val nextPlayer: ExoPlayer
                val nextFilter: CrossfadeFilterAudioProcessor?
                if (cachedPlayerEntry?.player != null) {
                    nextPlayer = cachedPlayerEntry.player
                    nextFilter = cachedPlayerEntry.filter
                } else {
                    val pwf =
                        createExoPlayerInstance(
                            handleAudioFocus = false,
                            bufferForPlaybackMs = CROSSFADE_BUFFER_FOR_PLAYBACK_MS,
                        )
                    nextPlayer = pwf.player
                    nextFilter = pwf.filter
                    nextPlayer.setMediaItem(nextMediaItem.toMedia3MediaItem())
                    nextPlayer.prepare()
                }

                // WAVORA CROSSFADE FIX (Objetivo 2 — causa raíz del "micro corte +
                // traba de un par de segundos" al empezar cada track nuevo):
                //
                // Antes, `nextPlayer.play()` se llamaba inmediatamente después de
                // conseguir el player (precacheado o nuevo), sin verificar en ningún
                // punto que ExoPlayer hubiera llegado realmente a STATE_READY. La
                // única señal de "¿está listo?" era que el player estuviera en el
                // mapa `precachedPlayers` — pero esa entrada se agrega apenas se
                // llama `prepare()` (fire-and-forget, asíncrono), no cuando el
                // player terminó de bufferizar. Sumado a que el `DefaultLoadControl`
                // de estos players usa `bufferForPlaybackMs = 0`, ExoPlayer podía
                // arrancar a reproducir con prácticamente nada bufferizado,
                // produciendo un underrun audible durante los primeros segundos.
                //
                // El adapter de Desktop (`VlcPlayerAdapter`) ya tenía este mismo
                // problema resuelto (espera la señal real `playing()` de VLC antes
                // de desmutear) — esto es el equivalente para Media3/ExoPlayer:
                // esperamos la señal real STATE_READY, con un timeout de seguridad
                // para no colgar el crossfade si por lo que sea nunca llega.
                awaitPlayerReady(nextPlayer)

                // FIX: awaitPlayerReady() también retorna si el player FALLÓ (IDLE/error).
                // Antes se seguía igual: se le pasaba el listener, se le daba play() y
                // el fundido promovía un player muerto (silencio sin evento de error).
                // Ahora se aborta el crossfade y se carga la pista con una URL nueva.
                if (!isPrecachedPlayerUsable(nextPlayer)) {
                    Logger.w(
                        TAG,
                        "Crossfade: next player failed while preparing " +
                            "(${nextPlayer.playerError?.errorCodeName}) — falling back to plain transition",
                    )
                    cleanupPlayerInternal(nextPlayer)
                    streamRepository.invalidateFormat(nextVideoId)
                    streamRepository.invalidateFormat("${com.wavora.common.MERGING_DATA_TYPE.VIDEO}$nextVideoId")
                    setCrossfading(false)
                    seekTo(nextIndex, 0)
                    return@launch
                }

                // Setup secondary player
                secondaryPlayer = nextPlayer
                secondaryPlayerFilter = nextFilter
                // *** KEY: Move our custom listener from current to next player ***
                setupPlayerListenerInternal(nextPlayer)
                // Playback parameters applied below after AutoMix ratios are calculated
                nextPlayer.skipSilenceEnabled = internalSkipSilence
                nextPlayer.volume = 0f

                // === CRITICAL ORDER for MediaSession notification ===
                // 1. Swap ForwardingPlayer BEFORE play()
                //    This moves MediaSession's Player.Listener to nextPlayer.
                //    If we play() first, MediaSession misses onIsPlayingChanged and
                //    onMediaItemTransition events (they fire before its listener is attached).
                forwardingPlayer.swapDelegate(nextPlayer)

                // 2. Now play - MediaSession's listener is attached and receives state change events
                nextPlayer.play()

                forwardingPlayer.suppressPlaybackEnded = false

                // 3. Force MediaSession to update notification metadata
                //    Even though play() triggers onIsPlayingChanged (which causes MediaSession
                //    to re-query player state), the onMediaItemTransition event was missed
                //    (MediaItem was set during precache, before the swap).
                //    This explicitly notifies MediaSession about the new track metadata.
                forwardingPlayer.notifyMediaItemChanged()

                // Capture current video ID BEFORE advancing localCurrentMediaItemIndex
                val currentVideoId = playlist.getOrNull(localCurrentMediaItemIndex)?.mediaId ?: ""

                // Lazily load AutoMix metadata from NewFormatEntity if not in cache
                val isAutoMode = crossfadeDurationMs == DataStoreManager.CROSSFADE_DURATION_AUTO
                if (isAutoMode) {
                    loadAudioMetaIfNeeded(currentVideoId)
                    loadAudioMetaIfNeeded(nextVideoId)
                }
                val resolvedConfigDurationMs =
                    if (isAutoMode) {
                        resolveAutoCrossfadeDurationMs(currentVideoId, nextVideoId)
                    } else {
                        crossfadeDurationMs
                    }
                val bpmSpeedRatio = if (isAutoMode) calculateBpmSpeedRatio(currentVideoId, nextVideoId) else 1.0f
                val keyPitchRatio = if (isAutoMode) calculateKeyPitchRatio(currentVideoId, nextVideoId) else 1.0f

                // Incoming player plays at natural speed/pitch — only the outgoing
                // player is adjusted to match the incoming track during crossfade.
                nextPlayer.playbackParameters =
                    PlaybackParameters(internalPlaybackSpeed, internalPlaybackPitch)

                // Update now playing IMMEDIATELY (store from-index for cancel scenarios)
                crossfadeFromIndex = localCurrentMediaItemIndex
                localCurrentMediaItemIndex = nextIndex

                // Notify our custom listeners IMMEDIATELY (UI updates to new track)
                listeners.forEach {
                    it.onMediaItemTransition(
                        nextMediaItem,
                        PlayerConstants.MEDIA_ITEM_TRANSITION_REASON_AUTO,
                    )
                }

                Logger.d(TAG, "Now playing updated to track $nextIndex during crossfade")

                // Calculate effective crossfade duration based on ACTUAL remaining time.
                // If the secondary player wasn't precached, URL resolution + buffering may
                // have consumed part of the crossfade window. Use the lesser of configured
                // duration and actual remaining time so the animation ends when the old track does.
                val actualTimeRemaining =
                    currentPlayer?.let { player ->
                        val dur = player.duration
                        val pos = player.currentPosition
                        // Divide by playback speed: at 2x speed, remaining wall-clock time is halved
                        val speed = internalPlaybackSpeed.coerceAtLeast(0.1f)
                        if (dur > 0 && pos >= 0) ((dur - pos) / speed).toLong() else resolvedConfigDurationMs.toLong()
                    } ?: resolvedConfigDurationMs.toLong()

                val effectiveCrossfadeDurationMs =
                    minOf(resolvedConfigDurationMs.toLong(), actualTimeRemaining)
                        .coerceAtLeast(1000L)
                        .toInt()

                Logger.d(
                    TAG,
                    "Crossfade duration: configured=${resolvedConfigDurationMs}ms (auto=$isAutoMode), " +
                        "bpmRatio=$bpmSpeedRatio, pitchRatio=$keyPitchRatio, " +
                        "actualRemaining=${actualTimeRemaining}ms, effective=${effectiveCrossfadeDurationMs}ms",
                )

                // Perform crossfade animation with effective duration and AutoMix parameters
                performCrossfade(nextIndex, nextPlayer, effectiveCrossfadeDurationMs, bpmSpeedRatio, keyPitchRatio)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Logger.e(TAG, "Crossfade error: ${e.message}", e)
                setCrossfading(false)
                // Fallback to normal transition
                seekTo(nextIndex, 0)
            }
        }
    }

    /**
     * S-curve (sigmoid) function for DJ filter crossfade timing.
     * Keeps both tracks near full spectrum at the start and end,
     * with a steep transition in the middle — like a real DJ mixer crossfader.
     *
     * k controls steepness: higher = sharper transition.
     * k=6 gives a gentle S-curve: ~8-92% of duration covers the sweep,
     * keeping a subtle onset/ending without harsh "slam" in the middle.
     */
    private fun sigmoid(
        t: Float,
        k: Float = DJ_FILTER_SIGMOID_K,
    ): Float = 1.0f / (1.0f + exp(-k * (t - 0.5f)))

    /**
     * Exponential interpolation between two values.
     * Frequency perception is logarithmic, so this produces a natural-sounding sweep.
     */
    private fun exponentialInterpolate(
        start: Float,
        end: Float,
        t: Float,
    ): Float {
        if (start <= 0f || end <= 0f) return end
        return exp(ln(start) + (ln(end) - ln(start)) * t).toFloat()
    }

    /**
     * Perform the actual crossfade animation.
     * Mirrors GstreamerPlayerAdapter.performCrossfade()
     *
     * @param effectiveDurationMs The actual crossfade duration to use. May be shorter than
     *   the configured [crossfadeDurationMs] if URL resolution / buffering consumed
     *   part of the crossfade window.
     * @param targetSpeedRatio BPM-based speed ratio for incoming track (1.0 = no adjustment).
     *   Ramps from this value to 1.0 during crossfade so the track plays at natural speed after.
     * @param targetPitchRatio Key-based pitch ratio for incoming track (1.0 = no adjustment).
     *   Ramps from this value to 1.0 during crossfade.
     */
    private suspend fun performCrossfade(
        nextIndex: Int,
        nextPlayer: ExoPlayer,
        effectiveDurationMs: Int,
        targetSpeedRatio: Float = 1.0f,
        targetPitchRatio: Float = 1.0f,
    ) {
        val steps = 50 // 50 steps for smooth transition
        val delayPerStep = (effectiveDurationMs / steps).coerceAtLeast(20) // min 20ms per step
        val targetVolume = internalVolume
        val useDjFilter = djCrossfadeEnabled
        val useAutoMixRamp = targetSpeedRatio != 1.0f || targetPitchRatio != 1.0f
        Logger.d(
            TAG,
            "Crossfade animation: ${effectiveDurationMs}ms, $steps steps, ${delayPerStep}ms/step, " +
                "dj=$useDjFilter, autoMix=$useAutoMixRamp (speed=$targetSpeedRatio, pitch=$targetPitchRatio)",
        )

        // Setup DJ filters before starting animation
        if (useDjFilter) {
            currentPlayerFilter?.let { filter ->
                filter.filterType = BiquadFilter.FilterType.LOW_PASS
                filter.cutoffFrequencyHz = LPF_START_HZ
                filter.enabled = true
            }
            secondaryPlayerFilter?.let { filter ->
                filter.filterType = BiquadFilter.FilterType.HIGH_PASS
                filter.cutoffFrequencyHz = HPF_START_HZ
                filter.enabled = true
            }
        }

        // Track last quantized speed/pitch to avoid redundant PlaybackParameters updates
        var lastOutgoingSpeed = -1f
        var lastOutgoingPitch = -1f

        // Front-loaded BPM/pitch ramp portion (fraction of crossfade duration).
        // Speed/pitch reach target within the first [BPM_RAMP_PORTION] of crossfade,
        // then HOLD for the remainder so both tracks share the same effective BPM
        // throughout the audible overlap.
        val bpmRampPortion = BPM_RAMP_PORTION

        crossfadeJob?.cancel()
        crossfadeJob =
            coroutineScope.launch {
                try {
                    for (step in 0..steps) {
                        if (!isActive) break

                        val progress = step.toFloat() / steps

                        // Equal-power crossfade (cos/sin curves) instead of linear.
                        // Human loudness perception is logarithmic — linear volume fade makes
                        // the outgoing track "die" perceptually around the midpoint while
                        // incoming hasn't filled in yet, leaving an audible gap.
                        // cos²(θ) + sin²(θ) = 1 → total acoustic power stays constant across
                        // the blend, so the listener perceives a smooth handoff with the
                        // outgoing remaining audible long enough for the DJ filter sweep
                        // to register.
                        val fadeAngle = (progress * PI / 2).toFloat()

                        // Fade out current player (old track): cos curve, slow at start, fast at end
                        val fadeOutVolume = targetVolume * cos(fadeAngle)
                        currentPlayer?.volume = fadeOutVolume

                        // Fade in next player (new track): sin curve, fast at start, slow at end
                        val fadeInVolume = targetVolume * sin(fadeAngle)
                        nextPlayer.volume = fadeInVolume

                        // DJ-style filter sweep (alongside volume)
                        // S-curve (sigmoid) on time axis: holds flat at start/end,
                        // transitions steeply in the middle — mimics a real DJ mixer
                        // crossfader where both tracks briefly overlap at full spectrum.
                        // Exponential interpolation on frequency axis preserves
                        // logarithmic hearing perception for a natural-sounding sweep.
                        if (useDjFilter) {
                            val filterProgress = sigmoid(progress)

                            // Outgoing: LPF sweeps 20kHz → 200Hz
                            currentPlayerFilter?.cutoffFrequencyHz =
                                exponentialInterpolate(LPF_START_HZ, LPF_END_HZ, filterProgress)

                            // Incoming: HPF sweeps 8kHz → 20Hz
                            secondaryPlayerFilter?.cutoffFrequencyHz =
                                exponentialInterpolate(HPF_START_HZ, HPF_END_HZ, filterProgress)
                        }

                        // AutoMix: only adjust the OUTGOING (previous) player to match
                        // the incoming track. The incoming player stays at natural speed/pitch.
                        //
                        // Front-loaded ramp: outgoing speed/pitch reach target within the
                        // first [bpmRampPortion] of crossfade, then HOLD at target for the
                        // remainder. This way the bulk of the audible blend plays at matched
                        // BPM (DJ-style beat alignment) instead of catching up only at the
                        // very end when outgoing volume is already 0.
                        //
                        // Quantize to SPEED_PITCH_STEP to avoid SonicAudioProcessor popping
                        // from too-frequent micro-adjustments.
                        if (useAutoMixRamp) {
                            val linearRamp =
                                if (bpmRampPortion <= 0f) {
                                    1f
                                } else {
                                    (progress / bpmRampPortion).coerceAtMost(1f)
                                }
                            // Smoothstep S-curve: slow→fast→slow (3t²−2t³)
                            val rampProgress = linearRamp * linearRamp * (3f - 2f * linearRamp)
                            val rawOutSpeed = lerp(1.0f, targetSpeedRatio, rampProgress)
                            val rawOutPitch = lerp(1.0f, targetPitchRatio, rampProgress)
                            val qOutSpeed = quantize(rawOutSpeed * internalPlaybackSpeed)
                            val qOutPitch = quantize(rawOutPitch * internalPlaybackPitch)

                            if (qOutSpeed != lastOutgoingSpeed || qOutPitch != lastOutgoingPitch) {
                                currentPlayer?.playbackParameters = PlaybackParameters(qOutSpeed, qOutPitch)
                                lastOutgoingSpeed = qOutSpeed
                                lastOutgoingPitch = qOutPitch
                            }
                        }

                        delay(delayPerStep.toLong())
                    }

                    // Transition complete
                    finalizeCrossfade(nextIndex, nextPlayer)
                } catch (e: CancellationException) {
                    Logger.d(TAG, "Crossfade cancelled")
                    // Cleanup DJ filters
                    currentPlayerFilter?.enabled = false
                    secondaryPlayerFilter?.enabled = false
                    // Restore outgoing player's speed/pitch to natural
                    currentPlayer?.playbackParameters =
                        PlaybackParameters(internalPlaybackSpeed, internalPlaybackPitch)
                    // Cleanup player
                    nextPlayer.release()
                    secondaryPlayer = null
                    secondaryPlayerFilter = null
                    setCrossfading(false)
                }
            }
    }

    // ========== AutoMix Public API ==========

    /**
     * Audio analysis metadata for a song, populated from Tidal search response.
     */
    data class SongAudioMeta(
        val bpm: Int?,
        val key: String?,
        val keyScale: String?, // "MAJOR" or "MINOR"
    )

    /**
     * Update the audio analysis metadata cache for a song.
     * Called externally when Tidal 320kbps stream is fetched and BPM/key data is available.
     * Data is used by Auto crossfade mode for beat-quantized duration, BPM matching, and key matching.
     */
    fun updateSongAudioMeta(
        videoId: String,
        bpm: Int?,
        key: String?,
        keyScale: String?,
    ) {
        if (bpm != null || key != null) {
            audioMetaCache[videoId] = SongAudioMeta(bpm, key, keyScale)
            Logger.d(TAG, "AutoMix meta updated: videoId=$videoId, bpm=$bpm, key=$key $keyScale")
        }
    }

    // ========== AutoMix Internal Logic ==========

    /**
     * Lazily load audio analysis metadata from NewFormatEntity if not already in cache.
     * Called before AutoMix calculations to ensure metadata is available.
     */
    private suspend fun loadAudioMetaIfNeeded(videoId: String) {
        if (videoId.isBlank() || audioMetaCache.containsKey(videoId)) return
        try {
            val format = streamRepository.getNewFormat(videoId).firstOrNull()
            if (format == null) {
                Logger.d(TAG, "AutoMix meta: no NewFormatEntity found for videoId=$videoId")
                return
            }
            if (format.bpm != null || format.musicKey != null) {
                audioMetaCache[videoId] = SongAudioMeta(format.bpm, format.musicKey, format.keyScale)
                Logger.d(TAG, "AutoMix meta loaded: videoId=$videoId, bpm=${format.bpm}, key=${format.musicKey} ${format.keyScale}")
            } else {
                Logger.d(TAG, "AutoMix meta: format exists but no bpm/key data for videoId=$videoId")
            }
        } catch (e: Exception) {
            Logger.w(TAG, "Failed to load AutoMix meta for $videoId: ${e.message}")
        }
    }

    /**
     * Linear interpolation between two values.
     */
    private fun lerp(
        start: Float,
        end: Float,
        t: Float,
    ): Float = start + (end - start) * t

    /**
     * Quantize a speed/pitch value to the nearest [SPEED_PITCH_STEP] (2%).
     * Prevents SonicAudioProcessor from resetting on micro-adjustments that
     * cause audible popping/clicking artifacts.
     */
    private fun quantize(value: Float): Float = (Math.round(value / SPEED_PITCH_STEP) * SPEED_PITCH_STEP)

    /**
     * Get BPM-adaptive target duration for auto crossfade.
     * Linear interpolation: BPM 70 → 35s, BPM 170 → 12s.
     * Slower songs get longer crossfade (like Apple Music AutoMix ~30s average).
     */
    private fun getAutoTargetDurationMs(bpm: Int): Double {
        val clampedBpm = bpm.coerceIn(70, 170)
        // Linear interpolation: BPM 70 → 30s, BPM 170 → 7s
        return 30000.0 - (clampedBpm - 70) * 230.0
    }

    /**
     * Resolve the crossfade duration for Auto mode based on BPM, BPM gap, and key gap.
     *
     * Algorithm:
     * 1. Base duration from current BPM (slow → longer, fast → shorter)
     * 2. BPM gap factor: larger tempo difference → longer crossfade to smooth transition
     * 3. Key gap factor: larger Camelot distance → longer crossfade to mask harmonic clash
     * 4. Quantize to beat boundaries, clamp to safe range
     */
    private fun resolveAutoCrossfadeDurationMs(
        currentVideoId: String,
        nextVideoId: String,
    ): Int {
        val currentBpm = audioMetaCache[currentVideoId]?.bpm
        val nextBpm = audioMetaCache[nextVideoId]?.bpm
        if (currentBpm == null || nextBpm == null) return AUTO_FALLBACK_DURATION_MS
        if (currentBpm <= 0 || nextBpm <= 0) return AUTO_FALLBACK_DURATION_MS

        val beatMs = 60_000.0 / currentBpm
        val baseTargetMs = getAutoTargetDurationMs(currentBpm)

        val bpmGapFactor = calculateBpmGapDurationFactor(currentBpm, nextBpm)
        val keyGapFactor = calculateKeyGapDurationFactor(currentVideoId, nextVideoId)
        val adjustedTargetMs = baseTargetMs * bpmGapFactor * keyGapFactor

        val bestBeatCount =
            BEAT_COUNT_OPTIONS.minByOrNull { abs(it * beatMs - adjustedTargetMs) }
                ?: DEFAULT_BEAT_COUNT
        val duration = (bestBeatCount * beatMs).toInt()

        Logger.d(
            TAG,
            "AutoMix duration: bpm=$currentBpm→$nextBpm, base=${baseTargetMs.toInt()}ms, " +
                "bpmGap=${"%.2f".format(bpmGapFactor)}, keyGap=${"%.2f".format(keyGapFactor)}, " +
                "adjusted=${adjustedTargetMs.toInt()}ms, beats=$bestBeatCount, final=${duration}ms",
        )

        return duration.coerceIn(AUTO_MIN_DURATION_MS, AUTO_MAX_DURATION_MS)
    }

    /**
     * BPM gap → duration multiplier.
     * Normalizes halftime/doubletime (80 vs 160 → effectively same tempo).
     * Linear: 0% gap → 1.0x, 25% gap → 1.5x.
     */
    private fun calculateBpmGapDurationFactor(
        currentBpm: Int,
        nextBpm: Int,
    ): Double {
        if (currentBpm <= 0 || nextBpm <= 0) return 1.0
        var ratio = nextBpm.toDouble() / currentBpm.toDouble()
        while (ratio > 1.5) ratio /= 2.0
        while (ratio < 0.67) ratio *= 2.0
        val gapPercent = abs(1.0 - ratio)
        return 1.0 + gapPercent * BPM_GAP_DURATION_SCALE
    }

    /**
     * Key gap (Camelot distance) → duration multiplier.
     * Compatible keys (dist ≤ 1) need no extension; far keys need longer blend.
     */
    private fun calculateKeyGapDurationFactor(
        currentVideoId: String,
        nextVideoId: String,
    ): Double {
        val currentMeta = audioMetaCache[currentVideoId]
        val nextMeta = audioMetaCache[nextVideoId]
        val currentKey = currentMeta?.key ?: return UNKNOWN_GAP_DEFAULT_FACTOR
        val nextKey = nextMeta?.key ?: return UNKNOWN_GAP_DEFAULT_FACTOR

        val currentCamelot = keyToCamelot(currentKey, currentMeta.keyScale) ?: return 1.0
        val nextCamelot = keyToCamelot(nextKey, nextMeta.keyScale) ?: return 1.0

        val dist = camelotDistance(currentCamelot, nextCamelot)
        return when {
            dist <= 1 -> 1.0
            dist == 2 -> 1.1
            dist <= 4 -> 1.25
            else -> 1.4
        }
    }

    /**
     * Calculate the playback speed ratio to match the incoming track's BPM to the current track's BPM.
     * Returns a ratio to apply to the incoming track's speed (e.g., 1.05 = speed up 5%).
     * Handles halftime/doubletime harmonic BPM relationships (e.g., 70 BPM ≈ 140 BPM / 2).
     * Returns 1.0 if no BPM data or the ratio exceeds the safe adjustment range.
     */
    private fun calculateBpmSpeedRatio(
        currentVideoId: String,
        nextVideoId: String,
    ): Float {
        val currentMeta = audioMetaCache[currentVideoId]
        val nextMeta = audioMetaCache[nextVideoId]
        val currentBpm = currentMeta?.bpm
        val nextBpm = nextMeta?.bpm

        if (currentBpm == null || nextBpm == null) {
            Logger.d(
                TAG,
                "AutoMix BPM: missing data - current=$currentBpm (cached=${currentMeta != null}), " +
                    "next=$nextBpm (cached=${nextMeta != null})",
            )
            return 1.0f
        }
        if (currentBpm <= 0 || nextBpm <= 0) return 1.0f

        // Ratio is APPLIED to outgoing player so its effective BPM matches next track.
        //   outgoing_effective_BPM = currentBpm × ratio
        //   want outgoing_effective_BPM = nextBpm
        //   → ratio = nextBpm / currentBpm
        var ratio = nextBpm.toFloat() / currentBpm.toFloat()

        // Normalize halftime/doubletime relationships (e.g., 140/70 → 1.0, 70/140 → 1.0)
        while (ratio > 1.5f) ratio /= 2f
        while (ratio < 0.67f) ratio *= 2f

        Logger.d(TAG, "AutoMix BPM: current=$currentBpm, next=$nextBpm, ratio=${"%.4f".format(ratio)}")

        // Only apply if adjustment is within safe range (avoids unnatural artifacts)
        // Quantize to SPEED_PITCH_STEP to avoid SonicAudioProcessor artifacts
        return if (ratio in BPM_RATIO_MIN..BPM_RATIO_MAX) {
            quantize(ratio)
        } else {
            Logger.d(TAG, "AutoMix BPM: ratio ${"%.4f".format(ratio)} outside safe range [$BPM_RATIO_MIN..$BPM_RATIO_MAX], skipping")
            1.0f
        }
    }

    // ========== Camelot Wheel Key Matching ==========

    /**
     * Camelot Wheel position: number (1-12) + type (minor=A, major=B).
     * Standard DJ key compatibility system — adjacent codes are harmonically compatible.
     */
    private data class CamelotCode(
        val number: Int,
        val isMinor: Boolean,
    ) {
        override fun toString(): String = "$number${if (isMinor) "A" else "B"}"
    }

    /**
     * Map a musical key + scale to its Camelot Wheel code.
     *
     * Camelot Wheel (minor = A, major = B):
     *  1A=Abm  1B=B     |  7A=Dm   7B=F
     *  2A=Ebm  2B=F#    |  8A=Am   8B=C
     *  3A=Bbm  3B=Db    |  9A=Em   9B=G
     *  4A=Fm   4B=Ab    | 10A=Bm  10B=D
     *  5A=Cm   5B=Eb    | 11A=F#m 11B=A
     *  6A=Gm   6B=Bb    | 12A=C#m 12B=E
     */
    private fun keyToCamelot(
        key: String,
        keyScale: String?,
    ): CamelotCode? {
        val semitone = keyToSemitone(key)
        if (semitone < 0) return null

        val isMinor = keyScale?.uppercase()?.contains("MIN") == true

        // Camelot number lookup by chromatic semitone (C=0, C#=1, D=2, ... B=11)
        //                                   C  C# D  D# E  F  F# G  G# A  A# B
        val minorCamelotByPitch = intArrayOf(5, 12, 7, 2, 9, 4, 11, 6, 1, 8, 3, 10)
        val majorCamelotByPitch = intArrayOf(8, 3, 10, 5, 12, 7, 2, 9, 4, 11, 6, 1)

        val number = if (isMinor) minorCamelotByPitch[semitone] else majorCamelotByPitch[semitone]
        return CamelotCode(number, isMinor)
    }

    /**
     * Calculate the Camelot distance between two keys.
     * Considers both the circular number distance (0-6) and type difference (A/B).
     *
     * Compatible transitions (distance <= 1):
     * - Same code (8A->8A): distance 0
     * - Adjacent number, same type (8A->7A, 8A->9A): distance 1
     * - Same number, different type / relative key (8A->8B): distance 1
     *
     * Near-compatible (distance 2, same type):
     * - +-2 same type (8A->10A): 2 semitones apart (whole tone) — safe to shift
     */
    private fun camelotDistance(
        a: CamelotCode,
        b: CamelotCode,
    ): Int {
        val numberDiff = abs(a.number - b.number)
        val circularDist = minOf(numberDiff, 12 - numberDiff)
        val typeDiff = if (a.isMinor != b.isMinor) 1 else 0
        return circularDist + typeDiff
    }

    /**
     * Calculate pitch ratio using Camelot Wheel for musically correct key matching.
     *
     * Tries ±1 then ±2 semitone shifts on the outgoing track and picks the
     * smallest shift that brings Camelot distance ≤ 1 (harmonically compatible).
     * ±1 semitone is nearly imperceptible during crossfade; ±2 is a whole tone.
     * If no small shift achieves compatibility, returns 1.0 (no shift).
     */
    private fun calculateKeyPitchRatio(
        currentVideoId: String,
        nextVideoId: String,
    ): Float {
        val currentMeta = audioMetaCache[currentVideoId]
        val nextMeta = audioMetaCache[nextVideoId]
        val currentKey = currentMeta?.key
        val nextKey = nextMeta?.key

        if (currentKey == null || nextKey == null) {
            Logger.d(
                TAG,
                "AutoMix Key: missing data - currentKey=$currentKey (cached=${currentMeta != null}), " +
                    "nextKey=$nextKey (cached=${nextMeta != null})",
            )
            return 1.0f
        }

        val currentCamelot = keyToCamelot(currentKey, currentMeta.keyScale)
        val nextCamelot = keyToCamelot(nextKey, nextMeta.keyScale)

        if (currentCamelot == null || nextCamelot == null) {
            Logger.d(
                TAG,
                "AutoMix Key: unknown key format - currentKey='$currentKey' ${currentMeta.keyScale}, " +
                    "nextKey='$nextKey' ${nextMeta.keyScale}",
            )
            return 1.0f
        }

        val dist = camelotDistance(currentCamelot, nextCamelot)

        Logger.d(
            TAG,
            "AutoMix Key: current=$currentKey ${currentMeta.keyScale} ($currentCamelot), " +
                "next=$nextKey ${nextMeta.keyScale} ($nextCamelot), camelotDist=$dist",
        )

        if (dist <= 1) {
            Logger.d(TAG, "AutoMix Key: compatible (dist=$dist), no shift")
            return 1.0f
        }

        val currentSemitone = keyToSemitone(currentKey)
        if (currentSemitone < 0) return 1.0f

        val isMinor = currentCamelot.isMinor
        //                                   C  C# D  D# E  F  F# G  G# A  A# B
        val minorCamelotByPitch = intArrayOf(5, 12, 7, 2, 9, 4, 11, 6, 1, 8, 3, 10)
        val majorCamelotByPitch = intArrayOf(8, 3, 10, 5, 12, 7, 2, 9, 4, 11, 6, 1)

        for (shift in intArrayOf(-1, 1, -2, 2)) {
            val shiftedSemitone = (currentSemitone + shift + 12) % 12
            val shiftedNumber =
                if (isMinor) minorCamelotByPitch[shiftedSemitone] else majorCamelotByPitch[shiftedSemitone]
            val shiftedCamelot = CamelotCode(shiftedNumber, isMinor)
            if (camelotDistance(shiftedCamelot, nextCamelot) <= 1) {
                val pitchRatio = exp(ln(2.0) * shift.toDouble() / 12.0).toFloat()
                Logger.d(
                    TAG,
                    "AutoMix Key: shift $shift semitones ($currentCamelot→$shiftedCamelot), " +
                        "ratio=${"%.4f".format(pitchRatio)}",
                )
                return pitchRatio
            }
        }

        Logger.d(TAG, "AutoMix Key: dist=$dist, no safe shift within ±2 semitones")
        return 1.0f
    }

    /**
     * Map a musical key name to its chromatic semitone number (0-11).
     * C=0, C#/Db=1, D=2, ..., B=11. Returns -1 for unknown keys.
     */
    private fun keyToSemitone(key: String): Int =
        when (key.trim()) {
            "C" -> 0
            "C#", "Db" -> 1
            "D" -> 2
            "D#", "Eb" -> 3
            "E" -> 4
            "F" -> 5
            "F#", "Gb" -> 6
            "G" -> 7
            "G#", "Ab" -> 8
            "A" -> 9
            "A#", "Bb" -> 10
            "B" -> 11
            else -> -1
        }

    companion object {
        // Max time to wait for the secondary player to reach STATE_READY before
        // starting a crossfade anyway (safety valve — mirrors the 800ms timeout
        // used by the Desktop/VLC adapter for its equivalent readiness wait).
        private const val READY_WAIT_TIMEOUT_MS = 800L

        // Minimum buffer (ms) required before a crossfade/precache player is
        // allowed to report STATE_READY. Kept modest so precaching still starts
        // fast and doesn't hold multiple players buffering for too long, but high
        // enough that STATE_READY actually means "safe to play without underrun".
        private const val CROSSFADE_BUFFER_FOR_PLAYBACK_MS = 1500

        // Backoff entre reintentos de recarga tras un error (x número de intento).
        private const val RETRY_BACKOFF_BASE_MS = 1000L

        // El contador de reintentos se resetea tras reproducir esto de verdad.
        private const val RETRY_RESET_AFTER_PROGRESS_MS = 10_000L

        // Ticks (de 200 ms) en STATE_IDLE mientras deberíamos sonar antes de recuperar.
        private const val IDLE_WHILE_PLAYING_TICKS = 10

        // AUDIT FIX (Chromecast no avanza sola al terminar la canción):
        // confirmado con logs reales + captura de pantalla (pista de 4:32,
        // se frena en pos=4:31.955) que el CastPlayer de Google, al llegar
        // al final real de la pista, nunca reporta Player.STATE_ENDED - se
        // queda en STATE_READY con isPlaying=false, indistinguible de una
        // pausa manual del lado del código de la app. Como es una
        // limitación del SDK/receiver de Cast (no de este código),
        // onIsPlayingChanged() infiere el fin de pista cuando la
        // reproducción se detiene a menos de este margen del final. 2500ms
        // (no 1500 como en el primer intento) porque ahora se compara contra
        // cachedPosition/cachedDuration, que se actualizan cada 500ms
        // (startCastPositionUpdates) y por lo tanto pueden estar hasta
        // 500ms desactualizados - se deja margen extra para no perder el
        // caso real por ese desfasaje.
        private const val CAST_INFERRED_END_THRESHOLD_MS = 2500L

        // DJ crossfade sigmoid steepness (higher = sharper S-curve transition)
        private const val DJ_FILTER_SIGMOID_K = 6f

        // DJ crossfade filter frequency bounds
        private const val LPF_START_HZ = 20000f // Low-pass starts wide open
        private const val LPF_END_HZ = 200f // Low-pass ends muffled (keeps bass thump like Pioneer DJM)
        private const val HPF_START_HZ = 2000f // High-pass starts lower — incoming track fills in faster
        private const val HPF_END_HZ = 20f // High-pass ends wide open

        // AutoMix constants
        private const val AUTO_FALLBACK_DURATION_MS = 30000 // Default when no BPM data
        private const val AUTO_MIN_DURATION_MS = 20000
        private const val AUTO_MAX_DURATION_MS = 45000
        private val BEAT_COUNT_OPTIONS = intArrayOf(8, 16, 24, 32, 40, 48, 64, 80, 96)
        private const val DEFAULT_BEAT_COUNT = 32
        private const val BPM_RATIO_MIN = 0.75f // Max 25% slower
        private const val BPM_RATIO_MAX = 1.25f // Max 25% faster

        // BPM gap → duration scale: 0% gap → 1.0x, 25% gap → 1.5x
        private const val BPM_GAP_DURATION_SCALE = 2.0

        // Default gap factor when BPM or key data is missing — assume moderate incompatibility
        private const val UNKNOWN_GAP_DEFAULT_FACTOR = 1.25

        // Quantization step for speed/pitch ramp (0.5% = 0.005)
        // Prevents SonicAudioProcessor from popping on micro-adjustments
        private const val SPEED_PITCH_STEP = 0.02f

        // Front-loaded BPM/pitch ramp portion (fraction of crossfade duration).
        // Outgoing tempo reaches target within the first [BPM_RAMP_PORTION] of the
        // crossfade (smoothstep S-curve) and then holds for the remainder.
        private const val BPM_RAMP_PORTION = 0.6f
    }

    /**
     * Finalize crossfade: swap players and cleanup.
     * Mirrors GstreamerPlayerAdapter.finalizeCrossfade()
     */
    private fun finalizeCrossfade(
        nextIndex: Int,
        nextPlayer: ExoPlayer,
    ) {
        Logger.d(TAG, "Crossfade complete, swapping players")

        // Cleanup old current player WITHOUT touching listeners
        // (listeners are already setup for nextPlayer via setupPlayerListenerInternal)
        stopPositionUpdates()

        // Cleanup the old current player manually
        currentPlayer?.let { oldPlayer ->
            try {
                oldPlayer.setAudioAttributes(audioAttributes, false)
                oldPlayer.stop()
                oldPlayer.release()
            } catch (e: Exception) {
                Logger.w(TAG, "Error cleaning up old player: ${e.message}")
            }
        }

        // Disable and reset DJ filters on the new current player (no overhead during normal playback)
        secondaryPlayerFilter?.let { filter ->
            filter.enabled = false
        }
        // Old player's filter is released with the old player (GC'd)

        // Promote secondary to current
        currentPlayer = nextPlayer
        currentPlayerFilter = secondaryPlayerFilter
        secondaryPlayer = null
        secondaryPlayerFilter = null
        // localCurrentMediaItemIndex already updated in triggerCrossfadeTransition()

        // Enable audio focus and headphone-disconnect handling on new current player
        // (salvo que el usuario haya activado "ignorar audio focus")
        lastPlayerSwapAtMs = android.os.SystemClock.elapsedRealtime()
        nextPlayer.setAudioAttributes(audioAttributes, !ignoreAudioFocusLossEnabled)
        nextPlayer.setHandleAudioBecomingNoisy(!ignoreAudioFocusLossEnabled)

        // Ensure correct volume and playback parameters
        currentPlayer?.volume = internalVolume
        currentPlayer?.playbackParameters = PlaybackParameters(internalPlaybackSpeed, internalPlaybackPitch)
        currentPlayer?.skipSilenceEnabled = internalSkipSilence

        // Reset state
        setCrossfading(false)
        crossfadeFromIndex = -1
        transitionToState(InternalState.PLAYING)

        // Ensure MediaSession notification has correct metadata after crossfade completes.
        // setAudioAttributes() above may cause a brief audio session reset, so re-notify
        // MediaSession to guarantee the notification shows the correct track info.
        forwardingPlayer.notifyMediaItemChanged()

        // Start position tracking
        startPositionUpdates()

        // Trigger next precache
        triggerPrecachingInternal()
    }

    // ========== Google Cast (Fase 5) ==========

    /**
     * Se dispara cuando el usuario conecta un dispositivo Cast. Corta
     * cualquier crossfade en curso (Fase 6), pausa el ExoPlayer local, carga
     * la canción actual en el CastPlayer desde la misma posición, y hace que
     * la MediaSession también hable con el CastPlayer.
     */
    private fun onCastSessionAvailable(cast: CastPlayer) {
        Logger.d(TAG, "Cast session available — switching to CastPlayer")

        // Cortar cualquier crossfade en curso antes de tocar nada más.
        crossfadeJob?.cancel()
        crossfadeJob = null
        currentPlayerFilter?.enabled = false
        secondaryPlayerFilter?.enabled = false
        setCrossfading(false)

        stopPositionUpdates()

        val resumePositionMs = currentPlayer?.currentPosition ?: cachedPosition
        val wasPlaying = internalState == InternalState.PLAYING

        currentPlayer?.pause()

        isCastingActive = true
        setupCastPlayerListenerInternal(cast)

        // Rutea automáticamente a la rama de Cast de loadAndPlayTrackInternal,
        // porque isCastingActive ya es true acá.
        loadAndPlayTrackInternal(localCurrentMediaItemIndex, resumePositionMs, wasPlaying)

        forwardingPlayer.swapDelegate(cast)
        startCastPositionUpdates(cast)
    }

    /**
     * Se dispara cuando el usuario desconecta la sesión Cast (o se cae la
     * conexión). Vuelve a reproducir localmente desde la misma posición.
     */
    private fun onCastSessionUnavailable(cast: CastPlayer) {
        Logger.d(TAG, "Cast session unavailable — switching back to local player")

        val resumePositionMs = cast.currentPosition.coerceAtLeast(0L)
        val wasPlaying = cast.isPlaying

        stopCastPositionUpdates()
        cleanupCastPlayerListenerInternal(cast)

        isCastingActive = false

        // Rutea al camino local normal, porque isCastingActive ya es false
        // acá. Recrea/reusa el ExoPlayer local como en cualquier carga normal.
        loadAndPlayTrackInternal(localCurrentMediaItemIndex, resumePositionMs, wasPlaying)

        currentPlayer?.let { forwardingPlayer.swapDelegate(it) }
    }

    /**
     * Listener paralelo y deliberadamente simple para el CastPlayer — NO
     * reutiliza [setupPlayerListenerInternal] (esa función está entrelazada
     * con crossfade/retry/precache, nada de eso aplica acá). Solo actualiza
     * los mismos campos cacheados que ya leen los getters de
     * [MediaPlayerInterface], y dispara el mismo avance automático
     * ([handleTrackEndInternal]) al terminar una pista.
     */
    private fun setupCastPlayerListenerInternal(cast: CastPlayer) {
        cleanupCastPlayerListenerInternal(cast)

        val listener =
            object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    when (playbackState) {
                        Player.STATE_ENDED -> {
                            transitionToState(InternalState.ENDED)
                            handleTrackEndInternal()
                        }

                        Player.STATE_READY -> {
                            val dur = cast.duration
                            if (dur > 0) cachedDuration = dur
                        }

                        else -> Unit
                    }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (isPlaying) {
                        transitionToState(InternalState.PLAYING)
                    } else if (internalState == InternalState.PLAYING) {
                        // AUDIT FIX #2 (el primer intento de este fix nunca
                        // se disparaba - confirmado con logs reales:
                        // "CAST_INFERRED_TRACK_END" no aparecía nunca pese a
                        // que la canción sí terminaba a 208ms del final
                        // real). La causa: acá abajo se leía cast.duration /
                        // cast.currentPosition EN VIVO, justo en el instante
                        // de este callback - y esos valores del SDK de Cast
                        // pueden venir stale o inválidos (0/-1) justo en ese
                        // momento exacto de la transición. cachedPosition/
                        // cachedDuration (actualizados cada 500ms por
                        // startCastPositionUpdates) demostraron ser
                        // confiables en el mismo log real (174792ms, a 208ms
                        // del final de una pista de 175000ms) - se usan como
                        // fuente principal acá, con cast.duration/
                        // currentPosition solo como respaldo si el cache
                        // todavía no se pobló (pista recién arrancada).
                        val dur = cachedDuration.takeIf { it > 0 } ?: cast.duration
                        val pos = cachedPosition.takeIf { it > 0 } ?: cast.currentPosition
                        val looksLikeTrackEnd =
                            dur > 0 && pos > 0 && (dur - pos) <= CAST_INFERRED_END_THRESHOLD_MS
                        if (looksLikeTrackEnd) {
                            Logger.d(
                                TAG,
                                "CAST_INFERRED_TRACK_END: pos=$pos dur=$dur - " +
                                    "CastPlayer never reported STATE_ENDED, inferring end of track",
                            )
                            transitionToState(InternalState.ENDED)
                            handleTrackEndInternal()
                        } else {
                            transitionToState(InternalState.PAUSED)
                        }
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    Logger.e(TAG, "CastPlayer error: ${error.message}", error)
                }
            }

        castPlayerListener = listener
        cast.addListener(listener)
    }

    private fun cleanupCastPlayerListenerInternal(cast: CastPlayer) {
        castPlayerListener?.let { cast.removeListener(it) }
        castPlayerListener = null
    }

    /**
     * Loop simple de actualización de posición mientras el CastPlayer está
     * activo. Deliberadamente separado de [startPositionUpdates] (esa
     * función está entrelazada con la lógica de crossfade/precache local).
     */
    private fun startCastPositionUpdates(cast: CastPlayer) {
        stopCastPositionUpdates()
        castPositionUpdateJob =
            coroutineScope.launch {
                while (isActive && isCastingActive) {
                    val pos = cast.currentPosition
                    val dur = cast.duration
                    val buf = cast.bufferedPosition
                    if (pos >= 0) cachedPosition = pos
                    if (dur > 0) cachedDuration = dur
                    if (buf >= 0) cachedBufferedPosition = buf
                    delay(500)
                }
            }
    }

    private fun stopCastPositionUpdates() {
        castPositionUpdateJob?.cancel()
        castPositionUpdateJob = null
    }

    // ========== Internal: Position Updates ==========

    /**
     * Start position updates (periodic background task).
     * Also handles crossfade detection when position approaches end.
     */
    private fun startPositionUpdates() {
        stopPositionUpdates()

        positionUpdateJob =
            coroutineScope.launch {
                while (isActive && currentPlayer != null) {
                    try {
                        currentPlayer?.let { player ->
                            if (internalState == InternalState.PLAYING ||
                                internalState == InternalState.READY ||
                                internalState == InternalState.PAUSED
                            ) {
                                // During crossfade, show the incoming track's timeline
                                val timelinePlayer = if (isCrossfading) secondaryPlayer ?: player else player
                                val pos = timelinePlayer.currentPosition
                                val dur = timelinePlayer.duration
                                val buf = timelinePlayer.bufferedPosition

                                if (pos >= 0) cachedPosition = pos
                                if (dur > 0) cachedDuration = dur
                                if (buf >= 0) cachedBufferedPosition = buf

                                if (!isCrossfading) {
                                    // FIX: reset del contador de reintentos solo tras
                                    // progreso real (ver retryResumePositionMs).
                                    if (retryCount > 0 && pos > retryResumePositionMs + RETRY_RESET_AFTER_PROGRESS_MS) {
                                        retryCount = 0
                                        retryVideoId = null
                                    }
                                    // FIX (watchdog): el player actual quedó en IDLE (falló o
                                    // se detuvo) mientras deberíamos estar sonando, sin que
                                    // nos llegara el evento. Recuperarlo en vez de quedar en
                                    // "PLAYING" en silencio para siempre.
                                    if (!isCastingActive &&
                                        internalState == InternalState.PLAYING &&
                                        internalPlayWhenReady &&
                                        player.playbackState == Player.STATE_IDLE
                                    ) {
                                        idleWhilePlayingTicks++
                                        if (idleWhilePlayingTicks >= IDLE_WHILE_PLAYING_TICKS) {
                                            idleWhilePlayingTicks = 0
                                            val err = player.playerError
                                            Logger.w(TAG, "Watchdog: current player IDLE while playing (error=${err?.errorCodeName})")
                                            if (err != null) {
                                                handleCurrentPlayerError(err)
                                            } else {
                                                loadAndPlayTrackInternal(localCurrentMediaItemIndex, cachedPosition, true)
                                            }
                                        }
                                    } else {
                                        idleWhilePlayingTicks = 0
                                    }
                                }

                                // Check if should trigger crossfade.
                                // Add a preparation buffer (3s) so that if the next track
                                // is NOT precached, URL resolution + buffering time doesn't
                                // eat into the audible crossfade window.
                                if (crossfadeEnabled &&
                                    !isCrossfading &&
                                    player.isPlaying &&
                                    dur > 0 &&
                                    pos > 0
                                ) {
                                    // Account for playback speed: at higher speed, media time
                                    // is consumed faster, so wall-clock remaining is shorter
                                    val speed = internalPlaybackSpeed.coerceAtLeast(0.1f)
                                    val timeRemaining = ((dur - pos) / speed).toLong()
                                    val nextVideoId = playlist.getOrNull(getNextMediaItemIndex())?.mediaId
                                    // WAVORA CROSSFADE FIX (Objetivo 2): antes esto solo miraba si
                                    // había una entrada en el mapa `precachedPlayers` — que se agrega
                                    // apenas se llama `prepare()`, no cuando el player realmente
                                    // terminó de bufferizar. Eso hacía que se saltara el buffer extra
                                    // de preparación (`preparationBufferMs`) para tracks que en
                                    // realidad todavía estaban bufferizando. Ahora se exige también
                                    // `STATE_READY` real.
                                    val isPrecached =
                                        nextVideoId != null &&
                                            precachedPlayers[nextVideoId]?.player?.playbackState == Player.STATE_READY
                                    // If next track is precached AND actually ready, trigger at
                                    // exactly crossfadeDurationMs. Otherwise, trigger 3s earlier to
                                    // allow preparation/buffering time.
                                    val preparationBufferMs = if (isPrecached) 0L else 3000L
                                    // In Auto mode, calculate beat-quantized duration for trigger threshold.
                                    val resolvedDurationMs =
                                        if (crossfadeDurationMs == DataStoreManager.CROSSFADE_DURATION_AUTO) {
                                            val currentVideoId = playlist.getOrNull(localCurrentMediaItemIndex)?.mediaId ?: ""
                                            resolveAutoCrossfadeDurationMs(currentVideoId, nextVideoId ?: "")
                                        } else {
                                            crossfadeDurationMs
                                        }
                                    val triggerThreshold = resolvedDurationMs.toLong() + preparationBufferMs
                                    if (timeRemaining in 1..triggerThreshold) {
                                        if (hasNextMediaItem()) {
                                            val nextIndex = getNextMediaItemIndex()
                                            triggerCrossfadeTransition(nextIndex)
                                        }
                                    }
                                }
                            }
                        }
                    } catch (e: Exception) {
                        // Ignore query errors - don't log to avoid spam
                    }

                    delay(200) // Update every 200ms
                }
            }
    }

    private fun stopPositionUpdates() {
        positionUpdateJob?.cancel()
        positionUpdateJob = null
    }

    // ========== Internal: Precaching ==========

    /**
     * Trigger precaching - mirrors GstreamerPlayerAdapter.triggerPrecachingInternal()
     *
     * Creates ExoPlayer instances for upcoming tracks. Each player gets a MediaItem
     * and calls prepare(), which triggers URL resolution and buffering via MediaSourceFactory.
     */
    private fun triggerPrecachingInternal() {
        if (!precacheEnabled || playlist.isEmpty()) return

        cancelPrecaching()
        Logger.d(TAG, "Trigger precache")
        precacheJob =
            coroutineScope.launch {
                try {
                    val indicesToPrecache = mutableListOf<Int>()

                    val index = localCurrentMediaItemIndex
                    for (i in 1..maxPrecacheCount) {
                        val nextIndex =
                            when (internalRepeatMode) {
                                PlayerConstants.REPEAT_MODE_ALL -> {
                                    (index + i) % playlist.size
                                }
                                else -> {
                                    val next = index + i
                                    if (next < playlist.size) next else break
                                }
                            }

                        if (nextIndex != localCurrentMediaItemIndex &&
                            !precachedPlayers.containsKey(playlist.getOrNull(nextIndex)?.mediaId)
                        ) {
                            indicesToPrecache.add(nextIndex)
                        }
                    }

                    for (idx in indicesToPrecache) {
                        if (!isActive) break

                        val mediaItem = playlist.getOrNull(idx) ?: continue

                        try {
                            val pwf =
                                createExoPlayerInstance(
                                    handleAudioFocus = false,
                                    bufferForPlaybackMs = CROSSFADE_BUFFER_FOR_PLAYBACK_MS,
                                )
                            pwf.player.setMediaItem(mediaItem.toMedia3MediaItem())
                            pwf.player.prepare()
                            precachedPlayers[mediaItem.mediaId] = PrecachedPlayer(pwf.player, mediaItem, pwf.filter)
                            Logger.d(TAG, "Precached player for index $idx")
                        } catch (e: Exception) {
                            Logger.e(TAG, "Precaching error for $idx: ${e.message}")
                        }

                        delay(100)
                    }
                } catch (e: Exception) {
                    if (e !is CancellationException) {
                        Logger.e(TAG, "Precaching error: ${e.message}")
                    }
                }
            }
    }

    private fun cancelPrecaching() {
        precacheJob?.cancel()
        precacheJob = null
    }

    private fun clearPrecacheExceptCurrentInternal() {
        Logger.d(TAG, "Clearing precache")
        precachedPlayers.entries.removeIf { (videoId, cached) ->
            if (videoId != currentMediaItem?.mediaId) {
                cleanupPlayerInternal(cached.player)
                true
            } else {
                false
            }
        }
    }

    private fun clearAllPrecacheInternal() {
        Logger.d(TAG, "Clearing all precache")
        precachedPlayers.values.forEach { cleanupPlayerInternal(it.player) }
        precachedPlayers.clear()
    }

    // ========== Internal: Notifications ==========

    private fun notifyEqualizerIntent(shouldOpen: Boolean) {
        listeners.forEach { it.shouldOpenOrCloseEqualizerIntent(shouldOpen) }
    }

    // ========== Internal: Shuffle Management ==========
    // Mirrors GstreamerPlayerAdapter shuffle management exactly

    private fun createShuffleOrder() {
        if (playlist.isEmpty()) {
            shuffleIndices.clear()
            shuffleOrder.clear()
            return
        }

        val indices = playlist.indices.toMutableList()

        val currentIndex = localCurrentMediaItemIndex
        if (currentIndex in indices) {
            indices.removeAt(currentIndex)
        }

        indices.shuffle()

        if (currentIndex in playlist.indices) {
            indices.add(0, currentIndex)
        }

        shuffleOrder.clear()
        shuffleOrder.addAll(indices)

        shuffleIndices.clear()
        shuffleIndices.addAll(List(playlist.size) { 0 })
        shuffleOrder.forEachIndexed { shuffledPos, originalIndex ->
            shuffleIndices[originalIndex] = shuffledPos
        }

        Logger.d(TAG, "Created shuffle order: $shuffleOrder")
    }

    private fun clearShuffleOrder() {
        shuffleIndices.clear()
        shuffleOrder.clear()
        Logger.d(TAG, "Cleared shuffle order")
    }

    private fun insertIntoShuffleOrder(
        insertedOriginalIndex: Int,
        afterShufflePos: Int,
    ) {
        if (playlist.isEmpty() || insertedOriginalIndex !in playlist.indices) {
            return
        }

        for (i in shuffleOrder.indices) {
            if (shuffleOrder[i] >= insertedOriginalIndex) {
                shuffleOrder[i]++
            }
        }

        val insertPos = (afterShufflePos + 1).coerceIn(0, shuffleOrder.size)
        shuffleOrder.add(insertPos, insertedOriginalIndex)

        shuffleIndices.clear()
        shuffleIndices.addAll(List(playlist.size) { 0 })
        shuffleOrder.forEachIndexed { shuffledPos, origIndex ->
            if (origIndex < shuffleIndices.size) {
                shuffleIndices[origIndex] = shuffledPos
            }
        }

        Logger.d(
            TAG,
            "Inserted index $insertedOriginalIndex into shuffle at position $insertPos (after shuffle pos $afterShufflePos)",
        )
    }

    private fun getShuffledMediaItemList(): List<GenericMediaItem> {
        if (!internalShuffleModeEnabled || shuffleOrder.isEmpty()) {
            return playlist.toList()
        }
        return shuffleOrder.mapNotNull { playlist.getOrNull(it) }
    }

    private fun notifyTimelineChanged(reason: String) {
        val list = getShuffledMediaItemList()
        listeners.forEach { it.onTimelineChanged(list, reason) }
    }
}