package com.wavora.app.ui.component

import wavora.composeapp.generated.resources.together_suggest
import com.wavora.app.together.TogetherSession
import com.wavora.app.together.SharedTrack
import wavora.composeapp.generated.resources.no_blocked_artists
import com.wavora.domain.manager.DataStoreManager
import com.wavora.domain.mediaservice.handler.BlockedArtists
import com.wavora.domain.model.model.browse.album.Track
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.wavora.app.playlistimport.saveTracksAsPlaylist
import com.wavora.app.ui.theme.LocalAppTypography
import com.wavora.domain.repository.LocalPlaylistRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import wavora.composeapp.generated.resources.Res
import wavora.composeapp.generated.resources.blocked_artists
import wavora.composeapp.generated.resources.not_interested_artist
import wavora.composeapp.generated.resources.queue_playlist_name
import wavora.composeapp.generated.resources.queue_saved
import wavora.composeapp.generated.resources.save_queue
import wavora.composeapp.generated.resources.unblock
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
@Composable
fun SaveQueueButton(tracks: List<Track>) {
    val repository = koinInject<LocalPlaylistRepository>()
    val scope = rememberCoroutineScope()
    var saved by remember(tracks.size) { mutableStateOf(false) }
    val name = stringResource(Res.string.queue_playlist_name, Clock.System.now().toString().take(10))
    TextButton(
        enabled = tracks.isNotEmpty() && !saved,
        onClick = {
            saved = true
            val copy = tracks.toList()
            scope.launch { saveTracksAsPlaylist(name, copy, repository) }
        },
    ) {
        Text(stringResource(if (saved) Res.string.queue_saved else Res.string.save_queue))
    }
}

@Composable
fun NotInterestedButton(
    artist: String?,
    onDone: () -> Unit,
) {
    if (artist.isNullOrBlank()) return
    val dataStore = koinInject<DataStoreManager>()
    val scope = rememberCoroutineScope()
    TextButton(
        modifier = Modifier.padding(horizontal = 12.dp),
        onClick = {
            scope.launch {
                val current = BlockedArtists.parse(dataStore.getString(BlockedArtists.KEY).first())
                dataStore.putString(BlockedArtists.KEY, (current + artist).distinct().joinToString("\n"))
                onDone()
            }
        },
    ) {
        Text(stringResource(Res.string.not_interested_artist), color = Color.White)
    }
}

/** Lista en Ajustes para deshacer "No me interesa". */
@Composable
fun BlockedArtistsSetting() {
    val dataStore = koinInject<DataStoreManager>()
    val scope = rememberCoroutineScope()
    val stored by remember { dataStore.getString(BlockedArtists.KEY) }.collectAsState(initial = null)
    val artists = BlockedArtists.parse(stored)
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(stringResource(Res.string.blocked_artists), style = LocalAppTypography.current.labelMedium, color = Color.White)
        if (artists.isEmpty()) {
            Text(stringResource(Res.string.no_blocked_artists), style = LocalAppTypography.current.bodySmall)
        }
        artists.forEach { artist ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(artist, modifier = Modifier.weight(1f), color = Color.White)
                TextButton(onClick = {
                    scope.launch {
                        dataStore.putString(BlockedArtists.KEY, (artists - artist).joinToString("\n"))
                    }
                }) { Text(stringResource(Res.string.unblock)) }
            }
        }
    }
}

/** Solo aparece dentro de una sala, para quien no es anfitrión. */
@Composable
fun SuggestToRoomButton(
    videoId: String,
    title: String,
    artist: String,
    thumbnail: String?,
    onDone: () -> Unit,
) {
    val state by TogetherSession.state.collectAsState()
    if (state.roomCode.isEmpty() || state.isHost || videoId.isEmpty()) return
    TextButton(
        modifier = Modifier.padding(horizontal = 12.dp),
        onClick = {
            TogetherSession.suggestSong(SharedTrack(videoId, title, artist, 0, thumbnail.orEmpty()))
            onDone()
        },
    ) {
        Text(stringResource(Res.string.together_suggest), color = Color.White)
    }
}
