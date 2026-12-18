package com.wavora.app.together

import kotlinx.coroutines.DelicateCoroutinesApi
import io.ktor.websocket.close
import com.wavora.app.utils.VersionManager
import com.wavora.domain.model.player.GenericMediaItem
import com.wavora.domain.mediaservice.handler.MediaPlayerHandler
import com.wavora.domain.repository.SongRepository
import com.wavora.domain.model.model.browse.album.Track
import com.wavora.domain.extension.toGenericMediaItem
import com.wavora.domain.utils.toSongEntity
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.header
import io.ktor.websocket.Frame
import io.ktor.websocket.readBytes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.lastOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

data class TogetherUser(val id: String, val name: String)

data class HostRequest(val user: TogetherUser, val suggestionId: String)

data class SongSuggestion(val from: String, val track: SharedTrack, val suggestionId: String)

enum class TogetherNotice {
    PICK_BLOCKED,
    DISSOLVED,
    KICKED,
    HOST_REQUEST_SENT,
    HOST_REQUEST_DENIED,
    SUGGEST_SENT,
    SUGGEST_ACCEPTED,
    SUGGEST_DECLINED,
    JOIN_SENT,
    JOINED,
}

data class TogetherState(
    val connecting: Boolean = false,
    val reconnecting: Boolean = false,
    val roomCode: String = "",
    val isHost: Boolean = false,
    val myId: String = "",
    val hostId: String = "",
    val hostRequests: List<HostRequest> = emptyList(),
    val suggestions: List<SongSuggestion> = emptyList(),
    val users: List<TogetherUser> = emptyList(),
    val requests: List<TogetherUser> = emptyList(),
    val message: String = "",
)

/**
 * Salas sincronizadas. El anfitrión manda cambios de canción, play, pausa y saltos;
 * los invitados los aplican a su propio reproductor (cada uno hace su streaming).
 * Vive fuera de la pantalla para que la sala siga abierta al navegar.
 */
// isClosedForSend: solo esta clase cierra la cola (al salir de la sala), así que no hay carrera.
@OptIn(DelicateCoroutinesApi::class)
object TogetherSession {
    // Servidor público comunitario, el mismo que usan Metrolist y SimpMusic. Es gratuito.
    private const val SERVER = "wss://metroserverx.meowery.eu/ws"
    private const val SEEK_TOLERANCE_MS = 2500L // salto manual del anfitrión
    private const val DRIFT_TOLERANCE_MS = 600L // desfase que corrige el invitado
    private const val SEEK_COOLDOWN_MS = 4000L // un salto tarda en estabilizarse
    private const val HEARTBEAT_MS = 2000L

    // Todo corre en Main: el reproductor de Android solo se puede tocar desde ahí.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val mutableState = MutableStateFlow(TogetherState())
    val state: StateFlow<TogetherState> = mutableState

    // Avisos para el usuario (sobreviven a salir de la sala).
    val notice = MutableStateFlow<TogetherNotice?>(null)

    private const val ROOM_CLOSED = "wavora:room_closed"
    private const val HOST_ACCEPTED = "wavora:host_accepted"
    private const val SONG_ACCEPTED = "wavora:accepted"
    private const val HOST_REQUEST_ID = "wavora-host-request"
    private var myName = ""
    private var playerRef: MediaPlayerHandler? = null
    private val mySuggested = mutableSetOf<String>()
    private var approving: SongSuggestion? = null
    private var hostTrack: SharedTrack? = null
    private var lastProgressMs = 0L
    private var lastDurationMs = 0L
    private var mismatchSeconds = 0

    private var connection: Job? = null
    private var hostJob: Job? = null
    private var loadJob: Job? = null
    private var outbox = Channel<ByteArray>(Channel.UNLIMITED)
    private var clockOffsetMs = 0L
    private var myId = ""
    private var trackRevision = 0L

    // Estado que marca el anfitrión, según lo ve el invitado.
    private var guestJob: Job? = null
    private var hostPlaying = false
    private var hostPositionMs = 0L
    private var hostTimeMs = 0L
    private var hostTrackId = ""
    private var lastSeekMs = 0L

    // Última canción que el anfitrión anunció al servidor.
    private var announcedId = ""

