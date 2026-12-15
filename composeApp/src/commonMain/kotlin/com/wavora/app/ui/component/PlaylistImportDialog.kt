package com.wavora.app.ui.component

import com.wavora.app.playlistimport.PlaylistShare
import com.wavora.domain.repository.StreamRepository
import com.wavora.domain.repository.SongRepository
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wavora.app.expect.ui.rememberTextFilePicker
import com.wavora.app.playlistimport.ImportState
import com.wavora.app.playlistimport.PlaylistFileParser
import com.wavora.app.playlistimport.PlaylistImporter
import com.wavora.domain.repository.LocalPlaylistRepository
import com.wavora.domain.repository.SearchRepository
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import wavora.composeapp.generated.resources.Res
import wavora.composeapp.generated.resources.close
import wavora.composeapp.generated.resources.import_choose_file
import wavora.composeapp.generated.resources.import_done
import wavora.composeapp.generated.resources.import_failed
import wavora.composeapp.generated.resources.import_name
import wavora.composeapp.generated.resources.import_playlist
import wavora.composeapp.generated.resources.import_playlist_help
import wavora.composeapp.generated.resources.import_progress
import wavora.composeapp.generated.resources.import_start

@Composable
fun PlaylistImportButton(modifier: Modifier = Modifier) {
    var show by remember { mutableStateOf(false) }
    TextButton(onClick = { show = true }, modifier = modifier) {
        Text(stringResource(Res.string.import_playlist))
    }
    if (show) PlaylistImportDialog { show = false }
}

@Composable
private fun PlaylistImportDialog(onDismiss: () -> Unit) {
    val search = koinInject<SearchRepository>()
    val streams = koinInject<StreamRepository>()
    val songs = koinInject<SongRepository>()
    val playlists = koinInject<LocalPlaylistRepository>()
    val state by PlaylistImporter.state.collectAsState()
    var content by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("Spotify") }
    val sharedLink = remember(content) { PlaylistShare.decode(content) }
    val tracks = remember(content) { if (sharedLink == null) PlaylistFileParser.parse(content) else emptyList() }
    val openFile = rememberTextFilePicker { content = it }
    val running = state is ImportState.Running

    fun close() {
        PlaylistImporter.reset()
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = { close() },
        title = { Text(stringResource(Res.string.import_playlist)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (val current = state) {
                    is ImportState.Running -> {
                        Text(stringResource(Res.string.import_progress, current.done, current.total))
                        LinearProgressIndicator(
                            progress = { current.done.toFloat() / current.total },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    is ImportState.Done -> Text(stringResource(Res.string.import_done, current.imported, current.missing))
                    else -> {
                        if (current is ImportState.Failed) Text(stringResource(Res.string.import_failed))
                        Text(stringResource(Res.string.import_playlist_help))
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text(stringResource(Res.string.import_name)) },
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = content,
                            onValueChange = { content = it },
                            modifier = Modifier.fillMaxWidth().height(120.dp),
                        )
                        TextButton(onClick = openFile) { Text(stringResource(Res.string.import_choose_file)) }
                    }
                }
            }
        },
        confirmButton = {
            if (!running && state !is ImportState.Done) {
                TextButton(
                    enabled = (tracks.isNotEmpty() || sharedLink != null) && name.isNotBlank(),
                    onClick = {
                        if (sharedLink != null) {
                            PlaylistImporter.startFromIds(name.trim(), sharedLink.videoIds, streams, songs, playlists)
                        } else {
                            PlaylistImporter.start(name.trim(), tracks, search, playlists)
                        }
                    },
                ) { Text(stringResource(Res.string.import_start, sharedLink?.videoIds?.size ?: tracks.size)) }
            }
        },
        dismissButton = { TextButton(onClick = { close() }) { Text(stringResource(Res.string.close)) } },
    )
}
