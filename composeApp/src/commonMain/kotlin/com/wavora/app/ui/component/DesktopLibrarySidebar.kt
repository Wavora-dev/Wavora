package com.wavora.app.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.wavora.app.ui.navigation.destination.list.LocalPlaylistDestination
import com.wavora.app.ui.theme.LocalAppTypography
import com.wavora.domain.repository.LocalPlaylistRepository
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import wavora.composeapp.generated.resources.Res
import wavora.composeapp.generated.resources.your_playlists

/** Acceso directo a las playlists en ventanas anchas de escritorio. */
@Composable
fun DesktopLibrarySidebar(navController: NavController) {
    val repository = koinInject<LocalPlaylistRepository>()
    val playlists by remember { repository.getAllLocalPlaylists() }.collectAsState(initial = emptyList())
    Column(Modifier.width(220.dp).fillMaxHeight().padding(top = 24.dp)) {
        Text(
            stringResource(Res.string.your_playlists),
            style = LocalAppTypography.current.labelMedium,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
        LazyColumn(Modifier.weight(1f)) {
            items(playlists, key = { it.id }) { playlist ->
                Text(
                    playlist.title,
                    style = LocalAppTypography.current.bodyMedium,
                    color = Color.LightGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                navController.navigate(LocalPlaylistDestination(playlist.id)) { launchSingleTop = true }
                            }.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
        PlaylistImportButton(Modifier.padding(8.dp))
    }
}