    // Permite volver a la misma sala si se corta la conexión (cambio de wifi a datos, etc.).
    private var sessionToken = ""
    private var attempts = 0
    private const val MAX_ATTEMPTS = 8

    @OptIn(ExperimentalTime::class)
    private fun now() = Clock.System.now().toEpochMilliseconds()

    fun create(name: String, player: MediaPlayerHandler, songs: SongRepository) {
        myName = name
        playerRef = player
        connect("create_room", proto { string(1, name) }, player, songs)
    }

    fun join(code: String, name: String, player: MediaPlayerHandler, songs: SongRepository) {
        myName = name
        playerRef = player
        notice.value = TogetherNotice.JOIN_SENT
        connect("join_room", proto { string(1, code.trim().uppercase()); string(2, name) }, player, songs)
    }

    fun approve(userId: String) {
        send("approve_join", proto { string(1, userId) })
        mutableState.update { s -> s.copy(requests = s.requests.filterNot { it.id == userId }) }
    }

    fun reject(userId: String) {
        send("reject_join", proto { string(1, userId) })
        mutableState.update { s -> s.copy(requests = s.requests.filterNot { it.id == userId }) }
    }

    /** Solo el anfitrión: pasa el control a otro miembro. */
    fun transferHost(userId: String) = send("transfer_host", proto { string(1, userId) })

    fun kick(userId: String) = send("kick_user", proto { string(1, userId) })

    /** El servidor no tiene "cerrar sala": se expulsa a todos y después sale el anfitrión. */
    fun closeRoom() {
        val others = state.value.users.filter { it.id != state.value.myId }
        others.forEach { send("kick_user", proto { string(1, it.id); string(2, ROOM_CLOSED) }) }
        leave()
    }

    /** El servidor tampoco tiene "pedir ser anfitrión": viaja como una sugerencia especial. */
    fun requestHost() {
        val track = SharedTrack(HOST_REQUEST_ID, "👑 $myName", "Wavora", 0, "")
        send("suggest_track", proto { bytes(1, track.encode()) })
        notice.value = TogetherNotice.HOST_REQUEST_SENT
    }

    /** Un invitado propone una canción; el anfitrión decide si se agrega a su cola. */
    fun suggestSong(track: SharedTrack) {
        mySuggested += track.id
        send("suggest_track", proto { bytes(1, track.encode()) })
        notice.value = TogetherNotice.SUGGEST_SENT
    }

    fun acceptSuggestion(suggestion: SongSuggestion) {
        approving = suggestion
        // Wavora no usa la cola del servidor; si queda la canción ahí, una segunda aprobación de la
        // misma falla con "duplicate_track" y la sugerencia sigue pendiente para siempre.
        send("playback_action", proto { string(1, "queue_clear") })
        send("approve_suggestion", proto { string(1, suggestion.suggestionId) })
        mutableState.update { s -> s.copy(suggestions = s.suggestions - suggestion) }
        val player = playerRef ?: return
        scope.launch { player.playNext(suggestion.track.toTrack()) }
    }

    fun declineSuggestion(suggestion: SongSuggestion) {
        send("reject_suggestion", proto { string(1, suggestion.suggestionId); string(2, "song") })
        mutableState.update { s -> s.copy(suggestions = s.suggestions - suggestion) }
    }

    fun acceptHostRequest(request: HostRequest) {
        send("reject_suggestion", proto { string(1, request.suggestionId); string(2, HOST_ACCEPTED) })
        send("transfer_host", proto { string(1, request.user.id) })
        mutableState.update { s -> s.copy(hostRequests = s.hostRequests - request) }
    }

    fun denyHostRequest(request: HostRequest) {
        send("reject_suggestion", proto { string(1, request.suggestionId); string(2, "denied") })
        mutableState.update { s -> s.copy(hostRequests = s.hostRequests - request) }
    }

    /** Corta la música de un invitado cuando la sala se disuelve o lo expulsan. */
    private fun stopForGuest(player: MediaPlayerHandler) {
        scope.launch {
            player.player.pause()
            player.clearMediaItems()
        }
    }

