package com.wavora.app.ui.component

import com.wavora.domain.repository.StreamRepository
import com.wavora.domain.repository.SongRepository
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.wavora.app.playlistimport.ImportState
import com.wavora.app.playlistimport.PlaylistImporter
import com.wavora.app.playlistimport.SharedPlaylist
import com.wavora.domain.repository.LocalPlaylistRepository
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import wavora.composeapp.generated.resources.Res
import wavora.composeapp.generated.resources.close
import wavora.composeapp.generated.resources.import_done
import wavora.composeapp.generated.resources.import_failed
import wavora.composeapp.generated.resources.import_link_detected
import wavora.composeapp.generated.resources.import_name
import wavora.composeapp.generated.resources.import_progress
import wavora.composeapp.generated.resources.import_shared_title
import wavora.composeapp.generated.resources.import_start

@Composable
fun SharedPlaylistDialog(
    playlist: SharedPlaylist,
    onDismiss: () -> Unit,
) {
    val streams = koinInject<StreamRepository>()
    val songs = koinInject<SongRepository>()
    val playlists = koinInject<LocalPlaylistRepository>()
    val state by PlaylistImporter.state.collectAsState()
    var name by remember(playlist) { mutableStateOf(playlist.name) }

    fun close() {
        PlaylistImporter.reset()
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = { close() },
        title = { Text(stringResource(Res.string.import_shared_title)) },
        text = {
            Column {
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
                        Text(stringResource(Res.string.import_link_detected, playlist.videoIds.size))
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text(stringResource(Res.string.import_name)) },
                            singleLine = true,
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (state !is ImportState.Running && state !is ImportState.Done) {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        PlaylistImporter.startFromIds(name.trim(), playlist.videoIds, streams, songs, playlists)
                    },
                ) { Text(stringResource(Res.string.import_start, playlist.videoIds.size)) }
            }
        },
        dismissButton = { TextButton(onClick = { close() }) { Text(stringResource(Res.string.close)) } },
    )
}
