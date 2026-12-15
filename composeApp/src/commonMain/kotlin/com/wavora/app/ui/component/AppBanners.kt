package com.wavora.app.ui.component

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

    // Llegó por un enlace de invitación: abrir la ventana de salas.
    if (inviteCode.isNotEmpty()) TogetherDialog { TogetherInvite.pendingCode.value = "" }

    val shared by SharedPlaylistInbox.pending.collectAsState()
    shared?.let { SharedPlaylistDialog(it) { SharedPlaylistInbox.pending.value = null } }

    val request = together.requests.firstOrNull()
    if (request == null && failedId == null) return

    val songs = koinInject<SongRepository>()
    val downloader = koinInject<DownloadHandler>()
    val scope = rememberCoroutineScope()

    Popup(alignment = Alignment.TopCenter, offset = IntOffset(0, 80)) {
        Column {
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