    fun leave() {
        send("leave_room")
        outbox.close()
        sessionToken = ""
        hostTrack = null
        hostTrackId = ""
        if (mutableState.value.reconnecting) connection?.cancel()
        hostJob?.cancel()
        guestJob?.cancel()
        loadJob?.cancel()
        mutableState.value = TogetherState()
    }

    private fun send(type: String, payload: ByteArray = ByteArray(0)) {
        outbox.trySend(Wire.encode(type, payload))
    }

    private fun connect(
        type: String,
        payload: ByteArray,
        player: MediaPlayerHandler,
        songs: SongRepository,
    ) {
        outbox.close()
        connection?.cancel()
        hostJob?.cancel()
        guestJob?.cancel()
        loadJob?.cancel()
        announcedId = ""
        hostTrackId = ""
        sessionToken = ""
        attempts = 0
        var queue = newQueue(type, payload)
        mutableState.value = TogetherState(connecting = true)
        connection =
            scope.launch {
                while (true) {
                    val error = runSocket(queue, player, songs)
                    // Salida voluntaria o conexión reemplazada: no hay nada que recuperar.
                    if (outbox !== queue || queue.isClosedForSend) return@launch
                    hostJob?.cancel()
                    guestJob?.cancel()
                    if (sessionToken.isEmpty() || attempts >= MAX_ATTEMPTS) {
                        mutableState.value = TogetherState(message = error.ifEmpty { "connection closed" })
                        return@launch
                    }
                    attempts++
                    mutableState.update { it.copy(reconnecting = true) }
                    delay((attempts * 2000L).coerceAtMost(10_000L))
                    queue = newQueue("reconnect", proto { string(1, sessionToken) })
                }
            }
    }

    private fun newQueue(
        type: String,
        payload: ByteArray,
    ): Channel<ByteArray> {
        val queue = Channel<ByteArray>(Channel.UNLIMITED)
        outbox = queue
        queue.trySend(Wire.capabilities("Wavora/${VersionManager.getVersionName()}"))
        queue.trySend(Wire.encode(type, payload))
        return queue
    }

