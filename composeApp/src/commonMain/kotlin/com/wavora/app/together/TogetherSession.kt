package com.wavora.app.together

import io.ktor.websocket.close
import com.wavora.app.utils.VersionManager
import com.wavora.domain.model.player.GenericMediaItem
import com.wavora.domain.mediaservice.handler.MediaPlayerHandler
import com.wavora.domain.mediaservice.handler.PlayerEvent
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

data class TogetherState(
    val connecting: Boolean = false,
    val roomCode: String = "",
    val isHost: Boolean = false,
    val users: List<TogetherUser> = emptyList(),
    val requests: List<TogetherUser> = emptyList(),
    val message: String = "",
)

/**
 * Salas sincronizadas. El anfitrión manda cambios de canción, play, pausa y saltos;
 * los invitados los aplican a su propio reproductor (cada uno hace su streaming).
 * Vive fuera de la pantalla para que la sala siga abierta al navegar.
 */
object TogetherSession {
    // Servidor público comunitario, el mismo que usan Metrolist y SimpMusic. Es gratuito.
    private const val SERVER = "wss://metroserverx.meowery.eu/ws"
    private const val SEEK_TOLERANCE_MS = 2500L

    // Todo corre en Main: el reproductor de Android solo se puede tocar desde ahí.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val mutableState = MutableStateFlow(TogetherState())
    val state: StateFlow<TogetherState> = mutableState

    private var connection: Job? = null
    private var hostJob: Job? = null
    private var loadJob: Job? = null
    private var outbox = Channel<ByteArray>(Channel.UNLIMITED)
    private var clockOffsetMs = 0L
    private var myId = ""
    private var trackRevision = 0L

    @OptIn(ExperimentalTime::class)
    private fun now() = Clock.System.now().toEpochMilliseconds()

    fun create(name: String, player: MediaPlayerHandler, songs: SongRepository) =
        connect("create_room", proto { string(1, name) }, player, songs)

    fun join(code: String, name: String, player: MediaPlayerHandler, songs: SongRepository) =
        connect("join_room", proto { string(1, code.trim().uppercase()); string(2, name) }, player, songs)

    fun approve(userId: String) {
        send("approve_join", proto { string(1, userId) })
        mutableState.update { s -> s.copy(requests = s.requests.filterNot { it.id == userId }) }
    }

    fun reject(userId: String) {
        send("reject_join", proto { string(1, userId) })
        mutableState.update { s -> s.copy(requests = s.requests.filterNot { it.id == userId }) }
    }

