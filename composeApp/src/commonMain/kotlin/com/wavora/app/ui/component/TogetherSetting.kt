package com.wavora.app.ui.component

import wavora.composeapp.generated.resources.together_reconnecting
import wavora.composeapp.generated.resources.together_copy_link
import com.wavora.app.together.TogetherInvite
import wavora.composeapp.generated.resources.together_copy
import wavora.composeapp.generated.resources.together_share
import wavora.composeapp.generated.resources.together_invite
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.wavora.app.expect.shareUrl
import com.wavora.app.Platform
import com.wavora.app.getPlatform
import com.wavora.domain.mediaservice.handler.MediaPlayerHandler
import com.wavora.domain.repository.SongRepository
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.wavora.app.together.TogetherSession
import com.wavora.app.ui.theme.LocalAppTypography
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import wavora.composeapp.generated.resources.Res
import wavora.composeapp.generated.resources.together
import wavora.composeapp.generated.resources.together_name
import wavora.composeapp.generated.resources.together_create
import wavora.composeapp.generated.resources.together_code
import wavora.composeapp.generated.resources.together_join
import wavora.composeapp.generated.resources.together_room
import wavora.composeapp.generated.resources.together_host
import wavora.composeapp.generated.resources.together_guest
import wavora.composeapp.generated.resources.together_accept
import wavora.composeapp.generated.resources.together_reject
import wavora.composeapp.generated.resources.together_leave
import wavora.composeapp.generated.resources.together_connecting
import wavora.composeapp.generated.resources.together_notice

@Composable
fun TogetherSetting() {
    val player = koinInject<MediaPlayerHandler>()
    val songs = koinInject<SongRepository>()
    val state by TogetherSession.state.collectAsState()
    var name by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf(TogetherInvite.pendingCode.value) }
    val small = LocalAppTypography.current.bodySmall

    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.together), style = LocalAppTypography.current.labelMedium, color = Color.White)
        Text(stringResource(Res.string.together_notice), style = small)
        if (state.message.isNotEmpty()) Text(state.message, style = small, color = Color(0xFFFFB4AB))
        if (state.reconnecting) Text(stringResource(Res.string.together_reconnecting), style = small)
        when {
            state.connecting -> {
                Text(stringResource(Res.string.together_connecting), style = small)
                TextButton(onClick = TogetherSession::leave) { Text(stringResource(Res.string.together_leave)) }
            }
            state.roomCode.isEmpty() -> {
                OutlinedTextField(name, { name = it.take(24) }, label = { Text(stringResource(Res.string.together_name)) }, singleLine = true)
                Button(enabled = name.isNotBlank(), onClick = { TogetherSession.create(name.trim(), player, songs) }) {
                    Text(stringResource(Res.string.together_create))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        code,
                        { code = TogetherInvite.codeFrom(it) },
                        label = { Text(stringResource(Res.string.together_code)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        enabled = name.isNotBlank() && code.length >= 4,
                        onClick = { TogetherSession.join(code, name.trim(), player, songs) },
                    ) { Text(stringResource(Res.string.together_join)) }
                }
            }
            else -> {
                Text(stringResource(Res.string.together_room, state.roomCode), style = LocalAppTypography.current.titleMedium, color = Color.White)
                Text(stringResource(if (state.isHost) Res.string.together_host else Res.string.together_guest), style = small)
                val clipboard = LocalClipboardManager.current
                val invite = stringResource(Res.string.together_invite, state.roomCode) + "\n" + TogetherInvite.link(state.roomCode)
                val title = stringResource(Res.string.together)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { clipboard.setText(AnnotatedString(state.roomCode)) }) {
                        Text(stringResource(Res.string.together_copy))
                    }
                    Button(onClick = { clipboard.setText(AnnotatedString(TogetherInvite.link(state.roomCode))) }) {
                        Text(stringResource(Res.string.together_copy_link))
                    }
                    if (getPlatform() != Platform.Desktop) {
                        Button(onClick = { shareUrl(title, invite) }) {
                            Text(stringResource(Res.string.together_share))
                        }
                    }
                }
                state.users.forEach { Text("• ${it.name}", style = small, color = Color.White) }
                state.requests.forEach { user ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(user.name, modifier = Modifier.weight(1f), color = Color.White)
                        TextButton(onClick = { TogetherSession.approve(user.id) }) { Text(stringResource(Res.string.together_accept)) }
                        TextButton(onClick = { TogetherSession.reject(user.id) }) { Text(stringResource(Res.string.together_reject)) }
                    }
                }
                TextButton(onClick = TogetherSession::leave) { Text(stringResource(Res.string.together_leave)) }
            }
        }
    }
}
