package com.wavora.app.ui.component

import wavora.composeapp.generated.resources.together_notice_join_sent
import wavora.composeapp.generated.resources.together_notice_joined
import com.wavora.domain.manager.DataStoreManager
import com.wavora.domain.mediaservice.handler.MediaPlayerHandler
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import wavora.composeapp.generated.resources.together_notice_suggest_sent
import wavora.composeapp.generated.resources.together_notice_suggest_ok
import wavora.composeapp.generated.resources.together_notice_suggest_no
import wavora.composeapp.generated.resources.together_suggestion_banner
import wavora.composeapp.generated.resources.duplicate_track_banner
import com.wavora.domain.mediaservice.handler.DuplicateTracks
import wavora.composeapp.generated.resources.together_notice_pick
import wavora.composeapp.generated.resources.together_notice_dissolved
import wavora.composeapp.generated.resources.together_notice_kicked
import wavora.composeapp.generated.resources.together_notice_request_sent
import wavora.composeapp.generated.resources.together_notice_request_denied
import wavora.composeapp.generated.resources.together_host_request_banner
import com.wavora.app.together.TogetherNotice
import com.wavora.app.playlistimport.SharedPlaylistInbox
import com.wavora.domain.mediaservice.handler.DownloadHandler
import com.wavora.domain.mediaservice.handler.DownloadFailures
import com.wavora.domain.repository.SongRepository
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.wavora.app.together.TogetherInvite
import com.wavora.app.together.TogetherSession
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import wavora.composeapp.generated.resources.Res
import wavora.composeapp.generated.resources.dismiss_banner
import wavora.composeapp.generated.resources.download_failed_banner
import wavora.composeapp.generated.resources.join_request_banner
import wavora.composeapp.generated.resources.retry_download
import wavora.composeapp.generated.resources.together_accept
import wavora.composeapp.generated.resources.together_reject