    fun leave() {
        send("leave_room")
        outbox.close()
        hostJob?.cancel()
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
        val queue = Channel<ByteArray>(Channel.UNLIMITED)
        outbox = queue
        mutableState.value = TogetherState(connecting = true)
        queue.trySend(Wire.capabilities("Wavora/${VersionManager.getVersionName()}"))
        queue.trySend(Wire.encode(type, payload))
        connection =
            scope.launch {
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
                        for (frame in socket.incoming) {
                            if (frame is Frame.Binary) {
                                Wire.decode(frame.readBytes())?.let { handle(it, player, songs) }
                            }
                        }
                        pinger.cancel()
                        writer.cancel()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = e.message ?: "?"
                } finally {
                    client.close()
                }
                // Si la conexión se cortó sola (no por "salir"), se avisa.
                if (outbox === queue && !queue.isClosedForSend) {
                    hostJob?.cancel()
                    mutableState.value = TogetherState(message = error.ifEmpty { "connection closed" })
                }
            }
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
                mutableState.update { it.copy(connecting = false, roomCode = p.string(1), isHost = true) }
                startHosting(player)
            }
            "join_approved" -> {
                myId = p.string(2)
                val room = p.message(4)
                mutableState.update {
                    it.copy(
                        connecting = false,
                        roomCode = p.string(1),
                        isHost = false,
                        users = room?.messages(3).orEmpty().map { u -> TogetherUser(u.string(1), u.string(2)) },
                    )
                }
                if (room != null) {
                    trackRevision = room.number(10)
                    room.message(4)?.let { load(SharedTrack.decode(it), player, songs) }
                }
            }
            "join_rejected" -> mutableState.value = TogetherState(message = p.string(1).ifEmpty { "rejected" })
            "kicked" -> {
                leave()
                mutableState.value = TogetherState(message = p.string(1).ifEmpty { "kicked" })
            }
            "join_request" ->
                mutableState.update { it.copy(requests = it.requests + TogetherUser(p.string(1), p.string(2))) }
            "user_joined" ->
                mutableState.update { s ->
                    s.copy(users = s.users.filterNot { it.id == p.string(1) } + TogetherUser(p.string(1), p.string(2)))
                }
            "user_left" -> mutableState.update { s -> s.copy(users = s.users.filterNot { it.id == p.string(1) }) }
            "host_changed" -> {
                val nowHost = p.string(1) == myId
                mutableState.update { it.copy(isHost = nowHost) }
                if (nowHost) startHosting(player) else hostJob?.cancel()
            }
            "pong" -> clockOffsetMs = ((p.number(2) - p.number(1)) + (p.number(3) - now())) / 2
            "sync_playback" -> if (!state.value.isHost) applyAction(p, player, songs)
            "error" -> mutableState.update { it.copy(connecting = false, message = p.string(2)) }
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
            p.message(4)?.let { load(SharedTrack.decode(it), player, songs) }
            return
        }
        if (action != "play" && action != "pause" && action != "seek") return
        if (loadJob?.isActive == true) return // al terminar de cargar, el servidor vuelve a mandar el estado
        scope.launch {
            val playing = player.controlState.value.isPlaying
            var target = p.number(3)
            val sentAt = p.number(9)
            if (action == "play" && sentAt > 0) target += (now() + clockOffsetMs - sentAt).coerceIn(0, 10_000)
            seekIfNeeded(target, player)
            if ((action == "play" && !playing) || (action == "pause" && playing)) {
                player.onPlayerEvent(PlayerEvent.PlayPause)
            }
        }
    }

    private suspend fun seekIfNeeded(
        targetMs: Long,
        player: MediaPlayerHandler,
    ) {
        val duration = player.getPlayerDuration()
        if (duration > 0 && abs(player.getProgress() - targetMs) > SEEK_TOLERANCE_MS) {
            player.onPlayerEvent(PlayerEvent.UpdateProgress((targetMs * 100f / duration).coerceIn(0f, 100f)))
        }
    }

    private fun load(
        shared: SharedTrack,
        player: MediaPlayerHandler,
        songs: SongRepository,
    ) {
        if (shared.id.isEmpty()) return
        loadJob?.cancel()
        loadJob =
            scope.launch {
                if (player.nowPlaying.value?.mediaId?.removePrefix("Video") != shared.id) {
                    val track = shared.toTrack()
                    player.clearMediaItems()
                    songs.insertSong(track.toSongEntity()).lastOrNull()
                    player.addMediaItem(track.toGenericMediaItem(), playWhenReady = true)
                    // Espera (con tope) a que haya duración, o sea, a que el audio esté listo.
                    repeat(50) { if (player.getPlayerDuration() <= 0) delay(200) }
                }
                send("buffer_ready", proto { string(1, shared.id); number(2, trackRevision) })
            }
    }

    private fun SharedTrack.toTrack() =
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

    private fun startHosting(player: MediaPlayerHandler) {
        hostJob?.cancel()
        hostJob =
            scope.launch {
                fun action(name: String, track: SharedTrack) =
                    send("playback_action", proto { string(1, name); string(2, track.id); number(3, player.getProgress()) })
                launch {
                    player.nowPlaying.map { it?.mediaId }.distinctUntilChanged().collect {
                        val track = current(player) ?: return@collect
                        send("playback_action", proto { string(1, "change_track"); string(2, track.id); bytes(4, track.encode()) })
                        if (player.controlState.value.isPlaying) action("play", track)
                    }
                }
                launch {
                    player.controlState.map { it.isPlaying }.distinctUntilChanged().collect { playing ->
                        current(player)?.let { action(if (playing) "play" else "pause", it) }
                    }
                }
                // Saltos manuales: el avance no coincide con el tiempo transcurrido.
                var lastPosition = player.getProgress()
                var lastTime = now()
                while (true) {
                    delay(1000)
                    val position = player.getProgress()
                    val time = now()
                    val expected = lastPosition + if (player.controlState.value.isPlaying) time - lastTime else 0
                    if (abs(position - expected) > SEEK_TOLERANCE_MS) current(player)?.let { action("seek", it) }
                    lastPosition = position
                    lastTime = time
                }
            }
    }
}