    /** Atiende una conexión hasta que se cierra; devuelve el error, o "" si cerró sin error. */
    private suspend fun runSocket(
        queue: Channel<ByteArray>,
        player: MediaPlayerHandler,
        songs: SongRepository,
    ): String {
        val client = HttpClient(CIO) { install(WebSockets) }
        var error = ""
        try {
            client.webSocket(SERVER, request = { header("User-Agent", "Wavora/${VersionManager.getVersionName()}") }) {
                val socket: DefaultClientWebSocketSession = this
                val writer =
                    launch {
                        for (data in queue) socket.send(Frame.Binary(true, data))
                        socket.close() // salida voluntaria, después de vaciar la cola
                    }
                val pinger =
                    launch {
                        while (true) {
                            queue.trySend(Wire.encode("ping", proto { number(1, now()) }))
                            delay(10_000)
                        }
                    }
                try {
                    for (frame in socket.incoming) {
                        if (frame is Frame.Binary) {
                            Wire.decode(frame.readBytes())?.let { handle(it, player, songs) }
                        }
                    }
                } finally {
                    pinger.cancel()
                    writer.cancel()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "?"
        } finally {
            client.close()
        }
        return error
    }

    private fun handle(
        envelope: Envelope,
        player: MediaPlayerHandler,
        songs: SongRepository,
    ) {
        val p = envelope.payload
        when (envelope.type) {
            "room_created" -> {
                myId = p.string(2)
                sessionToken = p.string(3)
                mutableState.update {
                    it.copy(connecting = false, roomCode = p.string(1), isHost = true, myId = myId, hostId = myId)
                }
                startHosting(player)
            }
            "reconnected" -> {
                attempts = 0
                myId = p.string(2)
                val room = p.message(3)
                val isHost = p.flag(4)
                mutableState.update {
                    it.copy(
                        connecting = false,
                        reconnecting = false,
                        roomCode = p.string(1),
                        isHost = isHost,
                        myId = myId,
                        hostId = room?.string(2).orEmpty(),
                        message = "",
                        users = room?.messages(3).orEmpty().map { u -> TogetherUser(u.string(1), u.string(2)) },
                    )
                }
                if (isHost) {
                    startHosting(player)
                } else {
                    if (room != null) {
                        trackRevision = room.number(10)
                        hostPlaying = room.flag(5)
                        hostPositionMs = room.number(6)
                        hostTimeMs = room.number(7)
                        room.message(4)?.let { load(SharedTrack.decode(it), player, songs) }
                    }
                    keepInSync(player, songs)
                }
            }
            "join_approved" -> {
                notice.value = TogetherNotice.JOINED
                myId = p.string(2)
                sessionToken = p.string(3)
                val room = p.message(4)
                mutableState.update {
                    it.copy(
                        connecting = false,
                        roomCode = p.string(1),
                        isHost = false,
                        myId = myId,
                        hostId = room?.string(2).orEmpty(),
                        users = room?.messages(3).orEmpty().map { u -> TogetherUser(u.string(1), u.string(2)) },
                    )
                }
                if (room != null) {
                    trackRevision = room.number(10)
                    hostPlaying = room.flag(5)
                    hostPositionMs = room.number(6)
                    hostTimeMs = room.number(7)
                    room.message(4)?.let { load(SharedTrack.decode(it), player, songs) }
                }
                keepInSync(player, songs)
            }
            "join_rejected" -> mutableState.value = TogetherState(message = p.string(1).ifEmpty { "rejected" })
            "kicked" -> {
                val dissolved = p.string(1) == ROOM_CLOSED
                stopForGuest(player)
                leave()
                notice.value = if (dissolved) TogetherNotice.DISSOLVED else TogetherNotice.KICKED
            }
            "suggestion_received" -> {
                val track = p.message(4)?.let { SharedTrack.decode(it) }
                // Tras un cambio de anfitrión el servidor reenvía lo pendiente, incluso lo que pidió
                // el propio nuevo anfitrión: se descarta.
                if (p.string(2) == myId) return
                if (track != null && track.id != HOST_REQUEST_ID && state.value.isHost) {
                    val suggestion = SongSuggestion(p.string(3), track, p.string(1))
                    mutableState.update { s ->
                        s.copy(suggestions = s.suggestions.filterNot { it.suggestionId == suggestion.suggestionId } + suggestion)
                    }
                } else if (track?.id == HOST_REQUEST_ID && state.value.isHost) {
                    val request = HostRequest(TogetherUser(p.string(2), p.string(3)), p.string(1))
                    mutableState.update { s ->
                        s.copy(hostRequests = s.hostRequests.filterNot { it.user.id == request.user.id } + request)
                    }
                }
            }
            "suggestion_rejected" ->
                when (p.string(2)) {
                    HOST_ACCEPTED -> Unit
                    SONG_ACCEPTED -> notice.value = TogetherNotice.SUGGEST_ACCEPTED
                    "denied" -> notice.value = TogetherNotice.HOST_REQUEST_DENIED
                    else -> if (mySuggested.isNotEmpty()) notice.value = TogetherNotice.SUGGEST_DECLINED
                }
            "suggestion_approved" ->
                p.message(2)?.let { track ->
                    if (SharedTrack.decode(track).id in mySuggested) notice.value = TogetherNotice.SUGGEST_ACCEPTED
                }
            "join_request" ->
                mutableState.update { it.copy(requests = it.requests + TogetherUser(p.string(1), p.string(2))) }
            "user_joined" ->
                mutableState.update { s ->
                    s.copy(users = s.users.filterNot { it.id == p.string(1) } + TogetherUser(p.string(1), p.string(2)))
                }
            "user_left" ->
                mutableState.update { s ->
                    s.copy(
                        users = s.users.filterNot { it.id == p.string(1) },
                        hostRequests = s.hostRequests.filterNot { it.user.id == p.string(1) },
                    )
                }
            "host_changed" -> {
                val nowHost = p.string(1) == myId
                mutableState.update { it.copy(isHost = nowHost, hostId = p.string(1), hostRequests = emptyList(), suggestions = emptyList()) }
                if (nowHost) {
                    guestJob?.cancel()
                    startHosting(player)
                } else {
                    hostJob?.cancel()
                    keepInSync(player, songs)
                }
            }
            "pong" -> clockOffsetMs = ((p.number(2) - p.number(1)) + (p.number(3) - now())) / 2
            "sync_playback" -> if (!state.value.isHost) applyAction(p, player, songs)
            "error" ->
                if (p.string(1) in setOf("duplicate_track", "queue_full", "queue_too_large")) {
                    // La canción ya suena o ya estaba en cola: igual se da por aceptada y se limpia.
                    approving?.let { send("reject_suggestion", proto { string(1, it.suggestionId); string(2, SONG_ACCEPTED) }) }
                    approving = null
                } else if (p.string(1) == "no_track") {
                    announcedId = "" // el servidor no tiene la canción: se vuelve a anunciar
                } else if (p.string(1) == "session_not_found") {
                    val wasHost = state.value.isHost
                    if (!wasHost) stopForGuest(player)
                    leave() // la sala ya no existe
                    notice.value = TogetherNotice.DISSOLVED
                } else {
                    mutableState.update { it.copy(connecting = false, message = p.string(2)) }
                }
        }
    }

    private fun applyAction(
        p: ProtoMessage,
        player: MediaPlayerHandler,
        songs: SongRepository,
    ) {
        val action = p.string(1)
        if (action == "change_track") {
            trackRevision = p.number(10)
            hostPlaying = false
            hostPositionMs = 0
            hostTimeMs = p.number(9)
            p.message(4)?.let { load(SharedTrack.decode(it), player, songs) }
            return
        }
        if (action != "play" && action != "pause" && action != "seek") return
        if (action == "play") hostPlaying = true
        if (action == "pause") hostPlaying = false
        hostPositionMs = p.number(3)
        hostTimeMs = p.number(9)
        if (action == "seek") lastSeekMs = 0
        applyHostState(player)
    }

    /** Lleva el reproductor del invitado al estado del anfitrión. */
    private fun applyHostState(player: MediaPlayerHandler) {
        if (loadJob?.isActive == true || hostTrackId.isEmpty()) return
        val media = player.player
        if (player.nowPlaying.value?.mediaId?.removePrefix("Video") != hostTrackId) return
        val elapsed =
            if (hostPlaying && hostTimeMs > 0) (now() + clockOffsetMs - hostTimeMs).coerceIn(0, 600_000) else 0L
        val expected = hostPositionMs + elapsed
        val duration = player.getPlayerDuration()
        if (duration > 0 &&
            expected < duration - 1000 &&
            abs(player.getProgress() - expected) > DRIFT_TOLERANCE_MS &&
            now() - lastSeekMs > SEEK_COOLDOWN_MS
        ) {
            lastSeekMs = now()
            media.seekTo(expected)
        }
        if (hostPlaying && !media.isPlaying) media.play()
        if (!hostPlaying && (media.isPlaying || media.playWhenReady)) media.pause()
    }

    /**
     * Vuelve a aplicar el estado cada segundo (cubre cargas lentas y desfases) y vigila que el
     * invitado no ponga su propia música: si lo intenta, se avisa y se vuelve a la del anfitrión.
     */
    private fun keepInSync(
        player: MediaPlayerHandler,
        songs: SongRepository,
    ) {
        guestJob?.cancel()
        guestJob =
            scope.launch {
                var lastId: String? = null
                while (true) {
                    delay(1000)
                    val id = player.nowPlaying.value?.mediaId?.removePrefix("Video")
                    val loading = loadJob?.isActive == true
                    if (hostTrackId.isNotEmpty() && !loading) {
                        if (id != null && id != hostTrackId) {
                            val endedNaturally = lastDurationMs > 0 && lastDurationMs - lastProgressMs <= 4000
                            val userPick = id != lastId && !endedNaturally
                            mismatchSeconds++
                            // Cambio manual: se avisa. Si es el fin natural del tema, se espera al anfitrión.
                            if (userPick || mismatchSeconds >= 5) {
                                if (userPick) notice.value = TogetherNotice.PICK_BLOCKED
                                player.player.pause()
                                hostTrack?.let { load(it, player, songs) }
                                mismatchSeconds = 0
                            }
                        } else {
                            mismatchSeconds = 0
                            applyHostState(player)
                        }
                    }
                    lastId = id
                    lastProgressMs = player.getProgress()
                    lastDurationMs = player.getPlayerDuration()
                }
            }
    }

    private fun load(
        shared: SharedTrack,
        player: MediaPlayerHandler,
        songs: SongRepository,
    ) {
        if (shared.id.isEmpty()) return
        loadJob?.cancel()
        hostTrackId = shared.id
        hostTrack = shared
        mismatchSeconds = 0
        lastSeekMs = 0
        loadJob =
            scope.launch {
                if (player.nowPlaying.value?.mediaId?.removePrefix("Video") != shared.id) {
                    val track = shared.toTrack()
                    player.clearMediaItems()
                    songs.insertSong(track.toSongEntity()).lastOrNull()
                    // Se carga en pausa si el anfitrión está en pausa.
                    player.addMediaItem(track.toGenericMediaItem(), playWhenReady = hostPlaying)
                    // Espera (con tope) a que haya duración, o sea, a que el audio esté listo.
                    repeat(50) { if (player.getPlayerDuration() <= 0) delay(200) }
                }
                if (!hostPlaying) player.player.pause()
                send("buffer_ready", proto { string(1, shared.id); number(2, trackRevision) })
            }
    }

    private fun SharedTrack.toTrack(): Track =
        Track(
            album = null,
            artists = null,
            duration = null,
            durationSeconds = (durationMs / 1000).toInt().takeIf { it > 0 },
            isAvailable = true,
            isExplicit = false,
            likeStatus = null,
            thumbnails = null,
            title = title,
            videoId = id,
            videoType = null,
            category = null,
            feedbackTokens = null,
            resultType = null,
        )

    private fun current(player: MediaPlayerHandler): SharedTrack? {
        val item: GenericMediaItem = player.nowPlaying.value ?: return null
        val id = item.mediaId.removePrefix("Video")
        if (id.isEmpty()) return null
        return SharedTrack(
            id = id,
            title = item.metadata.title?.takeIf { it.isNotBlank() } ?: id,
            artist = item.metadata.artist.orEmpty(),
            durationMs = player.getPlayerDuration().coerceAtLeast(0),
            thumbnail = item.metadata.artworkUri.orEmpty(),
        )
    }

    private fun announce(
        track: SharedTrack,
    ) {
        announcedId = track.id
        send("playback_action", proto { string(1, "change_track"); string(2, track.id); bytes(4, track.encode()) })
    }

    /** Manda play, pausa o salto; antes anuncia la canción si el servidor todavía no la tiene. */
    private fun sendAction(
        name: String,
        player: MediaPlayerHandler,
    ) {
        val track = current(player) ?: return
        if (track.id != announcedId) announce(track)
        send(
            "playback_action",
            proto {
                string(1, name)
                string(2, track.id)
                number(3, player.getProgress())
                number(11, now() + clockOffsetMs) // el servidor compensa la demora de red
            },
        )
    }

    private fun startHosting(player: MediaPlayerHandler) {
        hostJob?.cancel()
        announcedId = ""
        hostJob =
            scope.launch {
                fun playing() = player.controlState.value.isPlaying
                launch {
                    player.nowPlaying.map { it?.mediaId }.distinctUntilChanged().collect {
                        val track = current(player) ?: return@collect
                        announce(track)
                        sendAction(if (playing()) "play" else "pause", player)
                    }
                }
                launch {
                    player.controlState.map { it.isPlaying }.distinctUntilChanged().collect {
                        sendAction(if (it) "play" else "pause", player)
                    }
                }
                // Cada segundo: detecta saltos manuales y, cada tanto, repite la posición.
                var lastPosition = player.getProgress()
                var lastTime = now()
                var lastBeat = now()
                while (true) {
                    delay(1000)
                    val position = player.getProgress()
                    val time = now()
                    val expected = lastPosition + if (playing()) time - lastTime else 0
                    if (abs(position - expected) > SEEK_TOLERANCE_MS) sendAction("seek", player)
                    if (playing() && time - lastBeat >= HEARTBEAT_MS) {
                        lastBeat = time
                        sendAction("play", player)
                    }
                    lastPosition = position
                    lastTime = time
                }
            }
    }
}