/** Avisos flotantes que se ven desde cualquier pantalla. */
@Composable
fun AppBanners() {
    val together by TogetherSession.state.collectAsState()
    val failedId by DownloadFailures.lastFailedVideoId.collectAsState()
    val inviteCode by TogetherInvite.pendingCode.collectAsState()

    // Llegó por un enlace de invitación: si ya hay un nombre guardado, entra directo;
    // si no, se abre la ventana de salas con el código puesto para que lo escriba una vez.
    val joinStore = koinInject<DataStoreManager>()
    val joinPlayer = koinInject<MediaPlayerHandler>()
    val joinSongs = koinInject<SongRepository>()
    var askName by remember { mutableStateOf(false) }
    LaunchedEffect(inviteCode) {
        if (inviteCode.isEmpty()) return@LaunchedEffect
        val name = joinStore.getString("together_name").first().orEmpty().trim()
        val busy = TogetherSession.state.value.roomCode.isNotEmpty() || TogetherSession.state.value.connecting
        if (name.isNotEmpty() && !busy) {
            TogetherSession.join(inviteCode, name, joinPlayer, joinSongs)
            TogetherInvite.pendingCode.value = ""
        } else {
            askName = true
        }
    }
    if (askName) {
        TogetherDialog {
            askName = false
            TogetherInvite.pendingCode.value = ""
        }
    }

    val shared by SharedPlaylistInbox.pending.collectAsState()
    shared?.let { SharedPlaylistDialog(it) { SharedPlaylistInbox.pending.value = null } }

    val roomNotice by TogetherSession.notice.collectAsState()
    val hostRequest = together.hostRequests.firstOrNull()
    val suggestion = together.suggestions.firstOrNull()
    val duplicate by DuplicateTracks.last.collectAsState()
    val appMessage by AppMessages.text.collectAsState()
    val request = together.requests.firstOrNull()
    // Los avisos pasajeros se van solos a los 5 segundos.
    LaunchedEffect(roomNotice) {
        val n = roomNotice
        if (n != null && n != TogetherNotice.DISSOLVED && n != TogetherNotice.KICKED) {
            delay(5000)
            if (TogetherSession.notice.value == n) TogetherSession.notice.value = null
        }
    }
    LaunchedEffect(appMessage) {
        val m = appMessage
        if (m != null) {
            delay(5000)
            if (AppMessages.text.value == m) AppMessages.text.value = null
        }
    }
    LaunchedEffect(duplicate) {
        val d = duplicate
        if (d != null) {
            delay(5000)
            if (DuplicateTracks.last.value == d) DuplicateTracks.last.value = null
        }
    }
    if (request == null && failedId == null && roomNotice == null && hostRequest == null && suggestion == null && duplicate == null && appMessage == null) return

    val songs = koinInject<SongRepository>()
    val downloader = koinInject<DownloadHandler>()
    val scope = rememberCoroutineScope()

    Popup(alignment = Alignment.TopCenter, offset = IntOffset(0, 80)) {
        Column {
            roomNotice?.let { n ->
                val text =
                    stringResource(
                        when (n) {
                            TogetherNotice.PICK_BLOCKED -> Res.string.together_notice_pick
                            TogetherNotice.DISSOLVED -> Res.string.together_notice_dissolved
                            TogetherNotice.KICKED -> Res.string.together_notice_kicked
                            TogetherNotice.HOST_REQUEST_SENT -> Res.string.together_notice_request_sent
                            TogetherNotice.HOST_REQUEST_DENIED -> Res.string.together_notice_request_denied
                            TogetherNotice.SUGGEST_SENT -> Res.string.together_notice_suggest_sent
                            TogetherNotice.SUGGEST_ACCEPTED -> Res.string.together_notice_suggest_ok
                            TogetherNotice.SUGGEST_DECLINED -> Res.string.together_notice_suggest_no
                            TogetherNotice.JOIN_SENT -> Res.string.together_notice_join_sent
                            TogetherNotice.JOINED -> Res.string.together_notice_joined
                        },
                    )
                Banner(text) {
                    TextButton(onClick = { TogetherSession.notice.value = null }) { Text(stringResource(Res.string.dismiss_banner)) }
                }
            }
            if (suggestion != null) {
                Banner(stringResource(Res.string.together_suggestion_banner, suggestion.from, suggestion.track.title)) {
                    TextButton(onClick = { TogetherSession.acceptSuggestion(suggestion) }) {
                        Text(stringResource(Res.string.together_accept))
                    }
                    TextButton(onClick = { TogetherSession.declineSuggestion(suggestion) }) {
                        Text(stringResource(Res.string.together_reject))
                    }
                }
            }
            duplicate?.let { (song, list) ->
                Banner(stringResource(Res.string.duplicate_track_banner, song, list)) {
                    TextButton(onClick = { DuplicateTracks.last.value = null }) { Text(stringResource(Res.string.dismiss_banner)) }
                }
            }
            appMessage?.let { text ->
                Banner(text) {
                    TextButton(onClick = { AppMessages.text.value = null }) { Text(stringResource(Res.string.dismiss_banner)) }
                }
            }
            if (hostRequest != null) {
                Banner(stringResource(Res.string.together_host_request_banner, hostRequest.user.name)) {
                    TextButton(onClick = { TogetherSession.acceptHostRequest(hostRequest) }) {
                        Text(stringResource(Res.string.together_accept))
                    }
                    TextButton(onClick = { TogetherSession.denyHostRequest(hostRequest) }) {
                        Text(stringResource(Res.string.together_reject))
                    }
                }
            }
            if (request != null) {
                Banner(stringResource(Res.string.join_request_banner, request.name)) {
                    TextButton(onClick = { TogetherSession.approve(request.id) }) {
                        Text(stringResource(Res.string.together_accept))
                    }
                    TextButton(onClick = { TogetherSession.reject(request.id) }) {
                        Text(stringResource(Res.string.together_reject))
                    }
                }
            }
            failedId?.let { id ->
                var title by remember(id) { mutableStateOf("") }
                LaunchedEffect(id) { title = songs.getSongById(id).firstOrNull()?.title ?: id }
                Banner(stringResource(Res.string.download_failed_banner, title)) {
                    TextButton(onClick = {
                        DownloadFailures.lastFailedVideoId.value = null
                        scope.launch {
                            val song = songs.getSongById(id).firstOrNull()
                            downloader.downloadTrack(id, song?.title ?: id, song?.thumbnails.orEmpty())
                        }
                    }) { Text(stringResource(Res.string.retry_download)) }
                    TextButton(onClick = { DownloadFailures.lastFailedVideoId.value = null }) {
                        Text(stringResource(Res.string.dismiss_banner))
                    }
                }
            }
        }
    }
}

@Composable
private fun Banner(
    text: String,
    actions: @Composable () -> Unit,
) {
    Column(
        Modifier
            .padding(8.dp)
            .widthIn(max = 420.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF2B2838))
            .padding(12.dp),
    ) {
        Text(text, color = Color.White)
        Row { actions() }
    }
}
